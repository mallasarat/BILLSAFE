package `in`.billsafe.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.SpaceGroteskFontFamily
import kotlin.math.pow

/**
 * Minimalist Swiss landing animation — calm alabaster canvas, whisper-thin drafting
 * rules, flat carbon-black Pocket Vault mark, single Swiss Red accent dot, and a razor
 * 2.dp progress hairline.
 */
@Composable
fun SwissSplashOverlay(
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1550, easing = LinearEasing)
        )
    }

    val p = progress.value
    val guideT = segmentEaseOut(p, 0.00f, 0.34f)
    val indexAlpha = segmentEaseOut(p, 0.10f, 0.38f)
    val markScale = segmentEaseOut(p, 0.08f, 0.42f)
    val billT = segmentEaseOut(p, 0.22f, 0.54f)
    val pocketT = segmentEaseOut(p, 0.28f, 0.56f)
    val checkT = segmentEaseOut(p, 0.48f, 0.78f)
    val ruleT = segmentEaseOut(p, 0.44f, 0.72f)
    val titleT = segmentEaseOut(p, 0.50f, 0.80f)
    val dotT = segmentEaseOut(p, 0.68f, 0.88f)
    val tagT = segmentEaseOut(p, 0.68f, 0.94f)
    val barT = segmentEaseOut(p, 0.06f, 0.96f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onSkip
            )
    ) {
        GlassGlowBackdrop(modifier = Modifier.fillMaxSize())
        // Subtle architectural margin hairlines (no heavy border box)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val inset = 24.dp.toPx()
            val halfSpan = (h * 0.46f) * guideT
            val lineColor = BillSafeColors.LineSoft.copy(alpha = 0.85f * guideT)

            drawLine(lineColor, Offset(inset, h / 2f - halfSpan), Offset(inset, h / 2f + halfSpan), 1.dp.toPx())
            drawLine(lineColor, Offset(w - inset, h / 2f - halfSpan), Offset(w - inset, h / 2f + halfSpan), 1.dp.toPx())
        }

        // Top quiet Swiss index row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 36.dp, vertical = 22.dp)
                .graphicsLayer { alpha = indexAlpha },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(BillSafeColors.SignalRed, RectangleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "BILLSAFE / IN",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.2.sp,
                    color = BillSafeColors.InkMuted
                )
            }
            Text(
                text = "WARRANTY VAULT",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.1.sp,
                color = BillSafeColors.InkSubtle
            )
        }

        // Center Minimalist Swiss Lockup
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Canvas(
                modifier = Modifier
                    .size(88.dp)
                    .graphicsLayer {
                        val s = 0.88f + 0.12f * markScale
                        scaleX = s
                        scaleY = s
                        alpha = markScale
                    }
            ) {
                val u = size.minDimension / 64f
                val strokeW = 5.2f * u

                // Deep ink rounded tile (exact match to launcher icon & dashboard BillSafeMark)
                drawRoundRect(
                    color = BillSafeColors.Ink,
                    topLeft = Offset.Zero,
                    size = Size(64f * u, 64f * u),
                    cornerRadius = CornerRadius(14f * u, 14f * u)
                )

                // White bill-shield rising slightly into place
                if (billT > 0.02f) {
                    val sy = (1f - billT) * (6f * u)
                    val shield = Path().apply {
                        moveTo(21.5f * u, 13f * u + sy)
                        lineTo(36f * u, 13f * u + sy)
                        lineTo(47f * u, 24f * u + sy)
                        lineTo(47f * u, 32f * u + sy)
                        cubicTo(47f * u, 42.5f * u + sy, 40f * u, 48.2f * u + sy, 32f * u, 51.5f * u + sy)
                        cubicTo(24f * u, 48.2f * u + sy, 17f * u, 42.5f * u + sy, 17f * u, 32f * u + sy)
                        lineTo(17f * u, 17.5f * u + sy)
                        cubicTo(17f * u, 15f * u + sy, 19f * u, 13f * u + sy, 21.5f * u, 13f * u + sy)
                        close()
                    }
                    drawPath(path = shield, color = Color.White.copy(alpha = billT.coerceIn(0f, 1f)))
                }

                // Soft butter folded corner ear settling in
                if (pocketT > 0.02f) {
                    val ear = Path().apply {
                        moveTo(36f * u, 13f * u)
                        lineTo(36f * u, 20f * u)
                        cubicTo(36f * u, 22.2f * u, 37.8f * u, 24f * u, 40f * u, 24f * u)
                        lineTo(47f * u, 24f * u)
                        close()
                    }
                    drawPath(path = ear, color = BillSafeColors.Secondary.copy(alpha = pocketT.coerceIn(0f, 1f)))
                }

                // Deep ink verification checkmark draw-on
                if (checkT > 0.02f) {
                    val checkPath = Path().apply {
                        moveTo(24.2f * u, 33.4f * u)
                        lineTo(29.6f * u, 38.8f * u)
                        lineTo(40.4f * u, 27.8f * u)
                    }
                    val measure = PathMeasure().apply { setPath(checkPath, forceClosed = false) }
                    val partial = Path()
                    measure.getSegment(0f, measure.length * checkT, partial, true)
                    drawPath(
                        path = partial,
                        color = BillSafeColors.Ink,
                        style = Stroke(
                            width = strokeW,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            // Hairline horizontal divider
            Box(
                modifier = Modifier
                    .width(160.dp * ruleT)
                    .height(1.dp)
                    .background(BillSafeColors.LineSoft)
            )

            Spacer(Modifier.height(14.dp))

            // Clean clipped wordmark reveal
            Box(modifier = Modifier.clipToBounds()) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier.graphicsLayer {
                        translationY = (1f - titleT) * 28.dp.toPx()
                        alpha = (titleT * 1.25f).coerceIn(0f, 1f)
                    }
                ) {
                    Text(
                        text = "BILLSAFE",
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 30.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.6.sp,
                        color = BillSafeColors.Ink
                    )
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .padding(bottom = 5.dp)
                            .size(6.dp)
                            .graphicsLayer {
                                scaleX = dotT
                                scaleY = dotT
                            }
                            .background(BillSafeColors.Secondary, RectangleShape)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "EVERY BILL · ALWAYS SAFE",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.6.sp,
                color = BillSafeColors.InkMuted,
                modifier = Modifier.graphicsLayer {
                    alpha = tagT
                    translationY = (1f - tagT) * 6.dp.toPx()
                }
            )
        }

        // Ultra-clean 2.dp hairline progress bar at bottom
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 36.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(BillSafeColors.LineSoft)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barT)
                        .height(2.dp)
                        .background(BillSafeColors.Ink)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "TAP TO SKIP",
                fontFamily = FontFamily.Monospace,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp,
                color = BillSafeColors.InkSubtle.copy(alpha = indexAlpha)
            )
        }
    }
}

private fun segmentLinear(p: Float, start: Float, end: Float): Float {
    if (end <= start) return if (p >= end) 1f else 0f
    return ((p - start) / (end - start)).coerceIn(0f, 1f)
}

private fun segmentEaseOut(p: Float, start: Float, end: Float): Float {
    val t = segmentLinear(p, start, end)
    return 1f - (1f - t).pow(3)
}
