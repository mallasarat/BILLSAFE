package `in`.billsafe.app.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.billsafe.app.R
import `in`.billsafe.app.core.AssetRecord
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.LifecycleKind
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.core.WarrantyStatus
import `in`.billsafe.app.core.WarrantySummary
import `in`.billsafe.app.notifications.DeadlineReminderWorker
import `in`.billsafe.app.notifications.DeadlineGuardLogic
import `in`.billsafe.app.ui.components.BillSafeMark
import `in`.billsafe.app.ui.components.BillThumbnail
import `in`.billsafe.app.ui.components.CategoryIconTile
import `in`.billsafe.app.ui.components.EditorialBarcodeStrip
import `in`.billsafe.app.ui.components.EditorialDarkBanner
import `in`.billsafe.app.ui.components.EditorialEyebrow
import `in`.billsafe.app.ui.components.EditorialMetric
import `in`.billsafe.app.ui.components.EditorialMetricStrip
import `in`.billsafe.app.ui.components.EditorialSectionRule
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.components.SwissSectionHeader
import `in`.billsafe.app.ui.components.WarrantyBadge
import `in`.billsafe.app.ui.components.rememberTodayIso
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.BillSafeRadius
import `in`.billsafe.app.ui.theme.BillSafeSpacing
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp

/**
 * Calm, proof-first Home screen.
 * Answers one question: "What needs my attention, and where is my proof?"
 *
 * - New users see ONE clear action: Add your first bill.
 * - Returning users see: Most urgent item -> Coming up -> Recent bills.
 */
@Composable
fun HomeScreen(
    state: VaultState,
    onAddClick: () -> Unit,
    onOpenVault: () -> Unit = {},
    onToggleLifecycle: (String) -> Unit,
    onSnoozeLifecycle: (String) -> Unit = {},
    onEnableNotifications: () -> Unit = {},
    onOpenAsset: (String) -> Unit,
    onShowProof: (String) -> Unit = onOpenAsset,
    onSomethingBroke: (String?) -> Unit = { id -> if (id != null) onOpenAsset(id) }
) {
    val context = LocalContext.current
    val today = rememberTodayIso(state.profile.timezone)
    val notificationsOff = remember(state.profile.localPushReminders) {
        !state.profile.localPushReminders || !DeadlineReminderWorker.areNotificationsEnabled(context)
    }

    val summaries = remember(state.assets, today) {
        state.assets.map { asset ->
            val cutoff = DateUtilsIst.extendedWarrantyCutoffDays(asset.category, asset.brand, asset.warrantyMonths)
            asset to DateUtilsIst.getWarrantySummary(
                purchaseDate = asset.purchaseDate,
                warrantyExpiresOn = asset.warrantyExpiresOn,
                todayIso = today,
                extendedCutoffDays = cutoff
            )
        }
    }
    val openReminders = remember(state.lifecycles, today) {
        DeadlineGuardLogic.sortComingUp(state.lifecycles, today)
    }
    val recentAssets = remember(summaries) {
        summaries.sortedByDescending { it.first.createdAtIso }.take(4)
    }

    // Pick the single most urgent item using real data (zero fake items).
    val featuredPair: Pair<AssetRecord, WarrantySummary>? = remember(summaries, openReminders) {
        val urgentReminderAsset = openReminders.firstOrNull()?.assetId?.let { id ->
            summaries.firstOrNull { it.first.id == id }
        }
        val expiringSoonest = summaries
            .filter { it.second.status == WarrantyStatus.EXPIRING_SOON || it.second.status == WarrantyStatus.EXPIRED }
            .minByOrNull { it.second.daysRemaining ?: Long.MAX_VALUE }
        val needsDetails = summaries.firstOrNull { it.second.status == WarrantyStatus.UNKNOWN }
        urgentReminderAsset ?: expiringSoonest ?: needsDetails ?: recentAssets.firstOrNull()
    }

    val attachmentsByAsset = remember(state.attachments) {
        state.attachments.groupBy { it.assetId }
    }

    // Empty / New-user state: Flagship Japanese-Swiss Editorial Welcome
    if (state.assets.isEmpty()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(BillSafeColors.Canvas)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = BillSafeSpacing.md,
                end = BillSafeSpacing.md,
                top = BillSafeSpacing.md,
                bottom = 108.dp
            ),
            verticalArrangement = Arrangement.spacedBy(BillSafeSpacing.md)
        ) {
            item(key = "welcome_hero") {
                EditorialDarkBanner(contentPadding = 24.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BillSafeMark(size = 44.dp)
                        EditorialEyebrow(
                            text = "Offline · India",
                            color = BillSafeColors.MutedOnDark,
                            dotColor = BillSafeColors.Vermilion
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = buildAnnotatedString {
                            append("Every bill ready\nwhen something ")
                            withStyle(SpanStyle(color = BillSafeColors.Vermilion)) {
                                append("breaks.")
                            }
                        },
                        style = MaterialTheme.typography.headlineLarge,
                        color = BillSafeColors.InkOnDark,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Store invoices privately on this phone, verify warranty dates in seconds, and show clean proof even in airplane mode.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BillSafeColors.MutedOnDark
                    )
                    Spacer(Modifier.height(22.dp))
                    PopButton(
                        onClick = onAddClick,
                        containerColor = BillSafeColors.Vermilion,
                        contentColor = Color.White,
                        cornerRadius = BillSafeRadius.Control,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 15.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(BillSafeSpacing.sm))
                        Text(
                            text = stringResource(R.string.home_empty_cta),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "EN · हि · తె OCR",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = BillSafeColors.MutedOnDark
                        )
                        Text(
                            text = "NO ACCOUNT · ZERO ADS",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = BillSafeColors.MutedOnDark
                        )
                    }
                }
            }

            // Crisp 3-step Swiss workflow guide
            item(key = "workflow_steps") {
                SectionCard(contentPadding = 0.dp) {
                    EditorialEyebrow(
                        text = "How BillSafe works",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                    HorizontalDivider(color = BillSafeColors.Ink)
                    listOf(
                        Triple("01", "Capture the invoice", "Photo, PDF, or share straight from Gmail & shopping apps."),
                        Triple("02", "Confirm only the facts", "Missing warranty dates stay unknown — never guessed."),
                        Triple("03", "Show proof in two taps", "Zoom at the counter or share a redacted PDF offline.")
                    ).forEachIndexed { idx, (num, title, desc) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = num,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = BillSafeColors.SignalRed
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                                Spacer(Modifier.height(2.dp))
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                            }
                        }
                        if (idx < 2) {
                            HorizontalDivider(color = BillSafeColors.LineSoft)
                        }
                    }
                }
            }

            // Authentic receipt preview motif (clearly marked SAMPLE)
            item(key = "sample_motif") {
                SectionCard(contentPadding = 18.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorialEyebrow(text = "Sample proof card")
                        Box(
                            modifier = Modifier
                                .background(BillSafeColors.SignalRedSoft, RoundedCornerShape(3.dp))
                                .border(1.dp, BillSafeColors.SignalRedBorder, RoundedCornerShape(3.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "DAY 300 ALERT",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = BillSafeColors.SignalRed
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = BillSafeColors.LineSoft)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Flags extended warranty cutoffs 65 days early — before standard 1-year cover runs out.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BillSafeColors.InkMuted
                    )
                    Spacer(Modifier.height(14.dp))
                    EditorialBarcodeStrip(height = 24.dp)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "PRIVATE DEVICE STORAGE",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            color = BillSafeColors.InkMuted
                        )
                        Text(
                            text = "16 BRAND GUIDES",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            color = BillSafeColors.InkMuted
                        )
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(
            start = BillSafeSpacing.md,
            end = BillSafeSpacing.md,
            top = BillSafeSpacing.md,
            bottom = 104.dp
        ),
        verticalArrangement = Arrangement.spacedBy(BillSafeSpacing.lg)
    ) {
        // 1. Most urgent item (with 1-tap Show proof + Something broke?)
        featuredPair?.let { (asset, ws) ->
            item(key = "urgent_hero") {
                val firstAtt = attachmentsByAsset[asset.id]?.firstOrNull()
                val eyebrow = when {
                    ws.status == WarrantyStatus.EXPIRED -> "Attention needed"
                    ws.status == WarrantyStatus.EXPIRING_SOON -> "Most urgent"
                    ws.status == WarrantyStatus.UNKNOWN -> "Needs details"
                    openReminders.any { it.assetId == asset.id } -> "Coming up next"
                    else -> "Your latest bill"
                }
                val badgeLabel = when (ws.status) {
                    WarrantyStatus.COVERED -> "Active"
                    WarrantyStatus.EXPIRING_SOON -> "Ending soon"
                    WarrantyStatus.EXPIRED -> "Ended"
                    WarrantyStatus.UNKNOWN -> "Needs details"
                }
                val detailLine = when (ws.status) {
                    WarrantyStatus.EXPIRING_SOON -> when (val d = ws.daysRemaining) {
                        0L -> stringResource(R.string.home_warranty_ends_today)
                        1L -> stringResource(R.string.home_warranty_ends_tomorrow)
                        null -> asset.warrantyExpiresOn?.let {
                            stringResource(R.string.home_warranty_ends, DateUtilsIst.formatDisplayDate(it))
                        } ?: "Ending soon"
                        else -> stringResource(R.string.home_warranty_ends_in, d)
                    }
                    WarrantyStatus.COVERED -> asset.warrantyExpiresOn?.let {
                        stringResource(R.string.home_warranty_ends, DateUtilsIst.formatDisplayDate(it))
                    } ?: "Warranty active"
                    WarrantyStatus.EXPIRED -> asset.warrantyExpiresOn?.let {
                        "Warranty ended ${DateUtilsIst.formatDisplayDate(it)}"
                    } ?: "Warranty ended"
                    WarrantyStatus.UNKNOWN -> "We don't have the warranty date yet."
                }

                androidx.compose.material3.Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(BillSafeRadius.Card),
                    colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = BillSafeColors.Dark),
                    border = androidx.compose.foundation.BorderStroke(1.dp, BillSafeColors.Dark),
                    elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(
                                            if (ws.status == WarrantyStatus.EXPIRED || ws.status == WarrantyStatus.EXPIRING_SOON)
                                                BillSafeColors.Vermilion
                                            else BillSafeColors.MutedOnDark,
                                            androidx.compose.foundation.shape.CircleShape
                                        )
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = eyebrow.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BillSafeColors.MutedOnDark
                                )
                            }
                            WarrantyBadge(status = ws.status, label = badgeLabel)
                        }
                        Spacer(Modifier.height(BillSafeSpacing.md))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenAsset(asset.id) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BillThumbnail(
                                localPath = firstAtt?.localPath,
                                mimeType = firstAtt?.mimeType,
                                size = 56.dp
                            )
                            Spacer(Modifier.width(BillSafeSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = asset.name,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = BillSafeColors.InkOnDark,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = detailLine,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BillSafeColors.MutedOnDark
                                )
                            }
                        }
                        Spacer(Modifier.height(BillSafeSpacing.md))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(BillSafeSpacing.sm)
                        ) {
                            PopButton(
                                onClick = { onShowProof(asset.id) },
                                containerColor = BillSafeColors.Vermilion,
                                contentColor = Color.White,
                                cornerRadius = BillSafeRadius.Control,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.home_show_proof),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            PopButton(
                                onClick = { onSomethingBroke(asset.id) },
                                containerColor = BillSafeColors.DarkElevated,
                                contentColor = BillSafeColors.InkOnDark,
                                cornerRadius = BillSafeRadius.Control,
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, BillSafeColors.DarkBorder, RoundedCornerShape(BillSafeRadius.Control))
                            ) {
                                Text(
                                    text = stringResource(R.string.something_broke),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = BillSafeColors.InkOnDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 1b. Inline 3-column Swiss summary metrics
        item(key = "home_metrics") {
            val activeCount = summaries.count {
                it.second.status == WarrantyStatus.COVERED || it.second.status == WarrantyStatus.EXPIRING_SOON
            }
            val expiredCount = summaries.count { it.second.status == WarrantyStatus.EXPIRED }
            EditorialMetricStrip(
                metrics = listOf(
                    EditorialMetric("Total", "${state.assets.size}"),
                    EditorialMetric("Active", "$activeCount"),
                    EditorialMetric(
                        "Ended",
                        "$expiredCount",
                        valueColor = if (expiredCount > 0) BillSafeColors.SignalRed else BillSafeColors.Ink
                    )
                )
            )
        }

        // 2. Coming up (urgency-sorted reminders with ≥48dp Done & Snooze)
        item(key = "coming_up") {
            Column(modifier = Modifier.fillMaxWidth()) {
                SwissSectionHeader(
                    title = stringResource(R.string.home_section_coming_up),
                    trailing = if (openReminders.isNotEmpty()) "${openReminders.size}" else null,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(BillSafeSpacing.sm))

                if (notificationsOff && openReminders.isNotEmpty()) {
                    NotificationOffBanner(
                        turnOnInApp = !state.profile.localPushReminders,
                        onEnable = {
                            if (!DeadlineReminderWorker.areNotificationsEnabled(context)) {
                                runCatching {
                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                    context.startActivity(intent)
                                }.onFailure { onEnableNotifications() }
                            } else {
                                onEnableNotifications()
                            }
                        }
                    )
                    Spacer(Modifier.height(BillSafeSpacing.sm))
                }

                if (openReminders.isEmpty()) {
                    SectionCard(
                        cornerRadius = BillSafeRadius.Card,
                        contentPadding = 16.dp
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = BillSafeColors.Emerald,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(BillSafeSpacing.sm))
                            Text(
                                text = "Nothing due right now.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = BillSafeColors.Ink
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(BillSafeRadius.Card))
                            .background(BillSafeColors.Surface)
                            .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(BillSafeRadius.Card))
                    ) {
                        openReminders.take(5).forEachIndexed { idx, lc ->
                            val daysLeft = DateUtilsIst.diffDays(today, lc.dueDate)
                            val overdue = daysLeft < 0
                            val soon = daysLeft <= 14
                            val railColor = when {
                                overdue -> BillSafeColors.SignalRed
                                soon -> BillSafeColors.WarningText
                                else -> BillSafeColors.Emerald
                            }
                            val friendlyTitle = friendlyReminderTitle(lc.title, lc.kind)
                            val countdown = when {
                                overdue -> "Overdue by ${-daysLeft} days"
                                daysLeft == 0L -> "Due today"
                                daysLeft == 1L -> "Due tomorrow"
                                else -> "In $daysLeft days"
                            }
                            val kindLabel = when (lc.kind) {
                                LifecycleKind.RETURN_WINDOW -> "Return"
                                LifecycleKind.WARRANTY -> "Warranty"
                                LifecycleKind.COMPLAINT_REPLY -> "Reply due"
                                LifecycleKind.EXTENDED_WARRANTY_CUTOFF -> "Extra cover check"
                                LifecycleKind.INSURANCE -> "Insurance"
                                LifecycleKind.CONSUMABLE -> "Replacement"
                                LifecycleKind.MAINTENANCE -> "Check-up"
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { lc.assetId?.let(onOpenAsset) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .fillMaxHeight()
                                            .background(railColor)
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = BillSafeSpacing.md, vertical = 12.dp)
                                    ) {
                                        Text(
                                            text = friendlyTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = BillSafeColors.Ink,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        val metaLine = if (lc.kind == LifecycleKind.EXTENDED_WARRANTY_CUTOFF) {
                                            "$countdown · ${DateUtilsIst.formatDisplayDate(lc.dueDate)}"
                                        } else {
                                            "$countdown · $kindLabel · ${DateUtilsIst.formatDisplayDate(lc.dueDate)}"
                                        }
                                        Text(
                                            text = metaLine,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                            color = railColor
                                        )
                                        if (!lc.snoozedUntilDate.isNullOrBlank() && lc.snoozedUntilDate > today) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = "Snoozed until ${DateUtilsIst.formatDisplayDate(lc.snoozedUntilDate)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = BillSafeColors.WarningText
                                            )
                                        }
                                    }
                                    // Strict 48x48dp Snooze & Done targets
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .clickable(
                                                onClickLabel = "Snooze $friendlyTitle for 1 day",
                                                onClick = { onSnoozeLifecycle(lc.id) }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Schedule,
                                            contentDescription = "Snooze $friendlyTitle for 1 day",
                                            tint = BillSafeColors.InkMuted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .clickable(
                                                onClickLabel = "Mark $friendlyTitle done",
                                                onClick = { onToggleLifecycle(lc.id) }
                                            )
                                            .padding(end = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Mark $friendlyTitle done",
                                            tint = BillSafeColors.Emerald,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                            if (idx < minOf(openReminders.lastIndex, 4)) {
                                HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)
                            }
                        }
                    }
                }
            }
        }

        // 3. Recent bills (with real thumbnails & Space Grotesk amounts)
        item(key = "recent_bills") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.home_section_recent),
                        style = MaterialTheme.typography.titleLarge,
                        color = BillSafeColors.Ink,
                        modifier = Modifier.semantics { heading() }
                    )
                    TextButton(
                        onClick = onOpenVault,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.home_see_all),
                            style = MaterialTheme.typography.labelLarge,
                            color = BillSafeColors.Ink
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = BillSafeColors.Ink,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.height(BillSafeSpacing.xs))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(BillSafeRadius.Card))
                        .background(BillSafeColors.Surface)
                        .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(BillSafeRadius.Card))
                ) {
                    recentAssets.forEachIndexed { idx, (asset, ws) ->
                        val firstAtt = attachmentsByAsset[asset.id]?.firstOrNull()
                        val badgeLabel = when (ws.status) {
                            WarrantyStatus.COVERED -> "Active"
                            WarrantyStatus.EXPIRING_SOON -> "Ending soon"
                            WarrantyStatus.EXPIRED -> "Ended"
                            WarrantyStatus.UNKNOWN -> "Needs details"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenAsset(asset.id) }
                                .padding(horizontal = BillSafeSpacing.md, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (firstAtt?.localPath != null && firstAtt.mimeType.startsWith("image/")) {
                                BillThumbnail(
                                    localPath = firstAtt.localPath,
                                    mimeType = firstAtt.mimeType,
                                    size = 46.dp
                                )
                            } else {
                                CategoryIconTile(category = asset.category, size = 46.dp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = asset.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = BillSafeColors.Ink,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (asset.amountPaise > 0L) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = MoneyFormat.formatInrFromPaise(asset.amountPaise),
                                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                            color = BillSafeColors.Ink
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    WarrantyBadge(status = ws.status, label = badgeLabel)
                                    Text(
                                        text = asset.warrantyExpiresOn?.let {
                                            "Ends ${DateUtilsIst.formatDisplayDate(it)}"
                                        } ?: "No date yet",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = BillSafeColors.InkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (idx < recentAssets.lastIndex) {
                            HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationOffBanner(
    turnOnInApp: Boolean,
    onEnable: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BillSafeRadius.Control))
            .background(BillSafeColors.WarningRow)
            .border(1.dp, BillSafeColors.WarningBorder, RoundedCornerShape(BillSafeRadius.Control))
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.NotificationsOff,
            contentDescription = null,
            tint = BillSafeColors.WarningText,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(BillSafeSpacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Reminders are paused",
                style = MaterialTheme.typography.titleSmall,
                color = BillSafeColors.WarningText
            )
            Text(
                text = if (turnOnInApp) {
                    "Turn on alerts so you hear before cover ends."
                } else {
                    "Allow notifications to get return and warranty reminders."
                },
                style = MaterialTheme.typography.bodySmall,
                color = BillSafeColors.Ink
            )
        }
        TextButton(
            onClick = onEnable,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
        ) {
            Text(
                text = "Turn on",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = BillSafeColors.WarningText
            )
        }
    }
}

/** Replaces internal jargon like "(300d) cutoff" with everyday words without altering stored data. */
private fun friendlyReminderTitle(rawTitle: String, kind: LifecycleKind): String {
    if (kind == LifecycleKind.EXTENDED_WARRANTY_CUTOFF) {
        return rawTitle
            .replace("Extended warranty cutoff (300d) — ", "Check extra cover for ")
            .replace("Extended warranty cutoff — ", "Check extra cover for ")
    }
    return rawTitle
}
