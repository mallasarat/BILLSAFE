package `in`.billsafe.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.core.AssetCategory
import `in`.billsafe.app.core.BillValidity
import `in`.billsafe.app.core.GstinValidationResult
import `in`.billsafe.app.core.MaintenancePreset
import `in`.billsafe.app.core.ParsedInvoiceFields
import `in`.billsafe.app.data.BillOcrResult
import `in`.billsafe.app.data.BillScanProgress
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.components.StickerBadge
import `in`.billsafe.app.ui.components.TintedIconBadge
import `in`.billsafe.app.ui.components.hardOffsetShadow
import `in`.billsafe.app.ui.theme.BillSafeColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BillUploadScanCard(
    isEdit: Boolean,
    isScanning: Boolean,
    scanProgress: BillScanProgress,
    lastOcrResult: BillOcrResult?,
    lastParsed: ParsedInvoiceFields?,
    pickedUri: Uri?,
    pickedIsPdf: Boolean,
    pickedIsImage: Boolean,
    previewBitmap: Bitmap?,
    rotation: Int,
    showRawOcr: Boolean,
    showPaste: Boolean,
    rawPaste: String,
    fieldShape: RoundedCornerShape,
    fieldColors: TextFieldColors,
    onToggleRawOcr: () -> Unit,
    onOpenCameraScan: () -> Unit,
    onLaunchPicker: () -> Unit,
    onRescan: () -> Unit,
    onRotateAndScan: () -> Unit,
    onTogglePaste: () -> Unit,
    onRawPasteChange: (String) -> Unit,
    onExtractFromText: () -> Unit
) {
    SectionCard(
        containerColor = when {
            isScanning -> BillSafeColors.Surface
            lastParsed?.validity == BillValidity.VALID_BILL -> BillSafeColors.TintLime
            lastParsed?.validity == BillValidity.NO_TEXT || lastParsed?.validity == BillValidity.NOT_A_BILL -> BillSafeColors.TintCoral
            lastParsed?.validity == BillValidity.PARTIAL_BILL -> BillSafeColors.TintCream
            pickedUri != null -> BillSafeColors.TintMint
            else -> BillSafeColors.Surface
        },
        cornerRadius = 0.dp,
        contentPadding = 16.dp,
        popShadow = true
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TintedIconBadge(
                icon = when {
                    isScanning -> Icons.Rounded.DocumentScanner
                    lastParsed?.validity == BillValidity.VALID_BILL -> Icons.Rounded.CheckCircle
                    lastParsed?.validity == BillValidity.NO_TEXT || lastParsed?.validity == BillValidity.NOT_A_BILL -> Icons.Rounded.ErrorOutline
                    pickedIsPdf -> Icons.Rounded.PictureAsPdf
                    else -> Icons.Rounded.FileUpload
                },
                background = when {
                    isScanning -> BillSafeColors.Ink
                    lastParsed?.validity == BillValidity.VALID_BILL -> BillSafeColors.SignalGreen
                    lastParsed?.validity == BillValidity.NO_TEXT || lastParsed?.validity == BillValidity.NOT_A_BILL -> BillSafeColors.PopCoral
                    else -> BillSafeColors.Brand500
                },
                tint = when {
                    isScanning -> BillSafeColors.SignalRed
                    lastParsed?.validity == BillValidity.NO_TEXT || lastParsed?.validity == BillValidity.NOT_A_BILL -> Color.White
                    else -> BillSafeColors.Ink
                },
                size = 44.dp,
                iconSize = 22.dp,
                cornerRadius = 0.dp,
                outlined = true
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        isScanning -> scanProgress.stageLabel
                        pickedUri != null && lastOcrResult?.errorMessage != null -> "File attached — enter manually"
                        pickedUri != null -> "Bill ready — confirm details"
                        isEdit -> "Add another photo or PDF"
                        else -> "Snap or upload your bill"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = BillSafeColors.Ink,
                    maxLines = 1
                )
                Text(
                    text = when {
                        isScanning && scanProgress.totalPages > 1 -> "Page ${scanProgress.currentPage} of ${scanProgress.totalPages}"
                        isScanning -> "Reading top to bottom on-device"
                        lastOcrResult != null -> "${lastOcrResult.pageCount} page(s) · ${lastOcrResult.scanDurationMs}ms" +
                            if (lastOcrResult.usedEnhancedPass) " · enhanced" else ""
                        else -> "Auto-fills name, price, date, store & GST"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted,
                    maxLines = 1
                )
            }
        }

        // Preview box + Silky 60fps Top-to-Bottom Laser Scanning Overlay
        if (previewBitmap != null || isScanning || pickedIsPdf) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .hardOffsetShadow(BillSafeColors.Ink, 18.dp, 2.dp, 2.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BillSafeColors.Ink)
                    .border(1.5.dp, BillSafeColors.Ink, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Bill preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                            .graphicsLayer { rotationZ = rotation.toFloat() }
                    )
                } else {
                    // Stylized PDF placeholder frame while scanning/previewing PDFs
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(46.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (isScanning) "Scanning PDF (${scanProgress.currentPage}/${scanProgress.totalPages})" else "PDF bill attached",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }

                if (isScanning) {
                    BillScanOverlay(
                        stageLabel = scanProgress.stageLabel,
                        progress = scanProgress.fraction
                    )
                }
            }
        }

        // Scan Result Summary + Autofilled Field Stickers
        if (!isScanning && lastParsed != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = lastParsed.validityMessage,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = when (lastParsed.validity) {
                    BillValidity.VALID_BILL -> BillSafeColors.Ink
                    BillValidity.PARTIAL_BILL -> BillSafeColors.AmberText
                    BillValidity.NO_TEXT, BillValidity.NOT_A_BILL -> BillSafeColors.RoseText
                }
            )
            if (pickedUri != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (lastOcrResult?.errorMessage != null) {
                        "File is attached and will be saved privately. Please enter item, seller, date, and amount below."
                    } else {
                        "Please confirm or correct item, seller, date, and amount below before saving."
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = BillSafeColors.InkMuted
                )
            }
            if (lastParsed.filledFieldLabels.isNotEmpty() || lastOcrResult != null) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    lastOcrResult?.let { ocr ->
                        if (ocr.usedAiVision) {
                            StickerBadge(
                                text = "AI VISION",
                                background = BillSafeColors.Ink,
                                contentColor = Color.White
                            )
                        }
                        if (ocr.isHandwritten || ocr.usedHandwrittenPass) {
                            StickerBadge(
                                text = "HANDWRITTEN",
                                background = BillSafeColors.TintCream,
                                contentColor = BillSafeColors.Ink
                            )
                        }
                        ocr.detectedLanguages.take(3).forEach { lang ->
                            StickerBadge(
                                text = lang.uppercase(),
                                background = BillSafeColors.TintMint,
                                contentColor = BillSafeColors.Ink
                            )
                        }
                    }
                    lastParsed.filledFieldLabels.forEach { label ->
                        StickerBadge(
                            text = "✓ $label",
                            background = Color.White,
                            contentColor = BillSafeColors.Ink
                        )
                    }
                }
            }
            if (lastOcrResult?.needsAiHint == true) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Telugu or cursive handwritten bill? Add a Gemini API key in Settings for AI Deep Scan.",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = BillSafeColors.Brand700
                )
            }
            if (lastOcrResult?.rawText?.isNotBlank() == true) {
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onToggleRawOcr,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                ) {
                    Text(
                        if (showRawOcr) "Hide scanned text" else "View scanned text",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = BillSafeColors.Ink
                    )
                }
                AnimatedVisibility(visible = showRawOcr) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(BillSafeColors.SurfaceMuted)
                            .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = lastOcrResult.rawText.take(1500),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            ),
                            color = BillSafeColors.Ink
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PopButton(
                onClick = onOpenCameraScan,
                containerColor = BillSafeColors.SignalRed,
                contentColor = Color.White,
                shadowColor = BillSafeColors.Ink,
                enabled = !isScanning,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 13.dp)
            ) {
                Icon(
                    Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (isScanning) "Scanning…" else "Click a picture",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White,
                    maxLines = 1
                )
            }
            PopButton(
                onClick = onLaunchPicker,
                containerColor = BillSafeColors.Emerald,
                contentColor = Color.White,
                shadowColor = BillSafeColors.Brand500,
                enabled = !isScanning,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 13.dp)
            ) {
                Icon(
                    Icons.Rounded.FileUpload,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (isScanning) "Wait…" else "Upload",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White,
                    maxLines = 1
                )
            }
        }

        if (pickedUri != null && !isScanning) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onRescan,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Scan again", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Scan again")
                }
                if (pickedIsImage) {
                    OutlinedButton(
                        onClick = onRotateAndScan,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.RotateRight,
                            contentDescription = "Rotate photo",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (rotation == 0) "Rotate & scan" else "${rotation}°")
                    }
                }
            }
        }

        if (!isEdit) {
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = onTogglePaste,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Text(
                    if (showPaste) "Hide email text" else "Paste email text instead?",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = BillSafeColors.Ink
                )
            }

            AnimatedVisibility(visible = showPaste) {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    OutlinedTextField(
                        value = rawPaste,
                        onValueChange = onRawPasteChange,
                        placeholder = { Text("Paste Amazon, Flipkart, Croma invoice text…") },
                        minLines = 2,
                        maxLines = 4,
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onExtractFromText,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Extract from text")
                    }
                }
            }
        }
    }
}

@Composable
internal fun CoreBillFieldsCard(
    category: AssetCategory,
    name: String,
    amountRs: String,
    purchaseDate: String,
    normalizedDate: String?,
    warrantyMonths: String,
    fieldShape: RoundedCornerShape,
    fieldColors: TextFieldColors,
    onCategorySelected: (AssetCategory) -> Unit,
    onNameChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onPurchaseDateChange: (String) -> Unit,
    onOpenDatePicker: () -> Unit,
    onWarrantyPresetSelected: (Int) -> Unit
) {
    SectionCard(cornerRadius = 0.dp) {
        Text("Category", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.InkMuted)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AssetCategory.entries.forEach { cat ->
                val selected = category == cat
                Box(
                    modifier = Modifier
                        .then(
                            if (selected) Modifier.hardOffsetShadow(BillSafeColors.Ink, 50.dp, 1.5.dp, 1.5.dp) else Modifier
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) BillSafeColors.Primary else BillSafeColors.ListSurface)
                        .border(
                            1.dp,
                            if (selected) BillSafeColors.ControlBorder else BillSafeColors.LineSoft,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { onCategorySelected(cat) }
                        .padding(horizontal = 13.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = shortCategoryLabel(cat),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (selected) BillSafeColors.Ink else BillSafeColors.InkMuted
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text("Product name *") },
            placeholder = { Text("e.g. LG 1.5 Ton Split AC") },
            singleLine = true,
            shape = fieldShape,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = amountRs,
                onValueChange = onAmountChange,
                label = { Text("Price (₹)") },
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(0.95f)
            )
            OutlinedTextField(
                value = purchaseDate,
                onValueChange = onPurchaseDateChange,
                label = { Text("Bought on") },
                placeholder = { Text("DD-MM-YYYY") },
                trailingIcon = {
                    IconButton(onClick = onOpenDatePicker) {
                        Icon(
                            Icons.Rounded.CalendarMonth,
                            contentDescription = "Pick date",
                            tint = BillSafeColors.Brand700
                        )
                    }
                },
                singleLine = true,
                isError = purchaseDate.isNotBlank() && normalizedDate == null,
                shape = fieldShape,
                colors = fieldColors,
                modifier = Modifier.weight(1.25f)
            )
        }
        Spacer(Modifier.height(14.dp))

        Text("Warranty", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.InkMuted)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WARRANTY_PRESETS.forEach { (months, label) ->
                val isSelected = warrantyMonths == months.toString()
                Box(
                    modifier = Modifier
                        .then(
                            if (isSelected) Modifier.hardOffsetShadow(BillSafeColors.Ink, 14.dp, 1.5.dp, 1.5.dp) else Modifier
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) BillSafeColors.Primary else BillSafeColors.ListSurface)
                        .border(
                            1.dp,
                            if (isSelected) BillSafeColors.ControlBorder else BillSafeColors.LineSoft,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { onWarrantyPresetSelected(months) }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isSelected) BillSafeColors.Ink else BillSafeColors.InkMuted
                    )
                }
            }
        }
    }
}

@Composable
internal fun MoreBillDetailsCard(
    isEdit: Boolean,
    showMoreDetails: Boolean,
    brand: String,
    sellerName: String,
    invoiceNumber: String,
    warrantyMonths: String,
    gstin: String,
    gstinCheck: GstinValidationResult?,
    serialNumber: String,
    notes: String,
    presets: List<MaintenancePreset>,
    selectedPresetIds: Set<String>,
    fieldShape: RoundedCornerShape,
    fieldColors: TextFieldColors,
    onToggleExpanded: () -> Unit,
    onBrandChange: (String) -> Unit,
    onSellerChange: (String) -> Unit,
    onInvoiceNumberChange: (String) -> Unit,
    onWarrantyMonthsChange: (String) -> Unit,
    onGstinChange: (String) -> Unit,
    onSerialChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onTogglePreset: (String, Boolean) -> Unit
) {
    SectionCard(cornerRadius = 0.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpanded)
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("More details", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                Text(
                    "Brand, store, bill #, GST, serial, reminders",
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )
            }
            Icon(
                imageVector = if (showMoreDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (showMoreDetails) "Collapse" else "Expand",
                tint = BillSafeColors.Ink
            )
        }

        AnimatedVisibility(visible = showMoreDetails) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                OutlinedTextField(
                    value = brand,
                    onValueChange = onBrandChange,
                    label = { Text("Brand") },
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = sellerName,
                    onValueChange = onSellerChange,
                    label = { Text("Store or app") },
                    placeholder = { Text("Amazon, Croma, local shop…") },
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = invoiceNumber,
                        onValueChange = onInvoiceNumberChange,
                        label = { Text("Bill number") },
                        singleLine = true,
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = warrantyMonths,
                        onValueChange = onWarrantyMonthsChange,
                        label = { Text("Warranty (mo)") },
                        singleLine = true,
                        shape = fieldShape,
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.7f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = gstin,
                    onValueChange = { onGstinChange(it.uppercase()) },
                    label = { Text("Shop GST number") },
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    supportingText = {
                        gstinCheck?.let { res ->
                            Text(
                                text = if (res.valid) "Valid format · ${res.stateName}" else "Check digits look mistyped",
                                color = if (res.valid) BillSafeColors.EmeraldText else BillSafeColors.RoseText
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = serialNumber,
                    onValueChange = { onSerialChange(it.uppercase()) },
                    label = { Text("Serial or IMEI number") },
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = onNotesChange,
                    label = { Text("Notes") },
                    minLines = 2,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isEdit && presets.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("Helpful reminders", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.InkMuted)
                    Spacer(Modifier.height(4.dp))
                    presets.forEach { preset ->
                        val checked = selectedPresetIds.contains(preset.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTogglePreset(preset.id, !checked) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onTogglePreset(preset.id, it) },
                                colors = CheckboxDefaults.colors(checkedColor = BillSafeColors.Brand600)
                            )
                            Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                                Text(
                                    preset.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    "${preset.estimatedCostHint} · ${preset.whyItMatters}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BillSafeColors.InkMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
