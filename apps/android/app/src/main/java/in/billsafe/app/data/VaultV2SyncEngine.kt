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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.security.SecureRandom
import java.time.Instant

data class OwnerGuardOutcome(
    val canUploadLocal: Boolean,
    val reason: String? = null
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
            return OwnerGuardOutcome(false, "No signed-in Supabase account.")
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
        localActive: Map<String, Pair<Long, Long>>,
        localTombstones: List<TombstoneEntry>,
        remoteDocs: Map<String, Triple<Long, Long, Long?>>
    ): Triple<Set<String>, List<TombstoneEntry>, Set<String>> {
        val allIds = localActive.keys +
            localTombstones.filter { it.collection == collection }.map { it.id } +
            remoteDocs.keys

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
            val ex = assetsById[a.id]
            if (ex == null || a.updatedAtMs > ex.updatedAtMs || (a.updatedAtMs == ex.updatedAtMs && a.version > ex.version)) assetsById[a.id] = a
        }
        fun putAtt(a: AttachmentRecord) {
            val ex = attsById[a.id]
            if (ex == null || a.updatedAtMs > ex.updatedAtMs) attsById[a.id] = a.copy(localPath = a.localPath ?: ex?.localPath)
        }
        fun putLc(l: LifecycleRecord) {
            val ex = lcsById[l.id]
            if (ex == null || l.updatedAtMs > ex.updatedAtMs) lcsById[l.id] = l
        }
        fun putClaim(c: ClaimRecord) {
            val ex = claimsById[c.id]
            if (ex == null || c.updatedAtMs > ex.updatedAtMs) claimsById[c.id] = c
        }
        fun putProd(p: AnalyzedProductRecord) {
            val ex = prodsById[p.id]
            if (ex == null || p.updatedAtMs > ex.updatedAtMs) prodsById[p.id] = p
        }

        localSeed.assets.forEach(::putAsset)
        localSeed.attachments.forEach(::putAtt)
        localSeed.lifecycles.forEach(::putLc)
        localSeed.claims.forEach(::putClaim)
        localSeed.analyzedProducts.forEach(::putProd)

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
                warnings += "Skipped unreadable legacy Android JSON: ${e.message ?: "parse error"}"
            }
        }

        if (!webStateJson.isNullOrBlank()) {
            try {
                val root = legacyJson.parseToJsonElement(webStateJson).jsonObject
                root["user"]?.asObjOrNull()?.let { u ->
                    u.str("name")?.let { if (profile.name.isBlank()) profile = profile.copy(name = it) }
                    u.str("phone")?.let { if (profile.phone.isBlank()) profile = profile.copy(phone = it) }
                    u.str("email")?.let { if (profile.email.isBlank()) profile = profile.copy(email = it) }
                    (u.str("inbound_email_token") ?: u.str("inboundEmailToken"))?.let {
                        if (profile.inboundEmailToken.isNullOrBlank()) profile = profile.copy(inboundEmailToken = it)
                    }
                }
                root["assets"]?.asArrOrNull()?.forEach { el ->
                    val obj = el.asObjOrNull() ?: return@forEach
                    val id = obj.str("id") ?: return@forEach
                    val created = obj.str("created_at") ?: obj.str("createdAtIso") ?: DateUtilsIst.nowIso()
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
                            ingestSource = runCatching { IngestSource.valueOf((obj.str("ingest_source") ?: obj.str("ingestSource") ?: "upload").uppercase()) }.getOrDefault(IngestSource.UPLOAD),
                            notes = obj.str("notes"),
                            createdAtIso = created,
                            lastLifecycleAlertPercent = obj.int("last_lifecycle_alert_percent") ?: 0,
                            updatedAtMs = parseIsoMs(obj.str("updated_at") ?: created, nowMs),
                            version = 1L
                        )
                    )
                }
                root["claims"]?.asArrOrNull()?.forEach { el ->
                    val obj = el.asObjOrNull() ?: return@forEach
                    val id = obj.str("id") ?: return@forEach
                    val created = obj.str("created_at") ?: obj.str("createdAtIso") ?: DateUtilsIst.nowIso()
                    val stageStr = (obj.str("stage") ?: "seller").uppercase()
                    val remedyStr = (obj.str("requested_remedy") ?: obj.str("requestedRemedy") ?: "repair").uppercase()
                    val timeline = obj["timeline"]?.asArrOrNull()?.mapNotNull { tEl ->
                        val tObj = tEl.asObjOrNull() ?: return@mapNotNull null
                        ClaimTimelineEntry(date = tObj.str("date").orEmpty(), note = tObj.str("note").orEmpty())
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
                            updatedAtMs = parseIsoMs(created, nowMs),
                            version = 1L
                        )
                    )
                }
            } catch (e: Exception) {
                warnings += "Skipped unreadable legacy web JSON: ${e.message ?: "parse error"}"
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
        else runCatching { Instant.parse(raw).toEpochMilli() }.getOrDefault(fallback)

    private fun JsonElement.asObjOrNull(): JsonObject? = this as? JsonObject
    private fun JsonElement.asArrOrNull(): JsonArray? = this as? JsonArray
    private fun JsonObject.str(key: String): String? =
        this[key]?.let { if (it is JsonNull) null else it.jsonPrimitive.content }?.takeIf { it.isNotBlank() }
    private fun JsonObject.long(key: String): Long? = this[key]?.let { runCatching { it.jsonPrimitive.longOrNull }.getOrNull() }
    private fun JsonObject.int(key: String): Int? = this[key]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }
    private fun JsonObject.bool(key: String): Boolean? = this[key]?.let { runCatching { it.jsonPrimitive.booleanOrNull }.getOrNull() }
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
 * Supabase Postgres per-record sync engine using native `auth.uid()` RLS.
 */
object VaultV2SyncEngine {
    suspend fun syncVault(
        localState: VaultState,
        onRefreshed: (SupabaseSession) -> Unit = {}
    ): V2SyncResult = withContext(Dispatchers.IO) {
        val session = SupabaseClient.currentSession()
            ?: return@withContext V2SyncResult.Failure("Please sign in to sync your vault.")
        val uid = session.userId
        val nowMs = System.currentTimeMillis()
        val nowIso = DateUtilsIst.nowIso()

        val guard = VaultV2SyncLogic.checkOwnerGuard(
            localOwnerUid = localState.ownerUid,
            activeUid = uid,
            localRecordCount = VaultV2SyncLogic.totalRecordCount(localState)
        )
        val safeLocal = if (guard.canUploadLocal) {
            localState.copy(ownerUid = uid)
        } else {
            VaultState(schemaVersion = 2, ownerUid = uid)
        }

        try {
            val token = SupabaseClient.requireValidAccessToken(onRefreshed)

            val profilesArr = SupabaseClient.restSelect("profiles", "user_id=eq.$uid", token).getOrThrow()
            val assetsArr = SupabaseClient.restSelect("assets", "user_id=eq.$uid", token).getOrThrow()
            val attsArr = SupabaseClient.restSelect("attachments", "user_id=eq.$uid", token).getOrThrow()
            val lcsArr = SupabaseClient.restSelect("lifecycles", "user_id=eq.$uid", token).getOrThrow()
            val claimsArr = SupabaseClient.restSelect("claims", "user_id=eq.$uid", token).getOrThrow()
            val prodsArr = SupabaseClient.restSelect("analyzed_products", "user_id=eq.$uid", token).getOrThrow()

            val remoteProfile = profilesArr.firstOrNull()?.jsonObject
            if (remoteProfile == null) {
                SupabaseClient.restUpsert(
                    "profiles",
                    listOf(profileToJson(safeLocal, uid, nowMs)),
                    "user_id",
                    token
                ).getOrThrow()
            }

            val remoteAssets = assetsArr.associate { it.jsonObject.s("id") to it.jsonObject }
            val remoteAtts = attsArr.associate { it.jsonObject.s("id") to it.jsonObject }
            val remoteLcs = lcsArr.associate { it.jsonObject.s("id") to it.jsonObject }
            val remoteClaims = claimsArr.associate { it.jsonObject.s("id") to it.jsonObject }
            val remoteProds = prodsArr.associate { it.jsonObject.s("id") to it.jsonObject }

            val nextTombstones = mutableListOf<TombstoneEntry>()
            val assetUpserts = mutableListOf<JsonObject>()
            val attUpserts = mutableListOf<JsonObject>()
            val lcUpserts = mutableListOf<JsonObject>()
            val claimUpserts = mutableListOf<JsonObject>()
            val prodUpserts = mutableListOf<JsonObject>()

            // Assets
            val assetMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_ASSETS,
                safeLocal.assets.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocal.tombstones,
                remoteAssets.mapValues { (_, o) -> metaOf(o) }
            )
            val localAssetMap = safeLocal.assets.associateBy { it.id }
            val mergedAssets = assetMerge.first.mapNotNull { id ->
                if (id in assetMerge.third) localAssetMap[id]
                else remoteAssets[id]?.let { jsonToAsset(it) } ?: localAssetMap[id]
            }
            nextTombstones.addAll(assetMerge.second)
            assetMerge.third.forEach { id ->
                val tomb = assetMerge.second.firstOrNull { it.id == id }
                val rec = localAssetMap[id]
                if (tomb != null) assetUpserts += tombstoneJson(id, uid, tomb, remoteAssets[id])
                else if (rec != null) assetUpserts += assetToJson(rec, uid, nowMs)
            }

            // Attachments
            val attMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_ATTACHMENTS,
                safeLocal.attachments.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocal.tombstones,
                remoteAtts.mapValues { (_, o) -> metaOf(o) }
            )
            val localAttMap = safeLocal.attachments.associateBy { it.id }
            val mergedAtts = attMerge.first.mapNotNull { id ->
                val localPath = localAttMap[id]?.localPath
                if (id in attMerge.third) localAttMap[id]
                else remoteAtts[id]?.let { jsonToAttachment(it, localPath) } ?: localAttMap[id]
            }
            nextTombstones.addAll(attMerge.second)
            attMerge.third.forEach { id ->
                val tomb = attMerge.second.firstOrNull { it.id == id }
                val rec = localAttMap[id]
                if (tomb != null) attUpserts += tombstoneJson(id, uid, tomb, remoteAtts[id])
                else if (rec != null) attUpserts += attachmentToJson(rec, uid, nowMs)
            }

            // Lifecycles
            val lcMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_LIFECYCLES,
                safeLocal.lifecycles.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocal.tombstones,
                remoteLcs.mapValues { (_, o) -> metaOf(o) }
            )
            val localLcMap = safeLocal.lifecycles.associateBy { it.id }
            val mergedLcs = lcMerge.first.mapNotNull { id ->
                if (id in lcMerge.third) localLcMap[id]
                else remoteLcs[id]?.let { jsonToLifecycle(it) } ?: localLcMap[id]
            }
            nextTombstones.addAll(lcMerge.second)
            lcMerge.third.forEach { id ->
                val tomb = lcMerge.second.firstOrNull { it.id == id }
                val rec = localLcMap[id]
                if (tomb != null) lcUpserts += tombstoneJson(id, uid, tomb, remoteLcs[id])
                else if (rec != null) lcUpserts += lifecycleToJson(rec, uid, nowMs)
            }

            // Claims
            val claimMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_CLAIMS,
                safeLocal.claims.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocal.tombstones,
                remoteClaims.mapValues { (_, o) -> metaOf(o) }
            )
            val localClaimMap = safeLocal.claims.associateBy { it.id }
            val mergedClaims = claimMerge.first.mapNotNull { id ->
                if (id in claimMerge.third) localClaimMap[id]
                else remoteClaims[id]?.let { jsonToClaim(it) } ?: localClaimMap[id]
            }
            nextTombstones.addAll(claimMerge.second)
            claimMerge.third.forEach { id ->
                val tomb = claimMerge.second.firstOrNull { it.id == id }
                val rec = localClaimMap[id]
                if (tomb != null) claimUpserts += tombstoneJson(id, uid, tomb, remoteClaims[id])
                else if (rec != null) claimUpserts += claimToJson(rec, uid, nowMs)
            }

            // Analyzed Products
            val prodMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_ANALYZED_PRODUCTS,
                safeLocal.analyzedProducts.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocal.tombstones,
                remoteProds.mapValues { (_, o) -> metaOf(o) }
            )
            val localProdMap = safeLocal.analyzedProducts.associateBy { it.id }
            val mergedProds = prodMerge.first.mapNotNull { id ->
                if (id in prodMerge.third) localProdMap[id]
                else remoteProds[id]?.let { jsonToAnalyzedProduct(it) } ?: localProdMap[id]
            }
            nextTombstones.addAll(prodMerge.second)
            prodMerge.third.forEach { id ->
                val tomb = prodMerge.second.firstOrNull { it.id == id }
                val rec = localProdMap[id]
                if (tomb != null) prodUpserts += tombstoneJson(id, uid, tomb, remoteProds[id])
                else if (rec != null) prodUpserts += analyzedProductToJson(rec, uid, nowMs)
            }

            if (assetUpserts.isNotEmpty()) SupabaseClient.restUpsert("assets", assetUpserts, "user_id,id", token).getOrThrow()
            if (attUpserts.isNotEmpty()) SupabaseClient.restUpsert("attachments", attUpserts, "user_id,id", token).getOrThrow()
            if (lcUpserts.isNotEmpty()) SupabaseClient.restUpsert("lifecycles", lcUpserts, "user_id,id", token).getOrThrow()
            if (claimUpserts.isNotEmpty()) SupabaseClient.restUpsert("claims", claimUpserts, "user_id,id", token).getOrThrow()
            if (prodUpserts.isNotEmpty()) SupabaseClient.restUpsert("analyzed_products", prodUpserts, "user_id,id", token).getOrThrow()

            val totalPushed = assetUpserts.size + attUpserts.size + lcUpserts.size + claimUpserts.size + prodUpserts.size
            val mergedProfile = remoteProfile?.let { jsonToProfile(it, safeLocal.profile, session.email) } ?: safeLocal.profile
            val mergedUsage = remoteProfile?.get("usage_profile")?.let { el ->
                runCatching { jsonToUsageProfile(el.jsonObject, safeLocal.usageProfile) }.getOrDefault(safeLocal.usageProfile)
            } ?: safeLocal.usageProfile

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
                lastUpdatedIso = nowIso
            )
            val label = when {
                !guard.canUploadLocal -> "Isolated account · pulled from cloud"
                totalPushed > 0 -> "Synced $totalPushed record(s)"
                else -> "Up to date"
            }
            V2SyncResult.Success(merged, label, nowIso, ownerIsolated = !guard.canUploadLocal)
        } catch (e: Exception) {
            V2SyncResult.Failure(e.message ?: "Cloud sync failed")
        }
    }

    private fun JsonObject.s(key: String): String =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content.orEmpty()
    private fun JsonObject.sNull(key: String): String? =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
    private fun JsonObject.l(key: String, def: Long = 0L): Long =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.longOrNull ?: def
    private fun JsonObject.lNull(key: String): Long? =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.longOrNull
    private fun JsonObject.i(key: String, def: Int = 0): Int =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.intOrNull ?: def
    private fun JsonObject.iNull(key: String): Int? =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.intOrNull
    private fun JsonObject.b(key: String, def: Boolean = false): Boolean =
        this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.booleanOrNull ?: def

    private fun metaOf(o: JsonObject): Triple<Long, Long, Long?> =
        Triple(o.l("updated_at_ms", 0L), o.l("version", 1L), o.lNull("deleted_at_ms"))

    private fun tombstoneJson(id: String, uid: String, tomb: TombstoneEntry, existing: JsonObject?): JsonObject =
        buildJsonObject {
            existing?.forEach { (k, v) -> put(k, v) }
            put("user_id", uid)
            put("id", id)
            put("schema_version", VaultV2SyncLogic.SCHEMA_VERSION)
            put("updated_at_ms", tomb.updatedAtMs)
            put("deleted_at_ms", tomb.deletedAtMs)
            put("version", tomb.version)
        }

    private fun profileToJson(state: VaultState, uid: String, nowMs: Long): JsonObject = buildJsonObject {
        put("user_id", uid)
        put("schema_version", VaultV2SyncLogic.SCHEMA_VERSION)
        put("email", state.profile.email)
        put("name", state.profile.name)
        put("phone", state.profile.phone)
        put("inbound_email_token", state.profile.inboundEmailToken ?: VaultV2SyncLogic.generateInboundToken())
        put("plan_tier", "free")
        put("email_reminders", state.profile.emailReminders)
        put("push_reminders", state.profile.pushReminders)
        put("local_push_reminders", state.profile.localPushReminders)
        put("default_remind_days", buildJsonArray { state.profile.defaultRemindDays.forEach { add(JsonPrimitive(it)) } })
        put("timezone", state.profile.timezone)
        put("usage_profile", buildJsonObject {
            put("usageIntensity", state.usageProfile.usageIntensity)
            put("environmentNote", state.usageProfile.environmentNote)
            put("totalCheckIns", state.usageProfile.totalCheckIns)
            put("totalSkips", state.usageProfile.totalSkips)
            put("learnedHints", buildJsonArray { state.usageProfile.learnedHints.forEach { add(JsonPrimitive(it)) } })
            put("analyzedCategories", buildJsonArray { state.usageProfile.analyzedCategories.forEach { add(JsonPrimitive(it)) } })
            state.usageProfile.lastUpdatedIso?.let { put("lastUpdatedIso", it) }
        })
        put("updated_at_ms", nowMs)
        put("version", 1L)
    }

    private fun assetToJson(a: AssetRecord, uid: String, fallbackMs: Long): JsonObject = buildJsonObject {
        put("user_id", uid)
        put("id", a.id)
        put("schema_version", VaultV2SyncLogic.SCHEMA_VERSION)
        put("updated_at_ms", if (a.updatedAtMs > 0L) a.updatedAtMs else fallbackMs)
        put("deleted_at_ms", JsonNull)
        put("version", a.version.coerceAtLeast(1L))
        put("name", a.name)
        put("brand", a.brand?.let(::JsonPrimitive) ?: JsonNull)
        put("category", a.category.wireName)
        put("seller_name", a.sellerName?.let(::JsonPrimitive) ?: JsonNull)
        put("invoice_number", a.invoiceNumber?.let(::JsonPrimitive) ?: JsonNull)
        put("duplicate_key", a.duplicateKey?.let(::JsonPrimitive) ?: JsonNull)
        put("gstin", a.gstin?.let(::JsonPrimitive) ?: JsonNull)
        put("gstin_valid", a.gstinValid)
        put("purchase_date", a.purchaseDate?.let(::JsonPrimitive) ?: JsonNull)
        put("amount_paise", a.amountPaise)
        put("warranty_months", a.warrantyMonths)
        put("warranty_expires_on", a.warrantyExpiresOn?.let(::JsonPrimitive) ?: JsonNull)
        put("expected_lifespan_months", a.expectedLifespanMonths)
        put("serial_number", a.serialNumber?.let(::JsonPrimitive) ?: JsonNull)
        put("ingest_source", a.ingestSource.name.lowercase())
        put("notes", a.notes?.let(::JsonPrimitive) ?: JsonNull)
        put("created_at_iso", a.createdAtIso)
        put("last_lifecycle_alert_percent", a.lastLifecycleAlertPercent)
    }

    private fun attachmentToJson(att: AttachmentRecord, uid: String, fallbackMs: Long): JsonObject = buildJsonObject {
        put("user_id", uid)
        put("id", att.id)
        put("schema_version", VaultV2SyncLogic.SCHEMA_VERSION)
        put("updated_at_ms", if (att.updatedAtMs > 0L) att.updatedAtMs else fallbackMs)
        put("deleted_at_ms", JsonNull)
        put("version", att.version.coerceAtLeast(1L))
        put("asset_id", att.assetId)
        put("file_name", att.fileName)
        put("mime_type", att.mimeType)
        put("size_bytes", att.sizeBytes)
        put("storage_path", att.storagePath?.let(::JsonPrimitive) ?: JsonNull)
        put("kind", att.kind.name.lowercase())
        put("created_at_iso", att.createdAtIso)
    }

    private fun lifecycleToJson(lc: LifecycleRecord, uid: String, fallbackMs: Long): JsonObject = buildJsonObject {
        put("user_id", uid)
        put("id", lc.id)
        put("schema_version", VaultV2SyncLogic.SCHEMA_VERSION)
        put("updated_at_ms", if (lc.updatedAtMs > 0L) lc.updatedAtMs else fallbackMs)
        put("deleted_at_ms", JsonNull)
        put("version", lc.version.coerceAtLeast(1L))
        put("asset_id", lc.assetId?.let(::JsonPrimitive) ?: JsonNull)
        put("kind", lc.kind.name.lowercase())
        put("title", lc.title)
        put("due_date", lc.dueDate)
        put("repeat_interval_days", lc.repeatIntervalDays?.let(::JsonPrimitive) ?: JsonNull)
        put("last_completed_at_iso", lc.lastCompletedAtIso?.let(::JsonPrimitive) ?: JsonNull)
        put("remind_days", buildJsonArray { lc.remindDays.forEach { add(JsonPrimitive(it)) } })
        put("done_at_iso", lc.doneAtIso?.let(::JsonPrimitive) ?: JsonNull)
        put("last_notified_date", lc.lastNotifiedDate?.let(::JsonPrimitive) ?: JsonNull)
    }

    private fun claimToJson(c: ClaimRecord, uid: String, fallbackMs: Long): JsonObject = buildJsonObject {
        put("user_id", uid)
        put("id", c.id)
        put("schema_version", VaultV2SyncLogic.SCHEMA_VERSION)
        put("updated_at_ms", if (c.updatedAtMs > 0L) c.updatedAtMs else fallbackMs)
        put("deleted_at_ms", JsonNull)
        put("version", c.version.coerceAtLeast(1L))
        put("asset_id", c.assetId)
        put("stage", c.stage.name.lowercase())
        put("tier", c.tier)
        put("defect_summary", c.defectSummary)
        put("prior_ticket_id", c.priorTicketId?.let(::JsonPrimitive) ?: JsonNull)
        put("requested_remedy", c.requestedRemedy.name.lowercase())
        put("timeline", buildJsonArray {
            c.timeline.forEach { entry ->
                add(buildJsonObject { put("date", entry.date); put("note", entry.note) })
            }
        })
        put("created_at_iso", c.createdAtIso)
    }

    private fun analyzedProductToJson(p: AnalyzedProductRecord, uid: String, fallbackMs: Long): JsonObject = buildJsonObject {
        put("user_id", uid)
        put("id", p.id)
        put("schema_version", VaultV2SyncLogic.SCHEMA_VERSION)
        put("updated_at_ms", if (p.updatedAtMs > 0L) p.updatedAtMs else fallbackMs)
        put("deleted_at_ms", JsonNull)
        put("version", p.version.coerceAtLeast(1L))
        put("product_name", p.productName)
        put("category_label", p.categoryLabel)
        put("brand", p.brand?.let(::JsonPrimitive) ?: JsonNull)
        put("age_months", p.ageMonths)
        put("estimated_total_months", p.estimatedTotalMonths)
        put("estimated_remaining_days", p.estimatedRemainingDays)
        put("life_used_percent", p.lifeUsedPercent)
        put("confidence_note", p.confidenceNote)
        put("answers", buildJsonArray {
            p.answers.forEach { a ->
                add(buildJsonObject { put("question", a.question); put("selectedOption", a.selectedOption) })
            }
        })
        put("daily_plan", buildJsonArray {
            p.dailyPlan.forEach { t ->
                add(buildJsonObject {
                    put("id", t.id)
                    put("title", t.title)
                    put("frequency", t.frequency)
                    put("tip", t.tip)
                    put("completedDates", buildJsonArray { t.completedDates.forEach { add(JsonPrimitive(it)) } })
                    put("skippedCount", t.skippedCount)
                })
            }
        })
        put("powered_by_ai", p.poweredByAi)
        put("last_analyzed_iso", p.lastAnalyzedIso)
        put("last_lifecycle_alert_percent", p.lastLifecycleAlertPercent)
        put("last_daily_nudge_date", p.lastDailyNudgeDate?.let(::JsonPrimitive) ?: JsonNull)
        put("last_check_in_date", p.lastCheckInDate?.let(::JsonPrimitive) ?: JsonNull)
    }

    private fun jsonToProfile(o: JsonObject, fallback: UserProfile, emailFallback: String): UserProfile = UserProfile(
        name = o.s("name").ifBlank { fallback.name },
        phone = o.s("phone").ifBlank { fallback.phone },
        email = o.s("email").ifBlank { fallback.email.ifBlank { emailFallback } },
        inboundEmailToken = o.sNull("inbound_email_token") ?: fallback.inboundEmailToken,
        emailReminders = o.b("email_reminders", fallback.emailReminders),
        pushReminders = o.b("push_reminders", fallback.pushReminders),
        localPushReminders = o.b("local_push_reminders", fallback.localPushReminders),
        defaultRemindDays = o["default_remind_days"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull }
            ?.takeIf { it.isNotEmpty() } ?: fallback.defaultRemindDays,
        timezone = o.s("timezone").ifBlank { fallback.timezone }
    )

    private fun jsonToUsageProfile(o: JsonObject, fallback: UsagePatternProfile): UsagePatternProfile = UsagePatternProfile(
        usageIntensity = o.s("usageIntensity").ifBlank { fallback.usageIntensity },
        environmentNote = o.s("environmentNote").ifBlank { fallback.environmentNote },
        totalCheckIns = o.i("totalCheckIns", fallback.totalCheckIns),
        totalSkips = o.i("totalSkips", fallback.totalSkips),
        learnedHints = o["learnedHints"]?.jsonArray?.map { it.jsonPrimitive.content } ?: fallback.learnedHints,
        analyzedCategories = o["analyzedCategories"]?.jsonArray?.map { it.jsonPrimitive.content } ?: fallback.analyzedCategories,
        lastUpdatedIso = o.sNull("lastUpdatedIso") ?: fallback.lastUpdatedIso
    )

    private fun jsonToAsset(o: JsonObject): AssetRecord = AssetRecord(
        id = o.s("id"),
        name = o.s("name").ifBlank { "Untitled item" },
        brand = o.sNull("brand"),
        category = AssetCategory.fromWire(o.s("category")),
        sellerName = o.sNull("seller_name"),
        invoiceNumber = o.sNull("invoice_number"),
        duplicateKey = o.sNull("duplicate_key"),
        gstin = o.sNull("gstin"),
        gstinValid = o.b("gstin_valid", false),
        purchaseDate = o.sNull("purchase_date"),
        amountPaise = o.l("amount_paise", 0L),
        warrantyMonths = o.i("warranty_months", 12),
        warrantyExpiresOn = o.sNull("warranty_expires_on"),
        expectedLifespanMonths = o.i("expected_lifespan_months", 60),
        serialNumber = o.sNull("serial_number"),
        ingestSource = runCatching { IngestSource.valueOf(o.s("ingest_source").ifBlank { "upload" }.uppercase()) }.getOrDefault(IngestSource.UPLOAD),
        notes = o.sNull("notes"),
        createdAtIso = o.s("created_at_iso").ifBlank { DateUtilsIst.nowIso() },
        lastLifecycleAlertPercent = o.i("last_lifecycle_alert_percent", 0),
        updatedAtMs = o.l("updated_at_ms", 0L),
        version = o.l("version", 1L)
    )

    private fun jsonToAttachment(o: JsonObject, localPath: String?): AttachmentRecord = AttachmentRecord(
        id = o.s("id"),
        assetId = o.s("asset_id"),
        fileName = o.s("file_name").ifBlank { "invoice.bin" },
        mimeType = o.s("mime_type").ifBlank { "application/octet-stream" },
        sizeBytes = o.l("size_bytes", 0L),
        kind = runCatching { AttachmentKind.valueOf(o.s("kind").ifBlank { "invoice" }.uppercase()) }.getOrDefault(AttachmentKind.INVOICE),
        localPath = localPath,
        storagePath = o.sNull("storage_path"),
        createdAtIso = o.s("created_at_iso").ifBlank { DateUtilsIst.nowIso() },
        updatedAtMs = o.l("updated_at_ms", 0L),
        version = o.l("version", 1L)
    )

    private fun jsonToLifecycle(o: JsonObject): LifecycleRecord = LifecycleRecord(
        id = o.s("id"),
        assetId = o.sNull("asset_id"),
        kind = runCatching { LifecycleKind.valueOf(o.s("kind").ifBlank { "maintenance" }.uppercase()) }.getOrDefault(LifecycleKind.MAINTENANCE),
        title = o.s("title").ifBlank { "Reminder" },
        dueDate = o.s("due_date"),
        repeatIntervalDays = o.iNull("repeat_interval_days"),
        lastCompletedAtIso = o.sNull("last_completed_at_iso"),
        remindDays = o["remind_days"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull }
            ?.takeIf { it.isNotEmpty() } ?: listOf(30, 7, 1),
        doneAtIso = o.sNull("done_at_iso"),
        lastNotifiedDate = o.sNull("last_notified_date"),
        updatedAtMs = o.l("updated_at_ms", 0L),
        version = o.l("version", 1L)
    )

    private fun jsonToClaim(o: JsonObject): ClaimRecord = ClaimRecord(
        id = o.s("id"),
        assetId = o.s("asset_id"),
        stage = runCatching { ClaimStage.valueOf(o.s("stage").ifBlank { "seller" }.uppercase()) }.getOrDefault(ClaimStage.SELLER),
        tier = o.s("tier").ifBlank { "free" },
        defectSummary = o.s("defect_summary"),
        priorTicketId = o.sNull("prior_ticket_id"),
        requestedRemedy = runCatching { ClaimRemedy.valueOf(o.s("requested_remedy").ifBlank { "repair" }.uppercase()) }.getOrDefault(ClaimRemedy.REPAIR),
        timeline = o["timeline"]?.jsonArray?.mapNotNull { el ->
            runCatching {
                val e = el.jsonObject
                ClaimTimelineEntry(e.s("date"), e.s("note"))
            }.getOrNull()
        } ?: emptyList(),
        createdAtIso = o.s("created_at_iso").ifBlank { DateUtilsIst.nowIso() },
        updatedAtMs = o.l("updated_at_ms", 0L),
        version = o.l("version", 1L)
    )

    private fun jsonToAnalyzedProduct(o: JsonObject): AnalyzedProductRecord = AnalyzedProductRecord(
        id = o.s("id"),
        productName = o.s("product_name"),
        categoryLabel = o.s("category_label").ifBlank { "Other" },
        brand = o.sNull("brand"),
        ageMonths = o.i("age_months", 0),
        estimatedTotalMonths = o.i("estimated_total_months", 12),
        estimatedRemainingDays = o.l("estimated_remaining_days", 0L),
        lifeUsedPercent = o.i("life_used_percent", 0),
        confidenceNote = o.s("confidence_note"),
        answers = o["answers"]?.jsonArray?.mapNotNull { el ->
            runCatching {
                val a = el.jsonObject
                AnalyzerAnswer(a.s("question"), a.s("selectedOption"))
            }.getOrNull()
        } ?: emptyList(),
        dailyPlan = o["daily_plan"]?.jsonArray?.mapNotNull { el ->
            runCatching {
                val t = el.jsonObject
                AnalyzerDailyTask(
                    id = t.s("id"),
                    title = t.s("title"),
                    frequency = t.s("frequency").ifBlank { "Daily" },
                    tip = t.s("tip"),
                    completedDates = t["completedDates"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList(),
                    skippedCount = t.i("skippedCount", 0)
                )
            }.getOrNull()
        } ?: emptyList(),
        poweredByAi = o.b("powered_by_ai", false),
        lastAnalyzedIso = o.s("last_analyzed_iso").ifBlank { DateUtilsIst.nowIso() },
        lastLifecycleAlertPercent = o.i("last_lifecycle_alert_percent", 0),
        lastDailyNudgeDate = o.sNull("last_daily_nudge_date"),
        lastCheckInDate = o.sNull("last_check_in_date"),
        updatedAtMs = o.l("updated_at_ms", 0L),
        version = o.l("version", 1L)
    )
}
