package `in`.billsafe.app.data

import android.content.Context
import `in`.billsafe.app.core.AnalyzerFollowUpAnswer
import `in`.billsafe.app.core.AnalyzerRequestPayload
import `in`.billsafe.app.core.SafetyAssessment
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class SavedAnalyzerDraft(
    val category: String = "AC",
    val brand: String = "",
    val model: String = "",
    val ageMonthsText: String = "",
    val problemDescription: String = "",
    val faultyPart: String = "",
    val repairQuoteText: String = "",
    val replacementPriceText: String = "",
    val followUpAnswers: List<AnalyzerFollowUpAnswer> = emptyList()
)

@Serializable
data class SavedAnalyzerAnswer(
    val savedAtIso: String,
    val request: AnalyzerRequestPayload,
    val safety: SafetyAssessment,
    val summaryHeadline: String,
    val nextStep: String
)

/**
 * Keeps the user's typed Analyzer draft and last saved answer strictly on-device
 * so offline errors never wipe typed input and the last saved answer remains viewable with its date.
 * Never logs chat content.
 */
class AnalyzerCacheStore(context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val dir = File(context.filesDir, "analyzer_cache").apply { mkdirs() }
    private val draftFile = File(dir, "draft.json")
    private val lastAnswerFile = File(dir, "last_answer.json")

    fun loadDraft(): SavedAnalyzerDraft =
        runCatching {
            if (draftFile.exists()) json.decodeFromString<SavedAnalyzerDraft>(draftFile.readText())
            else SavedAnalyzerDraft()
        }.getOrDefault(SavedAnalyzerDraft())

    fun saveDraft(draft: SavedAnalyzerDraft) {
        runCatching {
            draftFile.writeText(json.encodeToString(draft))
        }
    }

    fun clearDraft() {
        runCatching { draftFile.delete() }
    }

    fun loadLastAnswer(): SavedAnalyzerAnswer? =
        runCatching {
            if (lastAnswerFile.exists()) json.decodeFromString<SavedAnalyzerAnswer>(lastAnswerFile.readText())
            else null
        }.getOrNull()

    fun saveLastAnswer(answer: SavedAnalyzerAnswer) {
        runCatching {
            lastAnswerFile.writeText(json.encodeToString(answer))
        }
    }
}
