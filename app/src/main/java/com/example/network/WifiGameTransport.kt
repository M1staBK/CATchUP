package com.example.network

import android.util.Log
import com.example.model.CatAnimState
import com.example.model.CatProfile
import com.example.model.PieceType
import com.example.model.PlacedPiece
import com.example.model.PlayerMatchState
import com.example.model.RoundPhase
import com.example.model.StageId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

sealed interface TransportEvent {
    data class ClientJoined(
        val slot: Int,
        val playerId: String,
        val displayName: String,
        val catProfile: CatProfile,
    ) : TransportEvent

    data class ClientDisconnected(val slot: Int) : TransportEvent
    data class WelcomeReceived(val assignedSlot: Int, val stageId: StageId, val roomCode: String) : TransportEvent
    data class LobbyStateReceived(val stageId: StageId, val players: List<PlayerMatchState>) : TransportEvent
    data class PhaseSyncReceived(
        val phase: RoundPhase,
        val timerSec: Float,
        val roundNumber: Int,
        val partyBoxOptions: List<PieceType>,
        val placedPieces: List<PlacedPiece>,
        val players: List<PlayerMatchState>,
    ) : TransportEvent

    data class ClientDraftPicked(val slot: Int, val pieceType: PieceType) : TransportEvent
    data class ClientPiecePlaced(val slot: Int, val gridX: Int, val gridY: Int, val rotation: Int) : TransportEvent
    data class UdpPlayerSnapshot(
        val slot: Int,
        val x: Float,
        val y: Float,
        val vx: Float,
        val vy: Float,
        val facingRight: Boolean,
        val animState: CatAnimState,
        val alive: Boolean,
        val finishedRank: Int,
        val coinsCollected: Int,
    ) : TransportEvent

    data class PingMeasured(val slot: Int, val pingMs: Int) : TransportEvent
    data class ConnectionError(val message: String) : TransportEvent
}

class WifiGameTransport(
    private val scope: CoroutineScope,
    private val onEvent: (TransportEvent) -> Unit,
) {
    private var tcpServerSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null
    private var clientTcpSocket: Socket? = null
    private var clientWriter: PrintWriter? = null

    private var serverAcceptJob: Job? = null
    private var udpReceiveJob: Job? = null
    private var clientReadJob: Job? = null

    private data class RemoteClientConn(
        val slot: Int,
        val socket: Socket,
        val writer: PrintWriter,
        var udpAddress: InetAddress? = null,
        var udpPort: Int = 0,
    )

    private val remoteClients = ConcurrentHashMap<Int, RemoteClientConn>()
    private var hostUdpAddress: InetAddress? = null
    private var hostUdpPort: Int = 0

    var allocatedTcpPort: Int = 0
        private set
    var allocatedUdpPort: Int = 0
        private set

    companion object {
        private const val TAG = "WifiTransport"
    }

    fun startHost(onBound: (tcpPort: Int, udpPort: Int) -> Unit) {
        stopAll()
        scope.launch(Dispatchers.IO) {
            try {
                val server = ServerSocket(0)
                val udp = DatagramSocket(0)
                tcpServerSocket = server
                udpSocket = udp
                allocatedTcpPort = server.localPort
                allocatedUdpPort = udp.localPort
                onBound(allocatedTcpPort, allocatedUdpPort)

                startUdpListener(isHost = true, udp = udp)
                serverAcceptJob = launch(Dispatchers.IO) {
                    var nextSlot = 1
                    while (isActive && !server.isClosed) {
                        try {
                            val socket = server.accept()
                            socket.tcpNoDelay = true
                            if (nextSlot > 3) {
                                socket.close()
                                continue
                            }
                            val assignedSlot = nextSlot++
                            val writer = PrintWriter(socket.getOutputStream(), true)
                            val conn = RemoteClientConn(
                                slot = assignedSlot,
                                socket = socket,
                                writer = writer,
                                udpAddress = socket.inetAddress,
                            )
                            remoteClients[assignedSlot] = conn
                            launch(Dispatchers.IO) {
                                readTcpFromClient(conn)
                            }
                        } catch (e: Exception) {
                            if (!server.isClosed) Log.w(TAG, "Accept error: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                onEvent(TransportEvent.ConnectionError("Failed to start Wi-Fi host: ${e.message}"))
            }
        }
    }

    fun connectClient(
        hostIp: String,
        tcpPort: Int,
        udpPort: Int,
        playerId: String,
        displayName: String,
        catProfile: CatProfile,
    ) {
        stopAll()
        scope.launch(Dispatchers.IO) {
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(hostIp, tcpPort), 4500)
                socket.tcpNoDelay = true
                clientTcpSocket = socket
                val writer = PrintWriter(socket.getOutputStream(), true)
                clientWriter = writer

                val udp = DatagramSocket(0)
                udpSocket = udp
                hostUdpAddress = InetAddress.getByName(hostIp)
                hostUdpPort = udpPort

                startUdpListener(isHost = false, udp = udp)

                val hello = JSONObject().apply {
                    put("type", "HELLO")
                    put("playerId", playerId)
                    put("displayName", displayName)
                    put("cat", catProfile.serializeCompact())
                    put("clientUdpPort", udp.localPort)
                }
                writer.println(hello.toString())

                clientReadJob = launch(Dispatchers.IO) {
                    try {
                        val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                        while (isActive && !socket.isClosed) {
                            val line = reader.readLine() ?: break
                            handleClientTcpMessage(line)
                        }
                    } catch (e: Exception) {
                        if (!socket.isClosed) {
                            onEvent(TransportEvent.ConnectionError("Disconnected from host: ${e.message}"))
                        }
                    }
                }
            } catch (e: Exception) {
                onEvent(TransportEvent.ConnectionError("Unable to reach Wi-Fi room: ${e.message}"))
            }
        }
    }

    private fun readTcpFromClient(conn: RemoteClientConn) {
        try {
            val reader = BufferedReader(InputStreamReader(conn.socket.getInputStream()))
            while (!conn.socket.isClosed) {
                val line = reader.readLine() ?: break
                val json = JSONObject(line)
                when (json.optString("type")) {
                    "HELLO" -> {
                        conn.udpPort = json.optInt("clientUdpPort", 0)
                        val playerId = json.optString("playerId")
                        val displayName = json.optString("displayName", "CatPlayer")
                        val cat = CatProfile.deserializeCompact(json.optString("cat"))
                        onEvent(TransportEvent.ClientJoined(conn.slot, playerId, displayName, cat))
                    }
                    "PICK_PIECE" -> {
                        val pieceName = json.optString("piece")
                        val piece = enumValues<PieceType>().firstOrNull { it.name == pieceName }
                        if (piece != null) onEvent(TransportEvent.ClientDraftPicked(conn.slot, piece))
                    }
                    "PLACE_PIECE" -> {
                        onEvent(
                            TransportEvent.ClientPiecePlaced(
                                slot = conn.slot,
                                gridX = json.optInt("gx"),
                                gridY = json.optInt("gy"),
                                rotation = json.optInt("rot"),
                            )
                        )
                    }
                    "PING" -> {
                        val ts = json.optLong("ts")
                        val pong = JSONObject().apply {
                            put("type", "PONG")
                            put("ts", ts)
                        }
                        conn.writer.println(pong.toString())
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Client slot ${conn.slot} read ended: ${e.message}")
        } finally {
            remoteClients.remove(conn.slot)
            onEvent(TransportEvent.ClientDisconnected(conn.slot))
        }
    }

    private fun handleClientTcpMessage(line: String) {
        try {
            val json = JSONObject(line)
            when (json.optString("type")) {
                "WELCOME" -> {
                    val slot = json.optInt("slot")
                    val stage = enumValues<StageId>().firstOrNull { it.name == json.optString("stageId") }
                        ?: StageId.YARN_MEADOW
                    val code = json.optString("roomCode")
                    onEvent(TransportEvent.WelcomeReceived(slot, stage, code))
                }
                "LOBBY_SYNC" -> {
                    val stage = enumValues<StageId>().firstOrNull { it.name == json.optString("stageId") }
                        ?: StageId.YARN_MEADOW
                    val players = parsePlayersArray(json.optJSONArray("players"))
                    onEvent(TransportEvent.LobbyStateReceived(stage, players))
                }
                "PHASE_SYNC" -> {
                    val phase = enumValues<RoundPhase>().firstOrNull { it.name == json.optString("phase") }
                        ?: RoundPhase.PARTY_BOX
                    val timer = json.optDouble("timer", 0.0).toFloat()
                    val round = json.optInt("round", 1)
                    val boxArr = json.optJSONArray("box") ?: JSONArray()
                    val box = (0 until boxArr.length()).mapNotNull { idx ->
                        enumValues<PieceType>().firstOrNull { it.name == boxArr.optString(idx) }
                    }
                    val pieces = parsePiecesArray(json.optJSONArray("pieces"))
                    val players = parsePlayersArray(json.optJSONArray("players"))
                    onEvent(TransportEvent.PhaseSyncReceived(phase, timer, round, box, pieces, players))
                }
                "PONG" -> {
                    val sentTs = json.optLong("ts", 0L)
                    if (sentTs > 0L) {
                        val rtt = (System.currentTimeMillis() - sentTs).toInt().coerceIn(1, 999)
                        onEvent(TransportEvent.PingMeasured(-1, rtt))
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Malformed TCP packet: ${e.message}")
        }
    }

    private fun startUdpListener(isHost: Boolean, udp: DatagramSocket) {
        udpReceiveJob = scope.launch(Dispatchers.IO) {
            val buf = ByteArray(1500)
            while (isActive && !udp.isClosed) {
                try {
                    val packet = DatagramPacket(buf, buf.size)
                    udp.receive(packet)
                    val msg = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val parts = msg.split("|")
                    if (parts.isEmpty()) continue
                    if (parts[0] == "P" && parts.size >= 11) {
                        val snap = TransportEvent.UdpPlayerSnapshot(
                            slot = parts[1].toIntOrNull() ?: continue,
                            x = parts[2].toFloatOrNull() ?: continue,
                            y = parts[3].toFloatOrNull() ?: continue,
                            vx = parts[4].toFloatOrNull() ?: 0f,
                            vy = parts[5].toFloatOrNull() ?: 0f,
                            facingRight = parts[6] == "1",
                            animState = enumValues<CatAnimState>().firstOrNull { it.name == parts[7] } ?: CatAnimState.IDLE,
                            alive = parts[8] == "1",
                            finishedRank = parts[9].toIntOrNull() ?: 0,
                            coinsCollected = parts[10].toIntOrNull() ?: 0,
                        )
                        if (isHost) {
                            remoteClients[snap.slot]?.let { conn ->
                                conn.udpAddress = packet.address
                                conn.udpPort = packet.port
                            }
                            broadcastUdpRaw(msg, excludeSlot = snap.slot)
                        }
                        onEvent(snap)
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    fun sendWelcomeToSlot(slot: Int, stageId: StageId, roomCode: String) {
        val conn = remoteClients[slot] ?: return
        val msg = JSONObject().apply {
            put("type", "WELCOME")
            put("slot", slot)
            put("stageId", stageId.name)
            put("roomCode", roomCode)
        }
        scope.launch(Dispatchers.IO) {
            try {
                conn.writer.println(msg.toString())
            } catch (_: Exception) {
            }
        }
    }

    fun broadcastLobbySync(stageId: StageId, players: List<PlayerMatchState>) {
        if (remoteClients.isEmpty()) return
        val msg = JSONObject().apply {
            put("type", "LOBBY_SYNC")
            put("stageId", stageId.name)
            put("players", serializePlayersArray(players))
        }.toString()
        broadcastTcpRaw(msg)
    }

    fun broadcastPhaseSync(
        phase: RoundPhase,
        timerSec: Float,
        roundNumber: Int,
        partyBoxOptions: List<PieceType>,
        placedPieces: List<PlacedPiece>,
        players: List<PlayerMatchState>,
    ) {
        if (remoteClients.isEmpty()) return
        val msg = JSONObject().apply {
            put("type", "PHASE_SYNC")
            put("phase", phase.name)
            put("timer", timerSec.toDouble())
            put("round", roundNumber)
            put("box", JSONArray(partyBoxOptions.map { it.name }))
            put("pieces", serializePiecesArray(placedPieces))
            put("players", serializePlayersArray(players))
        }.toString()
        broadcastTcpRaw(msg)
    }

    fun sendClientDraftPick(pieceType: PieceType) {
        val writer = clientWriter ?: return
        val msg = JSONObject().apply {
            put("type", "PICK_PIECE")
            put("piece", pieceType.name)
        }.toString()
        scope.launch(Dispatchers.IO) {
            try {
                writer.println(msg)
            } catch (_: Exception) {
            }
        }
    }

    fun sendClientPiecePlace(gridX: Int, gridY: Int, rotation: Int) {
        val writer = clientWriter ?: return
        val msg = JSONObject().apply {
            put("type", "PLACE_PIECE")
            put("gx", gridX)
            put("gy", gridY)
            put("rot", rotation)
        }.toString()
        scope.launch(Dispatchers.IO) {
            try {
                writer.println(msg)
            } catch (_: Exception) {
            }
        }
    }

    fun sendClientPing() {
        val writer = clientWriter ?: return
        val msg = JSONObject().apply {
            put("type", "PING")
            put("ts", System.currentTimeMillis())
        }.toString()
        scope.launch(Dispatchers.IO) {
            try {
                writer.println(msg)
            } catch (_: Exception) {
            }
        }
    }

    fun sendUdpPlayerState(player: PlayerMatchState, isHost: Boolean) {
        val udp = udpSocket ?: return
        val payload = "P|${player.slot}|${player.x.toInt()}|${player.y.toInt()}|${player.vx.toInt()}|${player.vy.toInt()}|" +
            "${if (player.facingRight) 1 else 0}|${player.animState.name}|${if (player.alive) 1 else 0}|${player.finishedRank}|${player.coinsCollected}"
        if (isHost) {
            broadcastUdpRaw(payload, excludeSlot = player.slot)
        } else {
            val addr = hostUdpAddress ?: return
            val port = hostUdpPort
            if (port <= 0) return
            val bytes = payload.toByteArray(Charsets.UTF_8)
            scope.launch(Dispatchers.IO) {
                try {
                    udp.send(DatagramPacket(bytes, bytes.size, addr, port))
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun broadcastTcpRaw(msg: String) {
        scope.launch(Dispatchers.IO) {
            for (conn in remoteClients.values) {
                try {
                    conn.writer.println(msg)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun broadcastUdpRaw(payload: String, excludeSlot: Int) {
        val udp = udpSocket ?: return
        val bytes = payload.toByteArray(Charsets.UTF_8)
        scope.launch(Dispatchers.IO) {
            for (conn in remoteClients.values) {
                if (conn.slot == excludeSlot) continue
                val addr = conn.udpAddress ?: continue
                val port = conn.udpPort
                if (port <= 0) continue
                try {
                    udp.send(DatagramPacket(bytes, bytes.size, addr, port))
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun serializePlayersArray(players: List<PlayerMatchState>): JSONArray = JSONArray().apply {
        players.forEach { p ->
            put(
                JSONObject().apply {
                    put("slot", p.slot)
                    put("id", p.playerId)
                    put("name", p.displayName)
                    put("cat", p.catProfile.serializeCompact())
                    put("bot", p.isBot)
                    put("score", p.score)
                    put("x", p.x.toDouble())
                    put("y", p.y.toDouble())
                    put("alive", p.alive)
                    put("rank", p.finishedRank)
                    put("placed", p.hasPlacedThisRound)
                    put("draft", p.draftedPiece?.name ?: "")
                }
            )
        }
    }

    private fun parsePlayersArray(arr: JSONArray?): List<PlayerMatchState> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val draftName = o.optString("draft")
            PlayerMatchState(
                slot = o.optInt("slot"),
                playerId = o.optString("id"),
                displayName = o.optString("name", "Cat"),
                catProfile = CatProfile.deserializeCompact(o.optString("cat")),
                isBot = o.optBoolean("bot", false),
                score = o.optInt("score", 0),
                x = o.optDouble("x", 0.0).toFloat(),
                y = o.optDouble("y", 0.0).toFloat(),
                alive = o.optBoolean("alive", true),
                finishedRank = o.optInt("rank", 0),
                hasPlacedThisRound = o.optBoolean("placed", false),
                draftedPiece = enumValues<PieceType>().firstOrNull { it.name == draftName },
            )
        }
    }

    private fun serializePiecesArray(pieces: List<PlacedPiece>): JSONArray = JSONArray().apply {
        pieces.forEach { pc ->
            put(
                JSONObject().apply {
                    put("id", pc.id)
                    put("owner", pc.ownerSlot)
                    put("type", pc.type.name)
                    put("gx", pc.gridX)
                    put("gy", pc.gridY)
                    put("rot", pc.rotationQuarter)
                    put("phase", pc.phaseOffset.toDouble())
                }
            )
        }
    }

    private fun parsePiecesArray(arr: JSONArray?): List<PlacedPiece> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val type = enumValues<PieceType>().firstOrNull { it.name == o.optString("type") }
                ?: return@mapNotNull null
            PlacedPiece(
                id = o.optString("id"),
                ownerSlot = o.optInt("owner"),
                type = type,
                gridX = o.optInt("gx"),
                gridY = o.optInt("gy"),
                rotationQuarter = o.optInt("rot"),
                phaseOffset = o.optDouble("phase", 0.0).toFloat(),
            )
        }
    }

    fun stopAll() {
        serverAcceptJob?.cancel()
        udpReceiveJob?.cancel()
        clientReadJob?.cancel()
        remoteClients.values.forEach {
            try {
                it.socket.close()
            } catch (_: Exception) {
            }
        }
        remoteClients.clear()
        try {
            tcpServerSocket?.close()
        } catch (_: Exception) {
        }
        try {
            clientTcpSocket?.close()
        } catch (_: Exception) {
        }
        try {
            udpSocket?.close()
        } catch (_: Exception) {
        }
        tcpServerSocket = null
        clientTcpSocket = null
        clientWriter = null
        udpSocket = null
        allocatedTcpPort = 0
        allocatedUdpPort = 0
    }
}
