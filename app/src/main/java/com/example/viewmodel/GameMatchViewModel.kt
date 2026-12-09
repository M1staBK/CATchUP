package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FirebaseProfileRepository
import com.example.engine.BotAiController
import com.example.engine.CatInputState
import com.example.engine.PlatformerPhysicsEngine
import com.example.engine.PlayerPhysicsMemory
import com.example.engine.StageCatalog
import com.example.model.CatAnimState
import com.example.model.CatProfile
import com.example.model.CoinPickup
import com.example.model.DiscoveredWifiRoom
import com.example.model.ParticleFx
import com.example.model.PieceType
import com.example.model.PlacedPiece
import com.example.model.PlayerMatchState
import com.example.model.RoomStatus
import com.example.model.RoundPhase
import com.example.model.StageDefinition
import com.example.model.StageId
import com.example.network.NsdDiscoveryManager
import com.example.network.RoomCodeCodec
import com.example.network.TransportEvent
import com.example.network.WifiGameTransport
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.random.Random

enum class MatchMode {
    NONE,
    SOLO_BOTS,
    WIFI_HOST,
    WIFI_CLIENT,
}

data class GameMatchUiState(
    val mode: MatchMode = MatchMode.NONE,
    val roomCode: String = "",
    val hostIp: String = "",
    val tcpPort: Int = 0,
    val udpPort: Int = 0,
    val localSlot: Int = 0,
    val stageId: StageId = StageId.YARN_MEADOW,
    val phase: RoundPhase = RoundPhase.LOBBY,
    val roundNumber: Int = 1,
    val phaseTimerSec: Float = 0f,
    val targetScore: Int = 300,
    val players: List<PlayerMatchState> = emptyList(),
    val partyBoxOptions: List<PieceType> = emptyList(),
    val placedPieces: List<PlacedPiece> = emptyList(),
    val coins: List<CoinPickup> = emptyList(),
    val particles: List<ParticleFx> = emptyList(),
    val pingMs: Int = 0,
    val lobbyError: String? = null,
    val isConnecting: Boolean = false,
    val botsEnabled: Boolean = true,
    val statsRecordedForMatch: Boolean = false,
)

class GameMatchViewModel(
    private val profileRepo: FirebaseProfileRepository?,
    private val nsdManager: NsdDiscoveryManager,
    private val currentUserId: String,
    private val displayName: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GameMatchUiState())
    val uiState: StateFlow<GameMatchUiState> = _uiState.asStateFlow()

    val discoveredRooms: StateFlow<List<DiscoveredWifiRoom>> = nsdManager.discoveredRooms
    val isScanningWifi: StateFlow<Boolean> = nsdManager.isScanning

    private val physicsEngine = PlatformerPhysicsEngine()
    private val physicsMemories = mutableMapOf<Int, PlayerPhysicsMemory>()
    private val trapKillsThisRound = mutableMapOf<Int, Int>()
    private var localInput = CatInputState()
    private var matchLoopJob: Job? = null
    private var particleIdCounter = 1L
    private var lastTransportTick = 0

    private val transport = WifiGameTransport(viewModelScope) { event ->
        handleTransportEvent(event)
    }

    fun updateLocalInput(
        moveX: Float = localInput.moveX,
        jumpHeld: Boolean = localInput.jumpHeld,
        sprintHeld: Boolean = localInput.sprintHeld,
        downHeld: Boolean = localInput.downHeld,
    ) {
        val justPressed = jumpHeld && !localInput.jumpHeld
        localInput = CatInputState(
            moveX = moveX,
            jumpHeld = jumpHeld,
            jumpJustPressed = justPressed,
            sprintHeld = sprintHeld,
            downHeld = downHeld,
        )
    }

    fun startWifiDiscovery() {
        nsdManager.startDiscovery()
    }

    fun stopWifiDiscovery() {
        nsdManager.stopDiscovery()
    }

    fun clearLobbyError() {
        _uiState.update { it.copy(lobbyError = null) }
    }

    fun startSoloWithBots(myCat: CatProfile, stageId: StageId = StageId.YARN_MEADOW) {
        leaveMatch()
        val hostPlayer = PlayerMatchState(
            slot = 0,
            playerId = currentUserId,
            displayName = displayName,
            catProfile = myCat,
            isBot = false,
            isLocal = true,
        )
        val bots = createBotPlayers(startSlot = 1, count = 3)
        _uiState.value = GameMatchUiState(
            mode = MatchMode.SOLO_BOTS,
            localSlot = 0,
            stageId = stageId,
            phase = RoundPhase.LOBBY,
            players = listOf(hostPlayer) + bots,
            botsEnabled = true,
        )
        beginMatch()
    }

    fun hostWifiLobby(myCat: CatProfile, stageId: StageId = StageId.YARN_MEADOW) {
        leaveMatch()
        val roomCode = RoomCodeCodec.generateRoomCode()
        val localIp = RoomCodeCodec.getLocalWifiIpv4()
        val hostPlayer = PlayerMatchState(
            slot = 0,
            playerId = currentUserId,
            displayName = displayName,
            catProfile = myCat,
            isBot = false,
            isLocal = true,
        )
        _uiState.value = GameMatchUiState(
            mode = MatchMode.WIFI_HOST,
            roomCode = roomCode,
            hostIp = localIp,
            localSlot = 0,
            stageId = stageId,
            phase = RoundPhase.LOBBY,
            players = listOf(hostPlayer),
            botsEnabled = true,
        )

        transport.startHost { tcpPort, udpPort ->
            _uiState.update { it.copy(tcpPort = tcpPort, udpPort = udpPort) }
            nsdManager.startAdvertising(
                roomCode = roomCode,
                hostName = displayName,
                tcpPort = tcpPort,
                udpPort = udpPort,
                stageId = stageId,
                playerCount = 1,
            )
            if (profileRepo != null) {
                viewModelScope.launch {
                    profileRepo.publishWifiRoom(
                        roomCode = roomCode,
                        hostName = displayName,
                        hostIp = localIp,
                        tcpPort = tcpPort,
                        udpPort = udpPort,
                        stageId = stageId,
                        playerCount = 1,
                    )
                }
            }
        }
    }

    fun joinDiscoveredRoom(room: DiscoveredWifiRoom, myCat: CatProfile) {
        connectToHost(
            roomCode = room.roomCode,
            hostIp = room.hostIp,
            tcpPort = room.tcpPort,
            udpPort = room.udpPort,
            stageId = room.stageId,
            myCat = myCat,
        )
    }

    fun joinByRoomCode(rawCode: String, myCat: CatProfile) {
        val code = rawCode.uppercase().trim()
        if (code.length != 6) {
            _uiState.update { it.copy(lobbyError = "Enter a 6-character Room Code.") }
            return
        }
        // Check local NSD discovery first for instant LAN hit
        val localMatch = discoveredRooms.value.firstOrNull { it.roomCode.equals(code, ignoreCase = true) }
        if (localMatch != null) {
            joinDiscoveredRoom(localMatch, myCat)
            return
        }
        _uiState.update { it.copy(isConnecting = true, lobbyError = null) }
        viewModelScope.launch {
            if (profileRepo == null) {
                // Retry local Wi-Fi scan briefly for LAN beacon / NSD
                nsdManager.startDiscovery()
                delay(1600)
                val lanMatch = discoveredRooms.value.firstOrNull { it.roomCode.equals(code, ignoreCase = true) }
                if (lanMatch != null) {
                    joinDiscoveredRoom(lanMatch, myCat)
                } else {
                    _uiState.update {
                        it.copy(
                            isConnecting = false,
                            lobbyError = "Room $code not found on local Wi-Fi yet. Tap Nearby Rooms or use Direct Wi-Fi IP.",
                        )
                    }
                }
                return@launch
            }
            val res = profileRepo.lookupWifiRoom(code)
            res.onSuccess { room ->
                if (room == null || room.status == RoomStatus.CLOSED.name) {
                    _uiState.update {
                        it.copy(
                            isConnecting = false,
                            lobbyError = "Room $code not found or already closed. Make sure you're on the same Wi-Fi.",
                        )
                    }
                } else {
                    connectToHost(
                        roomCode = room.roomCode,
                        hostIp = room.hostIp,
                        tcpPort = room.tcpPort.toInt(),
                        udpPort = room.udpPort.toInt(),
                        stageId = room.stageEnum(),
                        myCat = myCat,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        lobbyError = err.localizedMessage ?: "Room lookup failed.",
                    )
                }
            }
        }
    }

    fun joinByDirectIp(ipInput: String, portInput: String, myCat: CatProfile) {
        val ip = ipInput.trim()
        val port = portInput.trim().toIntOrNull()
        if (ip.isBlank() || port == null || port !in 1024..65535) {
            _uiState.update { it.copy(lobbyError = "Enter a valid Wi-Fi IP address and port.") }
            return
        }
        connectToHost(
            roomCode = "DIRECT",
            hostIp = ip,
            tcpPort = port,
            udpPort = port + 1,
            stageId = StageId.YARN_MEADOW,
            myCat = myCat,
        )
    }

    private fun connectToHost(
        roomCode: String,
        hostIp: String,
        tcpPort: Int,
        udpPort: Int,
        stageId: StageId,
        myCat: CatProfile,
    ) {
        leaveMatch()
        _uiState.value = GameMatchUiState(
            mode = MatchMode.WIFI_CLIENT,
            roomCode = roomCode,
            hostIp = hostIp,
            tcpPort = tcpPort,
            udpPort = udpPort,
            stageId = stageId,
            phase = RoundPhase.LOBBY,
            isConnecting = true,
        )
        transport.connectClient(
            hostIp = hostIp,
            tcpPort = tcpPort,
            udpPort = udpPort,
            playerId = currentUserId,
            displayName = displayName,
            catProfile = myCat,
        )
    }

    fun setLobbyStage(stageId: StageId) {
        if (_uiState.value.mode == MatchMode.WIFI_CLIENT) return
        _uiState.update { it.copy(stageId = stageId) }
        syncLobbyOverNetwork()
    }

    fun toggleFillWithBots(enabled: Boolean) {
        if (_uiState.value.mode == MatchMode.WIFI_CLIENT) return
        _uiState.update { it.copy(botsEnabled = enabled) }
    }

    fun beginMatch() {
        val state = _uiState.value
        if (state.mode == MatchMode.WIFI_CLIENT) return

        val humanPlayers = state.players.filter { !it.isBot }
        val finalPlayers = if (state.botsEnabled && humanPlayers.size < 4) {
            val usedSlots = humanPlayers.map { it.slot }.toSet()
            val openSlots = (0..3).filter { it !in usedSlots }
            val bots = openSlots.mapIndexed { idx, slot ->
                createBotPlayers(startSlot = slot, count = 1, presetOffset = idx).first()
            }
            (humanPlayers + bots).sortedBy { it.slot }
        } else {
            humanPlayers.sortedBy { it.slot }
        }

        val stage = StageCatalog.getStage(state.stageId)
        val initialCoins = stage.starterCoins.mapIndexed { idx, (gx, gy) ->
            CoinPickup(id = idx, gridX = gx, gridY = gy)
        }
        _uiState.update {
            it.copy(
                players = finalPlayers.map { p -> p.copy(score = 0, roundBreakdown = com.example.model.RoundScoreBreakdown()) },
                placedPieces = emptyList(),
                coins = initialCoins,
                roundNumber = 1,
                statsRecordedForMatch = false,
            )
        }
        if (state.mode == MatchMode.WIFI_HOST && profileRepo != null) {
            viewModelScope.launch {
                profileRepo.updateWifiRoomStatus(
                    roomCode = state.roomCode,
                    stageId = state.stageId,
                    status = RoomStatus.IN_GAME,
                    playerCount = finalPlayers.size,
                )
            }
        }
        startRoundPartyBox()
    }

    private fun startRoundPartyBox() {
        val allPieces = PieceType.entries
        val box = List(5) { allPieces.random() }
        val resetPlayers = _uiState.value.players.map {
            it.copy(
                draftedPiece = null,
                hasPlacedThisRound = false,
                alive = true,
                finishedRank = 0,
                coinsCollected = 0,
                cursorGridX = 12 + it.slot,
                cursorGridY = 7,
                cursorRotation = 0,
            )
        }
        _uiState.update {
            it.copy(
                phase = RoundPhase.PARTY_BOX,
                phaseTimerSec = 9f,
                partyBoxOptions = box,
                players = resetPlayers,
            )
        }
        broadcastPhaseOverTcp()
        ensureHostLoopRunning()
    }

    fun pickPartyBoxPiece(piece: PieceType) {
        val state = _uiState.value
        if (state.phase != RoundPhase.PARTY_BOX) return
        if (state.mode == MatchMode.WIFI_CLIENT) {
            _uiState.update { s ->
                s.copy(
                    players = s.players.map {
                        if (it.slot == s.localSlot) it.copy(draftedPiece = piece) else it
                    }
                )
            }
            transport.sendClientDraftPick(piece)
            return
        }
        _uiState.update { s ->
            s.copy(
                players = s.players.map {
                    if (it.slot == s.localSlot) it.copy(draftedPiece = piece) else it
                }
            )
        }
    }

    fun moveBuildCursor(dx: Int, dy: Int) {
        val state = _uiState.value
        if (state.phase != RoundPhase.BUILD) return
        _uiState.update { s ->
            s.copy(
                players = s.players.map { p ->
                    if (p.slot == s.localSlot && !p.hasPlacedThisRound) {
                        val pieceW = p.draftedPiece?.widthTiles ?: 1
                        val pieceH = p.draftedPiece?.heightTiles ?: 1
                        val nx = (p.cursorGridX + dx).coerceIn(1, StageCatalog.GRID_COLS - pieceW - 1)
                        val ny = (p.cursorGridY + dy).coerceIn(1, StageCatalog.GRID_ROWS - pieceH - 1)
                        p.copy(cursorGridX = nx, cursorGridY = ny)
                    } else p
                }
            )
        }
    }

    fun setBuildCursorAt(gridX: Int, gridY: Int) {
        val state = _uiState.value
        if (state.phase != RoundPhase.BUILD) return
        _uiState.update { s ->
            s.copy(
                players = s.players.map { p ->
                    if (p.slot == s.localSlot && !p.hasPlacedThisRound) {
                        val pieceW = p.draftedPiece?.widthTiles ?: 1
                        val pieceH = p.draftedPiece?.heightTiles ?: 1
                        p.copy(
                            cursorGridX = gridX.coerceIn(1, StageCatalog.GRID_COLS - pieceW - 1),
                            cursorGridY = gridY.coerceIn(1, StageCatalog.GRID_ROWS - pieceH - 1),
                        )
                    } else p
                }
            )
        }
    }

    fun rotateBuildPiece() {
        val state = _uiState.value
        if (state.phase != RoundPhase.BUILD) return
        _uiState.update { s ->
            s.copy(
                players = s.players.map { p ->
                    if (p.slot == s.localSlot && !p.hasPlacedThisRound) {
                        p.copy(cursorRotation = (p.cursorRotation + 1) % 4)
                    } else p
                }
            )
        }
    }

    fun confirmPlacePiece() {
        val state = _uiState.value
        if (state.phase != RoundPhase.BUILD) return
        val localPlayer = state.players.firstOrNull { it.slot == state.localSlot } ?: return
        if (localPlayer.hasPlacedThisRound) return

        if (state.mode == MatchMode.WIFI_CLIENT) {
            transport.sendClientPiecePlace(
                gridX = localPlayer.cursorGridX,
                gridY = localPlayer.cursorGridY,
                rotation = localPlayer.cursorRotation,
            )
            _uiState.update { s ->
                s.copy(
                    players = s.players.map {
                        if (it.slot == s.localSlot) it.copy(hasPlacedThisRound = true) else it
                    }
                )
            }
            return
        }

        applyPiecePlacement(
            slot = localPlayer.slot,
            gridX = localPlayer.cursorGridX,
            gridY = localPlayer.cursorGridY,
            rotation = localPlayer.cursorRotation,
        )
    }

    private fun applyPiecePlacement(slot: Int, gridX: Int, gridY: Int, rotation: Int) {
        val state = _uiState.value
        val player = state.players.firstOrNull { it.slot == slot } ?: return
        val pieceType = player.draftedPiece ?: PieceType.WOOD_BLOCK
        val stage = StageCatalog.getStage(state.stageId)

        val effW = if (rotation % 2 == 0) pieceType.widthTiles else pieceType.heightTiles
        val effH = if (rotation % 2 == 0) pieceType.heightTiles else pieceType.widthTiles

        if (pieceType.isBomb) {
            val remaining = state.placedPieces.filterNot { existing ->
                abs(existing.gridX - gridX) <= 1 && abs(existing.gridY - gridY) <= 1
            }
            spawnBurst(
                x = (gridX + 0.5f) * StageCatalog.TILE_SIZE,
                y = (gridY + 0.5f) * StageCatalog.TILE_SIZE,
                colorHex = 0xFFFF4D6D,
                count = 14,
            )
            _uiState.update { s ->
                s.copy(
                    placedPieces = remaining,
                    players = s.players.map { if (it.slot == slot) it.copy(hasPlacedThisRound = true) else it },
                )
            }
            broadcastPhaseOverTcp()
            return
        }

        if (StageCatalog.isProtectedZone(stage, gridX, gridY, effW, effH)) {
            return
        }

        val newPiece = PlacedPiece(
            id = "r${state.roundNumber}_s${slot}_${System.nanoTime()}",
            ownerSlot = slot,
            type = pieceType,
            gridX = gridX,
            gridY = gridY,
            rotationQuarter = rotation,
            phaseOffset = Random.nextFloat() * 6.28f,
        )
        _uiState.update { s ->
            s.copy(
                placedPieces = s.placedPieces + newPiece,
                players = s.players.map { if (it.slot == slot) it.copy(hasPlacedThisRound = true) else it },
            )
        }
        broadcastPhaseOverTcp()
    }

    fun advanceFromScoreTally() {
        val state = _uiState.value
        if (state.mode == MatchMode.WIFI_CLIENT) return
        if (state.phase != RoundPhase.SCORE_TALLY) return

        val winner = state.players.maxByOrNull { it.score }
        if (winner != null && winner.score >= state.targetScore) {
            _uiState.update { it.copy(phase = RoundPhase.MATCH_OVER, phaseTimerSec = 0f) }
            broadcastPhaseOverTcp()
        } else {
            _uiState.update { it.copy(roundNumber = it.roundNumber + 1) }
            startRoundPartyBox()
        }
    }

    fun playAgain() {
        if (_uiState.value.mode == MatchMode.WIFI_CLIENT) return
        beginMatch()
    }

    private fun ensureHostLoopRunning() {
        if (matchLoopJob?.isActive == true) return
        matchLoopJob = viewModelScope.launch {
            var tick = 0
            var elapsedRaceSec = 0f
            val dt = 1f / 60f

            while (isActive) {
                val state = _uiState.value
                if (state.mode == MatchMode.NONE || state.phase == RoundPhase.LOBBY || state.phase == RoundPhase.MATCH_OVER) {
                    delay(50)
                    continue
                }

                if (state.mode == MatchMode.WIFI_CLIENT) {
                    // Client runs smooth 60fps local prediction during RACE and pings host periodically
                    if (state.phase == RoundPhase.RACE) {
                        elapsedRaceSec += dt
                        stepClientPrediction(dt, elapsedRaceSec)
                        if (tick % 2 == 0) {
                            val localP = _uiState.value.players.firstOrNull { it.slot == _uiState.value.localSlot }
                            if (localP != null) transport.sendUdpPlayerState(localP, isHost = false)
                        }
                    }
                    if (tick % 90 == 0) {
                        transport.sendClientPing()
                    }
                    stepParticles(dt)
                    tick++
                    delay(16)
                    continue
                }

                // HOST / SOLO AUTHORITATIVE LOOP
                when (state.phase) {
                    RoundPhase.PARTY_BOX -> {
                        val nextTimer = state.phaseTimerSec - dt
                        // Auto-draft for bots after 1.5s
                        if (nextTimer <= 7.5f) {
                            val botNeedsPick = state.players.any { it.isBot && it.draftedPiece == null }
                            if (botNeedsPick) {
                                _uiState.update { s ->
                                    s.copy(
                                        players = s.players.map { p ->
                                            if (p.isBot && p.draftedPiece == null) {
                                                p.copy(draftedPiece = BotAiController.choosePartyBoxPiece(s.partyBoxOptions, s.roundNumber))
                                            } else p
                                        }
                                    )
                                }
                            }
                        }
                        val allPicked = _uiState.value.players.all { it.draftedPiece != null }
                        if (allPicked || nextTimer <= 0f) {
                            val updatedPlayers = _uiState.value.players.map { p ->
                                if (p.draftedPiece == null) p.copy(draftedPiece = state.partyBoxOptions.firstOrNull() ?: PieceType.WOOD_BLOCK)
                                else p
                            }
                            _uiState.update {
                                it.copy(
                                    phase = RoundPhase.BUILD,
                                    phaseTimerSec = 12f,
                                    players = updatedPlayers,
                                )
                            }
                            broadcastPhaseOverTcp()
                        } else {
                            _uiState.update { it.copy(phaseTimerSec = nextTimer) }
                        }
                    }

                    RoundPhase.BUILD -> {
                        val nextTimer = state.phaseTimerSec - dt
                        if (nextTimer <= 10.0f) {
                            val botToPlace = state.players.firstOrNull { it.isBot && !it.hasPlacedThisRound }
                            if (botToPlace != null) {
                                val piece = botToPlace.draftedPiece ?: PieceType.WOOD_BLOCK
                                val (gx, gy) = BotAiController.choosePlacementPosition(
                                    stage = StageCatalog.getStage(state.stageId),
                                    existingPieces = state.placedPieces,
                                    piece = piece,
                                    slot = botToPlace.slot,
                                )
                                applyPiecePlacement(botToPlace.slot, gx, gy, 0)
                            }
                        }
                        val allPlaced = _uiState.value.players.all { it.hasPlacedThisRound }
                        if (allPlaced || nextTimer <= 0f) {
                            prepareCountdown()
                            elapsedRaceSec = 0f
                        } else {
                            _uiState.update { it.copy(phaseTimerSec = nextTimer) }
                        }
                    }

                    RoundPhase.COUNTDOWN -> {
                        val nextTimer = state.phaseTimerSec - dt
                        if (nextTimer <= 0f) {
                            _uiState.update { it.copy(phase = RoundPhase.RACE, phaseTimerSec = 40f) }
                            broadcastPhaseOverTcp()
                        } else {
                            _uiState.update { it.copy(phaseTimerSec = nextTimer) }
                        }
                    }

                    RoundPhase.RACE -> {
                        elapsedRaceSec += dt
                        stepHostRace(dt, elapsedRaceSec, tick)
                    }

                    RoundPhase.SCORE_TALLY -> {
                        val nextTimer = state.phaseTimerSec - dt
                        if (nextTimer <= 0f) {
                            advanceFromScoreTally()
                        } else {
                            _uiState.update { it.copy(phaseTimerSec = nextTimer) }
                        }
                    }

                    RoundPhase.LOBBY, RoundPhase.MATCH_OVER -> Unit
                }

                stepParticles(dt)
                tick++
                delay(16)
            }
        }
    }

    private fun prepareCountdown() {
        val state = _uiState.value
        val stage = StageCatalog.getStage(state.stageId)
        physicsMemories.clear()
        trapKillsThisRound.clear()

        val spawnX = stage.startGridX * StageCatalog.TILE_SIZE + 8f
        val spawnY = stage.startGridY * StageCatalog.TILE_SIZE - PlatformerPhysicsEngine.CAT_H

        val resetCoins = stage.starterCoins.mapIndexed { idx, (gx, gy) ->
            CoinPickup(id = idx, gridX = gx, gridY = gy)
        }
        val resetPieces = state.placedPieces.map { it.copy(crumbleTimer = 0f, isCrumbled = false) }
        val resetPlayers = state.players.mapIndexed { idx, p ->
            p.copy(
                x = spawnX + (idx * 8f),
                y = spawnY,
                vx = 0f,
                vy = 0f,
                facingRight = true,
                animState = CatAnimState.IDLE,
                alive = true,
                finishedRank = 0,
                coinsCollected = 0,
            )
        }
        _uiState.update {
            it.copy(
                phase = RoundPhase.COUNTDOWN,
                phaseTimerSec = 2.4f,
                players = resetPlayers,
                coins = resetCoins,
                placedPieces = resetPieces,
            )
        }
        broadcastPhaseOverTcp()
    }

    private fun stepHostRace(dt: Float, elapsedRaceSec: Float, tick: Int) {
        val state = _uiState.value
        val stage = StageCatalog.getStage(state.stageId)
        val mutablePieces = state.placedPieces.toMutableList()
        val mutableCoins = state.coins.toMutableList()
        val currentFinishers = state.players.count { it.finishedRank > 0 }

        // In Wi-Fi host mode, remote human clients send UDP positions; we simulate local + bots authoritatively
        val inputs = mutableMapOf<Int, CatInputState>()
        inputs[state.localSlot] = localInput
        for (p in state.players) {
            if (p.isBot) {
                inputs[p.slot] = BotAiController.computeBotInput(p, stage, mutablePieces, tick)
            }
        }

        val playersToSimulate = if (state.mode == MatchMode.WIFI_HOST) {
            state.players.filter { it.slot == state.localSlot || it.isBot }
        } else {
            state.players
        }

        val (simulatedPlayers, events) = physicsEngine.stepWorld(
            dt = dt,
            elapsedRaceSec = elapsedRaceSec,
            stage = stage,
            players = playersToSimulate,
            inputs = inputs,
            memories = physicsMemories,
            pieces = mutablePieces,
            coins = mutableCoins,
            currentFinishCount = currentFinishers,
        )

        val mergedPlayers = state.players.map { orig ->
            simulatedPlayers.firstOrNull { it.slot == orig.slot } ?: orig
        }

        // Handle events & particles
        events.jumpedSlots.forEach { slot ->
            mergedPlayers.firstOrNull { it.slot == slot }?.let { p ->
                spawnBurst(p.x + 15f, p.y + 36f, 0xFFFFFFFF, 5)
            }
        }
        events.bouncedSlots.forEach { slot ->
            mergedPlayers.firstOrNull { it.slot == slot }?.let { p ->
                spawnBurst(p.x + 15f, p.y + 36f, 0xFFFFB703, 9)
            }
        }
        events.coinEvents.forEach { (slot, _) ->
            mergedPlayers.firstOrNull { it.slot == slot }?.let { p ->
                spawnBurst(p.x + 15f, p.y + 18f, 0xFFFFD166, 8)
            }
        }
        events.diedEvents.forEach { (victimSlot, killerSlot) ->
            if (killerSlot != null && killerSlot != victimSlot) {
                trapKillsThisRound[killerSlot] = (trapKillsThisRound[killerSlot] ?: 0) + 1
            }
            mergedPlayers.firstOrNull { it.slot == victimSlot }?.let { p ->
                spawnBurst(p.x + 15f, p.y + 18f, 0xFFFF4D6D, 14)
            }
        }
        events.goalSlots.forEach { slot ->
            mergedPlayers.firstOrNull { it.slot == slot }?.let { p ->
                spawnBurst(p.x + 15f, p.y + 12f, 0xFF2EC4B6, 16)
            }
        }

        if (state.mode == MatchMode.WIFI_HOST && tick - lastTransportTick >= 2) {
            lastTransportTick = tick
            mergedPlayers.filter { it.slot == state.localSlot || it.isBot }.forEach { p ->
                transport.sendUdpPlayerState(p, isHost = true)
            }
        }

        val nextTimer = state.phaseTimerSec - dt
        val everyoneDone = mergedPlayers.all { !it.alive || it.finishedRank > 0 }
        if (everyoneDone || nextTimer <= 0f) {
            val scoredPlayers = physicsEngine.computeRoundScores(mergedPlayers, trapKillsThisRound)
            _uiState.update {
                it.copy(
                    phase = RoundPhase.SCORE_TALLY,
                    phaseTimerSec = 5.0f,
                    players = scoredPlayers,
                    placedPieces = mutablePieces,
                    coins = mutableCoins,
                )
            }
            broadcastPhaseOverTcp()
        } else {
            _uiState.update {
                it.copy(
                    phaseTimerSec = nextTimer,
                    players = mergedPlayers,
                    placedPieces = mutablePieces,
                    coins = mutableCoins,
                )
            }
        }
    }

    private fun stepClientPrediction(dt: Float, elapsedRaceSec: Float) {
        val state = _uiState.value
        val localPlayer = state.players.firstOrNull { it.slot == state.localSlot } ?: return
        if (!localPlayer.alive || localPlayer.finishedRank > 0) return

        val stage = StageCatalog.getStage(state.stageId)
        val mutablePieces = state.placedPieces.toMutableList()
        val mutableCoins = state.coins.toMutableList()
        val currentFinishers = state.players.count { it.finishedRank > 0 }

        val (simulated, events) = physicsEngine.stepWorld(
            dt = dt,
            elapsedRaceSec = elapsedRaceSec,
            stage = stage,
            players = listOf(localPlayer),
            inputs = mapOf(localPlayer.slot to localInput),
            memories = physicsMemories,
            pieces = mutablePieces,
            coins = mutableCoins,
            currentFinishCount = currentFinishers,
        )
        val updatedLocal = simulated.firstOrNull() ?: return
        events.jumpedSlots.forEach { _ ->
            spawnBurst(updatedLocal.x + 15f, updatedLocal.y + 36f, 0xFFFFFFFF, 5)
        }
        events.goalSlots.forEach { _ ->
            spawnBurst(updatedLocal.x + 15f, updatedLocal.y + 12f, 0xFF2EC4B6, 16)
        }
        _uiState.update { s ->
            s.copy(
                players = s.players.map { if (it.slot == s.localSlot) updatedLocal else it },
                placedPieces = mutablePieces,
                coins = mutableCoins,
            )
        }
    }

    private fun handleTransportEvent(event: TransportEvent) {
        when (event) {
            is TransportEvent.ClientJoined -> {
                val newPlayer = PlayerMatchState(
                    slot = event.slot,
                    playerId = event.playerId,
                    displayName = event.displayName,
                    catProfile = event.catProfile,
                    isBot = false,
                    isLocal = false,
                )
                _uiState.update { s ->
                    val filtered = s.players.filterNot { it.slot == event.slot }
                    s.copy(players = (filtered + newPlayer).sortedBy { it.slot })
                }
                transport.sendWelcomeToSlot(event.slot, _uiState.value.stageId, _uiState.value.roomCode)
                syncLobbyOverNetwork()
            }

            is TransportEvent.ClientDisconnected -> {
                _uiState.update { s ->
                    s.copy(players = s.players.filterNot { it.slot == event.slot })
                }
                syncLobbyOverNetwork()
            }

            is TransportEvent.WelcomeReceived -> {
                _uiState.update {
                    it.copy(
                        localSlot = event.assignedSlot,
                        stageId = event.stageId,
                        roomCode = event.roomCode,
                        isConnecting = false,
                        lobbyError = null,
                    )
                }
                ensureHostLoopRunning()
            }

            is TransportEvent.LobbyStateReceived -> {
                _uiState.update { s ->
                    s.copy(
                        stageId = event.stageId,
                        players = event.players.map { it.copy(isLocal = it.slot == s.localSlot) },
                        isConnecting = false,
                    )
                }
            }

            is TransportEvent.PhaseSyncReceived -> {
                val localSlot = _uiState.value.localSlot
                if (event.phase == RoundPhase.COUNTDOWN) {
                    physicsMemories.clear()
                }
                _uiState.update { s ->
                    s.copy(
                        phase = event.phase,
                        phaseTimerSec = event.timerSec,
                        roundNumber = event.roundNumber,
                        partyBoxOptions = event.partyBoxOptions,
                        placedPieces = event.placedPieces,
                        players = event.players.map { it.copy(isLocal = it.slot == localSlot) },
                    )
                }
            }

            is TransportEvent.ClientDraftPicked -> {
                _uiState.update { s ->
                    s.copy(
                        players = s.players.map {
                            if (it.slot == event.slot) it.copy(draftedPiece = event.pieceType) else it
                        }
                    )
                }
            }

            is TransportEvent.ClientPiecePlaced -> {
                applyPiecePlacement(event.slot, event.gridX, event.gridY, event.rotation)
            }

            is TransportEvent.UdpPlayerSnapshot -> {
                _uiState.update { s ->
                    if (event.slot == s.localSlot) return@update s
                    s.copy(
                        players = s.players.map { p ->
                            if (p.slot == event.slot) {
                                p.copy(
                                    x = event.x,
                                    y = event.y,
                                    vx = event.vx,
                                    vy = event.vy,
                                    facingRight = event.facingRight,
                                    animState = event.animState,
                                    alive = event.alive,
                                    finishedRank = event.finishedRank,
                                    coinsCollected = event.coinsCollected,
                                )
                            } else p
                        }
                    )
                }
            }

            is TransportEvent.PingMeasured -> {
                _uiState.update { it.copy(pingMs = event.pingMs) }
            }

            is TransportEvent.ConnectionError -> {
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        lobbyError = event.message,
                    )
                }
            }
        }
    }

    private fun syncLobbyOverNetwork() {
        val s = _uiState.value
        if (s.mode == MatchMode.WIFI_HOST) {
            transport.broadcastLobbySync(s.stageId, s.players)
            nsdManager.startAdvertising(
                roomCode = s.roomCode,
                hostName = displayName,
                tcpPort = s.tcpPort,
                udpPort = s.udpPort,
                stageId = s.stageId,
                playerCount = s.players.size,
            )
            if (profileRepo != null) {
                viewModelScope.launch {
                    profileRepo.updateWifiRoomStatus(
                        roomCode = s.roomCode,
                        stageId = s.stageId,
                        status = RoomStatus.WAITING,
                        playerCount = s.players.size,
                    )
                }
            }
        }
    }

    private fun broadcastPhaseOverTcp() {
        val s = _uiState.value
        if (s.mode == MatchMode.WIFI_HOST) {
            transport.broadcastPhaseSync(
                phase = s.phase,
                timerSec = s.phaseTimerSec,
                roundNumber = s.roundNumber,
                partyBoxOptions = s.partyBoxOptions,
                placedPieces = s.placedPieces,
                players = s.players,
            )
        }
    }

    private fun spawnBurst(x: Float, y: Float, colorHex: Long, count: Int) {
        val added = List(count) {
            val angle = Random.nextFloat() * 6.283f
            val speed = 60f + Random.nextFloat() * 190f
            ParticleFx(
                id = particleIdCounter++,
                x = x,
                y = y,
                vx = kotlin.math.cos(angle) * speed,
                vy = kotlin.math.sin(angle) * speed - 40f,
                colorHex = colorHex,
                radius = 4f + Random.nextFloat() * 4f,
                life = 0.45f,
                maxLife = 0.45f,
            )
        }
        _uiState.update { s ->
            s.copy(particles = (s.particles + added).takeLast(72))
        }
    }

    private fun stepParticles(dt: Float) {
        if (_uiState.value.particles.isEmpty()) return
        _uiState.update { s ->
            s.copy(
                particles = s.particles.mapNotNull { pt ->
                    val nextLife = pt.life - dt
                    if (nextLife <= 0f) null
                    else pt.copy(
                        x = pt.x + pt.vx * dt,
                        y = pt.y + pt.vy * dt,
                        vy = pt.vy + 260f * dt,
                        life = nextLife,
                    )
                }
            )
        }
    }

    fun markMatchStatsRecorded() {
        _uiState.update { it.copy(statsRecordedForMatch = true) }
    }

    fun leaveMatch() {
        val prevState = _uiState.value
        matchLoopJob?.cancel()
        matchLoopJob = null
        transport.stopAll()
        nsdManager.stopAdvertising()
        if (prevState.mode == MatchMode.WIFI_HOST && prevState.roomCode.length == 6 && profileRepo != null) {
            viewModelScope.launch {
                profileRepo.updateWifiRoomStatus(
                    roomCode = prevState.roomCode,
                    stageId = prevState.stageId,
                    status = RoomStatus.CLOSED,
                    playerCount = prevState.players.size.coerceIn(1, 4),
                )
            }
        }
        _uiState.value = GameMatchUiState()
    }

    private fun createBotPlayers(startSlot: Int, count: Int, presetOffset: Int = 0): List<PlayerMatchState> {
        val presets = CatProfile.PRESET_CATS
        return (0 until count).map { idx ->
            val cat = presets[(idx + 1 + presetOffset) % presets.size]
            PlayerMatchState(
                slot = startSlot + idx,
                playerId = "bot_${startSlot + idx}",
                displayName = "${cat.name} (Bot)",
                catProfile = cat,
                isBot = true,
                isLocal = false,
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        leaveMatch()
        nsdManager.shutdown()
    }
}
