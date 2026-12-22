package `in`.billsafe.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.core.WarrantyStatus
import `in`.billsafe.app.ui.components.AnimatedLifespanBar
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.SwissRule
import `in`.billsafe.app.ui.components.SwissSectionHeader
import `in`.billsafe.app.ui.theme.BillSafeColors

/**
 * Minimalist Swiss Dashboard — open alabaster canvas, crisp typographic hierarchy,
 * whisper-thin hairlines, zero card soup. Only the single primary "Add Bill" action
 * uses a filled rectangle.
 */
@Composable
fun HomeScreen(
    state: VaultState,
    onAddClick: () -> Unit,
    onOpenVault: () -> Unit = {},
    onToggleLifecycle: (String) -> Unit,
    onOpenAsset: (String) -> Unit,
    onOpenGstinTool: () -> Unit,
    onOpenLifespanTool: () -> Unit,
    onOpenComplaintTool: () -> Unit,
    onOpenGuides: () -> Unit
) {
    val today = remember { DateUtilsIst.todayIso() }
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
    val activePairs = remember(summaries) {
        summaries.filter { (_, ws) ->
            ws.status == WarrantyStatus.COVERED || ws.status == WarrantyStatus.EXPIRING_SOON
        }
    }
    val protectedPaise = remember(activePairs) { activePairs.sumOf { it.first.amountPaise } }
    val activeCount = activePairs.size
    val endingSoonCount = remember(summaries) {
        summaries.count { (_, ws) -> ws.status == WarrantyStatus.EXPIRING_SOON }
    }
    val recentAssets = remember(summaries) {
        summaries.sortedByDescending { it.first.createdAtIso }.take(3)
    }
    val openReminders = remember(state.lifecycles) {
        state.lifecycles.filter { it.doneAtIso == null }.sortedBy { it.dueDate }.take(3)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BillSafeColors.Canvas)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp)
    ) {
        // HERO SUMMARY: Pure Swiss typography directly on canvas (no card box)
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PROTECTED UNDER WARRANTY",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.sp,
                        color = BillSafeColors.InkMuted
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(
                                    if (endingSoonCount > 0) BillSafeColors.SignalRed else BillSafeColors.Emerald,
                                    CircleShape
                                )
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (endingSoonCount > 0) "$endingSoonCount ENDING SOON" else "$activeCount ACTIVE",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.7.sp,
                            color = if (endingSoonCount > 0) BillSafeColors.SignalRed else BillSafeColors.EmeraldDeep
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = MoneyFormat.formatInrFromPaise(protectedPaise),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 42.sp,
                        lineHeight = 44.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-1.8).sp
                    ),
                    color = BillSafeColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(6.dp))

                val summaryLine = if (state.assets.isEmpty()) {
                    "Add your first bill to start tracking warranties."
                } else {
                    val b = if (state.assets.size == 1) "bill" else "bills"
                    "${state.assets.size} saved $b · backed up to cloud"
                }
                Text(
                    text = summaryLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )

                Spacer(Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    PopButton(
                        onClick = onAddClick,
                        containerColor = BillSafeColors.Ink,
                        contentColor = Color.White,
                        cornerRadius = 3.dp,
                        contentPadding = PaddingValues(vertical = 11.dp, horizontal = 18.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Add Bill",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clickable(onClick = onOpenVault)
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "All Bills",
                            style = MaterialTheme.typography.titleSmall,
                            color = BillSafeColors.Ink
                        )
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = BillSafeColors.InkMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))
                SwissRule(color = BillSafeColors.LineSoft, thickness = 1.dp)
            }
        }

        // 01 WARRANTIES — clean hairline-separated list rows directly on canvas
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SwissSectionHeader(
                        index = "01",
                        title = "Warranties",
                        modifier = Modifier.weight(1f)
                    )
                    if (state.assets.size > 3) {
                        Text(
                            text = "ALL ${state.assets.size} →",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.7.sp,
                            color = BillSafeColors.Ink,
                            modifier = Modifier.clickable(onClick = onOpenVault)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                if (recentAssets.isEmpty()) {
                    HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onAddClick)
                            .padding(vertical = 18.dp)
                    ) {
                        Text(
                            "No bills saved yet",
                            style = MaterialTheme.typography.titleSmall,
                            color = BillSafeColors.Ink
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "Tap Add Bill to scan a receipt or upload a photo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BillSafeColors.InkMuted
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)
                } else {
                    HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)
                    recentAssets.forEach { (asset, ws) ->
                        val progressPct = remember(asset.purchaseDate, asset.warrantyExpiresOn, today) {
                            val start = asset.purchaseDate
                            val end = asset.warrantyExpiresOn
                            if (start != null && end != null) {
                                val total = DateUtilsIst.diffDays(start, end).coerceAtLeast(1)
                                val used = DateUtilsIst.diffDays(start, today).coerceIn(0, total)
                                ((used * 100) / total).toInt()
                            } else 0
                        }
                        val statusColor = when (ws.status) {
                            WarrantyStatus.EXPIRING_SOON -> BillSafeColors.SignalRed
                            WarrantyStatus.EXPIRED -> BillSafeColors.InkSubtle
                            else -> BillSafeColors.EmeraldDeep
                        }
                        val barColor = when (ws.status) {
                            WarrantyStatus.EXPIRING_SOON -> BillSafeColors.SignalRed
                            WarrantyStatus.EXPIRED -> BillSafeColors.InkSubtle
                            else -> BillSafeColors.Emerald
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenAsset(asset.id) }
                                .padding(vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = asset.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = BillSafeColors.Ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = listOfNotNull(
                                            asset.brand,
                                            asset.warrantyExpiresOn?.let {
                                                "Until ${DateUtilsIst.formatDisplayDate(it)}"
                                            }
                                        ).joinToString(" · ").ifBlank { "Saved bill" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BillSafeColors.InkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = MoneyFormat.formatInrFromPaise(asset.amountPaise),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = BillSafeColors.Ink
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AnimatedLifespanBar(
                                    percent = progressPct,
                                    height = 3.dp,
                                    trackColor = BillSafeColors.LineSoft,
                                    fillColor = barColor,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = ws.label.uppercase(),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.5.sp,
                                    color = statusColor
                                )
                            }
                        }
                        HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)
                    }
                }
            }
        }

        // 02 UPCOMING — open hairline timetable rows directly on canvas
        if (openReminders.isNotEmpty()) {
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SwissSectionHeader(
                        index = "02",
                        title = "Upcoming",
                        trailing = "${openReminders.size} pending"
                    )
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)

                    openReminders.forEach { lc ->
                        val daysLeft = DateUtilsIst.diffDays(today, lc.dueDate)
                        val isUrgent = daysLeft <= 30
                        val countdown = when {
                            daysLeft < 0 -> "${-daysLeft}d ago"
                            daysLeft == 0L -> "today"
                            daysLeft == 1L -> "1d left"
                            else -> "in ${daysLeft}d"
                        }
                        val readableTitle = when {
                            lc.title.startsWith("Extended warranty cutoff", ignoreCase = true) -> {
                                val part = lc.title.substringAfter("—", "").trim()
                                if (part.isNotEmpty()) "Extended warranty · $part" else lc.title
                            }
                            else -> lc.title
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { lc.assetId?.let(onOpenAsset) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clickable { onToggleLifecycle(lc.id) },
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Icon(
                                    imageVector = if (lc.doneAtIso != null) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = "Mark done",
                                    tint = if (isUrgent) BillSafeColors.SignalRed else BillSafeColors.InkSubtle,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = readableTitle,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = BillSafeColors.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = DateUtilsIst.formatDisplayDate(lc.dueDate),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BillSafeColors.InkMuted
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = countdown.uppercase(),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.5.sp,
                                color = if (isUrgent) BillSafeColors.SignalRed else BillSafeColors.InkMuted
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = BillSafeColors.InkSubtle,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)
                    }
                }
            }
        }

        // 03 TOOLS — quiet 2-column hairline index (zero boxes, zero loud colors)
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                SwissSectionHeader(index = "03", title = "Tools")
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    MinimalToolRow(
                        title = "Repair Check",
                        icon = Icons.Rounded.Build,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenLifespanTool
                    )
                    MinimalToolRow(
                        title = "Claim Letter",
                        icon = Icons.Rounded.Description,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenComplaintTool
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    MinimalToolRow(
                        title = "Brand Support",
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenGuides
                    )
                    MinimalToolRow(
                        title = "Verify GSTIN",
                        icon = Icons.Rounded.VerifiedUser,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenGstinTool
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)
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
            .clickable(onClick = onClick)
            .padding(vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BillSafeColors.InkMuted,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(9.dp))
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
            modifier = Modifier.size(15.dp)
        )
    }
}
