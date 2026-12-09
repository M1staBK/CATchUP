package com.example.model

enum class PieceType(
    val title: String,
    val widthTiles: Int,
    val heightTiles: Int,
    val isHazard: Boolean,
    val isBomb: Boolean = false,
) {
    WOOD_BLOCK("Wood Plank", 2, 1, false),
    CANDY_LEDGE("Candy Bridge", 3, 1, false),
    BOUNCE_MUSHROOM("Bounce Cap", 1, 1, false),
    CONVEYOR_RIGHT("Turbo Belt ->", 2, 1, false),
    CONVEYOR_LEFT("<- Turbo Belt", 2, 1, false),
    CRUMBLE_BLOCK("Wonder Crumble", 1, 1, false),
    HONEY_PAD("Sticky Honey", 1, 1, false),
    SPIKE_STRIP("Spike Strip", 1, 1, true),
    SAW_BLADE("Spinning Saw", 1, 1, true),
    WONDER_BOMB("Wonder Bomb", 1, 1, false, isBomb = true),
}

data class PlacedPiece(
    val id: String,
    val ownerSlot: Int,
    val type: PieceType,
    val gridX: Int,
    val gridY: Int,
    val rotationQuarter: Int = 0,
    val phaseOffset: Float = 0f,
    val crumbleTimer: Float = 0f,
    val isCrumbled: Boolean = false,
) {
    fun effectiveWidth(): Int = if (rotationQuarter % 2 == 0) type.widthTiles else type.heightTiles
    fun effectiveHeight(): Int = if (rotationQuarter % 2 == 0) type.heightTiles else type.widthTiles
}

enum class RoundPhase {
    LOBBY,
    PARTY_BOX,
    BUILD,
    COUNTDOWN,
    RACE,
    SCORE_TALLY,
    MATCH_OVER,
}

enum class CatAnimState {
    IDLE,
    RUN,
    SPRINT,
    JUMP,
    FALL,
    WALL_SLIDE,
    BONKED,
    GOAL,
}

data class RoundScoreBreakdown(
    val goalPoints: Int = 0,
    val firstBonus: Int = 0,
    val trapKillPoints: Int = 0,
    val coinPoints: Int = 0,
    val tooEasyCanceled: Boolean = false,
) {
    val total: Int get() = if (tooEasyCanceled) coinPoints + trapKillPoints else goalPoints + firstBonus + trapKillPoints + coinPoints
}

data class PlayerMatchState(
    val slot: Int,
    val playerId: String,
    val displayName: String,
    val catProfile: CatProfile,
    val isBot: Boolean = false,
    val isLocal: Boolean = false,
    val connected: Boolean = true,
    val pingMs: Int = 0,
    val score: Int = 0,
    val roundBreakdown: RoundScoreBreakdown = RoundScoreBreakdown(),
    val x: Float = 0f,
    val y: Float = 0f,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val facingRight: Boolean = true,
    val animState: CatAnimState = CatAnimState.IDLE,
    val alive: Boolean = true,
    val finishedRank: Int = 0,
    val coinsCollected: Int = 0,
    val draftedPiece: PieceType? = null,
    val cursorGridX: Int = 10,
    val cursorGridY: Int = 7,
    val cursorRotation: Int = 0,
    val hasPlacedThisRound: Boolean = false,
)

data class CoinPickup(
    val id: Int,
    val gridX: Int,
    val gridY: Int,
    val collectedBySlots: Set<Int> = emptySet(),
)

data class TerrainBlock(
    val gridX: Int,
    val gridY: Int,
    val widthTiles: Int,
    val heightTiles: Int,
    val style: Int = 0,
)

data class StageDefinition(
    val stageId: StageId,
    val startGridX: Int,
    val startGridY: Int,
    val goalGridX: Int,
    val goalGridY: Int,
    val terrain: List<TerrainBlock>,
    val starterCoins: List<Pair<Int, Int>>,
)

data class DiscoveredWifiRoom(
    val roomCode: String,
    val hostName: String,
    val hostIp: String,
    val tcpPort: Int,
    val udpPort: Int,
    val stageId: StageId,
    val playerCount: Int,
    val maxPlayers: Int,
)

data class ParticleFx(
    val id: Long,
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val colorHex: Long,
    val radius: Float,
    val life: Float,
    val maxLife: Float,
)
