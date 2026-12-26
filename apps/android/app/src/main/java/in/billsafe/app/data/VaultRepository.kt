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
        // Only rotate the backup from an existing readable vault file.
        if (vaultFile.exists() && vaultFile.length() > 0L) {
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
        excludeAssetId: String? = null,
        amountPaise: Long = 0L
    ): AssetRecord? =
        findDuplicateMatch(sellerName, invoiceNumber, purchaseDate, amountPaise, excludeAssetId)?.asset

    fun findDuplicateMatch(
        sellerName: String?,
        invoiceNumber: String?,
        purchaseDate: String?,
        amountPaise: Long = 0L,
        excludeAssetId: String? = null
    ): ClaimReadinessEngine.DuplicateMatch? =
        ClaimReadinessEngine.findLikelyDuplicate(
            existingAssets = _state.value.assets,
            sellerName = sellerName,
            invoiceNumber = invoiceNumber,
            purchaseDate = purchaseDate,
            amountPaise = amountPaise,
            excludeAssetId = excludeAssetId
        )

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
            createdAtIso = now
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
                    createdAtIso = now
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
                    remindDays = current.profile.defaultRemindDays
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
                        remindDays = listOf(30, 14, 7, 1)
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
                    remindDays = preset.defaultRemindDays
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
                    createdAtIso = DateUtilsIst.nowIso()
                )
            )
        }

        // Sync warranty & extended cutoff reminders with edited dates/brand/category
        val today = DateUtilsIst.todayIso()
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
                    remindDays = current.profile.defaultRemindDays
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
                        remindDays = listOf(30, 14, 7, 1)
                    )
                )
            }
        }

        persist(
            current.copy(
                assets = current.assets.map { if (it.id == assetId) updated else it },
                attachments = updatedAttachments,
                lifecycles = keptLifecycles
            )
        )
        updated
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

        val message: String
        val updatedItem: LifecycleRecord
        if (previous.repeatIntervalDays != null && previous.repeatIntervalDays > 0) {
            val nextDue = DateUtilsIst.addDays(today, previous.repeatIntervalDays.toLong())
            updatedItem = previous.copy(
                lastCompletedAtIso = now,
                dueDate = nextDue,
                doneAtIso = null,
                lastNotifiedDate = null,
                snoozedUntilDate = null
            )
            message = "Done! Next reminder on ${DateUtilsIst.formatDisplayDate(nextDue)}"
        } else if (previous.doneAtIso == null) {
            updatedItem = previous.copy(lastCompletedAtIso = now, doneAtIso = now, snoozedUntilDate = null)
            message = "Marked done: ${previous.title}"
        } else {
            updatedItem = previous.copy(doneAtIso = null, lastNotifiedDate = null, snoozedUntilDate = null)
            message = "Reopened: ${previous.title}"
        }

        persist(current.copy(lifecycles = current.lifecycles.map { if (it.id == lifecycleId) updatedItem else it }))
        LifecycleToggleOutcome(previous, message)
    }

    suspend fun restoreLifecycle(snapshot: LifecycleRecord) = withContext(Dispatchers.IO) {
        val current = _state.value
        persist(current.copy(lifecycles = current.lifecycles.map { if (it.id == snapshot.id) snapshot else it }))
    }

    suspend fun markLifecyclesNotified(ids: List<String>, dateIso: String) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        val idSet = ids.toSet()
        val current = _state.value
        persist(
            current.copy(
                lifecycles = current.lifecycles.map { lc ->
                    if (lc.id in idSet) lc.copy(lastNotifiedDate = dateIso) else lc
                }
            )
        )
    }

    /** Adds or replaces a user-confirmed deadline (e.g., return window or complaint reply date). Never guesses dates. */
    suspend fun addDeadline(
        assetId: String?,
        kind: LifecycleKind,
        title: String,
        dueDate: String,
        remindDays: List<Int> = listOf(14, 7, 3, 1)
    ): LifecycleRecord? = withContext(Dispatchers.IO) {
        val normDate = DateUtilsIst.normalizeDateInput(dueDate) ?: return@withContext null
        val current = _state.value
        val nowMs = System.currentTimeMillis()
        val created = LifecycleRecord(
            id = "lc-${UUID.randomUUID().toString().take(8)}",
            assetId = assetId,
            kind = kind,
            title = title.trim(),
            dueDate = normDate,
            remindDays = remindDays,
            updatedAtMs = nowMs,
            version = 1L
        )
        persist(current.copy(lifecycles = listOf(created) + current.lifecycles))
        created
    }

    /** Snoozes an open deadline until `baseDate + days` without losing it. */
    suspend fun snoozeLifecycle(lifecycleId: String, days: Long = 1L, baseDateIso: String = DateUtilsIst.todayIso()): LifecycleRecord? =
        withContext(Dispatchers.IO) {
            val current = _state.value
            val target = current.lifecycles.firstOrNull { it.id == lifecycleId } ?: return@withContext null
            val snoozeUntil = DateUtilsIst.addDays(baseDateIso, days.coerceAtLeast(1L))
            val nowMs = maxOf(System.currentTimeMillis(), target.updatedAtMs + 1L)
            val updated = target.copy(
                snoozedUntilDate = snoozeUntil,
                lastNotifiedDate = baseDateIso,
                updatedAtMs = nowMs,
                version = target.version + 1L
            )
            persist(current.copy(lifecycles = current.lifecycles.map { if (it.id == lifecycleId) updated else it }))
            updated
        }

    /**
     * Logs or updates a complaint record (ticket #, contact date, notes, optional promised reply date).
     * When `replyDueDate` is explicitly entered by the user, creates/updates a linked `COMPLAINT_REPLY` deadline.
     */
    suspend fun addOrUpdateComplaint(
        assetId: String,
        ticketNumber: String?,
        contactDate: String?,
        replyDueDate: String?,
        notes: String,
        defectSummary: String
    ): `in`.billsafe.app.core.ClaimRecord = withContext(Dispatchers.IO) {
        val current = _state.value
        val asset = current.assets.firstOrNull { it.id == assetId }
        val nowIso = DateUtilsIst.nowIso()
        val nowMs = System.currentTimeMillis()
        val normContact = DateUtilsIst.normalizeDateInput(contactDate)
        val normReply = DateUtilsIst.normalizeDateInput(replyDueDate)
        val cleanTicket = ticketNumber?.trim()?.takeIf { it.isNotEmpty() }
        val cleanNotes = notes.trim()
        val cleanDefect = defectSummary.trim()

        val existing = current.claims.firstOrNull {
            it.assetId == assetId && (cleanTicket != null && it.priorTicketId == cleanTicket)
        } ?: current.claims.firstOrNull { it.assetId == assetId && it.stage != `in`.billsafe.app.core.ClaimStage.RESOLVED }

        val timelineEntry = `in`.billsafe.app.core.ClaimTimelineEntry(
            date = normContact ?: DateUtilsIst.todayIso(),
            note = buildString {
                append(if (existing == null) "Complaint logged" else "Complaint updated")
                cleanTicket?.let { append(" · Ticket #$it") }
                normReply?.let { append(" · Reply promised ${DateUtilsIst.formatDisplayDate(it)}") }
                if (cleanNotes.isNotEmpty()) append(" — $cleanNotes")
            }
        )

        val claim = if (existing != null) {
            existing.copy(
                priorTicketId = cleanTicket ?: existing.priorTicketId,
                contactDate = normContact ?: existing.contactDate,
                replyDueDate = normReply,
                notes = cleanNotes,
                defectSummary = cleanDefect.ifEmpty { existing.defectSummary },
                timeline = existing.timeline + timelineEntry,
                updatedAtMs = maxOf(nowMs, existing.updatedAtMs + 1L),
                version = existing.version + 1L
            )
        } else {
            `in`.billsafe.app.core.ClaimRecord(
                id = "claim-${UUID.randomUUID().toString().take(8)}",
                assetId = assetId,
                stage = `in`.billsafe.app.core.ClaimStage.BRAND,
                defectSummary = cleanDefect,
                priorTicketId = cleanTicket,
                contactDate = normContact,
                replyDueDate = normReply,
                notes = cleanNotes,
                timeline = listOf(timelineEntry),
                createdAtIso = nowIso,
                updatedAtMs = nowMs,
                version = 1L
            )
        }

        val nextClaims = if (existing != null) {
            current.claims.map { if (it.id == existing.id) claim else it }
        } else {
            listOf(claim) + current.claims
        }

        // Keep one linked COMPLAINT_REPLY deadline in sync when the user supplies a promised reply date.
        val nextLifecycles = if (normReply != null) {
            val label = buildString {
                append("Complaint reply due")
                asset?.name?.let { append(" — $it") }
                cleanTicket?.let { append(" (#$it)") }
            }
            val existingLc = current.lifecycles.firstOrNull {
                it.assetId == assetId && it.kind == LifecycleKind.COMPLAINT_REPLY && it.doneAtIso == null
            }
            if (existingLc != null) {
                current.lifecycles.map {
                    if (it.id == existingLc.id) {
                        it.copy(
                            title = label,
                            dueDate = normReply,
                            snoozedUntilDate = null,
                            lastNotifiedDate = null,
                            updatedAtMs = maxOf(nowMs, it.updatedAtMs + 1L),
                            version = it.version + 1L
                        )
                    } else it
                }
            } else {
                listOf(
                    LifecycleRecord(
                        id = "lc-${UUID.randomUUID().toString().take(8)}",
                        assetId = assetId,
                        kind = LifecycleKind.COMPLAINT_REPLY,
                        title = label,
                        dueDate = normReply,
                        remindDays = listOf(7, 3, 1),
                        updatedAtMs = nowMs,
                        version = 1L
                    )
                ) + current.lifecycles
            }
        } else current.lifecycles

        persist(current.copy(claims = nextClaims, lifecycles = nextLifecycles))
        claim
    }

    // ==================== Standalone Product Analyzer Persistence ====================

    suspend fun saveAnalyzedProduct(record: AnalyzedProductRecord, learnedHint: String? = null) = withContext(Dispatchers.IO) {
        val current = _state.value
        val existingIdx = current.analyzedProducts.indexOfFirst { it.id == record.id }
        val updatedProducts = if (existingIdx >= 0) {
            current.analyzedProducts.toMutableList().apply { set(existingIdx, record) }
        } else {
            listOf(record) + current.analyzedProducts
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
        persist(current.copy(analyzedProducts = updatedProducts, usageProfile = nextProfile))
    }

    suspend fun deleteAnalyzedProduct(productId: String) = withContext(Dispatchers.IO) {
        val current = _state.value
        val target = current.analyzedProducts.firstOrNull { it.id == productId }
        val newTombs = if (target != null) {
            val ts = maxOf(System.currentTimeMillis(), target.updatedAtMs + 1L)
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
        var markedDone = false
        val updatedProducts = current.analyzedProducts.map { prod ->
            if (prod.id != productId) prod
            else prod.copy(
                lastCheckInDate = today,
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
                )
            )
        )
        markedDone
    }

    suspend fun skipAnalyzerTaskToday(productId: String, taskId: String) = withContext(Dispatchers.IO) {
        val current = _state.value
        val updatedProducts = current.analyzedProducts.map { prod ->
            if (prod.id != productId) prod
            else prod.copy(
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
                )
            )
        )
    }

    suspend fun markAssetLifecycleAlert(assetId: String, milestonePercent: Int) = withContext(Dispatchers.IO) {
        val current = _state.value
        persist(
            current.copy(
                assets = current.assets.map { a ->
                    if (a.id == assetId && milestonePercent > a.lastLifecycleAlertPercent) {
                        a.copy(lastLifecycleAlertPercent = milestonePercent)
                    } else a
                }
            )
        )
    }

    suspend fun markAnalyzedProductAlert(productId: String, milestonePercent: Int, dailyNudgeDate: String? = null) =
        withContext(Dispatchers.IO) {
            val current = _state.value
            persist(
                current.copy(
                    analyzedProducts = current.analyzedProducts.map { p ->
                        if (p.id != productId) p
                        else p.copy(
                            lastLifecycleAlertPercent = maxOf(p.lastLifecycleAlertPercent, milestonePercent),
                            lastDailyNudgeDate = dailyNudgeDate ?: p.lastDailyNudgeDate
                        )
                    }
                )
            )
        }

    suspend fun updateProfile(transform: (UserProfile) -> UserProfile) = withContext(Dispatchers.IO) {
        val current = _state.value
        persist(current.copy(profile = transform(current.profile)))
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

    /**
     * Copies a picked/shared URI into private vault storage; compresses images safely to WebP
     * with OOM-safe downsampling, and falls back to copying the raw file verbatim so bills are never lost.
     */
    suspend fun importUriToVault(uri: Uri, rotationDegrees: Int = 0): SavedAttachmentDraft? =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri) ?: "application/octet-stream"
                val displayName = runCatching {
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull() ?: if (mime == "application/pdf") "invoice.pdf" else "invoice.webp"

                fun copyRawFallback(): SavedAttachmentDraft? = runCatching {
                    val fallbackExt = when {
                        mime == "application/pdf" -> "pdf"
                        mime.contains("png", ignoreCase = true) -> "png"
                        mime.contains("webp", ignoreCase = true) -> "webp"
                        mime.startsWith("image/") -> "jpg"
                        else -> displayName.substringAfterLast('.', "bin").take(8)
                    }
                    val outFile = File(filesDir, "${UUID.randomUUID()}.$fallbackExt")
                    resolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output, bufferSize = 16 * 1024)
                            output.flush()
                            output.fd.sync()
                        }
                    } ?: return@runCatching null
                    if (outFile.length() <= 0L) {
                        outFile.delete()
                        return@runCatching null
                    }
                    SavedAttachmentDraft(
                        fileName = displayName,
                        mimeType = if (mime == "application/octet-stream" && fallbackExt == "pdf") "application/pdf" else mime,
                        sizeBytes = outFile.length(),
                        localPath = outFile.absolutePath
                    )
                }.getOrNull()

                if (mime.startsWith("image/")) {
                    val compressed = try {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                            return@runCatching copyRawFallback()
                        }
                        val sample = BillOcrEngine.computeSampleSize(bounds.outWidth, bounds.outHeight, 2000)
                        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                        val original = resolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it, null, decodeOpts)
                        } ?: return@runCatching copyRawFallback()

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
                            out.flush()
                            out.fd.sync()
                        }
                        scaled.recycle()

                        SavedAttachmentDraft(
                            fileName = displayName.substringBeforeLast('.') + ".webp",
                            mimeType = "image/webp",
                            sizeBytes = outFile.length(),
                            localPath = outFile.absolutePath
                        )
                    } catch (_: OutOfMemoryError) {
                        copyRawFallback()
                    } catch (_: Exception) {
                        copyRawFallback()
                    }
                    compressed
                } else {
                    copyRawFallback()
                }
            }.getOrNull()
        }
}
