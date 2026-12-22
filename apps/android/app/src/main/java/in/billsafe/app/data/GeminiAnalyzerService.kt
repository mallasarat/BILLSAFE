package `in`.billsafe.app.data

import `in`.billsafe.app.core.AnalyzedProductRecord
import `in`.billsafe.app.core.AnalyzerAnswer
import `in`.billsafe.app.core.AnalyzerDailyTask
import `in`.billsafe.app.core.AnalyzerQuestion
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.UsagePatternProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class QuestionBatchResult(
    val questions: List<AnalyzerQuestion>,
    val poweredByAi: Boolean,
    val note: String
)

data class AnalysisPlanResult(
    val record: AnalyzedProductRecord,
    val learnedHint: String?,
    val poweredByAi: Boolean,
    val note: String
)

@Serializable
private data class GeminiQuestionDto(
    val id: String = "",
    val prompt: String = "",
    val options: List<String> = emptyList()
)

@Serializable
private data class GeminiQuestionsPayload(
    val questions: List<GeminiQuestionDto> = emptyList()
)

@Serializable
private data class GeminiTaskDto(
    val title: String = "",
    val frequency: String = "Daily",
    val tip: String = ""
)

@Serializable
private data class GeminiPlanPayload(
    val estimatedTotalMonths: Int = 36,
    val lifeUsedPercent: Int = 0,
    val confidenceNote: String = "",
    val learnedHint: String = "",
    val dailyPlan: List<GeminiTaskDto> = emptyList()
)

object GeminiAnalyzerService {
    private val MODELS = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun generateQuestions(
        productName: String,
        categoryLabel: String,
        brand: String?,
        ageMonths: Int,
        usageProfile: UsagePatternProfile,
        apiKey: String
    ): QuestionBatchResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isNotEmpty()) {
            val hintsSummary = if (usageProfile.learnedHints.isEmpty()) {
                "None yet"
            } else {
                usageProfile.learnedHints.take(6).joinToString("; ")
            }
            val prompt = """
                You are a structured product-lifetime analyzer for daily-use consumer products. Do NOT act like a chatbot.
                Return ONLY valid JSON matching:
                {"questions":[{"id":"q1","prompt":"short question?","options":["opt1","opt2","opt3"]}]}

                Product: "$productName"
                Category: "$categoryLabel"
                Brand: "${brand.orEmpty().ifBlank { "Unknown" }}"
                Current age: $ageMonths months
                User learned profile: intensity=${usageProfile.usageIntensity}, checkIns=${usageProfile.totalCheckIns}, skips=${usageProfile.totalSkips}, hints=[$hintsSummary]

                Rules:
                - Generate EXACTLY 3 crisp, practical multiple-choice questions that directly affect product lifespan and daily care.
                - Each question must have 3 or 4 short clickable options (under 5 words each).
                - Do NOT ask questions already answered by the learned hints.
                - Focus on real wear factors (hours/day, environment, water/power/handling, maintenance habits).
            """.trimIndent()

            val aiText = callGemini(prompt, cleanKey)
            if (aiText != null) {
                val parsed = runCatching {
                    json.decodeFromString<GeminiQuestionsPayload>(stripJsonFences(aiText))
                }.getOrNull()
                val validQuestions = parsed?.questions
                    ?.mapIndexedNotNull { idx, q ->
                        val opts = q.options.map { it.trim() }.filter { it.isNotEmpty() }.take(4)
                        if (q.prompt.isBlank() || opts.size < 2) null
                        else AnalyzerQuestion(
                            id = q.id.ifBlank { "q${idx + 1}" },
                            prompt = q.prompt.trim(),
                            options = opts
                        )
                    }
                    ?.take(3)
                    .orEmpty()
                if (validQuestions.size >= 2) {
                    return@withContext QuestionBatchResult(
                        questions = validQuestions,
                        poweredByAi = true,
                        note = "Tailored by Gemini AI using your usage profile."
                    )
                }
            }
        }

        val fallback = buildFallbackQuestions(categoryLabel, usageProfile)
        val note = if (cleanKey.isEmpty()) {
            "Offline estimate — add a Gemini API key in Settings for live AI analysis."
        } else {
            "Gemini unavailable right now — using smart local questions."
        }
        QuestionBatchResult(questions = fallback, poweredByAi = false, note = note)
    }

    suspend fun analyzeAndBuildPlan(
        existingId: String? = null,
        productName: String,
        categoryLabel: String,
        brand: String?,
        ageMonths: Int,
        answers: List<AnalyzerAnswer>,
        usageProfile: UsagePatternProfile,
        apiKey: String
    ): AnalysisPlanResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val nowIso = DateUtilsIst.nowIso()
        val recordId = existingId ?: "anl-${UUID.randomUUID().toString().take(8)}"

        if (cleanKey.isNotEmpty()) {
            val answersText = answers.joinToString("\n") { "- ${it.question} -> ${it.selectedOption}" }
            val hintsText = usageProfile.learnedHints.take(6).joinToString("; ").ifBlank { "None yet" }
            val prompt = """
                You are a structured product-lifetime estimator and habit-plan builder for daily-use products. Do NOT write chat prose.
                Return ONLY valid JSON matching:
                {
                  "estimatedTotalMonths": 48,
                  "lifeUsedPercent": 35,
                  "confidenceNote": "One concise sentence on why this estimate fits.",
                  "learnedHint": "Short habit insight about this user for future analyses (max 10 words).",
                  "dailyPlan": [
                    {"title": "Short actionable task", "frequency": "Daily|Weekly|Monthly", "tip": "Short why/how (max 12 words)"}
                  ]
                }

                Product: "$productName"
                Category: "$categoryLabel"
                Brand: "${brand.orEmpty().ifBlank { "Unknown" }}"
                Current age: $ageMonths months
                User answers:
                $answersText
                Learned pattern: intensity=${usageProfile.usageIntensity}, checkIns=${usageProfile.totalCheckIns}, skips=${usageProfile.totalSkips}, hints=[$hintsText]

                Rules:
                - Build 3 to 5 realistic, super specific care/tracking tasks tailored to the product and answers.
                - Keep task titles under 7 words.
                - Include at least 1 Daily and 1 Weekly task.
                - Calculate realistic lifeUsedPercent (0..100) reflecting wear + age.
            """.trimIndent()

            val aiText = callGemini(prompt, cleanKey)
            if (aiText != null) {
                val parsed = runCatching {
                    json.decodeFromString<GeminiPlanPayload>(stripJsonFences(aiText))
                }.getOrNull()
                if (parsed != null && parsed.dailyPlan.isNotEmpty()) {
                    val totalMonths = parsed.estimatedTotalMonths.coerceIn(3, 240)
                    val pct = parsed.lifeUsedPercent.coerceIn(
                        0,
                        100
                    )
                    val remainingDays = max(0L, ((totalMonths * 30.4375) * (1.0 - pct / 100.0)).roundToLong())
                    val tasks = parsed.dailyPlan.take(5).mapIndexed { idx, t ->
                        AnalyzerDailyTask(
                            id = "task-${UUID.randomUUID().toString().take(6)}-$idx",
                            title = t.title.trim().ifEmpty { "Quick care check" },
                            frequency = t.frequency.trim().replaceFirstChar { it.uppercase() }
                                .takeIf { it in listOf("Daily", "Weekly", "Monthly") } ?: "Daily",
                            tip = t.tip.trim()
                        )
                    }
                    val record = AnalyzedProductRecord(
                        id = recordId,
                        productName = productName.trim(),
                        categoryLabel = categoryLabel.trim(),
                        brand = brand?.trim()?.ifEmpty { null },
                        ageMonths = ageMonths.coerceAtLeast(0),
                        estimatedTotalMonths = totalMonths,
                        estimatedRemainingDays = remainingDays,
                        lifeUsedPercent = pct,
                        confidenceNote = parsed.confidenceNote.trim()
                            .ifEmpty { "Estimated from your usage intensity and product age." },
                        answers = answers,
                        dailyPlan = tasks,
                        poweredByAi = true,
                        lastAnalyzedIso = nowIso
                    )
                    return@withContext AnalysisPlanResult(
                        record = record,
                        learnedHint = parsed.learnedHint.trim().takeIf { it.isNotEmpty() },
                        poweredByAi = true,
                        note = "Plan generated with Gemini AI."
                    )
                }
            }
        }

        val fallback = buildFallbackPlan(
            recordId = recordId,
            productName = productName,
            categoryLabel = categoryLabel,
            brand = brand,
            ageMonths = ageMonths,
            answers = answers,
            usageProfile = usageProfile,
            nowIso = nowIso
        )
        val note = if (cleanKey.isEmpty()) {
            "Offline estimate saved — add a Gemini API key in Settings for personalized AI plans."
        } else {
            "Gemini was unreachable — saved smart offline estimate."
        }
        AnalysisPlanResult(
            record = fallback.first,
            learnedHint = fallback.second,
            poweredByAi = false,
            note = note
        )
    }

    private fun callGemini(prompt: String, apiKey: String): String? {
        val body = buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", prompt) })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("responseMimeType", "application/json")
                put("temperature", 0.35)
            })
        }.toString()

        for (model in MODELS) {
            val result = runCatching {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12_000
                    readTimeout = 20_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("x-goog-api-key", apiKey)
                }
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use(BufferedReader::readText) }.orEmpty()
                conn.disconnect()
                if (code !in 200..299) return@runCatching null

                val root = json.parseToJsonElement(raw).jsonObject
                val candidates = root["candidates"]?.jsonArray ?: return@runCatching null
                val parts = candidates.firstOrNull()?.jsonObject
                    ?.get("content")?.jsonObject
                    ?.get("parts")?.jsonArray ?: return@runCatching null
                parts.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            }.getOrNull()

            if (!result.isNullOrBlank()) return result
        }
        return null
    }

    private fun stripJsonFences(raw: String): String {
        val trimmed = raw.trim()
        return trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    /** Public for unit tests and offline mode. */
    fun buildFallbackQuestions(
        categoryLabel: String,
        usageProfile: UsagePatternProfile
    ): List<AnalyzerQuestion> {
        val cat = categoryLabel.lowercase()
        val hasHighIntensityHint = usageProfile.learnedHints.any { it.contains("heavy", ignoreCase = true) }

        val q1 = when {
            cat.contains("ac") -> AnalyzerQuestion(
                "usage",
                "How many hours does it run daily?",
                listOf("Under 4 hrs", "4–8 hrs", "8–12 hrs", "12+ hrs")
            )
            cat.contains("phone") || cat.contains("laptop") -> AnalyzerQuestion(
                "usage",
                "How heavy is your daily usage?",
                listOf("Light calls/docs", "Balanced daily", "Heavy gaming/video", "Always plugged in")
            )
            cat.contains("ro") -> AnalyzerQuestion(
                "usage",
                "What's your water source?",
                listOf("Municipal / Soft", "Mixed / Moderate", "Borewell / Hard")
            )
            cat.contains("washer") -> AnalyzerQuestion(
                "usage",
                "How often do you run a wash?",
                listOf("2–3 times/week", "Almost daily", "Multiple loads/day")
            )
            cat.contains("shoe") || cat.contains("bottle") || cat.contains("toothbrush") -> AnalyzerQuestion(
                "usage",
                "How intensely do you use it?",
                listOf("Light / occasional", "Every single day", "Rough / outdoor heavy")
            )
            else -> AnalyzerQuestion(
                "usage",
                "How often do you use it?",
                listOf("Light (few hrs/wk)", "Balanced daily", "Heavy every day")
            )
        }

        val q2 = when {
            cat.contains("ac") || cat.contains("fridge") || cat.contains("geyser") || cat.contains("ro") ->
                AnalyzerQuestion(
                    "env",
                    "What are local conditions like?",
                    listOf("Clean & mild", "Dusty / coastal", "Very hot / hard water")
                )
            cat.contains("phone") || cat.contains("laptop") || cat.contains("earbud") ->
                AnalyzerQuestion(
                    "env",
                    "How do you usually charge it?",
                    listOf("20%–80% habit", "Overnight to 100%", "Fast-charge to 0–100%")
                )
            cat.contains("shoe") -> AnalyzerQuestion(
                "env",
                "Where do you wear them most?",
                listOf("Indoors / gym", "City walking", "Wet / rough terrain")
            )
            else -> AnalyzerQuestion(
                "env",
                "Where is it kept or used?",
                listOf("Dry indoor spot", "Humid / dusty area", "Outdoors / travel")
            )
        }

        val q3 = if (hasHighIntensityHint) {
            AnalyzerQuestion(
                "care",
                "Last time you gave it a quick check/clean?",
                listOf("This week", "1–3 months ago", "Never / rarely")
            )
        } else {
            AnalyzerQuestion(
                "care",
                "How do you maintain it today?",
                listOf("Regular cleaning", "Only when issues pop", "Haven't started yet")
            )
        }

        return listOf(q1, q2, q3)
    }

    /** Public for unit tests and offline mode. */
    fun buildFallbackPlan(
        recordId: String,
        productName: String,
        categoryLabel: String,
        brand: String?,
        ageMonths: Int,
        answers: List<AnalyzerAnswer>,
        usageProfile: UsagePatternProfile,
        nowIso: String = DateUtilsIst.nowIso()
    ): Pair<AnalyzedProductRecord, String> {
        val cat = categoryLabel.lowercase()
        val baseMonths = when {
            cat.contains("ac") -> 114
            cat.contains("fridge") -> 120
            cat.contains("washer") -> 96
            cat.contains("ro") -> 72
            cat.contains("geyser") -> 96
            cat.contains("mixer") -> 60
            cat.contains("phone") -> 42
            cat.contains("laptop") -> 54
            cat.contains("earbud") -> 30
            cat.contains("water bottle") || cat.contains("bottle") -> 24
            cat.contains("shoe") -> 18
            cat.contains("toothbrush") -> 4
            else -> 48
        }

        val joined = answers.joinToString(" ") { it.selectedOption.lowercase() }
        var factor = 1.0
        var hintStyle = "balanced"
        if (listOf("12+", "heavy", "multiple", "rough", "always plugged").any { it in joined }) {
            factor -= 0.18
            hintStyle = "heavy"
        } else if (listOf("light", "under 4", "2–3", "indoor", "soft").any { it in joined }) {
            factor += 0.10
            hintStyle = "light"
        }
        if (listOf("hard water", "dusty", "coastal", "wet", "very hot", "0–100").any { it in joined }) {
            factor -= 0.12
        }
        if (listOf("regular", "this week", "20%–80%").any { it in joined }) {
            factor += 0.08
        } else if (listOf("never", "rarely", "haven't").any { it in joined }) {
            factor -= 0.08
        }
        if (usageProfile.totalCheckIns >= 8) factor += 0.04

        val totalMonths = (baseMonths * factor).roundToInt().coerceIn(3, 180)
        val safeAge = ageMonths.coerceAtLeast(0)
        val lifeUsedPercent = ((safeAge.toDouble() / totalMonths) * 100.0).roundToInt().coerceIn(0, 100)
        val remainingDays = max(0L, ((totalMonths - safeAge) * 30.4375).roundToLong())

        val tasks = when {
            cat.contains("ac") -> listOf(
                task("Use 24°C eco mode", "Daily", "Reduces compressor strain & electricity spikes."),
                task("Rinse indoor dust filter", "Weekly", "Prevents coil choke and keeps cooling crisp."),
                task("Inspect outdoor condenser vents", "Monthly", "Clear leaves and dust for airflow.")
            )
            cat.contains("phone") || cat.contains("laptop") -> listOf(
                task("Keep charge between 20–80%", "Daily", "Slows lithium battery cycle aging."),
                task("Wipe ports & cooling vents", "Weekly", "Avoids lint buildup and thermal throttling."),
                task("Check battery health & storage", "Monthly", "Catch drain early while under warranty.")
            )
            cat.contains("ro") -> listOf(
                task("Flush first glass after idle", "Daily", "Clears standing water in dispenser tap."),
                task("Wipe tank & spout exterior", "Weekly", "Prevents bacterial film around outlet."),
                task("Check TDS & flow speed", "Monthly", "Slow flow warns before filter failure.")
            )
            cat.contains("fridge") -> listOf(
                task("Keep door gasket wiped dry", "Weekly", "Tight seal stops compressor overwork."),
                task("Avoid packing vents inside", "Daily", "Even cold airflow extends shelf & motor life."),
                task("Vacuum rear condenser coils", "Monthly", "Dusty coils raise heat and wear.")
            )
            cat.contains("washer") -> listOf(
                task("Leave door ajar after wash", "Daily", "Dries drum seal to prevent mould odour."),
                task("Clean lint & coin trap", "Weekly", "Protects drain pump from jam burnouts."),
                task("Run hot tub-clean cycle", "Monthly", "Clears hard-water scale from drum.")
            )
            cat.contains("earbud") -> listOf(
                task("Wipe mesh tips dry", "Daily", "Prevents sweat/wax blocking audio drivers."),
                task("Keep case topped over 20%", "Weekly", "Avoids deep-discharge battery degradation."),
                task("Clean charging pogo pins", "Monthly", "Stops uneven single-bud drain.")
            )
            cat.contains("bottle") -> listOf(
                task("Rinse & air-dry open", "Daily", "Prevents odour and gasket slime."),
                task("Deep-scrub cap silicone ring", "Weekly", "Warm water + mild soap keeps seal fresh.")
            )
            cat.contains("shoe") -> listOf(
                task("Air out after every wear", "Daily", "Evaporates sweat so midsole rebounds."),
                task("Brush outsole & upper dust", "Weekly", "Prevents grit from cracking fabric."),
                task("Check heel tread wear", "Monthly", "Spot uneven wear before joint fatigue.")
            )
            cat.contains("toothbrush") -> listOf(
                task("Rinse bristles & stand upright", "Daily", "Lets brush dry fast between uses."),
                task("Check bristle flare", "Monthly", "Replace once tips bend outward.")
            )
            else -> listOf(
                task("Quick end-of-day wipe", "Daily", "Removes dust, sweat, and surface grime."),
                task("Check wear spots or noise", "Weekly", "Catch loose parts before they break."),
                task("Log any performance dip", "Monthly", "Helps decide checkup or early replacement.")
            )
        }

        val hint = "${categoryLabel.trim()}: $hintStyle usage pattern"
        val confidence = "Based on ~$baseMonths mo typical life adjusted for $hintStyle usage & care habits."
        val record = AnalyzedProductRecord(
            id = recordId,
            productName = productName.trim(),
            categoryLabel = categoryLabel.trim(),
            brand = brand?.trim()?.ifEmpty { null },
            ageMonths = safeAge,
            estimatedTotalMonths = totalMonths,
            estimatedRemainingDays = remainingDays,
            lifeUsedPercent = lifeUsedPercent,
            confidenceNote = confidence,
            answers = answers,
            dailyPlan = tasks,
            poweredByAi = false,
            lastAnalyzedIso = nowIso
        )
        return record to hint
    }

    private fun task(title: String, frequency: String, tip: String) = AnalyzerDailyTask(
        id = "task-${UUID.randomUUID().toString().take(8)}",
        title = title,
        frequency = frequency,
        tip = tip
    )
}
