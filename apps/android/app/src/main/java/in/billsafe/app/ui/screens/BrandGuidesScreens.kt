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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import `in`.billsafe.app.core.BrandGuides
import `in`.billsafe.app.ui.components.EditorialDarkBanner
import `in`.billsafe.app.ui.components.EditorialEyebrow
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.BillSafeRadius

@Composable
fun BrandGuideListScreen(
    onBack: () -> Unit,
    onOpenGuide: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val guides = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) BrandGuides.ALL
        else BrandGuides.ALL.filter { g ->
            g.brand.lowercase().contains(q) || g.categories.any { it.lowercase().contains(q) }
        }
    }

    ToolScaffold(title = "Brand Contacts (16)", onBack = onBack) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search LG, Apple, AC, laptop…", color = BillSafeColors.InkSubtle) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = BillSafeColors.InkSubtle) },
                singleLine = true,
                shape = RoundedCornerShape(BillSafeRadius.Control),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = BillSafeColors.Surface,
                    unfocusedContainerColor = BillSafeColors.Surface,
                    focusedBorderColor = BillSafeColors.Ink,
                    unfocusedBorderColor = BillSafeColors.LineSoft
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(guides, key = { it.slug }) { guide ->
                    SectionCard(
                        modifier = Modifier.clickable { onOpenGuide(guide.slug) },
                        cornerRadius = 0.dp,
                        contentPadding = 16.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(guide.brand, style = MaterialTheme.typography.titleMedium, color = BillSafeColors.Ink)
                                Text(guide.categories.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = BillSafeColors.Brand700)
                                Spacer(Modifier.height(4.dp))
                                Text(guide.standardWarranty, style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = BillSafeColors.InkSubtle)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BrandGuideDetailScreen(
    slug: String,
    onCopy: (label: String, text: String) -> Unit,
    onBack: () -> Unit
) {
    val guide = remember(slug) { BrandGuides.bySlug(slug) }
    val context = LocalContext.current

    ToolScaffold(title = guide?.brand ?: "Brand Contacts", onBack = onBack) { padding ->
        if (guide == null) {
            Column(modifier = Modifier.padding(padding).padding(16.dp)) {
                Text("We couldn't find that brand.")
            }
            return@ToolScaffold
        }

        val firstPhone = remember(guide.supportPhone) {
            guide.supportPhone.split('/').firstOrNull()?.replace(Regex("[^0-9+]"), "")?.takeIf { it.length >= 6 }
        }
        val supportIsEmail = guide.supportEmail.contains('@')
        val grievanceIsEmail = guide.grievanceEmail.contains('@')

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                EditorialDarkBanner(contentPadding = 20.dp) {
                    EditorialEyebrow(
                        text = guide.categories.joinToString(" · "),
                        color = BillSafeColors.MutedOnDark,
                        dotColor = BillSafeColors.Vermilion
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        guide.brand,
                        style = MaterialTheme.typography.headlineMedium,
                        color = BillSafeColors.InkOnDark
                    )
                    Spacer(Modifier.height(14.dp))
                    GuideFieldDark("Usual warranty", guide.standardWarranty)
                    GuideFieldDark("Extended warranty deadline", guide.extendedCutoff)
                }
            }

            item {
                SectionCard(cornerRadius = 0.dp) {
                    Text("Direct contacts", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                    Spacer(Modifier.height(6.dp))
                    ActionContactRow(
                        label = "Support phone",
                        value = guide.supportPhone,
                        actionIcon = if (firstPhone != null) Icons.Rounded.Call else null,
                        onAction = firstPhone?.let { phone ->
                            {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
                                } catch (_: Exception) { }
                            }
                        },
                        onCopy = { onCopy("Support phone", firstPhone ?: guide.supportPhone) }
                    )
                    ActionContactRow(
                        label = "Support email",
                        value = guide.supportEmail,
                        actionIcon = if (supportIsEmail) Icons.Rounded.Email else null,
                        onAction = if (supportIsEmail) {
                            {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${guide.supportEmail}")))
                                } catch (_: Exception) { }
                            }
                        } else null,
                        onCopy = if (supportIsEmail) ({ onCopy("Support email", guide.supportEmail) }) else null
                    )
                    ActionContactRow(
                        label = "Escalation email",
                        value = guide.grievanceEmail,
                        actionIcon = if (grievanceIsEmail) Icons.Rounded.Email else null,
                        onAction = if (grievanceIsEmail) {
                            {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${guide.grievanceEmail}")))
                                } catch (_: Exception) { }
                            }
                        } else null,
                        onCopy = if (grievanceIsEmail) ({ onCopy("Escalation email", guide.grievanceEmail) }) else null
                    )
                    ActionContactRow(
                        label = "Website",
                        value = guide.officialPortal,
                        actionIcon = Icons.Rounded.OpenInBrowser,
                        onAction = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(guide.officialPortal)))
                            } catch (_: Exception) { }
                        },
                        onCopy = { onCopy("Website", guide.officialPortal) }
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Source: ${guide.officialPortal} · Last recorded ${BrandGuides.LAST_VERIFIED}. Contacts were not re-verified live — confirm on the official portal before sending formal notices.",
                        style = MaterialTheme.typography.labelSmall,
                        color = BillSafeColors.InkSubtle
                    )
                }
            }

            item {
                SectionCard(containerColor = BillSafeColors.TintCoral, borderColor = BillSafeColors.RoseBorder, cornerRadius = 0.dp) {
                    Text("Watch out for", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.RoseText)
                    Spacer(Modifier.height(6.dp))
                    guide.commonClaimTraps.forEach { trap ->
                        Text("• $trap", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.Ink)
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }

            item {
                SectionCard(containerColor = BillSafeColors.TintMint, borderColor = BillSafeColors.EmeraldBorder, cornerRadius = 0.dp) {
                    Text("Helpful tips", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.EmeraldText)
                    Spacer(Modifier.height(6.dp))
                    guide.winningTips.forEach { tip ->
                        Text("• $tip", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.Ink)
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }

            item {
                Text(
                    "Last recorded ${guide.lastVerified}. Re-check contact details on the brand's official site before sending.",
                    style = MaterialTheme.typography.labelSmall,
                    color = BillSafeColors.InkMuted
                )
            }
        }
    }
}

@Composable
private fun ActionContactRow(
    label: String,
    value: String,
    actionIcon: ImageVector?,
    onAction: (() -> Unit)?,
    onCopy: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = onAction != null) { onAction?.invoke() }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = BillSafeColors.InkMuted)
            Text(
                value,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = if (onAction != null) BillSafeColors.Brand700 else BillSafeColors.Ink
            )
        }
        if (onCopy != null) {
            IconButton(onClick = onCopy) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy $label", tint = BillSafeColors.InkMuted, modifier = Modifier.size(18.dp))
            }
        }
        if (actionIcon != null && onAction != null) {
            IconButton(onClick = onAction) {
                Icon(actionIcon, contentDescription = "Open $label", tint = BillSafeColors.Brand700, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun GuideFieldDark(label: String, value: String) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = BillSafeColors.MutedOnDark)
    Text(value, style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkOnDark)
    Spacer(Modifier.height(6.dp))
}
