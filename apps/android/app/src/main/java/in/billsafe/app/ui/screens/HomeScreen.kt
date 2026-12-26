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
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.R
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.core.WarrantyStatus
import `in`.billsafe.app.notifications.DeadlineGuardLogic
import `in`.billsafe.app.notifications.DeadlineReminderWorker
import java.time.LocalDate
import java.time.ZoneId
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.components.SignalHeaderCard
import `in`.billsafe.app.ui.components.SwissSectionHeader
import `in`.billsafe.app.ui.components.WarrantyBadge
import `in`.billsafe.app.ui.theme.BillSafeColors

/**
 * Direction A — Light 60-30-10 Home Screen.
 * Answers "What needs attention" first with one primary action: Add bill.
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
    onOpenGstinTool: () -> Unit,
    onOpenLifespanTool: () -> Unit,
    onOpenComplaintTool: () -> Unit,
    onOpenGuides: () -> Unit,
    onOpenAnalyzer: () -> Unit = {}
) {
    val context = LocalContext.current
    val today = remember { LocalDate.now(ZoneId.systemDefault()).toString() }
    val notificationsOff = remember(state.profile.localPushReminders) {
        !state.profile.localPushReminders || !DeadlineReminderWorker.areNotificationsEnabled(context)
    }
    val summaries = remember(state.assets, today) {
        state.assets.map { asset ->
            val cutoff = DateUtilsIst.extendedWarrantyCutoffDays(asset.category, asset.brand, asset.warrantyMonths)
            asset to DateUtilsIst.getWarrantySummary(
                asset.purchaseDate,
                asset.warrantyExpiresOn,
                today,
                extendedCutoffDays = cutoff
            )
        }
    }
    val activeCount = remember(summaries) {
        summaries.count { (_, ws) ->
            ws.status == WarrantyStatus.COVERED || ws.status == WarrantyStatus.EXPIRING_SOON
        }
    }
    val recentAssets = remember(summaries) {
        summaries.sortedByDescending { it.first.createdAtIso }.take(4)
    }
    val openReminders = remember(state.lifecycles, today) {
        DeadlineGuardLogic.sortComingUp(state.lifecycles, today)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Light Glass summary anchor card (dark #233029 ink on translucent white)
        item {
            SignalHeaderCard(
                cornerRadius = 16.dp,
                contentPadding = 20.dp
            ) {
                Text(
                    text = "${DateUtilsIst.formatDisplayDate(today)} · ${stringResource(R.string.home_household_file)}".uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = BillSafeColors.InkMuted
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.home_attention_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = BillSafeColors.Ink
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${openReminders.size} upcoming · $activeCount active · ${state.assets.size} on file",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = BillSafeColors.InkMuted
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PopButton(
                        onClick = onAddClick,
                        containerColor = BillSafeColors.Primary,
                        contentColor = BillSafeColors.Ink,
                        cornerRadius = 10.dp,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = BillSafeColors.Ink,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.home_add_bill),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = BillSafeColors.Ink
                        )
                    }

                    PopButton(
                        onClick = onOpenVault,
                        containerColor = BillSafeColors.Secondary,
                        contentColor = BillSafeColors.Ink,
                        cornerRadius = 10.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.home_all_bills),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = BillSafeColors.Ink
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = BillSafeColors.Ink,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Faulty product? Check safety & warranty before paying for repair →",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = BillSafeColors.Emerald,
                    modifier = Modifier
                        .clickable(onClick = onOpenAnalyzer)
                        .padding(vertical = 4.dp)
                )
            }
        }

        // Empty State
        if (state.assets.isEmpty()) {
            item {
                SectionCard(contentPadding = 20.dp) {
                    Text(
                        text = stringResource(R.string.home_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = BillSafeColors.Ink
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.home_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = BillSafeColors.InkMuted
                    )
                }
            }
        } else {
            // 01 COMING UP — unified urgency-sorted list (returns, warranties, complaint replies)
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SwissSectionHeader(
                        index = "01",
                        title = "Coming up",
                        trailing = "${openReminders.size}"
                    )
                    Spacer(Modifier.height(6.dp))

                    if (notificationsOff) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .background(BillSafeColors.WarningRow, RoundedCornerShape(12.dp))
                                .border(1.dp, BillSafeColors.WarningBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                tint = BillSafeColors.WarningText,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Deadline alerts are turned off",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = BillSafeColors.WarningText
                                )
                                Text(
                                    text = if (!state.profile.localPushReminders) {
                                        "Turn on Smart Alerts in Settings to get return, warranty, and complaint reply reminders."
                                    } else {
                                        "Allow notifications so BillSafe can remind you before return or warranty dates pass."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BillSafeColors.Ink
                                )
                            }
                            TextButton(
                                onClick = {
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
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("Enable", fontWeight = FontWeight.Bold, color = BillSafeColors.WarningText)
                            }
                        }
                    }

                    if (openReminders.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(BillSafeColors.ListSurface, RoundedCornerShape(14.dp))
                                .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = BillSafeColors.Emerald,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Nothing due right now.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = BillSafeColors.Emerald
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(BillSafeColors.ListSurface, RoundedCornerShape(14.dp))
                                .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(14.dp))
                        ) {
                            openReminders.forEachIndexed { idx, lc ->
                                val daysLeft = DateUtilsIst.diffDays(today, lc.dueDate)
                                val overdue = daysLeft < 0
                                val soon = daysLeft <= 14
                                val barColor = when {
                                    overdue -> BillSafeColors.SignalRed
                                    soon -> BillSafeColors.WarningText
                                    else -> BillSafeColors.SignalMint
                                }
                                val pillBg = when {
                                    overdue -> BillSafeColors.SignalRedSoft
                                    soon -> BillSafeColors.WarningSoft
                                    else -> BillSafeColors.EmeraldSoft
                                }
                                val pillFg = when {
                                    overdue -> BillSafeColors.SignalRed
                                    soon -> BillSafeColors.WarningText
                                    else -> BillSafeColors.Emerald
                                }
                                val countdown = when {
                                    overdue -> "Overdue ${-daysLeft}d"
                                    daysLeft == 0L -> "Due today"
                                    daysLeft == 1L -> "In 1 day"
                                    else -> "In ${daysLeft} days"
                                }
                                val markDoneDesc = stringResource(R.string.home_mark_done)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { lc.assetId?.let(onOpenAsset) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(64.dp)
                                            .background(barColor)
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = lc.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = BillSafeColors.Ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .background(pillBg, RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = countdown,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = pillFg,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFeatureSettings = "tnum"
                                                    )
                                                )
                                            }
                                            Text(
                                                text = DeadlineGuardLogic.kindLabel(lc.kind).uppercase(),
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = BillSafeColors.InkMuted
                                            )
                                            Text(
                                                text = DateUtilsIst.formatDisplayDate(lc.dueDate),
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = BillSafeColors.InkMuted
                                            )
                                        }
                                        if (!lc.snoozedUntilDate.isNullOrBlank() && lc.snoozedUntilDate > today) {
                                            Text(
                                                text = "Snoozed until ${DateUtilsIst.formatDisplayDate(lc.snoozedUntilDate)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = BillSafeColors.WarningText
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 40.dp, minHeight = 48.dp)
                                            .semantics { contentDescription = "Snooze 1 day" }
                                            .clickable { onSnoozeLifecycle(lc.id) }
                                            .padding(horizontal = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Snooze,
                                            contentDescription = null,
                                            tint = BillSafeColors.InkSubtle,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 44.dp, minHeight = 48.dp)
                                            .semantics { contentDescription = markDoneDesc }
                                            .clickable { onToggleLifecycle(lc.id) }
                                            .padding(end = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = BillSafeColors.InkSubtle,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                if (idx < openReminders.lastIndex) {
                                    HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)
                                }
                            }
                        }
                    }
                }
            }

            // 02 RECENTLY FILED — tabular money & plain warranty end date
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SwissSectionHeader(
                            index = "02",
                            title = stringResource(R.string.home_section_recent),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${stringResource(R.string.home_all_bills)} (${state.assets.size})",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = BillSafeColors.SecondaryText,
                            modifier = Modifier
                                .clickable(onClick = onOpenVault)
                                .padding(vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(BillSafeColors.ListSurface, RoundedCornerShape(14.dp))
                            .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(14.dp))
                    ) {
                        recentAssets.forEachIndexed { idx, (asset, ws) ->
                            val badgeLabel = when (ws.status) {
                                WarrantyStatus.COVERED -> "Active"
                                WarrantyStatus.EXPIRING_SOON -> "Soon"
                                WarrantyStatus.EXPIRED -> "Ended"
                                WarrantyStatus.UNKNOWN -> "Check"
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenAsset(asset.id) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = asset.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = BillSafeColors.Ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = MoneyFormat.formatInrFromPaise(asset.amountPaise),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = BillSafeColors.Ink
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    WarrantyBadge(status = ws.status, label = badgeLabel)
                                    Text(
                                        text = asset.warrantyExpiresOn?.let {
                                            stringResource(
                                                R.string.home_warranty_ends,
                                                DateUtilsIst.formatDisplayDate(it)
                                            )
                                        } ?: "Date not set",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = BillSafeColors.InkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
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

        // 03 REFERENCE & TOOLS
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                SwissSectionHeader(index = "03", title = stringResource(R.string.home_section_tools))
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BillSafeColors.ListSurface, RoundedCornerShape(14.dp))
                        .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(14.dp))
                ) {
                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        MinimalToolRow(
                            title = "Repair Check",
                            icon = Icons.Rounded.Build,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenLifespanTool
                        )
                        Box(Modifier.width(1.dp).fillMaxHeight().background(BillSafeColors.LineSoft))
                        MinimalToolRow(
                            title = "Claim Letter",
                            icon = Icons.Rounded.Description,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenComplaintTool
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)
                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        MinimalToolRow(
                            title = "Brand Guides",
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenGuides
                        )
                        Box(Modifier.width(1.dp).fillMaxHeight().background(BillSafeColors.LineSoft))
                        MinimalToolRow(
                            title = "Verify GSTIN",
                            icon = Icons.Rounded.VerifiedUser,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenGstinTool
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalToolRow(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BillSafeColors.SecondaryText,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
            color = BillSafeColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = BillSafeColors.InkSubtle,
            modifier = Modifier.size(16.dp)
        )
    }
}
