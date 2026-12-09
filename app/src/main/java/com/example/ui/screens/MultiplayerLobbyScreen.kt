package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CatAnimState
import com.example.model.DiscoveredWifiRoom
import com.example.model.StageId
import com.example.ui.game.drawModularCat
import com.example.ui.theme.BerryCoral
import com.example.ui.theme.DeepPlumInk
import com.example.ui.theme.MintTurf
import com.example.ui.theme.SunnyMarigold
import com.example.ui.theme.WonderCream
import com.example.viewmodel.GameMatchUiState
import com.example.viewmodel.MatchMode
import kotlinx.coroutines.delay

@Composable
fun JoinWifiScreen(
    uiState: GameMatchUiState,
    discoveredRooms: List<DiscoveredWifiRoom>,
    isScanning: Boolean,
    onRefreshScan: () -> Unit,
    onStopScan: () -> Unit,
    onJoinRoomCode: (String) -> Unit,
    onJoinDirectIp: (String, String) -> Unit,
    onJoinDiscovered: (DiscoveredWifiRoom) -> Unit,
    onClearError: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var roomCodeInput by remember { mutableStateOf("") }
    var showDirectIp by remember { mutableStateOf(false) }
    var ipInput by remember { mutableStateOf("") }
    var portInput by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onRefreshScan()
        onDispose { onStopScan() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WonderCream)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp).testTag("join_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = DeepPlumInk)
                }
                Text(
                    text = "Join Wi-Fi Party",
                    style = MaterialTheme.typography.headlineLarge,
                    color = DeepPlumInk,
                )
            }

            OutlinedButton(
                onClick = onRefreshScan,
                modifier = Modifier.height(48.dp).testTag("rescan_wifi_button"),
            ) {
                Icon(Icons.Rounded.Refresh, "Rescan nearby Wi-Fi")
                Spacer(Modifier.width(6.dp))
                Text(if (isScanning) "Scanning..." else "Scan Wi-Fi")
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Left: Room Code & Direct IP Entry
            Surface(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Join by Room Code",
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepPlumInk,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Enter your friend's 6-character code on the same Wi-Fi or hotspot.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                            value = roomCodeInput,
                            onValueChange = { raw ->
                                onClearError()
                                roomCodeInput = raw.uppercase().filter { it.isLetterOrDigit() }.take(6)
                            },
                            label = { Text("Room Code (e.g. CAT7B9)") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("room_code_input"),
                        )

                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onJoinRoomCode(roomCodeInput) },
                            enabled = !uiState.isConnecting && roomCodeInput.length == 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("join_room_code_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BerryCoral,
                                contentColor = Color.White,
                            ),
                        ) {
                            if (uiState.isConnecting) {
                                CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
                            } else {
                                Text("Join Room", style = MaterialTheme.typography.titleMedium)
                            }
                        }

                        if (uiState.lobbyError != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = uiState.lobbyError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = BerryCoral,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    // Direct IP toggle for restricted routers
                    Column {
                        OutlinedButton(
                            onClick = { showDirectIp = !showDirectIp },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Text(if (showDirectIp) "Hide Direct Wi-Fi IP" else "Join via Direct Wi-Fi IP")
                        }
                        if (showDirectIp) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = ipInput,
                                    onValueChange = { ipInput = it },
                                    label = { Text("Host IP") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.4f),
                                )
                                OutlinedTextField(
                                    value = portInput,
                                    onValueChange = { portInput = it.filter(Char::isDigit).take(5) },
                                    label = { Text("Port") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.8f),
                                )
                                Button(
                                    onClick = { onJoinDirectIp(ipInput, portInput) },
                                    modifier = Modifier.height(54.dp),
                                ) {
                                    Text("Go")
                                }
                            }
                        }
                    }
                }
            }

            // Right: Nearby Wi-Fi Matchmaking Discovery List
            Surface(
                modifier = Modifier
                    .weight(1.15f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WifiFind, null, tint = MintTurf)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Nearby Wi-Fi Rooms",
                                style = MaterialTheme.typography.titleLarge,
                                color = DeepPlumInk,
                            )
                        }
                        Text(
                            text = "${discoveredRooms.size} found",
                            style = MaterialTheme.typography.labelMedium,
                            color = MintTurf,
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    if (discoveredRooms.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Rounded.Radar,
                                    contentDescription = "Scanning nearby Wi-Fi",
                                    tint = MintTurf.copy(alpha = 0.7f),
                                    modifier = Modifier.size(56.dp),
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Listening for cats on your Wi-Fi...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DeepPlumInk,
                                )
                                Text(
                                    text = "Ask a friend to tap 'Host Wi-Fi Party' or enter their Room Code.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(discoveredRooms, key = { "${it.hostIp}:${it.tcpPort}" }) { room ->
                                Surface(
                                    onClick = { onJoinDiscovered(room) },
                                    shape = RoundedCornerShape(18.dp),
                                    color = WonderCream,
                                    border = BorderStroke(1.5.dp, MintTurf),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column {
                                            Text(
                                                text = "${room.hostName}'s Party • ${room.roomCode}",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = DeepPlumInk,
                                            )
                                            Text(
                                                text = "${room.stageId.title} • ${room.hostIp}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MintTurf,
                                        ) {
                                            Text(
                                                text = "${room.playerCount}/${room.maxPlayers} Join",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LobbyRoomScreen(
    uiState: GameMatchUiState,
    onSelectStage: (StageId) -> Unit,
    onToggleBots: (Boolean) -> Unit,
    onStartMatch: () -> Unit,
    onLeaveLobby: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isHost = uiState.mode == MatchMode.WIFI_HOST
    var animClock by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            animClock += 0.016f
            delay(16)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WonderCream)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        // Header with Room Code & IP
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onLeaveLobby,
                    modifier = Modifier.size(48.dp).testTag("lobby_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Leave lobby", tint = DeepPlumInk)
                }
                Text(
                    text = if (isHost) "Your Wi-Fi Party" else "Joined Wi-Fi Party",
                    style = MaterialTheme.typography.headlineLarge,
                    color = DeepPlumInk,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (uiState.roomCode.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = BerryCoral,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Wifi, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "CODE: ${uiState.roomCode}",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                        }
                    }
                }
                if (uiState.hostIp.isNotBlank() && uiState.tcpPort > 0) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Text(
                            text = "${uiState.hostIp}:${uiState.tcpPort}",
                            style = MaterialTheme.typography.labelMedium,
                            color = DeepPlumInk,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // 4 Cat Slots Showcase
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            for (slotIdx in 0..3) {
                val player = uiState.players.firstOrNull { it.slot == slotIdx }
                val slotColor = when (slotIdx) {
                    0 -> BerryCoral
                    1 -> Color(0xFF3A86FF)
                    2 -> MintTurf
                    else -> SunnyMarigold
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(22.dp),
                    color = if (player != null) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                    border = BorderStroke(
                        width = if (player?.isLocal == true) 3.dp else 1.5.dp,
                        color = if (player != null) slotColor else MaterialTheme.colorScheme.outline,
                    ),
                ) {
                    if (player != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = slotColor.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = if (player.isLocal) "P${slotIdx + 1} (You)" else "P${slotIdx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DeepPlumInk,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            ) {
                                drawModularCat(
                                    cat = player.catProfile,
                                    centerX = size.width / 2f,
                                    bottomY = size.height * 0.85f,
                                    scale = 1.9f,
                                    facingRight = true,
                                    animState = CatAnimState.IDLE,
                                    animTime = animClock + slotIdx * 0.6f,
                                )
                            }
                            Text(
                                text = player.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = DeepPlumInk,
                                maxLines = 1,
                            )
                        }
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = if (uiState.botsEnabled) "Bot Ready" else "Open Slot",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Bottom Controls: Stage Selector + Bots Toggle + Start Party
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Stage:", style = MaterialTheme.typography.labelLarge, color = DeepPlumInk)
                    StageId.entries.forEach { st ->
                        FilterChip(
                            selected = uiState.stageId == st,
                            onClick = { if (isHost) onSelectStage(st) },
                            label = { Text(st.title) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MintTurf,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (isHost) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Fill Bots", style = MaterialTheme.typography.labelLarge, color = DeepPlumInk)
                            Spacer(Modifier.width(6.dp))
                            Switch(
                                checked = uiState.botsEnabled,
                                onCheckedChange = onToggleBots,
                            )
                        }

                        Button(
                            onClick = onStartMatch,
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("start_party_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BerryCoral,
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, "Start Party")
                            Spacer(Modifier.width(6.dp))
                            Text("Start Party!", style = MaterialTheme.typography.titleMedium)
                        }
                    } else {
                        Text(
                            text = if (uiState.isConnecting) "Connecting..." else "Waiting for host to start...",
                            style = MaterialTheme.typography.titleMedium,
                            color = BerryCoral,
                        )
                    }
                }
            }
        }
    }
}
