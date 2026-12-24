package `in`.billsafe.app.core

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
enum class RequestedRemedy(val label: String) {
    REPAIR("Free repair"),
    REPLACEMENT("Replacement"),
    REFUND("Full refund")
}

enum class CommissionLevel(val shortLabel: String) {
    DISTRICT("DCDRC"),
    STATE("SCDRC"),
    NATIONAL("NCDRC")
}

data class CpaJurisdictionResult(
    val considerationPaidPaise: Long,
    val level: CommissionLevel,
    val commissionName: String,
    val slabLabel: String,
    val filingFeePaise: Long,
    val filingFeeLabel: String,
    val portalUrl: String,
    val limitationYears: Int,
    val notes: List<String>,
    val lastVerified: String
)

data class EscalationStep(
    val step: Int,
    val stageKey: String,
    val title: String,
    val waitDays: Int,
    val channel: String,
    val summary: String,
    val checklist: List<String>
)

@Serializable
private data class SharedJurisdictionSlab(
    val level: String,
    val maxPaise: Long? = null,
    val commissionName: String,
    val slabLabel: String
)

@Serializable
private data class SharedFilingFeeSlab(
    val maxPaise: Long? = null,
    val feePaise: Long
)

@Serializable
private data class SharedEscalationStep(
    val step: Int,
    val stage: String,
    val title: String,
    val waitDays: Int,
    val channel: String,
    val summary: String,
    val checklist: List<String>
)

@Serializable
private data class SharedCpaRulesPayload(
    val lastVerified: String,
    val portalUrl: String,
    val portalName: String = "e-Jagriti Portal",
    val sourceLabel: String = "Consumer Protection Act, 2019 & e-Jagriti Portal",
    val sourceUrl: String = "https://e-jagriti.gov.in",
    val feeVerificationNote: String = "",
    val limitationYears: Int = 2,
    val jurisdictionSlabs: List<SharedJurisdictionSlab>,
    val filingFeeSlabs: List<SharedFilingFeeSlab>,
    val notes: List<String>,
    val escalationLadder: List<SharedEscalationStep>
)

/**
 * Loads CPA 2019 jurisdiction slabs, filing fees, and escalation steps from the shared JSON asset
 * synced from `packages/core/data/cpa2019Rules.json` (single source of truth for web and Android).
 */
object Cpa2019Engine {
    private const val ASSET_PATH = "shared/cpa2019Rules.json"
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var loadedPayload: SharedCpaRulesPayload? = null

    val LAST_VERIFIED: String
        get() = ensureLoaded().lastVerified

    val ESCALATION_LADDER: List<EscalationStep>
        get() = ensureLoaded().escalationLadder.map { s ->
            EscalationStep(
                step = s.step,
                stageKey = s.stage.uppercase(),
                title = s.title,
                waitDays = s.waitDays,
                channel = s.channel,
                summary = s.summary,
                checklist = s.checklist
            )
        }

    fun init(context: Context) {
        if (loadedPayload != null) return
        val raw = context.assets.open(ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
        loadedPayload = json.decodeFromString(SharedCpaRulesPayload.serializer(), raw)
    }

    fun initFromJson(rawJson: String) {
        loadedPayload = json.decodeFromString(SharedCpaRulesPayload.serializer(), rawJson)
    }

    private fun ensureLoaded(): SharedCpaRulesPayload {
        loadedPayload?.let { return it }
        val candidates = listOf(
            File("src/main/assets/$ASSET_PATH"),
            File("app/src/main/assets/$ASSET_PATH"),
            File("apps/android/app/src/main/assets/$ASSET_PATH")
        )
        val file = candidates.firstOrNull { it.isFile }
        if (file != null) {
            val parsed = json.decodeFromString(
                SharedCpaRulesPayload.serializer(),
                file.readText(Charsets.UTF_8)
            )
            loadedPayload = parsed
            return parsed
        }
        error("Cpa2019Engine.init(context) must be called before accessing CPA rules on Android.")
    }

    fun calculateJurisdiction(considerationPaidPaise: Long): CpaJurisdictionResult {
        val data = ensureLoaded()
        val safe = considerationPaidPaise.coerceAtLeast(0L)
        val jSlab = data.jurisdictionSlabs.firstOrNull { it.maxPaise == null || safe <= it.maxPaise }
            ?: data.jurisdictionSlabs.last()
        val feeSlab = data.filingFeeSlabs.firstOrNull { it.maxPaise == null || safe <= it.maxPaise }
            ?: data.filingFeeSlabs.last()

        val level = when (jSlab.level.lowercase()) {
            "state" -> CommissionLevel.STATE
            "national" -> CommissionLevel.NATIONAL
            else -> CommissionLevel.DISTRICT
        }

        val filingFeePaise = feeSlab.feePaise
        val filingFeeLabel = if (filingFeePaise == 0L) {
            "NIL (Free up to Rs. 5 lakh)"
        } else {
            MoneyFormat.formatInrPlainFromPaise(filingFeePaise)
        }

        return CpaJurisdictionResult(
            considerationPaidPaise = safe,
            level = level,
            commissionName = jSlab.commissionName,
            slabLabel = jSlab.slabLabel,
            filingFeePaise = filingFeePaise,
            filingFeeLabel = filingFeeLabel,
            portalUrl = data.portalUrl,
            limitationYears = data.limitationYears,
            notes = buildList {
                add("Source: ${data.sourceLabel} (last recorded ${data.lastVerified}).")
                if (data.feeVerificationNote.isNotBlank()) add(data.feeVerificationNote)
                addAll(data.notes)
            },
            lastVerified = data.lastVerified
        )
    }
}
