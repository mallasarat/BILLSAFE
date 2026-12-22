package `in`.billsafe.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.ui.theme.BillSafeColors
import kotlin.math.abs

/**
 * Animated BillSafe + Product Analyzer logo for Jetpack Compose.
 *
 * Mirrors the exact SVG choreography on a 4.2s loop:
 * 1) Optical viewfinder brackets lock inward
 * 2) Luminous lime/mint scan beam sweeps down the folded Bill-Shield
 * 3) Receipt/spec bars shimmer and resolve into a drawn claim-verified checkmark
 * 4) Pop-Lime AI sparkle pops & rotates while an emerald pulse ring expands
 */
@Composable
fun AnimatedBillSafeMark(
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    darkSurface: Boolean = false
) {
    val transition = rememberInfiniteTransition(label = "billsafe_logo_cycle")
    val p by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "progress"
    )

    val bracketColor = if (darkSurface) BillSafeColors.Mint else BillSafeColors.Brand600
    val tileFill = if (darkSurface) Color(0xFF112421) else BillSafeColors.Ink

    Canvas(modifier = modifier.size(size)) {
        val unit = this.size.minDimension / 112f

        // 1) Expanding verification pulse ring (0.54 -> 0.88)
        if (p in 0.54f..0.90f) {
            val t = ((p - 0.54f) / 0.36f).coerceIn(0f, 1f)
            val ringScale = 0.92f + 0.34f * easeOutCubic(t)
            val ringAlpha = if (t < 0.25f) t / 0.25f * 0.65f else (1f - (t - 0.25f) / 0.75f) * 0.65f
            scale(scale = ringScale, pivot = Offset(56f * unit, 56f * unit)) {
                drawRoundRect(
                    color = BillSafeColors.Brand500.copy(alpha = ringAlpha),
                    topLeft = Offset(20f * unit, 20f * unit),
                    size = Size(72f * unit, 72f * unit),
                    cornerRadius = CornerRadius(22f * unit, 22f * unit),
                    style = Stroke(width = 2.2f * unit)
                )
            }
        }

        // 2) Optical viewfinder corner brackets
        val bracketScale = when {
            p < 0.16f -> 1.06f - 0.09f * easeOutCubic(p / 0.16f)
            p < 0.54f -> 0.97f
            p < 0.68f -> 0.97f + 0.04f * easeOutCubic((p - 0.54f) / 0.14f)
            else -> 1.01f
        }
        val bracketAlpha = when {
            p < 0.16f -> 0.45f + 0.55f * (p / 0.16f)
            p < 0.54f -> 1f
            else -> 0.70f
        }
        scale(scale = bracketScale, pivot = Offset(56f * unit, 56f * unit)) {
            val bStroke = Stroke(width = 2.6f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val c = bracketColor.copy(alpha = bracketAlpha)
            val brackets = Path().apply {
                moveTo(12f * unit, 26f * unit)
                lineTo(12f * unit, 17.5f * unit)
                quadraticTo(12f * unit, 12f * unit, 17.5f * unit, 12f * unit)
                lineTo(26f * unit, 12f * unit)

                moveTo(86f * unit, 12f * unit)
                lineTo(94.5f * unit, 12f * unit)
                quadraticTo(100f * unit, 12f * unit, 100f * unit, 17.5f * unit)
                lineTo(100f * unit, 26f * unit)

                moveTo(12f * unit, 86f * unit)
                lineTo(12f * unit, 94.5f * unit)
                quadraticTo(12f * unit, 100f * unit, 17.5f * unit, 100f * unit)
                lineTo(26f * unit, 100f * unit)

                moveTo(86f * unit, 100f * unit)
                lineTo(94.5f * unit, 100f * unit)
                quadraticTo(100f * unit, 100f * unit, 100f * unit, 94.5f * unit)
                lineTo(100f * unit, 86f * unit)
            }
            drawPath(brackets, color = c, style = bStroke)
        }

        // 3) Core rounded tile + ambient radial glow
        drawRoundRect(
            color = tileFill,
            topLeft = Offset(20f * unit, 20f * unit),
            size = Size(72f * unit, 72f * unit),
            cornerRadius = CornerRadius(20f * unit, 20f * unit)
        )
        drawRoundRect(
            color = BillSafeColors.Mint.copy(alpha = if (darkSurface) 0.45f else 0.36f),
            topLeft = Offset(20f * unit, 20f * unit),
            size = Size(72f * unit, 72f * unit),
            cornerRadius = CornerRadius(20f * unit, 20f * unit),
            style = Stroke(width = 1.5f * unit)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(BillSafeColors.Mint.copy(alpha = 0.36f), Color.Transparent),
                center = Offset(56f * unit, 54f * unit),
                radius = 28f * unit
            ),
            radius = 28f * unit,
            center = Offset(56f * unit, 54f * unit)
        )

        // 4) Folded Bill-Shield + analyzer beam + checkmark
        val shieldScale = when {
            p in 0.50f..0.58f -> 1f + 0.045f * easeOutCubic((p - 0.50f) / 0.08f)
            p in 0.58f..0.66f -> 1.045f - 0.055f * easeOutCubic((p - 0.58f) / 0.08f)
            else -> 1f
        }
        scale(scale = shieldScale, pivot = Offset(56f * unit, 56f * unit)) {
            translate(left = 24f * unit, top = 24f * unit) {
                val shieldPath = Path().apply {
                    moveTo(21.5f * unit, 12f * unit)
                    lineTo(36f * unit, 12f * unit)
                    lineTo(48f * unit, 24f * unit)
                    lineTo(48f * unit, 32f * unit)
                    cubicTo(48f * unit, 43f * unit, 40.5f * unit, 49f * unit, 32f * unit, 52.5f * unit)
                    cubicTo(23.5f * unit, 49f * unit, 16f * unit, 43f * unit, 16f * unit, 32f * unit)
                    lineTo(16f * unit, 17.5f * unit)
                    cubicTo(16f * unit, 14.46f * unit, 18.46f * unit, 12f * unit, 21.5f * unit, 12f * unit)
                    close()
                }
                drawPath(
                    path = shieldPath,
                    brush = Brush.linearGradient(
                        colors = listOf(BillSafeColors.Mint, BillSafeColors.Brand500, BillSafeColors.Brand600),
                        start = Offset(16f * unit, 12f * unit),
                        end = Offset(48f * unit, 52f * unit)
                    )
                )

                clipPath(shieldPath) {
                    // Subtle spec/receipt bars shimmering behind scan beam
                    listOf(Triple(22f, 12f, 0.14f), Triple(28f, 21f, 0.20f), Triple(34f, 16f, 0.26f)).forEach { (y, w, start) ->
                        val local = ((p - start) / 0.28f)
                        if (local in 0f..1f) {
                            val a = (1f - abs(local - 0.5f) * 2f) * 0.45f
                            drawRoundRect(
                                color = BillSafeColors.Ink.copy(alpha = a),
                                topLeft = Offset(21f * unit, y * unit),
                                size = Size(w * unit, 2.4f * unit),
                                cornerRadius = CornerRadius(1.2f * unit, 1.2f * unit)
                            )
                        }
                    }

                    // Luminous product-analyzer scan beam (0.08 -> 0.52)
                    if (p in 0.08f..0.54f) {
                        val bt = ((p - 0.08f) / 0.46f).coerceIn(0f, 1f)
                        val beamY = (-6f + 62f * easeInOut(bt)) * unit
                        val beamAlpha = when {
                            bt < 0.12f -> bt / 0.12f
                            bt > 0.88f -> (1f - bt) / 0.12f
                            else -> 1f
                        }
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, BillSafeColors.PopLime.copy(alpha = 0.72f * beamAlpha)),
                                startY = beamY - 14f * unit,
                                endY = beamY
                            ),
                            topLeft = Offset(12f * unit, beamY - 14f * unit),
                            size = Size(40f * unit, 14f * unit)
                        )
                        drawRoundRect(
                            color = BillSafeColors.PopLime.copy(alpha = beamAlpha),
                            topLeft = Offset(12f * unit, beamY - 1.2f * unit),
                            size = Size(40f * unit, 2.8f * unit),
                            cornerRadius = CornerRadius(1.4f * unit, 1.4f * unit)
                        )
                    }

                    // Diagonal glass sheen pass (0.56 -> 0.74)
                    if (p in 0.56f..0.74f) {
                        val st = (p - 0.56f) / 0.18f
                        val sx = (-16f + 86f * st) * unit
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.5f), Color.Transparent),
                                startX = sx,
                                endX = sx + 14f * unit
                            ),
                            topLeft = Offset(sx, 8f * unit),
                            size = Size(14f * unit, 48f * unit)
                        )
                    }
                }

                // Folded receipt corner ear
                val earPath = Path().apply {
                    moveTo(36f * unit, 12f * unit)
                    lineTo(36f * unit, 20f * unit)
                    cubicTo(36f * unit, 22.21f * unit, 37.79f * unit, 24f * unit, 40f * unit, 24f * unit)
                    lineTo(48f * unit, 24f * unit)
                    close()
                }
                drawPath(earPath, color = BillSafeColors.MintSoft)

                // Claim-verified checkmark drawn along its path
                val checkAlpha = when {
                    p < 0.34f -> 0f
                    p < 0.38f -> (p - 0.34f) / 0.04f
                    p > 0.92f -> (1f - (p - 0.92f) / 0.08f).coerceIn(0f, 1f)
                    else -> 1f
                }
                val checkDraw = when {
                    p < 0.34f -> 0f
                    p < 0.58f -> easeOutCubic((p - 0.34f) / 0.24f)
                    else -> 1f
                }
                if (checkAlpha > 0f && checkDraw > 0f) {
                    val fullCheck = Path().apply {
                        moveTo(24.2f * unit, 33.4f * unit)
                        lineTo(29.6f * unit, 38.8f * unit)
                        lineTo(40.4f * unit, 27.8f * unit)
                    }
                    val partial = Path()
                    val pm = PathMeasure().apply { setPath(fullCheck, false) }
                    pm.getSegment(0f, pm.length * checkDraw, partial, true)
                    drawPath(
                        path = partial,
                        color = BillSafeColors.Ink.copy(alpha = checkAlpha),
                        style = Stroke(width = 5.2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }

        // 5) Floating AI Product Analyzer Sparkle (Pop Lime)
        val sparkScale = when {
            p in 0.46f..0.57f -> 0.55f + 0.67f * easeOutCubic((p - 0.46f) / 0.11f)
            p in 0.57f..0.68f -> 1.22f - 0.24f * easeOutCubic((p - 0.57f) / 0.11f)
            p in 0.68f..0.88f -> 0.98f
            else -> 0.55f
        }
        val sparkAngle = when {
            p < 0.46f -> 0f
            p < 0.68f -> 90f * easeOutCubic((p - 0.46f) / 0.22f)
            else -> 90f
        }
        val sparkPivot = Offset(84f * unit, 26f * unit)
        rotate(degrees = sparkAngle, pivot = sparkPivot) {
            scale(scale = sparkScale, pivot = sparkPivot) {
                val spark = Path().apply {
                    moveTo(84f * unit, 17f * unit)
                    quadraticTo(85.2f * unit, 24.4f * unit, 93f * unit, 25.8f * unit)
                    quadraticTo(85.2f * unit, 27.2f * unit, 84f * unit, 34.6f * unit)
                    quadraticTo(82.8f * unit, 27.2f * unit, 75f * unit, 25.8f * unit)
                    quadraticTo(82.8f * unit, 24.4f * unit, 84f * unit, 17f * unit)
                    close()
                }
                drawPath(spark, color = BillSafeColors.PopLime)
                drawPath(spark, color = BillSafeColors.Ink, style = Stroke(width = 1.2f * unit, join = StrokeJoin.Round))
            }
        }
    }
}

/**
 * Full horizontal BillSafe. + Product Analyzer lockup for splash/header surfaces.
 */
@Composable
fun AnimatedBillSafeLogo(
    modifier: Modifier = Modifier,
    darkSurface: Boolean = false,
    subtitle: String = "PRODUCT ANALYZER",
    markSize: Dp = 74.dp
) {
    val transition = rememberInfiniteTransition(label = "billsafe_eq")
    val wave by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave"
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AnimatedBillSafeMark(size = markSize, darkSurface = darkSurface)

        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = if (darkSurface) Color.White else BillSafeColors.Ink)) {
                        append("Bill")
                    }
                    withStyle(SpanStyle(color = if (darkSurface) BillSafeColors.Mint else BillSafeColors.Brand600)) {
                        append("Safe")
                    }
                    withStyle(SpanStyle(color = BillSafeColors.PopOrange)) {
                        append(".")
                    }
                },
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.1).sp
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (darkSurface) Color(0xFF122926) else BillSafeColors.Ink)
                    .border(
                        width = 1.2.dp,
                        color = if (darkSurface) BillSafeColors.Mint.copy(alpha = 0.45f) else BillSafeColors.Ink,
                        shape = RoundedCornerShape(999.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                val dotAlpha = 0.5f + 0.5f * kotlin.math.sin(wave * 6.283f).toFloat().let { abs(it) }
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(BillSafeColors.Mint.copy(alpha = dotAlpha))
                )
                Spacer(Modifier.width(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(0f, 0.33f, 0.66f).forEachIndexed { idx, offset ->
                        val h = 4f + 6f * abs(kotlin.math.sin(((wave + offset) % 1f) * 3.14159f).toFloat())
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(h.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (idx == 1) BillSafeColors.Mint else BillSafeColors.PopLime)
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = subtitle,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp,
                    color = BillSafeColors.PopLime
                )
            }
        }
    }
}

private fun easeOutCubic(t: Float): Float {
    val inv = 1f - t.coerceIn(0f, 1f)
    return 1f - inv * inv * inv
}

private fun easeInOut(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}
