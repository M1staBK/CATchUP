package com.example.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.engine.PlatformerPhysicsEngine
import com.example.engine.StageCatalog
import com.example.model.PieceType
import com.example.model.PlacedPiece
import com.example.model.RoundPhase
import com.example.model.StageId
import com.example.viewmodel.GameMatchUiState
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GameArenaCanvas(
    uiState: GameMatchUiState,
    onGridTapPlace: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var animClock by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            animClock += 0.016f
            delay(16)
        }
    }

    val stage = remember(uiState.stageId) { StageCatalog.getStage(uiState.stageId) }

    Box(modifier = modifier.fillMaxSize()) {
        // Stage parallax art backdrop
        when (uiState.stageId) {
            StageId.YARN_MEADOW -> {
                Image(
                    painter = painterResource(id = R.drawable.img_wonder_meadow_bg),
                    contentDescription = "Yarn Meadows Wonder backdrop",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alpha = 0.85f,
                )
            }
            StageId.NEON_PIPE_ROOFTOP -> {
                Image(
                    painter = painterResource(id = R.drawable.img_wonder_rooftop_bg),
                    contentDescription = "Pipe Rooftops Wonder backdrop",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alpha = 0.88f,
                )
            }
            StageId.CLOUDY_MILKWAY -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF4CC9F0), Color(0xFFBDE0FE), Color(0xFFFFF8EC))
                            )
                        )
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(uiState.phase, uiState.localSlot) {
                    detectTapGestures { offset ->
                        if (uiState.phase == RoundPhase.BUILD) {
                            val scaleX = size.width / StageCatalog.WORLD_WIDTH
                            val scaleY = size.height / StageCatalog.WORLD_HEIGHT
                            val scale = minOf(scaleX, scaleY)
                            val offsetX = (size.width - StageCatalog.WORLD_WIDTH * scale) / 2f
                            val offsetY = (size.height - StageCatalog.WORLD_HEIGHT * scale) / 2f
                            val wx = (offset.x - offsetX) / scale
                            val wy = (offset.y - offsetY) / scale
                            val gx = (wx / StageCatalog.TILE_SIZE).toInt()
                            val gy = (wy / StageCatalog.TILE_SIZE).toInt()
                            if (gx in 1 until StageCatalog.GRID_COLS - 1 && gy in 1 until StageCatalog.GRID_ROWS - 1) {
                                onGridTapPlace(gx, gy)
                            }
                        }
                    }
                }
        ) {
            val scaleX = size.width / StageCatalog.WORLD_WIDTH
            val scaleY = size.height / StageCatalog.WORLD_HEIGHT
            val worldScale = minOf(scaleX, scaleY)
            val offsetX = (size.width - StageCatalog.WORLD_WIDTH * worldScale) / 2f
            val offsetY = (size.height - StageCatalog.WORLD_HEIGHT * worldScale) / 2f

            withTransform({
                translate(left = offsetX, top = offsetY)
                scale(scaleX = worldScale, scaleY = worldScale, pivot = Offset.Zero)
            }) {
                // Soft grid guide during Build phase
                if (uiState.phase == RoundPhase.BUILD) {
                    drawBuildGrid()
                }

                // Terrain blocks
                stage.terrain.forEach { block ->
                    drawWonderTerrain(
                        left = block.gridX * StageCatalog.TILE_SIZE,
                        top = block.gridY * StageCatalog.TILE_SIZE,
                        width = block.widthTiles * StageCatalog.TILE_SIZE,
                        height = block.heightTiles * StageCatalog.TILE_SIZE,
                        stageId = uiState.stageId,
                        style = block.style,
                    )
                }

                // Start mat & Golden Fish Flag
                drawStartMat(
                    gx = stage.startGridX,
                    gy = stage.startGridY,
                )
                drawGoldenFishGoal(
                    gx = stage.goalGridX,
                    gy = stage.goalGridY,
                    animTime = animClock,
                )

                // Coins
                uiState.coins.forEach { coin ->
                    val localCollected = uiState.localSlot in coin.collectedBySlots
                    if (!localCollected) {
                        drawWonderCoin(
                            cx = (coin.gridX + 0.5f) * StageCatalog.TILE_SIZE,
                            cy = (coin.gridY + 0.5f) * StageCatalog.TILE_SIZE,
                            animTime = animClock + coin.id,
                        )
                    }
                }

                // Placed pieces & traps
                uiState.placedPieces.forEach { piece ->
                    drawPlacedPiece(piece, animClock)
                }

                // Build-phase ghost cursors
                if (uiState.phase == RoundPhase.BUILD) {
                    uiState.players.forEach { player ->
                        if (!player.hasPlacedThisRound && player.draftedPiece != null) {
                            val isInvalid = StageCatalog.isProtectedZone(
                                stage,
                                player.cursorGridX,
                                player.cursorGridY,
                                player.draftedPiece.widthTiles,
                                player.draftedPiece.heightTiles,
                            )
                            drawBuildCursorGhost(
                                pieceType = player.draftedPiece,
                                gx = player.cursorGridX,
                                gy = player.cursorGridY,
                                rotation = player.cursorRotation,
                                isLocal = player.slot == uiState.localSlot,
                                isInvalid = isInvalid,
                            )
                        }
                    }
                }

                // Cats (during Countdown, Race, or Score Tally)
                if (uiState.phase == RoundPhase.COUNTDOWN ||
                    uiState.phase == RoundPhase.RACE ||
                    uiState.phase == RoundPhase.SCORE_TALLY
                ) {
                    uiState.players.forEach { player ->
                        val catCenterX = player.x + PlatformerPhysicsEngine.CAT_W / 2f
                        val catBottomY = player.y + PlatformerPhysicsEngine.CAT_H
                        drawModularCat(
                            cat = player.catProfile,
                            centerX = catCenterX,
                            bottomY = catBottomY,
                            scale = 0.85f,
                            facingRight = player.facingRight,
                            animState = player.animState,
                            animTime = animClock + player.slot * 0.7f,
                            alpha = if (player.alive) 1f else 0.35f,
                        )
                        // Slot indicator pip above cat
                        val pipColor = when (player.slot) {
                            0 -> Color(0xFFFF4D6D)
                            1 -> Color(0xFF3A86FF)
                            2 -> Color(0xFF2EC4B6)
                            else -> Color(0xFFFFB703)
                        }
                        drawCircle(
                            color = pipColor,
                            radius = 5f,
                            center = Offset(catCenterX, player.y - 16f),
                        )
                        drawCircle(
                            color = Color(0xFF24163D),
                            radius = 5f,
                            center = Offset(catCenterX, player.y - 16f),
                            style = Stroke(width = 1.6f),
                        )
                    }
                }

                // Particle FX
                uiState.particles.forEach { pt ->
                    val alpha = (pt.life / pt.maxLife).coerceIn(0f, 1f)
                    drawCircle(
                        color = Color(pt.colorHex).copy(alpha = alpha),
                        radius = pt.radius * (0.5f + alpha * 0.5f),
                        center = Offset(pt.x, pt.y),
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawBuildGrid() {
    val gridColor = Color(0xFF24163D).copy(alpha = 0.14f)
    for (c in 0..StageCatalog.GRID_COLS) {
        val x = c * StageCatalog.TILE_SIZE
        drawLine(gridColor, Offset(x, 0f), Offset(x, StageCatalog.WORLD_HEIGHT), strokeWidth = 1f)
    }
    for (r in 0..StageCatalog.GRID_ROWS) {
        val y = r * StageCatalog.TILE_SIZE
        drawLine(gridColor, Offset(0f, y), Offset(StageCatalog.WORLD_WIDTH, y), strokeWidth = 1f)
    }
}

private fun DrawScope.drawWonderTerrain(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    stageId: StageId,
    style: Int,
) {
    val (bodyColor, capColor) = when (stageId) {
        StageId.YARN_MEADOW -> if (style == 0) Color(0xFFF4A261) to Color(0xFF2EC4B6) else Color(0xFFE76F51) to Color(0xFFFFB703)
        StageId.NEON_PIPE_ROOFTOP -> if (style == 0) Color(0xFF4A3B69) to Color(0xFFFF4D6D) else Color(0xFF2EC4B6) to Color(0xFF90E0EF)
        StageId.CLOUDY_MILKWAY -> if (style == 0) Color(0xFFFFFFFF) to Color(0xFFFFB703) else Color(0xFFE0FBFC) to Color(0xFF3A86FF)
    }
    val outline = Color(0xFF24163D)
    drawRoundRect(
        color = bodyColor,
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(12f, 12f),
    )
    drawRoundRect(
        color = capColor,
        topLeft = Offset(left, top),
        size = Size(width, minOf(16f, height)),
        cornerRadius = CornerRadius(12f, 12f),
    )
    drawRoundRect(
        color = outline,
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(12f, 12f),
        style = Stroke(width = 3f),
    )
}

private fun DrawScope.drawStartMat(gx: Int, gy: Int) {
    val x = gx * StageCatalog.TILE_SIZE
    val y = gy * StageCatalog.TILE_SIZE - 10f
    drawRoundRect(
        color = Color(0xFFFF4D6D),
        topLeft = Offset(x, y),
        size = Size(StageCatalog.TILE_SIZE * 1.4f, 10f),
        cornerRadius = CornerRadius(5f, 5f),
    )
    drawRoundRect(
        color = Color(0xFF24163D),
        topLeft = Offset(x, y),
        size = Size(StageCatalog.TILE_SIZE * 1.4f, 10f),
        cornerRadius = CornerRadius(5f, 5f),
        style = Stroke(width = 2.2f),
    )
}

private fun DrawScope.drawGoldenFishGoal(gx: Int, gy: Int, animTime: Float) {
    val baseX = (gx + 0.5f) * StageCatalog.TILE_SIZE
    val baseY = (gy + 1) * StageCatalog.TILE_SIZE
    val topY = baseY - 88f
    val bob = sin(animTime * 4f) * 3.5f

    // Pole
    drawLine(
        color = Color(0xFF24163D),
        start = Offset(baseX, baseY),
        end = Offset(baseX, topY),
        strokeWidth = 6f,
        cap = StrokeCap.Round,
    )
    drawCircle(Color(0xFFFFB703), radius = 7f, center = Offset(baseX, topY))
    drawCircle(Color(0xFF24163D), radius = 7f, center = Offset(baseX, topY), style = Stroke(width = 2.2f))

    // Waving Golden Fish Banner
    val flagPath = Path().apply {
        moveTo(baseX + 2f, topY + 10f)
        lineTo(baseX + 38f, topY + 20f + bob)
        lineTo(baseX + 2f, topY + 38f)
        close()
    }
    drawPath(flagPath, color = Color(0xFFFFB703))
    drawPath(flagPath, color = Color(0xFF24163D), style = Stroke(width = 2.4f, join = StrokeJoin.Round))
    drawCircle(Color(0xFFFF4D6D), radius = 4f, center = Offset(baseX + 16f, topY + 23f + bob * 0.4f))
}

private fun DrawScope.drawWonderCoin(cx: Float, cy: Float, animTime: Float) {
    val bob = sin(animTime * 4.5f) * 4f
    val stretchX = (0.65f + 0.35f * abs(cos(animTime * 3.5f)))
    val r = 13f
    drawOval(
        color = Color(0xFFFFB703),
        topLeft = Offset(cx - r * stretchX, cy - r + bob),
        size = Size(r * 2f * stretchX, r * 2f),
    )
    drawOval(
        color = Color(0xFF24163D),
        topLeft = Offset(cx - r * stretchX, cy - r + bob),
        size = Size(r * 2f * stretchX, r * 2f),
        style = Stroke(width = 2.2f),
    )
    drawOval(
        color = Color(0xFFFFE082),
        topLeft = Offset(cx - r * 0.45f * stretchX, cy - r * 0.55f + bob),
        size = Size(r * 0.9f * stretchX, r * 1.1f),
    )
}

private fun DrawScope.drawPlacedPiece(piece: PlacedPiece, animTime: Float) {
    if (piece.isCrumbled) return
    val left = piece.gridX * StageCatalog.TILE_SIZE
    val top = piece.gridY * StageCatalog.TILE_SIZE
    val w = piece.effectiveWidth() * StageCatalog.TILE_SIZE
    val h = piece.effectiveHeight() * StageCatalog.TILE_SIZE
    val outline = Color(0xFF24163D)

    when (piece.type) {
        PieceType.WOOD_BLOCK -> {
            drawRoundRect(Color(0xFFD4A373), Offset(left, top), Size(w, h), CornerRadius(8f, 8f))
            drawLine(Color(0xFF8B5E3C), Offset(left + 6f, top + h * 0.5f), Offset(left + w - 6f, top + h * 0.5f), strokeWidth = 2.5f)
            drawRoundRect(outline, Offset(left, top), Size(w, h), CornerRadius(8f, 8f), style = Stroke(width = 2.5f))
        }
        PieceType.CANDY_LEDGE -> {
            drawRoundRect(Color(0xFFFF8FA3), Offset(left, top), Size(w, h), CornerRadius(14f, 14f))
            drawRoundRect(Color.White.copy(alpha = 0.65f), Offset(left + 8f, top + 5f), Size(w - 16f, 8f), CornerRadius(4f, 4f))
            drawRoundRect(outline, Offset(left, top), Size(w, h), CornerRadius(14f, 14f), style = Stroke(width = 2.6f))
        }
        PieceType.BOUNCE_MUSHROOM -> {
            val springH = 14f
            drawRoundRect(Color(0xFFFFF8EC), Offset(left + 12f, top + h - springH), Size(w - 24f, springH), CornerRadius(4f, 4f))
            drawRoundRect(outline, Offset(left + 12f, top + h - springH), Size(w - 24f, springH), CornerRadius(4f, 4f), style = Stroke(width = 2f))
            drawOval(Color(0xFFFF4D6D), Offset(left + 2f, top + 4f), Size(w - 4f, h - 14f))
            drawCircle(Color.White, radius = 4.5f, center = Offset(left + w * 0.35f, top + 16f))
            drawCircle(Color.White, radius = 3.5f, center = Offset(left + w * 0.68f, top + 18f))
            drawOval(outline, Offset(left + 2f, top + 4f), Size(w - 4f, h - 14f), style = Stroke(width = 2.5f))
        }
        PieceType.CONVEYOR_RIGHT, PieceType.CONVEYOR_LEFT -> {
            drawRoundRect(Color(0xFF3A86FF), Offset(left, top), Size(w, h), CornerRadius(12f, 12f))
            drawRoundRect(outline, Offset(left, top), Size(w, h), CornerRadius(12f, 12f), style = Stroke(width = 2.5f))
            val dir = if (piece.type == PieceType.CONVEYOR_RIGHT) 1f else -1f
            val shift = ((animTime * 48f * dir) % 24f + 24f) % 24f
            for (i in 0..3) {
                val cx = left + 12f + ((i * 22f + shift) % (w - 20f))
                val cy = top + h * 0.5f
                drawLine(Color.White, Offset(cx - 5f * dir, cy - 5f), Offset(cx + 4f * dir, cy), strokeWidth = 2.6f, cap = StrokeCap.Round)
                drawLine(Color.White, Offset(cx - 5f * dir, cy + 5f), Offset(cx + 4f * dir, cy), strokeWidth = 2.6f, cap = StrokeCap.Round)
            }
        }
        PieceType.CRUMBLE_BLOCK -> {
            val shake = if (piece.crumbleTimer > 0f) sin(animTime * 55f) * 3f else 0f
            drawRoundRect(Color(0xFFFFE082), Offset(left + shake, top), Size(w, h), CornerRadius(8f, 8f))
            drawLine(outline, Offset(left + 8f + shake, top + 8f), Offset(left + w * 0.5f + shake, top + h * 0.5f), strokeWidth = 2f)
            drawLine(outline, Offset(left + w * 0.5f + shake, top + h * 0.5f), Offset(left + w - 8f + shake, top + h - 8f), strokeWidth = 2f)
            drawRoundRect(outline, Offset(left + shake, top), Size(w, h), CornerRadius(8f, 8f), style = Stroke(width = 2.4f))
        }
        PieceType.HONEY_PAD -> {
            drawRoundRect(Color(0xFFFFB703), Offset(left, top), Size(w, h), CornerRadius(10f, 10f))
            drawCircle(Color(0xFFFFE082), radius = 6f, center = Offset(left + 14f, top + 14f))
            drawRoundRect(outline, Offset(left, top), Size(w, h), CornerRadius(10f, 10f), style = Stroke(width = 2.4f))
        }
        PieceType.SPIKE_STRIP -> {
            val spikeCount = 3
            val sw = w / spikeCount
            for (i in 0 until spikeCount) {
                val sx = left + i * sw
                val path = Path().apply {
                    moveTo(sx + 2f, top + h)
                    lineTo(sx + sw * 0.5f, top + 12f)
                    lineTo(sx + sw - 2f, top + h)
                    close()
                }
                drawPath(path, color = Color(0xFFE5E5E5))
                drawPath(path, color = outline, style = Stroke(width = 2.2f, join = StrokeJoin.Round))
            }
        }
        PieceType.SAW_BLADE -> {
            val offset = sin(animTime * 2.5f + piece.phaseOffset) * StageCatalog.TILE_SIZE * 1.15f
            val cx = (piece.gridX + 0.5f) * StageCatalog.TILE_SIZE + offset
            val cy = (piece.gridY + 0.5f) * StageCatalog.TILE_SIZE
            // Track line
            drawLine(
                color = outline.copy(alpha = 0.3f),
                start = Offset(cx - offset - 50f, cy),
                end = Offset(cx - offset + 50f, cy),
                strokeWidth = 3f,
                cap = StrokeCap.Round,
            )
            // Spinning blade teeth
            val teeth = 8
            val spin = animTime * 7f
            for (i in 0 until teeth) {
                val ang = spin + (i * 2f * PI.toFloat() / teeth)
                val tx = cx + cos(ang) * 23f
                val ty = cy + sin(ang) * 23f
                drawLine(outline, Offset(cx, cy), Offset(tx, ty), strokeWidth = 5f, cap = StrokeCap.Round)
            }
            drawCircle(Color(0xFFE63946), radius = 16f, center = Offset(cx, cy))
            drawCircle(outline, radius = 16f, center = Offset(cx, cy), style = Stroke(width = 2.5f))
            drawCircle(Color.White, radius = 5f, center = Offset(cx, cy))
        }
        PieceType.WONDER_BOMB -> Unit
    }
}

private fun DrawScope.drawBuildCursorGhost(
    pieceType: PieceType,
    gx: Int,
    gy: Int,
    rotation: Int,
    isLocal: Boolean,
    isInvalid: Boolean,
) {
    val effW = if (rotation % 2 == 0) pieceType.widthTiles else pieceType.heightTiles
    val effH = if (rotation % 2 == 0) pieceType.heightTiles else pieceType.widthTiles
    val left = gx * StageCatalog.TILE_SIZE
    val top = gy * StageCatalog.TILE_SIZE
    val w = effW * StageCatalog.TILE_SIZE
    val h = effH * StageCatalog.TILE_SIZE
    val tint = when {
        isInvalid -> Color(0xFFE63946)
        isLocal -> Color(0xFF2EC4B6)
        else -> Color(0xFFFFB703)
    }
    drawRoundRect(
        color = tint.copy(alpha = 0.35f),
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(10f, 10f),
    )
    drawRoundRect(
        color = tint,
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(10f, 10f),
        style = Stroke(width = if (isLocal) 3.5f else 2f),
    )
}
