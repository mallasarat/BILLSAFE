package `in`.billsafe.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import `in`.billsafe.app.core.BrandGuides
import `in`.billsafe.app.core.Cpa2019Engine
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.theme.BillSafeColors

/**
 * Single-screen "Something broke" flow:
 * Pick an item -> see warranty status, saved bill, brand contact (with source + last recorded date),
 * and a ready-to-copy complaint draft.
 */
@Composable
fun SomethingBrokeScreen(
    state: VaultState,
    initialAssetId: String? = null,
    onOpenAsset: (String) -> Unit,
    onOpenAnalyzer: (String?) -> Unit = {},
    onCopy: (label: String, text: String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var selectedId by remember(state.assets, initialAssetId) {
        mutableStateOf(
            initialAssetId?.takeIf { id -> state.assets.any { it.id == id } }
                ?: state.assets.firstOrNull()?.id
        )
    }
    var defectSummary by remember { mutableStateOf("") }
    var ticketId by remember { mutableStateOf("") }

    val asset = remember(state.assets, selectedId) {
        state.assets.firstOrNull { it.id == selectedId }
    }
    val assetAttachments = remember(state.attachments, asset?.id) {
        if (asset == null) emptyList() else state.attachments.filter { it.assetId == asset.id }
    }
    val warranty = remember(asset) {
        asset?.let { DateUtilsIst.getWarrantySummary(it.purchaseDate, it.warrantyExpiresOn) }
    }
    val brandGuide = remember(asset) {
        BrandGuides.matchBrand(asset?.brand ?: asset?.name)
    }
    val jurisdiction = remember(asset) {
        Cpa2019Engine.calculateJurisdiction(asset?.amountPaise ?: 0L)
    }

    val draftText = remember(asset, brandGuide, defectSummary, ticketId, state.profile.email) {
        if (asset == null) "" else buildString {
            val recipient = brandGuide?.let { "${it.brand} Grievance Officer" }
                ?: "${asset.sellerName ?: "Seller"} / Brand Support"
            appendLine("To: $recipient")
            brandGuide?.grievanceEmail?.takeIf { it.contains('@') }?.let { appendLine("Email: $it") }
            appendLine()
            appendLine("Subject: Warranty Request - ${asset.name}${asset.invoiceNumber?.let { " (Invoice #$it)" } ?: ""}")
            appendLine()
            appendLine("Product: ${asset.name}${asset.brand?.let { " ($it)" } ?: ""}")
            appendLine("Purchase date: ${DateUtilsIst.formatDisplayDate(asset.purchaseDate)}")
            appendLine("Amount paid: ${MoneyFormat.formatInrFromPaise(asset.amountPaise)}")
            asset.invoiceNumber?.let { appendLine("Invoice #: $it") }
            asset.serialNumber?.let { appendLine("Serial / IMEI: $it") }
            asset.warrantyExpiresOn?.let { appendLine("Warranty ends: ${DateUtilsIst.formatDisplayDate(it)}") }
            ticketId.trim().takeIf { it.isNotEmpty() }?.let { appendLine("Prior ticket ID: $it") }
            appendLine()
            appendLine("Issue:")
            appendLine(defectSummary.trim().ifEmpty { "Product stopped working properly during normal household use." })
            appendLine()
            appendLine("Please share a written ticket ID and resolution timeline within 7 days.")
            appendLine()
            appendLine("Regards,")
            appendLine(state.profile.email.ifBlank { state.profile.name.ifBlank { "Customer" } })
        }
    }

    ToolScaffold(title = "Something broke", onBack = onBack) { padding ->
        if (state.assets.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("No saved bills yet", style = MaterialTheme.typography.titleMedium, color = BillSafeColors.Ink)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Add a bill first so BillSafe can show warranty dates, receipts, and brand contacts here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )
            }
            return@ToolScaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Pick the item", style = MaterialTheme.typography.labelLarge, color = BillSafeColors.InkMuted)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.assets, key = { it.id }) { a ->
                        FilterChip(
                            selected = a.id == selectedId,
                            onClick = { selectedId = a.id },
                            label = { Text(a.name.take(24)) }
                        )
                    }
                }
            }

            if (asset != null && warranty != null) {
                item {
                    OutlinedButton(
                        onClick = { onOpenAnalyzer(asset.id) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Check faulty product in Analyzer (before paying for repair)")
                    }
                }
                item {
                    SectionCard(cornerRadius = 0.dp) {
                        Text("Warranty status", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                        Spacer(Modifier.height(4.dp))
                        Text(warranty.label, style = MaterialTheme.typography.bodyLarge, color = BillSafeColors.Ink)
                        asset.warrantyExpiresOn?.let {
                            Text(
                                "Warranty ends ${DateUtilsIst.formatDisplayDate(it)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = BillSafeColors.InkMuted
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "If escalated: ${jurisdiction.commissionName} · Fee: ${jurisdiction.filingFeeLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = BillSafeColors.InkMuted
                        )
                        Text(
                            "Source: Consumer Protection Act, 2019 & e-Jagriti · Last recorded ${jurisdiction.lastVerified}. Confirm current fees before paying.",
                            style = MaterialTheme.typography.labelSmall,
                            color = BillSafeColors.InkSubtle
                        )
                    }
                }

                item {
                    SectionCard(cornerRadius = 0.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Saved bill", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                            Text(
                                "Open item",
                                style = MaterialTheme.typography.labelMedium,
                                color = BillSafeColors.Brand700,
                                modifier = Modifier.clickable { onOpenAsset(asset.id) }
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "${MoneyFormat.formatInrFromPaise(asset.amountPaise)} · ${DateUtilsIst.formatDisplayDate(asset.purchaseDate)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = BillSafeColors.Ink
                        )
                        asset.invoiceNumber?.let {
                            Text("Invoice #$it", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                        }
                        if (assetAttachments.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            assetAttachments.forEach { att ->
                                Text("• ${att.fileName}", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.Ink)
                            }
                        } else {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "No receipt file attached yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BillSafeColors.AmberText
                            )
                        }
                    }
                }

                item {
                    SectionCard(cornerRadius = 0.dp) {
                        Text("Brand contact", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                        Spacer(Modifier.height(6.dp))
                        if (brandGuide != null) {
                            Text(brandGuide.brand, style = MaterialTheme.typography.bodyMedium, color = BillSafeColors.Ink)
                            Text("Phone: ${brandGuide.supportPhone}", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                            Text("Support: ${brandGuide.supportEmail}", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                            Text("Grievance: ${brandGuide.grievanceEmail}", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Source: ${brandGuide.officialPortal} · Last recorded ${BrandGuides.LAST_VERIFIED}. Confirm live contacts before filing.",
                                style = MaterialTheme.typography.labelSmall,
                                color = BillSafeColors.InkSubtle
                            )
                        } else {
                            Text(
                                "No contact entry on file for ${asset.brand ?: asset.name}. Check your invoice or the manufacturer's official site — BillSafe does not invent contact details.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BillSafeColors.InkMuted
                            )
                        }
                    }
                }

                item {
                    SectionCard(cornerRadius = 0.dp) {
                        Text("Complaint draft", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = ticketId,
                            onValueChange = { ticketId = it },
                            label = { Text("Prior ticket ID (optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = defectSummary,
                            onValueChange = { defectSummary = it },
                            label = { Text("What went wrong?") },
                            minLines = 2,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = BillSafeColors.Line)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            draftText,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = BillSafeColors.Ink
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onCopy("Complaint draft", draftText) }) {
                                Text("Copy draft")
                            }
                            if (brandGuide?.grievanceEmail?.contains('@') == true) {
                                OutlinedButton(onClick = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${brandGuide.grievanceEmail}")).apply {
                                            putExtra(Intent.EXTRA_SUBJECT, "Warranty Request - ${asset.name}")
                                            putExtra(Intent.EXTRA_TEXT, draftText)
                                        }
                                        context.startActivity(intent)
                                    }
                                }) {
                                    Text("Email")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
