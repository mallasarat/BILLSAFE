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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.core.WarrantyStatus
import `in`.billsafe.app.ui.components.BillThumbnail
import `in`.billsafe.app.ui.components.EmptyReceiptIllustration
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.components.WarrantyBadge
import `in`.billsafe.app.ui.components.softCardShadow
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

/**
 * Calm Vault screen: search, clear status filters, and 20dp white product cards
 * with real bill thumbnails and 48dp Show proof targets.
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
    val today = remember(state.profile.timezone) { DateUtilsIst.todayIso(state.profile.timezone) }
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

    val filtered = remember(enriched, query, filter) {
        val q = query.trim().lowercase()
        enriched.filter { (asset, ws) ->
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Vault",
                    style = MaterialTheme.typography.headlineLarge,
                    color = BillSafeColors.Ink,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "${enriched.size} saved",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = BillSafeColors.InkMuted
                )
            }
            Spacer(Modifier.height(BillSafeSpacing.md))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search item, brand or store") },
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
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = BillSafeColors.Ink,
                    unfocusedBorderColor = BillSafeColors.LineSoft,
                    cursorColor = BillSafeColors.Ink
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(BillSafeSpacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(BillSafeSpacing.sm)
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
                            containerColor = Color.White,
                            selectedContainerColor = BillSafeColors.Primary,
                            labelColor = BillSafeColors.InkMuted,
                            selectedLabelColor = Color.White
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = BillSafeColors.LineSoft,
                            selectedBorderColor = BillSafeColors.Ink
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    )
                }
            }
        }

        if (state.assets.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = BillSafeSpacing.lg, vertical = BillSafeSpacing.lg),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyReceiptIllustration(size = 96.dp)
                    Spacer(Modifier.height(BillSafeSpacing.md))
                    Text("No bills saved yet", style = MaterialTheme.typography.headlineMedium, color = BillSafeColors.Ink)
                    Spacer(Modifier.height(BillSafeSpacing.xs))
                    Text(
                        "Add a photo or PDF to keep your warranties ready.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BillSafeColors.InkMuted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(BillSafeSpacing.lg))
                    PopButton(onClick = onAddClick, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(BillSafeSpacing.sm))
                        Text("Add your first bill", style = MaterialTheme.typography.labelLarge)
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                                else -> "Ends in $d days"
                            }
                        } ?: asset.warrantyExpiresOn?.let { "Ends ${DateUtilsIst.formatDisplayDate(it)}" } ?: "Ending soon"
                        WarrantyStatus.COVERED -> asset.warrantyExpiresOn?.let { "Ends ${DateUtilsIst.formatDisplayDate(it)}" } ?: "Active"
                        WarrantyStatus.EXPIRED -> asset.warrantyExpiresOn?.let { "Ended ${DateUtilsIst.formatDisplayDate(it)}" } ?: "Ended"
                        WarrantyStatus.UNKNOWN -> "Warranty date not added"
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .softCardShadow(cornerRadius = BillSafeRadius.Card, elevation = 4.dp)
                            .clip(RoundedCornerShape(BillSafeRadius.Card))
                            .background(BillSafeColors.Surface)
                            .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(BillSafeRadius.Card))
                            .clickable { onOpenAsset(asset.id) }
                            .padding(BillSafeSpacing.md)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BillThumbnail(
                                localPath = firstAtt?.localPath,
                                mimeType = firstAtt?.mimeType,
                                size = 56.dp
                            )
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
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = listOfNotNull(asset.brand, asset.sellerName).joinToString(" · ").ifBlank { "Saved bill" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BillSafeColors.InkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                WarrantyBadge(status = ws.status, label = badgeLabel)
                                Text(
                                    text = dateText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = BillSafeColors.InkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(BillSafeRadius.Control))
                                    .clickable { onShowProof(asset.id) }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = BillSafeColors.Ink,
                                        modifier = Modifier.size(16.dp)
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
}
