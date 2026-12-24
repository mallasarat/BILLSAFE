package `in`.billsafe.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.core.AssetCategory
import `in`.billsafe.app.core.AssetRecord
import `in`.billsafe.app.core.BillValidity
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.GstinEngine
import `in`.billsafe.app.core.IngestSource
import `in`.billsafe.app.core.InvoiceParser
import `in`.billsafe.app.core.LifespanEngine
import `in`.billsafe.app.core.LifecycleKind
import `in`.billsafe.app.core.MaintenancePresets
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.ParsedInvoiceFields
import `in`.billsafe.app.data.BillOcrEngine
import `in`.billsafe.app.data.BillOcrResult
import `in`.billsafe.app.data.BillScanProgress
import `in`.billsafe.app.ui.IncomingSharePayload
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.components.StickerBadge
import `in`.billsafe.app.ui.components.TintedIconBadge
import `in`.billsafe.app.ui.components.hardOffsetShadow
import `in`.billsafe.app.ui.theme.BillSafeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

private val WARRANTY_PRESETS = listOf(
    0 to "None",
    6 to "6m",
    12 to "1y",
    24 to "2y",
    36 to "3y",
    60 to "5y"
)

private fun shortCategoryLabel(category: AssetCategory): String = when (category) {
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
private fun neoFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White,
    unfocusedContainerColor = BillSafeColors.Canvas,
    focusedBorderColor = BillSafeColors.Ink,
    unfocusedBorderColor = BillSafeColors.LineStrong
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddAssetScreen(
    existingAsset: AssetRecord? = null,
    sharedPayload: IncomingSharePayload? = null,
    capturedUri: Uri? = null,
    geminiApiKey: String = "",
    onConsumeCapturedUri: () -> Unit = {},
    onOpenCameraScan: () -> Unit = {},
    onConsumeShare: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    onNotify: (String) -> Unit = {},
    onCheckDuplicate: (seller: String?, invoiceNo: String?, date: String?, excludeId: String?) -> AssetRecord?,
    onSave: (
        name: String,
        brand: String?,
        category: AssetCategory,
        sellerName: String?,
        invoiceNumber: String?,
        gstin: String?,
        purchaseDate: String?,
        amountPaise: Long,
        warrantyMonths: Int,
        serialNumber: String?,
        notes: String?,
        ingestSource: IngestSource,
        attachmentUri: Uri?,
        rotationDegrees: Int,
        selectedPresetIds: List<String>
    ) -> Unit
) {
    val isEdit = existingAsset != null
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember(existingAsset?.id) { mutableStateOf(existingAsset?.name.orEmpty()) }
    var brand by remember(existingAsset?.id) { mutableStateOf(existingAsset?.brand.orEmpty()) }
    var category by remember(existingAsset?.id) { mutableStateOf(existingAsset?.category ?: AssetCategory.AC) }
    var sellerName by remember(existingAsset?.id) { mutableStateOf(existingAsset?.sellerName.orEmpty()) }
    var invoiceNumber by remember(existingAsset?.id) { mutableStateOf(existingAsset?.invoiceNumber.orEmpty()) }
    var gstin by remember(existingAsset?.id) { mutableStateOf(existingAsset?.gstin.orEmpty()) }
    var purchaseDate by remember(existingAsset?.id) {
        mutableStateOf(existingAsset?.purchaseDate ?: DateUtilsIst.todayIso())
    }
    var amountRs by remember(existingAsset?.id) {
        mutableStateOf(
            if (existingAsset != null && existingAsset.amountPaise > 0L) {
                val r = existingAsset.amountPaise / 100.0
                if (existingAsset.amountPaise % 100L == 0L) (existingAsset.amountPaise / 100L).toString() else r.toString()
            } else ""
        )
    }
    var warrantyMonths by remember(existingAsset?.id) {
        mutableStateOf((existingAsset?.warrantyMonths ?: 12).toString())
    }
    var serialNumber by remember(existingAsset?.id) { mutableStateOf(existingAsset?.serialNumber.orEmpty()) }
    var notes by remember(existingAsset?.id) { mutableStateOf(existingAsset?.notes.orEmpty()) }
    var rawPaste by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedIsImage by remember { mutableStateOf(false) }
    var pickedIsPdf by remember { mutableStateOf(false) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rotation by remember { mutableIntStateOf(0) }
    var ingestSource by remember { mutableStateOf(existingAsset?.ingestSource ?: IngestSource.UPLOAD) }
    var selectedPresetIds by remember { mutableStateOf(setOf<String>()) }

    // OCR scan state
    var isScanning by remember { mutableStateOf(false) }
    var scanProgress by remember { mutableStateOf(BillScanProgress(0f, "Starting scan…")) }
    var lastOcrResult by remember { mutableStateOf<BillOcrResult?>(null) }
    var lastParsed by remember { mutableStateOf<ParsedInvoiceFields?>(null) }
    var showRawOcr by remember { mutableStateOf(false) }
    var invalidBillDialog by remember { mutableStateOf<ParsedInvoiceFields?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }

    var showPaste by remember { mutableStateOf(false) }
    var showMoreDetails by remember(existingAsset?.id) { mutableStateOf(isEdit) }
    var showDatePicker by remember { mutableStateOf(false) }
    var duplicateMatch by remember { mutableStateOf<AssetRecord?>(null) }

    fun applyParsedFields(p: ParsedInvoiceFields, forceOverwrite: Boolean = false) {
        if (p.productName != null && (forceOverwrite || !isEdit || name.isBlank())) {
            name = p.productName
        } else if (name.isBlank() && p.brand != null) {
            name = "${p.brand} ${shortCategoryLabel(p.category)}"
        }
        if (p.sellerName != null && (forceOverwrite || sellerName.isBlank())) sellerName = p.sellerName
        if (p.brand != null && (forceOverwrite || brand.isBlank())) brand = p.brand
        if (p.category != AssetCategory.OTHER && (forceOverwrite || !isEdit)) {
            category = p.category
            if (p.warrantyMonths == null && !isEdit) {
                warrantyMonths = LifespanEngine.benchmark(p.category).defaultWarrantyMonths.toString()
            }
        }
        if (p.warrantyMonths != null && (forceOverwrite || !isEdit)) {
            warrantyMonths = p.warrantyMonths.toString()
        }
        if (p.invoiceNumber != null && (forceOverwrite || invoiceNumber.isBlank())) invoiceNumber = p.invoiceNumber
        if (p.gstin != null && (forceOverwrite || gstin.isBlank())) gstin = p.gstin
        if (p.purchaseDate != null) purchaseDate = p.purchaseDate
        if (p.amountPaise != null) {
            val whole = p.amountPaise % 100L == 0L
            amountRs = if (whole) (p.amountPaise / 100L).toString() else String.format(Locale.US, "%.2f", p.amountPaise / 100.0)
        }
        if (p.serialNumber != null && (forceOverwrite || serialNumber.isBlank())) serialNumber = p.serialNumber

        if (p.sellerName != null || p.invoiceNumber != null || p.gstin != null || p.brand != null || p.serialNumber != null) {
            showMoreDetails = true
        }
        errorMessage = null
    }

    fun startOcrScan(uri: Uri, rotDeg: Int, forceOverwrite: Boolean) {
        scanJob?.cancel()
        scanJob = scope.launch {
            isScanning = true
            scanProgress = BillScanProgress(0.08f, "Preparing bill for scan…")
            lastOcrResult = null
            val result = BillOcrEngine.scanUri(
                context = context,
                uri = uri,
                userRotationDegrees = rotDeg,
                geminiApiKey = geminiApiKey,
                enableAiDeepScan = geminiApiKey.isNotBlank(),
                onProgress = { prog -> scanProgress = prog }
            )
            isScanning = false
            lastOcrResult = result
            lastParsed = result.parsed

            if (result.autoRotationApplied != 0 && pickedIsImage) {
                rotation = (rotation + result.autoRotationApplied) % 360
            }

            if (!result.itemSummary.isNullOrBlank() && (forceOverwrite || notes.isBlank())) {
                notes = result.itemSummary
            }

            when (result.parsed.validity) {
                BillValidity.VALID_BILL -> {
                    applyParsedFields(result.parsed, forceOverwrite = forceOverwrite)
                    onNotify("Bill scanned! Auto-filled ${result.parsed.filledFieldLabels.size} details.")
                }
                BillValidity.PARTIAL_BILL -> {
                    applyParsedFields(result.parsed, forceOverwrite = forceOverwrite)
                    onNotify("Scanned partially — please check highlighted details.")
                }
                BillValidity.NO_TEXT -> {
                    invalidBillDialog = result.parsed
                    onNotify("No readable text found in this bill.")
                }
                BillValidity.NOT_A_BILL -> {
                    invalidBillDialog = result.parsed
                    onNotify("This doesn't look like a valid bill or receipt.")
                }
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pickedUri = uri
            rotation = 0
            ingestSource = IngestSource.UPLOAD
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            pickedIsPdf = mime == "application/pdf" || uri.toString().lowercase().endsWith(".pdf")
            pickedIsImage = mime.startsWith("image/")
            startOcrScan(uri, rotDeg = 0, forceOverwrite = !isEdit)
        }
    }

    LaunchedEffect(capturedUri) {
        val uri = capturedUri ?: return@LaunchedEffect
        pickedUri = uri
        rotation = 0
        ingestSource = IngestSource.UPLOAD
        pickedIsPdf = false
        pickedIsImage = true
        onConsumeCapturedUri()
        startOcrScan(uri, rotDeg = 0, forceOverwrite = !isEdit)
    }

    // Load live image preview whenever user picks an image URI
    LaunchedEffect(pickedUri) {
        previewBitmap = null
        val uri = pickedUri ?: return@LaunchedEffect
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        pickedIsPdf = mime == "application/pdf" || uri.toString().lowercase().endsWith(".pdf")
        pickedIsImage = mime.startsWith("image/") || uri.toString().lowercase().let {
            it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") || it.endsWith(".webp")
        }
        if (pickedIsImage) {
            previewBitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                }.getOrNull()
            }
        }
    }

    LaunchedEffect(sharedPayload) {
        if (!isEdit && sharedPayload != null) {
            ingestSource = IngestSource.SHARE
            if (sharedPayload.title.isNotBlank() && name.isBlank()) name = sharedPayload.title
            if (sharedPayload.text.isNotBlank()) {
                showPaste = true
                rawPaste = sharedPayload.text
                notes = sharedPayload.text
                val parsed = InvoiceParser.parse(sharedPayload.text)
                lastParsed = parsed
                if (parsed.validity == BillValidity.NO_TEXT || parsed.validity == BillValidity.NOT_A_BILL) {
                    invalidBillDialog = parsed
                    onNotify(parsed.validityMessage)
                } else {
                    applyParsedFields(parsed, forceOverwrite = true)
                    onNotify("Auto-filled ${parsed.filledFieldLabels.size} details from shared text.")
                }
            }
            if (sharedPayload.streamUri != null) {
                val uri = sharedPayload.streamUri
                pickedUri = uri
                val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
                pickedIsPdf = mime == "application/pdf" || uri.toString().lowercase().endsWith(".pdf")
                pickedIsImage = mime.startsWith("image/")
                startOcrScan(uri, rotDeg = 0, forceOverwrite = true)
            }
            onConsumeShare()
        }
    }

    if (invalidBillDialog != null) {
        val info = invalidBillDialog!!
        val isNoText = info.validity == BillValidity.NO_TEXT
        AlertDialog(
            onDismissRequest = { invalidBillDialog = null },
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
                    info.validityMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = BillSafeColors.InkMuted
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PopButton(
                        onClick = {
                            invalidBillDialog = null
                            onOpenCameraScan()
                        },
                        containerColor = BillSafeColors.SignalRed,
                        contentColor = Color.White,
                        cornerRadius = 0.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("Click a picture", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold))
                    }
                    PopButton(
                        onClick = {
                            invalidBillDialog = null
                            picker.launch(arrayOf("application/pdf", "image/*"))
                        },
                        containerColor = BillSafeColors.Emerald,
                        contentColor = Color.White,
                        shadowColor = BillSafeColors.Brand500,
                        cornerRadius = 0.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("Upload", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold), color = Color.White)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { invalidBillDialog = null }) {
                    Text("Enter manually", color = BillSafeColors.Ink, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showDatePicker) {
        val initialMillis = DateUtilsIst.normalizeDateInput(purchaseDate)
            ?.let { DateUtilsIst.parseIsoOrNull(it)?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toEpochMilli() }
            ?: System.currentTimeMillis()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val local = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        purchaseDate = local.toString()
                        errorMessage = null
                    }
                    showDatePicker = false
                }) { Text("Use date") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (duplicateMatch != null) {
        val dup = duplicateMatch!!
        AlertDialog(
            onDismissRequest = { duplicateMatch = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(12.dp),
            title = { Text("Possible duplicate bill", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "You already have “${dup.name}” with the same store, bill number, and date. Save this one anyway?",
                    color = BillSafeColors.InkMuted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    duplicateMatch = null
                    onSave(
                        name.trim(),
                        brand,
                        category,
                        sellerName,
                        invoiceNumber,
                        gstin,
                        DateUtilsIst.normalizeDateInput(purchaseDate),
                        MoneyFormat.rupeesToPaise(amountRs),
                        warrantyMonths.toIntOrNull() ?: 0,
                        serialNumber,
                        notes,
                        ingestSource,
                        pickedUri,
                        rotation,
                        selectedPresetIds.toList()
                    )
                }) { Text("Save anyway", color = BillSafeColors.Brand700, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { duplicateMatch = null }) { Text("Cancel", color = BillSafeColors.Ink) }
            }
        )
    }

    val normalizedDate = remember(purchaseDate) { DateUtilsIst.normalizeDateInput(purchaseDate) }
    val gstinCheck = remember(gstin) { if (gstin.isNotBlank()) GstinEngine.validate(gstin) else null }
    val presets = remember(category) {
        MaintenancePresets.forCategory(category).filter { it.kind != LifecycleKind.EXTENDED_WARRANTY_CUTOFF }
    }
    val fieldShape = RoundedCornerShape(12.dp)
    val fieldColors = neoFieldColors()

    val submit: () -> Unit = submit@{
        if (name.trim().isEmpty()) {
            errorMessage = "Please enter what you bought (e.g. LG 1.5 Ton AC)."
            return@submit
        }
        if (purchaseDate.isNotBlank() && normalizedDate == null) {
            errorMessage = "Please use a valid date (tap the calendar icon or enter YYYY-MM-DD / DD-MM-YYYY)."
            return@submit
        }
        val paise = MoneyFormat.rupeesToPaise(amountRs)
        if (amountRs.isNotBlank() && paise <= 0L) {
            errorMessage = "Please enter a valid price in ₹."
            return@submit
        }
        errorMessage = null

        val dup = onCheckDuplicate(sellerName, invoiceNumber, normalizedDate, existingAsset?.id)
        if (dup != null) {
            duplicateMatch = dup
            return@submit
        }

        onSave(
            name.trim(),
            brand,
            category,
            sellerName,
            invoiceNumber,
            gstin,
            normalizedDate,
            paise,
            (warrantyMonths.toIntOrNull() ?: 0).coerceAtLeast(0),
            serialNumber,
            notes,
            ingestSource,
            pickedUri,
            rotation,
            selectedPresetIds.toList()
        )
    }

    val bodyContent: @Composable (PaddingValues) -> Unit = { outerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(outerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = if (isEdit) 32.dp else 112.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!isEdit) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Scan & Add", style = MaterialTheme.typography.headlineMedium, color = BillSafeColors.Ink)
                            Text(
                                "Reads English, Telugu, Hindi & handwritten bills.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BillSafeColors.InkMuted
                            )
                        }
                        StickerBadge(
                            text = if (geminiApiKey.isNotBlank()) "AI + EN/HI/TE" else "EN · हिं · తె",
                            background = BillSafeColors.TintLime,
                            contentColor = BillSafeColors.Ink,
                            dotColor = BillSafeColors.Brand500
                        )
                    }
                }
            }

            if (errorMessage != null) {
                item {
                    SectionCard(
                        containerColor = BillSafeColors.TintCoral,
                        cornerRadius = 0.dp,
                        contentPadding = 12.dp,
                        popShadow = true
                    ) {
                        Text(errorMessage!!, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = BillSafeColors.RoseText)
                    }
                }
            }

            // Primary Upload & Scanning Card
            item {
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
                                    pickedUri != null -> "Bill ready & scanned"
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
                                    lastOcrResult != null -> "${lastOcrResult!!.pageCount} page(s) · ${lastOcrResult!!.scanDurationMs}ms" +
                                        if (lastOcrResult!!.usedEnhancedPass) " · enhanced" else ""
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
                                    bitmap = previewBitmap!!.asImageBitmap(),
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
                    val parsed = lastParsed
                    if (!isScanning && parsed != null) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = parsed.validityMessage,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = when (parsed.validity) {
                                BillValidity.VALID_BILL -> BillSafeColors.Ink
                                BillValidity.PARTIAL_BILL -> BillSafeColors.AmberText
                                BillValidity.NO_TEXT, BillValidity.NOT_A_BILL -> BillSafeColors.RoseText
                            }
                        )
                        if (parsed.filledFieldLabels.isNotEmpty() || lastOcrResult != null) {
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
                                parsed.filledFieldLabels.forEach { label ->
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
                                onClick = { showRawOcr = !showRawOcr },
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
                                        .background(BillSafeColors.Ink)
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = lastOcrResult!!.rawText.take(1500),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            lineHeight = 14.sp
                                        ),
                                        color = Color(0xFFD2D2CC)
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
                            onClick = { picker.launch(arrayOf("application/pdf", "image/*")) },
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
                                onClick = { startOcrScan(pickedUri!!, rotDeg = rotation, forceOverwrite = true) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Scan again", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Scan again")
                            }
                            if (pickedIsImage) {
                                OutlinedButton(
                                    onClick = {
                                        val nextRot = (rotation + 90) % 360
                                        rotation = nextRot
                                        startOcrScan(pickedUri!!, rotDeg = nextRot, forceOverwrite = true)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Rotate photo", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (rotation == 0) "Rotate & scan" else "${rotation}°")
                                }
                            }
                        }
                    }

                    if (!isEdit) {
                        Spacer(Modifier.height(4.dp))
                        TextButton(
                            onClick = { showPaste = !showPaste },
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
                                    onValueChange = { rawPaste = it },
                                    placeholder = { Text("Paste Amazon, Flipkart, Croma invoice text…") },
                                    minLines = 2,
                                    maxLines = 4,
                                    shape = fieldShape,
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        val p = InvoiceParser.parse(rawPaste)
                                        lastParsed = p
                                        if (p.validity == BillValidity.NO_TEXT || p.validity == BillValidity.NOT_A_BILL) {
                                            invalidBillDialog = p
                                            onNotify(p.validityMessage)
                                        } else {
                                            applyParsedFields(p, forceOverwrite = true)
                                            onNotify("Filled ${p.filledFieldLabels.size} details from text.")
                                        }
                                    },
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

            // Core fields + DatePicker + Category chips
            item {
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
                                    .background(if (selected) BillSafeColors.Ink else BillSafeColors.Canvas)
                                    .border(1.5.dp, if (selected) BillSafeColors.Ink else BillSafeColors.LineStrong, RoundedCornerShape(12.dp))
                                    .clickable {
                                        category = cat
                                        if (!isEdit) {
                                            warrantyMonths = LifespanEngine.benchmark(cat).defaultWarrantyMonths.toString()
                                        }
                                    }
                                    .padding(horizontal = 13.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = shortCategoryLabel(cat),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                    color = if (selected) BillSafeColors.Ink else BillSafeColors.InkMuted
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; errorMessage = null },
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
                            onValueChange = { amountRs = it },
                            label = { Text("Price (₹)") },
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(0.95f)
                        )
                        OutlinedTextField(
                            value = purchaseDate,
                            onValueChange = { purchaseDate = it; errorMessage = null },
                            label = { Text("Bought on") },
                            placeholder = { Text("DD-MM-YYYY") },
                            trailingIcon = {
                                IconButton(onClick = { showDatePicker = true }) {
                                    Icon(Icons.Rounded.CalendarMonth, contentDescription = "Pick date", tint = BillSafeColors.Brand700)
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
                                    .background(if (isSelected) BillSafeColors.Brand500 else BillSafeColors.Canvas)
                                    .border(1.5.dp, if (isSelected) BillSafeColors.Ink else BillSafeColors.LineStrong, RoundedCornerShape(12.dp))
                                    .clickable { warrantyMonths = months.toString() }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                    color = if (isSelected) BillSafeColors.Ink else BillSafeColors.InkMuted
                                )
                            }
                        }
                    }
                }
            }

            // Optional details
            item {
                SectionCard(cornerRadius = 0.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showMoreDetails = !showMoreDetails }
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
                            OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text("Brand") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = sellerName, onValueChange = { sellerName = it }, label = { Text("Store or app") }, placeholder = { Text("Amazon, Croma, local shop…") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = invoiceNumber, onValueChange = { invoiceNumber = it }, label = { Text("Bill number") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1.3f))
                                OutlinedTextField(value = warrantyMonths, onValueChange = { warrantyMonths = it }, label = { Text("Warranty (mo)") }, singleLine = true, shape = fieldShape, colors = fieldColors, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(0.7f))
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = gstin,
                                onValueChange = { gstin = it.uppercase() },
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
                            OutlinedTextField(value = serialNumber, onValueChange = { serialNumber = it.uppercase() }, label = { Text("Serial or IMEI number") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, minLines = 2, shape = fieldShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())

                            if (!isEdit && presets.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                Text("Helpful reminders", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.InkMuted)
                                Spacer(Modifier.height(4.dp))
                                presets.forEach { preset ->
                                    val checked = selectedPresetIds.contains(preset.id)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedPresetIds = if (checked) selectedPresetIds - preset.id else selectedPresetIds + preset.id
                                            }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = {
                                                selectedPresetIds = if (it) selectedPresetIds + preset.id else selectedPresetIds - preset.id
                                            },
                                            colors = CheckboxDefaults.colors(checkedColor = BillSafeColors.Brand600)
                                        )
                                        Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
                                            Text(preset.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                            Text("${preset.estimatedCostHint} · ${preset.whyItMatters}", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                PopButton(
                    onClick = submit,
                    containerColor = BillSafeColors.Emerald,
                    contentColor = Color.White,
                    shadowColor = BillSafeColors.Brand500,
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 15.dp)
                ) {
                    Text(
                        if (isEdit) "Save Changes" else "Save Bill",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White
                    )
                }
            }
        }
    }

    if (isEdit && onBack != null) {
        Scaffold(
            containerColor = BillSafeColors.Canvas,
            topBar = {
                TopAppBar(
                    title = { Text("Edit Bill", style = MaterialTheme.typography.titleLarge) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = BillSafeColors.Ink)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = BillSafeColors.Canvas)
                )
            },
            content = bodyContent
        )
    } else {
        bodyContent(PaddingValues(0.dp))
    }
}

/** Silky 60fps top-to-bottom Swiss-Pop laser scanning overlay with lime corner brackets. */
@Composable
private fun BillScanOverlay(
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

    Box(modifier = Modifier.fillMaxSize().background(Color(0x520B1A18))) {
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
                    colors = listOf(Color.Transparent, Color(0x4534D399), Color(0x90D4FF5E)),
                    startY = trailTop,
                    endY = beamY
                ),
                topLeft = Offset(pad, trailTop),
                size = androidx.compose.ui.geometry.Size(w - pad * 2f, (beamY - trailTop).coerceAtLeast(1f))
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
