package `in`.billsafe.app.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import `in`.billsafe.app.core.AssetRecord
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.data.BillOcrEngine
import `in`.billsafe.app.data.ProofPdfGenerator
import `in`.billsafe.app.data.ProofPrivacyOptions
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.components.SignalHeaderCard
import `in`.billsafe.app.ui.components.WarrantyBadge
import `in`.billsafe.app.ui.theme.BillSafeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Single counter-ready "Show Proof" screen:
 * - Large high-contrast item name, purchase date, serial number & warranty end date
 * - Zoomable bill viewer (pinch, pan, double-tap, +/- buttons) for images & multi-page PDFs
 * - "Share proof" creates one offline PDF with in-app preview & toggles to hide address, phone, or price
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShowProofScreen(
    assetId: String,
    state: VaultState,
    onBack: () -> Unit,
    onCopy: (label: String, text: String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val asset = state.assets.firstOrNull { it.id == assetId }
    val attachment = remember(state.attachments, asset?.id) {
        if (asset == null) null
        else state.attachments.firstOrNull {
            it.assetId == asset.id && !it.localPath.isNullOrBlank() && File(it.localPath).exists()
        } ?: state.attachments.firstOrNull { it.assetId == asset.id }
    }

    var billPages by remember(attachment?.localPath) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var billLoadError by remember(attachment?.localPath) { mutableStateOf<String?>(null) }
    var billLoading by remember(attachment?.localPath) { mutableStateOf(false) }
    var currentPageIdx by remember(attachment?.localPath) { mutableIntStateOf(0) }
    var showShareProofDialog by remember { mutableStateOf(false) }

    LaunchedEffect(attachment?.localPath, attachment?.mimeType, attachment?.previewRotationDegrees) {
        billPages.forEach { if (!it.isRecycled) it.recycle() }
        billPages = emptyList()
        billLoadError = null
        currentPageIdx = 0

        val path = attachment?.localPath ?: return@LaunchedEffect
        val file = File(path)
        if (!file.exists()) {
            billLoadError = "Saved bill file is missing on this phone."
            return@LaunchedEffect
        }
        billLoading = true
        withContext(Dispatchers.IO) {
            if (attachment.mimeType.startsWith("image/")) {
                val bmp = runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    val sample = BillOcrEngine.computeSampleSize(opts.outWidth, opts.outHeight, 2000)
                    val original = BitmapFactory.decodeFile(
                        file.absolutePath,
                        BitmapFactory.Options().apply { inSampleSize = sample }
                    ) ?: return@runCatching null
                    val degrees = attachment.previewRotationDegrees
                    if (degrees == 0) return@runCatching original
                    val rotation = Matrix().apply { postRotate(degrees.toFloat()) }
                    Bitmap.createBitmap(original, 0, 0, original.width, original.height, rotation, true)
                        .also { if (it != original) original.recycle() }
                }.getOrNull()
                if (bmp != null) {
                    billPages = listOf(bmp)
                } else {
                    billLoadError = "Could not open this bill image."
                }
            } else if (attachment.mimeType == "application/pdf" || file.extension.equals("pdf", true)) {
                val outcome = ProofPdfGenerator.renderPdfPages(file, maxPages = 6, maxDimPx = 1500)
                if (outcome.pages.isNotEmpty()) {
                    billPages = outcome.pages
                } else {
                    billLoadError = outcome.errorMessage ?: "Could not preview this PDF."
                }
            } else {
                billLoadError = "Preview isn't available for ${attachment.fileName}."
            }
        }
        billLoading = false
    }

    DisposableEffect(Unit) {
        onDispose {
            billPages.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    if (showShareProofDialog && asset != null) {
        ShareProofPreviewDialog(
            asset = asset,
            state = state,
            attachment = attachment,
            onDismiss = { showShareProofDialog = false },
            onSharePdf = { pdfFile ->
                runCatching {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        pdfFile
                    )
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share Proof PDF"))
                }.onFailure {
                    onNotify("Could not open share sheet: ${it.message}")
                }
            }
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Show Proof",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = BillSafeColors.Ink
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = BillSafeColors.Ink)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BillSafeColors.HeaderGlass)
            )
        }
    ) { innerPadding ->
        if (asset == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("We couldn't find that bill.", style = MaterialTheme.typography.titleMedium)
            }
            return@Scaffold
        }

        val today = remember(state.profile.timezone) { DateUtilsIst.todayIso(state.profile.timezone) }
        val cutoffDays = remember(asset.category, asset.brand, asset.warrantyMonths) {
            DateUtilsIst.extendedWarrantyCutoffDays(asset.category, asset.brand, asset.warrantyMonths)
        }
        val ws = remember(asset, today, cutoffDays) {
            DateUtilsIst.getWarrantySummary(
                asset.purchaseDate,
                asset.warrantyExpiresOn,
                today,
                extendedCutoffDays = cutoffDays
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Large high-contrast counter proof card
            item {
                SignalHeaderCard(cornerRadius = 16.dp, contentPadding = 20.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = listOfNotNull(asset.brand, asset.sellerName).joinToString(" · ").ifBlank { "SAVED PROOF" }.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = BillSafeColors.InkMuted
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = asset.name,
                                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 26.sp, lineHeight = 31.sp),
                                color = BillSafeColors.Ink
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        WarrantyBadge(ws.status, ws.label)
                    }

                    Spacer(Modifier.height(18.dp))
                    HorizontalDivider(color = BillSafeColors.LineSoft)
                    Spacer(Modifier.height(14.dp))

                    ProofLargeField(
                        label = "PURCHASE DATE",
                        value = asset.purchaseDate?.takeIf { it.isNotBlank() }?.let {
                            DateUtilsIst.formatDisplayDate(it)
                        } ?: "Not set"
                    )
                    Spacer(Modifier.height(14.dp))

                    ProofLargeField(
                        label = "WARRANTY END DATE",
                        value = asset.warrantyExpiresOn?.takeIf { it.isNotBlank() }?.let {
                            DateUtilsIst.formatDisplayDate(it)
                        } ?: "Not set",
                        accentColor = BillSafeColors.Emerald
                    )
                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SERIAL / IMEI NUMBER",
                                style = MaterialTheme.typography.labelSmall,
                                color = BillSafeColors.InkMuted
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = asset.serialNumber?.takeIf { it.isNotBlank() } ?: "Not added",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                color = BillSafeColors.Ink
                            )
                        }
                        asset.serialNumber?.takeIf { it.isNotBlank() }?.let { sn ->
                            IconButton(onClick = { onCopy("Serial number", sn) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy serial number", tint = BillSafeColors.Ink)
                            }
                        }
                    }

                    if (!asset.invoiceNumber.isNullOrBlank() || asset.amountPaise > 0L) {
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = BillSafeColors.LineSoft)
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            asset.invoiceNumber?.takeIf { it.isNotBlank() }?.let { inv ->
                                Column {
                                    Text("INVOICE #", style = MaterialTheme.typography.labelSmall, color = BillSafeColors.InkMuted)
                                    Text(inv, fontFamily = FontFamily.Monospace, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = BillSafeColors.Ink)
                                }
                            }
                            if (asset.amountPaise > 0L) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("PRICE", style = MaterialTheme.typography.labelSmall, color = BillSafeColors.InkMuted)
                                    Text(
                                        MoneyFormat.formatInrFromPaise(asset.amountPaise),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BillSafeColors.Ink
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Share Proof PDF CTA
            item {
                Button(
                    onClick = { showShareProofDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BillSafeColors.Ink,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Share proof (PDF)",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Zoomable bill viewer
            item {
                SectionCard(cornerRadius = 14.dp, contentPadding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = BillSafeColors.Emerald, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Original bill (pinch or tap +/- to zoom)",
                                style = MaterialTheme.typography.labelMedium,
                                color = BillSafeColors.Ink
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))

                    when {
                        billLoading -> {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(220.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = BillSafeColors.Emerald)
                            }
                        }
                        billPages.isNotEmpty() -> {
                            val activeBitmap = billPages[currentPageIdx.coerceIn(0, billPages.lastIndex)]
                            ZoomableBillCanvas(
                                bitmap = activeBitmap,
                                contentDescription = "Bill page ${currentPageIdx + 1}"
                            )
                            if (billPages.size > 1) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        enabled = currentPageIdx > 0,
                                        onClick = { currentPageIdx-- }
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous page")
                                    }
                                    Text(
                                        "Page ${currentPageIdx + 1} of ${billPages.size}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = BillSafeColors.Ink
                                    )
                                    IconButton(
                                        enabled = currentPageIdx < billPages.lastIndex,
                                        onClick = { currentPageIdx++ }
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next page")
                                    }
                                }
                            }
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BillSafeColors.SurfaceMuted)
                                    .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(10.dp))
                                    .padding(20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = billLoadError ?: "No bill photo or PDF attached yet.",
                                    style = MaterialTheme.typography.bodyMedium,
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

@Composable
private fun ProofLargeField(
    label: String,
    value: String,
    accentColor: Color = BillSafeColors.Ink
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = BillSafeColors.InkMuted
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
private fun ZoomableBillCanvas(
    bitmap: Bitmap,
    contentDescription: String
) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offsetX by remember(bitmap) { mutableFloatStateOf(0f) }
    var offsetY by remember(bitmap) { mutableFloatStateOf(0f) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(BillSafeColors.Ink)
                .clipToBounds()
                .pointerInput(bitmap) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                            } else {
                                scale = 2.5f
                            }
                        }
                    )
                }
                .pointerInput(bitmap) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        if (nextScale <= 1.01f) {
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            val maxPanX = size.width * (nextScale - 1f) / 2f
                            val maxPanY = size.height * (nextScale - 1f) / 2f
                            offsetX = (offsetX + pan.x).coerceIn(-maxPanX, maxPanX)
                            offsetY = (offsetY + pan.y).coerceIn(-maxPanY, maxPanY)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (!bitmap.isRecycled) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Zoom: ${(scale * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = BillSafeColors.InkMuted
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(
                    onClick = {
                        scale = (scale - 0.5f).coerceAtLeast(1f)
                        if (scale == 1f) { offsetX = 0f; offsetY = 0f }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", modifier = Modifier.size(16.dp))
                }
                OutlinedButton(
                    onClick = {
                        scale = 1f; offsetX = 0f; offsetY = 0f
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset zoom", modifier = Modifier.size(16.dp))
                }
                OutlinedButton(
                    onClick = { scale = (scale + 0.5f).coerceAtMost(4f) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Zoom in", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun ShareProofPreviewDialog(
    asset: AssetRecord,
    state: VaultState,
    attachment: `in`.billsafe.app.core.AttachmentRecord?,
    onDismiss: () -> Unit,
    onSharePdf: (File) -> Unit
) {
    val context = LocalContext.current
    var hideAddress by remember { mutableStateOf(false) }
    var hidePhone by remember { mutableStateOf(false) }
    var hidePrice by remember { mutableStateOf(false) }
    var addressText by remember { mutableStateOf(state.profile.address) }

    var generatedFile by remember { mutableStateOf<File?>(null) }
    var previewPages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var totalPdfPages by remember { mutableIntStateOf(0) }
    var rendering by remember { mutableStateOf(true) }

    LaunchedEffect(hideAddress, hidePhone, hidePrice, addressText) {
        rendering = true
        val options = ProofPrivacyOptions(
            hideAddress = hideAddress,
            hidePhone = hidePhone,
            hidePrice = hidePrice
        )
        val result = withContext(Dispatchers.IO) {
            val file = ProofPdfGenerator.generate(
                context = context,
                asset = asset,
                profile = state.profile,
                attachment = attachment,
                options = options,
                addressOverride = addressText
            )
            val rendered = ProofPdfGenerator.renderPdfPages(file, maxPages = 4, maxDimPx = 900)
            file to rendered
        }
        previewPages.forEach { if (!it.isRecycled) it.recycle() }
        generatedFile = result.first
        previewPages = result.second.pages
        totalPdfPages = result.second.totalPages
        rendering = false
    }

    DisposableEffect(Unit) {
        onDispose {
            previewPages.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
                .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(16.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Preview Proof PDF",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = BillSafeColors.Ink
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = BillSafeColors.Ink)
                }
            }

            // Privacy toggles
            PrivacyToggleRow("Hide price", hidePrice) { hidePrice = it }
            PrivacyToggleRow("Hide phone number", hidePhone) { hidePhone = it }
            PrivacyToggleRow("Hide address", hideAddress) { hideAddress = it }

            if (!hideAddress) {
                OutlinedTextField(
                    value = addressText,
                    onValueChange = { addressText = it },
                    label = { Text("Address (optional)") },
                    placeholder = { Text("Leave blank to omit") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HorizontalDivider(color = BillSafeColors.LineSoft)

            Text(
                text = if (totalPdfPages > 0) "PDF Preview ($totalPdfPages page${if (totalPdfPages == 1) "" else "s"})" else "PDF Preview",
                style = MaterialTheme.typography.labelLarge,
                color = BillSafeColors.InkMuted
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 380.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BillSafeColors.SurfaceMuted)
                    .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(10.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (rendering) {
                    CircularProgressIndicator(color = BillSafeColors.Emerald)
                } else if (previewPages.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        previewPages.forEachIndexed { idx, bmp ->
                            if (!bmp.isRecycled) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Proof PDF page ${idx + 1}",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(6.dp))
                                )
                            }
                        }
                    }
                } else {
                    Text("Could not generate preview.", color = BillSafeColors.InkMuted)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Cancel", color = BillSafeColors.Ink)
                }
                Button(
                    onClick = { generatedFile?.let(onSharePdf) },
                    enabled = !rendering && generatedFile != null,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BillSafeColors.Emerald,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1.4f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share PDF", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PrivacyToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = BillSafeColors.Ink)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = BillSafeColors.Emerald
            )
        )
    }
}
