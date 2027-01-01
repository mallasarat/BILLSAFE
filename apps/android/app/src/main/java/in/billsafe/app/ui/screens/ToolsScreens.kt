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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import `in`.billsafe.app.core.AssetCategory
import `in`.billsafe.app.core.AssetRecord
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.GstinEngine
import `in`.billsafe.app.core.LifespanEngine
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.RepairVerdict
import `in`.billsafe.app.core.RequestedRemedy
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.core.WarrantyStatus
import `in`.billsafe.app.data.ComplaintLetterInput
import `in`.billsafe.app.ui.components.DarkHeroCard
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.theme.BillSafeColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolScaffold(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        containerColor = BillSafeColors.Canvas,
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = BillSafeColors.Ink)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BillSafeColors.Canvas)
            )
        },
        content = content
    )
}

@Composable
private fun toolFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White,
    unfocusedContainerColor = BillSafeColors.Canvas,
    focusedBorderColor = BillSafeColors.Ink,
    unfocusedBorderColor = BillSafeColors.Line
)

@Composable
fun GstinToolScreen(onBack: () -> Unit) {
    var input by remember { mutableStateOf("") }
    val result = remember(input) { if (input.isNotBlank()) GstinEngine.validate(input) else null }

    ToolScaffold(title = "Check Shop GST", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(cornerRadius = 0.dp) {
                    Text(
                        "Checks the 15-character GST number format, state code, and check digit offline. It catches typos and fake patterns — check the official GST portal to confirm active registration.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BillSafeColors.InkMuted
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it.uppercase().take(18) },
                        label = { Text("GST number") },
                        placeholder = { Text("29AABCA1234F1Z…") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = toolFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { input = "29AABCA1234F1Z${GstinEngine.computeChecksum("29AABCA1234F1Z")}" },
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Try a sample") }
                }
            }

            if (result != null) {
                item {
                    SectionCard(
                        containerColor = if (result.valid) BillSafeColors.TintMint else BillSafeColors.TintCoral,
                        borderColor = if (result.valid) BillSafeColors.EmeraldBorder else BillSafeColors.RoseBorder,
                        cornerRadius = 0.dp
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (result.valid) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                                contentDescription = null,
                                tint = if (result.valid) BillSafeColors.EmeraldText else BillSafeColors.RoseText
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (result.valid) "Format & checksum are valid" else "Check digits look wrong",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (result.valid) BillSafeColors.EmeraldText else BillSafeColors.RoseText
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Checked: ${result.normalized}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                        result.stateName?.let { Text("State: $it (${result.stateCode})", style = MaterialTheme.typography.bodySmall) }
                        result.pan?.let { Text("Business PAN: $it", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)) }
                        result.entityType?.let { Text("Type: $it", style = MaterialTheme.typography.bodySmall) }
                        if (result.issues.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            result.issues.forEach { issue ->
                                Text("• $issue", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.RoseText)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LifespanToolScreen(
    assets: List<AssetRecord> = emptyList(),
    onBack: () -> Unit
) {
    val today = remember { DateUtilsIst.todayIso() }
    var category by remember { mutableStateOf(AssetCategory.AC) }
    var replacementPrice by remember { mutableStateOf("42000") }
    var repairQuote by remember { mutableStateOf("14000") }
    var ageMonths by remember { mutableStateOf("48") }
    var underWarranty by remember { mutableStateOf(false) }
    var repeatFailure by remember { mutableStateOf(false) }
    var selectedAssetId by remember { mutableStateOf<String?>(null) }

    val bm = LifespanEngine.benchmark(category)
    val ageM = ageMonths.toDoubleOrNull() ?: 12.0
    val repPaise = MoneyFormat.rupeesToPaise(replacementPrice).coerceAtLeast(100_000L)
    val dailyPaise = (repPaise / (bm.expectedLifespanMonths * 30.4375)).toLong()
    val result = LifespanEngine.evaluateRepairVsReplace(
        replacementPricePaise = repPaise,
        repairQuotePaise = MoneyFormat.rupeesToPaise(repairQuote),
        ageMonths = ageM,
        expectedLifespanMonths = bm.expectedLifespanMonths,
        underWarranty = underWarranty,
        repeatFailure = repeatFailure
    )
    val fieldShape = RoundedCornerShape(12.dp)
    val colors = toolFieldColors()

    ToolScaffold(title = "Fix or Buy New?", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (assets.isNotEmpty()) {
                item {
                    SectionCard(containerColor = BillSafeColors.TintCream, borderColor = BillSafeColors.AmberBorder, cornerRadius = 0.dp, contentPadding = 14.dp) {
                        Text("Fill from one of your bills", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.AmberText)
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            assets.forEach { asset ->
                                val selected = selectedAssetId == asset.id
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) BillSafeColors.Primary else BillSafeColors.ListSurface)
                                        .border(1.dp, if (selected) BillSafeColors.ControlBorder else BillSafeColors.AmberBorder, RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedAssetId = asset.id
                                            category = asset.category
                                            if (asset.amountPaise > 0L) replacementPrice = (asset.amountPaise / 100L).toString()
                                            val h = LifespanEngine.calculateAssetHealth(asset.amountPaise, asset.purchaseDate, asset.expectedLifespanMonths, today)
                                            ageMonths = h.ageMonths.roundToInt().toString()
                                            val ws = DateUtilsIst.getWarrantySummary(asset.purchaseDate, asset.warrantyExpiresOn, today)
                                            underWarranty = ws.status == WarrantyStatus.COVERED || ws.status == WarrantyStatus.EXPIRING_SOON
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(asset.name.take(22), style = MaterialTheme.typography.labelSmall, color = BillSafeColors.Ink)
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(cornerRadius = 0.dp) {
                    Text("Pick the item type", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssetCategory.entries.forEach { cat ->
                            val selected = category == cat
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) BillSafeColors.Primary else BillSafeColors.ListSurface)
                                    .border(1.dp, if (selected) BillSafeColors.ControlBorder else BillSafeColors.LineSoft, RoundedCornerShape(12.dp))
                                    .clickable { category = cat; selectedAssetId = null }
                                    .padding(horizontal = 13.dp, vertical = 7.dp)
                            ) {
                                Text(LifespanEngine.benchmark(cat).label, style = MaterialTheme.typography.labelMedium, color = if (selected) BillSafeColors.Ink else BillSafeColors.InkMuted)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Usually lasts ~${bm.expectedLifespanMonths / 12} years (${MoneyFormat.formatInrFromPaise(dailyPaise)}/day)." +
                            if (bm.annualMaintenanceHintPaise > 0L) " Typical upkeep: ${MoneyFormat.formatInrFromPaise(bm.annualMaintenanceHintPaise)}/yr." else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = BillSafeColors.InkMuted
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(bm.resaleNote, style = MaterialTheme.typography.labelSmall, color = BillSafeColors.Brand700)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = replacementPrice, onValueChange = { replacementPrice = it }, label = { Text("Price of new (₹)") }, shape = fieldShape, colors = colors, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = repairQuote, onValueChange = { repairQuote = it }, label = { Text("Repair quote (₹)") }, shape = fieldShape, colors = colors, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = ageMonths, onValueChange = { ageMonths = it }, label = { Text("How old is it? (months)") }, shape = fieldShape, colors = colors, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = underWarranty, onCheckedChange = { underWarranty = it }, colors = CheckboxDefaults.colors(checkedColor = BillSafeColors.Brand600))
                        Text("Still under warranty", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = repeatFailure, onCheckedChange = { repeatFailure = it }, colors = CheckboxDefaults.colors(checkedColor = BillSafeColors.Brand600))
                        Text("Broke before in the last year?", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            item {
                val (bg, border, fg) = when (result.verdict) {
                    RepairVerdict.REPAIR -> Triple(BillSafeColors.TintMint, BillSafeColors.EmeraldBorder, BillSafeColors.EmeraldText)
                    RepairVerdict.BORDERLINE -> Triple(BillSafeColors.TintCream, BillSafeColors.AmberBorder, BillSafeColors.AmberText)
                    RepairVerdict.REPLACE -> Triple(BillSafeColors.TintCoral, BillSafeColors.RoseBorder, BillSafeColors.RoseText)
                }
                SectionCard(containerColor = bg, borderColor = border, cornerRadius = 0.dp) {
                    Text(result.verdict.label, style = MaterialTheme.typography.headlineMedium, color = fg)
                    Spacer(Modifier.height(2.dp))
                    Text(result.headline, style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                    Spacer(Modifier.height(8.dp))
                    result.reasons.forEach { reason ->
                        Text("• $reason", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.Ink)
                        Spacer(Modifier.height(3.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun ComplaintToolScreen(
    state: VaultState,
    onBack: () -> Unit,
    onGeneratePdf: (ComplaintLetterInput) -> Unit
) {
    var consumerName by remember(state.profile.name) { mutableStateOf(state.profile.name) }
    var consumerEmail by remember(state.profile.email) { mutableStateOf(state.profile.email) }
    var consumerPhone by remember(state.profile.phone) { mutableStateOf(state.profile.phone) }
    var recipientName by remember { mutableStateOf("Brand Support Team") }
    var recipientEmail by remember { mutableStateOf("") }
    var productName by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var invoiceNumber by remember { mutableStateOf("") }
    var gstin by remember { mutableStateOf("") }
    var purchaseDate by remember { mutableStateOf("") }
    var amountRs by remember { mutableStateOf("") }
    var priorTicket by remember { mutableStateOf("") }
    var defectSummary by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }
    var remedy by remember { mutableStateOf(RequestedRemedy.REPAIR) }
    var selectedAssetId by remember { mutableStateOf<String?>(null) }

    val amountPaise = MoneyFormat.rupeesToPaise(amountRs)
    val supportTierLabel = when {
        amountPaise >= 100_000_00L -> "Priority Senior Support"
        amountPaise >= 25_000_00L -> "Direct Brand Care"
        else -> "Standard Store / Brand Support"
    }
    val supportSubLabel = if (amountPaise > 0L) {
        "Invoice value: ${MoneyFormat.formatInrFromPaise(amountPaise)} • Include bill photo when sending"
    } else {
        "Add the amount paid to tailor your service request summary"
    }
    val fieldShape = RoundedCornerShape(12.dp)
    val colors = toolFieldColors()

    ToolScaffold(title = "Service Request PDF", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.assets.isNotEmpty()) {
                item {
                    SectionCard(containerColor = BillSafeColors.TintViolet, borderColor = BillSafeColors.VioletBorder, cornerRadius = 0.dp, contentPadding = 14.dp) {
                        Text("Fill from one of your bills", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.VioletText)
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.assets.forEach { asset ->
                                val selected = selectedAssetId == asset.id
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) BillSafeColors.Primary else BillSafeColors.ListSurface)
                                        .border(1.dp, if (selected) BillSafeColors.ControlBorder else BillSafeColors.VioletBorder, RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedAssetId = asset.id
                                            productName = asset.name
                                            brand = asset.brand.orEmpty()
                                            recipientName = "${asset.brand ?: asset.sellerName ?: "Brand"} Support Team"
                                            invoiceNumber = asset.invoiceNumber.orEmpty()
                                            gstin = asset.gstin.orEmpty()
                                            purchaseDate = asset.purchaseDate.orEmpty()
                                            amountRs = if (asset.amountPaise > 0L) (asset.amountPaise / 100L).toString() else ""
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(asset.name.take(22), style = MaterialTheme.typography.labelSmall, color = BillSafeColors.Ink)
                                }
                            }
                        }
                    }
                }
            }

            item {
                DarkHeroCard(contentPadding = 18.dp) {
                    Text("Recommended support channel", style = MaterialTheme.typography.labelSmall, color = BillSafeColors.InkMuted)
                    Spacer(Modifier.height(4.dp))
                    Text(supportTierLabel, style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                    Text(supportSubLabel, style = MaterialTheme.typography.bodySmall, color = BillSafeColors.EmeraldDeep)
                }
            }

            item {
                SectionCard(cornerRadius = 0.dp) {
                    OutlinedTextField(value = consumerName, onValueChange = { consumerName = it }, label = { Text("Your name") }, singleLine = true, shape = fieldShape, colors = colors, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = consumerPhone, onValueChange = { consumerPhone = it }, label = { Text("Phone") }, singleLine = true, shape = fieldShape, colors = colors, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = consumerEmail, onValueChange = { consumerEmail = it }, label = { Text("Email") }, singleLine = true, shape = fieldShape, colors = colors, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = recipientName, onValueChange = { recipientName = it }, label = { Text("Who are you writing to?") }, singleLine = true, shape = fieldShape, colors = colors, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = recipientEmail, onValueChange = { recipientEmail = it }, label = { Text("Their email (optional)") }, singleLine = true, shape = fieldShape, colors = colors, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = productName, onValueChange = { productName = it }, label = { Text("What did you buy?") }, singleLine = true, shape = fieldShape, colors = colors, modifier = Modifier.weight(1.3f))
                        OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text("Brand") }, singleLine = true, shape = fieldShape, colors = colors, modifier = Modifier.weight(0.7f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = amountRs, onValueChange = { amountRs = it }, label = { Text("Amount paid (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, shape = fieldShape, colors = colors, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = purchaseDate, onValueChange = { purchaseDate = it }, label = { Text("Bought on") }, singleLine = true, shape = fieldShape, colors = colors, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = invoiceNumber, onValueChange = { invoiceNumber = it }, label = { Text("Bill number") }, singleLine = true, shape = fieldShape, colors = colors, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = priorTicket, onValueChange = { priorTicket = it }, label = { Text("Ticket ID (if any)") }, singleLine = true, shape = fieldShape, colors = colors, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = gstin, onValueChange = { gstin = it.uppercase() }, label = { Text("Shop GST number (optional)") }, singleLine = true, shape = fieldShape, colors = colors, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    Text("What do you want them to do?", style = MaterialTheme.typography.labelMedium, color = BillSafeColors.InkMuted)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RequestedRemedy.entries.forEach { r ->
                            val selected = remedy == r
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) BillSafeColors.Primary else BillSafeColors.ListSurface)
                                    .border(1.dp, if (selected) BillSafeColors.ControlBorder else BillSafeColors.LineSoft, RoundedCornerShape(12.dp))
                                    .clickable { remedy = r }
                                    .padding(horizontal = 13.dp, vertical = 7.dp)
                            ) {
                                Text(r.label, style = MaterialTheme.typography.labelMedium, color = if (selected) BillSafeColors.Ink else BillSafeColors.InkMuted)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = defectSummary,
                        onValueChange = {
                            defectSummary = it
                            formError = null
                        },
                        label = { Text("What went wrong? *") },
                        minLines = 3,
                        shape = fieldShape,
                        colors = colors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (formError != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = formError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = BillSafeColors.SignalRed
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        val normalizedPurchase = DateUtilsIst.normalizeDateInput(purchaseDate)
                        if (productName.trim().isEmpty()) {
                            formError = "Enter the product name before exporting."
                            return@Button
                        }
                        if (purchaseDate.isNotBlank() && normalizedPurchase == null) {
                            formError = "Enter a valid purchase date (DD-MM-YYYY or YYYY-MM-DD) or leave it blank."
                            return@Button
                        }
                        if (defectSummary.trim().isEmpty()) {
                            formError = "Describe what went wrong in your own words before exporting."
                            return@Button
                        }
                        formError = null
                        onGeneratePdf(
                            ComplaintLetterInput(
                                consumerName = consumerName.trim().ifBlank { "Consumer" },
                                consumerEmail = consumerEmail.trim().ifBlank { null },
                                consumerPhone = consumerPhone.trim().ifBlank { null },
                                recipientName = recipientName.trim(),
                                recipientEmail = recipientEmail.trim().ifBlank { null },
                                productName = productName.trim(),
                                brand = brand.trim().ifBlank { null },
                                invoiceNumber = invoiceNumber.trim().ifBlank { null },
                                gstin = gstin.trim().ifBlank { null },
                                purchaseDate = normalizedPurchase,
                                amountPaise = amountPaise,
                                defectSummary = defectSummary.trim(),
                                priorTicketId = priorTicket.trim().ifBlank { null },
                                requestedRemedy = remedy
                            )
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BillSafeColors.Ink, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Download Service Request (PDF)", fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Ready-to-send warranty & replacement email template for the shopkeeper or brand.",
                    style = MaterialTheme.typography.labelSmall,
                    color = BillSafeColors.InkMuted
                )
            }
        }
    }
}

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    ToolScaffold(title = "Privacy", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(cornerRadius = 0.dp) {
                    PrivacySection(
                        "Offline-first vault",
                        "Your bills, photos, PDFs, Show Proof files, and Deadline Guard reminders live privately on your phone. Core BillSafe features work completely offline with no sign-in or server required."
                    )
                    PrivacySection(
                        "Optional AI bill scan",
                        "AI Deep Scan (for Telugu, Hindi & handwritten bills) only contacts Google's Gemini API when you add your own key in Settings. When enabled, bill images — which may contain names, addresses, phone numbers and GSTINs — are sent to Google for reading. Keys stay in private app preferences and are never included in exported ZIP backups."
                    )
                    PrivacySection(
                        "No ads, no tracking",
                        "BillSafe contains no ad SDKs or behavioral analytics trackers."
                    )
                    PrivacySection(
                        "You're in control",
                        "Export a full ZIP backup (including bill photos/PDFs), restore it anytime, or wipe local data from Settings."
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivacySection(title: String, body: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
    Spacer(Modifier.height(4.dp))
    Text(body, style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
    Spacer(Modifier.height(14.dp))
}
