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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.LifespanEngine
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.core.WarrantyStatus
import `in`.billsafe.app.ui.components.AnimatedLifespanBar
import `in`.billsafe.app.ui.components.SwissRule
import `in`.billsafe.app.ui.theme.BillSafeColors

private enum class VaultFilter(val label: String) {
    ALL("ALL"),
    COVERED("ACTIVE"),
    ENDING_SOON("SOON"),
    EXPIRED("ENDED")
}

@Composable
fun VaultScreen(
    state: VaultState,
    onOpenAsset: (String) -> Unit,
    onShowProof: (String) -> Unit = onOpenAsset
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(VaultFilter.ALL) }
    val today = remember { DateUtilsIst.todayIso() }

    val enriched = remember(state.assets, state.attachments, today) {
        state.assets.map { asset ->
            val cutoffDays = DateUtilsIst.extendedWarrantyCutoffDays(asset.category, asset.brand, asset.warrantyMonths)
            val ws = DateUtilsIst.getWarrantySummary(
                purchaseDate = asset.purchaseDate,
                warrantyExpiresOn = asset.warrantyExpiresOn,
                todayIso = today,
                extendedCutoffDays = cutoffDays
            )
            val health = LifespanEngine.calculateAssetHealth(asset.amountPaise, asset.purchaseDate, asset.expectedLifespanMonths, today)
            val hasAtt = state.attachments.any { it.assetId == asset.id }
            Triple(asset, Pair(ws, health), hasAtt)
        }
    }

    val filtered = remember(enriched, query, filter) {
        val q = query.trim().lowercase()
        enriched.filter { (asset, wsAndHealth, _) ->
            val ws = wsAndHealth.first
            val matchesFilter = when (filter) {
                VaultFilter.ALL -> true
                VaultFilter.COVERED -> ws.status == WarrantyStatus.COVERED
                VaultFilter.ENDING_SOON -> ws.status == WarrantyStatus.EXPIRING_SOON
                VaultFilter.EXPIRED -> ws.status == WarrantyStatus.EXPIRED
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
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "01",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = BillSafeColors.SignalRed
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "My Bills",
                        style = MaterialTheme.typography.headlineMedium,
                        color = BillSafeColors.Ink
                    )
                }
                Text(
                    text = "${enriched.size} SAVED",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.8.sp,
                    color = BillSafeColors.InkMuted
                )
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        "Search brand, store, or invoice…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BillSafeColors.InkSubtle
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = BillSafeColors.InkSubtle,
                        modifier = Modifier.size(18.dp)
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(3.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = BillSafeColors.Ink,
                    unfocusedBorderColor = BillSafeColors.LineSoft,
                    cursorColor = BillSafeColors.Ink
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Minimalist underline Swiss 4-column filter bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            VaultFilter.entries.forEach { chip ->
                val selected = filter == chip
                val label = if (chip == VaultFilter.ALL) "ALL (${enriched.size})" else chip.label
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { filter = chip },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = label,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        letterSpacing = 0.7.sp,
                        color = if (selected) BillSafeColors.Ink else BillSafeColors.InkSubtle,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(if (selected) BillSafeColors.Ink else Color.Transparent)
                    )
                }
            }
        }
        SwissRule(color = BillSafeColors.LineSoft, thickness = 1.dp)

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp)) {
                Text(
                    text = if (state.assets.isEmpty()) {
                        "No bills saved yet. Tap + below to scan or add your first bill."
                    } else {
                        "No matching bills found."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = BillSafeColors.InkMuted
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 92.dp)
            ) {
                itemsIndexed(filtered, key = { _, item -> item.first.id }) { idx, (asset, wsAndHealth, hasAtt) ->
                    val (ws, health) = wsAndHealth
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
                            .padding(vertical = 15.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = (idx + 1).toString().padStart(2, '0'),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = BillSafeColors.SignalRed,
                                modifier = Modifier.padding(top = 3.dp, end = 12.dp)
                            )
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
                                        asset.sellerName,
                                        asset.warrantyExpiresOn?.let { "Until ${DateUtilsIst.formatDisplayDate(it)}" }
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
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BillSafeColors.Ink
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 26.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AnimatedLifespanBar(
                                percent = health.lifespanUsedPercent,
                                height = 3.dp,
                                trackColor = BillSafeColors.LineSoft,
                                fillColor = barColor,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = ws.label.uppercase(),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.5.sp,
                                color = statusColor
                            )
                            if (hasAtt) {
                                Text(
                                    text = "· BILL",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.5.sp,
                                    color = BillSafeColors.InkSubtle
                                )
                            }
                            Text(
                                text = "SHOW PROOF →",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                                color = BillSafeColors.EmeraldDeep,
                                modifier = Modifier
                                    .clickable { onShowProof(asset.id) }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = BillSafeColors.LineSoft)
                }
            }
        }
    }
}
