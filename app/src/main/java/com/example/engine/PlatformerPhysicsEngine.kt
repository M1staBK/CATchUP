package com.example.engine

import com.example.model.CatAnimState
import com.example.model.CoinPickup
import com.example.model.PieceType
import com.example.model.PlacedPiece
import com.example.model.PlayerMatchState
import com.example.model.RoundScoreBreakdown
import com.example.model.StageDefinition
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class CatInputState(
    val moveX: Float = 0f,       // -1f..1f
    val jumpHeld: Boolean = false,
    val jumpJustPressed: Boolean = false,
    val sprintHeld: Boolean = false,
    val downHeld: Boolean = false,
)

data class PlayerPhysicsMemory(
    var coyoteTimer: Float = 0f,
    var jumpBufferTimer: Float = 0f,
    var wallSide: Int = 0,          // -1 left wall, +1 right wall, 0 none
    var wallCoyoteTimer: Float = 0f,
    var onGround: Boolean = false,
    var prevJumpHeld: Boolean = false,
    var onHoney: Boolean = false,
    var conveyorPush: Float = 0f,
)

data class PhysicsStepEvents(
    val jumpedSlots: List<Int> = emptyList(),
    val bouncedSlots: List<Int> = emptyList(),
    val diedEvents: List<Pair<Int, Int?>> = emptyList(), // victimSlot to killerOwnerSlot
    val goalSlots: List<Int> = emptyList(),
    val coinEvents: List<Pair<Int, Int>> = emptyList(),   // slot to coinId
)

class PlatformerPhysicsEngine {

    companion object {
        const val CAT_W = 30f
        const val CAT_H = 38f

        const val GRAVITY = 1520f
        const val MAX_FALL = 780f
        const val WALL_SLIDE_SPEED = 165f
        const val HONEY_WALL_SLIDE_SPEED = 65f

        const val RUN_SPEED = 290f
        const val SPRINT_SPEED = 415f
        const val HONEY_SPEED_MULT = 0.52f

        const val GROUND_ACCEL = 2250f
        const val GROUND_DECEL = 2500f
        const val AIR_ACCEL = 1550f
        const val AIR_DECEL = 620f

        const val JUMP_VEL = -565f
        const val WALL_JUMP_VX = 345f
        const val WALL_JUMP_VY = -540f
        const val BOUNCE_VEL = -775f
        const val CONVEYOR_SPEED = 145f

        const val COYOTE_MAX = 0.11f
        const val JUMP_BUFFER_MAX = 0.12f
        const val WALL_COYOTE_MAX = 0.10f
    }

    private data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float)

    private fun overlaps(a: Rect, b: Rect): Boolean =
        a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top

    fun stepWorld(
        dt: Float,
        elapsedRaceSec: Float,
        stage: StageDefinition,
        players: List<PlayerMatchState>,
        inputs: Map<Int, CatInputState>,
        memories: MutableMap<Int, PlayerPhysicsMemory>,
        pieces: MutableList<PlacedPiece>,
        coins: MutableList<CoinPickup>,
        currentFinishCount: Int,
    ): Pair<List<PlayerMatchState>, PhysicsStepEvents> {
        // 1. Update crumble blocks
        for (i in pieces.indices) {
            val p = pieces[i]
            if (p.type == PieceType.CRUMBLE_BLOCK) {
                if (p.isCrumbled) {
                    val nextT = p.crumbleTimer - dt
                    pieces[i] = if (nextT <= 0f) {
                        p.copy(isCrumbled = false, crumbleTimer = 0f)
                    } else {
                        p.copy(crumbleTimer = nextT)
                    }
                } else if (p.crumbleTimer > 0f) {
                    val nextT = p.crumbleTimer - dt
                    pieces[i] = if (nextT <= 0f) {
                        p.copy(isCrumbled = true, crumbleTimer = 3.0f)
                    } else {
                        p.copy(crumbleTimer = nextT)
                    }
                }
            }
        }

        // Build solid colliders list
        val solidRects = ArrayList<Pair<Rect, PlacedPiece?>>(stage.terrain.size + pieces.size)
        for (t in stage.terrain) {
            solidRects.add(
                Rect(
                    left = t.gridX * StageCatalog.TILE_SIZE,
                    top = t.gridY * StageCatalog.TILE_SIZE,
                    right = (t.gridX + t.widthTiles) * StageCatalog.TILE_SIZE,
                    bottom = (t.gridY + t.heightTiles) * StageCatalog.TILE_SIZE,
                ) to null
            )
        }
        for (p in pieces) {
            if (!p.type.isHazard && !p.type.isBomb && !p.isCrumbled) {
                solidRects.add(pieceRect(p, elapsedRaceSec) to p)
            }
        }

        val jumpedSlots = mutableListOf<Int>()
        val bouncedSlots = mutableListOf<Int>()
        val diedEvents = mutableListOf<Pair<Int, Int?>>()
        val goalSlots = mutableListOf<Int>()
        val coinEvents = mutableListOf<Pair<Int, Int>>()
        var finishCounter = currentFinishCount

        val updatedPlayers = players.map { player ->
            if (!player.alive || player.finishedRank > 0) {
                return@map player
            }
            val mem = memories.getOrPut(player.slot) { PlayerPhysicsMemory() }
            val input = inputs[player.slot] ?: CatInputState()

            val justPressed = input.jumpJustPressed || (input.jumpHeld && !mem.prevJumpHeld)
            val justReleased = !input.jumpHeld && mem.prevJumpHeld
            mem.prevJumpHeld = input.jumpHeld

            if (justPressed) {
                mem.jumpBufferTimer = JUMP_BUFFER_MAX
            } else {
                mem.jumpBufferTimer = max(0f, mem.jumpBufferTimer - dt)
            }

            if (mem.onGround) {
                mem.coyoteTimer = COYOTE_MAX
            } else {
                mem.coyoteTimer = max(0f, mem.coyoteTimer - dt)
            }

            if (mem.wallSide != 0) {
                mem.wallCoyoteTimer = WALL_COYOTE_MAX
            } else {
                mem.wallCoyoteTimer = max(0f, mem.wallCoyoteTimer - dt)
            }

            var x = player.x
            var y = player.y
            var vx = player.vx
            var vy = player.vy
            var facingRight = player.facingRight

            // Horizontal movement
            val baseMaxSpeed = if (input.sprintHeld) SPRINT_SPEED else RUN_SPEED
            val maxSpeed = if (mem.onHoney) baseMaxSpeed * HONEY_SPEED_MULT else baseMaxSpeed
            val targetVx = input.moveX.coerceIn(-1f, 1f) * maxSpeed + mem.conveyorPush

            val accel = if (mem.onGround) GROUND_ACCEL else AIR_ACCEL
            val decel = if (mem.onGround) GROUND_DECEL else AIR_DECEL
            vx = if (abs(input.moveX) > 0.05f) {
                facingRight = input.moveX > 0f
                moveToward(vx, targetVx, accel * dt)
            } else {
                moveToward(vx, mem.conveyorPush, decel * dt)
            }

            // Jump / Wall-jump execution
            var didJump = false
            if (mem.jumpBufferTimer > 0f) {
                if (mem.coyoteTimer > 0f) {
                    vy = JUMP_VEL
                    mem.coyoteTimer = 0f
                    mem.jumpBufferTimer = 0f
                    mem.onGround = false
                    didJump = true
                    jumpedSlots.add(player.slot)
                } else if (mem.wallCoyoteTimer > 0f && mem.wallSide != 0) {
                    vx = -mem.wallSide * WALL_JUMP_VX
                    vy = WALL_JUMP_VY
                    facingRight = mem.wallSide < 0
                    mem.wallCoyoteTimer = 0f
                    mem.jumpBufferTimer = 0f
                    mem.wallSide = 0
                    didJump = true
                    jumpedSlots.add(player.slot)
                }
            }

            // Variable jump height cut
            if (justReleased && vy < -120f) {
                vy *= 0.52f
            }

            // Gravity & wall-slide cap
            vy += GRAVITY * dt
            val maxFallCap = if (!mem.onGround && mem.wallSide != 0 && vy > 0f && !input.downHeld) {
                if (mem.onHoney) HONEY_WALL_SLIDE_SPEED else WALL_SLIDE_SPEED
            } else {
                MAX_FALL
            }
            vy = min(vy, maxFallCap)

            // --- Axis X Move & Resolve ---
            x += vx * dt
            x = x.coerceIn(0f, StageCatalog.WORLD_WIDTH - CAT_W)
            var catBox = Rect(x, y, x + CAT_W, y + CAT_H)
            var hitWallSide = 0
            var touchedHoneySide = false

            for ((rect, piece) in solidRects) {
                if (overlaps(catBox, rect)) {
                    if (vx > 0f) {
                        x = rect.left - CAT_W
                        vx = 0f
                        if (input.moveX > 0.1f) hitWallSide = 1
                    } else if (vx < 0f) {
                        x = rect.right
                        vx = 0f
                        if (input.moveX < -0.1f) hitWallSide = -1
                    }
                    if (piece?.type == PieceType.HONEY_PAD) {
                        touchedHoneySide = true
                    }
                    catBox = Rect(x, y, x + CAT_W, y + CAT_H)
                }
            }

            // Also check tiny 2px probe for wall slide
            if (hitWallSide == 0 && !mem.onGround && abs(input.moveX) > 0.1f) {
                val probe = if (input.moveX > 0f) {
                    Rect(x + CAT_W, y + 4f, x + CAT_W + 3f, y + CAT_H - 4f)
                } else {
                    Rect(x - 3f, y + 4f, x, y + CAT_H - 4f)
                }
                for ((rect, piece) in solidRects) {
                    if (overlaps(probe, rect)) {
                        hitWallSide = if (input.moveX > 0f) 1 else -1
                        if (piece?.type == PieceType.HONEY_PAD) touchedHoneySide = true
                        break
                    }
                }
            }
            mem.wallSide = if (didJump) 0 else hitWallSide

            // --- Axis Y Move & Resolve ---
            y += vy * dt
            catBox = Rect(x, y, x + CAT_W, y + CAT_H)
            var landedOnGround = false
            var landedHoney = touchedHoneySide
            var landedConveyor = 0f
            var bounced = false

            for ((rect, piece) in solidRects) {
                if (overlaps(catBox, rect)) {
                    if (vy >= 0f) {
                        y = rect.top - CAT_H
                        if (piece?.type == PieceType.BOUNCE_MUSHROOM) {
                            vy = BOUNCE_VEL
                            landedOnGround = false
                            bounced = true
                            bouncedSlots.add(player.slot)
                        } else {
                            vy = 0f
                            landedOnGround = true
                            if (piece != null) {
                                when (piece.type) {
                                    PieceType.CONVEYOR_RIGHT -> landedConveyor = CONVEYOR_SPEED
                                    PieceType.CONVEYOR_LEFT -> landedConveyor = -CONVEYOR_SPEED
                                    PieceType.HONEY_PAD -> landedHoney = true
                                    PieceType.CRUMBLE_BLOCK -> {
                                        val idx = pieces.indexOfFirst { it.id == piece.id }
                                        if (idx >= 0 && pieces[idx].crumbleTimer == 0f && !pieces[idx].isCrumbled) {
                                            pieces[idx] = pieces[idx].copy(crumbleTimer = 0.55f)
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    } else if (vy < 0f) {
                        y = rect.bottom
                        vy = 0f
                    }
                    catBox = Rect(x, y, x + CAT_W, y + CAT_H)
                }
            }

            mem.onGround = landedOnGround && !bounced
            mem.onHoney = landedHoney
            mem.conveyorPush = landedConveyor

            // Fall out of bounds
            if (y > StageCatalog.WORLD_HEIGHT + 40f) {
                diedEvents.add(player.slot to null)
                return@map player.copy(
                    x = x,
                    y = y,
                    vx = 0f,
                    vy = 0f,
                    alive = false,
                    animState = CatAnimState.BONKED,
                )
            }

            // Hazard collision (slightly inset hurtbox for fair platformer feel)
            val hurtBox = Rect(x + 5f, y + 6f, x + CAT_W - 5f, y + CAT_H - 4f)
            for (p in pieces) {
                if (!p.type.isHazard) continue
                val hazardRect = hazardRect(p, elapsedRaceSec)
                if (overlaps(hurtBox, hazardRect)) {
                    diedEvents.add(player.slot to p.ownerSlot)
                    return@map player.copy(
                        x = x,
                        y = y,
                        vx = 0f,
                        vy = -260f,
                        alive = false,
                        animState = CatAnimState.BONKED,
                    )
                }
            }

            // Coin pickups
            var newCoinsCount = player.coinsCollected
            for (ci in coins.indices) {
                val coin = coins[ci]
                if (player.slot !in coin.collectedBySlots) {
                    val cx = coin.gridX * StageCatalog.TILE_SIZE + 10f
                    val cy = coin.gridY * StageCatalog.TILE_SIZE + 10f
                    val coinRect = Rect(cx, cy, cx + 28f, cy + 28f)
                    if (overlaps(catBox, coinRect)) {
                        coins[ci] = coin.copy(collectedBySlots = coin.collectedBySlots + player.slot)
                        newCoinsCount += 1
                        coinEvents.add(player.slot to coin.id)
                    }
                }
            }

            // Goal Flag collision
            val goalLeft = stage.goalGridX * StageCatalog.TILE_SIZE + 4f
            val goalTop = (stage.goalGridY - 1) * StageCatalog.TILE_SIZE + 6f
            val goalRect = Rect(goalLeft, goalTop, goalLeft + 44f, goalTop + 86f)
            if (overlaps(catBox, goalRect)) {
                finishCounter += 1
                goalSlots.add(player.slot)
                return@map player.copy(
                    x = x,
                    y = y,
                    vx = 0f,
                    vy = 0f,
                    facingRight = facingRight,
                    animState = CatAnimState.GOAL,
                    finishedRank = finishCounter,
                    coinsCollected = newCoinsCount,
                )
            }

            // Animation state
            val anim = when {
                !mem.onGround && mem.wallSide != 0 && vy > 0f -> CatAnimState.WALL_SLIDE
                !mem.onGround && vy < 0f -> CatAnimState.JUMP
                !mem.onGround -> CatAnimState.FALL
                abs(vx - mem.conveyorPush) > RUN_SPEED * 1.05f -> CatAnimState.SPRINT
                abs(vx - mem.conveyorPush) > 25f -> CatAnimState.RUN
                else -> CatAnimState.IDLE
            }

            player.copy(
                x = x,
                y = y,
                vx = vx,
                vy = vy,
                facingRight = facingRight,
                animState = anim,
                coinsCollected = newCoinsCount,
            )
        }

        return updatedPlayers to PhysicsStepEvents(
            jumpedSlots = jumpedSlots,
            bouncedSlots = bouncedSlots,
            diedEvents = diedEvents,
            goalSlots = goalSlots,
            coinEvents = coinEvents,
        )
    }

    private fun pieceRect(piece: PlacedPiece, elapsedSec: Float): Rect {
        val left = piece.gridX * StageCatalog.TILE_SIZE
        val top = piece.gridY * StageCatalog.TILE_SIZE
        val right = left + piece.effectiveWidth() * StageCatalog.TILE_SIZE
        val bottom = top + piece.effectiveHeight() * StageCatalog.TILE_SIZE
        return Rect(left, top, right, bottom)
    }

    private fun hazardRect(piece: PlacedPiece, elapsedSec: Float): Rect {
        return when (piece.type) {
            PieceType.SAW_BLADE -> {
                val offset = sin(elapsedSec * 2.5f + piece.phaseOffset) * StageCatalog.TILE_SIZE * 1.15f
                val cx = (piece.gridX + 0.5f) * StageCatalog.TILE_SIZE + offset
                val cy = (piece.gridY + 0.5f) * StageCatalog.TILE_SIZE
                Rect(cx - 18f, cy - 18f, cx + 18f, cy + 18f)
            }
            PieceType.SPIKE_STRIP -> {
                val left = piece.gridX * StageCatalog.TILE_SIZE + 5f
                val top = piece.gridY * StageCatalog.TILE_SIZE + 14f
                Rect(left, top, left + StageCatalog.TILE_SIZE - 10f, piece.gridY * StageCatalog.TILE_SIZE + StageCatalog.TILE_SIZE)
            }
            else -> pieceRect(piece, elapsedSec)
        }
    }

    fun computeRoundScores(
        players: List<PlayerMatchState>,
        trapKillsBySlot: Map<Int, Int>,
    ): List<PlayerMatchState> {
        val finishers = players.filter { it.finishedRank > 0 }
        val everyoneFinished = players.size > 1 && finishers.size == players.size

        return players.map { p ->
            val reachedGoal = p.finishedRank > 0
            val isFirst = p.finishedRank == 1
            val goalPts = if (reachedGoal && !everyoneFinished) 100 else 0
            val firstPts = if (isFirst && !everyoneFinished) 25 else 0
            val killPts = (trapKillsBySlot[p.slot] ?: 0) * 15
            val coinPts = p.coinsCollected * 10
            val breakdown = RoundScoreBreakdown(
                goalPoints = goalPts,
                firstBonus = firstPts,
                trapKillPoints = killPts,
                coinPoints = coinPts,
                tooEasyCanceled = everyoneFinished && reachedGoal,
            )
            p.copy(
                score = p.score + breakdown.total,
                roundBreakdown = breakdown,
            )
        }
    }

    private fun moveToward(current: Float, target: Float, maxDelta: Float): Float {
        return when {
            current < target -> min(current + maxDelta, target)
            current > target -> max(current - maxDelta, target)
            else -> target
        }
    }
}
