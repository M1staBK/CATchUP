package com.example.engine

import com.example.model.PieceType
import com.example.model.PlacedPiece
import com.example.model.PlayerMatchState
import com.example.model.StageDefinition
import kotlin.math.abs
import kotlin.random.Random

object BotAiController {

    fun choosePartyBoxPiece(options: List<PieceType>, roundNumber: Int): PieceType {
        if (options.isEmpty()) return PieceType.WOOD_BLOCK
        val preferred = if (roundNumber <= 1) {
            options.firstOrNull { !it.isHazard && !it.isBomb }
        } else {
            options.random()
        }
        return preferred ?: options.first()
    }

    fun choosePlacementPosition(
        stage: StageDefinition,
        existingPieces: List<PlacedPiece>,
        piece: PieceType,
        slot: Int,
    ): Pair<Int, Int> {
        if (piece.isBomb && existingPieces.isNotEmpty()) {
            val target = existingPieces.random()
            return target.gridX to target.gridY
        }

        val candidates = mutableListOf<Pair<Int, Int>>()
        val minX = (stage.startGridX + 3).coerceAtLeast(3)
        val maxX = (stage.goalGridX - 2).coerceAtMost(StageCatalog.GRID_COLS - piece.widthTiles - 1)
        for (gx in minX..maxX) {
            for (gy in 4..(StageCatalog.GRID_ROWS - 3)) {
                if (StageCatalog.isProtectedZone(stage, gx, gy, piece.widthTiles, piece.heightTiles)) continue
                val overlapsPiece = existingPieces.any { existing ->
                    gx < existing.gridX + existing.effectiveWidth() &&
                        gx + piece.widthTiles > existing.gridX &&
                        gy < existing.gridY + existing.effectiveHeight() &&
                        gy + piece.heightTiles > existing.gridY
                }
                if (!overlapsPiece) {
                    candidates.add(gx to gy)
                }
            }
        }
        return if (candidates.isNotEmpty()) {
            candidates[Random.nextInt(candidates.size)]
        } else {
            (minX + slot * 2).coerceAtMost(maxX) to 8
        }
    }

    fun computeBotInput(
        bot: PlayerMatchState,
        stage: StageDefinition,
        pieces: List<PlacedPiece>,
        tickCount: Int,
    ): CatInputState {
        if (!bot.alive || bot.finishedRank > 0) return CatInputState()

        val goalX = stage.goalGridX * StageCatalog.TILE_SIZE
        val goalY = stage.goalGridY * StageCatalog.TILE_SIZE
        val dx = goalX - bot.x
        val moveDir = when {
            dx > 12f -> 1f
            dx < -12f -> -1f
            else -> 0f
        }

        val botGridX = (bot.x / StageCatalog.TILE_SIZE).toInt()
        val botGridY = (bot.y / StageCatalog.TILE_SIZE).toInt()
        val aheadX = (botGridX + if (moveDir >= 0f) 1 else -1).coerceIn(0, StageCatalog.GRID_COLS - 1)

        // Check if floor exists ahead
        val hasFloorAhead = hasSolidAt(stage, pieces, aheadX, botGridY + 1) ||
            hasSolidAt(stage, pieces, aheadX, botGridY + 2)
        val hasWallAhead = hasSolidAt(stage, pieces, aheadX, botGridY)
        val hazardAhead = pieces.any {
            it.type.isHazard && abs(it.gridX - aheadX) <= 1 && abs(it.gridY - botGridY) <= 1
        }
        val needClimb = bot.y > goalY + 24f

        val shouldJump = (!hasFloorAhead || hasWallAhead || hazardAhead || (needClimb && tickCount % 28 == 0)) &&
            (tickCount % 16 < 10)

        val sprint = !hazardAhead && abs(dx) > 120f

        return CatInputState(
            moveX = moveDir,
            jumpHeld = shouldJump,
            jumpJustPressed = shouldJump && (tickCount % 16 == 0),
            sprintHeld = sprint,
            downHeld = false,
        )
    }

    private fun hasSolidAt(
        stage: StageDefinition,
        pieces: List<PlacedPiece>,
        gx: Int,
        gy: Int,
    ): Boolean {
        if (stage.terrain.any {
                gx in it.gridX until (it.gridX + it.widthTiles) &&
                    gy in it.gridY until (it.gridY + it.heightTiles)
            }) return true
        return pieces.any {
            !it.type.isHazard && !it.type.isBomb && !it.isCrumbled &&
                gx in it.gridX until (it.gridX + it.effectiveWidth()) &&
                gy in it.gridY until (it.gridY + it.effectiveHeight())
        }
    }
}
