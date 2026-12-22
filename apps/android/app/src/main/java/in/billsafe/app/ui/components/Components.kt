package `in`.billsafe.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.core.ReadinessStatus
import `in`.billsafe.app.core.WarrantyStatus
import `in`.billsafe.app.ui.theme.BillSafeColors

/** No-op in Minimalist Swiss (kept for call-site compatibility across secondary screens). */
fun Modifier.hardOffsetShadow(
    color: Color = BillSafeColors.Ink,
    cornerRadius: Dp = 2.dp,
    offsetX: Dp = 0.dp,
    offsetY: Dp = 0.dp
): Modifier = this

/** No-op in Minimalist Swiss — pure gallery alabaster canvas with zero dot-grid clutter. */
fun Modifier.popDotGrid(
    dotColor: Color = Color.Transparent,
    spacing: Dp = 20.dp,
    dotRadius: Dp = 1.dp
): Modifier = this

/** Whisper-thin Swiss horizontal grid rule. */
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

/** Minimalist Swiss section header: quiet monospaced index (`01`) + clean title + subtle trailing label. */
@Composable
fun SwissSectionHeader(
    index: String,
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    trailingColor: Color = BillSafeColors.InkMuted
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = index,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.6.sp,
                color = BillSafeColors.SignalRed
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title.uppercase(),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.1.sp,
                color = BillSafeColors.InkMuted
            )
        }
        if (trailing != null) {
            Text(
                text = trailing.uppercase(),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.7.sp,
                color = trailingColor
            )
        }
    }
}

/**
 * Minimalist Swiss "Verified Pocket Vault" Logo Mark.
 *
 * Crisp carbon-black tile with a stark white bill peeking above an alabaster pocket,
 * a single Swiss Signal Red registration square, and a calm emerald verification check.
 * Flat, geometric, timeless, and completely shadow-free.
 */
@Composable
fun BillSafeMark(
    size: Dp = 32.dp,
    modifier: Modifier = Modifier,
    showShadow: Boolean = false
) {
    Canvas(modifier = modifier.size(size)) {
        val u = this.size.minDimension / 100f
        val strokeW = (4.8f * u).coerceAtLeast(1.3.dp.toPx())
        val tileRad = 14f * u

        // Clean carbon black base tile
        drawRoundRect(
            color = BillSafeColors.Ink,
            topLeft = Offset.Zero,
            size = Size(100f * u, 100f * u),
            cornerRadius = CornerRadius(tileRad, tileRad)
        )

        // Subtle stone peeking bill sheet
        drawRoundRect(
            color = Color(0xFFE5E5DF),
            topLeft = Offset(24f * u, 18f * u),
            size = Size(52f * u, 32f * u),
            cornerRadius = CornerRadius(3f * u, 3f * u)
        )

        // Swiss Signal Red registration dot (tiny square)
        drawRect(
            color = BillSafeColors.SignalRed,
            topLeft = Offset(61f * u, 24f * u),
            size = Size(9f * u, 9f * u)
        )

        // Crisp white vault pocket
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(18f * u, 38f * u),
            size = Size(64f * u, 44f * u),
            cornerRadius = CornerRadius(4f * u, 4f * u)
        )

        // Precision checkmark inside pocket
        val checkPath = Path().apply {
            moveTo(39f * u, 60f * u)
            lineTo(46.8f * u, 67.8f * u)
            lineTo(61.5f * u, 52.5f * u)
        }
        drawPath(
            path = checkPath,
            color = BillSafeColors.Emerald,
            style = Stroke(
                width = strokeW * 1.15f,
                cap = StrokeCap.Square,
                join = StrokeJoin.Miter
            )
        )
    }
}

/** Clean flat Swiss container with whisper-thin 1.dp hairline border (zero shadow). */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = BillSafeColors.Surface,
    borderColor: Color = BillSafeColors.LineSoft,
    cornerRadius: Dp = 4.dp,
    contentPadding: Dp = 16.dp,
    popShadow: Boolean = false,
    shadowColor: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit
) {
    val effectiveRadius = if (cornerRadius > 4.dp) 4.dp else cornerRadius
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(effectiveRadius),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/** Light-only Minimalist Swiss hero surface: clean white slab with hairline rule (zero dark bg). */
@Composable
fun DarkHeroCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 4.dp,
    contentPadding: Dp = 20.dp,
    accentShadow: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit
) {
    val effectiveRadius = if (cornerRadius > 4.dp) 4.dp else cornerRadius
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(effectiveRadius),
        colors = CardDefaults.cardColors(containerColor = BillSafeColors.Surface),
        border = BorderStroke(1.dp, BillSafeColors.LineSoft),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(BillSafeColors.Ink)
        )
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/** Crisp flat Minimalist Swiss button — carbon black primary or hairline secondary. */
@Composable
fun PopButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = BillSafeColors.Ink,
    contentColor: Color = Color.White,
    shadowColor: Color = Color.Transparent,
    cornerRadius: Dp = 3.dp,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val effectiveRadius = if (cornerRadius > 4.dp) 3.dp else cornerRadius
    val shape = RoundedCornerShape(effectiveRadius)

    val pressAlpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.82f else 1f,
        animationSpec = tween(durationMillis = 80),
        label = "swissBtnAlpha"
    )

    val resolvedBg = if (!enabled) BillSafeColors.SurfaceMuted else containerColor
    val resolvedFg = when {
        !enabled -> BillSafeColors.InkSubtle
        resolvedBg == BillSafeColors.Ink -> Color.White
        resolvedBg == BillSafeColors.SignalRed -> Color.White
        resolvedBg == BillSafeColors.Emerald -> Color.White
        else -> contentColor
    }
    val hasHairline = resolvedBg == Color.White ||
        resolvedBg == BillSafeColors.Surface ||
        resolvedBg == BillSafeColors.Canvas ||
        resolvedBg == BillSafeColors.SurfaceMuted ||
        resolvedBg == BillSafeColors.PopLime

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) pressAlpha else 0.7f }
            .clip(shape)
            .background(resolvedBg, shape)
            .then(
                if (hasHairline) Modifier.border(
                    1.dp,
                    if (enabled) BillSafeColors.LineStrong else BillSafeColors.LineSoft,
                    shape
                ) else Modifier
            )
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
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

/** Quiet Swiss metadata tag with optional status dot (flat, hairline, no shadow). */
@Composable
fun StickerBadge(
    text: String,
    background: Color = BillSafeColors.Surface,
    contentColor: Color = BillSafeColors.InkMuted,
    dotColor: Color? = null,
    rotationDegrees: Float = 0f,
    modifier: Modifier = Modifier
) {
    val isDarkBg = background == BillSafeColors.SignalRed || background == BillSafeColors.Ink
    val resolvedFg = if (isDarkBg) Color.White else contentColor
    val borderColor = when (background) {
        BillSafeColors.SignalRed -> BillSafeColors.SignalRed
        BillSafeColors.EmeraldSoft -> BillSafeColors.EmeraldBorder
        BillSafeColors.SignalRedSoft -> BillSafeColors.SignalRedBorder
        BillSafeColors.Ink -> BillSafeColors.Ink
        else -> BillSafeColors.LineSoft
    }
    val shape = RoundedCornerShape(2.dp)
    Row(
        modifier = modifier
            .background(background, shape)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .background(dotColor, CircleShape)
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = text.uppercase(),
            fontFamily = FontFamily.Monospace,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.7.sp,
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
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    cornerRadius: Dp = 3.dp,
    outlined: Boolean = true,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(if (cornerRadius > 4.dp) 3.dp else cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .background(BillSafeColors.SurfaceMuted, shape)
            .then(
                if (outlined) Modifier.border(1.dp, BillSafeColors.LineSoft, shape)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BillSafeColors.Ink,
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
    dotColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(2.dp)
    Row(
        modifier = modifier
            .background(background, shape)
            .border(1.dp, border, shape)
            .padding(horizontal = 6.dp, vertical = 2.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(4.5.dp)
                    .background(dotColor, CircleShape)
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = text.uppercase(),
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.6.sp,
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
    val dot: Color?
)

@Composable
fun WarrantyBadge(status: WarrantyStatus, label: String, modifier: Modifier = Modifier) {
    val style = when (status) {
        WarrantyStatus.COVERED -> BadgeStyle(
            BillSafeColors.EmeraldSoft,
            BillSafeColors.EmeraldBorder,
            BillSafeColors.EmeraldDeep,
            BillSafeColors.Emerald
        )
        WarrantyStatus.EXPIRING_SOON -> BadgeStyle(
            BillSafeColors.SignalRedSoft,
            BillSafeColors.SignalRedBorder,
            BillSafeColors.SignalRed,
            BillSafeColors.SignalRed
        )
        WarrantyStatus.EXPIRED -> BadgeStyle(
            BillSafeColors.SurfaceMuted,
            BillSafeColors.LineSoft,
            BillSafeColors.InkMuted,
            null
        )
        WarrantyStatus.UNKNOWN -> BadgeStyle(
            BillSafeColors.Surface,
            BillSafeColors.LineSoft,
            BillSafeColors.InkMuted,
            null
        )
    }
    PillBadge(
        text = label,
        background = style.background,
        border = style.border,
        contentColor = style.text,
        dotColor = style.dot,
        modifier = modifier
    )
}

@Composable
fun ReadinessBadge(status: ReadinessStatus, score: Int, modifier: Modifier = Modifier) {
    val style = when (status) {
        ReadinessStatus.READY -> BadgeStyle(
            BillSafeColors.EmeraldSoft,
            BillSafeColors.EmeraldBorder,
            BillSafeColors.EmeraldDeep,
            null
        )
        ReadinessStatus.REVIEW -> BadgeStyle(
            BillSafeColors.WarningSoft,
            BillSafeColors.WarningBorder,
            BillSafeColors.WarningText,
            null
        )
        ReadinessStatus.AT_RISK -> BadgeStyle(
            BillSafeColors.SignalRedSoft,
            BillSafeColors.SignalRedBorder,
            BillSafeColors.SignalRed,
            null
        )
    }
    PillBadge(
        text = "${status.label} · $score%",
        background = style.background,
        border = style.border,
        contentColor = style.text,
        dotColor = style.dot,
        modifier = modifier
    )
}

/** Razor-thin flat Swiss progress bar (3.dp default, zero heavy outline). */
@Composable
fun AnimatedLifespanBar(
    percent: Int,
    modifier: Modifier = Modifier,
    height: Dp = 3.dp,
    trackColor: Color = BillSafeColors.LineSoft,
    fillColor: Color = when {
        percent >= 80 -> BillSafeColors.SignalRed
        else -> BillSafeColors.Emerald
    }
) {
    val targetFraction = (percent / 100f).coerceIn(0f, 1f)
    var animatedTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(targetFraction) {
        animatedTarget = targetFraction
    }
    val progress by animateFloatAsState(
        targetValue = animatedTarget,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "swissBar"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(trackColor, RectangleShape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .graphicsLayer {
                    scaleX = progress.coerceAtLeast(if (percent > 0) 0.03f else 0f)
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .background(fillColor, RectangleShape)
        )
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color = BillSafeColors.InkMuted,
    containerColor: Color = BillSafeColors.Surface,
    borderColor: Color = BillSafeColors.LineSoft,
    modifier: Modifier = Modifier
) {
    SectionCard(
        modifier = modifier,
        containerColor = containerColor,
        borderColor = borderColor,
        cornerRadius = 4.dp,
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = BillSafeColors.InkMuted
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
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
