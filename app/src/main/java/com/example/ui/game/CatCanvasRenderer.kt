package com.example.ui.game

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.model.BodyShape
import com.example.model.CatAnimState
import com.example.model.CatProfile
import com.example.model.EarType
import com.example.model.FurPattern
import com.example.model.OutfitId
import com.example.model.TailType
import kotlin.math.abs
import kotlin.math.sin

fun parseHexColor(hex: String, fallback: Color = Color(0xFFFF9F1C)): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

fun DrawScope.drawModularCat(
    cat: CatProfile,
    centerX: Float,
    bottomY: Float,
    scale: Float = 1f,
    facingRight: Boolean = true,
    animState: CatAnimState = CatAnimState.IDLE,
    animTime: Float = 0f,
    alpha: Float = 1f,
) {
    val primary = parseHexColor(cat.primaryColorHex, Color(0xFFFF9F1C)).copy(alpha = alpha)
    val secondary = parseHexColor(cat.secondaryColorHex, Color(0xFFFFF8EC)).copy(alpha = alpha)
    val eyeColor = parseHexColor(cat.eyeColorHex, Color(0xFF2EC4B6)).copy(alpha = alpha)
    val outline = Color(0xFF24163D).copy(alpha = alpha)
    val innerEar = Color(0xFFFF9BB3).copy(alpha = alpha)

    val shape = cat.shapeEnum()
    val earType = cat.earEnum()
    val tailType = cat.tailEnum()
    val fur = cat.furEnum()
    val outfit = cat.outfitEnum()

    // Squash & stretch + bounce from animation state
    val (sx, sy, bobY) = when (animState) {
        CatAnimState.JUMP -> Triple(0.88f, 1.14f, 0f)
        CatAnimState.FALL -> Triple(0.93f, 1.08f, 0f)
        CatAnimState.RUN -> {
            val b = abs(sin(animTime * 14f)) * 3.5f
            Triple(1.03f, 0.96f, -b)
        }
        CatAnimState.SPRINT -> {
            val b = abs(sin(animTime * 20f)) * 4.5f
            Triple(1.10f, 0.90f, -b)
        }
        CatAnimState.WALL_SLIDE -> Triple(0.92f, 1.05f, 0f)
        CatAnimState.BONKED -> Triple(1.18f, 0.78f, 0f)
        CatAnimState.GOAL -> {
            val hop = abs(sin(animTime * 8f)) * 7f
            Triple(1.0f, 1.04f, -hop)
        }
        CatAnimState.IDLE -> {
            val breathe = sin(animTime * 3.5f) * 0.03f
            Triple(1f + breathe, 1f - breathe, 0f)
        }
    }

    val dir = if (facingRight) 1f else -1f
    val outlineWidth = 2.6f * scale

    withTransform({
        translate(left = centerX, top = bottomY + bobY * scale)
        scale(scaleX = dir * scale * sx, scaleY = scale * sy, pivot = Offset.Zero)
    }) {
        val bodyW = 28f * shape.widthScale
        val bodyH = 22f * shape.heightScale
        val headR = when (shape) {
            BodyShape.SMOL -> 14.5f
            BodyShape.CHONK -> 15f
            else -> 13.5f
        }
        val bodyTop = -bodyH - 6f
        val headCenterY = bodyTop - headR * 0.55f

        // 1. TAIL (drawn behind body)
        drawCatTail(
            tailType = tailType,
            primary = primary,
            secondary = secondary,
            outline = outline,
            outlineWidth = outlineWidth / scale,
            origin = Offset(-bodyW * 0.42f, bodyTop + bodyH * 0.55f),
            wag = sin(animTime * if (animState == CatAnimState.SPRINT) 16f else 6f) * 5f,
        )

        // 2. FEET / PAWS
        val stride = when (animState) {
            CatAnimState.RUN -> sin(animTime * 14f) * 5.5f
            CatAnimState.SPRINT -> sin(animTime * 20f) * 7.5f
            else -> 0f
        }
        val pawColor = if (fur == FurPattern.TUXEDO || fur == FurPattern.CALICO) secondary else if (fur == FurPattern.SIAMESE) secondary else primary
        drawRoundRect(
            color = pawColor,
            topLeft = Offset(-bodyW * 0.36f - stride, -8f),
            size = Size(9f, 8f),
            cornerRadius = CornerRadius(4f, 4f),
        )
        drawRoundRect(
            color = outline,
            topLeft = Offset(-bodyW * 0.36f - stride, -8f),
            size = Size(9f, 8f),
            cornerRadius = CornerRadius(4f, 4f),
            style = Stroke(width = 2.2f),
        )
        drawRoundRect(
            color = pawColor,
            topLeft = Offset(bodyW * 0.14f + stride, -8f),
            size = Size(9f, 8f),
            cornerRadius = CornerRadius(4f, 4f),
        )
        drawRoundRect(
            color = outline,
            topLeft = Offset(bodyW * 0.14f + stride, -8f),
            size = Size(9f, 8f),
            cornerRadius = CornerRadius(4f, 4f),
            style = Stroke(width = 2.2f),
        )

        // 3. TORSO BODY
        val bodyLeft = -bodyW * 0.5f
        drawRoundRect(
            color = primary,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(bodyW * 0.45f, bodyW * 0.45f),
        )
        // Fur patterns on torso
        when (fur) {
            FurPattern.TUXEDO -> {
                drawOval(
                    color = secondary,
                    topLeft = Offset(-bodyW * 0.25f, bodyTop + 3f),
                    size = Size(bodyW * 0.56f, bodyH * 0.78f),
                )
            }
            FurPattern.CALICO -> {
                drawCircle(color = secondary, radius = bodyW * 0.24f, center = Offset(-bodyW * 0.15f, bodyTop + bodyH * 0.45f))
                drawCircle(color = Color(0xFF24163D).copy(alpha = alpha * 0.85f), radius = bodyW * 0.16f, center = Offset(bodyW * 0.2f, bodyTop + bodyH * 0.35f))
            }
            FurPattern.TABBY -> {
                for (i in 0..2) {
                    val syStripe = bodyTop + 4f + i * 5.2f
                    drawLine(
                        color = secondary,
                        start = Offset(-bodyW * 0.35f, syStripe),
                        end = Offset(-bodyW * 0.05f, syStripe + 1.5f),
                        strokeWidth = 2.4f,
                        cap = StrokeCap.Round,
                    )
                }
            }
            FurPattern.SIAMESE -> {
                drawOval(
                    color = secondary.copy(alpha = alpha * 0.45f),
                    topLeft = Offset(bodyLeft + 3f, bodyTop + 2f),
                    size = Size(bodyW - 6f, bodyH - 4f),
                )
            }
            FurPattern.GALAXY -> {
                drawCircle(color = secondary, radius = 2.4f, center = Offset(-bodyW * 0.18f, bodyTop + 7f))
                drawCircle(color = Color.White.copy(alpha = alpha), radius = 1.8f, center = Offset(bodyW * 0.15f, bodyTop + 12f))
                drawCircle(color = secondary, radius = 1.6f, center = Offset(-bodyW * 0.05f, bodyTop + 15f))
            }
            FurPattern.SOLID -> Unit
        }
        drawRoundRect(
            color = outline,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(bodyW * 0.45f, bodyW * 0.45f),
            style = Stroke(width = 2.4f),
        )

        // 4. EARS (behind head outline)
        drawCatEars(
            earType = earType,
            earColor = if (fur == FurPattern.SIAMESE) secondary else primary,
            innerColor = innerEar,
            tuftColor = secondary,
            outline = outline,
            headCenterY = headCenterY,
            headR = headR,
        )

        // 5. HEAD
        drawCircle(
            color = primary,
            radius = headR,
            center = Offset(0f, headCenterY),
        )
        // Head fur details
        when (fur) {
            FurPattern.TUXEDO -> {
                drawArc(
                    color = secondary,
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = true,
                    topLeft = Offset(-headR, headCenterY - headR),
                    size = Size(headR * 2f, headR * 2f),
                )
            }
            FurPattern.CALICO -> {
                drawCircle(color = secondary, radius = headR * 0.45f, center = Offset(-headR * 0.38f, headCenterY - headR * 0.25f))
            }
            FurPattern.TABBY -> {
                drawLine(secondary, Offset(-3f, headCenterY - headR + 2f), Offset(-1.5f, headCenterY - 4f), strokeWidth = 2.2f, cap = StrokeCap.Round)
                drawLine(secondary, Offset(1.5f, headCenterY - headR + 2f), Offset(1.5f, headCenterY - 4f), strokeWidth = 2.2f, cap = StrokeCap.Round)
                drawLine(secondary, Offset(5.5f, headCenterY - headR + 3f), Offset(4f, headCenterY - 4f), strokeWidth = 2.2f, cap = StrokeCap.Round)
            }
            FurPattern.SIAMESE -> {
                drawOval(
                    color = secondary,
                    topLeft = Offset(-headR * 0.45f, headCenterY - 4f),
                    size = Size(headR * 1.1f, headR * 0.8f),
                )
            }
            FurPattern.GALAXY -> {
                drawCircle(color = secondary, radius = 2.1f, center = Offset(-5f, headCenterY - 7f))
                drawCircle(color = Color.White.copy(alpha = alpha), radius = 1.5f, center = Offset(5f, headCenterY - 8f))
            }
            FurPattern.SOLID -> Unit
        }
        drawCircle(
            color = outline,
            radius = headR,
            center = Offset(0f, headCenterY),
            style = Stroke(width = 2.4f),
        )

        // 6. FACE (Wonder expressive eyes, nose, whiskers)
        val blink = (animTime % 3.4f) > 3.25f
        val eyeY = headCenterY - 1.2f
        val leftEyeX = -2.2f
        val rightEyeX = 6.2f

        if (animState == CatAnimState.BONKED) {
            // Dizzy X eyes
            drawLine(outline, Offset(leftEyeX - 2.5f, eyeY - 2.5f), Offset(leftEyeX + 2.5f, eyeY + 2.5f), strokeWidth = 2f)
            drawLine(outline, Offset(leftEyeX + 2.5f, eyeY - 2.5f), Offset(leftEyeX - 2.5f, eyeY + 2.5f), strokeWidth = 2f)
            drawLine(outline, Offset(rightEyeX - 2.5f, eyeY - 2.5f), Offset(rightEyeX + 2.5f, eyeY + 2.5f), strokeWidth = 2f)
            drawLine(outline, Offset(rightEyeX + 2.5f, eyeY - 2.5f), Offset(rightEyeX - 2.5f, eyeY + 2.5f), strokeWidth = 2f)
        } else if (blink) {
            drawLine(outline, Offset(leftEyeX - 3f, eyeY), Offset(leftEyeX + 3f, eyeY), strokeWidth = 2.2f, cap = StrokeCap.Round)
            drawLine(outline, Offset(rightEyeX - 3f, eyeY), Offset(rightEyeX + 3f, eyeY), strokeWidth = 2.2f, cap = StrokeCap.Round)
        } else {
            // White sclera + vibrant iris + sparkle
            for (ex in listOf(leftEyeX, rightEyeX)) {
                drawCircle(Color.White.copy(alpha = alpha), radius = 3.9f, center = Offset(ex, eyeY))
                drawCircle(eyeColor, radius = 2.8f, center = Offset(ex + 0.6f, eyeY))
                drawCircle(outline, radius = 1.6f, center = Offset(ex + 0.7f, eyeY))
                drawCircle(Color.White.copy(alpha = alpha), radius = 1.0f, center = Offset(ex - 0.5f, eyeY - 1.1f))
            }
        }

        // Cute pink nose & smile
        drawCircle(color = Color(0xFFFF5D8F).copy(alpha = alpha), radius = 2.1f, center = Offset(2.6f, headCenterY + 3.2f))
        drawLine(
            color = outline,
            start = Offset(0.5f, headCenterY + 5.8f),
            end = Offset(5.2f, headCenterY + 5.8f),
            strokeWidth = 1.6f,
            cap = StrokeCap.Round,
        )
        // Whiskers
        drawLine(outline, Offset(-headR + 1f, headCenterY + 2f), Offset(-headR - 5f, headCenterY + 0.5f), strokeWidth = 1.3f, cap = StrokeCap.Round)
        drawLine(outline, Offset(-headR + 1f, headCenterY + 5f), Offset(-headR - 5f, headCenterY + 5.5f), strokeWidth = 1.3f, cap = StrokeCap.Round)
        drawLine(outline, Offset(headR - 1f, headCenterY + 2f), Offset(headR + 5f, headCenterY + 0.5f), strokeWidth = 1.3f, cap = StrokeCap.Round)
        drawLine(outline, Offset(headR - 1f, headCenterY + 5f), Offset(headR + 5f, headCenterY + 5.5f), strokeWidth = 1.3f, cap = StrokeCap.Round)

        // 7. WONDER OUTFIT / ACCESSORY
        drawCatOutfit(
            outfitId = outfit,
            headCenterY = headCenterY,
            headR = headR,
            bodyTop = bodyTop,
            bodyW = bodyW,
            outline = outline,
            alpha = alpha,
        )
    }
}

private fun DrawScope.drawCatTail(
    tailType: TailType,
    primary: Color,
    secondary: Color,
    outline: Color,
    outlineWidth: Float,
    origin: Offset,
    wag: Float,
) {
    when (tailType) {
        TailType.BOBTAIL -> {
            val c = Offset(origin.x - 4f, origin.y - 2f + wag * 0.25f)
            drawCircle(color = secondary, radius = 6.5f, center = c)
            drawCircle(color = outline, radius = 6.5f, center = c, style = Stroke(width = 2.2f))
        }
        TailType.BOLT -> {
            val path = Path().apply {
                moveTo(origin.x, origin.y)
                lineTo(origin.x - 10f, origin.y - 6f + wag * 0.3f)
                lineTo(origin.x - 6f, origin.y - 13f + wag * 0.5f)
                lineTo(origin.x - 16f, origin.y - 22f + wag)
            }
            drawPath(path, color = outline, style = Stroke(width = 6.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, color = Color(0xFFFFB703), style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        TailType.WHIP -> {
            val path = Path().apply {
                moveTo(origin.x, origin.y)
                cubicTo(
                    origin.x - 12f, origin.y + 4f,
                    origin.x - 18f, origin.y - 12f + wag,
                    origin.x - 11f, origin.y - 22f + wag,
                )
            }
            drawPath(path, color = outline, style = Stroke(width = 6.2f, cap = StrokeCap.Round))
            drawPath(path, color = primary, style = Stroke(width = 3.4f, cap = StrokeCap.Round))
        }
        TailType.RINGED -> {
            val path = Path().apply {
                moveTo(origin.x, origin.y)
                cubicTo(
                    origin.x - 14f, origin.y + 2f,
                    origin.x - 20f, origin.y - 10f + wag,
                    origin.x - 14f, origin.y - 22f + wag,
                )
            }
            drawPath(path, color = outline, style = Stroke(width = 9f, cap = StrokeCap.Round))
            drawPath(path, color = primary, style = Stroke(width = 5.6f, cap = StrokeCap.Round))
            drawCircle(secondary, radius = 2.8f, center = Offset(origin.x - 15f, origin.y - 12f + wag * 0.5f))
            drawCircle(secondary, radius = 2.8f, center = Offset(origin.x - 14f, origin.y - 21f + wag))
        }
        TailType.PLUME -> {
            val path = Path().apply {
                moveTo(origin.x, origin.y)
                cubicTo(
                    origin.x - 15f, origin.y + 5f,
                    origin.x - 22f, origin.y - 12f + wag,
                    origin.x - 13f, origin.y - 23f + wag,
                )
            }
            drawPath(path, color = outline, style = Stroke(width = 10.5f, cap = StrokeCap.Round))
            drawPath(path, color = primary, style = Stroke(width = 7f, cap = StrokeCap.Round))
            drawCircle(secondary, radius = 3.2f, center = Offset(origin.x - 13f, origin.y - 23f + wag))
        }
    }
}

private fun DrawScope.drawCatEars(
    earType: EarType,
    earColor: Color,
    innerColor: Color,
    tuftColor: Color,
    outline: Color,
    headCenterY: Float,
    headR: Float,
) {
    val leftBaseX = -headR * 0.72f
    val rightBaseX = headR * 0.72f
    val earBaseY = headCenterY - headR * 0.52f

    when (earType) {
        EarType.LOAF -> {
            for (sx in listOf(-1f, 1f)) {
                val c = Offset(sx * headR * 0.65f, headCenterY - headR * 0.78f)
                drawCircle(earColor, radius = 5.5f, center = c)
                drawCircle(innerColor, radius = 2.8f, center = c)
                drawCircle(outline, radius = 5.5f, center = c, style = Stroke(width = 2.2f))
            }
        }
        EarType.FOLDED -> {
            for (sx in listOf(-1f, 1f)) {
                val path = Path().apply {
                    moveTo(sx * headR * 0.35f, earBaseY - 2f)
                    lineTo(sx * headR * 0.98f, earBaseY + 1f)
                    lineTo(sx * headR * 0.85f, earBaseY + 7f)
                    close()
                }
                drawPath(path, color = earColor)
                drawPath(path, color = outline, style = Stroke(width = 2.2f, join = StrokeJoin.Round))
            }
        }
        EarType.CURL -> {
            for (sx in listOf(-1f, 1f)) {
                val path = Path().apply {
                    moveTo(sx * headR * 0.32f, earBaseY)
                    quadraticTo(sx * headR * 0.85f, earBaseY - 14f, sx * headR * 1.1f, earBaseY - 8f)
                    lineTo(sx * headR * 0.85f, earBaseY + 3f)
                    close()
                }
                drawPath(path, color = earColor)
                drawPath(path, color = outline, style = Stroke(width = 2.2f, join = StrokeJoin.Round))
            }
        }
        EarType.LYNX -> {
            for (sx in listOf(-1f, 1f)) {
                val path = Path().apply {
                    moveTo(sx * headR * 0.25f, earBaseY + 2f)
                    lineTo(sx * headR * 0.75f, earBaseY - 14f)
                    lineTo(sx * headR * 0.92f, earBaseY + 4f)
                    close()
                }
                drawPath(path, color = earColor)
                drawPath(path, color = outline, style = Stroke(width = 2.2f, join = StrokeJoin.Round))
                drawCircle(tuftColor, radius = 2.5f, center = Offset(sx * headR * 0.76f, earBaseY - 14f))
            }
        }
        EarType.CLASSIC -> {
            for ((baseX, tipX) in listOf(leftBaseX to -headR * 0.82f, rightBaseX to headR * 0.82f)) {
                val innerEdgeX = if (baseX < 0) -headR * 0.22f else headR * 0.22f
                val path = Path().apply {
                    moveTo(innerEdgeX, earBaseY + 2f)
                    lineTo(tipX, earBaseY - 10f)
                    lineTo(baseX * 1.15f, earBaseY + 5f)
                    close()
                }
                drawPath(path, color = earColor)
                drawPath(path, color = outline, style = Stroke(width = 2.2f, join = StrokeJoin.Round))
            }
        }
    }
}

private fun DrawScope.drawCatOutfit(
    outfitId: OutfitId,
    headCenterY: Float,
    headR: Float,
    bodyTop: Float,
    bodyW: Float,
    outline: Color,
    alpha: Float,
) {
    val gold = Color(0xFFFFB703).copy(alpha = alpha)
    val coral = Color(0xFFFF4D6D).copy(alpha = alpha)
    val mint = Color(0xFF2EC4B6).copy(alpha = alpha)

    when (outfitId) {
        OutfitId.NONE -> Unit
        OutfitId.CROWN -> {
            val baseY = headCenterY - headR + 1f
            val crown = Path().apply {
                moveTo(-7f, baseY)
                lineTo(-8f, baseY - 8f)
                lineTo(-3f, baseY - 4f)
                lineTo(0f, baseY - 10f)
                lineTo(3f, baseY - 4f)
                lineTo(8f, baseY - 8f)
                lineTo(7f, baseY)
                close()
            }
            drawPath(crown, color = gold)
            drawPath(crown, color = outline, style = Stroke(width = 1.8f, join = StrokeJoin.Round))
            drawCircle(coral, radius = 1.6f, center = Offset(0f, baseY - 3.5f))
        }
        OutfitId.GOGGLES -> {
            val gy = headCenterY - headR * 0.45f
            drawLine(Color(0xFF5D4B7A).copy(alpha = alpha), Offset(-headR, gy), Offset(headR, gy), strokeWidth = 3f)
            drawCircle(Color(0xFF90E0EF).copy(alpha = alpha), radius = 4.2f, center = Offset(-2.5f, gy))
            drawCircle(outline, radius = 4.2f, center = Offset(-2.5f, gy), style = Stroke(width = 1.7f))
            drawCircle(Color(0xFF90E0EF).copy(alpha = alpha), radius = 4.2f, center = Offset(6.5f, gy))
            drawCircle(outline, radius = 4.2f, center = Offset(6.5f, gy), style = Stroke(width = 1.7f))
        }
        OutfitId.SCARF -> {
            drawRoundRect(
                color = coral,
                topLeft = Offset(-bodyW * 0.48f, bodyTop - 2f),
                size = Size(bodyW * 0.96f, 6f),
                cornerRadius = CornerRadius(3f, 3f),
            )
            drawRoundRect(
                color = outline,
                topLeft = Offset(-bodyW * 0.48f, bodyTop - 2f),
                size = Size(bodyW * 0.96f, 6f),
                cornerRadius = CornerRadius(3f, 3f),
                style = Stroke(width = 1.6f),
            )
            val tail = Path().apply {
                moveTo(-bodyW * 0.25f, bodyTop + 3f)
                lineTo(-bodyW * 0.55f, bodyTop + 12f)
                lineTo(-bodyW * 0.28f, bodyTop + 13f)
                close()
            }
            drawPath(tail, color = coral)
            drawPath(tail, color = outline, style = Stroke(width = 1.5f, join = StrokeJoin.Round))
        }
        OutfitId.FLOWER -> {
            val topY = headCenterY - headR
            drawLine(mint, Offset(0f, topY), Offset(2f, topY - 8f), strokeWidth = 2.4f, cap = StrokeCap.Round)
            drawCircle(gold, radius = 4f, center = Offset(2f, topY - 10f))
            drawCircle(coral, radius = 2f, center = Offset(2f, topY - 10f))
        }
        OutfitId.CHEF_HAT -> {
            val baseY = headCenterY - headR + 1f
            drawCircle(Color.White.copy(alpha = alpha), radius = 6.5f, center = Offset(-3f, baseY - 7f))
            drawCircle(Color.White.copy(alpha = alpha), radius = 7f, center = Offset(3f, baseY - 8f))
            drawRoundRect(Color.White.copy(alpha = alpha), Offset(-7f, baseY - 5f), Size(14f, 6f), CornerRadius(2f, 2f))
            drawRoundRect(outline, Offset(-7f, baseY - 5f), Size(14f, 6f), CornerRadius(2f, 2f), style = Stroke(width = 1.6f))
        }
        OutfitId.STAR_SHADES -> {
            val ey = headCenterY - 1.2f
            drawRoundRect(outline, Offset(-6.5f, ey - 3.6f), Size(8.5f, 7f), CornerRadius(2f, 2f))
            drawRoundRect(outline, Offset(2.5f, ey - 3.6f), Size(8.5f, 7f), CornerRadius(2f, 2f))
            drawRoundRect(gold, Offset(-5.5f, ey - 2.6f), Size(6.5f, 5f), CornerRadius(1.5f, 1.5f))
            drawRoundRect(gold, Offset(3.5f, ey - 2.6f), Size(6.5f, 5f), CornerRadius(1.5f, 1.5f))
        }
    }
}
