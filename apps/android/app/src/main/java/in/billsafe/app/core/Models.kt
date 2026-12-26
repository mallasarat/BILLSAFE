package `in`.billsafe.app.core

import kotlinx.serialization.Serializable

@Serializable
enum class AssetCategory(val wireName: String) {
    AC("ac"),
    REFRIGERATOR("refrigerator"),
    WASHING_MACHINE("washing_machine"),
    RO_PURIFIER("ro_purifier"),
    WATER_HEATER("water_heater"),
    TV("tv"),
    SMARTPHONE("smartphone"),
    LAPTOP("laptop"),
    TABLET("tablet"),
    INVERTER_BATTERY("inverter_battery"),
    TYRES("tyres"),
    VEHICLE("vehicle"),
    AUDIO("audio"),
    MICROWAVE("microwave"),
    OTHER("other");

    companion object {
        fun fromWire(value: String): AssetCategory =
            entries.firstOrNull { it.wireName == value.lowercase() } ?: OTHER
    }
}

@Serializable
enum class IngestSource { EMAIL, SHARE, UPLOAD, CAMERA }

@Serializable
enum class AttachmentKind { INVOICE, WARRANTY, SERVICE_BILL, PHOTO }

@Serializable
enum class LifecycleKind { WARRANTY, EXTENDED_WARRANTY_CUTOFF, RETURN_WINDOW, COMPLAINT_REPLY, MAINTENANCE, CONSUMABLE, INSURANCE }

@Serializable
data class AssetRecord(
    val id: String,
    val name: String,
    val brand: String? = null,
    val category: AssetCategory = AssetCategory.OTHER,
    val sellerName: String? = null,
    val invoiceNumber: String? = null,
    val duplicateKey: String? = null,
    val gstin: String? = null,
    val gstinValid: Boolean = false,
    val purchaseDate: String? = null, // YYYY-MM-DD
    val amountPaise: Long = 0L,
    val warrantyMonths: Int = 12,
    val warrantyExpiresOn: String? = null, // YYYY-MM-DD
    val expectedLifespanMonths: Int = 60,
    val serialNumber: String? = null,
    val ingestSource: IngestSource = IngestSource.UPLOAD,
    val notes: String? = null,
    val createdAtIso: String,
    val lastLifecycleAlertPercent: Int = 0, // 0, 75, 85, 95 alert milestone dedupe
    val updatedAtMs: Long = 0L,
    val version: Long = 1L
)

@Serializable
data class AttachmentRecord(
    val id: String,
    val assetId: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val kind: AttachmentKind = AttachmentKind.INVOICE,
    val localPath: String? = null,
    val storagePath: String? = null, // Supabase Storage path: {user_id}/{assetId}/{attId}-{file}
    val createdAtIso: String,
    val updatedAtMs: Long = 0L,
    val version: Long = 1L
)

@Serializable
data class LifecycleRecord(
    val id: String,
    val assetId: String? = null,
    val kind: LifecycleKind,
    val title: String,
    val dueDate: String, // YYYY-MM-DD
    val repeatIntervalDays: Int? = null,
    val lastCompletedAtIso: String? = null,
    val remindDays: List<Int> = listOf(60, 30, 14, 7, 1),
    val doneAtIso: String? = null,
    val lastNotifiedDate: String? = null, // YYYY-MM-DD dedupe guard
    val snoozedUntilDate: String? = null, // YYYY-MM-DD when user taps Snooze
    val updatedAtMs: Long = 0L,
    val version: Long = 1L
)

// ==================== Standalone Daily-Use Product Analyzer ====================

@Serializable
data class AnalyzerQuestion(
    val id: String,
    val prompt: String,
    val options: List<String>
)

@Serializable
data class AnalyzerAnswer(
    val question: String,
    val selectedOption: String
)

@Serializable
data class AnalyzerDailyTask(
    val id: String,
    val title: String,
    val frequency: String = "Daily", // Daily, Weekly, Monthly
    val tip: String = "",
    val completedDates: List<String> = emptyList(), // YYYY-MM-DD
    val skippedCount: Int = 0
)

@Serializable
data class UsagePatternProfile(
    val usageIntensity: String = "Balanced", // Light, Balanced, Heavy
    val environmentNote: String = "Home / Indoor",
    val totalCheckIns: Int = 0,
    val totalSkips: Int = 0,
    val learnedHints: List<String> = emptyList(),
    val analyzedCategories: List<String> = emptyList(),
    val lastUpdatedIso: String? = null
)

@Serializable
data class AnalyzedProductRecord(
    val id: String,
    val productName: String,
    val categoryLabel: String, // Daily-use label (e.g., "AC", "Phone", "Water Bottle", "Shoes")
    val brand: String? = null,
    val ageMonths: Int = 0,
    val estimatedTotalMonths: Int,
    val estimatedRemainingDays: Long,
    val lifeUsedPercent: Int, // 0..100
    val confidenceNote: String,
    val answers: List<AnalyzerAnswer> = emptyList(),
    val dailyPlan: List<AnalyzerDailyTask> = emptyList(),
    val poweredByAi: Boolean = false,
    val lastAnalyzedIso: String,
    val lastLifecycleAlertPercent: Int = 0, // 0, 75, 85, 95
    val lastDailyNudgeDate: String? = null,
    val lastCheckInDate: String? = null,
    val updatedAtMs: Long = 0L,
    val version: Long = 1L
)

@Serializable
enum class ClaimStage { SELLER, BRAND, NCH, EJAGRITI, RESOLVED }

@Serializable
enum class ClaimRemedy { REPAIR, REPLACEMENT, REFUND }

@Serializable
data class ClaimTimelineEntry(
    val date: String,
    val note: String
)

@Serializable
data class ClaimRecord(
    val id: String,
    val assetId: String,
    val stage: ClaimStage = ClaimStage.SELLER,
    val tier: String = "free",
    val defectSummary: String = "",
    val priorTicketId: String? = null,
    val contactDate: String? = null, // YYYY-MM-DD user-entered
    val replyDueDate: String? = null, // YYYY-MM-DD user-entered promised reply date
    val notes: String = "",
    val requestedRemedy: ClaimRemedy = ClaimRemedy.REPAIR,
    val timeline: List<ClaimTimelineEntry> = emptyList(),
    val createdAtIso: String,
    val updatedAtMs: Long = 0L,
    val version: Long = 1L
)

@Serializable
data class TombstoneEntry(
    val collection: String,
    val id: String,
    val updatedAtMs: Long,
    val deletedAtMs: Long,
    val version: Long
)

@Serializable
data class UserProfile(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val inboundEmailToken: String? = null,
    val emailReminders: Boolean = true,
    val pushReminders: Boolean = false,
    val localPushReminders: Boolean = true,
    val defaultRemindDays: List<Int> = listOf(60, 30, 14, 7, 1),
    val timezone: String = "Asia/Kolkata"
)

@Serializable
data class VaultState(
    val schemaVersion: Int = 2,
    val ownerUid: String? = null,
    val profile: UserProfile = UserProfile(),
    val assets: List<AssetRecord> = emptyList(),
    val attachments: List<AttachmentRecord> = emptyList(),
    val lifecycles: List<LifecycleRecord> = emptyList(),
    val claims: List<ClaimRecord> = emptyList(),
    val analyzedProducts: List<AnalyzedProductRecord> = emptyList(),
    val tombstones: List<TombstoneEntry> = emptyList(),
    val usageProfile: UsagePatternProfile = UsagePatternProfile(),
    val lastUpdatedIso: String? = null
)
