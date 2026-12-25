package `in`.billsafe.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import `in`.billsafe.app.core.AnalyzedProductRecord
import `in`.billsafe.app.core.AssetCategory
import `in`.billsafe.app.core.AssetRecord
import `in`.billsafe.app.core.AttachmentKind
import `in`.billsafe.app.core.AttachmentRecord
import `in`.billsafe.app.core.ClaimReadinessEngine
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.GstinEngine
import `in`.billsafe.app.core.IngestSource
import `in`.billsafe.app.core.LifespanEngine
import `in`.billsafe.app.core.LifecycleKind
import `in`.billsafe.app.core.LifecycleRecord
import `in`.billsafe.app.core.MaintenancePreset
import `in`.billsafe.app.core.TombstoneEntry
import `in`.billsafe.app.core.UsagePatternProfile
import `in`.billsafe.app.core.UserProfile
import `in`.billsafe.app.core.VaultState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SavedAttachmentDraft(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val localPath: String
)

data class LifecycleToggleOutcome(
    val previous: LifecycleRecord,
    val message: String
)

data class VaultLoadResult(
    val state: VaultState,
    val warningMessage: String? = null,
    val corruptBackupFile: File? = null,
    val restoredFromBackup: Boolean = false
)

object VaultFileStorage {
    fun loadWithRecovery(
        vaultFile: File,
        backupFile: File,
        json: Json
    ): VaultLoadResult {
        if (!vaultFile.exists()) {
            if (backupFile.exists()) {
                val backupLoaded = runCatching {
                    json.decodeFromString<VaultState>(backupFile.readText())
                }.getOrNull()
                if (backupLoaded != null) {
                    val restored = writeAtomic(vaultFile, json.encodeToString(backupLoaded))
                    val warning = if (restored.isSuccess) {
                        "Your main vault file was missing and was restored from the backup."
                    } else {
                        "Your main vault file was missing. Loaded from backup, but could not re-save it."
                    }
                    return VaultLoadResult(
                        state = backupLoaded,
                        warningMessage = warning,
                        restoredFromBackup = true
                    )
                }
            }
            return VaultLoadResult(state = VaultState())
        }

        val loaded = runCatching {
            json.decodeFromString<VaultState>(vaultFile.readText())
        }.getOrNull()
        if (loaded != null) {
            return VaultLoadResult(state = loaded)
        }

        // Main vault file is corrupted: preserve a timestamped copy before attempting recovery.
        val corruptCopy = File(
            vaultFile.parentFile,
            "billsafe_vault.corrupt-${System.currentTimeMillis()}.json"
        )
        val preserved = runCatching {
            vaultFile.copyTo(corruptCopy, overwrite = true)
        }.isSuccess

        if (backupFile.exists()) {
            val backupLoaded = runCatching {
                json.decodeFromString<VaultState>(backupFile.readText())
            }.getOrNull()
            if (backupLoaded != null) {
                writeAtomic(vaultFile, json.encodeToString(backupLoaded))
                val copyNote = if (preserved) " A copy of the damaged file was saved as ${corruptCopy.name}." else ""
                return VaultLoadResult(
                    state = backupLoaded,
                    warningMessage = "Your saved vault file was corrupted and restored from the last backup.$copyNote",
                    corruptBackupFile = if (preserved) corruptCopy else null,
                    restoredFromBackup = true
                )
            }
        }

        val copyNote = if (preserved) " Saved a copy as ${corruptCopy.name}." else ""
        return VaultLoadResult(
            state = VaultState(),
            warningMessage = "Your saved vault file could not be read and no valid backup was found.$copyNote",
            corruptBackupFile = if (preserved) corruptCopy else null,
            restoredFromBackup = false
        )
    }

    fun writeAtomicWithBackup(
        vaultFile: File,
        backupFile: File,
        encoded: String
    ): Result<Unit> = runCatching {
        val parent = vaultFile.parentFile ?: throw IOException("Missing vault directory.")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IOException("Could not create vault directory.")
        }
        if (vaultFile.exists() && vaultFile.isDirectory) {
            throw IOException("Vault target path is a directory.")
        }
        // Only rotate the backup from an existing readable regular vault file.
        if (vaultFile.exists() && vaultFile.isFile && vaultFile.length() > 0L) {
            val bakTmp = File(parent, "${backupFile.name}.tmp")
            FileOutputStream(bakTmp).use { out ->
                vaultFile.inputStream().use { input -> input.copyTo(out) }
                out.flush()
                out.fd.sync()
            }
            if (!bakTmp.renameTo(backupFile)) {
                bakTmp.copyTo(backupFile, overwrite = true)
                bakTmp.delete()
            }
        }
        writeAtomic(vaultFile, encoded).getOrThrow()
    }

    private fun writeAtomic(targetFile: File, encoded: String): Result<Unit> = runCatching {
        val parent = targetFile.parentFile ?: throw IOException("Missing target directory.")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IOException("Could not create target directory.")
        }
        val tmp = File(parent, "${targetFile.name}.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(encoded.toByteArray(Charsets.UTF_8))
            out.flush()
            out.fd.sync()
        }
        if (!tmp.renameTo(targetFile)) {
            tmp.copyTo(targetFile, overwrite = true)
            if (!tmp.delete()) {
                tmp.deleteOnExit()
            }
        }
    }
}

class VaultRepository(private val context: Context) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val vaultFile = File(context.filesDir, "billsafe_vault.json")
    private val backupFile = File(context.filesDir, "billsafe_vault.json.bak")
    private val filesDir = File(context.filesDir, "vault_files").apply { mkdirs() }

    private val initialLoad = VaultFileStorage.loadWithRecovery(vaultFile, backupFile, json)
    private val _state = MutableStateFlow(initialLoad.state)
    val state: StateFlow<VaultState> = _state.asStateFlow()

    private val _storageIssue = MutableStateFlow(initialLoad.warningMessage)
    val storageIssue: StateFlow<String?> = _storageIssue.asStateFlow()

    private val _hasUnrecoveredCorruption = MutableStateFlow(
        initialLoad.corruptBackupFile != null && !initialLoad.restoredFromBackup
    )
    val hasUnrecoveredCorruption: StateFlow<Boolean> = _hasUnrecoveredCorruption.asStateFlow()

    fun clearStorageIssue() {
        _storageIssue.value = null
    }

    private fun persist(next: VaultState): Result<Unit> {
        val stamped = next.copy(lastUpdatedIso = DateUtilsIst.nowIso())
        val encoded = try {
            json.encodeToString(stamped)
        } catch (err: Exception) {
            val msg = "Could not serialize vault data: ${err.message ?: "unknown error"}"
            _storageIssue.value = msg
            return Result.failure(err)
        }

        // If the previous main file was corrupt and unrecovered, never overwrite it directly
        // until the user explicitly wipes or restores — backup copy is already preserved.
        val writeResult = if (_hasUnrecoveredCorruption.value) {
            // Still rotate backup away from corrupt file before writing fresh recovered state.
            VaultFileStorage.writeAtomicWithBackup(
                vaultFile = vaultFile,
                backupFile = File(context.filesDir, "billsafe_vault.pre_write.bak"),
                encoded = encoded
            )
        } else {
            VaultFileStorage.writeAtomicWithBackup(vaultFile, backupFile, encoded)
        }

        return writeResult.onSuccess {
            _state.value = stamped
            _hasUnrecoveredCorruption.value = false
        }.onFailure { err ->
            _storageIssue.value =
                "Could not save changes to this phone's storage (${err.message ?: "disk write failed"})."
        }
    }

    fun getCurrentState(): VaultState = _state.value

    private fun nextTs(prevTs: Long = 0L, nowMs: Long = System.currentTimeMillis()): Long =
        maxOf(nowMs, prevTs + 1L)

    fun getVaultFilesDir(): File = filesDir

    suspend fun updateAttachmentStoragePath(attachmentId: String, storagePath: String) = withContext(Dispatchers.IO) {
        val current = _state.value
        val nowMs = System.currentTimeMillis()
        persist(
            current.copy(
                attachments = current.attachments.map { att ->
                    if (att.id == attachmentId) {
                        att.copy(
                            storagePath = storagePath,
                            updatedAtMs = maxOf(nowMs, att.updatedAtMs + 1L),
                            version = att.version + 1L
                        )
                    } else att
                }
            )
        )
    }

    suspend fun updateAttachmentLocalPath(attachmentId: String, localPath: String) = withContext(Dispatchers.IO) {
        val current = _state.value
        persist(
            current.copy(
                attachments = current.attachments.map { att ->
                    if (att.id == attachmentId) att.copy(localPath = localPath) else att
                }
            )
        )
    }

    fun findDuplicate(
        sellerName: String?,
        invoiceNumber: String?,
        purchaseDate: String?,
        excludeAssetId: String? = null
    ): AssetRecord? {
        val normDate = DateUtilsIst.normalizeDateInput(purchaseDate)
        val key = ClaimReadinessEngine.buildDuplicateKey(sellerName, invoiceNumber, normDate) ?: return null
        return _state.value.assets.firstOrNull { it.id != excludeAssetId && it.duplicateKey == key }
    }

    suspend fun addAsset(
        name: String,
        brand: String?,
        category: AssetCategory,
        sellerName: String?,
        invoiceNumber: String?,
        gstin: String?,
        purchaseDate: String?,
        amountPaise: Long,
        warrantyMonths: Int,
        serialNumber: String?,
        notes: String?,
        ingestSource: IngestSource,
        attachmentDraft: SavedAttachmentDraft?,
        selectedPresets: List<MaintenancePreset>
    ): AssetRecord = withContext(Dispatchers.IO) {
        val current = _state.value
        val bm = LifespanEngine.benchmark(category)
        val normDate = DateUtilsIst.normalizeDateInput(purchaseDate)
        val normGstin = gstin?.trim()?.takeIf { it.isNotEmpty() }?.let { GstinEngine.normalize(it) }
        val gstinValid = normGstin != null && GstinEngine.validate(normGstin).valid
        val warrantyExpiry = DateUtilsIst.computeWarrantyExpiry(normDate, warrantyMonths)
        val dupKey = ClaimReadinessEngine.buildDuplicateKey(sellerName, invoiceNumber, normDate)

        val assetId = "asset-${UUID.randomUUID().toString().take(8)}"
        val now = DateUtilsIst.nowIso()
        val nowMs = System.currentTimeMillis()
        val asset = AssetRecord(
            id = assetId,
            name = name.trim().ifEmpty { "${brand.orEmpty().ifBlank { "Household" }} ${bm.label}" },
            brand = brand?.trim()?.ifEmpty { null },
            category = category,
            sellerName = sellerName?.trim()?.ifEmpty { null },
            invoiceNumber = invoiceNumber?.trim()?.ifEmpty { null },
            duplicateKey = dupKey,
            gstin = normGstin,
            gstinValid = gstinValid,
            purchaseDate = normDate,
            amountPaise = amountPaise.coerceAtLeast(0L),
            warrantyMonths = warrantyMonths.coerceAtLeast(0),
            warrantyExpiresOn = warrantyExpiry,
            expectedLifespanMonths = bm.expectedLifespanMonths,
            serialNumber = serialNumber?.trim()?.ifEmpty { null }?.uppercase(),
            ingestSource = ingestSource,
            notes = notes?.trim()?.ifEmpty { null },
            createdAtIso = now,
            updatedAtMs = nowMs,
            version = 1L
        )

        val newAttachments = current.attachments.toMutableList()
        if (attachmentDraft != null) {
            newAttachments.add(
                0,
                AttachmentRecord(
                    id = "att-${UUID.randomUUID().toString().take(8)}",
                    assetId = assetId,
                    fileName = attachmentDraft.fileName,
                    mimeType = attachmentDraft.mimeType,
                    sizeBytes = attachmentDraft.sizeBytes,
                    kind = AttachmentKind.INVOICE,
                    localPath = attachmentDraft.localPath,
                    createdAtIso = now,
                    updatedAtMs = nowMs,
                    version = 1L
                )
            )
        }

        val today = DateUtilsIst.todayIso()
        val newLifecycles = current.lifecycles.toMutableList()
        if (warrantyExpiry != null) {
            newLifecycles.add(
                LifecycleRecord(
                    id = "lc-${UUID.randomUUID().toString().take(8)}",
                    assetId = assetId,
                    kind = LifecycleKind.WARRANTY,
                    title = "${asset.name} warranty ends",
                    dueDate = warrantyExpiry,
                    remindDays = current.profile.defaultRemindDays,
                    updatedAtMs = nowMs,
                    version = 1L
                )
            )
        }
        val cutoffDays = DateUtilsIst.extendedWarrantyCutoffDays(category, asset.brand, asset.warrantyMonths)
        if (normDate != null && cutoffDays != null) {
            val cutoffDate = DateUtilsIst.addDays(normDate, cutoffDays.toLong())
            if (cutoffDate > today) {
                newLifecycles.add(
                    LifecycleRecord(
                        id = "lc-${UUID.randomUUID().toString().take(8)}",
                        assetId = assetId,
                        kind = LifecycleKind.EXTENDED_WARRANTY_CUTOFF,
                        title = "Extended warranty cutoff (${cutoffDays}d) — ${asset.name}",
                        dueDate = cutoffDate,
                        remindDays = listOf(30, 14, 7, 1),
                        updatedAtMs = nowMs,
                        version = 1L
                    )
                )
            }
        }
        selectedPresets.forEach { preset ->
            newLifecycles.add(
                LifecycleRecord(
                    id = "lc-${UUID.randomUUID().toString().take(8)}",
                    assetId = assetId,
                    kind = preset.kind,
                    title = "${preset.title} — ${asset.name}",
                    dueDate = DateUtilsIst.addDays(today, (preset.repeatIntervalDays ?: 180).toLong()),
                    repeatIntervalDays = preset.repeatIntervalDays,
                    remindDays = preset.defaultRemindDays,
                    updatedAtMs = nowMs,
                    version = 1L
                )
            )
        }

        persist(
            current.copy(
                assets = listOf(asset) + current.assets,
                attachments = newAttachments,
                lifecycles = newLifecycles
            )
        )
        asset
    }

    suspend fun updateAsset(
        assetId: String,
        name: String,
        brand: String?,
        category: AssetCategory,
        sellerName: String?,
        invoiceNumber: String?,
        gstin: String?,
        purchaseDate: String?,
        amountPaise: Long,
        warrantyMonths: Int,
        serialNumber: String?,
        notes: String?,
        newAttachmentDraft: SavedAttachmentDraft?
    ): AssetRecord? = withContext(Dispatchers.IO) {
        val current = _state.value
        val existing = current.assets.firstOrNull { it.id == assetId } ?: return@withContext null
        val bm = LifespanEngine.benchmark(category)
        val normDate = DateUtilsIst.normalizeDateInput(purchaseDate)
        val normGstin = gstin?.trim()?.takeIf { it.isNotEmpty() }?.let { GstinEngine.normalize(it) }
        val gstinValid = normGstin != null && GstinEngine.validate(normGstin).valid
        val warrantyExpiry = DateUtilsIst.computeWarrantyExpiry(normDate, warrantyMonths)
        val dupKey = ClaimReadinessEngine.buildDuplicateKey(sellerName, invoiceNumber, normDate)

        val updated = existing.copy(
            name = name.trim().ifEmpty { existing.name },
            brand = brand?.trim()?.ifEmpty { null },
            category = category,
            sellerName = sellerName?.trim()?.ifEmpty { null },
            invoiceNumber = invoiceNumber?.trim()?.ifEmpty { null },
            duplicateKey = dupKey,
            gstin = normGstin,
            gstinValid = gstinValid,
            purchaseDate = normDate,
            amountPaise = amountPaise.coerceAtLeast(0L),
            warrantyMonths = warrantyMonths.coerceAtLeast(0),
            warrantyExpiresOn = warrantyExpiry,
            expectedLifespanMonths = bm.expectedLifespanMonths,
            serialNumber = serialNumber?.trim()?.ifEmpty { null }?.uppercase(),
            notes = notes?.trim()?.ifEmpty { null },
            updatedAtMs = maxOf(System.currentTimeMillis(), existing.updatedAtMs + 1L),
            version = existing.version + 1L
        )

        val nowMs = System.currentTimeMillis()
        val updatedAttachments = current.attachments.toMutableList()
        if (newAttachmentDraft != null) {
            updatedAttachments.add(
                0,
                AttachmentRecord(
                    id = "att-${UUID.randomUUID().toString().take(8)}",
                    assetId = assetId,
                    fileName = newAttachmentDraft.fileName,
                    mimeType = newAttachmentDraft.mimeType,
                    sizeBytes = newAttachmentDraft.sizeBytes,
                    kind = AttachmentKind.INVOICE,
                    localPath = newAttachmentDraft.localPath,
                    createdAtIso = DateUtilsIst.nowIso(),
                    updatedAtMs = nowMs,
                    version = 1L
                )
            )
        }

        // Sync warranty & extended cutoff reminders with edited dates/brand/category.
        // Emit durable tombstones for replaced lifecycles so they cannot resurrect on v2 sync.
        val today = DateUtilsIst.todayIso()
        val replacedLifecycles = current.lifecycles.filter {
            it.assetId == assetId && (it.kind == LifecycleKind.WARRANTY || it.kind == LifecycleKind.EXTENDED_WARRANTY_CUTOFF)
        }
        val replacedTombs = replacedLifecycles.map { lc ->
            val ts = nextTs(lc.updatedAtMs, nowMs)
            TombstoneEntry(VaultV2SyncLogic.SUB_LIFECYCLES, lc.id, ts, ts, lc.version + 1L)
        }
        val replacedKeys = replacedTombs.map { it.collection to it.id }.toSet()
        val keptLifecycles = current.lifecycles.filterNot {
            it.assetId == assetId && (it.kind == LifecycleKind.WARRANTY || it.kind == LifecycleKind.EXTENDED_WARRANTY_CUTOFF)
        }.toMutableList()

        if (warrantyExpiry != null) {
            keptLifecycles.add(
                LifecycleRecord(
                    id = "lc-${UUID.randomUUID().toString().take(8)}",
                    assetId = assetId,
                    kind = LifecycleKind.WARRANTY,
                    title = "${updated.name} warranty ends",
                    dueDate = warrantyExpiry,
                    remindDays = current.profile.defaultRemindDays,
                    updatedAtMs = nowMs,
                    version = 1L
                )
            )
        }
        val cutoffDays = DateUtilsIst.extendedWarrantyCutoffDays(category, updated.brand, updated.warrantyMonths)
        if (normDate != null && cutoffDays != null) {
            val cutoffDate = DateUtilsIst.addDays(normDate, cutoffDays.toLong())
            if (cutoffDate > today) {
                keptLifecycles.add(
                    LifecycleRecord(
                        id = "lc-${UUID.randomUUID().toString().take(8)}",
                        assetId = assetId,
                        kind = LifecycleKind.EXTENDED_WARRANTY_CUTOFF,
                        title = "Extended warranty cutoff (${cutoffDays}d) — ${updated.name}",
                        dueDate = cutoffDate,
                        remindDays = listOf(30, 14, 7, 1),
                        updatedAtMs = nowMs,
                        version = 1L
                    )
                )
            }
        }

        val ok = persist(
            current.copy(
                assets = current.assets.map { if (it.id == assetId) updated else it },
                attachments = updatedAttachments,
                lifecycles = keptLifecycles,
                tombstones = current.tombstones.filterNot { (it.collection to it.id) in replacedKeys } + replacedTombs
            )
        ).isSuccess
        if (ok) updated else null
    }

    suspend fun deleteAttachment(attachmentId: String) = withContext(Dispatchers.IO) {
        val current = _state.value
        val target = current.attachments.firstOrNull { it.id == attachmentId } ?: return@withContext
        target.localPath?.let { path ->
            try { File(path).delete() } catch (_: Exception) { }
        }
        val nowMs = maxOf(System.currentTimeMillis(), target.updatedAtMs + 1L)
        val tomb = TombstoneEntry(
            collection = VaultV2SyncLogic.SUB_ATTACHMENTS,
            id = target.id,
            updatedAtMs = nowMs,
            deletedAtMs = nowMs,
            version = target.version + 1L
        )
        persist(
            current.copy(
                attachments = current.attachments.filterNot { it.id == attachmentId },
                tombstones = (current.tombstones.filterNot { it.collection == tomb.collection && it.id == tomb.id }) + tomb
            )
        )
    }

    suspend fun deleteAsset(assetId: String) = withContext(Dispatchers.IO) {
        val current = _state.value
        val asset = current.assets.firstOrNull { it.id == assetId }
        val removedAtts = current.attachments.filter { it.assetId == assetId }
        val removedLcs = current.lifecycles.filter { it.assetId == assetId }
        val removedClaims = current.claims.filter { it.assetId == assetId }
        removedAtts.forEach { att ->
            att.localPath?.let { path ->
                try { File(path).delete() } catch (_: Exception) { }
            }
        }
        val nowMs = System.currentTimeMillis()
        val newTombs = buildList {
            if (asset != null) {
                val ts = maxOf(nowMs, asset.updatedAtMs + 1L)
                add(TombstoneEntry(VaultV2SyncLogic.SUB_ASSETS, asset.id, ts, ts, asset.version + 1L))
            }
            removedAtts.forEach { att ->
                val ts = maxOf(nowMs, att.updatedAtMs + 1L)
                add(TombstoneEntry(VaultV2SyncLogic.SUB_ATTACHMENTS, att.id, ts, ts, att.version + 1L))
            }
            removedLcs.forEach { lc ->
                val ts = maxOf(nowMs, lc.updatedAtMs + 1L)
                add(TombstoneEntry(VaultV2SyncLogic.SUB_LIFECYCLES, lc.id, ts, ts, lc.version + 1L))
            }
            removedClaims.forEach { c ->
                val ts = maxOf(nowMs, c.updatedAtMs + 1L)
                add(TombstoneEntry(VaultV2SyncLogic.SUB_CLAIMS, c.id, ts, ts, c.version + 1L))
            }
        }
        val replacedKeys = newTombs.map { it.collection to it.id }.toSet()
        persist(
            current.copy(
                assets = current.assets.filterNot { it.id == assetId },
                attachments = current.attachments.filterNot { it.assetId == assetId },
                lifecycles = current.lifecycles.filterNot { it.assetId == assetId },
                claims = current.claims.filterNot { it.assetId == assetId },
                tombstones = current.tombstones.filterNot { (it.collection to it.id) in replacedKeys } + newTombs
            )
        )
    }

    suspend fun toggleLifecycleDone(lifecycleId: String): LifecycleToggleOutcome? = withContext(Dispatchers.IO) {
        val current = _state.value
        val previous = current.lifecycles.firstOrNull { it.id == lifecycleId } ?: return@withContext null
        val today = DateUtilsIst.todayIso()
        val now = DateUtilsIst.nowIso()
        val nextUpdatedAt = nextTs(previous.updatedAtMs)
        val nextVer = previous.version + 1L

        val message: String
        val updatedItem: LifecycleRecord
        if (previous.repeatIntervalDays != null && previous.repeatIntervalDays > 0) {
            val nextDue = DateUtilsIst.addDays(today, previous.repeatIntervalDays.toLong())
            updatedItem = previous.copy(
                lastCompletedAtIso = now,
                dueDate = nextDue,
                doneAtIso = null,
                lastNotifiedDate = null,
                updatedAtMs = nextUpdatedAt,
                version = nextVer
            )
            message = "Done! Next reminder on ${DateUtilsIst.formatDisplayDate(nextDue)}"
        } else if (previous.doneAtIso == null) {
            updatedItem = previous.copy(
                lastCompletedAtIso = now,
                doneAtIso = now,
                updatedAtMs = nextUpdatedAt,
                version = nextVer
            )
            message = "Marked done: ${previous.title}"
        } else {
            updatedItem = previous.copy(
                doneAtIso = null,
                lastNotifiedDate = null,
                updatedAtMs = nextUpdatedAt,
                version = nextVer
            )
            message = "Reopened: ${previous.title}"
        }

        val ok = persist(
            current.copy(lifecycles = current.lifecycles.map { if (it.id == lifecycleId) updatedItem else it })
        ).isSuccess
        if (ok) LifecycleToggleOutcome(previous, message) else null
    }

    suspend fun restoreLifecycle(snapshot: LifecycleRecord) = withContext(Dispatchers.IO) {
        val current = _state.value
        val existing = current.lifecycles.firstOrNull { it.id == snapshot.id }
        val bumped = snapshot.copy(
            updatedAtMs = nextTs(maxOf(snapshot.updatedAtMs, existing?.updatedAtMs ?: 0L)),
            version = maxOf(snapshot.version, existing?.version ?: 0L) + 1L
        )
        persist(current.copy(lifecycles = current.lifecycles.map { if (it.id == snapshot.id) bumped else it }))
    }

    suspend fun markLifecyclesNotified(ids: List<String>, dateIso: String) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        val idSet = ids.toSet()
        val current = _state.value
        val nowMs = System.currentTimeMillis()
        persist(
            current.copy(
                lifecycles = current.lifecycles.map { lc ->
                    if (lc.id in idSet) lc.copy(
                        lastNotifiedDate = dateIso,
                        updatedAtMs = nextTs(lc.updatedAtMs, nowMs),
                        version = lc.version + 1L
                    ) else lc
                }
            )
        )
    }

    // ==================== Standalone Product Analyzer Persistence ====================

    suspend fun saveAnalyzedProduct(record: AnalyzedProductRecord, learnedHint: String? = null) = withContext(Dispatchers.IO) {
        val current = _state.value
        val existing = current.analyzedProducts.firstOrNull { it.id == record.id }
        val stampedRecord = record.copy(
            updatedAtMs = nextTs(maxOf(record.updatedAtMs, existing?.updatedAtMs ?: 0L)),
            version = maxOf(record.version, existing?.version ?: 0L) + if (existing != null) 1L else 0L
        )
        val existingIdx = current.analyzedProducts.indexOfFirst { it.id == record.id }
        val updatedProducts = if (existingIdx >= 0) {
            current.analyzedProducts.toMutableList().apply { set(existingIdx, stampedRecord) }
        } else {
            listOf(stampedRecord) + current.analyzedProducts
        }
        val prevProfile = current.usageProfile
        val nextHints = buildList {
            if (!learnedHint.isNullOrBlank()) add(learnedHint.trim())
            addAll(prevProfile.learnedHints)
        }.distinct().take(12)
        val nextCategories = (prevProfile.analyzedCategories + record.categoryLabel).distinct().take(15)
        val nextProfile = prevProfile.copy(
            learnedHints = nextHints,
            analyzedCategories = nextCategories,
            lastUpdatedIso = DateUtilsIst.nowIso()
        )
        persist(
            current.copy(
                analyzedProducts = updatedProducts,
                usageProfile = nextProfile,
                profileUpdatedAtMs = nextTs(current.profileUpdatedAtMs),
                profileVersion = current.profileVersion + 1L
            )
        )
    }

    suspend fun deleteAnalyzedProduct(productId: String) = withContext(Dispatchers.IO) {
        val current = _state.value
        val target = current.analyzedProducts.firstOrNull { it.id == productId }
        val newTombs = if (target != null) {
            val ts = nextTs(target.updatedAtMs)
            current.tombstones.filterNot {
                it.collection == VaultV2SyncLogic.SUB_ANALYZED_PRODUCTS && it.id == productId
            } + TombstoneEntry(VaultV2SyncLogic.SUB_ANALYZED_PRODUCTS, target.id, ts, ts, target.version + 1L)
        } else current.tombstones
        persist(
            current.copy(
                analyzedProducts = current.analyzedProducts.filterNot { it.id == productId },
                tombstones = newTombs
            )
        )
    }

    suspend fun toggleAnalyzerTaskToday(productId: String, taskId: String): Boolean = withContext(Dispatchers.IO) {
        val today = DateUtilsIst.todayIso()
        val current = _state.value
        val nowMs = System.currentTimeMillis()
        var markedDone = false
        val updatedProducts = current.analyzedProducts.map { prod ->
            if (prod.id != productId) prod
            else prod.copy(
                lastCheckInDate = today,
                updatedAtMs = nextTs(prod.updatedAtMs, nowMs),
                version = prod.version + 1L,
                dailyPlan = prod.dailyPlan.map { t ->
                    if (t.id != taskId) t
                    else if (today in t.completedDates) {
                        markedDone = false
                        t.copy(completedDates = t.completedDates - today)
                    } else {
                        markedDone = true
                        t.copy(completedDates = (t.completedDates + today).takeLast(60))
                    }
                }
            )
        }
        val prevProf = current.usageProfile
        val nextCheckIns = if (markedDone) prevProf.totalCheckIns + 1 else (prevProf.totalCheckIns - 1).coerceAtLeast(0)
        val intensity = when {
            nextCheckIns >= 15 && prevProf.totalSkips <= 2 -> "Consistent"
            prevProf.totalSkips > nextCheckIns + 3 -> "Light"
            else -> prevProf.usageIntensity
        }
        persist(
            current.copy(
                analyzedProducts = updatedProducts,
                usageProfile = prevProf.copy(
                    totalCheckIns = nextCheckIns,
                    usageIntensity = intensity,
                    lastUpdatedIso = DateUtilsIst.nowIso()
                ),
                profileUpdatedAtMs = nextTs(current.profileUpdatedAtMs, nowMs),
                profileVersion = current.profileVersion + 1L
            )
        )
        markedDone
    }

    suspend fun skipAnalyzerTaskToday(productId: String, taskId: String) = withContext(Dispatchers.IO) {
        val current = _state.value
        val nowMs = System.currentTimeMillis()
        val updatedProducts = current.analyzedProducts.map { prod ->
            if (prod.id != productId) prod
            else prod.copy(
                updatedAtMs = nextTs(prod.updatedAtMs, nowMs),
                version = prod.version + 1L,
                dailyPlan = prod.dailyPlan.map { t ->
                    if (t.id != taskId) t else t.copy(skippedCount = t.skippedCount + 1)
                }
            )
        }
        val prevProf = current.usageProfile
        persist(
            current.copy(
                analyzedProducts = updatedProducts,
                usageProfile = prevProf.copy(
                    totalSkips = prevProf.totalSkips + 1,
                    lastUpdatedIso = DateUtilsIst.nowIso()
                ),
                profileUpdatedAtMs = nextTs(current.profileUpdatedAtMs, nowMs),
                profileVersion = current.profileVersion + 1L
            )
        )
    }

    suspend fun markAssetLifecycleAlert(assetId: String, milestonePercent: Int) = withContext(Dispatchers.IO) {
        val current = _state.value
        val nowMs = System.currentTimeMillis()
        persist(
            current.copy(
                assets = current.assets.map { a ->
                    if (a.id == assetId && milestonePercent > a.lastLifecycleAlertPercent) {
                        a.copy(
                            lastLifecycleAlertPercent = milestonePercent,
                            updatedAtMs = nextTs(a.updatedAtMs, nowMs),
                            version = a.version + 1L
                        )
                    } else a
                }
            )
        )
    }

    suspend fun markAnalyzedProductAlert(productId: String, milestonePercent: Int, dailyNudgeDate: String? = null) =
        withContext(Dispatchers.IO) {
            val current = _state.value
            val nowMs = System.currentTimeMillis()
            persist(
                current.copy(
                    analyzedProducts = current.analyzedProducts.map { p ->
                        if (p.id != productId) p
                        else p.copy(
                            lastLifecycleAlertPercent = maxOf(p.lastLifecycleAlertPercent, milestonePercent),
                            lastDailyNudgeDate = dailyNudgeDate ?: p.lastDailyNudgeDate,
                            updatedAtMs = nextTs(p.updatedAtMs, nowMs),
                            version = p.version + 1L
                        )
                    }
                )
            )
        }

    suspend fun updateProfile(transform: (UserProfile) -> UserProfile) = withContext(Dispatchers.IO) {
        val current = _state.value
        persist(
            current.copy(
                profile = transform(current.profile),
                profileUpdatedAtMs = nextTs(current.profileUpdatedAtMs),
                profileVersion = current.profileVersion + 1L
            )
        )
    }

    suspend fun replaceAllState(next: VaultState) = withContext(Dispatchers.IO) {
        persist(next)
    }

    /**
     * Cross-user upload guard: when signing into a different account on this phone,
     * preserve the previous user's local vault as a separate backup file and reset
     * active state to an empty vault bound to `newUid`.
     */
    suspend fun isolateForAccount(newUid: String): Boolean = withContext(Dispatchers.IO) {
        val current = _state.value
        val guard = VaultV2SyncLogic.checkOwnerGuard(
            localOwnerUid = current.ownerUid,
            activeUid = newUid,
            localRecordCount = VaultV2SyncLogic.totalRecordCount(current)
        )
        if (guard.canUploadLocal) {
            if (current.ownerUid != newUid) {
                persist(current.copy(ownerUid = newUid))
            }
            return@withContext false
        }
        val oldLabel = current.ownerUid?.takeIf { it.isNotBlank() } ?: "unowned"
        val userBackup = File(context.filesDir, "billsafe_vault.user-$oldLabel.json.bak")
        runCatching {
            if (vaultFile.exists()) vaultFile.copyTo(userBackup, overwrite = true)
        }
        persist(VaultState(schemaVersion = 2, ownerUid = newUid))
        true
    }

    suspend fun wipeAllData() = withContext(Dispatchers.IO) {
        filesDir.listFiles()?.forEach { it.delete() }
        backupFile.delete()
        _hasUnrecoveredCorruption.value = false
        persist(
            VaultState(
                profile = _state.value.profile,
                assets = emptyList(),
                attachments = emptyList(),
                lifecycles = emptyList(),
                analyzedProducts = emptyList(),
                usageProfile = UsagePatternProfile()
            )
        )
    }

    /** Copies a picked/shared URI into private vault storage; compresses images to WebP with optional 90° rotation. */
    suspend fun importUriToVault(uri: Uri, rotationDegrees: Int = 0): SavedAttachmentDraft? =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri) ?: "application/octet-stream"
                val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                } ?: if (mime == "application/pdf") "invoice.pdf" else "invoice.webp"

                if (mime.startsWith("image/")) {
                    val original = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                        ?: return@runCatching null
                    val rotated = if (rotationDegrees % 360 != 0) {
                        val matrix = Matrix().apply { postRotate((rotationDegrees % 360).toFloat()) }
                        Bitmap.createBitmap(original, 0, 0, original.width, original.height, matrix, true).also {
                            if (it != original) original.recycle()
                        }
                    } else original

                    val maxDim = 1600f
                    val scale = min(1f, maxDim / max(rotated.width, rotated.height).toFloat())
                    val scaled = if (scale < 1f) {
                        Bitmap.createScaledBitmap(
                            rotated,
                            (rotated.width * scale).roundToInt().coerceAtLeast(1),
                            (rotated.height * scale).roundToInt().coerceAtLeast(1),
                            true
                        ).also { if (it != rotated) rotated.recycle() }
                    } else rotated

                    val outFile = File(filesDir, "${UUID.randomUUID()}.webp")
                    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    FileOutputStream(outFile).use { out ->
                        scaled.compress(format, 76, out)
                    }
                    scaled.recycle()

                    SavedAttachmentDraft(
                        fileName = displayName.substringBeforeLast('.') + ".webp",
                        mimeType = "image/webp",
                        sizeBytes = outFile.length(),
                        localPath = outFile.absolutePath
                    )
                } else {
                    val ext = if (mime == "application/pdf") "pdf" else displayName.substringAfterLast('.', "bin")
                    val outFile = File(filesDir, "${UUID.randomUUID()}.$ext")
                    resolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(outFile).use { output -> input.copyTo(output) }
                    } ?: return@runCatching null

                    SavedAttachmentDraft(
                        fileName = displayName,
                        mimeType = mime,
                        sizeBytes = outFile.length(),
                        localPath = outFile.absolutePath
                    )
                }
            }.getOrNull()
        }
}
