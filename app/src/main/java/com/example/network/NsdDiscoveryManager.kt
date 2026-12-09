package com.example.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import com.example.model.DiscoveredWifiRoom
import com.example.model.StageId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

class NsdDiscoveryManager(context: Context) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private var multicastLock: WifiManager.MulticastLock? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var registeredServiceName: String? = null

    private val networkScope = CoroutineScope(Dispatchers.IO)
    private var beaconSendJob: Job? = null
    private var beaconListenJob: Job? = null
    private var beaconListenSocket: DatagramSocket? = null

    private val resolvedMap = ConcurrentHashMap<String, DiscoveredWifiRoom>()
    private val _discoveredRooms = MutableStateFlow<List<DiscoveredWifiRoom>>(emptyList())
    val discoveredRooms: StateFlow<List<DiscoveredWifiRoom>> = _discoveredRooms.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    companion object {
        private const val TAG = "NsdDiscovery"
        private const val SERVICE_TYPE = "_catchup._tcp."
        private const val LAN_BEACON_PORT = 24599
    }

    private fun acquireMulticastLock() {
        try {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("catchup_nsd_lock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        } catch (e: Exception) {
            Log.w(TAG, "MulticastLock unavailable: ${e.message}")
        }
    }

    private fun releaseMulticastLock() {
        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    fun startAdvertising(
        roomCode: String,
        hostName: String,
        tcpPort: Int,
        udpPort: Int,
        stageId: StageId,
        playerCount: Int,
    ) {
        stopAdvertising()
        acquireMulticastLock()

        // 1. Android NSD registration
        val manager = nsdManager
        if (manager != null) {
            val serviceInfo = NsdServiceInfo().apply {
                serviceName = "CATchUP-$roomCode"
                serviceType = SERVICE_TYPE
                port = tcpPort
                setAttribute("code", roomCode)
                setAttribute("host", hostName.take(20))
                setAttribute("stage", stageId.name)
                setAttribute("players", playerCount.toString())
                setAttribute("udp", udpPort.toString())
            }

            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(info: NsdServiceInfo) {
                    registeredServiceName = info.serviceName
                    Log.d(TAG, "NSD registered: ${info.serviceName} on port ${info.port}")
                }

                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    Log.w(TAG, "NSD registration failed: $errorCode")
                }

                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                    Log.d(TAG, "NSD unregistered: ${serviceInfo.serviceName}")
                }

                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    Log.w(TAG, "NSD unregistration failed: $errorCode")
                }
            }
            registrationListener = listener
            try {
                manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
            } catch (e: Exception) {
                Log.w(TAG, "registerService error: ${e.message}")
            }
        }

        // 2. Zero-config LAN UDP broadcast beacon fallback (works even if mDNS is blocked or offline)
        val safeHost = hostName.replace("|", " ").take(20).ifBlank { "CatHost" }
        beaconSendJob = networkScope.launch {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket().apply { broadcast = true }
                val payload = "CATCHUP_BEACON|$roomCode|$safeHost|$tcpPort|$udpPort|${stageId.name}|$playerCount"
                val bytes = payload.toByteArray(Charsets.UTF_8)
                val broadcastAddr = InetAddress.getByName("255.255.255.255")
                while (isActive) {
                    try {
                        socket.send(DatagramPacket(bytes, bytes.size, broadcastAddr, LAN_BEACON_PORT))
                    } catch (_: Exception) {
                    }
                    delay(1400)
                }
            } catch (e: Exception) {
                Log.w(TAG, "LAN beacon send error: ${e.message}")
            } finally {
                try {
                    socket?.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun stopAdvertising() {
        beaconSendJob?.cancel()
        beaconSendJob = null
        val manager = nsdManager
        if (manager != null) {
            registrationListener?.let { listener ->
                try {
                    manager.unregisterService(listener)
                } catch (_: Exception) {
                }
            }
        }
        registrationListener = null
        registeredServiceName = null
        if (discoveryListener == null && beaconListenJob == null) releaseMulticastLock()
    }

    fun startDiscovery() {
        stopDiscovery()
        acquireMulticastLock()
        resolvedMap.clear()
        _discoveredRooms.value = emptyList()
        _isScanning.value = true

        // 1. NSD discovery
        val manager = nsdManager
        if (manager != null) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {
                    _isScanning.value = true
                }

                override fun onServiceFound(service: NsdServiceInfo) {
                    if (service.serviceType != SERVICE_TYPE && !service.serviceType.contains("_catchup")) return
                    if (service.serviceName == registeredServiceName) return
                    resolveFoundService(manager, service)
                }

                override fun onServiceLost(service: NsdServiceInfo) {
                    resolvedMap.remove(service.serviceName)
                    _discoveredRooms.value = resolvedMap.values.toList()
                }

                override fun onDiscoveryStopped(serviceType: String) {
                    _isScanning.value = false
                }

                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.w(TAG, "NSD startDiscovery failed: $errorCode")
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    _isScanning.value = false
                }
            }
            discoveryListener = listener
            try {
                manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
            } catch (e: Exception) {
                Log.w(TAG, "discoverServices failed: ${e.message}")
            }
        }

        // 2. UDP LAN broadcast listener
        beaconListenJob = networkScope.launch {
            try {
                val sock = DatagramSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(LAN_BEACON_PORT))
                }
                beaconListenSocket = sock
                val buf = ByteArray(512)
                while (isActive && !sock.isClosed) {
                    val pkt = DatagramPacket(buf, buf.size)
                    sock.receive(pkt)
                    val msg = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                    val parts = msg.split("|")
                    if (parts.size >= 7 && parts[0] == "CATCHUP_BEACON") {
                        val code = parts[1]
                        val hostName = parts[2]
                        val tcpPort = parts[3].toIntOrNull() ?: continue
                        val udpPort = parts[4].toIntOrNull() ?: (tcpPort + 1)
                        val stage = enumValues<StageId>().firstOrNull { it.name == parts[5] } ?: StageId.YARN_MEADOW
                        val players = parts[6].toIntOrNull() ?: 1
                        val ip = pkt.address?.hostAddress ?: continue
                        resolvedMap["LAN-$code"] = DiscoveredWifiRoom(
                            roomCode = code,
                            hostName = hostName,
                            hostIp = ip,
                            tcpPort = tcpPort,
                            udpPort = udpPort,
                            stageId = stage,
                            playerCount = players,
                            maxPlayers = 4,
                        )
                        _discoveredRooms.value = resolvedMap.values.distinctBy { it.roomCode }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveFoundService(manager: NsdManager, service: NsdServiceInfo) {
        try {
            manager.resolveService(
                service,
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        Log.w(TAG, "NSD resolve failed ($errorCode) for ${serviceInfo.serviceName}")
                    }

                    override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                        val ip = serviceInfo.host?.hostAddress ?: return
                        val attrs = serviceInfo.attributes
                        val code = attrs["code"]?.decodeToString()
                            ?: serviceInfo.serviceName.substringAfterLast("-").take(6)
                        val hostName = attrs["host"]?.decodeToString() ?: "CatHost"
                        val stageRaw = attrs["stage"]?.decodeToString() ?: StageId.YARN_MEADOW.name
                        val stage = enumValues<StageId>().firstOrNull { it.name == stageRaw } ?: StageId.YARN_MEADOW
                        val players = attrs["players"]?.decodeToString()?.toIntOrNull() ?: 1
                        val udpPort = attrs["udp"]?.decodeToString()?.toIntOrNull() ?: (serviceInfo.port + 1)

                        resolvedMap[serviceInfo.serviceName] = DiscoveredWifiRoom(
                            roomCode = code,
                            hostName = hostName,
                            hostIp = ip,
                            tcpPort = serviceInfo.port,
                            udpPort = udpPort,
                            stageId = stage,
                            playerCount = players,
                            maxPlayers = 4,
                        )
                        _discoveredRooms.value = resolvedMap.values.distinctBy { it.roomCode }
                    }
                },
            )
        } catch (e: Exception) {
            Log.w(TAG, "resolveService error: ${e.message}")
        }
    }

    fun stopDiscovery() {
        beaconListenJob?.cancel()
        beaconListenJob = null
        try {
            beaconListenSocket?.close()
        } catch (_: Exception) {
        }
        beaconListenSocket = null
        val manager = nsdManager
        if (manager != null) {
            discoveryListener?.let { listener ->
                try {
                    manager.stopServiceDiscovery(listener)
                } catch (_: Exception) {
                }
            }
        }
        discoveryListener = null
        _isScanning.value = false
        if (registrationListener == null) releaseMulticastLock()
    }

    fun shutdown() {
        stopDiscovery()
        stopAdvertising()
        releaseMulticastLock()
    }
}
