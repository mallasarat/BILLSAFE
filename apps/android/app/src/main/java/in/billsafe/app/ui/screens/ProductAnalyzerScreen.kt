package `in`.billsafe.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.core.AnalyzerFollowUpAnswer
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.FaultSafetyEngine
import `in`.billsafe.app.core.SafetyAssessment
import `in`.billsafe.app.core.SafetyLevel
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.data.AnalyzerCacheStore
import `in`.billsafe.app.data.LabelScanHelper
import `in`.billsafe.app.data.SavedAnalyzerAnswer
import `in`.billsafe.app.data.SavedAnalyzerDraft
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.components.SignalHeaderCard
import `in`.billsafe.app.ui.components.StickerBadge
import `in`.billsafe.app.ui.theme.BillSafeColors
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

private val PRODUCT_CATEGORIES = listOf(
    "AC", "Fridge", "Washing Machine", "RO Purifier", "Geyser", "TV",
    "Smartphone", "Laptop", "Microwave", "Inverter / Battery", "Other"
)

private val COMMON_FAULTY_PARTS = listOf(
    "Not sure", "Compressor", "Motor", "PCB / Board", "Display / Panel", "Battery", "Heating element"
)

/**
 * Rebuilt Faulty Product Analyzer — Step 1 (Safety rules & input).
 *
 * Works completely offline with no saved bill and no user account required:
 * 1. Choose product: scan model label/barcode (strips serial #, names, phones, addresses),
 *    type manually, or pick a saved item (copies category/brand/model/age ONLY). Confirm brand & model.
 * 2. Describe problem & age, optional quote/part/replacement price, up to 3 follow-up questions.
 * 3. Live fixed offline safety rules (burning smell, sparks, electric shock, gas leak, swollen battery).
 * 4. "What will be sent" privacy preview + last saved answer with date (kept on offline/errors).
 */
@Composable
fun ProductAnalyzerScreen(
    state: VaultState,
    initialAssetId: String? = null,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cache = remember { AnalyzerCacheStore(context) }
    val initialDraft = remember { cache.loadDraft() }

    var category by remember { mutableStateOf(initialDraft.category) }
    var brand by remember { mutableStateOf(initialDraft.brand) }
    var model by remember { mutableStateOf(initialDraft.model) }
    var brandModelConfirmed by remember { mutableStateOf(false) }
    var ageMonthsText by remember { mutableStateOf(initialDraft.ageMonthsText) }
    var problemDescription by remember { mutableStateOf(initialDraft.problemDescription) }
    var faultyPart by remember { mutableStateOf(initialDraft.faultyPart) }
    var repairQuoteText by remember { mutableStateOf(initialDraft.repairQuoteText) }
    var replacementPriceText by remember { mutableStateOf(initialDraft.replacementPriceText) }

    val questions = remember(category) { FaultSafetyEngine.buildFollowUpQuestions(category) }
    var selectedAnswers by remember {
        mutableStateOf(
            initialDraft.followUpAnswers.associate { it.question to it.answer }
        )
    }

    var scanningLabel by remember { mutableStateOf(false) }
    var lastRedactedScanCount by remember { mutableIntStateOf(0) }
    var lastBarcode by remember { mutableStateOf("") }
    var showSavedPicker by remember { mutableStateOf(false) }
    var showPrivacyPreview by remember { mutableStateOf(false) }
    var lastSavedAnswer by remember { mutableStateOf<SavedAnalyzerAnswer?>(cache.loadLastAnswer()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    // Pre-fill ONLY non-PII fields if launched from "Something Broke" for a specific saved bill.
    LaunchedEffect(initialAssetId) {
        val target = initialAssetId?.let { id -> state.assets.firstOrNull { it.id == id } } ?: return@LaunchedEffect
        category = target.category.wireName.replace('_', ' ').replaceFirstChar { it.uppercase() }
        brand = target.brand.orEmpty()
        model = target.name
        brandModelConfirmed = false
        ageMonthsText = target.purchaseDate?.takeIf { it.isNotBlank() }?.let { pd ->
            val days = max(0L, DateUtilsIst.diffDays(pd, DateUtilsIst.todayIso()))
            (days / 30.4375).roundToInt().toString()
        }.orEmpty()
        // Never copy serialNumber, invoiceNumber, gstin, sellerName, or user address!
    }

    // Persist draft on every edit so offline errors / app close never lose typed input.
    LaunchedEffect(
        category, brand, model, ageMonthsText, problemDescription,
        faultyPart, repairQuoteText, replacementPriceText, selectedAnswers
    ) {
        cache.saveDraft(
            SavedAnalyzerDraft(
                category = category,
                brand = brand,
                model = model,
                ageMonthsText = ageMonthsText,
                problemDescription = problemDescription,
                faultyPart = faultyPart,
                repairQuoteText = repairQuoteText,
                replacementPriceText = replacementPriceText,
                followUpAnswers = selectedAnswers.map { (q, a) -> AnalyzerFollowUpAnswer(q, a) }
            )
        )
    }

    val followUpList = remember(selectedAnswers) {
        selectedAnswers.map { (q, a) -> AnalyzerFollowUpAnswer(q, a) }
    }

    // Fixed offline safety rule engine — always runs on-device and overrides any AI output.
    val safety = remember(problemDescription, followUpList, faultyPart) {
        FaultSafetyEngine.assess(problemDescription, followUpList, faultyPart.takeIf { it.isNotBlank() })
    }

    val (sanitizedPayload, redactedInPayloadCount) = remember(
        category, brand, model, ageMonthsText, problemDescription,
        followUpList, faultyPart, repairQuoteText, replacementPriceText
    ) {
        FaultSafetyEngine.buildSanitizedPayload(
            category = category,
            brand = brand,
            model = model,
            ageMonths = ageMonthsText.toIntOrNull(),
            problemDescription = problemDescription,
            followUpAnswers = followUpList,
            faultyPart = faultyPart.takeIf { it != "Not sure" },
            repairQuoteInr = repairQuoteText.filter { it.isDigit() }.toLongOrNull(),
            replacementPriceInr = replacementPriceText.filter { it.isDigit() }.toLongOrNull()
        )
    }

    // Label/barcode camera capture (discards image immediately after extracting brand + model).
    val takeLabelPhotoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) {
            scanningLabel = true
            scope.launch {
                val info = LabelScanHelper.scanBitmap(bmp)
                scanningLabel = false
                lastRedactedScanCount = info.redactedFieldsCount
                lastBarcode = info.barcodeValue
                if (info.brand.isNotBlank()) brand = info.brand
                if (info.model.isNotBlank()) model = info.model
                brandModelConfirmed = false
                onNotify(
                    if (info.brand.isNotBlank() || info.model.isNotBlank()) {
                        "Label read — please confirm brand & model (serial # removed)."
                    } else {
                        "Couldn't spot brand/model clearly. Please type it below."
                    }
                )
            }
        }
    }

    // Label/barcode gallery image picker
    val pickLabelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scanningLabel = true
            scope.launch {
                val info = LabelScanHelper.scanLabelUri(context, uri)
                scanningLabel = false
                lastRedactedScanCount = info.redactedFieldsCount
                lastBarcode = info.barcodeValue
                if (info.brand.isNotBlank()) brand = info.brand
                if (info.model.isNotBlank()) model = info.model
                brandModelConfirmed = false
                onNotify(
                    if (info.brand.isNotBlank() || info.model.isNotBlank()) {
                        "Label read — please confirm brand & model (serial # removed)."
                    } else {
                        "Couldn't read label text. Please type brand & model below."
                    }
                )
            }
        }
    }

    if (showSavedPicker) {
        AlertDialog(
            onDismissRequest = { showSavedPicker = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(14.dp),
            title = { Text("Pick a saved item", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Only category, brand, model name, and rough age are copied. Serial #, invoice #, and bill files stay private on your phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BillSafeColors.InkMuted
                    )
                    if (state.assets.isEmpty()) {
                        Text("No saved bills yet. Close this and type your product instead.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        state.assets.forEach { a ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BillSafeColors.SurfaceMuted)
                                    .clickable {
                                        category = a.category.wireName.replace('_', ' ').replaceFirstChar { it.uppercase() }
                                        brand = a.brand.orEmpty()
                                        model = a.name
                                        ageMonthsText = a.purchaseDate?.takeIf { it.isNotBlank() }?.let { pd ->
                                            (max(0L, DateUtilsIst.diffDays(pd, DateUtilsIst.todayIso())) / 30.4375)
                                                .roundToInt().toString()
                                        }.orEmpty()
                                        brandModelConfirmed = false
                                        showSavedPicker = false
                                        onNotify("Copied safe product details — please confirm brand & model.")
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(a.name, style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                                    Text(
                                        a.brand ?: "Brand not set",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BillSafeColors.InkMuted
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSavedPicker = false }) {
                    Text("Close", color = BillSafeColors.Ink)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Faulty Product Check", style = MaterialTheme.typography.headlineMedium, color = BillSafeColors.Ink)
                    Text(
                        "Decide before paying for repair. No bill or account needed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BillSafeColors.InkMuted
                    )
                }
                StickerBadge(
                    text = "STEP 1 · INPUT",
                    background = BillSafeColors.Primary,
                    contentColor = BillSafeColors.Ink
                )
            }
        }

        // Fixed Offline Safety Card (ALWAYS visible, updates live as user types)
        item {
            SafetyBannerCard(safety = safety)
        }

        // Step 1: Choose product (scan label/barcode, type, or pick saved)
        item {
            SectionCard(cornerRadius = 14.dp, contentPadding = 16.dp) {
                Text("1. Choose product", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = BillSafeColors.Ink)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Scan the label/barcode, type it, or pick a saved item. Serial numbers and personal details are stripped.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )
                Spacer(Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        enabled = !scanningLabel,
                        onClick = { takeLabelPhotoLauncher.launch(null) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (scanningLabel) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("Scan label", maxLines = 1, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        enabled = !scanningLabel,
                        onClick = { pickLabelLauncher.launch("image/*") },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("From photo", maxLines = 1, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { showSavedPicker = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Saved item", maxLines = 1, fontSize = 12.sp)
                    }
                }

                if (lastRedactedScanCount > 0 || lastBarcode.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        buildString {
                            if (lastRedactedScanCount > 0) append("Removed $lastRedactedScanCount serial/personal line(s) from scan. ")
                            if (lastBarcode.isNotBlank()) append("Barcode: $lastBarcode")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = BillSafeColors.Emerald
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text("Category", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.InkMuted)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PRODUCT_CATEGORIES.forEach { cat ->
                        val selected = category.equals(cat, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) BillSafeColors.Primary else BillSafeColors.SurfaceMuted)
                                .border(
                                    1.dp,
                                    if (selected) BillSafeColors.ControlBorder else BillSafeColors.LineSoft,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { category = cat }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                cat,
                                style = MaterialTheme.typography.labelMedium,
                                color = BillSafeColors.Ink
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it; brandModelConfirmed = false },
                        label = { Text("Brand") },
                        placeholder = { Text("e.g. LG") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it; brandModelConfirmed = false },
                        label = { Text("Model / item name") },
                        placeholder = { Text("e.g. PS-Q19YNZE") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1.3f)
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (brandModelConfirmed) BillSafeColors.EmeraldSoft else BillSafeColors.SurfaceMuted)
                        .border(
                            1.dp,
                            if (brandModelConfirmed) BillSafeColors.EmeraldBorder else BillSafeColors.LineSoft,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            if (brand.isBlank() && model.isBlank()) {
                                onNotify("Enter a brand or model before confirming.")
                            } else {
                                brandModelConfirmed = !brandModelConfirmed
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = if (brandModelConfirmed) BillSafeColors.Emerald else BillSafeColors.InkSubtle,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (brandModelConfirmed) {
                            "Confirmed: ${listOf(brand, model).filter { it.isNotBlank() }.joinToString(" ")}"
                        } else {
                            "Tap to confirm brand & model"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = BillSafeColors.Ink
                    )
                }
            }
        }

        // Step 2: Problem, age, optional repair/replacement details, and up to 3 follow-up questions
        item {
            SectionCard(cornerRadius = 14.dp, contentPadding = 16.dp) {
                Text("2. Describe the problem & age", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = BillSafeColors.Ink)
                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = problemDescription,
                    onValueChange = { problemDescription = it },
                    label = { Text("What went wrong?") },
                    placeholder = { Text("e.g. Not cooling, strange noise, burning smell…") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ageMonthsText,
                        onValueChange = { ageMonthsText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Age (months)") },
                        placeholder = { Text("Optional") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = repairQuoteText,
                        onValueChange = { repairQuoteText = it.filter(Char::isDigit).take(7) },
                        label = { Text("Repair quote (₹)") },
                        placeholder = { Text("Optional") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = replacementPriceText,
                    onValueChange = { replacementPriceText = it.filter(Char::isDigit).take(7) },
                    label = { Text("New replacement price (₹, optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(12.dp))
                Text("Faulty part (optional)", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.InkMuted)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    COMMON_FAULTY_PARTS.forEach { part ->
                        val selected = faultyPart == part
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) BillSafeColors.Secondary else BillSafeColors.SurfaceMuted)
                                .border(
                                    1.dp,
                                    if (selected) BillSafeColors.ControlBorder else BillSafeColors.LineSoft,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { faultyPart = if (selected) "" else part }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(part, style = MaterialTheme.typography.labelMedium, color = BillSafeColors.Ink)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = BillSafeColors.LineSoft)
                Spacer(Modifier.height(10.dp))

                Text("Up to 3 quick follow-up questions", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                Spacer(Modifier.height(8.dp))

                questions.take(3).forEach { q ->
                    Column(modifier = Modifier.padding(bottom = 10.dp)) {
                        Text(q.prompt, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = BillSafeColors.Ink)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            q.options.forEach { opt ->
                                val selected = selectedAnswers[q.prompt] == opt
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) BillSafeColors.Ink else BillSafeColors.SurfaceMuted)
                                        .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(8.dp))
                                        .clickable {
                                            selectedAnswers = if (selected) selectedAnswers - q.prompt else selectedAnswers + (q.prompt to opt)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        opt,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) Color.White else BillSafeColors.Ink
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Step 3: Privacy preview ("What will be sent") + Offline/Server-pending status
        item {
            SectionCard(cornerRadius = 14.dp, contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = BillSafeColors.Emerald, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Privacy preview", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                    }
                    TextButton(onClick = { showPrivacyPreview = !showPrivacyPreview }) {
                        Text(if (showPrivacyPreview) "Hide" else "What will be sent?", fontWeight = FontWeight.Bold, color = BillSafeColors.Emerald)
                    }
                }
                Text(
                    "Sends no names, addresses, phone numbers, bills, or serial numbers. Chat content is not logged. Answers are AI-generated, not a technician's diagnosis.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )
                if (redactedInPayloadCount > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Removed $redactedInPayloadCount sensitive item(s) automatically (e.g. serial/phone/email/PIN).",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = BillSafeColors.Emerald
                    )
                }

                if (showPrivacyPreview) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(BillSafeColors.SurfaceMuted)
                            .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("category: ${sanitizedPayload.category}", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            Text("brand: ${sanitizedPayload.brand.ifBlank { "(blank)" }}", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            Text("model: ${sanitizedPayload.model.ifBlank { "(blank)" }}", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            Text("ageMonths: ${sanitizedPayload.ageMonths ?: "(not set)"}", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            Text("problem: ${sanitizedPayload.problemDescription.ifBlank { "(blank)" }}", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            Text("faultyPart: ${sanitizedPayload.faultyPart ?: "(not set)"}", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            Text("repairQuoteInr: ${sanitizedPayload.repairQuoteInr ?: "(not set)"}", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            Text("replacementPriceInr: ${sanitizedPayload.replacementPriceInr ?: "(not set)"}", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        // Save an offline safety snapshot cleanly until Step 2's Edge Function is wired.
                        if (!brandModelConfirmed) {
                            onNotify("Please confirm brand & model first.")
                            return@Button
                        }
                        if (problemDescription.isBlank()) {
                            onNotify("Please describe the problem first.")
                            return@Button
                        }
                        val snapshot = SavedAnalyzerAnswer(
                            savedAtIso = DateUtilsIst.nowIso(),
                            request = sanitizedPayload,
                            safety = safety,
                            summaryHeadline = safety.headline,
                            nextStep = if (safety.level == SafetyLevel.STOP_USING) {
                                "Stop using right away and contact authorised brand service."
                            } else {
                                "Online AI analysis server will be connected in Step 2. Your input and safety check are saved on this phone."
                            }
                        )
                        cache.saveLastAnswer(snapshot)
                        lastSavedAnswer = snapshot
                        statusMessage = "Online AI server (Step 2) isn't connected yet. Safety check saved offline; your input is kept."
                        onNotify("Safety check saved offline.")
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (safety.level == SafetyLevel.STOP_USING) BillSafeColors.SignalRed else BillSafeColors.Ink,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Run safety check & preview request", fontWeight = FontWeight.Bold)
                }

                if (statusMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            statusMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = BillSafeColors.WarningText,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { statusMessage = null }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry")
                        }
                    }
                }
            }
        }

        // Last saved answer with date (offline resilience)
        lastSavedAnswer?.let { saved ->
            item {
                SignalHeaderCard(cornerRadius = 14.dp, contentPadding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Last saved check", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                        Text(
                            DateUtilsIst.formatDisplayDate(saved.savedAtIso.take(10)),
                            style = MaterialTheme.typography.labelSmall,
                            color = BillSafeColors.InkMuted
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${listOf(saved.request.brand, saved.request.model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { saved.request.category }} · ${saved.safety.level.label}",
                        style = MaterialTheme.typography.titleMedium,
                        color = BillSafeColors.Ink
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(saved.nextStep, style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                }
            }
        }
    }
}

@Composable
private fun SafetyBannerCard(safety: SafetyAssessment) {
    val (bg, border, fg, icon) = when (safety.level) {
        SafetyLevel.STOP_USING -> Quad(
            BillSafeColors.SignalRedSoft,
            BillSafeColors.SignalRedBorder,
            BillSafeColors.SignalRed,
            Icons.Rounded.WarningAmber
        )
        SafetyLevel.GET_IT_CHECKED -> Quad(
            BillSafeColors.WarningRow,
            BillSafeColors.WarningBorder,
            BillSafeColors.WarningText,
            Icons.Rounded.WarningAmber
        )
        SafetyLevel.NO_WARNING_REPORTED -> Quad(
            BillSafeColors.EmeraldSoft,
            BillSafeColors.EmeraldBorder,
            BillSafeColors.Emerald,
            Icons.Rounded.HealthAndSafety
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.5.dp, border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = safety.level.label.uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = fg
            )
        }
        Text(
            text = safety.headline,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = BillSafeColors.Ink
        )
        if (safety.triggeredSigns.isNotEmpty()) {
            Text(
                text = "Detected: ${safety.triggeredSigns.joinToString(", ")}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = fg
            )
        }
        safety.immediateActions.forEach { act ->
            Text("• $act", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.Ink)
        }
        Text(safety.note, style = MaterialTheme.typography.labelSmall, color = BillSafeColors.InkMuted)
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
