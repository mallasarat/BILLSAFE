package `in`.billsafe.app.data

import `in`.billsafe.app.core.AnalyzerAnswer
import `in`.billsafe.app.core.AnalyzerDailyTask
import `in`.billsafe.app.core.AnalyzedProductRecord
import `in`.billsafe.app.core.AssetCategory
import `in`.billsafe.app.core.AssetRecord
import `in`.billsafe.app.core.AttachmentKind
import `in`.billsafe.app.core.AttachmentRecord
import `in`.billsafe.app.core.ClaimRecord
import `in`.billsafe.app.core.ClaimRemedy
import `in`.billsafe.app.core.ClaimStage
import `in`.billsafe.app.core.ClaimTimelineEntry
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.IngestSource
import `in`.billsafe.app.core.LifecycleKind
import `in`.billsafe.app.core.LifecycleRecord
import `in`.billsafe.app.core.TombstoneEntry
import `in`.billsafe.app.core.UsagePatternProfile
import `in`.billsafe.app.core.UserProfile
import `in`.billsafe.app.core.VaultState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.security.SecureRandom
import java.time.Instant
import java.time.OffsetDateTime

data class OwnerGuardOutcome(
    val canUploadLocal: Boolean,
    val reason: String? = null
)

data class V2MergeResult<T>(
    val activeRecords: List<T>,
    val tombstones: List<TombstoneEntry>,
    val docsToPush: List<Map<String, Any?>>
)

/**
 * Pure Kotlin conflict resolution & owner-guard helpers matching `@billsafe/core` vaultSchema.ts.
 * Kept Android-free so JUnit tests exercise exact production sync semantics.
 */
object VaultV2SyncLogic {
    const val SCHEMA_VERSION = 2
    const val COL_USERS = "users"
    const val SUB_ASSETS = "assets"
    const val SUB_ATTACHMENTS = "attachments"
    const val SUB_LIFECYCLES = "lifecycles"
    const val SUB_CLAIMS = "claims"
    const val SUB_ANALYZED_PRODUCTS = "analyzed_products"

    fun generateInboundToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        val hex = bytes.joinToString("") { "%02x".format(it) }
        return "bs-$hex"
    }

    /** Prevents one user's local vault records from ever uploading into a different user's account. */
    fun checkOwnerGuard(
        localOwnerUid: String?,
        activeUid: String,
        localRecordCount: Int
    ): OwnerGuardOutcome {
        if (activeUid.isBlank()) {
            return OwnerGuardOutcome(false, "No signed-in account.")
        }
        if (localRecordCount == 0) {
            return OwnerGuardOutcome(true)
        }
        if (localOwnerUid.isNullOrBlank()) {
            return OwnerGuardOutcome(
                false,
                "Local vault has records without an owner ID; upload blocked to prevent cross-account mixing."
            )
        }
        if (localOwnerUid != activeUid) {
            return OwnerGuardOutcome(
                false,
                "Local vault belongs to a different account; switched cleanly without uploading its data."
            )
        }
        return OwnerGuardOutcome(true)
    }

    fun totalRecordCount(state: VaultState): Int =
        state.assets.size + state.attachments.size + state.lifecycles.size +
            state.claims.size + state.analyzedProducts.size

    /**
     * Deterministic LWW comparison with tombstone dominance:
     * returns positive if `local` wins, negative if `remote` wins, 0 if identical.
     */
    fun compareRecordVersions(
        localUpdatedAtMs: Long,
        localVersion: Long,
        localDeleted: Boolean,
        remoteUpdatedAtMs: Long,
        remoteVersion: Long,
        remoteDeleted: Boolean
    ): Int {
        if (localUpdatedAtMs != remoteUpdatedAtMs) {
            return if (localUpdatedAtMs > remoteUpdatedAtMs) 1 else -1
        }
        if (localVersion != remoteVersion) {
            return if (localVersion > remoteVersion) 1 else -1
        }
        if (localDeleted != remoteDeleted) {
            return if (localDeleted) 1 else -1
        }
        return 0
    }

    fun mergeByMeta(
        collection: String,
        localActive: Map<String, Pair<Long, Long>>, // id -> (updatedAtMs, version)
        localTombstones: List<TombstoneEntry>,
        remoteDocs: Map<String, Triple<Long, Long, Long?>> // id -> (updatedAtMs, version, deletedAtMs)
    ): Triple<Set<String>, List<TombstoneEntry>, Set<String>> {
        val localTombs = localTombstones.filter { it.collection == collection }.associateBy { it.id }
        val allIds = localActive.keys + localTombs.keys + remoteDocs.keys

        val winningActiveIds = linkedSetOf<String>()
        val winningTombs = mutableListOf<TombstoneEntry>()
        val localWinsIds = linkedSetOf<String>()

        for (id in allIds) {
            val lAct = localActive[id]
            val lTomb = localTombstones.firstOrNull { it.collection == collection && it.id == id }
            val r = remoteDocs[id]

            val localEntry: Triple<Long, Long, Long?>? = when {
                lAct != null && lTomb != null -> {
                    val cmp = compareRecordVersions(lAct.first, lAct.second, false, lTomb.updatedAtMs, lTomb.version, true)
                    if (cmp > 0) Triple(lAct.first, lAct.second, null) else Triple(lTomb.updatedAtMs, lTomb.version, lTomb.deletedAtMs)
                }
                lAct != null -> Triple(lAct.first, lAct.second, null)
                lTomb != null -> Triple(lTomb.updatedAtMs, lTomb.version, lTomb.deletedAtMs)
                else -> null
            }

            if (localEntry != null && r == null) {
                localWinsIds.add(id)
                if (localEntry.third != null) {
                    winningTombs.add(TombstoneEntry(collection, id, localEntry.first, localEntry.third!!, localEntry.second))
                } else {
                    winningActiveIds.add(id)
                }
            } else if (localEntry == null && r != null) {
                if (r.third != null) {
                    winningTombs.add(TombstoneEntry(collection, id, r.first, r.third!!, r.second))
                } else {
                    winningActiveIds.add(id)
                }
            } else if (localEntry != null && r != null) {
                val cmp = compareRecordVersions(
                    localEntry.first, localEntry.second, localEntry.third != null,
                    r.first, r.second, r.third != null
                )
                if (cmp > 0) {
                    localWinsIds.add(id)
                    if (localEntry.third != null) {
                        winningTombs.add(TombstoneEntry(collection, id, localEntry.first, localEntry.third!!, localEntry.second))
                    } else {
                        winningActiveIds.add(id)
                    }
                } else {
                    if (r.third != null) {
                        winningTombs.add(TombstoneEntry(collection, id, r.first, r.third!!, r.second))
                    } else {
                        winningActiveIds.add(id)
                    }
                }
            }
        }
        return Triple(winningActiveIds, winningTombs, localWinsIds)
    }

    private val legacyJson = Json { ignoreUnknownKeys = true; isLenient = true }

    data class LegacyMigrationResult(
        val state: VaultState,
        val warnings: List<String>
    )

    /**
     * Non-destructively parses and merges legacy Android `vault_states/{uid}` (camelCase)
     * and Web `web_vault_states/{uid}` (snake_case) JSON blobs with `localSeed`.
     * Never throws on corrupt JSON; records warnings instead.
     */
    fun parseAndMergeLegacyJson(
        uid: String,
        androidStateJson: String?,
        webStateJson: String?,
        localSeed: VaultState,
        emailFallback: String = "",
        nowMs: Long = System.currentTimeMillis()
    ): LegacyMigrationResult {
        val warnings = mutableListOf<String>()
        val assetsById = linkedMapOf<String, AssetRecord>()
        val attsById = linkedMapOf<String, AttachmentRecord>()
        val lcsById = linkedMapOf<String, LifecycleRecord>()
        val claimsById = linkedMapOf<String, ClaimRecord>()
        val prodsById = linkedMapOf<String, AnalyzedProductRecord>()
        var profile = localSeed.profile
        var usageProfile = localSeed.usageProfile

        fun putAsset(a: AssetRecord) {
            val existing = assetsById[a.id]
            if (existing == null || a.updatedAtMs > existing.updatedAtMs || (a.updatedAtMs == existing.updatedAtMs && a.version > existing.version)) {
                assetsById[a.id] = a
            }
        }
        fun putAtt(a: AttachmentRecord) {
            val existing = attsById[a.id]
            if (existing == null || a.updatedAtMs > existing.updatedAtMs) {
                attsById[a.id] = a.copy(localPath = a.localPath ?: existing?.localPath)
            }
        }
        fun putLc(l: LifecycleRecord) {
            val existing = lcsById[l.id]
            if (existing == null || l.updatedAtMs > existing.updatedAtMs) lcsById[l.id] = l
        }
        fun putClaim(c: ClaimRecord) {
            val existing = claimsById[c.id]
            if (existing == null || c.updatedAtMs > existing.updatedAtMs) claimsById[c.id] = c
        }
        fun putProd(p: AnalyzedProductRecord) {
            val existing = prodsById[p.id]
            if (existing == null || p.updatedAtMs > existing.updatedAtMs) prodsById[p.id] = p
        }

        // Seed from safe local state first
        localSeed.assets.forEach(::putAsset)
        localSeed.attachments.forEach(::putAtt)
        localSeed.lifecycles.forEach(::putLc)
        localSeed.claims.forEach(::putClaim)
        localSeed.analyzedProducts.forEach(::putProd)

        // 1. Parse Android legacy camelCase VaultState
        if (!androidStateJson.isNullOrBlank()) {
            try {
                val parsed = legacyJson.decodeFromString<VaultState>(androidStateJson)
                parsed.assets.forEach { putAsset(it.copy(updatedAtMs = if (it.updatedAtMs > 0L) it.updatedAtMs else parseIsoMs(it.createdAtIso, nowMs))) }
                parsed.attachments.forEach { putAtt(it.copy(updatedAtMs = if (it.updatedAtMs > 0L) it.updatedAtMs else parseIsoMs(it.createdAtIso, nowMs))) }
                parsed.lifecycles.forEach { putLc(it.copy(updatedAtMs = if (it.updatedAtMs > 0L) it.updatedAtMs else nowMs)) }
                parsed.claims.forEach { putClaim(it.copy(updatedAtMs = if (it.updatedAtMs > 0L) it.updatedAtMs else parseIsoMs(it.createdAtIso, nowMs))) }
                parsed.analyzedProducts.forEach { putProd(it.copy(updatedAtMs = if (it.updatedAtMs > 0L) it.updatedAtMs else parseIsoMs(it.lastAnalyzedIso, nowMs))) }
                if (profile.name.isBlank() && parsed.profile.name.isNotBlank()) profile = profile.copy(name = parsed.profile.name)
                if (profile.phone.isBlank() && parsed.profile.phone.isNotBlank()) profile = profile.copy(phone = parsed.profile.phone)
                if (profile.email.isBlank() && parsed.profile.email.isNotBlank()) profile = profile.copy(email = parsed.profile.email)
                if (profile.inboundEmailToken.isNullOrBlank() && !parsed.profile.inboundEmailToken.isNullOrBlank()) {
                    profile = profile.copy(inboundEmailToken = parsed.profile.inboundEmailToken)
                }
                if (parsed.usageProfile.totalCheckIns > usageProfile.totalCheckIns) {
                    usageProfile = parsed.usageProfile
                }
            } catch (e: Exception) {
                warnings += "Skipped unreadable legacy Android vault_states JSON: ${e.message ?: "parse error"}"
            }
        }

        // 2. Parse Web legacy snake_case JSON
        if (!webStateJson.isNullOrBlank()) {
            try {
                val root = legacyJson.parseToJsonElement(webStateJson).jsonObject
                (root["profile"]?.asObjOrNull() ?: root["user"]?.asObjOrNull())?.let { u ->
                    val name = u.str("name")
                    val phone = u.str("phone")
                    val email = u.str("email")
                    val token = u.str("inbound_email_token") ?: u.str("inboundEmailToken")
                    if (profile.name.isBlank() && !name.isNullOrBlank()) profile = profile.copy(name = name)
                    if (profile.phone.isBlank() && !phone.isNullOrBlank()) profile = profile.copy(phone = phone)
                    if (profile.email.isBlank() && !email.isNullOrBlank()) profile = profile.copy(email = email)
                    if (profile.inboundEmailToken.isNullOrBlank() && !token.isNullOrBlank()) {
                        profile = profile.copy(inboundEmailToken = token)
                    }
                    val emailRem = u.bool("email_reminders") ?: u.bool("emailReminders")
                    val pushRem = u.bool("push_reminders") ?: u.bool("pushReminders")
                    if (emailRem != null) profile = profile.copy(emailReminders = emailRem)
                    if (pushRem != null) profile = profile.copy(pushReminders = pushRem)
                    val remindDays = u.intList("default_remind_days") ?: u.intList("defaultRemindDays")
                    if (!remindDays.isNullOrEmpty()) profile = profile.copy(defaultRemindDays = remindDays)
                    val timezone = u.str("timezone")
                    if (!timezone.isNullOrBlank()) profile = profile.copy(timezone = timezone)
                }

                root["assets"]?.asArrOrNull()?.forEach { el ->
                    val obj = el.asObjOrNull() ?: return@forEach
                    val id = obj.str("id") ?: return@forEach
                    val created = obj.str("created_at") ?: obj.str("createdAtIso") ?: DateUtilsIst.nowIso()
                    val ts = parseIsoMs(obj.str("updated_at") ?: created, nowMs)
                    val ingestStr = (obj.str("ingest_source") ?: obj.str("ingestSource") ?: "upload").uppercase()
                    putAsset(
                        AssetRecord(
                            id = id,
                            name = obj.str("name") ?: "Untitled item",
                            brand = obj.str("brand"),
                            category = AssetCategory.fromWire(obj.str("category").orEmpty()),
                            sellerName = obj.str("seller_name") ?: obj.str("sellerName"),
                            invoiceNumber = obj.str("invoice_number") ?: obj.str("invoiceNumber"),
                            duplicateKey = obj.str("duplicate_key") ?: obj.str("duplicateKey"),
                            gstin = obj.str("gstin"),
                            gstinValid = obj.bool("gstin_valid") ?: obj.bool("gstinValid") ?: false,
                            purchaseDate = obj.str("purchase_date") ?: obj.str("purchaseDate"),
                            amountPaise = obj.long("amount_paise") ?: obj.long("amountPaise") ?: 0L,
                            warrantyMonths = obj.int("warranty_months") ?: obj.int("warrantyMonths") ?: 12,
                            warrantyExpiresOn = obj.str("warranty_expires_on") ?: obj.str("warrantyExpiresOn"),
                            expectedLifespanMonths = obj.int("expected_lifespan_months") ?: obj.int("expectedLifespanMonths") ?: 60,
                            serialNumber = obj.str("serial_number") ?: obj.str("serialNumber"),
                            ingestSource = runCatching { IngestSource.valueOf(ingestStr) }.getOrDefault(IngestSource.UPLOAD),
                            notes = obj.str("notes"),
                            createdAtIso = created,
                            lastLifecycleAlertPercent = obj.int("last_lifecycle_alert_percent") ?: 0,
                            updatedAtMs = ts,
                            version = 1L
                        )
                    )
                }

                root["attachments"]?.asArrOrNull()?.forEach { el ->
                    val obj = el.asObjOrNull() ?: return@forEach
                    val id = obj.str("id") ?: return@forEach
                    val created = obj.str("created_at") ?: obj.str("createdAtIso") ?: DateUtilsIst.nowIso()
                    val ts = parseIsoMs(created, nowMs)
                    val kindStr = (obj.str("kind") ?: "invoice").uppercase()
                    putAtt(
                        AttachmentRecord(
                            id = id,
                            assetId = obj.str("asset_id") ?: obj.str("assetId") ?: "",
                            fileName = obj.str("file_name") ?: obj.str("fileName") ?: "invoice.bin",
                            mimeType = obj.str("mime_type") ?: obj.str("mimeType") ?: "application/octet-stream",
                            sizeBytes = obj.long("size_bytes") ?: obj.long("sizeBytes") ?: 0L,
                            kind = runCatching { AttachmentKind.valueOf(kindStr) }.getOrDefault(AttachmentKind.INVOICE),
                            localPath = null,
                            storagePath = obj.str("storage_path") ?: obj.str("storagePath"),
                            createdAtIso = created,
                            updatedAtMs = ts,
                            version = 1L
                        )
                    )
                }

                root["lifecycles"]?.asArrOrNull()?.forEach { el ->
                    val obj = el.asObjOrNull() ?: return@forEach
                    val id = obj.str("id") ?: return@forEach
                    val kindStr = (obj.str("kind") ?: "maintenance").uppercase()
                    putLc(
                        LifecycleRecord(
                            id = id,
                            assetId = obj.str("asset_id") ?: obj.str("assetId"),
                            kind = runCatching { LifecycleKind.valueOf(kindStr) }.getOrDefault(LifecycleKind.MAINTENANCE),
                            title = obj.str("title") ?: "Reminder",
                            dueDate = obj.str("due_date") ?: obj.str("dueDate") ?: "",
                            repeatIntervalDays = obj.int("repeat_interval_days") ?: obj.int("repeatIntervalDays"),
                            lastCompletedAtIso = obj.str("last_completed_at") ?: obj.str("lastCompletedAtIso"),
                            remindDays = obj.intList("remind_days") ?: obj.intList("remindDays") ?: listOf(30, 7, 1),
                            doneAtIso = obj.str("done_at") ?: obj.str("doneAtIso"),
                            lastNotifiedDate = obj.str("last_notified_date") ?: obj.str("lastNotifiedDate"),
                            updatedAtMs = nowMs,
                            version = 1L
                        )
                    )
                }

                root["claims"]?.asArrOrNull()?.forEach { el ->
                    val obj = el.asObjOrNull() ?: return@forEach
                    val id = obj.str("id") ?: return@forEach
                    val created = obj.str("created_at") ?: obj.str("createdAtIso") ?: DateUtilsIst.nowIso()
                    val ts = parseIsoMs(created, nowMs)
                    val stageStr = (obj.str("stage") ?: "seller").uppercase()
                    val remedyStr = (obj.str("requested_remedy") ?: obj.str("requestedRemedy") ?: "repair").uppercase()
                    val timeline = (obj["timeline"] ?: obj["timeline_json"])?.asArrOrNull()?.mapNotNull { tEl ->
                        val tObj = tEl.asObjOrNull() ?: return@mapNotNull null
                        ClaimTimelineEntry(
                            date = tObj.str("date").orEmpty(),
                            note = tObj.str("note").orEmpty()
                        )
                    } ?: emptyList()
                    putClaim(
                        ClaimRecord(
                            id = id,
                            assetId = obj.str("asset_id") ?: obj.str("assetId") ?: "",
                            stage = runCatching { ClaimStage.valueOf(stageStr) }.getOrDefault(ClaimStage.SELLER),
                            tier = obj.str("tier") ?: "free",
                            defectSummary = obj.str("defect_summary") ?: obj.str("defectSummary") ?: "",
                            priorTicketId = obj.str("prior_ticket_id") ?: obj.str("priorTicketId"),
                            requestedRemedy = runCatching { ClaimRemedy.valueOf(remedyStr) }.getOrDefault(ClaimRemedy.REPAIR),
                            timeline = timeline,
                            createdAtIso = created,
                            updatedAtMs = ts,
                            version = 1L
                        )
                    )
                }
            } catch (e: Exception) {
                warnings += "Skipped unreadable legacy web_vault_states JSON: ${e.message ?: "parse error"}"
            }
        }

        val finalProfile = profile.copy(
            email = profile.email.ifBlank { emailFallback },
            inboundEmailToken = profile.inboundEmailToken?.takeIf { it.isNotBlank() } ?: generateInboundToken()
        )
        return LegacyMigrationResult(
            state = VaultState(
                schemaVersion = SCHEMA_VERSION,
                ownerUid = uid,
                profile = finalProfile,
                assets = assetsById.values.toList(),
                attachments = attsById.values.toList(),
                lifecycles = lcsById.values.toList(),
                claims = claimsById.values.toList(),
                analyzedProducts = prodsById.values.toList(),
                tombstones = localSeed.tombstones,
                usageProfile = usageProfile,
                lastUpdatedIso = DateUtilsIst.nowIso()
            ),
            warnings = warnings
        )
    }

    private fun parseIsoMs(raw: String?, fallback: Long): Long =
        if (raw.isNullOrBlank()) fallback
        else runCatching { Instant.parse(raw).toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }
            .getOrDefault(fallback)

    private fun JsonElement.asObjOrNull(): JsonObject? = this as? JsonObject
    private fun JsonElement.asArrOrNull(): JsonArray? = this as? JsonArray
    private fun JsonObject.str(key: String): String? =
        this[key]?.let { if (it is kotlinx.serialization.json.JsonNull) null else it.jsonPrimitive.content }?.takeIf { it.isNotBlank() }
    private fun JsonObject.long(key: String): Long? = this[key]?.let { runCatching { it.jsonPrimitive.longOrNull }.getOrNull() }
    private fun JsonObject.int(key: String): Int? = this[key]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }
    private fun JsonObject.bool(key: String): Boolean? = this[key]?.let { runCatching { it.jsonPrimitive.booleanOrNull }.getOrNull() }
    private fun JsonObject.intList(key: String): List<Int>? =
        this[key]?.asArrOrNull()?.mapNotNull { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }
}
