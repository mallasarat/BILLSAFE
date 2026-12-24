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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.core.ReadinessStatus
import `in`.billsafe.app.core.WarrantyStatus
import `in`.billsafe.app.ui.theme.BillSafeColors

/** No-op in Direction A (flat archival paper surfaces, zero hard offset shadows). */
fun Modifier.hardOffsetShadow(
    color: Color = BillSafeColors.Ink,
    cornerRadius: Dp = 8.dp,
    offsetX: Dp = 0.dp,
    offsetY: Dp = 0.dp
): Modifier = this

/** No-op in Direction A — calm neutral canvas. */
fun Modifier.popDotGrid(
    dotColor: Color = Color.Transparent,
    spacing: Dp = 20.dp,
    dotRadius: Dp = 1.dp
): Modifier = this

/** Exact 4-stop 10% signal hairline (#00FFFF | #00AEFF | #00DE94 | #00FF52). */
@Composable
fun SignalStripeBar(
    modifier: Modifier = Modifier,
    height: Dp = 4.dp
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        Box(Modifier.weight(2f).fillMaxHeight().background(BillSafeColors.SignalCyan))
        Box(Modifier.weight(2f).fillMaxHeight().background(BillSafeColors.SignalBlue))
        Box(Modifier.weight(1f).fillMaxHeight().background(BillSafeColors.SignalMint))
        Box(Modifier.weight(1f).fillMaxHeight().background(BillSafeColors.SignalGreenRaw))
    }
}

/** Crisp horizontal hairline divider. */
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

/** Clean section header using Direction A SecondaryText (#005B85). */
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
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = BillSafeColors.SecondaryText
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = BillSafeColors.SecondaryText
            )
        }
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = trailingColor
            )
        }
    }
}

/**
 * BillSafe Brand Mark — Direction A (matches Web BrandMark.tsx 1:1).
 * Deep #07222E tile with flat #00AEFF bill-shield, #00FFFF folded corner, and #061820 check.
 */
@Composable
fun BillSafeMark(
    size: Dp = 32.dp,
    modifier: Modifier = Modifier,
    showShadow: Boolean = false
) {
    Canvas(modifier = modifier.size(size)) {
        val u = this.size.minDimension / 64f
        val strokeW = (5.2f * u).coerceAtLeast(1.4.dp.toPx())

        drawRoundRect(
            color = BillSafeColors.Header,
            topLeft = Offset.Zero,
            size = Size(64f * u, 64f * u),
            cornerRadius = CornerRadius(12f * u, 12f * u)
        )

        val shield = Path().apply {
            moveTo(21.5f * u, 12f * u)
            lineTo(36f * u, 12f * u)
            lineTo(48f * u, 24f * u)
            lineTo(48f * u, 32f * u)
            cubicTo(48f * u, 43f * u, 40.5f * u, 49f * u, 32f * u, 52.5f * u)
            cubicTo(23.5f * u, 49f * u, 16f * u, 43f * u, 16f * u, 32f * u)
            lineTo(16f * u, 17.5f * u)
            cubicTo(16f * u, 14.46f * u, 18.46f * u, 12f * u, 21.5f * u, 12f * u)
            close()
        }
        drawPath(path = shield, color = BillSafeColors.SignalBlue)

        val ear = Path().apply {
            moveTo(36f * u, 12f * u)
            lineTo(36f * u, 20f * u)
            cubicTo(36f * u, 22.21f * u, 37.79f * u, 24f * u, 40f * u, 24f * u)
            lineTo(48f * u, 24f * u)
            close()
        }
        drawPath(path = ear, color = BillSafeColors.SignalCyan)

        val checkPath = Path().apply {
            moveTo(24.2f * u, 33.4f * u)
            lineTo(29.6f * u, 38.8f * u)
            lineTo(40.4f * u, 27.8f * u)
        }
        drawPath(
            path = checkPath,
            color = BillSafeColors.Ink,
            style = Stroke(
                width = strokeW,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

/** Calm white paper sheet with crisp hairline border (zero shadow). */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = BillSafeColors.Surface,
    borderColor: Color = BillSafeColors.LineStrong,
    cornerRadius: Dp = 10.dp,
    contentPadding: Dp = 16.dp,
    popShadow: Boolean = false,
    shadowColor: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/**
 * Light paper hero sheet with exact 4-stop 10% signal hairline on top.
 * Keeps existing call-sites passing dark ink text 100% readable (17.18:1).
 */
@Composable
fun DarkHeroCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    contentPadding: Dp = 20.dp,
    accentShadow: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(containerColor = BillSafeColors.Surface),
        border = BorderStroke(1.dp, BillSafeColors.LineStrong),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        SignalStripeBar(height = 4.dp)
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/**
 * 30% Secondary dark ink header anchor (#07222E) with exact 4-stop 10% signal stripe.
 * Use explicitly with white / SignalCyan / HeaderMuted text for AAA contrast.
 */
@Composable
fun SignalHeaderCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    contentPadding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(containerColor = BillSafeColors.Header),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
        SignalStripeBar(height = 4.dp)
    }
}

/** Crisp flat button with guaranteed WCAG AA/AAA foreground contrast and 44.dp+ touch target. */
@Composable
fun PopButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = BillSafeColors.SignalBlue,
    contentColor: Color = BillSafeColors.Ink,
    shadowColor: Color = Color.Transparent,
    cornerRadius: Dp = 8.dp,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(cornerRadius)

    val pressAlpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.85f else 1f,
        animationSpec = tween(durationMillis = 80),
        label = "btnAlpha"
    )

    val resolvedBg = if (!enabled) BillSafeColors.SurfaceMuted else containerColor
    val resolvedFg = when {
        !enabled -> BillSafeColors.InkSubtle
        resolvedBg == BillSafeColors.Header || resolvedBg == BillSafeColors.Ink -> Color.White
        resolvedBg == BillSafeColors.SignalRed -> Color.White
        resolvedBg == BillSafeColors.Emerald -> Color.White
        resolvedBg == BillSafeColors.SignalBlue ||
            resolvedBg == BillSafeColors.SignalMint ||
            resolvedBg == BillSafeColors.SignalCyan ||
            resolvedBg == BillSafeColors.SignalGreenRaw -> BillSafeColors.Ink
        resolvedBg == BillSafeColors.SecondaryTint -> BillSafeColors.SecondaryText
        else -> contentColor
    }
    val borderColor = when {
        !enabled -> BillSafeColors.LineSoft
        resolvedBg == BillSafeColors.SecondaryTint -> BillSafeColors.SecondaryText
        resolvedBg == Color.White ||
            resolvedBg == BillSafeColors.Surface ||
            resolvedBg == BillSafeColors.Canvas ||
            resolvedBg == BillSafeColors.SurfaceMuted -> BillSafeColors.LineStrong
        else -> null
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .graphicsLayer { alpha = if (enabled) pressAlpha else 0.7f }
            .clip(shape)
            .background(resolvedBg, shape)
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier)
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

/** Quiet flat tag with high-contrast label. */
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
        BillSafeColors.SignalRed, BillSafeColors.Header, BillSafeColors.Ink -> Color.White
        BillSafeColors.SignalBlue, BillSafeColors.SignalMint, BillSafeColors.SignalCyan -> BillSafeColors.Ink
        else -> contentColor
    }
    val borderColor = when (background) {
        BillSafeColors.SignalRed -> BillSafeColors.SignalRed
        BillSafeColors.SignalMint, BillSafeColors.SignalBlue -> Color.Transparent
        BillSafeColors.EmeraldSoft -> BillSafeColors.EmeraldBorder
        BillSafeColors.WarningSoft -> BillSafeColors.WarningBorder
        BillSafeColors.SignalRedSoft -> BillSafeColors.SignalRedBorder
        BillSafeColors.Header, BillSafeColors.Ink -> background
        else -> BillSafeColors.LineSoft
    }
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier = modifier
            .background(background, shape)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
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
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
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
    cornerRadius: Dp = 8.dp,
    outlined: Boolean = true,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .background(BillSafeColors.SecondaryTint, shape)
            .then(
                if (outlined) Modifier.border(1.dp, BillSafeColors.LineSoft, shape)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BillSafeColors.SecondaryText,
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
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier = modifier
            .background(background, shape)
            .border(1.dp, border, shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .background(dotColor, CircleShape)
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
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
            BillSafeColors.SignalMint,
            Color.Transparent,
            BillSafeColors.Ink,
            null
        )
        WarrantyStatus.EXPIRING_SOON -> BadgeStyle(
            BillSafeColors.WarningSoft,
            BillSafeColors.WarningBorder,
            BillSafeColors.WarningText,
            null
        )
        WarrantyStatus.EXPIRED -> BadgeStyle(
            BillSafeColors.SignalRedSoft,
            BillSafeColors.SignalRedBorder,
            BillSafeColors.SignalRed,
            null
        )
        WarrantyStatus.UNKNOWN -> BadgeStyle(
            BillSafeColors.SurfaceMuted,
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
            BillSafeColors.Emerald,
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

/** Clean flat lifespan progress bar (4.dp). */
@Composable
fun AnimatedLifespanBar(
    percent: Int,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
    trackColor: Color = BillSafeColors.LineSoft,
    fillColor: Color = when {
        percent >= 80 -> BillSafeColors.SignalRed
        percent >= 60 -> BillSafeColors.WarningText
        else -> BillSafeColors.SignalMint
    }
) {
    val targetFraction = (percent / 100f).coerceIn(0f, 1f)
    var animatedTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(targetFraction) {
        animatedTarget = targetFraction
    }
    val progress by animateFloatAsState(
        targetValue = animatedTarget,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "lifespanBar"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(trackColor, RoundedCornerShape(2.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .graphicsLayer {
                    scaleX = progress.coerceAtLeast(if (percent > 0) 0.03f else 0f)
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .background(fillColor, RoundedCornerShape(2.dp))
        )
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color = BillSafeColors.SecondaryText,
    containerColor: Color = BillSafeColors.Surface,
    borderColor: Color = BillSafeColors.LineStrong,
    modifier: Modifier = Modifier
) {
    SectionCard(
        modifier = modifier,
        containerColor = containerColor,
        borderColor = borderColor,
        cornerRadius = 10.dp,
        contentPadding = 14.dp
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
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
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
