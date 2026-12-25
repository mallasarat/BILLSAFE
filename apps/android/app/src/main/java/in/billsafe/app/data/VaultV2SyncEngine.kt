package `in`.billsafe.app.data

import com.amplifyframework.api.aws.GsonVariablesSerializer
import com.amplifyframework.api.graphql.SimpleGraphQLRequest
import com.amplifyframework.kotlin.core.Amplify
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

sealed class V2SyncResult {
    data class Success(
        val mergedState: VaultState,
        val directionLabel: String,
        val syncedAtIso: String,
        val ownerIsolated: Boolean = false
    ) : V2SyncResult()

    data class Failure(val message: String) : V2SyncResult()
}

/**
 * AWS Amplify Gen 2 (AppSync GraphQL + DynamoDB on-demand) v2 per-record sync engine.
 *
 * Free-tier design:
 * - Strictly owner-only via Cognito User Pool auth (`defaultAuthorizationMode: 'userPool'`).
 * - No WebSocket subscriptions (avoids AppSync connection-minute & broadcast charges).
 * - Pushes ONLY records that win LWW comparison locally or tombstones created locally.
 * - Stores epoch millis (`updatedAtMs`, `deletedAtMs`) as strings to avoid GraphQL 32-bit Int overflow.
 */
object VaultV2SyncEngine {
    private const val PAGE_LIMIT = 200
    private val wireJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private data class RemoteRecord(
        val id: String,
        val updatedAtMs: Long,
        val version: Long,
        val deletedAtMs: Long?,
        val payloadJson: String?
    )

    private data class RemoteProfile(
        val id: String,
        val updatedAtMs: Long,
        val version: Long,
        val storageIdentityId: String?,
        val inboundEmailToken: String?,
        val profileJson: String,
        val usageProfileJson: String
    )

    suspend fun syncVault(localState: VaultState): V2SyncResult = withContext(Dispatchers.IO) {
        if (!AmplifySyncClient.isConfigured()) {
            return@withContext V2SyncResult.Failure("Cloud backend not configured yet — running locally.")
        }
        val user = AmplifySyncClient.refreshCurrentUser()
            ?: return@withContext V2SyncResult.Failure("Please sign in to sync your vault.")
        val uid = user.uid
        val nowMs = System.currentTimeMillis()
        val nowIso = DateUtilsIst.nowIso()

        val guard = VaultV2SyncLogic.checkOwnerGuard(
            localOwnerUid = localState.ownerUid,
            activeUid = uid,
            localRecordCount = VaultV2SyncLogic.totalRecordCount(localState)
        )
        val safeLocalState = if (guard.canUploadLocal) {
            localState.copy(ownerUid = uid)
        } else {
            VaultState(schemaVersion = 2, ownerUid = uid)
        }

        try {
            val remoteProfile = fetchUserProfile(uid)

            if (remoteProfile == null) {
                val seedProfile = safeLocalState.profile.copy(
                    email = safeLocalState.profile.email.ifBlank { user.email.orEmpty() },
                    inboundEmailToken = safeLocalState.profile.inboundEmailToken
                        ?: VaultV2SyncLogic.generateInboundToken()
                )
                val seedState = safeLocalState.copy(
                    schemaVersion = 2,
                    ownerUid = uid,
                    profile = seedProfile,
                    profileUpdatedAtMs = if (safeLocalState.profileUpdatedAtMs > 0L) safeLocalState.profileUpdatedAtMs else nowMs,
                    profileVersion = safeLocalState.profileVersion.coerceAtLeast(1L)
                )
                var pushed = 0
                upsertProfile(
                    uid = uid,
                    state = seedState,
                    identityId = user.identityId,
                    isCreate = true
                )
                pushed += 1

                seedState.assets.forEach { a ->
                    upsertRecord(
                        model = "Asset",
                        id = a.id,
                        updatedAtMs = if (a.updatedAtMs > 0L) a.updatedAtMs else nowMs,
                        deletedAtMs = null,
                        version = a.version.coerceAtLeast(1L),
                        payloadJson = wireJson.encodeToString(AssetRecord.serializer(), a),
                        isCreate = true
                    )
                    pushed += 1
                }
                seedState.attachments.forEach { att ->
                    upsertRecord(
                        model = "Attachment",
                        id = att.id,
                        updatedAtMs = if (att.updatedAtMs > 0L) att.updatedAtMs else nowMs,
                        deletedAtMs = null,
                        version = att.version.coerceAtLeast(1L),
                        payloadJson = wireJson.encodeToString(AttachmentRecord.serializer(), att.copy(localPath = null)),
                        isCreate = true
                    )
                    pushed += 1
                }
                seedState.lifecycles.forEach { lc ->
                    upsertRecord(
                        model = "Lifecycle",
                        id = lc.id,
                        updatedAtMs = if (lc.updatedAtMs > 0L) lc.updatedAtMs else nowMs,
                        deletedAtMs = null,
                        version = lc.version.coerceAtLeast(1L),
                        payloadJson = wireJson.encodeToString(LifecycleRecord.serializer(), lc),
                        isCreate = true
                    )
                    pushed += 1
                }
                seedState.claims.forEach { c ->
                    upsertRecord(
                        model = "Claim",
                        id = c.id,
                        updatedAtMs = if (c.updatedAtMs > 0L) c.updatedAtMs else nowMs,
                        deletedAtMs = null,
                        version = c.version.coerceAtLeast(1L),
                        payloadJson = wireJson.encodeToString(ClaimRecord.serializer(), c),
                        isCreate = true
                    )
                    pushed += 1
                }
                seedState.analyzedProducts.forEach { p ->
                    upsertRecord(
                        model = "AnalyzedProduct",
                        id = p.id,
                        updatedAtMs = if (p.updatedAtMs > 0L) p.updatedAtMs else nowMs,
                        deletedAtMs = null,
                        version = p.version.coerceAtLeast(1L),
                        payloadJson = wireJson.encodeToString(AnalyzedProductRecord.serializer(), p),
                        isCreate = true
                    )
                    pushed += 1
                }

                return@withContext V2SyncResult.Success(
                    mergedState = seedState.copy(lastUpdatedIso = nowIso),
                    directionLabel = if (!guard.canUploadLocal) "Isolated account · initialized cloud vault" else "Synced $pushed record(s)",
                    syncedAtIso = nowIso,
                    ownerIsolated = !guard.canUploadLocal
                )
            }

            // Fetch remote records for all 5 collections (paginated, no subscriptions).
            val remoteAssets = fetchRecords("Asset", "listAssets")
            val remoteAtts = fetchRecords("Attachment", "listAttachments")
            val remoteLcs = fetchRecords("Lifecycle", "listLifecycles")
            val remoteClaims = fetchRecords("Claim", "listClaims")
            val remoteProds = fetchRecords("AnalyzedProduct", "listAnalyzedProducts")

            val nextTombstones = mutableListOf<TombstoneEntry>()
            var pushedCount = 0

            // Assets
            val assetMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_ASSETS,
                safeLocalState.assets.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocalState.tombstones,
                remoteAssets.mapValues { (_, r) -> Triple(r.updatedAtMs, r.version, r.deletedAtMs) }
            )
            val localAssetMap = safeLocalState.assets.associateBy { it.id }
            val mergedAssets = assetMerge.first.mapNotNull { id ->
                if (id in assetMerge.third) localAssetMap[id]
                else remoteAssets[id]?.payloadJson?.let { decodeOrNull<AssetRecord>(it) } ?: localAssetMap[id]
            }
            nextTombstones.addAll(assetMerge.second)
            assetMerge.third.forEach { id ->
                val tomb = assetMerge.second.firstOrNull { it.id == id }
                val rec = localAssetMap[id]
                val existsRemote = remoteAssets.containsKey(id)
                if (tomb != null) {
                    upsertRecord("Asset", id, tomb.updatedAtMs, tomb.deletedAtMs, tomb.version, null, !existsRemote)
                    pushedCount += 1
                } else if (rec != null) {
                    upsertRecord(
                        "Asset",
                        id,
                        if (rec.updatedAtMs > 0L) rec.updatedAtMs else nowMs,
                        null,
                        rec.version.coerceAtLeast(1L),
                        wireJson.encodeToString(AssetRecord.serializer(), rec),
                        !existsRemote
                    )
                    pushedCount += 1
                }
            }

            // Attachments
            val attMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_ATTACHMENTS,
                safeLocalState.attachments.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocalState.tombstones,
                remoteAtts.mapValues { (_, r) -> Triple(r.updatedAtMs, r.version, r.deletedAtMs) }
            )
            val localAttMap = safeLocalState.attachments.associateBy { it.id }
            val mergedAtts = attMerge.first.mapNotNull { id ->
                val localPath = localAttMap[id]?.localPath
                if (id in attMerge.third) localAttMap[id]
                else remoteAtts[id]?.payloadJson?.let { decodeOrNull<AttachmentRecord>(it)?.copy(localPath = localPath) }
                    ?: localAttMap[id]
            }
            nextTombstones.addAll(attMerge.second)
            attMerge.third.forEach { id ->
                val tomb = attMerge.second.firstOrNull { it.id == id }
                val rec = localAttMap[id]
                val existsRemote = remoteAtts.containsKey(id)
                if (tomb != null) {
                    upsertRecord("Attachment", id, tomb.updatedAtMs, tomb.deletedAtMs, tomb.version, null, !existsRemote)
                    pushedCount += 1
                } else if (rec != null) {
                    upsertRecord(
                        "Attachment",
                        id,
                        if (rec.updatedAtMs > 0L) rec.updatedAtMs else nowMs,
                        null,
                        rec.version.coerceAtLeast(1L),
                        wireJson.encodeToString(AttachmentRecord.serializer(), rec.copy(localPath = null)),
                        !existsRemote
                    )
                    pushedCount += 1
                }
            }

            // Lifecycles
            val lcMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_LIFECYCLES,
                safeLocalState.lifecycles.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocalState.tombstones,
                remoteLcs.mapValues { (_, r) -> Triple(r.updatedAtMs, r.version, r.deletedAtMs) }
            )
            val localLcMap = safeLocalState.lifecycles.associateBy { it.id }
            val mergedLcs = lcMerge.first.mapNotNull { id ->
                if (id in lcMerge.third) localLcMap[id]
                else remoteLcs[id]?.payloadJson?.let { decodeOrNull<LifecycleRecord>(it) } ?: localLcMap[id]
            }
            nextTombstones.addAll(lcMerge.second)
            lcMerge.third.forEach { id ->
                val tomb = lcMerge.second.firstOrNull { it.id == id }
                val rec = localLcMap[id]
                val existsRemote = remoteLcs.containsKey(id)
                if (tomb != null) {
                    upsertRecord("Lifecycle", id, tomb.updatedAtMs, tomb.deletedAtMs, tomb.version, null, !existsRemote)
                    pushedCount += 1
                } else if (rec != null) {
                    upsertRecord(
                        "Lifecycle",
                        id,
                        if (rec.updatedAtMs > 0L) rec.updatedAtMs else nowMs,
                        null,
                        rec.version.coerceAtLeast(1L),
                        wireJson.encodeToString(LifecycleRecord.serializer(), rec),
                        !existsRemote
                    )
                    pushedCount += 1
                }
            }

            // Claims
            val claimMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_CLAIMS,
                safeLocalState.claims.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocalState.tombstones,
                remoteClaims.mapValues { (_, r) -> Triple(r.updatedAtMs, r.version, r.deletedAtMs) }
            )
            val localClaimMap = safeLocalState.claims.associateBy { it.id }
            val mergedClaims = claimMerge.first.mapNotNull { id ->
                if (id in claimMerge.third) localClaimMap[id]
                else remoteClaims[id]?.payloadJson?.let { decodeOrNull<ClaimRecord>(it) } ?: localClaimMap[id]
            }
            nextTombstones.addAll(claimMerge.second)
            claimMerge.third.forEach { id ->
                val tomb = claimMerge.second.firstOrNull { it.id == id }
                val rec = localClaimMap[id]
                val existsRemote = remoteClaims.containsKey(id)
                if (tomb != null) {
                    upsertRecord("Claim", id, tomb.updatedAtMs, tomb.deletedAtMs, tomb.version, null, !existsRemote)
                    pushedCount += 1
                } else if (rec != null) {
                    upsertRecord(
                        "Claim",
                        id,
                        if (rec.updatedAtMs > 0L) rec.updatedAtMs else nowMs,
                        null,
                        rec.version.coerceAtLeast(1L),
                        wireJson.encodeToString(ClaimRecord.serializer(), rec),
                        !existsRemote
                    )
                    pushedCount += 1
                }
            }

            // Analyzed Products
            val prodMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_ANALYZED_PRODUCTS,
                safeLocalState.analyzedProducts.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocalState.tombstones,
                remoteProds.mapValues { (_, r) -> Triple(r.updatedAtMs, r.version, r.deletedAtMs) }
            )
            val localProdMap = safeLocalState.analyzedProducts.associateBy { it.id }
            val mergedProds = prodMerge.first.mapNotNull { id ->
                if (id in prodMerge.third) localProdMap[id]
                else remoteProds[id]?.payloadJson?.let { decodeOrNull<AnalyzedProductRecord>(it) } ?: localProdMap[id]
            }
            nextTombstones.addAll(prodMerge.second)
            prodMerge.third.forEach { id ->
                val tomb = prodMerge.second.firstOrNull { it.id == id }
                val rec = localProdMap[id]
                val existsRemote = remoteProds.containsKey(id)
                if (tomb != null) {
                    upsertRecord("AnalyzedProduct", id, tomb.updatedAtMs, tomb.deletedAtMs, tomb.version, null, !existsRemote)
                    pushedCount += 1
                } else if (rec != null) {
                    upsertRecord(
                        "AnalyzedProduct",
                        id,
                        if (rec.updatedAtMs > 0L) rec.updatedAtMs else nowMs,
                        null,
                        rec.version.coerceAtLeast(1L),
                        wireJson.encodeToString(AnalyzedProductRecord.serializer(), rec),
                        !existsRemote
                    )
                    pushedCount += 1
                }
            }

            // Merge profile with LWW + keep storageIdentityId bound for server-side account deletion.
            val localProfileWins = guard.canUploadLocal && VaultV2SyncLogic.compareRecordVersions(
                localUpdatedAtMs = safeLocalState.profileUpdatedAtMs,
                localVersion = safeLocalState.profileVersion,
                localDeleted = false,
                remoteUpdatedAtMs = remoteProfile.updatedAtMs,
                remoteVersion = remoteProfile.version,
                remoteDeleted = false
            ) > 0
            val identityNeedsBind = !user.identityId.isNullOrBlank() && remoteProfile.storageIdentityId != user.identityId

            val mergedProfile: UserProfile
            val mergedUsage: UsagePatternProfile
            val mergedProfileTs: Long
            val mergedProfileVer: Long
            if (localProfileWins) {
                mergedProfile = safeLocalState.profile.copy(
                    email = safeLocalState.profile.email.ifBlank { user.email.orEmpty() },
                    inboundEmailToken = safeLocalState.profile.inboundEmailToken ?: remoteProfile.inboundEmailToken
                )
                mergedUsage = safeLocalState.usageProfile
                mergedProfileTs = maxOf(safeLocalState.profileUpdatedAtMs, nowMs)
                mergedProfileVer = maxOf(safeLocalState.profileVersion, remoteProfile.version)
            } else {
                mergedProfile = decodeOrNull<UserProfile>(remoteProfile.profileJson)
                    ?: safeLocalState.profile.copy(email = safeLocalState.profile.email.ifBlank { user.email.orEmpty() })
                mergedUsage = decodeOrNull<UsagePatternProfile>(remoteProfile.usageProfileJson)
                    ?: safeLocalState.usageProfile
                mergedProfileTs = remoteProfile.updatedAtMs
                mergedProfileVer = remoteProfile.version
            }

            if (localProfileWins || identityNeedsBind) {
                val profileState = safeLocalState.copy(
                    profile = mergedProfile,
                    usageProfile = mergedUsage,
                    profileUpdatedAtMs = mergedProfileTs,
                    profileVersion = mergedProfileVer
                )
                upsertProfile(
                    uid = uid,
                    state = profileState,
                    identityId = user.identityId ?: remoteProfile.storageIdentityId,
                    isCreate = false
                )
                pushedCount += 1
            }

            val merged = VaultState(
                schemaVersion = 2,
                ownerUid = uid,
                profile = mergedProfile,
                assets = mergedAssets,
                attachments = mergedAtts,
                lifecycles = mergedLcs,
                claims = mergedClaims,
                analyzedProducts = mergedProds,
                tombstones = nextTombstones,
                usageProfile = mergedUsage,
                profileUpdatedAtMs = mergedProfileTs,
                profileVersion = mergedProfileVer,
                lastUpdatedIso = nowIso
            )
            val label = when {
                !guard.canUploadLocal -> "Isolated account · pulled from cloud"
                pushedCount > 0 -> "Synced $pushedCount record(s)"
                else -> "Up to date"
            }
            V2SyncResult.Success(merged, label, nowIso, ownerIsolated = !guard.canUploadLocal)
        } catch (e: Exception) {
            V2SyncResult.Failure(e.message ?: "Cloud sync failed")
        }
    }

    private inline fun <reified T> decodeOrNull(raw: String): T? =
        runCatching { wireJson.decodeFromString<T>(raw) }.getOrNull()

    private suspend fun fetchUserProfile(uid: String): RemoteProfile? {
        val doc = """
            query GetUserProfile(${'$'}id: ID!) {
                getUserProfile(id: ${'$'}id) {
                    id
                    storageIdentityId
                    inboundEmailToken
                    profileJson
                    usageProfileJson
                    updatedAtMs
                    version
                }
            }
        """.trimIndent()
        val req = SimpleGraphQLRequest<String>(
            doc,
            mapOf("id" to uid),
            String::class.java,
            GsonVariablesSerializer()
        )
        val res = Amplify.API.query(req)
        if (res.hasErrors()) {
            throw IllegalStateException(res.errors.joinToString("; ") { it.message })
        }
        val raw = res.data ?: return null
        val obj = runCatching { wireJson.parseToJsonElement(raw).jsonObject["getUserProfile"] as? JsonObject }
            .getOrNull() ?: return null
        return RemoteProfile(
            id = obj["id"]?.jsonPrimitive?.content ?: uid,
            updatedAtMs = obj["updatedAtMs"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
            version = obj["version"]?.jsonPrimitive?.longOrNull ?: 1L,
            storageIdentityId = obj["storageIdentityId"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" },
            inboundEmailToken = obj["inboundEmailToken"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" },
            profileJson = obj["profileJson"]?.jsonPrimitive?.content.orEmpty(),
            usageProfileJson = obj["usageProfileJson"]?.jsonPrimitive?.content.orEmpty()
        )
    }

    private suspend fun upsertProfile(
        uid: String,
        state: VaultState,
        identityId: String?,
        isCreate: Boolean
    ) {
        val opName = if (isCreate) "createUserProfile" else "updateUserProfile"
        val inputType = if (isCreate) "CreateUserProfileInput" else "UpdateUserProfileInput"
        val doc = """
            mutation UpsertUserProfile(${'$'}input: $inputType!) {
                $opName(input: ${'$'}input) {
                    id
                }
            }
        """.trimIndent()
        val input = mutableMapOf<String, Any?>(
            "id" to uid,
            "schemaVersion" to VaultV2SyncLogic.SCHEMA_VERSION,
            "storageIdentityId" to identityId,
            "inboundEmailToken" to state.profile.inboundEmailToken,
            "profileJson" to wireJson.encodeToString(UserProfile.serializer(), state.profile),
            "usageProfileJson" to wireJson.encodeToString(UsagePatternProfile.serializer(), state.usageProfile),
            "updatedAtMs" to state.profileUpdatedAtMs.toString(),
            "version" to state.profileVersion.coerceAtLeast(1L).toInt()
        )
        val req = SimpleGraphQLRequest<String>(
            doc,
            mapOf("input" to input),
            String::class.java,
            GsonVariablesSerializer()
        )
        val res = Amplify.API.mutate(req)
        if (res.hasErrors()) {
            throw IllegalStateException(res.errors.joinToString("; ") { it.message })
        }
    }

    private suspend fun fetchRecords(model: String, listField: String): Map<String, RemoteRecord> {
        val results = LinkedHashMap<String, RemoteRecord>()
        var nextToken: String? = null
        do {
            val doc = """
                query List${model}s(${'$'}limit: Int, ${'$'}nextToken: String) {
                    $listField(limit: ${'$'}limit, nextToken: ${'$'}nextToken) {
                        items {
                            id
                            updatedAtMs
                            deletedAtMs
                            version
                            payloadJson
                        }
                        nextToken
                    }
                }
            """.trimIndent()
            val vars = mutableMapOf<String, Any?>("limit" to PAGE_LIMIT)
            if (nextToken != null) vars["nextToken"] = nextToken
            val req = SimpleGraphQLRequest<String>(
                doc,
                vars,
                String::class.java,
                GsonVariablesSerializer()
            )
            val res = Amplify.API.query(req)
            if (res.hasErrors()) {
                throw IllegalStateException(res.errors.joinToString("; ") { it.message })
            }
            val raw = res.data ?: break
            val listObj = wireJson.parseToJsonElement(raw).jsonObject[listField] as? JsonObject ?: break
            val items = listObj["items"]?.jsonArray ?: break
            items.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val id = obj["id"]?.jsonPrimitive?.content ?: return@forEach
                val updatedAtMs = obj["updatedAtMs"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                val deletedAtMs = obj["deletedAtMs"]?.let {
                    runCatching { it.jsonPrimitive.content.toLongOrNull() }.getOrNull()
                }
                val version = obj["version"]?.jsonPrimitive?.longOrNull ?: 1L
                val payloadJson = obj["payloadJson"]?.let {
                    if (it.toString() == "null") null else runCatching { it.jsonPrimitive.content }.getOrNull()
                }
                results[id] = RemoteRecord(id, updatedAtMs, version, deletedAtMs, payloadJson)
            }
            nextToken = listObj["nextToken"]?.let {
                if (it.toString() == "null") null else runCatching { it.jsonPrimitive.content }.getOrNull()
            }?.takeIf { it.isNotBlank() }
        } while (nextToken != null)
        return results
    }

    private suspend fun upsertRecord(
        model: String,
        id: String,
        updatedAtMs: Long,
        deletedAtMs: Long?,
        version: Long,
        payloadJson: String?,
        isCreate: Boolean
    ) {
        val opName = if (isCreate) "create$model" else "update$model"
        val inputType = if (isCreate) "Create${model}Input" else "Update${model}Input"
        val doc = """
            mutation Upsert$model(${'$'}input: $inputType!) {
                $opName(input: ${'$'}input) {
                    id
                }
            }
        """.trimIndent()
        val input = mutableMapOf<String, Any?>(
            "id" to id,
            "schemaVersion" to VaultV2SyncLogic.SCHEMA_VERSION,
            "updatedAtMs" to updatedAtMs.toString(),
            "deletedAtMs" to deletedAtMs?.toString(),
            "version" to version.coerceAtLeast(1L).toInt(),
            "payloadJson" to payloadJson
        )
        val req = SimpleGraphQLRequest<String>(
            doc,
            mapOf("input" to input),
            String::class.java,
            GsonVariablesSerializer()
        )
        val res = Amplify.API.mutate(req)
        if (res.hasErrors()) {
            throw IllegalStateException(res.errors.joinToString("; ") { it.message })
        }
    }
}
