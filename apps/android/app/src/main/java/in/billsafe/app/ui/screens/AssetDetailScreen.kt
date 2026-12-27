package `in`.billsafe.app.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import `in`.billsafe.app.core.BrandGuides
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.LifecycleKind
import `in`.billsafe.app.core.LifespanEngine
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.RepairVerdict
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.core.WarrantyStatus
import `in`.billsafe.app.ui.components.BillThumbnail
import `in`.billsafe.app.ui.components.DarkHeroCard
import `in`.billsafe.app.ui.components.PillBadge
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.components.WarrantyBadge
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.BillSafeRadius
import `in`.billsafe.app.ui.theme.BillSafeSpacing
import java.io.File
import kotlin.math.roundToLong

/**
 * Calm, proof-first Item screen.
 * Hierarchy: Status -> Proof -> Warranty timeline -> One main action -> Details -> Folded extras.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetDetailScreen(
    assetId: String,
    state: VaultState,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onShowProof: (String) -> Unit = {},
    onSomethingBroke: (String) -> Unit = onShowProof,
    onEnableNotifications: () -> Unit = {},
    onDelete: (String) -> Unit,
    onDeleteAttachment: (String) -> Unit,
    onToggleLifecycle: (String) -> Unit,
    onAddReturnWindow: (assetId: String, assetName: String, returnByDate: String) -> Unit = { _, _, _ -> },
    onSaveComplaint: (assetId: String, ticketNumber: String, contactDate: String, replyDueDate: String, notes: String, defectSummary: String) -> Unit = { _, _, _, _, _, _ -> },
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
    var showOverflowMenu by remember { mutableStateOf(false) }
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

    var showComplaintsSection by remember { mutableStateOf(false) }
    var showRepairSection by remember { mutableStateOf(false) }

    if (showReturnDialog && asset != null) {
        AlertDialog(
            onDismissRequest = { showReturnDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(BillSafeRadius.Card),
            title = { Text("Add return date", style = MaterialTheme.typography.headlineMedium, color = BillSafeColors.Ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter the exact return-by date from the seller (DD-MM-YYYY or YYYY-MM-DD). Sellers have different rules, so BillSafe never guesses this.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BillSafeColors.InkMuted
                    )
                    val returnValid = returnDateInput.isBlank() || DateUtilsIst.normalizeDateInput(returnDateInput) != null
                    OutlinedTextField(
                        value = returnDateInput,
                        onValueChange = { returnDateInput = it },
                        label = { Text("Return-by date") },
                        placeholder = { Text("DD-MM-YYYY") },
                        isError = !returnValid,
                        supportingText = if (!returnValid) {
                            { Text("Enter a real date (DD-MM-YYYY or YYYY-MM-DD)", color = BillSafeColors.SignalRed) }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(BillSafeRadius.Control),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val returnValid = DateUtilsIst.normalizeDateInput(returnDateInput) != null
                TextButton(
                    enabled = returnValid,
                    onClick = {
                        onAddReturnWindow(asset.id, asset.name, returnDateInput)
                        returnDateInput = ""
                        showReturnDialog = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Save date", color = BillSafeColors.Emerald, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showReturnDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel", color = BillSafeColors.Ink) }
            }
        )
    }

    if (showComplaintDialog && asset != null) {
        AlertDialog(
            onDismissRequest = { showComplaintDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(BillSafeRadius.Card),
            title = { Text("Log a complaint", style = MaterialTheme.typography.headlineMedium, color = BillSafeColors.Ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ticketInput,
                        onValueChange = { ticketInput = it },
                        label = { Text("Ticket number") },
                        singleLine = true,
                        shape = RoundedCornerShape(BillSafeRadius.Control),
                        modifier = Modifier.fillMaxWidth()
                    )
                    val contactDateValid = contactDateInput.isBlank() || DateUtilsIst.normalizeDateInput(contactDateInput) != null
                    val replyDueValid = replyDueInput.isBlank() || DateUtilsIst.normalizeDateInput(replyDueInput) != null
                    OutlinedTextField(
                        value = contactDateInput,
                        onValueChange = { contactDateInput = it },
                        label = { Text("Date you contacted them") },
                        placeholder = { Text("DD-MM-YYYY") },
                        isError = !contactDateValid,
                        supportingText = if (!contactDateValid) {
                            { Text("Enter a real date (DD-MM-YYYY or YYYY-MM-DD)", color = BillSafeColors.SignalRed) }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(BillSafeRadius.Control),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = replyDueInput,
                        onValueChange = { replyDueInput = it },
                        label = { Text("Promised reply date") },
                        placeholder = { Text("Leave blank if none given") },
                        isError = !replyDueValid,
                        supportingText = if (!replyDueValid) {
                            { Text("Enter a real date (DD-MM-YYYY or YYYY-MM-DD)", color = BillSafeColors.SignalRed) }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(BillSafeRadius.Control),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = defectInput,
                        onValueChange = { defectInput = it },
                        label = { Text("What went wrong?") },
                        singleLine = true,
                        shape = RoundedCornerShape(BillSafeRadius.Control),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = complaintNotesInput,
                        onValueChange = { complaintNotesInput = it },
                        label = { Text("Notes") },
                        minLines = 2,
                        shape = RoundedCornerShape(BillSafeRadius.Control),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val datesValid = (contactDateInput.isBlank() || DateUtilsIst.normalizeDateInput(contactDateInput) != null) &&
                    (replyDueInput.isBlank() || DateUtilsIst.normalizeDateInput(replyDueInput) != null)
                TextButton(
                    enabled = datesValid,
                    onClick = {
                        onSaveComplaint(asset.id, ticketInput, contactDateInput, replyDueInput, complaintNotesInput, defectInput)
                        showComplaintDialog = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Save complaint", color = BillSafeColors.Emerald, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showComplaintDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel", color = BillSafeColors.Ink) }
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
                    .clip(RoundedCornerShape(BillSafeRadius.Card))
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
                            .clip(RoundedCornerShape(BillSafeRadius.Thumb))
                    )
                } else {
                    Text(
                        "We couldn't open this photo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.padding(24.dp)
                    )
                }
                IconButton(
                    onClick = { previewImagePath = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                        .background(BillSafeColors.ScrimStrong)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close preview", tint = Color.White)
                }
            }
        }
    }

    if (showDeleteConfirm && asset != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(BillSafeRadius.Card),
            title = { Text("Delete this bill?", style = MaterialTheme.typography.headlineMedium, color = BillSafeColors.Ink) },
            text = {
                Text(
                    "“${asset.name}” and its saved photo or PDF will be removed from this phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = BillSafeColors.InkMuted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(asset.id)
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Delete", color = BillSafeColors.SignalRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Keep it", color = BillSafeColors.Ink) }
            }
        )
    }

    Scaffold(
        containerColor = BillSafeColors.Canvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = asset?.name ?: "Bill",
                        style = MaterialTheme.typography.titleLarge,
                        color = BillSafeColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = BillSafeColors.Ink)
                    }
                },
                actions = {
                    if (asset != null) {
                        IconButton(onClick = { onEdit(asset.id) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit bill", tint = BillSafeColors.Ink)
                        }
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = BillSafeColors.Ink)
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                                containerColor = Color.White
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Delete bill", color = BillSafeColors.SignalRed) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Delete, contentDescription = null, tint = BillSafeColors.SignalRed)
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showDeleteConfirm = true
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BillSafeColors.Canvas)
            )
        }
    ) { innerPadding ->
        if (asset == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(BillSafeSpacing.lg),
                contentAlignment = Alignment.Center
            ) {
                SectionCard(contentPadding = 24.dp) {
                    Text("We couldn't find this bill", style = MaterialTheme.typography.headlineMedium, color = BillSafeColors.Ink)
                    Spacer(Modifier.height(BillSafeSpacing.sm))
                    Text(
                        "It may have been deleted from this phone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BillSafeColors.InkMuted
                    )
                    Spacer(Modifier.height(BillSafeSpacing.md))
                    PopButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                        Text("Go back", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            return@Scaffold
        }

        val today = remember(state.profile.timezone) { DateUtilsIst.todayIso(state.profile.timezone) }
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
        val assetClaims = remember(state.claims, asset.id) { state.claims.filter { it.assetId == asset.id } }
        val returnWindowLc = remember(assetLifecycles) {
            assetLifecycles.firstOrNull { it.kind == LifecycleKind.RETURN_WINDOW }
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
        val firstExistingAtt = assetAttachments.firstOrNull { it.localPath != null && File(it.localPath).exists() }
            ?: assetAttachments.firstOrNull()

        val badgeLabel = when (ws.status) {
            WarrantyStatus.COVERED -> "Active"
            WarrantyStatus.EXPIRING_SOON -> "Ending soon"
            WarrantyStatus.EXPIRED -> "Ended"
            WarrantyStatus.UNKNOWN -> "Needs details"
        }
        val heroHeadline = when (ws.status) {
            WarrantyStatus.COVERED -> asset.warrantyExpiresOn?.let { "Ends ${DateUtilsIst.formatDisplayDate(it)}" } ?: "Warranty active"
            WarrantyStatus.EXPIRING_SOON -> when (val d = ws.daysRemaining) {
                0L -> "Warranty ends today"
                1L -> "Warranty ends tomorrow"
                null -> "Warranty ending soon"
                else -> "Warranty ends in $d days"
            }
            WarrantyStatus.EXPIRED -> asset.warrantyExpiresOn?.let { "Ended ${DateUtilsIst.formatDisplayDate(it)}" } ?: "Warranty ended"
            WarrantyStatus.UNKNOWN -> "No warranty date yet"
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = BillSafeSpacing.md,
                end = BillSafeSpacing.md,
                top = BillSafeSpacing.sm,
                bottom = BillSafeSpacing.xl
            ),
            verticalArrangement = Arrangement.spacedBy(BillSafeSpacing.md)
        ) {
            // 1. STATUS + COST PER DAY + PROOF + ONE MAIN ACTION
            item(key = "hero_proof") {
                DarkHeroCard(cornerRadius = BillSafeRadius.Card, contentPadding = 20.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WarrantyBadge(status = ws.status, label = badgeLabel)
                        if (asset.amountPaise > 0L) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "COST / DAY",
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = androidx.compose.ui.unit.TextUnit(9.5f, androidx.compose.ui.unit.TextUnitType.Sp),
                                    fontWeight = FontWeight.SemiBold,
                                    color = BillSafeColors.InkMuted
                                )
                                Text(
                                    text = MoneyFormat.formatInrFromPaise(health.costPerDayPaise),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                    color = BillSafeColors.Ink
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(BillSafeSpacing.sm))
                    Text(
                        text = heroHeadline,
                        style = MaterialTheme.typography.headlineLarge,
                        color = BillSafeColors.Ink,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (ws.status == WarrantyStatus.UNKNOWN) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Add the purchase date or warranty length so we can track it for you.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = BillSafeColors.InkMuted
                        )
                    } else if (ws.daysRemaining != null && ws.status == WarrantyStatus.COVERED) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${ws.daysRemaining} days of cover left",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = BillSafeColors.InkMuted
                        )
                    }

                    Spacer(Modifier.height(BillSafeSpacing.md))

                    // Real proof preview block (tap to open zoomable proof)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(BillSafeRadius.Control))
                            .background(BillSafeColors.SurfaceMuted)
                            .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(BillSafeRadius.Control))
                            .clickable {
                                if (firstExistingAtt != null) onShowProof(asset.id)
                                else onEdit(asset.id)
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BillThumbnail(
                            localPath = firstExistingAtt?.localPath,
                            mimeType = firstExistingAtt?.mimeType,
                            size = 64.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (firstExistingAtt != null) firstExistingAtt.fileName else "No bill photo or PDF yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = BillSafeColors.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (firstExistingAtt != null) {
                                    "Tap to view full screen or share proof"
                                } else {
                                    "Tap to attach your bill photo or PDF"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = BillSafeColors.InkMuted
                            )
                        }
                        Icon(
                            imageVector = if (firstExistingAtt != null) Icons.AutoMirrored.Rounded.ArrowForward else Icons.Rounded.Add,
                            contentDescription = null,
                            tint = BillSafeColors.Ink,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Spacer(Modifier.height(BillSafeSpacing.md))

                    // One clear primary action
                    PopButton(
                        onClick = { onShowProof(asset.id) },
                        containerColor = BillSafeColors.Vermilion,
                        contentColor = Color.White,
                        cornerRadius = BillSafeRadius.Control,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Rounded.Description,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(BillSafeSpacing.sm))
                        Text("Show proof", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }

                    Spacer(Modifier.height(BillSafeSpacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(BillSafeSpacing.sm)
                    ) {
                        TextButton(
                            onClick = { onSomethingBroke(asset.id) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Something broke?", style = MaterialTheme.typography.labelLarge, color = BillSafeColors.Ink)
                        }
                        TextButton(
                            onClick = { showReturnDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(
                                if (returnWindowLc == null) "Add return date" else "Edit return date",
                                style = MaterialTheme.typography.labelLarge,
                                color = BillSafeColors.InkMuted
                            )
                        }
                    }
                }
            }

            // 2. WARRANTY TIMELINE
            item(key = "timeline") {
                SectionCard(contentPadding = 20.dp) {
                    Text(
                        text = "Warranty timeline",
                        style = MaterialTheme.typography.titleLarge,
                        color = BillSafeColors.Ink,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(BillSafeSpacing.md))
                    TimelineStep(
                        title = "Bought",
                        subtitle = asset.purchaseDate?.let { DateUtilsIst.formatDisplayDate(it) } ?: "Date not added",
                        filled = asset.purchaseDate != null,
                        dotColor = if (asset.purchaseDate != null) BillSafeColors.Emerald else BillSafeColors.UnknownBorder,
                        showLine = true
                    )
                    returnWindowLc?.let { ret ->
                        TimelineStep(
                            title = "Return by",
                            subtitle = DateUtilsIst.formatDisplayDate(ret.dueDate),
                            filled = ret.doneAtIso != null,
                            dotColor = BillSafeColors.WarningText,
                            showLine = true
                        )
                    }
                    ws.extendedCutoffDate?.let { cutoff ->
                        TimelineStep(
                            title = "Check extra cover by",
                            subtitle = DateUtilsIst.formatDisplayDate(cutoff),
                            filled = false,
                            dotColor = BillSafeColors.WarningText,
                            showLine = true
                        )
                    }
                    TimelineStep(
                        title = "Warranty ends",
                        subtitle = asset.warrantyExpiresOn?.let { DateUtilsIst.formatDisplayDate(it) } ?: "Not added yet",
                        filled = ws.status == WarrantyStatus.EXPIRED,
                        dotColor = when (ws.status) {
                            WarrantyStatus.EXPIRED -> BillSafeColors.SignalRed
                            WarrantyStatus.EXPIRING_SOON -> BillSafeColors.WarningText
                            WarrantyStatus.COVERED -> BillSafeColors.Emerald
                            WarrantyStatus.UNKNOWN -> BillSafeColors.UnknownBorder
                        },
                        showLine = false
                    )
                }
            }

            // 3. DETAILS (honest labels: Confirmed / Not added)
            item(key = "details") {
                SectionCard(contentPadding = 20.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Details",
                            style = MaterialTheme.typography.titleLarge,
                            color = BillSafeColors.Ink,
                            modifier = Modifier.semantics { heading() }
                        )
                        TextButton(
                            onClick = { onEdit(asset.id) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Edit", style = MaterialTheme.typography.labelLarge, color = BillSafeColors.Ink)
                        }
                    }
                    HorizontalDivider(color = BillSafeColors.LineSoft)
                    DetailLine(
                        label = "Price paid",
                        value = if (asset.amountPaise > 0L) MoneyFormat.formatInrFromPaise(asset.amountPaise) else "Not added",
                        confirmed = asset.amountPaise > 0L,
                        isAmount = true
                    )
                    DetailLine(
                        label = "Store",
                        value = asset.sellerName?.takeIf { it.isNotBlank() } ?: "Not added",
                        confirmed = !asset.sellerName.isNullOrBlank()
                    )
                    DetailLine(
                        label = "Brand",
                        value = asset.brand?.takeIf { it.isNotBlank() } ?: "Not added",
                        confirmed = !asset.brand.isNullOrBlank()
                    )
                    DetailLine(
                        label = "Bill number",
                        value = asset.invoiceNumber?.takeIf { it.isNotBlank() } ?: "Not added",
                        confirmed = !asset.invoiceNumber.isNullOrBlank()
                    )
                    DetailLine(
                        label = "Serial / IMEI",
                        value = asset.serialNumber?.takeIf { it.isNotBlank() } ?: "Not added",
                        confirmed = !asset.serialNumber.isNullOrBlank()
                    )
                    DetailLine(
                        label = "Shop GST",
                        value = asset.gstin?.takeIf { it.isNotBlank() }?.let {
                            "$it (${if (asset.gstinValid) "valid" else "check"})"
                        } ?: "Not added",
                        confirmed = !asset.gstin.isNullOrBlank() && asset.gstinValid
                    )
                    asset.notes?.takeIf { it.isNotBlank() }?.let { note ->
                        Spacer(Modifier.height(BillSafeSpacing.sm))
                        Text("Notes", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.InkMuted)
                        Spacer(Modifier.height(4.dp))
                        Text(note, style = MaterialTheme.typography.bodyMedium, color = BillSafeColors.Ink)
                    }
                }
            }

            // 4. SAVED FILES (view / share / remove)
            if (assetAttachments.isNotEmpty()) {
                item(key = "files") {
                    SectionCard(contentPadding = 20.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Saved files", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                            TextButton(
                                onClick = { onEdit(asset.id) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Add file", style = MaterialTheme.typography.labelLarge, color = BillSafeColors.Ink)
                            }
                        }
                        Spacer(Modifier.height(BillSafeSpacing.xs))
                        assetAttachments.forEach { att ->
                            val exists = att.localPath != null && File(att.localPath).exists()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(BillSafeRadius.Control))
                                    .background(BillSafeColors.SurfaceMuted)
                                    .clickable(enabled = exists) {
                                        val path = att.localPath ?: return@clickable
                                        if (att.mimeType.startsWith("image/")) previewImagePath = path
                                        else onOpenAttachment(path, att.mimeType)
                                    }
                                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BillThumbnail(localPath = att.localPath, mimeType = att.mimeType, size = 44.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        att.fileName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = BillSafeColors.Ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (exists) "${(att.sizeBytes / 1024).coerceAtLeast(1)} KB · Saved on phone"
                                        else if (!att.storagePath.isNullOrBlank()) "Available in cloud backup"
                                        else "File missing on this phone",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (!exists && att.storagePath.isNullOrBlank()) BillSafeColors.SignalRed else BillSafeColors.InkMuted
                                    )
                                }
                                if (exists) {
                                    val sharePath = att.localPath
                                    IconButton(
                                        onClick = { onShareAttachment(sharePath, att.mimeType) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share file", tint = BillSafeColors.Ink)
                                    }
                                }
                                IconButton(
                                    onClick = { onDeleteAttachment(att.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove file", tint = BillSafeColors.SignalRed)
                                }
                            }
                        }
                    }
                }
            }

            // 5. REMINDERS (tap to toggle with Undo, plus opt-in notification permission)
            item(key = "reminders") {
                SectionCard(contentPadding = 20.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Reminders", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                        TextButton(
                            onClick = onEnableNotifications,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(
                                Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = BillSafeColors.Ink,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Allow alerts", style = MaterialTheme.typography.labelLarge, color = BillSafeColors.Ink)
                        }
                    }
                    if (assetLifecycles.isEmpty()) {
                        Text(
                            "No reminders yet. Add a return date or warranty end date to get alerts.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = BillSafeColors.InkMuted
                        )
                    } else {
                        assetLifecycles.forEach { lc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable { onToggleLifecycle(lc.id) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (lc.doneAtIso != null) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (lc.doneAtIso != null) "Done" else "Mark done",
                                    tint = if (lc.doneAtIso != null) BillSafeColors.Emerald else BillSafeColors.InkMuted,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(lc.title, style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                                    Text(
                                        DateUtilsIst.formatDisplayDate(lc.dueDate),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = BillSafeColors.InkMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 6. FOLDED COMPLAINTS
            item(key = "complaints") {
                SectionCard(contentPadding = 16.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { showComplaintsSection = !showComplaintsSection },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Complaints", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                            Text(
                                if (assetClaims.isEmpty()) "None logged yet" else "${assetClaims.size} logged",
                                style = MaterialTheme.typography.bodySmall,
                                color = BillSafeColors.InkMuted
                            )
                        }
                        Icon(
                            imageVector = if (showComplaintsSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showComplaintsSection) "Hide complaints" else "Show complaints",
                            tint = BillSafeColors.Ink
                        )
                    }
                    AnimatedVisibility(visible = showComplaintsSection) {
                        Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            assetClaims.forEach { cl ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(BillSafeRadius.Thumb))
                                        .background(BillSafeColors.SurfaceMuted)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text("Ticket: ${cl.priorTicketId?.ifBlank { "Not added" } ?: "Not added"}", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                                    cl.contactDate?.takeIf { it.isNotBlank() }?.let {
                                        Text("Contacted ${DateUtilsIst.formatDisplayDate(it)}", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                                    }
                                    cl.replyDueDate?.takeIf { it.isNotBlank() }?.let {
                                        Text("Reply promised by ${DateUtilsIst.formatDisplayDate(it)}", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.Emerald)
                                    }
                                    cl.notes.takeIf { it.isNotBlank() }?.let {
                                        Text(it, style = MaterialTheme.typography.bodyMedium, color = BillSafeColors.Ink)
                                    }
                                }
                            }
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
                                shape = RoundedCornerShape(BillSafeRadius.Control),
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(if (assetClaims.isEmpty()) "Log a complaint" else "Edit complaint", color = BillSafeColors.Ink)
                            }
                        }
                    }
                }
            }

            // 7. FOLDED REPAIR CHECK
            item(key = "repair_check") {
                SectionCard(contentPadding = 16.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { showRepairSection = !showRepairSection },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Fix or buy new?", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                            Text(
                                "Compare a repair quote with what you paid",
                                style = MaterialTheme.typography.bodySmall,
                                color = BillSafeColors.InkMuted
                            )
                        }
                        Icon(
                            imageVector = if (showRepairSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showRepairSection) "Hide repair check" else "Show repair check",
                            tint = BillSafeColors.Ink
                        )
                    }
                    AnimatedVisibility(visible = showRepairSection) {
                        val (verdictBg, verdictBorder, verdictColor) = when (repairResult.verdict) {
                            RepairVerdict.REPAIR -> Triple(BillSafeColors.EmeraldSoft, BillSafeColors.EmeraldBorder, BillSafeColors.Emerald)
                            RepairVerdict.BORDERLINE -> Triple(BillSafeColors.WarningSoft, BillSafeColors.WarningBorder, BillSafeColors.WarningText)
                            RepairVerdict.REPLACE -> Triple(BillSafeColors.SignalRedSoft, BillSafeColors.SignalRedBorder, BillSafeColors.SignalRed)
                        }
                        Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = repairQuoteRs,
                                onValueChange = { repairQuoteRs = it },
                                label = { Text("Repair quote (₹)") },
                                singleLine = true,
                                shape = RoundedCornerShape(BillSafeRadius.Control),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = BillSafeColors.Canvas,
                                    focusedBorderColor = BillSafeColors.Ink,
                                    unfocusedBorderColor = BillSafeColors.LineSoft
                                ),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable { repeatFailure = !repeatFailure }
                            ) {
                                Checkbox(
                                    checked = repeatFailure,
                                    onCheckedChange = { repeatFailure = it },
                                    colors = CheckboxDefaults.colors(checkedColor = BillSafeColors.Ink)
                                )
                                Text("Broke before in the last year?", style = MaterialTheme.typography.bodyMedium, color = BillSafeColors.Ink)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(BillSafeRadius.Control))
                                    .background(verdictBg)
                                    .border(1.dp, verdictBorder, RoundedCornerShape(BillSafeRadius.Control))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    "${repairResult.verdict.label} — ${repairResult.headline}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = verdictColor
                                )
                                Spacer(Modifier.height(4.dp))
                                repairResult.reasons.forEach { r ->
                                    Text("• $r", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.Ink)
                                }
                            }
                        }
                    }
                }
            }

            // 8. Brand support link (if matched)
            if (matchingGuide != null) {
                item(key = "brand_guide") {
                    SectionCard(
                        modifier = Modifier.clickable { onOpenGuide(matchingGuide.slug) },
                        contentPadding = 16.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = BillSafeColors.Ink)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${matchingGuide.brand} support contacts", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                                Text("Phone, email and warranty tips", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                            }
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = BillSafeColors.InkMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineStep(
    title: String,
    subtitle: String,
    filled: Boolean,
    dotColor: Color,
    showLine: Boolean
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(24.dp)) {
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(if (filled) dotColor else Color.White, CircleShape)
                    .border(2.dp, dotColor, CircleShape)
            )
            if (showLine) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(34.dp)
                        .background(BillSafeColors.LineSoft)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.padding(bottom = if (showLine) 12.dp else 0.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = BillSafeColors.InkMuted
            )
        }
    }
}

@Composable
private fun DetailLine(
    label: String,
    value: String,
    confirmed: Boolean,
    isAmount: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = if (isAmount && confirmed) {
                    MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum")
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                color = if (confirmed) BillSafeColors.Ink else BillSafeColors.InkMuted
            )
        }
        if (confirmed) {
            PillBadge(
                text = "Saved",
                background = BillSafeColors.EmeraldSoft,
                border = BillSafeColors.EmeraldBorder,
                contentColor = BillSafeColors.Emerald,
                icon = Icons.Rounded.CheckCircle
            )
        } else {
            PillBadge(
                text = "Not added",
                background = BillSafeColors.UnknownSoft,
                border = BillSafeColors.UnknownBorder,
                contentColor = BillSafeColors.UnknownText
            )
        }
    }
    HorizontalDivider(color = BillSafeColors.LineSoft)
}
