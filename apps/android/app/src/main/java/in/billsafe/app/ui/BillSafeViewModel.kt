package `in`.billsafe.app.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import `in`.billsafe.app.BillSafeApp
import `in`.billsafe.app.core.AssetCategory
import `in`.billsafe.app.core.AssetRecord
import `in`.billsafe.app.core.IngestSource
import `in`.billsafe.app.core.LifecycleRecord
import `in`.billsafe.app.core.MaintenancePreset
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.data.CloudConfigUiState
import `in`.billsafe.app.data.CloudSettingsStore
import `in`.billsafe.app.data.ComplaintLetterInput
import `in`.billsafe.app.data.ComplaintPdfGenerator
import `in`.billsafe.app.data.SupabaseClient
import `in`.billsafe.app.data.SavedAttachmentDraft
import `in`.billsafe.app.data.V2SyncResult
import `in`.billsafe.app.data.VaultV2SyncEngine
import `in`.billsafe.app.data.ZipExporter
import `in`.billsafe.app.notifications.DeadlineReminderWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class IncomingSharePayload(
    val title: String = "",
    val text: String = "",
    val streamUri: Uri? = null
)

data class ToastEvent(
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

class BillSafeViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = (application as BillSafeApp).repository
    private val cloudStore = CloudSettingsStore(application)

    val vaultState: StateFlow<VaultState> = repo.state
    val storageIssue: StateFlow<String?> = repo.storageIssue

    private val _cloudSettings = MutableStateFlow(cloudStore.readState())
    val cloudSettings: StateFlow<CloudConfigUiState> = _cloudSettings.asStateFlow()

    private val _incomingShare = MutableStateFlow<IncomingSharePayload?>(null)
    val incomingShare: StateFlow<IncomingSharePayload?> = _incomingShare.asStateFlow()

    private val _pendingCapturedUri = MutableStateFlow<Uri?>(null)
    val pendingCapturedUri: StateFlow<Uri?> = _pendingCapturedUri.asStateFlow()

    private val _toastEvent = MutableStateFlow<ToastEvent?>(null)
    val toastEvent: StateFlow<ToastEvent?> = _toastEvent.asStateFlow()

    init {
        if (cloudStore.readState().isSignedIn) {
            syncNow(silent = true)
        }
    }

    fun setIncomingShare(payload: IncomingSharePayload) {
        _incomingShare.value = payload
    }

    fun consumeIncomingShare(): IncomingSharePayload? {
        val current = _incomingShare.value
        _incomingShare.value = null
        return current
    }

    fun setCapturedUri(uri: Uri) {
        _pendingCapturedUri.value = uri
    }

    fun consumeCapturedUri() {
        _pendingCapturedUri.value = null
    }

    fun showMessage(msg: String) {
        _toastEvent.value = ToastEvent(msg)
    }

    fun clearMessage() {
        _toastEvent.value = null
    }

    fun clearStorageIssue() {
        repo.clearStorageIssue()
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        showMessage("Copied: $label")
    }

    fun findDuplicate(
        sellerName: String?,
        invoiceNumber: String?,
        purchaseDate: String?,
        excludeAssetId: String? = null
    ): AssetRecord? = repo.findDuplicate(sellerName, invoiceNumber, purchaseDate, excludeAssetId)

    fun findDuplicateMatch(
        sellerName: String?,
        invoiceNumber: String?,
        purchaseDate: String?,
        amountPaise: Long,
        excludeAssetId: String? = null
    ): `in`.billsafe.app.core.ClaimReadinessEngine.DuplicateMatch? =
        repo.findDuplicateMatch(sellerName, invoiceNumber, purchaseDate, amountPaise, excludeAssetId)

    fun addAsset(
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
        attachmentUri: Uri?,
        rotationDegrees: Int,
        selectedPresets: List<MaintenancePreset>,
        onSaved: (assetId: String) -> Unit
    ) {
        viewModelScope.launch {
            val draft: SavedAttachmentDraft? = attachmentUri?.let {
                repo.importUriToVault(it, rotationDegrees)
            }
            val attachmentCopyFailed = attachmentUri != null && draft == null
            val addRes = repo.addAsset(
                name = name,
                brand = brand,
                category = category,
                sellerName = sellerName,
                invoiceNumber = invoiceNumber,
                gstin = gstin,
                purchaseDate = purchaseDate,
                amountPaise = amountPaise,
                warrantyMonths = warrantyMonths,
                serialNumber = serialNumber,
                notes = notes,
                ingestSource = ingestSource,
                attachmentDraft = draft,
                selectedPresets = selectedPresets
            )
            addRes.onSuccess { asset ->
                showMessage(
                    if (attachmentCopyFailed) {
                        "Bill details saved, but the file couldn't be copied. Check access and attach again."
                    } else {
                        "Bill saved"
                    }
                )
                if (repo.getCurrentState().profile.localPushReminders) {
                    DeadlineReminderWorker.runNow(getApplication())
                }
                autoSyncIfSignedIn()
                onSaved(asset.id)
            }.onFailure { err ->
                showMessage(err.message ?: repo.storageIssue.value ?: "Could not save bill to device storage.")
                onSaved("")
            }
        }
    }

    fun updateAsset(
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
        newAttachmentUri: Uri?,
        rotationDegrees: Int,
        onSaved: () -> Unit
    ) {
        viewModelScope.launch {
            val draft: SavedAttachmentDraft? = newAttachmentUri?.let {
                repo.importUriToVault(it, rotationDegrees)
            }
            val updRes = repo.updateAsset(
                assetId = assetId,
                name = name,
                brand = brand,
                category = category,
                sellerName = sellerName,
                invoiceNumber = invoiceNumber,
                gstin = gstin,
                purchaseDate = purchaseDate,
                amountPaise = amountPaise,
                warrantyMonths = warrantyMonths,
                serialNumber = serialNumber,
                notes = notes,
                newAttachmentDraft = draft
            )
            updRes.onSuccess { updated ->
                if (updated == null) {
                    showMessage("Could not find that bill to update.")
                    onSaved()
                    return@onSuccess
                }
                showMessage("Bill updated")
                if (repo.getCurrentState().profile.localPushReminders) {
                    DeadlineReminderWorker.runNow(getApplication())
                }
                autoSyncIfSignedIn()
                onSaved()
            }.onFailure { err ->
                showMessage(err.message ?: repo.storageIssue.value ?: "Could not update bill on device storage.")
            }
        }
    }

    fun deleteAttachment(attachmentId: String) {
        viewModelScope.launch {
            val storagePath = repo.getCurrentState().attachments
                .firstOrNull { it.id == attachmentId }?.storagePath
            repo.deleteAttachment(attachmentId)
            val stillPresent = repo.getCurrentState().attachments.any { it.id == attachmentId }
            if (stillPresent) {
                showMessage(repo.storageIssue.value ?: "Could not remove file from device storage.")
                return@launch
            }
            deleteRemoteStoragePaths(listOfNotNull(storagePath))
            showMessage("File removed")
            autoSyncIfSignedIn()
        }
    }

    fun deleteAsset(assetId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            val storagePaths = repo.getCurrentState().attachments
                .filter { it.assetId == assetId }
                .mapNotNull { it.storagePath }
            repo.deleteAsset(assetId)
            val stillPresent = repo.getCurrentState().assets.any { it.id == assetId }
            if (stillPresent) {
                showMessage(repo.storageIssue.value ?: "Could not delete bill from device storage.")
                return@launch
            }
            deleteRemoteStoragePaths(storagePaths)
            showMessage("Bill deleted")
            autoSyncIfSignedIn()
            onDeleted()
        }
    }

    fun toggleLifecycleDone(lifecycleId: String) {
        viewModelScope.launch {
            val res = repo.toggleLifecycleDone(lifecycleId)
            res.onSuccess { outcome ->
                if (outcome == null) return@onSuccess
                val prev: LifecycleRecord = outcome.previous
                _toastEvent.value = ToastEvent(
                    message = outcome.message,
                    actionLabel = "Undo",
                    onAction = {
                        viewModelScope.launch {
                            repo.restoreLifecycle(prev).onFailure { err ->
                                showMessage(err.message ?: "Could not undo reminder update.")
                            }
                        }
                    }
                )
                autoSyncIfSignedIn()
            }.onFailure { err ->
                showMessage(err.message ?: repo.storageIssue.value ?: "Could not update reminder.")
            }
        }
    }

    fun snoozeLifecycle(lifecycleId: String, days: Long = 1L) {
        viewModelScope.launch {
            repo.snoozeLifecycle(lifecycleId, days)
                .onSuccess { updated ->
                    if (updated == null) return@onSuccess
                    showMessage("Snoozed until ${`in`.billsafe.app.core.DateUtilsIst.formatDisplayDate(updated.snoozedUntilDate)}")
                    autoSyncIfSignedIn()
                }
                .onFailure { err ->
                    showMessage(err.message ?: repo.storageIssue.value ?: "Could not snooze reminder.")
                }
        }
    }

    fun addReturnWindow(assetId: String, assetName: String, returnByDate: String) {
        viewModelScope.launch {
            repo.addDeadline(
                assetId = assetId,
                kind = `in`.billsafe.app.core.LifecycleKind.RETURN_WINDOW,
                title = "Return window closes — $assetName",
                dueDate = returnByDate,
                remindDays = listOf(7, 3, 1)
            ).onSuccess { created ->
                showMessage("Return window saved: ${`in`.billsafe.app.core.DateUtilsIst.formatDisplayDate(created.dueDate)}")
                if (repo.getCurrentState().profile.localPushReminders) {
                    DeadlineReminderWorker.runNow(getApplication())
                }
                autoSyncIfSignedIn()
            }.onFailure { err ->
                showMessage(err.message ?: "Please enter a valid date (YYYY-MM-DD or DD-MM-YYYY).")
            }
        }
    }

    fun saveComplaint(
        assetId: String,
        ticketNumber: String,
        contactDate: String,
        replyDueDate: String,
        notes: String,
        defectSummary: String
    ) {
        viewModelScope.launch {
            repo.addOrUpdateComplaint(
                assetId = assetId,
                ticketNumber = ticketNumber,
                contactDate = contactDate,
                replyDueDate = replyDueDate,
                notes = notes,
                defectSummary = defectSummary
            ).onSuccess {
                showMessage(
                    if (replyDueDate.isNotBlank()) "Complaint saved & reply deadline added to Coming up"
                    else "Complaint saved"
                )
                if (replyDueDate.isNotBlank() && repo.getCurrentState().profile.localPushReminders) {
                    DeadlineReminderWorker.runNow(getApplication())
                }
                autoSyncIfSignedIn()
            }.onFailure { err ->
                showMessage(err.message ?: repo.storageIssue.value ?: "Could not save complaint.")
            }
        }
    }

    // ==================== Online AI & Supabase Cloud Sync ====================

    fun saveGeminiKey(key: String) {
        runCatching {
            cloudStore.saveGeminiApiKey(key)
        }.onSuccess {
            _cloudSettings.value = cloudStore.readState(
                syncStatusMessage = if (key.isBlank()) "Cleared custom Gemini key" else "Gemini API key saved (encrypted)"
            )
            showMessage(if (key.isBlank()) "Gemini key cleared" else "Gemini key saved securely")
        }.onFailure { err ->
            showMessage(err.message ?: "Could not save Gemini key securely.")
        }
    }

    fun supabaseSignIn(email: String, password: String, onAuthenticated: () -> Unit = {}) {
        viewModelScope.launch {
            _cloudSettings.value = cloudStore.readState(isSyncing = true, syncStatusMessage = "Signing in…")
            val result = SupabaseClient.signInWithEmail(email, password)
            result.onSuccess { session ->
                cloudStore.saveSession(session)
                _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Signed in as ${session.email}")
                showMessage("Welcome back!")
                onAuthenticated()
                syncNow(silent = true)
            }.onFailure { err ->
                val msg = formatAuthError(err, isSignUp = false)
                _cloudSettings.value = cloudStore.readState(syncStatusMessage = msg)
                showMessage(msg)
            }
        }
    }

    fun supabaseSignUp(email: String, password: String, onAuthenticated: () -> Unit = {}) {
        viewModelScope.launch {
            _cloudSettings.value = cloudStore.readState(isSyncing = true, syncStatusMessage = "Creating account…")
            val result = SupabaseClient.signUpWithEmail(email, password)
            result.onSuccess { session ->
                cloudStore.saveSession(session)
                _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Account ready!")
                showMessage("Account created & signed in!")
                onAuthenticated()
                syncNow(silent = true)
            }.onFailure { err ->
                val msg = formatAuthError(err, isSignUp = true)
                _cloudSettings.value = cloudStore.readState(syncStatusMessage = msg)
                showMessage(msg)
            }
        }
    }

    private fun formatAuthError(err: Throwable, isSignUp: Boolean): String {
        val raw = err.message.orEmpty()
        return when {
            raw.contains("invalid login credentials", ignoreCase = true) ->
                if (isSignUp) "Could not create account. Check your email and password."
                else "Incorrect email or password. If you're new here, switch to CREATE ACCOUNT."
            raw.contains("already registered", ignoreCase = true) ->
                "An account already exists for this email. Switch to SIGN IN."
            raw.contains("at least 6", ignoreCase = true) ->
                "Password must be at least 6 characters."
            raw.contains("email not confirmed", ignoreCase = true) ->
                "Please confirm your email address before signing in."
            else -> raw.ifBlank { if (isSignUp) "Sign up failed" else "Sign in failed" }
        }
    }

    fun supabaseResetPassword(email: String) {
        if (email.isBlank() || !email.contains("@")) {
            showMessage("Enter your email address to reset your password.")
            return
        }
        viewModelScope.launch {
            _cloudSettings.value = cloudStore.readState(isSyncing = true, syncStatusMessage = "Sending reset link…")
            val result = SupabaseClient.sendPasswordReset(email)
            result.onSuccess {
                _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Reset email sent to ${email.trim()}")
                showMessage("Password reset email sent!")
            }.onFailure { err ->
                _cloudSettings.value = cloudStore.readState(syncStatusMessage = err.message ?: "Reset failed")
                showMessage(err.message ?: "Reset failed")
            }
        }
    }

    fun supabaseSignOut() {
        viewModelScope.launch {
            SupabaseClient.signOutRemote()
            cloudStore.clearSession()
            _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Signed out")
            showMessage("Signed out")
        }
    }

    private fun deleteRemoteStoragePaths(paths: List<String>) {
        if (paths.isEmpty()) return
        cloudStore.enqueueRemoteDeletes(paths)
        _cloudSettings.value = cloudStore.readState()
        if (SupabaseClient.currentSession() == null) return
        viewModelScope.launch {
            flushPendingRemoteDeletes()
        }
    }

    private suspend fun flushPendingRemoteDeletes(): Int {
        val pending = cloudStore.getPendingRemoteDeletes()
        if (pending.isEmpty() || SupabaseClient.currentSession() == null) return 0
        var failed = 0
        for (path in pending) {
            val res = SupabaseClient.deleteAttachment(path, onRefreshed = cloudStore::saveSession)
            if (res.isSuccess) {
                cloudStore.removePendingRemoteDelete(path)
            } else {
                failed += 1
            }
        }
        return failed
    }

    fun deleteAccountAndData(password: String?, onResult: (errorMessage: String?) -> Unit) {
        viewModelScope.launch {
            _cloudSettings.value = cloudStore.readState(isSyncing = true, syncStatusMessage = "Deleting account…")
            val res = SupabaseClient.deleteAccountAndCloudData(
                password = password,
                onRefreshed = cloudStore::saveSession
            )
            res.onSuccess {
                repo.wipeAllData()
                cloudStore.clearPendingRemoteDeletes()
                cloudStore.saveGeminiApiKey("")
                cloudStore.clearSession()
                _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Account deleted")
                showMessage("Account, data & stored bills deleted")
                onResult(null)
            }.onFailure { err ->
                val msg = err.message ?: "Could not delete account. Re-authenticate and try again."
                _cloudSettings.value = cloudStore.readState(syncStatusMessage = msg)
                showMessage(msg)
                onResult(msg)
            }
        }
    }

    fun syncNow(silent: Boolean = false) {
        val currentSession = SupabaseClient.currentSession()
        if (currentSession == null) {
            if (!silent) showMessage("Sign in first")
            return
        }

        viewModelScope.launch {
            _cloudSettings.value = cloudStore.readState(isSyncing = true, syncStatusMessage = "Syncing database…")
            val isolated = repo.isolateForAccount(currentSession.userId)
            if (isolated) {
                showMessage("Previous account's local vault was backed up separately and not uploaded.")
            }
            val deleteFailures = flushPendingRemoteDeletes()

            val directionLabel: String
            val syncedAtIso: String
            when (val v2Res = VaultV2SyncEngine.syncVault(repo.getCurrentState(), onRefreshed = cloudStore::saveSession)) {
                is V2SyncResult.Success -> {
                    repo.replaceAllState(v2Res.mergedState)
                    directionLabel = v2Res.directionLabel
                    syncedAtIso = v2Res.syncedAtIso
                }
                is V2SyncResult.Failure -> {
                    _cloudSettings.value = cloudStore.readState(syncStatusMessage = v2Res.message)
                    if (!silent) showMessage(v2Res.message)
                    return@launch
                }
            }

            var uploadedCount = 0
            var downloadedCount = 0
            var failedFiles = 0
            val activeUserId = currentSession.userId
            val currentAttachments = repo.getCurrentState().attachments

            // 1. Upload local -> {user_id}/{assetId}/{attId}-{fileName}
            currentAttachments
                .filter { it.storagePath.isNullOrBlank() && !it.localPath.isNullOrBlank() }
                .forEach { att ->
                    val file = File(att.localPath!!)
                    if (file.exists()) {
                        _cloudSettings.value = cloudStore.readState(
                            isSyncing = true,
                            syncStatusMessage = "Uploading ${att.fileName}…"
                        )
                        val up = SupabaseClient.uploadAttachment(
                            userId = activeUserId,
                            assetId = att.assetId,
                            attachmentId = att.id,
                            fileName = att.fileName,
                            mimeType = att.mimeType,
                            file = file,
                            expectedDigest = att.digestSha256,
                            onRefreshed = cloudStore::saveSession
                        )
                        up.onSuccess { path ->
                            repo.updateAttachmentStoragePath(att.id, path)
                            uploadedCount += 1
                        }.onFailure {
                            failedFiles += 1
                        }
                    }
                }

            // 2. Push updated state if any new storagePath was recorded
            var finalSyncIso = syncedAtIso
            if (uploadedCount > 0) {
                val pushRes = VaultV2SyncEngine.syncVault(repo.getCurrentState(), onRefreshed = cloudStore::saveSession)
                if (pushRes is V2SyncResult.Success) {
                    finalSyncIso = pushRes.syncedAtIso
                }
            }

            // 3. Download remote Supabase Storage -> local vault_files/
            val vaultDir = repo.getVaultFilesDir()
            repo.getCurrentState().attachments
                .filter { !it.storagePath.isNullOrBlank() }
                .forEach { att ->
                    val localExists = !att.localPath.isNullOrBlank() && File(att.localPath).exists()
                    if (!localExists) {
                        val safeName = SupabaseClient.sanitizeStorageFileName(att.fileName)
                        val targetFile = File(vaultDir, "${att.id}-$safeName")
                        _cloudSettings.value = cloudStore.readState(
                            isSyncing = true,
                            syncStatusMessage = "Downloading ${att.fileName}…"
                        )
                        val dl = SupabaseClient.downloadAttachment(
                            storagePath = att.storagePath!!,
                            targetFile = targetFile,
                            expectedDigest = att.digestSha256,
                            onRefreshed = cloudStore::saveSession
                        )
                        dl.onSuccess { savedFile ->
                            repo.updateAttachmentLocalPath(att.id, savedFile.absolutePath)
                            downloadedCount += 1
                        }.onFailure {
                            failedFiles += 1
                        }
                    }
                }

            cloudStore.saveLastSyncIso(finalSyncIso)
            val statusParts = mutableListOf(directionLabel)
            if (uploadedCount > 0) statusParts += "$uploadedCount uploaded"
            if (downloadedCount > 0) statusParts += "$downloadedCount downloaded"
            if (deleteFailures > 0) statusParts += "$deleteFailures pending delete(s)"
            if (failedFiles > 0) statusParts += "$failedFiles file(s) failed"
            val summary = statusParts.joinToString(" · ")
            _cloudSettings.value = cloudStore.readState(syncStatusMessage = summary)
            if (!silent) showMessage(summary)
        }
    }

    private fun autoSyncIfSignedIn() {
        val cs = cloudStore.readState()
        if (cs.isSignedIn && !cs.isSyncing) {
            syncNow(silent = true)
        }
    }

    fun sendTestAlert() {
        val sent = DeadlineReminderWorker.sendTestAlert(getApplication())
        if (sent) {
            showMessage("Test alert sent — check your notification shade!")
        } else {
            showMessage("Allow notification permission to receive smart alerts.")
        }
    }

    // ==================== Profile, Backups & Files ====================

    fun updateUserProfile(name: String, phone: String, email: String) {
        viewModelScope.launch {
            repo.updateProfile {
                it.copy(
                    name = name.trim(),
                    phone = phone.trim(),
                    email = email.trim()
                )
            }.onSuccess {
                showMessage("Profile saved")
                autoSyncIfSignedIn()
            }.onFailure { err ->
                showMessage(err.message ?: repo.storageIssue.value ?: "Could not save profile.")
            }
        }
    }

    fun updateTimezone(timezone: String) {
        val resolved = `in`.billsafe.app.core.DateUtilsIst.resolveZoneId(timezone).id
        viewModelScope.launch {
            repo.updateProfile { it.copy(timezone = resolved) }
                .onSuccess {
                    showMessage("Timezone set to $resolved")
                    if (repo.getCurrentState().profile.localPushReminders) {
                        DeadlineReminderWorker.runNow(getApplication())
                    }
                    autoSyncIfSignedIn()
                }
                .onFailure { err ->
                    showMessage(err.message ?: repo.storageIssue.value ?: "Could not save timezone.")
                }
        }
    }

    fun toggleLocalPushReminders(enabled: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(localPushReminders = enabled) }
                .onSuccess {
                    if (enabled) {
                        DeadlineReminderWorker.schedule(getApplication(), checkImmediately = true)
                        showMessage(
                            if (DeadlineReminderWorker.areNotificationsEnabled(getApplication())) {
                                "On-device reminders turned on"
                            } else {
                                "Reminder preference saved — allow notifications in Android settings to receive alerts."
                            }
                        )
                    } else {
                        DeadlineReminderWorker.cancel(getApplication())
                        showMessage("On-device reminders turned off")
                    }
                }
                .onFailure { err ->
                    showMessage(err.message ?: repo.storageIssue.value ?: "Could not update reminder setting.")
                }
        }
    }

    fun wipeAllData() {
        viewModelScope.launch {
            repo.wipeAllData()
                .onSuccess { showMessage("Everything deleted from this phone") }
                .onFailure { err -> showMessage(err.message ?: repo.storageIssue.value ?: "Could not clear local data.") }
        }
    }

    fun generateAndShareComplaintPdf(input: ComplaintLetterInput, activityContext: Context) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    ComplaintPdfGenerator.generate(getApplication(), input)
                }
            }.onSuccess { file ->
                shareFile(activityContext, file, "application/pdf", "Share Service Request PDF")
            }.onFailure { err ->
                showMessage(err.message ?: "Could not generate complaint PDF.")
            }
        }
    }

    fun exportAndShareVaultZip(activityContext: Context) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                ZipExporter.export(getApplication(), repo.getCurrentState())
            }
            shareFile(activityContext, file, "application/zip", "Save Full Backup ZIP")
        }
    }

    fun restoreBackupZip(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ZipExporter.restore(getApplication(), uri)
            }
            result.onSuccess { restored ->
                repo.replaceAllState(restored)
                    .onSuccess {
                        showMessage("Restored ${restored.assets.size} bills from backup")
                        autoSyncIfSignedIn()
                    }
                    .onFailure { err ->
                        showMessage(err.message ?: repo.storageIssue.value ?: "Backup read, but could not save to phone storage.")
                    }
            }.onFailure { err ->
                showMessage("Restore failed: ${err.message ?: "Invalid ZIP"}")
            }
        }
    }

    fun openFile(localPath: String, mimeType: String, activityContext: Context) {
        val file = File(localPath)
        if (!file.exists()) {
            showMessage("That bill file wasn't found on this phone")
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(
                getApplication(),
                "${getApplication<Application>().packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activityContext.startActivity(Intent.createChooser(intent, "Open Bill"))
        }.onFailure {
            shareExistingFile(localPath, mimeType, activityContext)
        }
    }

    fun shareExistingFile(localPath: String, mimeType: String, activityContext: Context) {
        val file = File(localPath)
        if (!file.exists()) {
            showMessage("That bill file wasn't found on this phone")
            return
        }
        shareFile(activityContext, file, mimeType, "Share Bill")
    }

    fun setAppLockEnabled(enabled: Boolean) {
        cloudStore.setAppLockEnabled(enabled)
        _cloudSettings.value = cloudStore.readState(
            isSyncing = _cloudSettings.value.isSyncing,
            syncStatusMessage = _cloudSettings.value.syncStatusMessage
        )
        showMessage(if (enabled) "Device app lock enabled" else "Device app lock disabled")
    }

    fun setPreferredLanguage(langCode: String) {
        cloudStore.setPreferredLanguage(langCode)
        _cloudSettings.value = cloudStore.readState(
            isSyncing = _cloudSettings.value.isSyncing,
            syncStatusMessage = _cloudSettings.value.syncStatusMessage
        )
        val label = when (langCode) {
            "hi" -> "हिन्दी"
            "te" -> "తెలుగు"
            else -> "English"
        }
        showMessage("Language saved: $label (restart app to reload system resources)")
    }

    private fun shareFile(activityContext: Context, file: File, mimeType: String, chooserTitle: String) {
        runCatching {
            val uri = FileProvider.getUriForFile(
                getApplication(),
                "${getApplication<Application>().packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activityContext.startActivity(Intent.createChooser(intent, chooserTitle))
        }.onFailure {
            showMessage("Could not open share sheet: ${it.message}")
        }
    }
}
