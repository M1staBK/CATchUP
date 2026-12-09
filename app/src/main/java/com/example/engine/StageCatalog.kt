package com.example.engine

import com.example.model.StageDefinition
import com.example.model.StageId
import com.example.model.TerrainBlock

object StageCatalog {
    const val GRID_COLS = 28
    const val GRID_ROWS = 15
    const val TILE_SIZE = 48f
    const val WORLD_WIDTH = GRID_COLS * TILE_SIZE   // 1344f
    const val WORLD_HEIGHT = GRID_ROWS * TILE_SIZE  // 720f

    fun getStage(stageId: StageId): StageDefinition = when (stageId) {
        StageId.YARN_MEADOW -> StageDefinition(
            stageId = StageId.YARN_MEADOW,
            startGridX = 2,
            startGridY = 10,
            goalGridX = 24,
            goalGridY = 5,
            terrain = listOf(
                // Start plateau
                TerrainBlock(0, 11, 5, 4, style = 0),
                // Stepping stone island 1
                TerrainBlock(7, 10, 3, 2, style = 1),
                // Central tower for wall-jumps or traps
                TerrainBlock(12, 8, 2, 7, style = 0),
                // High optional shortcut ledge
                TerrainBlock(16, 7, 3, 1, style = 1),
                // Lower safety bridge
                TerrainBlock(16, 11, 4, 2, style = 0),
                // Goal plateau
                TerrainBlock(22, 6, 6, 9, style = 0),
            ),
            starterCoins = listOf(
                8 to 8,
                12 to 6,
                17 to 5,
                18 to 9,
            ),
        )

        StageId.NEON_PIPE_ROOFTOP -> StageDefinition(
            stageId = StageId.NEON_PIPE_ROOFTOP,
            startGridX = 2,
            startGridY = 11,
            goalGridX = 25,
            goalGridY = 4,
            terrain = listOf(
                // Left rooftop
                TerrainBlock(0, 12, 4, 3, style = 0),
                // Twin chimney wall-jump shaft
                TerrainBlock(6, 7, 2, 8, style = 1),
                TerrainBlock(10, 5, 2, 10, style = 1),
                // Mid rooftop deck
                TerrainBlock(14, 9, 4, 6, style = 0),
                // Pipe column
                TerrainBlock(20, 7, 2, 8, style = 1),
                // Goal penthouse
                TerrainBlock(23, 5, 5, 10, style = 0),
            ),
            starterCoins = listOf(
                8 to 5,
                15 to 7,
                20 to 5,
                11 to 3,
            ),
        )

        StageId.CLOUDY_MILKWAY -> StageDefinition(
            stageId = StageId.CLOUDY_MILKWAY,
            startGridX = 2,
            startGridY = 9,
            goalGridX = 25,
            goalGridY = 6,
            terrain = listOf(
                // Start cloud dock
                TerrainBlock(0, 10, 4, 2, style = 0),
                // Floating cloud steps
                TerrainBlock(6, 9, 3, 1, style = 1),
                TerrainBlock(11, 11, 3, 1, style = 1),
                TerrainBlock(12, 6, 3, 1, style = 0),
                TerrainBlock(17, 8, 3, 1, style = 1),
                // Goal sky temple
                TerrainBlock(23, 7, 5, 3, style = 0),
            ),
            starterCoins = listOf(
                7 to 7,
                13 to 4,
                12 to 9,
                18 to 6,
            ),
        )
    }

    fun isProtectedZone(stage: StageDefinition, gridX: Int, gridY: Int, width: Int, height: Int): Boolean {
        val startRangeX = (stage.startGridX - 1)..(stage.startGridX + 2)
        val startRangeY = (stage.startGridY - 2)..(stage.startGridY + 1)
        val goalRangeX = (stage.goalGridX - 1)..(stage.goalGridX + 1)
        val goalRangeY = (stage.goalGridY - 2)..(stage.goalGridY + 1)

        for (dx in 0 until width) {
            for (dy in 0 until height) {
                val cx = gridX + dx
                val cy = gridY + dy
                if (cx in startRangeX && cy in startRangeY) return true
                if (cx in goalRangeX && cy in goalRangeY) return true
                if (stage.terrain.any { t ->
                        cx in t.gridX until (t.gridX + t.widthTiles) &&
                            cy in t.gridY until (t.gridY + t.heightTiles)
                    }) {
                    return true
                }
            }
        }
        return false
    }
}
