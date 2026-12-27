package `in`.billsafe.app.ui.screens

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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.core.WarrantyStatus
import `in`.billsafe.app.ui.components.BillThumbnail
import `in`.billsafe.app.ui.components.CategoryIconTile
import `in`.billsafe.app.ui.components.EditorialEyebrow
import `in`.billsafe.app.ui.components.EditorialMetric
import `in`.billsafe.app.ui.components.EditorialMetricStrip
import `in`.billsafe.app.ui.components.EditorialSectionRule
import `in`.billsafe.app.ui.components.EmptyReceiptIllustration
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.components.WarrantyBadge
import `in`.billsafe.app.ui.components.rememberTodayIso
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.BillSafeRadius
import `in`.billsafe.app.ui.theme.BillSafeSpacing

private enum class VaultFilter(val label: String) {
    ALL("All"),
    COVERED("Active"),
    ENDING_SOON("Soon"),
    EXPIRED("Ended"),
    NEEDS_DATES("Missing")
}

private enum class VaultSort(val label: String) {
    NEWEST("Newest"),
    AMOUNT("Amount"),
    NAME("Name A–Z")
}

/**
 * Japanese-Swiss Editorial Vault screen:
 * summary metric strip, search + sort toggle, crisp status filter chips,
 * and structured bill cards with real thumbnails or CategoryIconTile fallbacks.
 */
@Composable
fun VaultScreen(
    state: VaultState,
    onOpenAsset: (String) -> Unit,
    onShowProof: (String) -> Unit = onOpenAsset,
    onAddClick: () -> Unit = {}
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(VaultFilter.ALL) }
    var sort by remember { mutableStateOf(VaultSort.NEWEST) }
    val today = rememberTodayIso(state.profile.timezone)
    val attachmentsByAsset = remember(state.attachments) { state.attachments.groupBy { it.assetId } }

    val enriched = remember(state.assets, today) {
        state.assets
            .sortedByDescending { it.createdAtIso }
            .map { asset ->
                val cutoffDays = DateUtilsIst.extendedWarrantyCutoffDays(asset.category, asset.brand, asset.warrantyMonths)
                val ws = DateUtilsIst.getWarrantySummary(
                    purchaseDate = asset.purchaseDate,
                    warrantyExpiresOn = asset.warrantyExpiresOn,
                    todayIso = today,
                    extendedCutoffDays = cutoffDays
                )
                asset to ws
            }
    }

    val filtered = remember(enriched, query, filter, sort) {
        val q = query.trim().lowercase()
        val matches = enriched.filter { (asset, ws) ->
            val matchesFilter = when (filter) {
                VaultFilter.ALL -> true
                VaultFilter.COVERED -> ws.status == WarrantyStatus.COVERED
                VaultFilter.ENDING_SOON -> ws.status == WarrantyStatus.EXPIRING_SOON
                VaultFilter.EXPIRED -> ws.status == WarrantyStatus.EXPIRED
                VaultFilter.NEEDS_DATES -> ws.status == WarrantyStatus.UNKNOWN
            }
            if (!matchesFilter) return@filter false
            if (q.isEmpty()) true
            else listOfNotNull(asset.name, asset.brand, asset.sellerName, asset.invoiceNumber, asset.serialNumber)
                .any { it.lowercase().contains(q) }
        }
        when (sort) {
            VaultSort.NEWEST -> matches.sortedByDescending { it.first.purchaseDate ?: it.first.createdAtIso }
            VaultSort.AMOUNT -> matches.sortedByDescending { it.first.amountPaise }
            VaultSort.NAME -> matches.sortedBy { it.first.name.lowercase() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = BillSafeSpacing.md, vertical = BillSafeSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    EditorialEyebrow(text = "${enriched.size} archived")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Bill vault",
                        style = MaterialTheme.typography.headlineLarge,
                        color = BillSafeColors.Ink,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                if (enriched.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(BillSafeRadius.Control))
                            .background(BillSafeColors.Surface)
                            .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(BillSafeRadius.Control))
                            .clickable {
                                val all = VaultSort.entries
                                sort = all[(all.indexOf(sort) + 1) % all.size]
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = "Sort bills",
                            tint = BillSafeColors.Ink,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = sort.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = BillSafeColors.Ink
                        )
                    }
                }
            }

            if (enriched.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                val activeCount = enriched.count {
                    it.second.status == WarrantyStatus.COVERED || it.second.status == WarrantyStatus.EXPIRING_SOON
                }
                val expiredCount = enriched.count { it.second.status == WarrantyStatus.EXPIRED }
                EditorialMetricStrip(
                    metrics = listOf(
                        EditorialMetric("Total", "${enriched.size}"),
                        EditorialMetric("Active", "$activeCount"),
                        EditorialMetric(
                            "Ended",
                            "$expiredCount",
                            valueColor = if (expiredCount > 0) BillSafeColors.SignalRed else BillSafeColors.Ink
                        )
                    )
                )
            }

            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search item, brand, seller or serial…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = BillSafeColors.InkMuted) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = BillSafeColors.InkMuted)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(BillSafeRadius.Control),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = BillSafeColors.Surface,
                    unfocusedContainerColor = BillSafeColors.Surface,
                    focusedBorderColor = BillSafeColors.Ink,
                    unfocusedBorderColor = BillSafeColors.LineSoft,
                    cursorColor = BillSafeColors.Ink
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VaultFilter.entries.forEach { chip ->
                    val selected = filter == chip
                    FilterChip(
                        selected = selected,
                        onClick = { filter = chip },
                        label = {
                            Text(
                                text = if (chip == VaultFilter.ALL) "All (${enriched.size})" else chip.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        shape = RoundedCornerShape(BillSafeRadius.Control),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = BillSafeColors.Surface,
                            selectedContainerColor = BillSafeColors.Dark,
                            labelColor = BillSafeColors.InkMuted,
                            selectedLabelColor = Color.White
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = BillSafeColors.LineSoft,
                            selectedBorderColor = BillSafeColors.Dark
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    )
                }
            }
        }

        if (state.assets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = BillSafeSpacing.md, vertical = BillSafeSpacing.sm),
                contentAlignment = Alignment.TopCenter
            ) {
                SectionCard(contentPadding = 24.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        EmptyReceiptIllustration(size = 88.dp)
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Your vault is empty",
                            style = MaterialTheme.typography.headlineMedium,
                            color = BillSafeColors.Ink,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Save a receipt photo or invoice PDF to track warranties, serials, and service dates offline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = BillSafeColors.InkMuted,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(20.dp))
                        PopButton(
                            onClick = onAddClick,
                            containerColor = BillSafeColors.Vermilion,
                            contentColor = Color.White,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Add your first bill", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        }
                    }
                }
            }
        } else if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(BillSafeSpacing.md)
            ) {
                SectionCard(contentPadding = 20.dp) {
                    Text("No bills match", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Try clearing your search or choosing another filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BillSafeColors.InkMuted
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = BillSafeSpacing.md,
                    end = BillSafeSpacing.md,
                    top = 4.dp,
                    bottom = 104.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "vault_rule") {
                    EditorialSectionRule(
                        title = "${filter.label} bills",
                        trailing = "${filtered.size} shown"
                    )
                }
                items(filtered, key = { it.first.id }) { (asset, ws) ->
                    val firstAtt = attachmentsByAsset[asset.id]?.firstOrNull()
                    val badgeLabel = when (ws.status) {
                        WarrantyStatus.COVERED -> "Active"
                        WarrantyStatus.EXPIRING_SOON -> "Ending soon"
                        WarrantyStatus.EXPIRED -> "Ended"
                        WarrantyStatus.UNKNOWN -> "Needs details"
                    }
                    val dateText = when (ws.status) {
                        WarrantyStatus.EXPIRING_SOON -> ws.daysRemaining?.let { d ->
                            when (d) {
                                0L -> "Ends today"
                                1L -> "Ends tomorrow"
                                else -> "Ends in ${d}d"
                            }
                        } ?: asset.warrantyExpiresOn?.let { "Ends ${DateUtilsIst.formatDisplayDate(it)}" } ?: "Ending soon"
                        WarrantyStatus.COVERED -> asset.warrantyExpiresOn?.let { "Ends ${DateUtilsIst.formatDisplayDate(it)}" } ?: "Active"
                        WarrantyStatus.EXPIRED -> asset.warrantyExpiresOn?.let { "Ended ${DateUtilsIst.formatDisplayDate(it)}" } ?: "Ended"
                        WarrantyStatus.UNKNOWN -> "No end date"
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(BillSafeRadius.Card))
                            .background(BillSafeColors.Surface)
                            .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(BillSafeRadius.Card))
                            .clickable { onOpenAsset(asset.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (firstAtt?.localPath != null && firstAtt.mimeType.startsWith("image/")) {
                                BillThumbnail(
                                    localPath = firstAtt.localPath,
                                    mimeType = firstAtt.mimeType,
                                    size = 50.dp
                                )
                            } else {
                                CategoryIconTile(category = asset.category, size = 50.dp)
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
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = listOfNotNull(
                                        asset.brand,
                                        asset.sellerName,
                                        asset.purchaseDate?.let { DateUtilsIst.formatDisplayDate(it) }
                                    ).joinToString(" · ").ifBlank { "Saved bill" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BillSafeColors.InkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        HorizontalDivider(color = BillSafeColors.LineSoft)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(BillSafeColors.Canvas.copy(alpha = 0.4f))
                                .padding(start = 14.dp, end = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f).padding(vertical = 8.dp)
                            ) {
                                WarrantyBadge(status = ws.status, label = badgeLabel)
                                Text(
                                    text = dateText,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = BillSafeColors.InkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(BillSafeRadius.Control))
                                    .clickable { onShowProof(asset.id) }
                                    .padding(horizontal = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = BillSafeColors.Ink,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Proof",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = BillSafeColors.Ink
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
