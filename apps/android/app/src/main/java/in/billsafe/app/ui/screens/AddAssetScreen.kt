package `in`.billsafe.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import `in`.billsafe.app.core.AssetCategory
import `in`.billsafe.app.core.AssetRecord
import `in`.billsafe.app.core.BillValidity
import `in`.billsafe.app.core.ClaimReadinessEngine
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.GstinEngine
import `in`.billsafe.app.core.IngestSource
import `in`.billsafe.app.core.InvoiceParser
import `in`.billsafe.app.core.LifecycleKind
import `in`.billsafe.app.core.MaintenancePresets
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.ParsedInvoiceFields
import `in`.billsafe.app.data.BillOcrEngine
import `in`.billsafe.app.data.BillOcrResult
import `in`.billsafe.app.data.BillScanProgress
import `in`.billsafe.app.notifications.DeadlineReminderWorker
import `in`.billsafe.app.ui.IncomingSharePayload
import `in`.billsafe.app.ui.components.EditorialDashedDropzone
import `in`.billsafe.app.ui.components.EditorialEyebrow
import `in`.billsafe.app.ui.components.EditorialStepRail
import `in`.billsafe.app.ui.components.EmptyReceiptIllustration
import `in`.billsafe.app.ui.components.PillBadge
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.BillSafeMotion
import `in`.billsafe.app.ui.theme.BillSafeRadius
import `in`.billsafe.app.ui.theme.BillSafeSpacing
import `in`.billsafe.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class AddStep { CAPTURE, CONFIRM, SAVED }
private enum class FieldSource { SCANNED, CONFIRMED, UNKNOWN }

/**
 * Calm 3-step Add Bill flow:
 * 1. Capture (photo, PDF, paste, or manual entry)
 * 2. Confirm only essentials (clearly marked Scanned / Confirmed / Unknown)
 * 3. Saved ("What BillSafe will do next", with opt-in reminder permission & Undo)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddAssetScreen(
    existingAsset: AssetRecord? = null,
    sharedPayload: IncomingSharePayload? = null,
    capturedUri: Uri? = null,
    geminiApiKey: String = "",
    remindersEnabled: Boolean = false,
    onConsumeCapturedUri: () -> Unit = {},
    onOpenCameraScan: () -> Unit = {},
    onConsumeShare: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    onNotify: (String) -> Unit = {},
    onCheckDuplicate: (seller: String?, invoiceNo: String?, date: String?, amountPaise: Long, excludeId: String?) -> ClaimReadinessEngine.DuplicateMatch?,
    onEnableNotifications: () -> Unit = {},
    onOpenSavedAsset: (String) -> Unit = {},
    onUndoSavedAsset: (assetId: String, onUndone: () -> Unit) -> Unit = { _, done -> done() },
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
        selectedPresetIds: List<String>,
        onSavedId: (String) -> Unit
    ) -> Unit
) {
    val isEdit = existingAsset != null
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()

    var step by remember(existingAsset?.id) {
        mutableStateOf(if (isEdit || sharedPayload != null || capturedUri != null) AddStep.CONFIRM else AddStep.CAPTURE)
    }

    var name by remember(existingAsset?.id) { mutableStateOf(existingAsset?.name.orEmpty()) }
    var brand by remember(existingAsset?.id) { mutableStateOf(existingAsset?.brand.orEmpty()) }
    var category by remember(existingAsset?.id) { mutableStateOf(existingAsset?.category ?: AssetCategory.AC) }
    var sellerName by remember(existingAsset?.id) { mutableStateOf(existingAsset?.sellerName.orEmpty()) }
    var invoiceNumber by remember(existingAsset?.id) { mutableStateOf(existingAsset?.invoiceNumber.orEmpty()) }
    var gstin by remember(existingAsset?.id) { mutableStateOf(existingAsset?.gstin.orEmpty()) }
    var purchaseDate by remember(existingAsset?.id) { mutableStateOf(existingAsset?.purchaseDate.orEmpty()) }
    var amountRs by remember(existingAsset?.id) {
        mutableStateOf(
            if (existingAsset != null && existingAsset.amountPaise > 0L) {
                if (existingAsset.amountPaise % 100L == 0L) (existingAsset.amountPaise / 100L).toString()
                else String.format(Locale.US, "%.2f", existingAsset.amountPaise / 100.0)
            } else ""
        )
    }
    var warrantyMonths by remember(existingAsset?.id) {
        mutableStateOf(if (existingAsset != null && existingAsset.warrantyMonths > 0) existingAsset.warrantyMonths.toString() else "")
    }
    var serialNumber by remember(existingAsset?.id) { mutableStateOf(existingAsset?.serialNumber.orEmpty()) }
    var notes by remember(existingAsset?.id) { mutableStateOf(existingAsset?.notes.orEmpty()) }

    // Pure UI honesty badges: Scanned vs Confirmed vs Unknown
    var nameSource by remember(existingAsset?.id) {
        mutableStateOf(if (existingAsset?.name.isNullOrBlank()) FieldSource.UNKNOWN else FieldSource.CONFIRMED)
    }
    var dateSource by remember(existingAsset?.id) {
        mutableStateOf(if (existingAsset?.purchaseDate.isNullOrBlank()) FieldSource.UNKNOWN else FieldSource.CONFIRMED)
    }
    var warrantySource by remember(existingAsset?.id) {
        mutableStateOf(if ((existingAsset?.warrantyMonths ?: 0) > 0) FieldSource.CONFIRMED else FieldSource.UNKNOWN)
    }
    var priceSource by remember(existingAsset?.id) {
        mutableStateOf(if ((existingAsset?.amountPaise ?: 0L) > 0L) FieldSource.CONFIRMED else FieldSource.UNKNOWN)
    }

    var rawPaste by remember { mutableStateOf("") }
    var showPasteBox by remember { mutableStateOf(false) }
    var showMoreDetails by remember(existingAsset?.id) { mutableStateOf(isEdit) }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedIsImage by remember { mutableStateOf(false) }
    var pickedIsPdf by remember { mutableStateOf(false) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rotation by remember { mutableIntStateOf(0) }
    var ingestSource by remember { mutableStateOf(existingAsset?.ingestSource ?: IngestSource.UPLOAD) }
    var selectedPresetIds by remember { mutableStateOf(setOf<String>()) }

    var isScanning by remember { mutableStateOf(false) }
    var scanProgress by remember { mutableStateOf(BillScanProgress(0f, "Reading your bill…")) }
    var lastOcrResult by remember { mutableStateOf<BillOcrResult?>(null) }
    var lastParsed by remember { mutableStateOf<ParsedInvoiceFields?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    var duplicateMatch by remember { mutableStateOf<ClaimReadinessEngine.DuplicateMatch?>(null) }

    var savedAssetId by remember { mutableStateOf<String?>(null) }
    var savedRemindOptIn by remember(remindersEnabled) {
        mutableStateOf(remindersEnabled && DeadlineReminderWorker.areNotificationsEnabled(context))
    }
    var isSaving by remember { mutableStateOf(false) }

    fun applyParsedFields(p: ParsedInvoiceFields, forceOverwrite: Boolean = false) {
        if (p.productName != null && (forceOverwrite || !isEdit || name.isBlank())) {
            name = p.productName
            nameSource = FieldSource.SCANNED
        } else if (name.isBlank() && p.brand != null) {
            name = "${p.brand} ${shortCategoryLabel(p.category)}"
            nameSource = FieldSource.SCANNED
        }
        if (p.sellerName != null && (forceOverwrite || sellerName.isBlank())) sellerName = p.sellerName
        if (p.brand != null && (forceOverwrite || brand.isBlank())) brand = p.brand
        if (p.category != AssetCategory.OTHER && (forceOverwrite || !isEdit)) category = p.category
        if (p.warrantyMonths != null && (forceOverwrite || !isEdit)) {
            warrantyMonths = p.warrantyMonths.toString()
            warrantySource = FieldSource.SCANNED
        }
        if (p.invoiceNumber != null && (forceOverwrite || invoiceNumber.isBlank())) invoiceNumber = p.invoiceNumber
        if (p.gstin != null && (forceOverwrite || gstin.isBlank())) gstin = p.gstin
        if (p.purchaseDate != null) {
            purchaseDate = p.purchaseDate
            dateSource = FieldSource.SCANNED
        } else if (forceOverwrite && purchaseDate.isBlank()) {
            dateSource = FieldSource.UNKNOWN
        }
        if (p.amountPaise != null) {
            amountRs = if (p.amountPaise % 100L == 0L) (p.amountPaise / 100L).toString()
            else String.format(Locale.US, "%.2f", p.amountPaise / 100.0)
            priceSource = FieldSource.SCANNED
        } else if (forceOverwrite && amountRs.isBlank()) {
            priceSource = FieldSource.UNKNOWN
        }
        if (p.serialNumber != null && (forceOverwrite || serialNumber.isBlank())) serialNumber = p.serialNumber
        errorMessage = null
    }

    fun startOcrScan(uri: Uri, rotDeg: Int, forceOverwrite: Boolean) {
        step = AddStep.CONFIRM
        scanJob?.cancel()
        scanJob = scope.launch {
            isScanning = true
            scanProgress = BillScanProgress(0.10f, "Reading your bill on this phone…")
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
            applyParsedFields(result.parsed, forceOverwrite = forceOverwrite)
            when (result.parsed.validity) {
                BillValidity.VALID_BILL -> onNotify("Details read from bill — please check them.")
                BillValidity.PARTIAL_BILL -> onNotify("Some details were unclear — fill in what's missing.")
                BillValidity.NO_TEXT, BillValidity.NOT_A_BILL -> onNotify("Your file is safe. Add the details below.")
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
            step = AddStep.CONFIRM
            if (sharedPayload.streamUri == null) {
                pickedUri = null
                pickedIsPdf = false
                pickedIsImage = false
                previewBitmap = null
                lastOcrResult = null
            }
            if (sharedPayload.title.isNotBlank() && name.isBlank()) {
                name = sharedPayload.title
                nameSource = FieldSource.SCANNED
            }
            if (sharedPayload.text.isNotBlank()) {
                rawPaste = sharedPayload.text
                notes = sharedPayload.text
                val parsed = InvoiceParser.parse(sharedPayload.text)
                lastParsed = parsed
                applyParsedFields(parsed, forceOverwrite = true)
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

    if (showDatePicker) {
        PurchaseDatePickerDialog(
            purchaseDate = purchaseDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = { selectedIso ->
                purchaseDate = selectedIso
                dateSource = FieldSource.CONFIRMED
                errorMessage = null
            }
        )
    }

    val normalizedDate = remember(purchaseDate) { DateUtilsIst.normalizeDateInput(purchaseDate) }
    val gstinCheck = remember(gstin) { if (gstin.isNotBlank()) GstinEngine.validate(gstin) else null }
    val presets = remember(category) {
        MaintenancePresets.forCategory(category).filter { it.kind != LifecycleKind.EXTENDED_WARRANTY_CUTOFF }
    }
    val fieldShape = RoundedCornerShape(BillSafeRadius.Control)
    val fieldColors = neoFieldColors()

    fun executeSave(skipDuplicateCheck: Boolean = false) {
        if (name.trim().isEmpty()) {
            errorMessage = "Add a short item name (for example, LG 1.5 Ton AC)."
            return
        }
        if (purchaseDate.isNotBlank() && normalizedDate == null) {
            errorMessage = "Use a valid date (DD-MM-YYYY or pick from calendar)."
            return
        }
        val parsedWarranty = warrantyMonths.trim().toIntOrNull()
        if (warrantyMonths.isNotBlank() && (parsedWarranty == null || parsedWarranty < 0 || parsedWarranty > 600)) {
            errorMessage = "Enter warranty length between 0 and 600 months."
            return
        }
        val paise = MoneyFormat.rupeesToPaise(amountRs)
        if (amountRs.isNotBlank() && paise <= 0L) {
            errorMessage = "Enter a valid price in ₹."
            return
        }
        errorMessage = null
        if (!skipDuplicateCheck) {
            val dup = onCheckDuplicate(sellerName, invoiceNumber, normalizedDate, paise, existingAsset?.id)
            if (dup != null) {
                duplicateMatch = dup
                return
            }
        }
        isSaving = true
        onSave(
            name.trim(),
            brand,
            category,
            sellerName,
            invoiceNumber,
            gstin,
            normalizedDate,
            paise,
            (parsedWarranty ?: 0).coerceAtLeast(0),
            serialNumber,
            notes,
            ingestSource,
            pickedUri,
            rotation,
            selectedPresetIds.toList()
        ) { id ->
            isSaving = false
            if (id.isNotBlank()) {
                savedAssetId = id
                if (!isEdit) {
                    step = AddStep.SAVED
                }
            } else {
                errorMessage = "Could not save this bill to your phone's storage. Check free space and try again."
            }
        }
    }

    duplicateMatch?.let { match ->
        DuplicateBillDialog(
            duplicate = match.asset,
            reason = match.reason,
            onDismiss = { duplicateMatch = null },
            onConfirmSave = {
                duplicateMatch = null
                executeSave(skipDuplicateCheck = true)
            }
        )
    }

    fun resetForAnother() {
        name = ""; brand = ""; sellerName = ""; invoiceNumber = ""; gstin = ""
        purchaseDate = ""; amountRs = ""; warrantyMonths = ""; serialNumber = ""; notes = ""
        rawPaste = ""; showPasteBox = false; showMoreDetails = false; errorMessage = null
        pickedUri = null; pickedIsImage = false; pickedIsPdf = false; previewBitmap = null
        rotation = 0; lastOcrResult = null; lastParsed = null; selectedPresetIds = emptySet()
        nameSource = FieldSource.UNKNOWN; dateSource = FieldSource.UNKNOWN
        warrantySource = FieldSource.UNKNOWN; priceSource = FieldSource.UNKNOWN
        savedAssetId = null; step = AddStep.CAPTURE
    }

    val topBarTitle = when {
        isEdit -> "Edit bill"
        step == AddStep.CAPTURE -> "Add a bill"
        step == AddStep.CONFIRM -> "Check these details"
        else -> "Saved"
    }

    val body: @Composable (PaddingValues) -> Unit = { outerPadding ->
        when (step) {
            // ==================== STEP 1: CAPTURE ====================
            AddStep.CAPTURE -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(outerPadding)
                        .background(BillSafeColors.Canvas)
                        .navigationBarsPadding()
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = BillSafeSpacing.md,
                            end = BillSafeSpacing.md,
                            top = BillSafeSpacing.md,
                            bottom = 112.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(BillSafeSpacing.md)
                    ) {
                        item(key = "capture_rail") {
                            EditorialStepRail(
                                steps = listOf("Capture", "Confirm", "Save"),
                                activeIndex = 0
                            )
                        }

                        item(key = "capture_header") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                EditorialEyebrow(
                                    text = "New invoice entry",
                                    dotColor = BillSafeColors.Vermilion
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Add your invoice\nor receipt",
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = BillSafeColors.Ink,
                                    modifier = Modifier.semantics { heading() }
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Reads English, Hindi and Telugu bills privately on this phone.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BillSafeColors.InkMuted
                                )
                            }
                        }

                        item(key = "capture_dropzone") {
                            EditorialDashedDropzone(
                                title = "Tap to upload PDF or photo",
                                subtitle = "PDF, JPG, PNG · Stored privately offline",
                                icon = Icons.Rounded.FileUpload,
                                onClick = { picker.launch(arrayOf("application/pdf", "image/*")) }
                            )
                        }

                        item(key = "capture_actions") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PopButton(
                                    onClick = onOpenCameraScan,
                                    containerColor = BillSafeColors.Dark,
                                    contentColor = Color.White,
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(vertical = 15.dp)
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(BillSafeSpacing.sm))
                                    Text("Scan with camera", style = MaterialTheme.typography.labelLarge, color = Color.White)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    TextButton(
                                        onClick = { showPasteBox = !showPasteBox },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text("Paste bill text", style = MaterialTheme.typography.labelLarge, color = BillSafeColors.Ink)
                                    }
                                    TextButton(
                                        onClick = { step = AddStep.CONFIRM },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text("Type manually →", style = MaterialTheme.typography.labelLarge, color = BillSafeColors.InkMuted)
                                    }
                                }
                            }
                        }

                        if (showPasteBox) {
                            item {
                                SectionCard(contentPadding = 16.dp) {
                                    OutlinedTextField(
                                        value = rawPaste,
                                        onValueChange = { rawPaste = it },
                                        label = { Text("Paste bill or SMS text") },
                                        minLines = 3,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    PopButton(
                                        onClick = {
                                            val parsed = InvoiceParser.parse(rawPaste)
                                            lastParsed = parsed
                                            notes = rawPaste
                                            applyParsedFields(parsed, forceOverwrite = true)
                                            step = AddStep.CONFIRM
                                        },
                                        enabled = rawPaste.isNotBlank(),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Read this text", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ==================== STEP 2: CONFIRM ESSENTIALS ====================
            AddStep.CONFIRM -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(outerPadding)
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(
                        start = BillSafeSpacing.md,
                        end = BillSafeSpacing.md,
                        top = BillSafeSpacing.sm,
                        bottom = if (isEdit) 32.dp else 112.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(BillSafeSpacing.md)
                ) {
                    if (!isEdit) {
                        item(key = "confirm_rail") {
                            EditorialStepRail(
                                steps = listOf("Capture", "Confirm", "Save"),
                                activeIndex = 1
                            )
                        }
                    }

                    // Compact preview / scanning status
                    if (isScanning || pickedUri != null) {
                        item(key = "file_preview") {
                            SectionCard(contentPadding = 16.dp) {
                                if (isScanning) {
                                    Text(
                                        text = scanProgress.stageLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = BillSafeColors.Ink
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    LinearProgressIndicator(
                                        progress = { scanProgress.fraction.coerceIn(0.08f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(4.dp),
                                        color = BillSafeColors.Ink,
                                        trackColor = BillSafeColors.LineSoft
                                    )
                                    Spacer(Modifier.height(12.dp))
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(BillSafeRadius.Thumb))
                                            .background(if (pickedIsPdf) BillSafeColors.Secondary else BillSafeColors.SurfaceMuted)
                                            .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(BillSafeRadius.Thumb)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (previewBitmap != null) {
                                            Image(
                                                bitmap = previewBitmap!!.asImageBitmap(),
                                                contentDescription = "Bill preview",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer { rotationZ = rotation.toFloat() }
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (pickedIsPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                                                contentDescription = "Attached bill",
                                                tint = BillSafeColors.Ink,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (pickedIsPdf) "PDF attached" else "Photo attached",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = BillSafeColors.Ink
                                        )
                                        Text(
                                            text = if (isScanning) "Checking for details…" else "Saved privately when you tap Save",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BillSafeColors.InkMuted
                                        )
                                    }
                                }

                                if (!isScanning && pickedUri != null) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (pickedIsImage) {
                                            TextButton(
                                                onClick = {
                                                    val next = (rotation + 90) % 360
                                                    rotation = next
                                                    startOcrScan(pickedUri!!, next, forceOverwrite = true)
                                                },
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Rotate", color = BillSafeColors.Ink)
                                            }
                                        }
                                        TextButton(
                                            onClick = { startOcrScan(pickedUri!!, rotation, forceOverwrite = true) },
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Re-read", color = BillSafeColors.Ink)
                                        }
                                        TextButton(
                                            onClick = { picker.launch(arrayOf("application/pdf", "image/*")) },
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        ) {
                                            Text("Change", color = BillSafeColors.InkMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Honest unreadable / partial banner (never blocks saving!)
                    val parsed = lastParsed
                    if (!isScanning && parsed != null && parsed.validity != BillValidity.VALID_BILL) {
                        item(key = "scan_notice") {
                            val isBad = parsed.validity == BillValidity.NO_TEXT || parsed.validity == BillValidity.NOT_A_BILL
                            SectionCard(
                                containerColor = if (isBad) BillSafeColors.SignalRedSoft else BillSafeColors.WarningRow,
                                borderColor = if (isBad) BillSafeColors.SignalRedBorder else BillSafeColors.WarningBorder,
                                contentPadding = 16.dp
                            ) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        imageVector = if (isBad) Icons.Rounded.ErrorOutline else Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = if (isBad) BillSafeColors.SignalRed else BillSafeColors.WarningText,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = if (isBad) "We couldn't read this bill" else "Some details are missing",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isBad) BillSafeColors.SignalRed else BillSafeColors.WarningText
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "Your file is safe. Fill in or fix the fields below.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BillSafeColors.Ink
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (errorMessage != null) {
                        item(key = "form_error") {
                            SectionCard(
                                containerColor = BillSafeColors.SignalRedSoft,
                                borderColor = BillSafeColors.SignalRedBorder,
                                contentPadding = 12.dp
                            ) {
                                Text(errorMessage!!, style = MaterialTheme.typography.bodyMedium, color = BillSafeColors.SignalRed)
                            }
                        }
                    }

                    // Essentials card (honest Scanned / Confirmed / Unknown badges)
                    item(key = "essentials") {
                        SectionCard(contentPadding = 20.dp) {
                            Text(
                                text = "Essentials",
                                style = MaterialTheme.typography.titleLarge,
                                color = BillSafeColors.Ink,
                                modifier = Modifier.semantics { heading() }
                            )
                            Spacer(Modifier.height(BillSafeSpacing.md))

                            FieldHeader("Item name", nameSource)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = name,
                                onValueChange = {
                                    name = it
                                    nameSource = if (it.isBlank()) FieldSource.UNKNOWN else FieldSource.CONFIRMED
                                    errorMessage = null
                                },
                                placeholder = { Text("e.g. LG 1.5 Ton AC") },
                                singleLine = true,
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(Modifier.height(BillSafeSpacing.md))
                            Text("Type", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.InkMuted)
                            Spacer(Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(
                                    AssetCategory.AC,
                                    AssetCategory.REFRIGERATOR,
                                    AssetCategory.WASHING_MACHINE,
                                    AssetCategory.SMARTPHONE,
                                    AssetCategory.LAPTOP,
                                    AssetCategory.TV,
                                    AssetCategory.OTHER
                                ).forEach { cat ->
                                    FilterChip(
                                        selected = category == cat,
                                        onClick = { category = cat },
                                        label = { Text(shortCategoryLabel(cat)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BillSafeColors.Primary,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }

                            Spacer(Modifier.height(BillSafeSpacing.md))
                            FieldHeader("Purchase date", dateSource)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = purchaseDate,
                                onValueChange = {
                                    purchaseDate = it
                                    dateSource = if (it.isBlank()) FieldSource.UNKNOWN else FieldSource.CONFIRMED
                                    errorMessage = null
                                },
                                placeholder = { Text("DD-MM-YYYY") },
                                supportingText = {
                                    if (purchaseDate.isBlank() && lastOcrResult != null) {
                                        Text("We couldn't read the date. Add it?", color = BillSafeColors.WarningText)
                                    } else if (purchaseDate.isNotBlank() && normalizedDate == null) {
                                        Text("Use DD-MM-YYYY or tap the calendar.", color = BillSafeColors.SignalRed)
                                    }
                                },
                                trailingIcon = {
                                    IconButton(onClick = { showDatePicker = true }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.CalendarMonth, contentDescription = "Pick purchase date", tint = BillSafeColors.Ink)
                                    }
                                },
                                singleLine = true,
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(Modifier.height(BillSafeSpacing.md))
                            FieldHeader("Warranty length", warrantySource)
                            Spacer(Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                WARRANTY_PRESETS.forEach { (months, label) ->
                                    val sel = warrantyMonths == (if (months == 0) "" else months.toString())
                                    FilterChip(
                                        selected = sel,
                                        onClick = {
                                            warrantyMonths = if (months == 0) "" else months.toString()
                                            warrantySource = if (months == 0) FieldSource.UNKNOWN else FieldSource.CONFIRMED
                                        },
                                        label = { Text(if (months == 0) "Not sure" else label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BillSafeColors.Primary,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }
                            if (normalizedDate != null && (warrantyMonths.toIntOrNull() ?: 0) > 0) {
                                val ends = DateUtilsIst.addMonths(normalizedDate, warrantyMonths.toLong())
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Warranty ends ${DateUtilsIst.formatDisplayDate(ends)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = BillSafeColors.Emerald
                                )
                            }

                            Spacer(Modifier.height(BillSafeSpacing.md))
                            FieldHeader("Price paid (₹)", priceSource)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(
                                value = amountRs,
                                onValueChange = {
                                    amountRs = it
                                    priceSource = if (it.isBlank()) FieldSource.UNKNOWN else FieldSource.CONFIRMED
                                },
                                placeholder = { Text("e.g. 39990") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Collapsible optional details
                    item(key = "more_details") {
                        SectionCard(contentPadding = 16.dp) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable { showMoreDetails = !showMoreDetails },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("More details (optional)", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                                Icon(
                                    imageVector = if (showMoreDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (showMoreDetails) "Hide more details" else "Show more details",
                                    tint = BillSafeColors.Ink
                                )
                            }
                            AnimatedVisibility(visible = showMoreDetails) {
                                Column(
                                    modifier = Modifier.padding(top = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    OutlinedTextField(
                                        value = brand,
                                        onValueChange = { brand = it },
                                        label = { Text("Brand") },
                                        singleLine = true,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = sellerName,
                                        onValueChange = { sellerName = it },
                                        label = { Text("Store or seller") },
                                        singleLine = true,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = invoiceNumber,
                                        onValueChange = { invoiceNumber = it },
                                        label = { Text("Bill number") },
                                        singleLine = true,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = serialNumber,
                                        onValueChange = { serialNumber = it },
                                        label = { Text("Serial or IMEI number") },
                                        singleLine = true,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = gstin,
                                        onValueChange = { gstin = it.uppercase() },
                                        label = { Text("Shop GST number") },
                                        supportingText = {
                                            gstinCheck?.let { res ->
                                                Text(
                                                    if (res.valid) "Valid GSTIN (${res.stateName})" else res.issues.firstOrNull() ?: "Check GST number",
                                                    color = if (res.valid) BillSafeColors.Emerald else BillSafeColors.SignalRed
                                                )
                                            }
                                        },
                                        singleLine = true,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = notes,
                                        onValueChange = { notes = it },
                                        label = { Text("Notes") },
                                        minLines = 2,
                                        shape = fieldShape,
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (!isEdit && presets.isNotEmpty()) {
                                        Text("Optional care reminders", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.InkMuted)
                                        presets.forEach { preset ->
                                            val checked = preset.id in selectedPresetIds
                                            FilterChip(
                                                selected = checked,
                                                onClick = {
                                                    selectedPresetIds = if (checked) selectedPresetIds - preset.id else selectedPresetIds + preset.id
                                                },
                                                label = { Text(preset.title) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "save_cta") {
                        PopButton(
                            onClick = { executeSave() },
                            enabled = !isSaving && !isScanning,
                            containerColor = BillSafeColors.Primary,
                            contentColor = BillSafeColors.Ink,
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 16.dp)
                        ) {
                            Text(
                                text = when {
                                    isSaving -> "Saving…"
                                    isEdit -> "Save changes"
                                    else -> "Save bill"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            // ==================== STEP 3: SAVED ("What BillSafe will do next") ====================
            AddStep.SAVED -> {
                val scale by animateFloatAsState(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else BillSafeMotion.CONFIRM_MS),
                    label = "savedPop"
                )
                val computedEndDate = remember(normalizedDate, warrantyMonths) {
                    val m = warrantyMonths.toLongOrNull() ?: 0L
                    if (normalizedDate != null && m > 0L) DateUtilsIst.addMonths(normalizedDate, m) else null
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(outerPadding)
                        .navigationBarsPadding()
                        .padding(horizontal = BillSafeSpacing.lg, vertical = BillSafeSpacing.lg),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .clip(CircleShape)
                            .background(BillSafeColors.EmeraldSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Saved",
                            tint = BillSafeColors.Emerald,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    Spacer(Modifier.height(BillSafeSpacing.md))
                    Text(
                        text = "Bill saved on this phone",
                        style = MaterialTheme.typography.headlineMedium,
                        color = BillSafeColors.Ink,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(BillSafeSpacing.xs))
                    Text(
                        text = name.trim(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = BillSafeColors.InkMuted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(BillSafeSpacing.lg))

                    SectionCard(contentPadding = 20.dp) {
                        Text("What BillSafe will do next", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                        Spacer(Modifier.height(12.dp))
                        NextStepLine(
                            if (pickedUri != null) "Your bill file is saved privately offline."
                            else "Saved offline. You can attach a photo anytime."
                        )
                        Spacer(Modifier.height(8.dp))
                        NextStepLine(
                            if (computedEndDate != null) "We'll track warranty until ${DateUtilsIst.formatDisplayDate(computedEndDate)}."
                            else "No warranty date yet — add it anytime from the bill."
                        )
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = BillSafeColors.LineSoft)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Remind me before it ends", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                                Text("Only asks permission when turned on", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                            }
                            Switch(
                                checked = savedRemindOptIn,
                                onCheckedChange = { enable ->
                                    savedRemindOptIn = enable
                                    if (enable) onEnableNotifications()
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = BillSafeColors.Primary
                                )
                            )
                        }
                    }

                    Spacer(Modifier.height(BillSafeSpacing.lg))
                    PopButton(
                        onClick = { savedAssetId?.let(onOpenSavedAsset) },
                        containerColor = BillSafeColors.Primary,
                        contentColor = BillSafeColors.Ink,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 15.dp)
                    ) {
                        Text("View bill", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.height(BillSafeSpacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(BillSafeSpacing.sm)
                    ) {
                        OutlinedButton(
                            onClick = { resetForAnother() },
                            shape = RoundedCornerShape(BillSafeRadius.Control),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Add another", color = BillSafeColors.Ink)
                        }
                        TextButton(
                            onClick = {
                                val id = savedAssetId
                                if (id != null) {
                                    onUndoSavedAsset(id) {
                                        savedAssetId = null
                                        step = AddStep.CONFIRM
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Undo", color = BillSafeColors.SignalRed, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (isEdit || step == AddStep.CONFIRM) {
        Scaffold(
            containerColor = BillSafeColors.Canvas,
            topBar = {
                TopAppBar(
                    title = { Text(topBarTitle, style = MaterialTheme.typography.headlineMedium, color = BillSafeColors.Ink) },
                    navigationIcon = {
                        if (isEdit && onBack != null) {
                            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = BillSafeColors.Ink)
                            }
                        } else if (!isEdit && step == AddStep.CONFIRM) {
                            IconButton(onClick = { step = AddStep.CAPTURE }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to capture", tint = BillSafeColors.Ink)
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = BillSafeColors.Canvas)
                )
            },
            content = body
        )
    } else {
        body(PaddingValues(0.dp))
    }
}

@Composable
private fun FieldHeader(label: String, source: FieldSource) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = BillSafeColors.Ink)
        when (source) {
            FieldSource.SCANNED -> PillBadge(
                text = "Scanned",
                background = BillSafeColors.WarningSoft,
                border = BillSafeColors.WarningBorder,
                contentColor = BillSafeColors.WarningText,
                icon = Icons.Rounded.Description
            )
            FieldSource.CONFIRMED -> PillBadge(
                text = "Confirmed",
                background = BillSafeColors.EmeraldSoft,
                border = BillSafeColors.EmeraldBorder,
                contentColor = BillSafeColors.Emerald,
                icon = Icons.Rounded.CheckCircle
            )
            FieldSource.UNKNOWN -> PillBadge(
                text = "Unknown",
                background = BillSafeColors.UnknownSoft,
                border = BillSafeColors.UnknownBorder,
                contentColor = BillSafeColors.UnknownText
            )
        }
    }
}

@Composable
private fun NextStepLine(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = BillSafeColors.Emerald,
            modifier = Modifier.size(18.dp).padding(top = 2.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = BillSafeColors.Ink)
    }
}
