package `in`.billsafe.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import `in`.billsafe.app.ui.theme.BillSafeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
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
    onCheckDuplicate: (seller: String?, invoiceNo: String?, date: String?, amountPaise: Long, excludeId: String?) -> `in`.billsafe.app.core.ClaimReadinessEngine.DuplicateMatch?,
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
        mutableStateOf(existingAsset?.purchaseDate.orEmpty())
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
        mutableStateOf(
            if (existingAsset != null && existingAsset.warrantyMonths > 0) existingAsset.warrantyMonths.toString() else ""
        )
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
    var duplicateMatch by remember { mutableStateOf<`in`.billsafe.app.core.ClaimReadinessEngine.DuplicateMatch?>(null) }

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
        }
        // Only fill warranty months if explicitly extracted from the bill; never guess.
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
            invalidBillDialog = null
            if (sharedPayload.streamUri == null) {
                pickedUri = null
                pickedIsPdf = false
                pickedIsImage = false
                previewBitmap = null
                lastOcrResult = null
            }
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

    invalidBillDialog?.let { info ->
        InvalidBillDialog(
            info = info,
            onDismiss = { invalidBillDialog = null },
            onClickPicture = {
                invalidBillDialog = null
                onOpenCameraScan()
            },
            onUpload = {
                invalidBillDialog = null
                picker.launch(arrayOf("application/pdf", "image/*"))
            }
        )
    }

    if (showDatePicker) {
        PurchaseDatePickerDialog(
            purchaseDate = purchaseDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = { selectedIso ->
                purchaseDate = selectedIso
                errorMessage = null
            }
        )
    }

    duplicateMatch?.let { match ->
        DuplicateBillDialog(
            duplicate = match.asset,
            reason = match.reason,
            onDismiss = { duplicateMatch = null },
            onConfirmSave = {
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
                    (warrantyMonths.toIntOrNull() ?: 0).coerceAtLeast(0),
                    serialNumber,
                    notes,
                    ingestSource,
                    pickedUri,
                    rotation,
                    selectedPresetIds.toList()
                )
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

        val dup = onCheckDuplicate(sellerName, invoiceNumber, normalizedDate, paise, existingAsset?.id)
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
                            text = if (geminiApiKey.isNotBlank()) "AI + EN/HI/TE" else "OFFLINE OCR",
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
                        Text(
                            errorMessage!!,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = BillSafeColors.RoseText
                        )
                    }
                }
            }

            item {
                BillUploadScanCard(
                    isEdit = isEdit,
                    isScanning = isScanning,
                    scanProgress = scanProgress,
                    lastOcrResult = lastOcrResult,
                    lastParsed = lastParsed,
                    pickedUri = pickedUri,
                    pickedIsPdf = pickedIsPdf,
                    pickedIsImage = pickedIsImage,
                    previewBitmap = previewBitmap,
                    rotation = rotation,
                    showRawOcr = showRawOcr,
                    showPaste = showPaste,
                    rawPaste = rawPaste,
                    fieldShape = fieldShape,
                    fieldColors = fieldColors,
                    onToggleRawOcr = { showRawOcr = !showRawOcr },
                    onOpenCameraScan = onOpenCameraScan,
                    onLaunchPicker = { picker.launch(arrayOf("application/pdf", "image/*")) },
                    onRescan = { startOcrScan(pickedUri!!, rotDeg = rotation, forceOverwrite = true) },
                    onRotateAndScan = {
                        val nextRot = (rotation + 90) % 360
                        rotation = nextRot
                        startOcrScan(pickedUri!!, rotDeg = nextRot, forceOverwrite = true)
                    },
                    onTogglePaste = { showPaste = !showPaste },
                    onRawPasteChange = { rawPaste = it },
                    onExtractFromText = {
                        val p = InvoiceParser.parse(rawPaste)
                        lastParsed = p
                        if (p.validity == BillValidity.NO_TEXT || p.validity == BillValidity.NOT_A_BILL) {
                            invalidBillDialog = p
                            onNotify(p.validityMessage)
                        } else {
                            applyParsedFields(p, forceOverwrite = true)
                            onNotify("Filled ${p.filledFieldLabels.size} details from text.")
                        }
                    }
                )
            }

            item {
                CoreBillFieldsCard(
                    category = category,
                    name = name,
                    amountRs = amountRs,
                    purchaseDate = purchaseDate,
                    normalizedDate = normalizedDate,
                    warrantyMonths = warrantyMonths,
                    fieldShape = fieldShape,
                    fieldColors = fieldColors,
                    onCategorySelected = { cat ->
                        category = cat
                    },
                    onNameChange = { name = it; errorMessage = null },
                    onAmountChange = { amountRs = it },
                    onPurchaseDateChange = { purchaseDate = it; errorMessage = null },
                    onOpenDatePicker = { showDatePicker = true },
                    onWarrantyPresetSelected = { months -> warrantyMonths = months.toString() }
                )
            }

            item {
                MoreBillDetailsCard(
                    isEdit = isEdit,
                    showMoreDetails = showMoreDetails,
                    brand = brand,
                    sellerName = sellerName,
                    invoiceNumber = invoiceNumber,
                    warrantyMonths = warrantyMonths,
                    gstin = gstin,
                    gstinCheck = gstinCheck,
                    serialNumber = serialNumber,
                    notes = notes,
                    presets = presets,
                    selectedPresetIds = selectedPresetIds,
                    fieldShape = fieldShape,
                    fieldColors = fieldColors,
                    onToggleExpanded = { showMoreDetails = !showMoreDetails },
                    onBrandChange = { brand = it },
                    onSellerChange = { sellerName = it },
                    onInvoiceNumberChange = { invoiceNumber = it },
                    onWarrantyMonthsChange = { warrantyMonths = it },
                    onGstinChange = { gstin = it },
                    onSerialChange = { serialNumber = it },
                    onNotesChange = { notes = it },
                    onTogglePreset = { presetId, checked ->
                        selectedPresetIds = if (checked) selectedPresetIds + presetId else selectedPresetIds - presetId
                    }
                )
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
