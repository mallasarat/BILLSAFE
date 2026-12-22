package `in`.billsafe.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.core.AnalyzedProductRecord
import `in`.billsafe.app.core.AnalyzerAnswer
import `in`.billsafe.app.core.AnalyzerQuestion
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.data.GeminiAnalyzerService
import `in`.billsafe.app.ui.components.AnimatedLifespanBar
import `in`.billsafe.app.ui.components.DarkHeroCard
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.components.StickerBadge
import `in`.billsafe.app.ui.theme.BillSafeColors
import kotlinx.coroutines.launch

private val DAILY_PRODUCT_CHIPS = listOf(
    "AC", "Fridge", "Phone", "Laptop", "RO", "Washer",
    "Geyser", "Earbuds", "Mixer", "Water Bottle", "Shoes", "Toothbrush"
)

private val AGE_OPTIONS = listOf(
    0 to "New",
    6 to "6 mo",
    12 to "1 yr",
    24 to "2 yr",
    36 to "3 yr",
    48 to "4+ yr"
)

private enum class AnalyzerPhase { SETUP, LOADING_QUESTIONS, QUESTIONS, BUILDING_PLAN }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductAnalyzerScreen(
    state: VaultState,
    geminiApiKey: String,
    onSaveProduct: (AnalyzedProductRecord, String?) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onToggleTaskToday: (productId: String, taskId: String) -> Unit,
    onSkipTaskToday: (productId: String, taskId: String) -> Unit,
    onOpenAiSettings: () -> Unit,
    onNotify: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val today = remember { DateUtilsIst.todayIso() }
    val hasKey = geminiApiKey.isNotBlank()

    var phase by remember { mutableStateOf(AnalyzerPhase.SETUP) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var selectedCategory by remember { mutableStateOf("Phone") }
    var productName by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var ageMonths by remember { mutableIntStateOf(6) }
    var questions by remember { mutableStateOf<List<AnalyzerQuestion>>(emptyList()) }
    var currentQuestionIdx by remember { mutableIntStateOf(0) }
    var answers by remember { mutableStateOf<List<AnalyzerAnswer>>(emptyList()) }
    var flowNote by remember { mutableStateOf<String?>(null) }
    var flowUsesAi by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<AnalyzedProductRecord?>(null) }

    fun startAnalysis(targetCategory: String, targetName: String, targetBrand: String, targetAge: Int, reanalyzeId: String? = null) {
        val finalName = targetName.trim().ifEmpty {
            if (targetBrand.isNotBlank()) "${targetBrand.trim()} $targetCategory" else "My $targetCategory"
        }
        productName = finalName
        selectedCategory = targetCategory
        brand = targetBrand
        ageMonths = targetAge
        editingId = reanalyzeId
        answers = emptyList()
        currentQuestionIdx = 0
        phase = AnalyzerPhase.LOADING_QUESTIONS
        flowNote = null

        scope.launch {
            val batch = GeminiAnalyzerService.generateQuestions(
                productName = finalName,
                categoryLabel = targetCategory,
                brand = targetBrand.takeIf { it.isNotBlank() },
                ageMonths = targetAge,
                usageProfile = state.usageProfile,
                apiKey = geminiApiKey
            )
            questions = batch.questions
            flowUsesAi = batch.poweredByAi
            flowNote = batch.note
            phase = AnalyzerPhase.QUESTIONS
        }
    }

    fun selectAnswer(question: AnalyzerQuestion, option: String) {
        val nextAnswers = answers + AnalyzerAnswer(question.prompt, option)
        answers = nextAnswers
        if (currentQuestionIdx + 1 < questions.size) {
            currentQuestionIdx += 1
        } else {
            phase = AnalyzerPhase.BUILDING_PLAN
            scope.launch {
                val result = GeminiAnalyzerService.analyzeAndBuildPlan(
                    existingId = editingId,
                    productName = productName,
                    categoryLabel = selectedCategory,
                    brand = brand.takeIf { it.isNotBlank() },
                    ageMonths = ageMonths,
                    answers = nextAnswers,
                    usageProfile = state.usageProfile,
                    apiKey = geminiApiKey
                )
                onSaveProduct(result.record, result.learnedHint)
                onNotify(result.note)
                editingId = null
                productName = ""
                brand = ""
                questions = emptyList()
                answers = emptyList()
                currentQuestionIdx = 0
                phase = AnalyzerPhase.SETUP
            }
        }
    }

    if (deleteCandidate != null) {
        val target = deleteCandidate!!
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(12.dp),
            title = { Text("Remove product?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Stop tracking daily habits & life alerts for “${target.productName}”?", color = BillSafeColors.InkMuted) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteProduct(target.id)
                    deleteCandidate = null
                }) { Text("Remove", color = BillSafeColors.RoseText, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel", color = BillSafeColors.Ink) }
            }
        )
    }

    val totalDailyTasksToday = remember(state.analyzedProducts, today) {
        state.analyzedProducts.sumOf { p -> p.dailyPlan.count { it.frequency.equals("Daily", true) } }
    }
    val completedDailyTasksToday = remember(state.analyzedProducts, today) {
        state.analyzedProducts.sumOf { p -> p.dailyPlan.count { it.frequency.equals("Daily", true) && today in it.completedDates } }
    }

    val darkFieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color.White,
        unfocusedContainerColor = Color.White,
        focusedTextColor = BillSafeColors.Ink,
        unfocusedTextColor = BillSafeColors.Ink,
        focusedBorderColor = BillSafeColors.Emerald,
        unfocusedBorderColor = BillSafeColors.EmeraldBorder,
        focusedLabelColor = BillSafeColors.Emerald,
        unfocusedLabelColor = BillSafeColors.InkMuted,
        cursorColor = BillSafeColors.Emerald
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Product Analyzer", style = MaterialTheme.typography.headlineMedium, color = BillSafeColors.Ink)
                    Text(
                        "Daily-use life tracker. 2–3 quick taps, no chat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BillSafeColors.InkMuted
                    )
                }
                StickerBadge(
                    text = if (hasKey) "GEMINI LIVE" else "ADD AI KEY",
                    background = if (hasKey) BillSafeColors.SignalGreen else BillSafeColors.TintCream,
                    contentColor = BillSafeColors.Ink,
                    dotColor = if (hasKey) BillSafeColors.Brand500 else BillSafeColors.PopOrange,
                    modifier = Modifier.clickable(onClick = onOpenAiSettings)
                )
            }
        }

        // Learned Usage Pattern Summary Bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StickerBadge(
                    text = "${state.usageProfile.totalCheckIns} CHECK-INS",
                    background = BillSafeColors.TintMint,
                    contentColor = BillSafeColors.Ink,
                    dotColor = BillSafeColors.Brand500
                )
                StickerBadge(
                    text = "${state.usageProfile.learnedHints.size} LEARNED HINTS",
                    background = BillSafeColors.TintViolet,
                    contentColor = BillSafeColors.Ink
                )
                StickerBadge(
                    text = state.usageProfile.usageIntensity.uppercase(),
                    background = Color.White,
                    contentColor = BillSafeColors.Ink
                )
                if (totalDailyTasksToday > 0) {
                    StickerBadge(
                        text = "TODAY $completedDailyTasksToday/$totalDailyTasksToday",
                        background = BillSafeColors.SignalRed,
                        contentColor = BillSafeColors.Ink
                    )
                }
            }
        }

        // Guided Hero Card (Setup -> 2-3 Questions -> Building Plan)
        item {
            DarkHeroCard(
                contentPadding = 18.dp
            ) {
                when (phase) {
                    AnalyzerPhase.SETUP -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Analyze a daily product",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = BillSafeColors.Ink
                            )
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BillSafeColors.Emerald, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Pick a daily item and answer 3 quick taps. We'll estimate its real lifetime & build your personal care plan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BillSafeColors.InkMuted
                        )
                        Spacer(Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DAILY_PRODUCT_CHIPS.forEach { chip ->
                                val selected = selectedCategory == chip
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (selected) BillSafeColors.Emerald else Color.White)
                                        .border(
                                            1.dp,
                                            if (selected) BillSafeColors.Emerald else BillSafeColors.EmeraldBorder,
                                            RoundedCornerShape(999.dp)
                                        )
                                        .clickable { selectedCategory = chip }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = chip,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) Color.White else BillSafeColors.Ink
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = productName,
                                onValueChange = { productName = it },
                                label = { Text("Item name (optional)") },
                                placeholder = { Text("e.g. Daily Bottle", color = BillSafeColors.InkSubtle) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = darkFieldColors,
                                modifier = Modifier.weight(1.3f)
                            )
                            OutlinedTextField(
                                value = brand,
                                onValueChange = { brand = it },
                                label = { Text("Brand") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = darkFieldColors,
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "How old is it?",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = BillSafeColors.InkMuted
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AGE_OPTIONS.forEach { (months, label) ->
                                val selected = ageMonths == months
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (selected) BillSafeColors.Emerald else Color.White)
                                        .border(1.dp, if (selected) BillSafeColors.Emerald else BillSafeColors.EmeraldBorder, RoundedCornerShape(999.dp))
                                        .clickable { ageMonths = months }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) Color.White else BillSafeColors.Ink
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        PopButton(
                            onClick = { startAnalysis(selectedCategory, productName, brand, ageMonths) },
                            containerColor = BillSafeColors.Emerald,
                            contentColor = Color.White,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Start 3-tap analysis", fontWeight = FontWeight.Bold)
                        }
                    }

                    AnalyzerPhase.LOADING_QUESTIONS, AnalyzerPhase.BUILDING_PLAN -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                color = BillSafeColors.Emerald,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    text = if (phase == AnalyzerPhase.LOADING_QUESTIONS) {
                                        "Tailoring 3 quick questions…"
                                    } else {
                                        "Calculating lifetime & daily plan…"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = BillSafeColors.Ink
                                )
                                Text(
                                    text = if (hasKey) "Using Gemini AI + your learned usage habits" else "Running smart offline estimator",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BillSafeColors.InkMuted
                                )
                            }
                        }
                    }

                    AnalyzerPhase.QUESTIONS -> {
                        val q = questions.getOrNull(currentQuestionIdx)
                        if (q != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    repeat(questions.size) { idx ->
                                        Box(
                                            modifier = Modifier
                                                .size(if (idx == currentQuestionIdx) 20.dp else 8.dp, 8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        idx < currentQuestionIdx -> BillSafeColors.SignalGreen
                                                        idx == currentQuestionIdx -> BillSafeColors.Emerald
                                                        else -> BillSafeColors.EmeraldBorder
                                                    }
                                                )
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "${currentQuestionIdx + 1}/${questions.size}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = BillSafeColors.EmeraldDeep
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    StickerBadge(
                                        text = if (flowUsesAi) "Gemini" else "Offline",
                                        background = Color.White,
                                        contentColor = BillSafeColors.EmeraldDeep
                                    )
                                    IconButton(
                                        onClick = {
                                            phase = AnalyzerPhase.SETUP
                                            questions = emptyList()
                                            answers = emptyList()
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = BillSafeColors.InkMuted, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = productName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = BillSafeColors.EmeraldDeep
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = q.prompt,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = BillSafeColors.Ink
                            )
                            Spacer(Modifier.height(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                q.options.forEach { option ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White)
                                            .border(1.dp, BillSafeColors.EmeraldBorder, RoundedCornerShape(12.dp))
                                            .clickable { selectAnswer(q, option) }
                                            .padding(horizontal = 14.dp, vertical = 12.dp)
                                    ) {
                                        Text(
                                            text = option,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = BillSafeColors.Ink
                                        )
                                    }
                                }
                            }
                            AnimatedVisibility(visible = flowNote != null) {
                                Text(
                                    text = flowNote.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BillSafeColors.InkMuted,
                                    modifier = Modifier.padding(top = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Learned hints pill card (shows the system is genuinely adapting)
        if (state.usageProfile.learnedHints.isNotEmpty()) {
            item {
                SectionCard(
                    containerColor = BillSafeColors.TintLime,
                    cornerRadius = 0.dp,
                    contentPadding = 12.dp,
                    popShadow = true
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Insights, contentDescription = null, tint = BillSafeColors.Ink, modifier = Modifier.size(18.dp))
                        Text(
                            "Learned from your habits",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = BillSafeColors.Ink
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.usageProfile.learnedHints.take(5).forEach { hint ->
                            StickerBadge(
                                text = hint,
                                background = Color.White,
                                contentColor = BillSafeColors.Ink
                            )
                        }
                    }
                }
            }
        }

        // Analyzed Products + Personalized Daily Plans
        if (state.analyzedProducts.isEmpty()) {
            item {
                SectionCard(
                    containerColor = Color.White,
                    cornerRadius = 0.dp,
                    contentPadding = 20.dp
                ) {
                    Text(
                        "No daily products tracked yet",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = BillSafeColors.Ink
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Pick an item above like Phone, AC, Bottle, or Shoes. We'll build a personal care plan and alert you when it nears completion (75%, 85%, 95%) — not after it dies.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BillSafeColors.InkMuted
                    )
                }
            }
        } else {
            item {
                Text(
                    "Your daily plans (${state.analyzedProducts.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = BillSafeColors.Ink
                )
            }
            items(state.analyzedProducts, key = { it.id }) { prod ->
                AnalyzedProductCard(
                    product = prod,
                    todayIso = today,
                    onToggleTask = { taskId -> onToggleTaskToday(prod.id, taskId) },
                    onSkipTask = { taskId -> onSkipTaskToday(prod.id, taskId) },
                    onReanalyze = {
                        startAnalysis(
                            targetCategory = prod.categoryLabel,
                            targetName = prod.productName,
                            targetBrand = prod.brand.orEmpty(),
                            targetAge = prod.ageMonths,
                            reanalyzeId = prod.id
                        )
                    },
                    onDelete = { deleteCandidate = prod }
                )
            }
        }
    }
}

@Composable
private fun AnalyzedProductCard(
    product: AnalyzedProductRecord,
    todayIso: String,
    onToggleTask: (String) -> Unit,
    onSkipTask: (String) -> Unit,
    onReanalyze: () -> Unit,
    onDelete: () -> Unit
) {
    val statusBadge = when {
        product.lifeUsedPercent >= 90 -> Triple("REPLACE SOON", BillSafeColors.PopCoral, Color.White)
        product.lifeUsedPercent >= 70 -> Triple("NEARING END", BillSafeColors.Ink, Color.White)
        else -> Triple("HEALTHY", BillSafeColors.SignalGreen, Color.White)
    }

    SectionCard(
        containerColor = Color.White,
        cornerRadius = 0.dp,
        contentPadding = 16.dp,
        popShadow = true
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StickerBadge(
                        text = statusBadge.first,
                        background = statusBadge.second,
                        contentColor = statusBadge.third
                    )
                    if (product.poweredByAi) {
                        StickerBadge(
                            text = "GEMINI",
                            background = BillSafeColors.TintMint,
                            contentColor = BillSafeColors.Ink
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = product.productName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = BillSafeColors.Ink
                )
                Text(
                    text = buildString {
                        append(product.categoryLabel)
                        if (!product.brand.isNullOrBlank()) append(" · ${product.brand}")
                        append(" · ~${product.estimatedRemainingDays}d left")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )
            }
            Row {
                IconButton(onClick = onReanalyze, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Re-analyze", tint = BillSafeColors.Ink, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = BillSafeColors.InkMuted, modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "${product.lifeUsedPercent}% life used",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = BillSafeColors.Ink
            )
            Text(
                "Est. ${product.estimatedTotalMonths} mo total",
                style = MaterialTheme.typography.labelSmall,
                color = BillSafeColors.InkMuted
            )
        }
        Spacer(Modifier.height(6.dp))
        AnimatedLifespanBar(percent = product.lifeUsedPercent, height = 10.dp)
        Spacer(Modifier.height(8.dp))
        Text(
            product.confidenceNote,
            style = MaterialTheme.typography.bodySmall,
            color = BillSafeColors.InkMuted
        )

        Spacer(Modifier.height(12.dp))
        Text(
            "DAILY & CARE PLAN",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.7.sp),
            color = BillSafeColors.InkMuted
        )
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            product.dailyPlan.forEach { task ->
                val doneToday = todayIso in task.completedDates
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (doneToday) BillSafeColors.TintLime else BillSafeColors.Canvas)
                        .border(
                            1.dp,
                            if (doneToday) BillSafeColors.Ink else BillSafeColors.Line,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { onToggleTask(task.id) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (doneToday) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (doneToday) BillSafeColors.Brand700 else BillSafeColors.InkMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    textDecoration = if (doneToday) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = BillSafeColors.Ink
                            )
                            Text(
                                text = task.frequency.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.ExtraBold),
                                color = BillSafeColors.Brand700
                            )
                        }
                        if (task.tip.isNotBlank()) {
                            Text(
                                text = task.tip,
                                style = MaterialTheme.typography.labelSmall,
                                color = BillSafeColors.InkMuted
                            )
                        }
                    }
                    if (!doneToday) {
                        IconButton(
                            onClick = { onSkipTask(task.id) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Rounded.FastForward,
                                contentDescription = "Skip today",
                                tint = BillSafeColors.InkMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
