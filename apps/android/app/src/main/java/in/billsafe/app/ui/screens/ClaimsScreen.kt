package `in`.billsafe.app.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.billsafe.app.core.ClaimRecord
import `in`.billsafe.app.core.ClaimStage
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.ui.components.BillThumbnail
import `in`.billsafe.app.ui.components.EditorialDarkBanner
import `in`.billsafe.app.ui.components.EditorialEyebrow
import `in`.billsafe.app.ui.components.EditorialSectionRule
import `in`.billsafe.app.ui.components.EmptyReceiptIllustration
import `in`.billsafe.app.ui.components.PillBadge
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.BillSafeRadius
import `in`.billsafe.app.ui.theme.BillSafeSpacing
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Calm Claims screen: shows real logged complaint events in chronological order
 * with one clear next step for each claim. Zero invented records or timelines.
 */
@Composable
fun ClaimsScreen(
    state: VaultState,
    onOpenAsset: (String) -> Unit,
    onShowProof: (String) -> Unit,
    onStartClaim: (String?) -> Unit,
    onOpenGuides: () -> Unit,
    onOpenComplaintTool: () -> Unit
) {
    val today = remember(state.profile.timezone) { DateUtilsIst.todayIso(state.profile.timezone) }
    val assetsById = remember(state.assets) { state.assets.associateBy { it.id } }
    val attachmentsByAsset = remember(state.attachments) { state.attachments.groupBy { it.assetId } }
    val claims = remember(state.claims) {
        state.claims.sortedByDescending { it.updatedAtMs.takeIf { ts -> ts > 0L } ?: 0L }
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
        verticalArrangement = Arrangement.spacedBy(BillSafeSpacing.md)
    ) {
        item(key = "header") {
            Column {
                Text(
                    text = "Claims",
                    style = MaterialTheme.typography.headlineLarge,
                    color = BillSafeColors.Ink,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Track real complaints and see what to do next.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = BillSafeColors.InkMuted
                )
            }
        }

        if (claims.isEmpty()) {
            item(key = "empty_claims") {
                EditorialDarkBanner(contentPadding = 22.dp) {
                    EditorialEyebrow(
                        text = "Escalation & consumer rights",
                        color = BillSafeColors.MutedOnDark,
                        dotColor = BillSafeColors.Vermilion
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "No active claims",
                        style = MaterialTheme.typography.headlineMedium,
                        color = BillSafeColors.InkOnDark
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "When an appliance stops working, pull up the stored proof, log your ticket number, and escalate calmly.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BillSafeColors.MutedOnDark
                    )
                    Spacer(Modifier.height(18.dp))
                    PopButton(
                        onClick = { onStartClaim(null) },
                        containerColor = BillSafeColors.Vermilion,
                        contentColor = Color.White,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Get claim help", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }
            }
        } else {
            items(claims, key = { it.id }) { claim ->
                val asset = assetsById[claim.assetId]
                val firstAtt = attachmentsByAsset[claim.assetId]?.firstOrNull()
                val (stageLabel, bg, border, fg, icon) = stageBadgeStyle(claim.stage)
                val nextStep = nextStepForClaim(claim, today)

                SectionCard(contentPadding = 20.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PillBadge(
                            text = stageLabel,
                            background = bg,
                            border = border,
                            contentColor = fg,
                            icon = icon
                        )
                        claim.priorTicketId?.takeIf { it.isNotBlank() }?.let { ticket ->
                            Text(
                                text = "Ticket $ticket",
                                style = MaterialTheme.typography.bodySmall,
                                color = BillSafeColors.InkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = asset != null) { asset?.let { onOpenAsset(it.id) } },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BillThumbnail(
                            localPath = firstAtt?.localPath,
                            mimeType = firstAtt?.mimeType,
                            size = 48.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = asset?.name ?: "Saved item",
                                style = MaterialTheme.typography.titleMedium,
                                color = BillSafeColors.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (claim.defectSummary.isNotBlank()) {
                                Text(
                                    text = claim.defectSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BillSafeColors.InkMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Real timeline events
                    val realEvents = remember(claim) {
                        buildList {
                            claim.contactDate?.takeIf { it.isNotBlank() }?.let {
                                add(DateUtilsIst.formatDisplayDate(it) to "Contacted support")
                            }
                            claim.timeline.forEach { ev ->
                                add(DateUtilsIst.formatDisplayDate(ev.date) to ev.note)
                            }
                            claim.replyDueDate?.takeIf { it.isNotBlank() }?.let {
                                add(DateUtilsIst.formatDisplayDate(it) to "Promised reply date")
                            }
                        }
                    }
                    if (realEvents.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = BillSafeColors.LineSoft)
                        Spacer(Modifier.height(10.dp))
                        realEvents.forEachIndexed { idx, (date, label) ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(
                                            if (idx == realEvents.lastIndex) fg else BillSafeColors.LineSoft,
                                            CircleShape
                                        )
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "$date · $label",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = BillSafeColors.Ink
                                )
                            }
                        }
                    }

                    // One clear next step
                    Spacer(Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(BillSafeColors.Secondary.copy(alpha = 0.55f), RoundedCornerShape(BillSafeRadius.Thumb))
                            .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(BillSafeRadius.Thumb))
                            .padding(12.dp)
                    ) {
                        Text("Next step", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.InkMuted)
                        Spacer(Modifier.height(2.dp))
                        Text(nextStep, style = MaterialTheme.typography.bodyMedium, color = BillSafeColors.Ink)
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(BillSafeSpacing.sm)
                    ) {
                        if (asset != null) {
                            PopButton(
                                onClick = { onShowProof(asset.id) },
                                containerColor = BillSafeColors.Primary,
                                contentColor = BillSafeColors.Ink,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Show proof", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        OutlinedButton(
                            onClick = { onStartClaim(asset?.id) },
                            shape = RoundedCornerShape(BillSafeRadius.Control),
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Claim help", color = BillSafeColors.Ink)
                        }
                    }
                }
            }
        }

        // 4-Step Consumer Escalation Ladder (CPA 2019 · India)
        item(key = "escalation_ladder") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialSectionRule(title = "Support escalation ladder")
                SectionCard(contentPadding = 0.dp) {
                    listOf(
                        Triple("01", "Seller / Marketplace", "Order support chat & return window"),
                        Triple("02", "Brand Grievance Officer", "Written email + service job sheet"),
                        Triple("03", "Senior Brand Support", "Regional manager with ticket history"),
                        Triple("04", "Final Escalation", "Keep complete evidence pack & timeline")
                    ).forEachIndexed { idx, (num, title, channel) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = num,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = BillSafeColors.SignalRed
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                                Text(channel, style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                            }
                        }
                        if (idx < 3) {
                            HorizontalDivider(color = BillSafeColors.LineSoft)
                        }
                    }
                }
            }
        }

        // Support & help links
        item(key = "help_links") {
            Column(verticalArrangement = Arrangement.spacedBy(BillSafeSpacing.sm)) {
                EditorialSectionRule(title = "Help & contacts")
                SectionCard(
                    modifier = Modifier.clickable(onClick = onOpenGuides),
                    contentPadding = 16.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = BillSafeColors.Ink)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Brand contacts (16)", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                            Text("Support phones, emails and warranty notes", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = BillSafeColors.InkMuted, modifier = Modifier.size(18.dp))
                    }
                }
                SectionCard(
                    modifier = Modifier.clickable(onClick = onOpenComplaintTool),
                    contentPadding = 16.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = BillSafeColors.Ink)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Complaint letter (PDF)", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                            Text("Ready-to-send email or notice for seller or brand", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = BillSafeColors.InkMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

private data class StageBadge(
    val label: String,
    val bg: Color,
    val border: Color,
    val fg: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private fun stageBadgeStyle(stage: ClaimStage): StageBadge = when (stage) {
    ClaimStage.RESOLVED -> StageBadge("Resolved", BillSafeColors.EmeraldSoft, BillSafeColors.EmeraldBorder, BillSafeColors.Emerald, Icons.Rounded.CheckCircle)
    ClaimStage.SELLER -> StageBadge("With seller", BillSafeColors.WarningSoft, BillSafeColors.WarningBorder, BillSafeColors.WarningText, Icons.Rounded.Schedule)
    ClaimStage.BRAND -> StageBadge("With brand", BillSafeColors.WarningSoft, BillSafeColors.WarningBorder, BillSafeColors.WarningText, Icons.Rounded.Schedule)
    ClaimStage.NCH -> StageBadge("Follow-up", BillSafeColors.SignalRedSoft, BillSafeColors.SignalRedBorder, BillSafeColors.SignalRed, Icons.Rounded.ErrorOutline)
    ClaimStage.EJAGRITI -> StageBadge("Escalated", BillSafeColors.SignalRedSoft, BillSafeColors.SignalRedBorder, BillSafeColors.SignalRed, Icons.Rounded.ErrorOutline)
}

private fun nextStepForClaim(claim: ClaimRecord, todayIso: String): String {
    val overdueReply = !claim.replyDueDate.isNullOrBlank() && DateUtilsIst.diffDays(todayIso, claim.replyDueDate) < 0
    return when {
        claim.stage == ClaimStage.RESOLVED -> "Resolved. Keep the bill and ticket notes for future reference."
        overdueReply -> "Their promised reply date has passed. Follow up with your ticket number or escalate to the brand."
        claim.stage == ClaimStage.SELLER -> "Keep your proof ready and ask the seller for a written ticket number and reply date."
        claim.stage == ClaimStage.BRAND -> "Wait for the brand reply date. If unresolved, escalate to senior brand support with your ticket history."
        claim.stage == ClaimStage.NCH -> "Keep your follow-up ticket number safe and note any brand response."
        else -> "Keep copies of your bill, emails and ticket numbers ready for review."
    }
}
