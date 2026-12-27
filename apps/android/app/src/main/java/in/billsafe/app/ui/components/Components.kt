package `in`.billsafe.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import `in`.billsafe.app.core.ReadinessStatus
import `in`.billsafe.app.core.WarrantyStatus
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.BillSafeMotion
import `in`.billsafe.app.ui.theme.BillSafeRadius
import `in`.billsafe.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Flat Japanese-Swiss paper surfaces — hairline borders replace shadows. */
fun Modifier.softCardShadow(
    cornerRadius: Dp = BillSafeRadius.Card,
    elevation: Dp = 0.dp
): Modifier = this

/** Compatibility alias — maps legacy callers cleanly to flat/no hard shadow. */
fun Modifier.hardOffsetShadow(
    color: Color = BillSafeColors.Ink,
    cornerRadius: Dp = BillSafeRadius.Card,
    offsetX: Dp = 0.dp,
    offsetY: Dp = 0.dp
): Modifier = this

fun Modifier.popDotGrid(
    dotColor: Color = Color.Transparent,
    spacing: Dp = 20.dp,
    dotRadius: Dp = 1.dp
): Modifier = this

/** Solid Warm Paper #F4F1EA backdrop (no decorative radial glows). */
@Composable
fun GlassGlowBackdrop(
    modifier: Modifier = Modifier,
    showGradient: Boolean = false
) {
    Box(modifier = modifier.background(BillSafeColors.Canvas))
}

/** Minimal geometric receipt illustration with vermilion fold seal for empty states & onboarding. */
@Composable
fun EmptyReceiptIllustration(
    modifier: Modifier = Modifier,
    size: Dp = 96.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .background(BillSafeColors.SurfaceMuted, RoundedCornerShape(BillSafeRadius.Card))
            .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(BillSafeRadius.Card)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.56f)) {
            val w = this.size.width
            val h = this.size.height
            val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Square, join = StrokeJoin.Miter)
            val receipt = Path().apply {
                moveTo(w * 0.16f, h * 0.08f)
                lineTo(w * 0.66f, h * 0.08f)
                lineTo(w * 0.84f, h * 0.26f)
                lineTo(w * 0.84f, h * 0.92f)
                lineTo(w * 0.16f, h * 0.92f)
                close()
            }
            drawPath(path = receipt, color = Color.White)
            drawPath(path = receipt, color = BillSafeColors.Ink, style = stroke)
            // Vermilion corner fold
            val fold = Path().apply {
                moveTo(w * 0.66f, h * 0.08f)
                lineTo(w * 0.66f, h * 0.26f)
                lineTo(w * 0.84f, h * 0.26f)
                close()
            }
            drawPath(path = fold, color = BillSafeColors.Vermilion)
            drawLine(BillSafeColors.Stone, Offset(w * 0.30f, h * 0.42f), Offset(w * 0.70f, h * 0.42f), 1.6.dp.toPx(), StrokeCap.Square)
            drawLine(BillSafeColors.Stone, Offset(w * 0.30f, h * 0.56f), Offset(w * 0.58f, h * 0.56f), 1.6.dp.toPx(), StrokeCap.Square)
            val check = Path().apply {
                moveTo(w * 0.30f, h * 0.72f)
                lineTo(w * 0.42f, h * 0.80f)
                lineTo(w * 0.66f, h * 0.64f)
            }
            drawPath(check, color = BillSafeColors.Ink, style = Stroke(2.dp.toPx(), cap = StrokeCap.Square, join = StrokeJoin.Miter))
        }
    }
}

/**
 * Displays a downsampled real thumbnail of the saved bill image, or a calm icon tile for PDF / missing files.
 * Never displays fake artwork or blocks the UI thread.
 */
@Composable
fun BillThumbnail(
    localPath: String?,
    mimeType: String?,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    val isImage = mimeType?.startsWith("image/") == true
    val isPdf = mimeType?.equals("application/pdf", ignoreCase = true) == true
    val bitmap by produceState<ImageBitmap?>(initialValue = null, localPath, isImage) {
        value = if (isImage && !localPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(localPath)
                    if (!file.exists()) return@runCatching null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(localPath, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 240 && bounds.outHeight / sample > 240) {
                        sample *= 2
                    }
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeFile(localPath, opts)?.asImageBitmap()
                }.getOrNull()
            }
        } else null
    }

    val shape = RoundedCornerShape(BillSafeRadius.Thumb)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(if (isPdf) BillSafeColors.Secondary else BillSafeColors.SurfaceMuted)
            .border(1.dp, BillSafeColors.LineSoft, shape),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "Saved bill preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = if (isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                contentDescription = if (isPdf) "Saved PDF bill" else "Saved bill",
                tint = BillSafeColors.InkMuted,
                modifier = Modifier.size(size * 0.44f)
            )
        }
    }
}

@Composable
fun SignalStripeBar(
    modifier: Modifier = Modifier,
    height: Dp = 1.dp
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(BillSafeColors.LineSoft)
    )
}

@Composable
fun SwissRule(
    modifier: Modifier = Modifier,
    color: Color = BillSafeColors.LineSoft,
    thickness: Dp = 1.dp
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
            .background(color)
    )
}

/** Calm Space Grotesk 16sp section heading (no monospace indices). */
@Composable
fun SwissSectionHeader(
    index: String = "",
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    trailingColor: Color = BillSafeColors.InkMuted
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = BillSafeColors.Ink
        )
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = trailingColor
            )
        }
    }
}

/**
 * BillSafe Brand Mark — Iconic folded-ribbon Vermilion "B" on Deep Charcoal tile.
 * Matches apps/web/public/favicon.svg and apps/web/src/components/BrandMark.tsx 1:1.
 */
@Composable
fun BillSafeMark(
    size: Dp = 32.dp,
    modifier: Modifier = Modifier,
    showShadow: Boolean = false
) {
    Canvas(modifier = modifier.size(size)) {
        val u = this.size.minDimension / 64f

        drawRoundRect(
            color = BillSafeColors.Dark,
            topLeft = Offset(1f * u, 1f * u),
            size = Size(62f * u, 62f * u),
            cornerRadius = CornerRadius(14f * u, 14f * u)
        )

        val upperRibbon = Path().apply {
            moveTo(20.5f * u, 13f * u)
            lineTo(35.5f * u, 13f * u)
            cubicTo(41.8f * u, 13f * u, 45.8f * u, 16.4f * u, 45.8f * u, 21.8f * u)
            cubicTo(45.8f * u, 25.5f * u, 43.7f * u, 28.4f * u, 40.3f * u, 29.8f * u)
            lineTo(20.5f * u, 38f * u)
            close()
        }
        drawPath(path = upperRibbon, color = BillSafeColors.Vermilion)

        val lowerRibbon = Path().apply {
            moveTo(20.5f * u, 29.5f * u)
            lineTo(40.3f * u, 29.8f * u)
            cubicTo(44.7f * u, 31.1f * u, 47.4f * u, 34.6f * u, 47.4f * u, 39.4f * u)
            cubicTo(47.4f * u, 46.3f * u, 42.3f * u, 51f * u, 34.4f * u, 51f * u)
            lineTo(20.5f * u, 51f * u)
            close()
        }
        drawPath(path = lowerRibbon, color = Color(0xFFD9411D))

        val spine = Path().apply {
            moveTo(20.5f * u, 13f * u)
            lineTo(29.8f * u, 22f * u)
            lineTo(29.8f * u, 51f * u)
            lineTo(20.5f * u, 51f * u)
            close()
        }
        drawPath(path = spine, color = BillSafeColors.Vermilion)

        val facet = Path().apply {
            moveTo(29.8f * u, 22f * u)
            lineTo(40.3f * u, 29.8f * u)
            lineTo(29.8f * u, 37.5f * u)
            close()
        }
        drawPath(path = facet, color = Color(0xFFFF967A).copy(alpha = 0.34f))
    }
}

/**
 * Clean white 20dp card with soft warm shadow (defaults unified across the app).
 */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = BillSafeColors.Surface,
    borderColor: Color = BillSafeColors.LineSoft,
    cornerRadius: Dp = BillSafeRadius.Card,
    contentPadding: Dp = 16.dp,
    popShadow: Boolean = false,
    shadowColor: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit
) {
    val resolvedRadius = if (cornerRadius == 0.dp) BillSafeRadius.Card else cornerRadius
    Card(
        modifier = modifier
            .fillMaxWidth()
            .softCardShadow(cornerRadius = resolvedRadius, elevation = 5.dp),
        shape = RoundedCornerShape(resolvedRadius),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/** Prominent white 20dp hero card with soft elevation. */
@Composable
fun DarkHeroCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = BillSafeRadius.Card,
    contentPadding: Dp = 24.dp,
    accentShadow: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .softCardShadow(cornerRadius = cornerRadius, elevation = 8.dp),
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(containerColor = BillSafeColors.Surface),
        border = BorderStroke(1.dp, BillSafeColors.LineSoft),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun SignalHeaderCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = BillSafeRadius.Card,
    contentPadding: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    DarkHeroCard(
        modifier = modifier,
        cornerRadius = cornerRadius,
        contentPadding = contentPadding,
        content = content
    )
}

/**
 * Tactile 48dp+ button: 100ms press scale (disabled automatically under system reduced motion).
 */
@Composable
fun PopButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = BillSafeColors.Primary,
    contentColor: Color = BillSafeColors.Ink,
    shadowColor: Color = Color.Transparent,
    cornerRadius: Dp = BillSafeRadius.Control,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val resolvedRadius = if (cornerRadius == 0.dp) BillSafeRadius.Control else cornerRadius
    val shape = RoundedCornerShape(resolvedRadius)

    val pressScale by animateFloatAsState(
        targetValue = if (!reducedMotion && pressed && enabled) 0.97f else 1f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else BillSafeMotion.PRESS_MS),
        label = "btnScale"
    )

    val resolvedBg = if (!enabled) BillSafeColors.SurfaceMuted else containerColor
    val resolvedFg = when {
        !enabled -> BillSafeColors.InkMuted
        resolvedBg == BillSafeColors.Ink ||
            resolvedBg == BillSafeColors.Primary ||
            resolvedBg == BillSafeColors.Vermilion ||
            resolvedBg == BillSafeColors.SignalRed ||
            resolvedBg == BillSafeColors.Emerald -> Color.White
        else -> BillSafeColors.Ink
    }
    val borderColor = when {
        !enabled -> BillSafeColors.LineSoft
        resolvedBg == BillSafeColors.Ink ||
            resolvedBg == BillSafeColors.Primary ||
            resolvedBg == BillSafeColors.Vermilion ||
            resolvedBg == BillSafeColors.SignalRed ||
            resolvedBg == BillSafeColors.Emerald -> resolvedBg
        else -> BillSafeColors.ControlBorder
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                alpha = if (enabled) 1f else 0.6f
            }
            .clip(shape)
            .background(resolvedBg, shape)
            .border(1.dp, borderColor, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides resolvedFg) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                content = content
            )
        }
    }
}

/** Readable 12sp rounded tag — never sub-12sp micro-type. */
@Composable
fun StickerBadge(
    text: String,
    background: Color = BillSafeColors.SurfaceMuted,
    contentColor: Color = BillSafeColors.InkMuted,
    dotColor: Color? = null,
    rotationDegrees: Float = 0f,
    modifier: Modifier = Modifier
) {
    val resolvedFg = when (background) {
        BillSafeColors.SignalRed, BillSafeColors.Vermilion, BillSafeColors.Ink, BillSafeColors.Primary, BillSafeColors.Emerald -> Color.White
        BillSafeColors.Secondary, BillSafeColors.Header, BillSafeColors.SignalCyan -> BillSafeColors.Ink
        else -> contentColor
    }
    val borderColor = when (background) {
        BillSafeColors.SignalRed, BillSafeColors.Vermilion, BillSafeColors.Ink, BillSafeColors.Primary, BillSafeColors.Emerald -> background
        BillSafeColors.Secondary -> BillSafeColors.Stone
        BillSafeColors.EmeraldSoft -> BillSafeColors.EmeraldBorder
        BillSafeColors.WarningSoft -> BillSafeColors.WarningBorder
        BillSafeColors.SignalRedSoft -> BillSafeColors.SignalRedBorder
        else -> BillSafeColors.LineSoft
    }
    val shape = RoundedCornerShape(BillSafeRadius.Pill)
    Row(
        modifier = modifier
            .background(background, shape)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(dotColor, CircleShape)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = resolvedFg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TintedIconBadge(
    icon: ImageVector,
    background: Color,
    tint: Color,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    cornerRadius: Dp = BillSafeRadius.Thumb,
    outlined: Boolean = true,
    modifier: Modifier = Modifier
) {
    val resolvedRadius = if (cornerRadius == 0.dp) BillSafeRadius.Thumb else cornerRadius
    val shape = RoundedCornerShape(resolvedRadius)
    Box(
        modifier = modifier
            .size(size)
            .background(background, shape)
            .then(
                if (outlined) Modifier.border(1.dp, BillSafeColors.LineSoft, shape)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun PillBadge(
    text: String,
    background: Color,
    border: Color = BillSafeColors.LineSoft,
    contentColor: Color,
    icon: ImageVector? = null,
    dotColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(BillSafeRadius.Pill)
    Row(
        modifier = modifier
            .background(background, shape)
            .border(1.dp, border, shape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(4.dp))
        } else if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(dotColor, CircleShape)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class BadgeStyle(
    val background: Color,
    val border: Color,
    val text: Color,
    val icon: ImageVector
)

/** Separate, icon+label status pill — never relies on color alone. */
@Composable
fun WarrantyBadge(status: WarrantyStatus, label: String, modifier: Modifier = Modifier) {
    val style = when (status) {
        WarrantyStatus.COVERED -> BadgeStyle(
            BillSafeColors.EmeraldSoft,
            BillSafeColors.EmeraldBorder,
            BillSafeColors.Emerald,
            Icons.Rounded.CheckCircle
        )
        WarrantyStatus.EXPIRING_SOON -> BadgeStyle(
            BillSafeColors.WarningSoft,
            BillSafeColors.WarningBorder,
            BillSafeColors.WarningText,
            Icons.Rounded.Schedule
        )
        WarrantyStatus.EXPIRED -> BadgeStyle(
            BillSafeColors.SignalRedSoft,
            BillSafeColors.SignalRedBorder,
            BillSafeColors.SignalRed,
            Icons.Rounded.ErrorOutline
        )
        WarrantyStatus.UNKNOWN -> BadgeStyle(
            BillSafeColors.UnknownSoft,
            BillSafeColors.UnknownBorder,
            BillSafeColors.UnknownText,
            Icons.AutoMirrored.Rounded.HelpOutline
        )
    }
    PillBadge(
        text = label,
        background = style.background,
        border = style.border,
        contentColor = style.text,
        icon = style.icon,
        modifier = modifier
    )
}

@Composable
fun ReadinessBadge(status: ReadinessStatus, score: Int, modifier: Modifier = Modifier) {
    val style = when (status) {
        ReadinessStatus.READY -> BadgeStyle(
            BillSafeColors.EmeraldSoft,
            BillSafeColors.EmeraldBorder,
            BillSafeColors.Emerald,
            Icons.Rounded.CheckCircle
        )
        ReadinessStatus.REVIEW -> BadgeStyle(
            BillSafeColors.WarningSoft,
            BillSafeColors.WarningBorder,
            BillSafeColors.WarningText,
            Icons.Rounded.Schedule
        )
        ReadinessStatus.AT_RISK -> BadgeStyle(
            BillSafeColors.SignalRedSoft,
            BillSafeColors.SignalRedBorder,
            BillSafeColors.SignalRed,
            Icons.Rounded.ErrorOutline
        )
    }
    PillBadge(
        text = "${status.label} · $score%",
        background = style.background,
        border = style.border,
        contentColor = style.text,
        icon = style.icon,
        modifier = modifier
    )
}

@Composable
fun AnimatedLifespanBar(
    percent: Int,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    trackColor: Color = BillSafeColors.LineSoft,
    fillColor: Color = when {
        percent >= 80 -> BillSafeColors.SignalRed
        percent >= 60 -> BillSafeColors.WarningText
        else -> BillSafeColors.SignalMint
    }
) {
    val reducedMotion = rememberReducedMotion()
    val targetFraction = (percent / 100f).coerceIn(0f, 1f)
    var animatedTarget by remember { mutableFloatStateOf(if (reducedMotion) targetFraction else 0f) }
    LaunchedEffect(targetFraction) {
        animatedTarget = targetFraction
    }
    val progress by animateFloatAsState(
        targetValue = animatedTarget,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else BillSafeMotion.CONFIRM_MS,
            easing = FastOutSlowInEasing
        ),
        label = "lifespanBar"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(trackColor, RoundedCornerShape(BillSafeRadius.Pill))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .graphicsLayer {
                    scaleX = progress.coerceAtLeast(if (percent > 0) 0.03f else 0f)
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .background(fillColor, RoundedCornerShape(BillSafeRadius.Pill))
        )
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color = BillSafeColors.Ink,
    containerColor: Color = BillSafeColors.Surface,
    borderColor: Color = BillSafeColors.LineSoft,
    modifier: Modifier = Modifier
) {
    SectionCard(
        modifier = modifier,
        containerColor = containerColor,
        borderColor = borderColor,
        cornerRadius = BillSafeRadius.Card,
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = BillSafeColors.InkMuted
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            color = BillSafeColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = BillSafeColors.InkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
