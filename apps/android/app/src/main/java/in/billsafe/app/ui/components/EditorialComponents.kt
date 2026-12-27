package `in`.billsafe.app.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.rounded.Microwave
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Tablet
import androidx.compose.material.icons.rounded.TireRepair
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import `in`.billsafe.app.core.DateUtilsIst
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.core.AssetCategory
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.BillSafeMotion
import `in`.billsafe.app.ui.theme.BillSafeRadius
import `in`.billsafe.app.ui.theme.SpaceGroteskFontFamily
import `in`.billsafe.app.ui.theme.rememberReducedMotion

/** Returns today's ISO date in the configured timezone, refreshing automatically on ON_RESUME (midnight rollover / travel). */
@Composable
fun rememberTodayIso(timezone: String?): String {
    val lifecycleOwner = LocalLifecycleOwner.current
    var today by remember(timezone) { mutableStateOf(DateUtilsIst.todayIso(timezone)) }
    DisposableEffect(lifecycleOwner, timezone) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                today = DateUtilsIst.todayIso(timezone)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return today
}

/** Tracked uppercase editorial eyebrow label with optional Vermilion indicator dot. */
@Composable
fun EditorialEyebrow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = BillSafeColors.InkMuted,
    dotColor: Color? = null
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(dotColor, CircleShape)
            )
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text.uppercase(),
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Crisp category icon tile mirroring web's CategoryIcon.tsx on warm stone #E9E6DE. */
@Composable
fun CategoryIconTile(
    category: AssetCategory,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val icon: ImageVector = when (category) {
        AssetCategory.AC -> Icons.Rounded.AcUnit
        AssetCategory.REFRIGERATOR -> Icons.Rounded.Kitchen
        AssetCategory.WASHING_MACHINE -> Icons.Rounded.LocalLaundryService
        AssetCategory.RO_PURIFIER -> Icons.Rounded.WaterDrop
        AssetCategory.WATER_HEATER -> Icons.Rounded.Whatshot
        AssetCategory.TV -> Icons.Rounded.Tv
        AssetCategory.SMARTPHONE -> Icons.Rounded.PhoneAndroid
        AssetCategory.LAPTOP -> Icons.Rounded.Laptop
        AssetCategory.TABLET -> Icons.Rounded.Tablet
        AssetCategory.INVERTER_BATTERY -> Icons.Rounded.BatteryChargingFull
        AssetCategory.TYRES -> Icons.Rounded.TireRepair
        AssetCategory.VEHICLE -> Icons.Rounded.DirectionsCar
        AssetCategory.AUDIO -> Icons.Rounded.Headphones
        AssetCategory.MICROWAVE -> Icons.Rounded.Microwave
        AssetCategory.OTHER -> Icons.Rounded.Inventory2
    }
    val shape = RoundedCornerShape(BillSafeRadius.Control)
    Box(
        modifier = modifier
            .size(size)
            .background(BillSafeColors.SurfaceMuted, shape)
            .border(1.dp, BillSafeColors.LineSoft, shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BillSafeColors.Ink,
            modifier = Modifier.size(size * 0.48f)
        )
    }
}

/** Swiss indexed section rule (`01` / title / right-aligned tabular metadata). */
@Composable
fun EditorialSectionRule(
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    trailingColor: Color = BillSafeColors.InkMuted,
    onTrailingClick: (() -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title.uppercase(),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
                color = BillSafeColors.InkMuted
            )
            if (trailing != null) {
                Text(
                    text = trailing,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = trailingColor,
                    modifier = if (onTrailingClick != null) {
                        Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .clickable(onClick = onTrailingClick)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    } else Modifier
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(BillSafeColors.Ink)
        )
    }
}

data class EditorialMetric(
    val label: String,
    val value: String,
    val valueColor: Color = BillSafeColors.Ink
)

/** Hairline-divided Swiss 3-column summary metric strip with Space Grotesk tabular numerals. */
@Composable
fun EditorialMetricStrip(
    metrics: List<EditorialMetric>,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(BillSafeRadius.Card)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(shape)
            .background(BillSafeColors.Surface)
            .border(1.dp, BillSafeColors.LineSoft, shape)
    ) {
        metrics.forEachIndexed { idx, metric ->
            if (idx > 0) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(BillSafeColors.LineSoft)
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                Text(
                    text = metric.label.uppercase(),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    color = BillSafeColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = metric.value,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = metric.valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Deep Charcoal #171614 architectural hero banner with subtle geometric Vermilion accent. */
@Composable
fun EditorialDarkBanner(
    modifier: Modifier = Modifier,
    showCornerAccent: Boolean = true,
    contentPadding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(BillSafeRadius.Card),
        colors = CardDefaults.cardColors(containerColor = BillSafeColors.Dark),
        border = BorderStroke(1.dp, BillSafeColors.Dark),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (showCornerAccent) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 24.dp, y = 24.dp)
                        .size(96.dp)
                        .graphicsLayer { rotationZ = 14f }
                        .background(
                            BillSafeColors.Vermilion.copy(alpha = 0.18f),
                            RoundedCornerShape(6.dp)
                        )
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content
            )
        }
    }
}

/** Swiss step rail: `01 CAPTURE — 02 CONFIRM — 03 SAVE`. */
@Composable
fun EditorialStepRail(
    steps: List<String>,
    activeIndex: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { idx, label ->
            val isDone = idx < activeIndex
            val isActive = idx == activeIndex
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(
                        color = if (isActive) BillSafeColors.Dark else Color.Transparent,
                        shape = RoundedCornerShape(3.dp)
                    )
                    .padding(horizontal = if (isActive) 8.dp else 2.dp, vertical = 4.dp)
            ) {
                if (isDone) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = BillSafeColors.Vermilion,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                }
                Text(
                    text = "0${idx + 1} ${label.uppercase()}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = if (isActive || isDone) FontWeight.Bold else FontWeight.Medium,
                    letterSpacing = 0.7.sp,
                    color = when {
                        isActive -> Color.White
                        isDone -> BillSafeColors.Ink
                        else -> BillSafeColors.InkMuted
                    },
                    maxLines = 1
                )
            }
            if (idx < steps.lastIndex) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                        .height(1.dp)
                        .background(
                            if (idx < activeIndex) BillSafeColors.Vermilion else BillSafeColors.LineStrong
                        )
                )
            }
        }
    }
}

/** Moodboard horizontal segmented tab bar (`Overview / Documents / Warranty`). */
@Composable
fun EditorialSegmentedTabs(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val shape = RoundedCornerShape(BillSafeRadius.Control)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(BillSafeColors.Surface)
            .border(1.dp, BillSafeColors.LineSoft, shape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        items.forEachIndexed { idx, label ->
            val isSelected = idx == selectedIndex
            val bg by animateColorAsState(
                targetValue = if (isSelected) BillSafeColors.Dark else Color.Transparent,
                animationSpec = tween(if (reducedMotion) 0 else BillSafeMotion.PRESS_MS),
                label = "tabBg"
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) Color.White else BillSafeColors.InkMuted,
                animationSpec = tween(if (reducedMotion) 0 else BillSafeMotion.PRESS_MS),
                label = "tabFg"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 42.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(bg)
                    .semantics { selected = isSelected }
                    .clickable { onSelect(idx) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Moodboard Screen 2 dashed upload dropzone drawn cleanly with Compose PathEffect. */
@Composable
fun EditorialDashedDropzone(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val strokeColor = if (pressed) BillSafeColors.Vermilion else BillSafeColors.ControlBorder
    val bgColor = if (pressed) BillSafeColors.SignalRedSoft.copy(alpha = 0.35f) else BillSafeColors.Surface

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val s = if (!reducedMotion && pressed) 0.99f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(BillSafeRadius.Card))
            .background(bgColor)
            .drawBehind {
                val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                drawRoundRect(
                    color = strokeColor,
                    style = Stroke(width = 1.4.dp.toPx(), pathEffect = dash),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 34.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(BillSafeColors.SurfaceMuted, RoundedCornerShape(BillSafeRadius.Control))
                    .border(
                        1.dp,
                        if (pressed) BillSafeColors.Vermilion else BillSafeColors.LineSoft,
                        RoundedCornerShape(BillSafeRadius.Control)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (pressed) BillSafeColors.Vermilion else BillSafeColors.Ink,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = BillSafeColors.Ink,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = BillSafeColors.InkMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Crisp vector receipt barcode strip rendered directly on Compose Canvas. */
@Composable
fun EditorialBarcodeStrip(
    modifier: Modifier = Modifier,
    height: Dp = 28.dp,
    barColor: Color = BillSafeColors.Ink
) {
    val pattern = remember {
        listOf(2, 1, 1, 2, 3, 1, 1, 1, 2, 2, 1, 3, 1, 2, 1, 1, 3, 2, 1, 1, 2, 1, 3, 1, 1, 2, 2, 1, 1, 3, 1, 2)
    }
    val totalUnits = remember(pattern) { pattern.sum().toFloat() }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val unitW = size.width / totalUnits
        var x = 0f
        pattern.forEachIndexed { idx, units ->
            val w = units * unitW
            if (idx % 2 == 0) {
                drawRect(
                    color = barColor,
                    topLeft = Offset(x, 0f),
                    size = Size(w, size.height)
                )
            }
            x += w
        }
    }
}
