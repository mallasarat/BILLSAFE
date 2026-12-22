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

class VaultRepository(private val context: Context) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val vaultFile = File(context.filesDir, "billsafe_vault.json")
    private val filesDir = File(context.filesDir, "vault_files").apply { mkdirs() }

    private val _state = MutableStateFlow(loadOrEmpty())
    val state: StateFlow<VaultState> = _state.asStateFlow()

    private fun loadOrEmpty(): VaultState {
        if (vaultFile.exists()) {
            val loaded = runCatching {
                json.decodeFromString<VaultState>(vaultFile.readText())
            }.getOrNull()
            if (loaded != null) return loaded
        }
        return VaultState()
    }

    private fun writeToDisk(next: VaultState) {
        try {
            val tmp = File(context.filesDir, "billsafe_vault.json.tmp")
            tmp.writeText(json.encodeToString(next))
            tmp.renameTo(vaultFile)
        } catch (_: Exception) {
            // Keep running with in-memory state if disk write fails
        }
    }

    private fun persist(next: VaultState) {
        val stamped = next.copy(lastUpdatedIso = DateUtilsIst.nowIso())
        _state.value = stamped
        writeToDisk(stamped)
    }

    fun getCurrentState(): VaultState = _state.value

    fun getVaultFilesDir(): File = filesDir

    suspend fun updateAttachmentStoragePath(attachmentId: String, storagePath: String) = withContext(Dispatchers.IO) {
        val current = _state.value
        persist(
            current.copy(
                attachments = current.attachments.map { att ->
                    if (att.id == attachmentId) att.copy(storagePath = storagePath) else att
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
            notes = notes?.trim()?.ifEmpty { null }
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
        persist(current.copy(attachments = current.attachments.filterNot { it.id == attachmentId }))
    }

    suspend fun deleteAsset(assetId: String) = withContext(Dispatchers.IO) {
        val current = _state.value
        current.attachments.filter { it.assetId == assetId }.forEach { att ->
            att.localPath?.let { path ->
                try { File(path).delete() } catch (_: Exception) { }
            }
        }
        persist(
            current.copy(
                assets = current.assets.filterNot { it.id == assetId },
                attachments = current.attachments.filterNot { it.assetId == assetId },
                lifecycles = current.lifecycles.filterNot { it.assetId == assetId }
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
                lastNotifiedDate = null
            )
            message = "Done! Next reminder on ${DateUtilsIst.formatDisplayDate(nextDue)}"
        } else if (previous.doneAtIso == null) {
            updatedItem = previous.copy(lastCompletedAtIso = now, doneAtIso = now)
            message = "Marked done: ${previous.title}"
        } else {
            updatedItem = previous.copy(doneAtIso = null, lastNotifiedDate = null)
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
        persist(current.copy(analyzedProducts = current.analyzedProducts.filterNot { it.id == productId }))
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

    suspend fun wipeAllData() = withContext(Dispatchers.IO) {
        filesDir.listFiles()?.forEach { it.delete() }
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
