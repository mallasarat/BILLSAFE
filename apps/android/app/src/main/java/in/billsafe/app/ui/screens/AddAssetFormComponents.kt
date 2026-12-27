package `in`.billsafe.app.ui.screens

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.billsafe.app.core.AssetCategory
import `in`.billsafe.app.core.AssetRecord
import `in`.billsafe.app.core.BillValidity
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.ParsedInvoiceFields
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.TintedIconBadge
import `in`.billsafe.app.ui.theme.BillSafeColors
import java.time.Instant
import java.time.ZoneOffset

internal val WARRANTY_PRESETS = listOf(
    0 to "None",
    6 to "6m",
    12 to "1y",
    24 to "2y",
    36 to "3y",
    60 to "5y"
)

internal fun shortCategoryLabel(category: AssetCategory): String = when (category) {
    AssetCategory.AC -> "AC"
    AssetCategory.REFRIGERATOR -> "Fridge"
    AssetCategory.WASHING_MACHINE -> "Washer"
    AssetCategory.RO_PURIFIER -> "RO"
    AssetCategory.WATER_HEATER -> "Geyser"
    AssetCategory.TV -> "TV"
    AssetCategory.SMARTPHONE -> "Phone"
    AssetCategory.LAPTOP -> "Laptop"
    AssetCategory.TABLET -> "Tablet"
    AssetCategory.INVERTER_BATTERY -> "Inverter"
    AssetCategory.TYRES -> "Tyres"
    AssetCategory.VEHICLE -> "Vehicle"
    AssetCategory.AUDIO -> "Audio"
    AssetCategory.MICROWAVE -> "Microwave"
    AssetCategory.OTHER -> "Other"
}

@Composable
internal fun neoFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White,
    unfocusedContainerColor = BillSafeColors.Canvas,
    focusedBorderColor = BillSafeColors.Ink,
    unfocusedBorderColor = BillSafeColors.ControlBorder.copy(alpha = 0.55f)
)

@Composable
internal fun InvalidBillDialog(
    info: ParsedInvoiceFields,
    onDismiss: () -> Unit,
    onClickPicture: () -> Unit,
    onUpload: () -> Unit
) {
    val isNoText = info.validity == BillValidity.NO_TEXT
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(12.dp),
        icon = {
            TintedIconBadge(
                icon = if (isNoText) Icons.Rounded.ErrorOutline else Icons.Rounded.WarningAmber,
                background = if (isNoText) BillSafeColors.PopCoral else BillSafeColors.PopButter,
                tint = if (isNoText) Color.White else BillSafeColors.Ink,
                size = 48.dp,
                iconSize = 24.dp,
                cornerRadius = 0.dp,
                outlined = true
            )
        },
        title = {
            Text(
                if (isNoText) "No bill data found" else "Doesn't look like a bill",
                style = MaterialTheme.typography.titleLarge,
                color = BillSafeColors.Ink
            )
        },
        text = {
            Text(
                "${info.validityMessage}\n\nYour attached file will still be saved privately if you tap Save Bill — you can enter item, seller, date, and amount manually.",
                style = MaterialTheme.typography.bodyMedium,
                color = BillSafeColors.InkMuted
            )
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PopButton(
                    onClick = onClickPicture,
                    containerColor = BillSafeColors.SignalRed,
                    contentColor = Color.White,
                    cornerRadius = 0.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        "Click a picture",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }
                PopButton(
                    onClick = onUpload,
                    containerColor = BillSafeColors.Emerald,
                    contentColor = Color.White,
                    shadowColor = BillSafeColors.Brand500,
                    cornerRadius = 0.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        "Upload",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Keep file & enter manually", color = BillSafeColors.Ink, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PurchaseDatePickerDialog(
    purchaseDate: String,
    onDismiss: () -> Unit,
    onDateSelected: (String) -> Unit
) {
    val initialMillis = DateUtilsIst.normalizeDateInput(purchaseDate)
        ?.let { DateUtilsIst.parseIsoOrNull(it)?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toEpochMilli() }
        ?: System.currentTimeMillis()
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let { millis ->
                    val local = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    onDateSelected(local.toString())
                }
                onDismiss()
            }) { Text("Use date") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    ) {
        DatePicker(state = pickerState)
    }
}

@Composable
internal fun DuplicateBillDialog(
    duplicate: AssetRecord,
    reason: String = "same store, bill number, and date",
    onDismiss: () -> Unit,
    onConfirmSave: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(20.dp),
        title = { Text("Already saved?", style = MaterialTheme.typography.headlineMedium, color = BillSafeColors.Ink) },
        text = {
            Text(
                "You already have “${duplicate.name}” with the $reason. Save this one too?",
                style = MaterialTheme.typography.bodyMedium,
                color = BillSafeColors.InkMuted
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirmSave) {
                Text("Save anyway", color = BillSafeColors.Ink, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = BillSafeColors.InkMuted) }
        }
    )
}

/** Silky 60fps top-to-bottom Swiss-Pop laser scanning overlay with lime corner brackets. */
@Composable
internal fun BillScanOverlay(
    stageLabel: String,
    progress: Float
) {
    val infinite = rememberInfiniteTransition(label = "billScan")
    val sweep by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scanLaser"
    )

    Box(modifier = Modifier.fillMaxSize().background(BillSafeColors.ScrimDark)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val pad = 16.dp.toPx()
            val arm = 22.dp.toPx()
            val stroke = 3.5.dp.toPx()
            val lime = BillSafeColors.SignalRed

            // Four Electric Lime targeting corner brackets
            drawLine(lime, Offset(pad, pad), Offset(pad + arm, pad), stroke, StrokeCap.Round)
            drawLine(lime, Offset(pad, pad), Offset(pad, pad + arm), stroke, StrokeCap.Round)

            drawLine(lime, Offset(w - pad, pad), Offset(w - pad - arm, pad), stroke, StrokeCap.Round)
            drawLine(lime, Offset(w - pad, pad), Offset(w - pad, pad + arm), stroke, StrokeCap.Round)

            drawLine(lime, Offset(pad, h - pad), Offset(pad + arm, h - pad), stroke, StrokeCap.Round)
            drawLine(lime, Offset(pad, h - pad), Offset(pad, h - pad - arm), stroke, StrokeCap.Round)

            drawLine(lime, Offset(w - pad, h - pad), Offset(w - pad - arm, h - pad), stroke, StrokeCap.Round)
            drawLine(lime, Offset(w - pad, h - pad), Offset(w - pad, h - pad - arm), stroke, StrokeCap.Round)

            // Moving top-to-bottom scan laser + soft mint sweep trail
            val beamY = pad + (h - pad * 2f) * sweep
            val trailTop = (beamY - 46.dp.toPx()).coerceAtLeast(pad)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, BillSafeColors.ScanGlow, BillSafeColors.ScanBeam),
                    startY = trailTop,
                    endY = beamY
                ),
                topLeft = Offset(pad, trailTop),
                size = Size(w - pad * 2f, (beamY - trailTop).coerceAtLeast(1f))
            )
            drawLine(
                color = lime,
                start = Offset(pad - 4.dp.toPx(), beamY),
                end = Offset(w - pad + 4.dp.toPx(), beamY),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Bottom floating stage pill + thin progress bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(BillSafeColors.Ink)
                    .border(1.5.dp, BillSafeColors.SignalRed, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$stageLabel  ${(progress * 100).toInt().coerceIn(5, 100)}%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = Color.White
                )
            }
        }
    }
}
