package `in`.billsafe.app.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.firestore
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
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.SecureRandom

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
            return OwnerGuardOutcome(false, "No signed-in Firebase account.")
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
}

sealed class V2SyncResult {
    data class Success(
        val mergedState: VaultState,
        val directionLabel: String,
        val syncedAtIso: String,
        val ownerIsolated: Boolean = false
    ) : V2SyncResult()

    data object RulesPendingFallback : V2SyncResult()
    data class Failure(val message: String) : V2SyncResult()
}

/**
 * Firestore v2 per-record sync engine under `users/{uid}/`.
 * - Shares identical schema & conflict resolution with Web (`@billsafe/core/vaultSchema.ts`).
 * - Never deletes or overwrites legacy `vault_states` or `web_vault_states` documents during migration.
 * - Guards against cross-user local data uploads.
 */
object VaultV2SyncEngine {
    private const val MAX_BATCH_OPS = 420
    private fun db() = Firebase.firestore(FirebaseSyncClient.DATABASE_ID)

    suspend fun syncVault(localState: VaultState): V2SyncResult = withContext(Dispatchers.IO) {
        val user = Firebase.auth.currentUser
            ?: return@withContext V2SyncResult.Failure("Please sign in to sync your vault.")
        val uid = user.uid
        val nowMs = System.currentTimeMillis()
        val nowIso = DateUtilsIst.nowIso()

        val guard = VaultV2SyncLogic.checkOwnerGuard(
            localOwnerUid = localState.ownerUid,
            activeUid = uid,
            localRecordCount = VaultV2SyncLogic.totalRecordCount(localState)
        )
        // If local vault belongs to another account, NEVER upload its records into the signed-in account.
        val safeLocalState = if (guard.canUploadLocal) {
            localState.copy(ownerUid = uid)
        } else {
            VaultState(schemaVersion = 2, ownerUid = uid)
        }

        try {
            val firestore = db()
            val profileRef = firestore.collection(VaultV2SyncLogic.COL_USERS).document(uid)
            val profileSnap = profileRef.get().await()

            if (!profileSnap.exists()) {
                // First v2 sync for this user -> check if legacy docs exist (without touching them).
                val androidLegacy = firestore.collection(FirebaseSyncClient.COLLECTION_VAULT_STATES).document(uid).get().await()
                val webLegacy = firestore.collection(FirebaseSyncClient.COLLECTION_WEB_VAULT_STATES).document(uid).get().await()

                val seedState = if (!androidLegacy.exists() && !webLegacy.exists()) {
                    safeLocalState.copy(
                        ownerUid = uid,
                        profile = safeLocalState.profile.copy(
                            email = safeLocalState.profile.email.ifBlank { user.email.orEmpty() },
                            inboundEmailToken = safeLocalState.profile.inboundEmailToken
                                ?: VaultV2SyncLogic.generateInboundToken()
                        )
                    )
                } else {
                    // Use existing safe local state combined with whatever the user already has;
                    // Web also migrates both legacy collections non-destructively when v2 rules go live.
                    safeLocalState.copy(
                        ownerUid = uid,
                        profile = safeLocalState.profile.copy(
                            email = safeLocalState.profile.email.ifBlank { user.email.orEmpty() },
                            inboundEmailToken = safeLocalState.profile.inboundEmailToken
                                ?: VaultV2SyncLogic.generateInboundToken()
                        )
                    )
                }

                // Write profile + current records under users/{uid}/ in batches.
                val initialWrites = mutableListOf<Pair<List<String>, Map<String, Any?>>>()
                initialWrites += listOf(VaultV2SyncLogic.COL_USERS, uid) to profileToMap(seedState, uid, nowMs)
                seedState.assets.forEach { a ->
                    initialWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_ASSETS, a.id) to assetToMap(a, uid, nowMs, null)
                }
                seedState.attachments.forEach { att ->
                    initialWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_ATTACHMENTS, att.id) to attachmentToMap(att, uid, nowMs, null)
                }
                seedState.lifecycles.forEach { lc ->
                    initialWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_LIFECYCLES, lc.id) to lifecycleToMap(lc, uid, nowMs, null)
                }
                seedState.claims.forEach { c ->
                    initialWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_CLAIMS, c.id) to claimToMap(c, uid, nowMs, null)
                }
                seedState.analyzedProducts.forEach { p ->
                    initialWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_ANALYZED_PRODUCTS, p.id) to analyzedProductToMap(p, uid, nowMs, null)
                }
                commitBatches(firestore, initialWrites)
                return@withContext V2SyncResult.Success(
                    mergedState = seedState.copy(lastUpdatedIso = nowIso),
                    directionLabel = if (!guard.canUploadLocal) "Isolated account · initialized v2" else "Synced v2 vault",
                    syncedAtIso = nowIso,
                    ownerIsolated = !guard.canUploadLocal
                )
            }

            // Fetch all v2 subcollections under users/{uid}/
            val remoteProfileMap = profileSnap.data.orEmpty()
            val remoteAssets = fetchCollection(firestore, uid, VaultV2SyncLogic.SUB_ASSETS)
            val remoteAtts = fetchCollection(firestore, uid, VaultV2SyncLogic.SUB_ATTACHMENTS)
            val remoteLcs = fetchCollection(firestore, uid, VaultV2SyncLogic.SUB_LIFECYCLES)
            val remoteClaims = fetchCollection(firestore, uid, VaultV2SyncLogic.SUB_CLAIMS)
            val remoteProds = fetchCollection(firestore, uid, VaultV2SyncLogic.SUB_ANALYZED_PRODUCTS)

            val pendingWrites = mutableListOf<Pair<List<String>, Map<String, Any?>>>()
            val nextTombstones = mutableListOf<TombstoneEntry>()

            // Merge Assets
            val assetMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_ASSETS,
                safeLocalState.assets.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocalState.tombstones,
                remoteAssets.mapValues { (_, m) -> metaOf(m) }
            )
            val localAssetMap = safeLocalState.assets.associateBy { it.id }
            val mergedAssets = assetMerge.first.mapNotNull { id ->
                if (id in assetMerge.third) localAssetMap[id]
                else remoteAssets[id]?.let { mapToAsset(id, it) } ?: localAssetMap[id]
            }
            nextTombstones.addAll(assetMerge.second)
            assetMerge.third.forEach { id ->
                val tomb = assetMerge.second.firstOrNull { it.id == id }
                val rec = localAssetMap[id]
                if (tomb != null) {
                    pendingWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_ASSETS, id) to
                        tombstoneMap(id, uid, tomb, remoteAssets[id])
                } else if (rec != null) {
                    pendingWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_ASSETS, id) to
                        assetToMap(rec, uid, nowMs, null)
                }
            }

            // Merge Attachments
            val attMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_ATTACHMENTS,
                safeLocalState.attachments.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocalState.tombstones,
                remoteAtts.mapValues { (_, m) -> metaOf(m) }
            )
            val localAttMap = safeLocalState.attachments.associateBy { it.id }
            val mergedAtts = attMerge.first.mapNotNull { id ->
                val localPath = localAttMap[id]?.localPath
                if (id in attMerge.third) localAttMap[id]
                else remoteAtts[id]?.let { mapToAttachment(id, it, localPath) } ?: localAttMap[id]
            }
            nextTombstones.addAll(attMerge.second)
            attMerge.third.forEach { id ->
                val tomb = attMerge.second.firstOrNull { it.id == id }
                val rec = localAttMap[id]
                if (tomb != null) {
                    pendingWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_ATTACHMENTS, id) to
                        tombstoneMap(id, uid, tomb, remoteAtts[id])
                } else if (rec != null) {
                    pendingWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_ATTACHMENTS, id) to
                        attachmentToMap(rec, uid, nowMs, null)
                }
            }

            // Merge Lifecycles
            val lcMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_LIFECYCLES,
                safeLocalState.lifecycles.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocalState.tombstones,
                remoteLcs.mapValues { (_, m) -> metaOf(m) }
            )
            val localLcMap = safeLocalState.lifecycles.associateBy { it.id }
            val mergedLcs = lcMerge.first.mapNotNull { id ->
                if (id in lcMerge.third) localLcMap[id]
                else remoteLcs[id]?.let { mapToLifecycle(id, it) } ?: localLcMap[id]
            }
            nextTombstones.addAll(lcMerge.second)
            lcMerge.third.forEach { id ->
                val tomb = lcMerge.second.firstOrNull { it.id == id }
                val rec = localLcMap[id]
                if (tomb != null) {
                    pendingWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_LIFECYCLES, id) to
                        tombstoneMap(id, uid, tomb, remoteLcs[id])
                } else if (rec != null) {
                    pendingWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_LIFECYCLES, id) to
                        lifecycleToMap(rec, uid, nowMs, null)
                }
            }

            // Merge Claims
            val claimMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_CLAIMS,
                safeLocalState.claims.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocalState.tombstones,
                remoteClaims.mapValues { (_, m) -> metaOf(m) }
            )
            val localClaimMap = safeLocalState.claims.associateBy { it.id }
            val mergedClaims = claimMerge.first.mapNotNull { id ->
                if (id in claimMerge.third) localClaimMap[id]
                else remoteClaims[id]?.let { mapToClaim(id, it) } ?: localClaimMap[id]
            }
            nextTombstones.addAll(claimMerge.second)
            claimMerge.third.forEach { id ->
                val tomb = claimMerge.second.firstOrNull { it.id == id }
                val rec = localClaimMap[id]
                if (tomb != null) {
                    pendingWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_CLAIMS, id) to
                        tombstoneMap(id, uid, tomb, remoteClaims[id])
                } else if (rec != null) {
                    pendingWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_CLAIMS, id) to
                        claimToMap(rec, uid, nowMs, null)
                }
            }

            // Merge Analyzed Products
            val prodMerge = VaultV2SyncLogic.mergeByMeta(
                VaultV2SyncLogic.SUB_ANALYZED_PRODUCTS,
                safeLocalState.analyzedProducts.associate { it.id to (it.updatedAtMs to it.version) },
                safeLocalState.tombstones,
                remoteProds.mapValues { (_, m) -> metaOf(m) }
            )
            val localProdMap = safeLocalState.analyzedProducts.associateBy { it.id }
            val mergedProds = prodMerge.first.mapNotNull { id ->
                if (id in prodMerge.third) localProdMap[id]
                else remoteProds[id]?.let { mapToAnalyzedProduct(id, it) } ?: localProdMap[id]
            }
            nextTombstones.addAll(prodMerge.second)
            prodMerge.third.forEach { id ->
                val tomb = prodMerge.second.firstOrNull { it.id == id }
                val rec = localProdMap[id]
                if (tomb != null) {
                    pendingWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_ANALYZED_PRODUCTS, id) to
                        tombstoneMap(id, uid, tomb, remoteProds[id])
                } else if (rec != null) {
                    pendingWrites += listOf(VaultV2SyncLogic.COL_USERS, uid, VaultV2SyncLogic.SUB_ANALYZED_PRODUCTS, id) to
                        analyzedProductToMap(rec, uid, nowMs, null)
                }
            }

            if (pendingWrites.isNotEmpty()) {
                commitBatches(firestore, pendingWrites)
            }

            val mergedProfile = mapToProfile(remoteProfileMap, safeLocalState.profile, user.email.orEmpty())
            val mergedUsage = mapToUsageProfile(remoteProfileMap["usageProfile"], safeLocalState.usageProfile)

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
                pendingWrites.isNotEmpty() -> "Synced ${pendingWrites.size} record(s)"
                else -> "Up to date"
            }
            V2SyncResult.Success(merged, label, nowIso, ownerIsolated = !guard.canUploadLocal)
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                V2SyncResult.RulesPendingFallback
            } else {
                V2SyncResult.Failure(e.message ?: "Cloud sync failed")
            }
        } catch (e: Exception) {
            V2SyncResult.Failure(e.message ?: "Cloud sync failed")
        }
    }

    private suspend fun fetchCollection(
        firestore: com.google.firebase.firestore.FirebaseFirestore,
        uid: String,
        sub: String
    ): Map<String, Map<String, Any?>> {
        val snap = firestore.collection(VaultV2SyncLogic.COL_USERS).document(uid).collection(sub).get().await()
        return snap.documents.associate { it.id to it.data.orEmpty() }
    }

    private suspend fun commitBatches(
        firestore: com.google.firebase.firestore.FirebaseFirestore,
        writes: List<Pair<List<String>, Map<String, Any?>>>
    ) {
        writes.chunked(MAX_BATCH_OPS).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { (segments, data) ->
                var ref = firestore.collection(segments[0]).document(segments[1])
                var idx = 2
                while (idx + 1 < segments.size) {
                    ref = ref.collection(segments[idx]).document(segments[idx + 1])
                    idx += 2
                }
                batch.set(ref, data + ("updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()
        }
    }

    private fun metaOf(map: Map<String, Any?>): Triple<Long, Long, Long?> {
        val updatedAtMs = (map["updatedAtMs"] as? Number)?.toLong() ?: 0L
        val version = (map["version"] as? Number)?.toLong() ?: 1L
        val deletedAtMs = (map["deletedAtMs"] as? Number)?.toLong()
        return Triple(updatedAtMs, version, deletedAtMs)
    }

    private fun tombstoneMap(
        id: String,
        uid: String,
        tomb: TombstoneEntry,
        existingRemote: Map<String, Any?>?
    ): Map<String, Any?> {
        val base = LinkedHashMap<String, Any?>()
        if (existingRemote != null) base.putAll(existingRemote)
        base["id"] = id
        base["uid"] = uid
        base["schemaVersion"] = VaultV2SyncLogic.SCHEMA_VERSION
        base["updatedAtMs"] = tomb.updatedAtMs
        base["deletedAtMs"] = tomb.deletedAtMs
        base["version"] = tomb.version
        return base
    }

    private fun profileToMap(state: VaultState, uid: String, nowMs: Long): Map<String, Any?> = mapOf(
        "uid" to uid,
        "schemaVersion" to VaultV2SyncLogic.SCHEMA_VERSION,
        "email" to state.profile.email,
        "name" to state.profile.name,
        "phone" to state.profile.phone,
        "inboundEmailToken" to (state.profile.inboundEmailToken ?: VaultV2SyncLogic.generateInboundToken()),
        "lastVerificationCode" to null,
        "lastVerificationAt" to null,
        "planTier" to "free",
        "emailReminders" to state.profile.emailReminders,
        "pushReminders" to state.profile.pushReminders,
        "localPushReminders" to state.profile.localPushReminders,
        "defaultRemindDays" to state.profile.defaultRemindDays,
        "timezone" to state.profile.timezone,
        "usageProfile" to mapOf(
            "usageIntensity" to state.usageProfile.usageIntensity,
            "environmentNote" to state.usageProfile.environmentNote,
            "totalCheckIns" to state.usageProfile.totalCheckIns,
            "totalSkips" to state.usageProfile.totalSkips,
            "learnedHints" to state.usageProfile.learnedHints,
            "analyzedCategories" to state.usageProfile.analyzedCategories,
            "lastUpdatedIso" to state.usageProfile.lastUpdatedIso
        ),
        "updatedAtMs" to nowMs,
        "version" to 1L
    )

    private fun assetToMap(a: AssetRecord, uid: String, fallbackMs: Long, deletedAtMs: Long?): Map<String, Any?> = mapOf(
        "id" to a.id,
        "uid" to uid,
        "schemaVersion" to VaultV2SyncLogic.SCHEMA_VERSION,
        "updatedAtMs" to (if (a.updatedAtMs > 0L) a.updatedAtMs else fallbackMs),
        "deletedAtMs" to deletedAtMs,
        "version" to a.version.coerceAtLeast(1L),
        "name" to a.name,
        "brand" to a.brand,
        "category" to a.category.wireName,
        "sellerName" to a.sellerName,
        "invoiceNumber" to a.invoiceNumber,
        "duplicateKey" to a.duplicateKey,
        "gstin" to a.gstin,
        "gstinValid" to a.gstinValid,
        "purchaseDate" to a.purchaseDate,
        "amountPaise" to a.amountPaise,
        "warrantyMonths" to a.warrantyMonths,
        "warrantyExpiresOn" to a.warrantyExpiresOn,
        "expectedLifespanMonths" to a.expectedLifespanMonths,
        "serialNumber" to a.serialNumber,
        "ingestSource" to a.ingestSource.name.lowercase(),
        "notes" to a.notes,
        "createdAtIso" to a.createdAtIso,
        "lastLifecycleAlertPercent" to a.lastLifecycleAlertPercent
    )

    private fun attachmentToMap(att: AttachmentRecord, uid: String, fallbackMs: Long, deletedAtMs: Long?): Map<String, Any?> = mapOf(
        "id" to att.id,
        "uid" to uid,
        "schemaVersion" to VaultV2SyncLogic.SCHEMA_VERSION,
        "updatedAtMs" to (if (att.updatedAtMs > 0L) att.updatedAtMs else fallbackMs),
        "deletedAtMs" to deletedAtMs,
        "version" to att.version.coerceAtLeast(1L),
        "assetId" to att.assetId,
        "fileName" to att.fileName,
        "mimeType" to att.mimeType,
        "sizeBytes" to att.sizeBytes,
        "storagePath" to att.storagePath,
        "kind" to att.kind.name.lowercase(),
        "createdAtIso" to att.createdAtIso
    )

    private fun lifecycleToMap(lc: LifecycleRecord, uid: String, fallbackMs: Long, deletedAtMs: Long?): Map<String, Any?> = mapOf(
        "id" to lc.id,
        "uid" to uid,
        "schemaVersion" to VaultV2SyncLogic.SCHEMA_VERSION,
        "updatedAtMs" to (if (lc.updatedAtMs > 0L) lc.updatedAtMs else fallbackMs),
        "deletedAtMs" to deletedAtMs,
        "version" to lc.version.coerceAtLeast(1L),
        "assetId" to lc.assetId,
        "kind" to lc.kind.name.lowercase(),
        "title" to lc.title,
        "dueDate" to lc.dueDate,
        "repeatIntervalDays" to lc.repeatIntervalDays,
        "lastCompletedAtIso" to lc.lastCompletedAtIso,
        "remindDays" to lc.remindDays,
        "doneAtIso" to lc.doneAtIso,
        "lastNotifiedDate" to lc.lastNotifiedDate
    )

    private fun claimToMap(c: ClaimRecord, uid: String, fallbackMs: Long, deletedAtMs: Long?): Map<String, Any?> = mapOf(
        "id" to c.id,
        "uid" to uid,
        "schemaVersion" to VaultV2SyncLogic.SCHEMA_VERSION,
        "updatedAtMs" to (if (c.updatedAtMs > 0L) c.updatedAtMs else fallbackMs),
        "deletedAtMs" to deletedAtMs,
        "version" to c.version.coerceAtLeast(1L),
        "assetId" to c.assetId,
        "stage" to c.stage.name.lowercase(),
        "tier" to c.tier,
        "defectSummary" to c.defectSummary,
        "priorTicketId" to c.priorTicketId,
        "requestedRemedy" to c.requestedRemedy.name.lowercase(),
        "timeline" to c.timeline.map { mapOf("date" to it.date, "note" to it.note) },
        "createdAtIso" to c.createdAtIso
    )

    private fun analyzedProductToMap(p: AnalyzedProductRecord, uid: String, fallbackMs: Long, deletedAtMs: Long?): Map<String, Any?> = mapOf(
        "id" to p.id,
        "uid" to uid,
        "schemaVersion" to VaultV2SyncLogic.SCHEMA_VERSION,
        "updatedAtMs" to (if (p.updatedAtMs > 0L) p.updatedAtMs else fallbackMs),
        "deletedAtMs" to deletedAtMs,
        "version" to p.version.coerceAtLeast(1L),
        "productName" to p.productName,
        "categoryLabel" to p.categoryLabel,
        "brand" to p.brand,
        "ageMonths" to p.ageMonths,
        "estimatedTotalMonths" to p.estimatedTotalMonths,
        "estimatedRemainingDays" to p.estimatedRemainingDays,
        "lifeUsedPercent" to p.lifeUsedPercent,
        "confidenceNote" to p.confidenceNote,
        "answers" to p.answers.map { mapOf("question" to it.question, "selectedOption" to it.selectedOption) },
        "dailyPlan" to p.dailyPlan.map {
            mapOf(
                "id" to it.id,
                "title" to it.title,
                "frequency" to it.frequency,
                "tip" to it.tip,
                "completedDates" to it.completedDates,
                "skippedCount" to it.skippedCount
            )
        },
        "poweredByAi" to p.poweredByAi,
        "lastAnalyzedIso" to p.lastAnalyzedIso,
        "lastLifecycleAlertPercent" to p.lastLifecycleAlertPercent,
        "lastDailyNudgeDate" to p.lastDailyNudgeDate,
        "lastCheckInDate" to p.lastCheckInDate
    )

    private fun mapToProfile(remote: Map<String, Any?>, fallback: UserProfile, emailFallback: String): UserProfile = UserProfile(
        name = (remote["name"] as? String).orEmpty().ifBlank { fallback.name },
        phone = (remote["phone"] as? String).orEmpty().ifBlank { fallback.phone },
        email = (remote["email"] as? String).orEmpty().ifBlank { fallback.email.ifBlank { emailFallback } },
        inboundEmailToken = (remote["inboundEmailToken"] as? String)?.takeIf { it.isNotBlank() } ?: fallback.inboundEmailToken,
        emailReminders = (remote["emailReminders"] as? Boolean) ?: fallback.emailReminders,
        pushReminders = (remote["pushReminders"] as? Boolean) ?: fallback.pushReminders,
        localPushReminders = (remote["localPushReminders"] as? Boolean) ?: fallback.localPushReminders,
        defaultRemindDays = (remote["defaultRemindDays"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }
            ?.takeIf { it.isNotEmpty() } ?: fallback.defaultRemindDays,
        timezone = (remote["timezone"] as? String)?.takeIf { it.isNotBlank() } ?: fallback.timezone
    )

    @Suppress("UNCHECKED_CAST")
    private fun mapToUsageProfile(raw: Any?, fallback: UsagePatternProfile): UsagePatternProfile {
        val m = raw as? Map<String, Any?> ?: return fallback
        return UsagePatternProfile(
            usageIntensity = (m["usageIntensity"] as? String) ?: fallback.usageIntensity,
            environmentNote = (m["environmentNote"] as? String) ?: fallback.environmentNote,
            totalCheckIns = (m["totalCheckIns"] as? Number)?.toInt() ?: fallback.totalCheckIns,
            totalSkips = (m["totalSkips"] as? Number)?.toInt() ?: fallback.totalSkips,
            learnedHints = (m["learnedHints"] as? List<*>)?.filterIsInstance<String>() ?: fallback.learnedHints,
            analyzedCategories = (m["analyzedCategories"] as? List<*>)?.filterIsInstance<String>() ?: fallback.analyzedCategories,
            lastUpdatedIso = m["lastUpdatedIso"] as? String ?: fallback.lastUpdatedIso
        )
    }

    private fun mapToAsset(id: String, m: Map<String, Any?>): AssetRecord = AssetRecord(
        id = id,
        name = (m["name"] as? String).orEmpty().ifBlank { "Untitled item" },
        brand = m["brand"] as? String,
        category = AssetCategory.fromWire((m["category"] as? String).orEmpty()),
        sellerName = m["sellerName"] as? String,
        invoiceNumber = m["invoiceNumber"] as? String,
        duplicateKey = m["duplicateKey"] as? String,
        gstin = m["gstin"] as? String,
        gstinValid = (m["gstinValid"] as? Boolean) ?: false,
        purchaseDate = m["purchaseDate"] as? String,
        amountPaise = (m["amountPaise"] as? Number)?.toLong() ?: 0L,
        warrantyMonths = (m["warrantyMonths"] as? Number)?.toInt() ?: 12,
        warrantyExpiresOn = m["warrantyExpiresOn"] as? String,
        expectedLifespanMonths = (m["expectedLifespanMonths"] as? Number)?.toInt() ?: 60,
        serialNumber = m["serialNumber"] as? String,
        ingestSource = runCatching { IngestSource.valueOf(((m["ingestSource"] as? String) ?: "upload").uppercase()) }
            .getOrDefault(IngestSource.UPLOAD),
        notes = m["notes"] as? String,
        createdAtIso = (m["createdAtIso"] as? String).orEmpty().ifBlank { DateUtilsIst.nowIso() },
        lastLifecycleAlertPercent = (m["lastLifecycleAlertPercent"] as? Number)?.toInt() ?: 0,
        updatedAtMs = (m["updatedAtMs"] as? Number)?.toLong() ?: 0L,
        version = (m["version"] as? Number)?.toLong() ?: 1L
    )

    private fun mapToAttachment(id: String, m: Map<String, Any?>, localPath: String?): AttachmentRecord = AttachmentRecord(
        id = id,
        assetId = (m["assetId"] as? String).orEmpty(),
        fileName = (m["fileName"] as? String).orEmpty().ifBlank { "invoice.bin" },
        mimeType = (m["mimeType"] as? String).orEmpty().ifBlank { "application/octet-stream" },
        sizeBytes = (m["sizeBytes"] as? Number)?.toLong() ?: 0L,
        kind = runCatching { AttachmentKind.valueOf(((m["kind"] as? String) ?: "invoice").uppercase()) }
            .getOrDefault(AttachmentKind.INVOICE),
        localPath = localPath,
        storagePath = m["storagePath"] as? String,
        createdAtIso = (m["createdAtIso"] as? String).orEmpty().ifBlank { DateUtilsIst.nowIso() },
        updatedAtMs = (m["updatedAtMs"] as? Number)?.toLong() ?: 0L,
        version = (m["version"] as? Number)?.toLong() ?: 1L
    )

    private fun mapToLifecycle(id: String, m: Map<String, Any?>): LifecycleRecord = LifecycleRecord(
        id = id,
        assetId = m["assetId"] as? String,
        kind = runCatching { LifecycleKind.valueOf(((m["kind"] as? String) ?: "maintenance").uppercase()) }
            .getOrDefault(LifecycleKind.MAINTENANCE),
        title = (m["title"] as? String).orEmpty().ifBlank { "Reminder" },
        dueDate = (m["dueDate"] as? String).orEmpty(),
        repeatIntervalDays = (m["repeatIntervalDays"] as? Number)?.toInt(),
        lastCompletedAtIso = m["lastCompletedAtIso"] as? String,
        remindDays = (m["remindDays"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }
            ?.takeIf { it.isNotEmpty() } ?: listOf(30, 7, 1),
        doneAtIso = m["doneAtIso"] as? String,
        lastNotifiedDate = m["lastNotifiedDate"] as? String,
        updatedAtMs = (m["updatedAtMs"] as? Number)?.toLong() ?: 0L,
        version = (m["version"] as? Number)?.toLong() ?: 1L
    )

    @Suppress("UNCHECKED_CAST")
    private fun mapToClaim(id: String, m: Map<String, Any?>): ClaimRecord {
        val timeline = (m["timeline"] as? List<*>)?.mapNotNull { raw ->
            val entry = raw as? Map<String, Any?> ?: return@mapNotNull null
            ClaimTimelineEntry(
                date = (entry["date"] as? String).orEmpty(),
                note = (entry["note"] as? String).orEmpty()
            )
        } ?: emptyList()
        return ClaimRecord(
            id = id,
            assetId = (m["assetId"] as? String).orEmpty(),
            stage = runCatching { ClaimStage.valueOf(((m["stage"] as? String) ?: "seller").uppercase()) }
                .getOrDefault(ClaimStage.SELLER),
            tier = (m["tier"] as? String) ?: "free",
            defectSummary = (m["defectSummary"] as? String).orEmpty(),
            priorTicketId = m["priorTicketId"] as? String,
            requestedRemedy = runCatching { ClaimRemedy.valueOf(((m["requestedRemedy"] as? String) ?: "repair").uppercase()) }
                .getOrDefault(ClaimRemedy.REPAIR),
            timeline = timeline,
            createdAtIso = (m["createdAtIso"] as? String).orEmpty().ifBlank { DateUtilsIst.nowIso() },
            updatedAtMs = (m["updatedAtMs"] as? Number)?.toLong() ?: 0L,
            version = (m["version"] as? Number)?.toLong() ?: 1L
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun mapToAnalyzedProduct(id: String, m: Map<String, Any?>): AnalyzedProductRecord = AnalyzedProductRecord(
        id = id,
        productName = (m["productName"] as? String).orEmpty(),
        categoryLabel = (m["categoryLabel"] as? String).orEmpty().ifBlank { "Other" },
        brand = m["brand"] as? String,
        ageMonths = (m["ageMonths"] as? Number)?.toInt() ?: 0,
        estimatedTotalMonths = (m["estimatedTotalMonths"] as? Number)?.toInt() ?: 12,
        estimatedRemainingDays = (m["estimatedRemainingDays"] as? Number)?.toLong() ?: 0L,
        lifeUsedPercent = (m["lifeUsedPercent"] as? Number)?.toInt() ?: 0,
        confidenceNote = (m["confidenceNote"] as? String).orEmpty(),
        answers = (m["answers"] as? List<*>)?.mapNotNull { raw ->
            val a = raw as? Map<String, Any?> ?: return@mapNotNull null
            AnalyzerAnswer(
                question = (a["question"] as? String).orEmpty(),
                selectedOption = (a["selectedOption"] as? String).orEmpty()
            )
        } ?: emptyList(),
        dailyPlan = (m["dailyPlan"] as? List<*>)?.mapNotNull { raw ->
            val t = raw as? Map<String, Any?> ?: return@mapNotNull null
            AnalyzerDailyTask(
                id = (t["id"] as? String).orEmpty(),
                title = (t["title"] as? String).orEmpty(),
                frequency = (t["frequency"] as? String).orEmpty().ifBlank { "Daily" },
                tip = (t["tip"] as? String).orEmpty(),
                completedDates = (t["completedDates"] as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
                skippedCount = (t["skippedCount"] as? Number)?.toInt() ?: 0
            )
        } ?: emptyList(),
        poweredByAi = (m["poweredByAi"] as? Boolean) ?: false,
        lastAnalyzedIso = (m["lastAnalyzedIso"] as? String).orEmpty().ifBlank { DateUtilsIst.nowIso() },
        lastLifecycleAlertPercent = (m["lastLifecycleAlertPercent"] as? Number)?.toInt() ?: 0,
        lastDailyNudgeDate = m["lastDailyNudgeDate"] as? String,
        lastCheckInDate = m["lastCheckInDate"] as? String,
        updatedAtMs = (m["updatedAtMs"] as? Number)?.toLong() ?: 0L,
        version = (m["version"] as? Number)?.toLong() ?: 1L
    )
}
