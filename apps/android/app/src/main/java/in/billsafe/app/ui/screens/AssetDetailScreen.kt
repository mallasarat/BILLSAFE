package `in`.billsafe.app.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import `in`.billsafe.app.core.BrandGuides
import `in`.billsafe.app.core.ClaimReadinessEngine
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.LifespanEngine
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.RepairVerdict
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.core.WarrantyStatus
import `in`.billsafe.app.ui.components.AnimatedLifespanBar
import `in`.billsafe.app.ui.components.ReadinessBadge
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.components.SignalHeaderCard
import `in`.billsafe.app.ui.components.TintedIconBadge
import `in`.billsafe.app.ui.components.WarrantyBadge
import `in`.billsafe.app.ui.theme.BillSafeColors
import java.io.File
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetDetailScreen(
    assetId: String,
    state: VaultState,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onShowProof: (String) -> Unit = {},
    onDelete: (String) -> Unit,
    onDeleteAttachment: (String) -> Unit,
    onToggleLifecycle: (String) -> Unit,
    onAddReturnWindow: (assetId: String, assetName: String, returnByDate: String) -> Unit = { _, _, _ -> },
    onSaveComplaint: (assetId: String, ticketNumber: String, contactDate: String, replyDueDate: String, notes: String, defectSummary: String) -> Unit = { _, _, _, _, _, _ -> },
    onOpenAnalyzer: () -> Unit,
    onOpenGuide: (String) -> Unit,
    onOpenAttachment: (localPath: String, mimeType: String) -> Unit,
    onShareAttachment: (localPath: String, mimeType: String) -> Unit
) {
    val asset = state.assets.firstOrNull { it.id == assetId }
    val defaultRepairQuote = remember(asset?.id, asset?.amountPaise) {
        val base = asset?.amountPaise ?: 0L
        if (base > 0L) ((base / 100.0) * 0.25).roundToLong().coerceAtLeast(500L).toString() else ""
    }
    var repairQuoteRs by remember(asset?.id) { mutableStateOf(defaultRepairQuote) }
    var repeatFailure by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var previewImagePath by remember { mutableStateOf<String?>(null) }
    var showReturnDialog by remember { mutableStateOf(false) }
    var returnDateInput by remember { mutableStateOf("") }
    var showComplaintDialog by remember { mutableStateOf(false) }
    var ticketInput by remember { mutableStateOf("") }
    var contactDateInput by remember { mutableStateOf("") }
    var replyDueInput by remember { mutableStateOf("") }
    var complaintNotesInput by remember { mutableStateOf("") }
    var defectInput by remember { mutableStateOf("") }

    if (showReturnDialog && asset != null) {
        AlertDialog(
            onDismissRequest = { showReturnDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(12.dp),
            title = { Text("Add return window date", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter the exact return-by date from your seller (DD-MM-YYYY or YYYY-MM-DD). Sellers' terms differ, so BillSafe never guesses this.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BillSafeColors.InkMuted
                    )
                    OutlinedTextField(
                        value = returnDateInput,
                        onValueChange = { returnDateInput = it },
                        label = { Text("Return-by date") },
                        placeholder = { Text("DD-MM-YYYY") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = DateUtilsIst.normalizeDateInput(returnDateInput) != null,
                    onClick = {
                        onAddReturnWindow(asset.id, asset.name, returnDateInput)
                        returnDateInput = ""
                        showReturnDialog = false
                    }
                ) { Text("Save", color = BillSafeColors.Emerald, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showReturnDialog = false }) { Text("Cancel", color = BillSafeColors.Ink) }
            }
        )
    }

    if (showComplaintDialog && asset != null) {
        AlertDialog(
            onDismissRequest = { showComplaintDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(12.dp),
            title = { Text("Log complaint & reply date", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ticketInput,
                        onValueChange = { ticketInput = it },
                        label = { Text("Ticket number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = contactDateInput,
                        onValueChange = { contactDateInput = it },
                        label = { Text("Contact date (DD-MM-YYYY)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = replyDueInput,
                        onValueChange = { replyDueInput = it },
                        label = { Text("Promised reply date (DD-MM-YYYY)") },
                        placeholder = { Text("Leave blank if none given") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = defectInput,
                        onValueChange = { defectInput = it },
                        label = { Text("Issue summary") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = complaintNotesInput,
                        onValueChange = { complaintNotesInput = it },
                        label = { Text("Notes") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveComplaint(asset.id, ticketInput, contactDateInput, replyDueInput, complaintNotesInput, defectInput)
                        showComplaintDialog = false
                    }
                ) { Text("Save complaint", color = BillSafeColors.Emerald, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showComplaintDialog = false }) { Text("Cancel", color = BillSafeColors.Ink) }
            }
        )
    }

    if (previewImagePath != null) {
        val bmp = remember(previewImagePath) {
            runCatching { BitmapFactory.decodeFile(previewImagePath) }.getOrNull()
        }
        Dialog(onDismissRequest = { previewImagePath = null }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(BillSafeColors.Ink)
                    .padding(12.dp)
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Saved bill photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 520.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Text(
                        "Could not preview this image.",
                        color = Color.White,
                        modifier = Modifier.padding(24.dp)
                    )
                }
                IconButton(
                    onClick = { previewImagePath = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BillSafeColors.ScrimStrong)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
            }
        }
    }

    if (showDeleteConfirm && asset != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(12.dp),
            title = { Text("Delete this bill?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("“${asset.name}” and its saved photo or PDF will be removed from this phone.", color = BillSafeColors.InkMuted) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete(asset.id)
                }) { Text("Delete", color = BillSafeColors.RoseText, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Keep it", color = BillSafeColors.Ink) }
            }
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Bill Details", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = BillSafeColors.Ink)
                    }
                },
                actions = {
                    if (asset != null) {
                        IconButton(onClick = { onEdit(asset.id) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit bill", tint = BillSafeColors.Ink)
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete bill", tint = BillSafeColors.RoseText)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BillSafeColors.HeaderGlass)
            )
        }
    ) { innerPadding ->
        if (asset == null) {
            Column(modifier = Modifier.padding(innerPadding).padding(20.dp)) {
                Text("We couldn't find that bill.", style = MaterialTheme.typography.titleMedium)
            }
            return@Scaffold
        }

        val today = remember { DateUtilsIst.todayIso() }
        val cutoffDays = remember(asset.category, asset.brand, asset.warrantyMonths) {
            DateUtilsIst.extendedWarrantyCutoffDays(asset.category, asset.brand, asset.warrantyMonths)
        }
        val ws = remember(asset, today, cutoffDays) {
            DateUtilsIst.getWarrantySummary(asset.purchaseDate, asset.warrantyExpiresOn, today, extendedCutoffDays = cutoffDays)
        }
        val health = remember(asset, today) {
            LifespanEngine.calculateAssetHealth(asset.amountPaise, asset.purchaseDate, asset.expectedLifespanMonths, today)
        }
        val assetAttachments = remember(state.attachments, asset.id) { state.attachments.filter { it.assetId == asset.id } }
        val assetLifecycles = remember(state.lifecycles, asset.id) { state.lifecycles.filter { it.assetId == asset.id } }
        val readiness = remember(asset, assetAttachments) {
            ClaimReadinessEngine.assess(
                asset.sellerName, asset.invoiceNumber, asset.purchaseDate, asset.amountPaise,
                asset.gstin, asset.serialNumber, assetAttachments.any { it.localPath != null && File(it.localPath).exists() }
            )
        }
        val repairResult = remember(asset, repairQuoteRs, repeatFailure, health, ws) {
            LifespanEngine.evaluateRepairVsReplace(
                replacementPricePaise = asset.amountPaise.coerceAtLeast(100_000L),
                repairQuotePaise = MoneyFormat.rupeesToPaise(repairQuoteRs),
                ageMonths = health.ageMonths,
                expectedLifespanMonths = asset.expectedLifespanMonths,
                underWarranty = ws.status == WarrantyStatus.COVERED || ws.status == WarrantyStatus.EXPIRING_SOON,
                repeatFailure = repeatFailure
            )
        }
        val matchingGuide = remember(asset.brand) { BrandGuides.matchBrand(asset.brand) }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Light Glass summary anchor card
            item {
                SignalHeaderCard(contentPadding = 20.dp) {
                    Text(asset.name, style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${asset.sellerName ?: "Store not added"} · Bought ${DateUtilsIst.formatDisplayDate(asset.purchaseDate)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = BillSafeColors.InkMuted
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            MoneyFormat.formatInrFromPaise(asset.amountPaise),
                            style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                            color = BillSafeColors.Ink
                        )
                        WarrantyBadge(ws.status, ws.label)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = asset.warrantyExpiresOn?.let {
                            "Warranty ends ${DateUtilsIst.formatDisplayDate(it)}"
                        } ?: "Warranty end date not set",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = BillSafeColors.Ink
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { onShowProof(asset.id) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BillSafeColors.Ink,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Show Proof (Counter View & PDF)", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(12.dp))
                    AnimatedLifespanBar(
                        percent = health.lifespanUsedPercent,
                        height = 6.dp,
                        trackColor = BillSafeColors.LineSoft,
                        fillColor = when {
                            health.lifespanUsedPercent >= 90 -> BillSafeColors.SignalRed
                            health.lifespanUsedPercent >= 70 -> BillSafeColors.WarningText
                            else -> BillSafeColors.Emerald
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "About ${health.remainingMonths} mo of typical life left",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = BillSafeColors.InkMuted
                        )
                        Text(
                            health.healthBand.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = BillSafeColors.Emerald
                        )
                    }
                }
            }

            // Tinted metric pair
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionCard(
                        modifier = Modifier.weight(1f),
                        containerColor = BillSafeColors.TintMint,
                        borderColor = BillSafeColors.EmeraldBorder,
                        cornerRadius = 0.dp,
                        contentPadding = 14.dp
                    ) {
                        Text("Cost per day", style = MaterialTheme.typography.labelSmall, color = BillSafeColors.EmeraldText)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            MoneyFormat.formatInrFromPaise(health.costPerDayPaise),
                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                            color = BillSafeColors.Ink
                        )
                        Text("est. ${MoneyFormat.formatInrFromPaise(health.projectedDailyCostAtLifespanPaise)}/day full life", style = MaterialTheme.typography.labelSmall, color = BillSafeColors.InkMuted)
                    }
                    SectionCard(
                        modifier = Modifier.weight(1f),
                        containerColor = BillSafeColors.TintViolet,
                        borderColor = BillSafeColors.VioletBorder,
                        cornerRadius = 0.dp,
                        contentPadding = 14.dp
                    ) {
                        Text("Claim ready", style = MaterialTheme.typography.labelSmall, color = BillSafeColors.VioletText)
                        Spacer(Modifier.height(6.dp))
                        ReadinessBadge(readiness.status, readiness.score)
                    }
                }
            }

            // Missing details with direct Edit action
            if (readiness.flags.isNotEmpty()) {
                item {
                    SectionCard(containerColor = BillSafeColors.TintCream, borderColor = BillSafeColors.AmberBorder, cornerRadius = 0.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Missing details", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.AmberText)
                            TextButton(onClick = { onEdit(asset.id) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                                Text("Edit bill", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.Brand700)
                            }
                        }
                        readiness.flags.forEach { flag ->
                            Text("• ${flag.title}: ${flag.action}", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.Ink)
                            Spacer(Modifier.height(3.dp))
                        }
                    }
                }
            }

            // Bill details
            item {
                SectionCard(cornerRadius = 0.dp) {
                    Text("Bill details", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                    Spacer(Modifier.height(8.dp))
                    MetadataRow("Warranty ends", DateUtilsIst.formatDisplayDate(asset.warrantyExpiresOn))
                    ws.extendedCutoffDate?.let {
                        MetadataRow("Extended cover cutoff", DateUtilsIst.formatDisplayDate(it))
                    }
                    MetadataRow("Bill number", asset.invoiceNumber ?: "Not added", mono = asset.invoiceNumber != null)
                    MetadataRow(
                        "Shop GST",
                        asset.gstin?.let { "$it ${if (asset.gstinValid) "✓" else "⚠"}" } ?: "Not added",
                        mono = asset.gstin != null
                    )
                    MetadataRow("Serial / IMEI", asset.serialNumber ?: "Not added", mono = asset.serialNumber != null)
                    asset.notes?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                    }
                }
            }

            // Saved bill photo / PDF (tap to view/open, share, or remove!)
            item {
                SectionCard(cornerRadius = 0.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Saved bill photo / PDF", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                        TextButton(onClick = { onEdit(asset.id) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text(if (assetAttachments.isEmpty()) "Attach" else "Add file", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.Brand700)
                        }
                    }
                    if (assetAttachments.isEmpty()) {
                        Text("No bill photo or PDF added yet.", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                    } else {
                        Spacer(Modifier.height(6.dp))
                        assetAttachments.forEach { att ->
                            val exists = att.localPath != null && File(att.localPath).exists()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(BillSafeColors.Canvas)
                                    .border(1.dp, BillSafeColors.Line, RoundedCornerShape(12.dp))
                                    .clickable(enabled = exists) {
                                        val path = att.localPath ?: return@clickable
                                        if (att.mimeType.startsWith("image/")) previewImagePath = path
                                        else onOpenAttachment(path, att.mimeType)
                                    }
                                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TintedIconBadge(
                                    icon = Icons.Rounded.Description,
                                    background = BillSafeColors.TintMint,
                                    tint = BillSafeColors.Brand700,
                                    size = 36.dp,
                                    iconSize = 18.dp,
                                    cornerRadius = 0.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(att.fileName, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                                    Text(
                                        buildString {
                                            if (exists) append("${att.sizeBytes / 1024} KB · tap to view")
                                            else if (!att.storagePath.isNullOrBlank()) append("Sync to download from cloud")
                                            else append("File missing on device")
                                            append(if (!att.storagePath.isNullOrBlank()) " · Cloud" else " · Local")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            !exists && att.storagePath.isNullOrBlank() -> BillSafeColors.RoseText
                                            !att.storagePath.isNullOrBlank() -> BillSafeColors.Brand700
                                            else -> BillSafeColors.InkMuted
                                        }
                                    )
                                }
                                if (exists) {
                                    val sharePath = att.localPath
                                    IconButton(onClick = { onShareAttachment(sharePath, att.mimeType) }) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share bill", tint = BillSafeColors.InkMuted, modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = { onDeleteAttachment(att.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove file", tint = BillSafeColors.RoseText, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Deadlines & Complaints (user-entered return window, ticket #, contact date, reply date, notes)
            item {
                val assetClaims = state.claims.filter { it.assetId == asset.id }
                SectionCard(cornerRadius = 0.dp) {
                    Text("Return window & complaints", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                    Text(
                        "Enter exact dates from your seller or support ticket — never guessed.",
                        style = MaterialTheme.typography.labelSmall,
                        color = BillSafeColors.InkMuted
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showReturnDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Add return date", maxLines = 1) }
                        OutlinedButton(
                            onClick = {
                                val existing = assetClaims.firstOrNull()
                                ticketInput = existing?.priorTicketId.orEmpty()
                                contactDateInput = existing?.contactDate.orEmpty()
                                replyDueInput = existing?.replyDueDate.orEmpty()
                                complaintNotesInput = existing?.notes.orEmpty()
                                defectInput = existing?.defectSummary.orEmpty()
                                showComplaintDialog = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text(if (assetClaims.isEmpty()) "Log complaint" else "Edit complaint", maxLines = 1) }
                    }
                    if (assetClaims.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        assetClaims.forEach { cl ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BillSafeColors.SurfaceMuted)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Ticket: ${cl.priorTicketId?.ifBlank { "—" } ?: "—"}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                                    color = BillSafeColors.Ink
                                )
                                cl.contactDate?.takeIf { it.isNotBlank() }?.let {
                                    Text("Contacted: ${DateUtilsIst.formatDisplayDate(it)}", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                                }
                                cl.replyDueDate?.takeIf { it.isNotBlank() }?.let {
                                    Text("Reply due: ${DateUtilsIst.formatDisplayDate(it)}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = BillSafeColors.Emerald)
                                }
                                cl.notes.takeIf { it.isNotBlank() }?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = BillSafeColors.Ink)
                                }
                            }
                        }
                    }
                }
            }

            // Reminders
            if (assetLifecycles.isNotEmpty()) {
                item {
                    SectionCard(cornerRadius = 0.dp) {
                        Text("Reminders", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                        Spacer(Modifier.height(6.dp))
                        assetLifecycles.forEach { lc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleLifecycle(lc.id) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (lc.doneAtIso != null) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = BillSafeColors.Brand600,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(lc.title, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                                    Text(DateUtilsIst.formatDisplayDate(lc.dueDate), style = MaterialTheme.typography.labelSmall, color = BillSafeColors.InkMuted)
                                }
                            }
                        }
                    }
                }
            }

            // Inline Fix or Buy New?
            item {
                val (verdictBg, verdictBorder, verdictColor) = when (repairResult.verdict) {
                    RepairVerdict.REPAIR -> Triple(BillSafeColors.EmeraldBg, BillSafeColors.EmeraldBorder, BillSafeColors.EmeraldText)
                    RepairVerdict.BORDERLINE -> Triple(BillSafeColors.AmberBg, BillSafeColors.AmberBorder, BillSafeColors.AmberText)
                    RepairVerdict.REPLACE -> Triple(BillSafeColors.RoseBg, BillSafeColors.RoseBorder, BillSafeColors.RoseText)
                }
                SectionCard(cornerRadius = 0.dp) {
                    Text("Fix or Buy New?", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                    Text(
                        "Compared against your original price (${MoneyFormat.formatInrFromPaise(asset.amountPaise)}).",
                        style = MaterialTheme.typography.labelSmall,
                        color = BillSafeColors.InkMuted
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = repairQuoteRs,
                        onValueChange = { repairQuoteRs = it },
                        label = { Text("Repair quote (₹)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = BillSafeColors.Canvas,
                            focusedBorderColor = BillSafeColors.Ink,
                            unfocusedBorderColor = BillSafeColors.Line
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = repeatFailure,
                            onCheckedChange = { repeatFailure = it },
                            colors = CheckboxDefaults.colors(checkedColor = BillSafeColors.Brand600)
                        )
                        Text("Broke before in the last year?", style = MaterialTheme.typography.bodySmall)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(verdictBg)
                            .border(1.dp, verdictBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Column {
                            Text("${repairResult.verdict.label} — ${repairResult.headline}", style = MaterialTheme.typography.titleSmall, color = verdictColor)
                            Spacer(Modifier.height(4.dp))
                            repairResult.reasons.forEach { r ->
                                Text("• $r", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.Ink)
                            }
                        }
                    }
                }
            }

            // Actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onOpenAnalyzer,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BillSafeColors.Emerald, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BillSafeColors.SignalRed, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Check product lifespan in Analyzer", fontWeight = FontWeight.ExtraBold)
                    }
                    if (matchingGuide != null) {
                        OutlinedButton(
                            onClick = { onOpenGuide(matchingGuide.slug) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("${matchingGuide.brand} support & warranty tips")
                        }
                    }
                    Text(
                        text = "Tip: If there's a defect, just show this saved bill to your shopkeeper or brand desk for quick replacement or checkup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BillSafeColors.InkMuted
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun MetadataRow(label: String, value: String, mono: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = FontWeight.Bold,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default
            ),
            color = BillSafeColors.Ink
        )
    }
}
