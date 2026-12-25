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
import `in`.billsafe.app.core.AnalyzedProductRecord
import `in`.billsafe.app.core.AssetCategory
import `in`.billsafe.app.core.AssetRecord
import `in`.billsafe.app.core.IngestSource
import `in`.billsafe.app.core.LifecycleRecord
import `in`.billsafe.app.core.MaintenancePreset
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.data.AmplifySyncClient
import `in`.billsafe.app.data.AuthSignUpOutcome
import `in`.billsafe.app.data.CloudConfigUiState
import `in`.billsafe.app.data.CloudSettingsStore
import `in`.billsafe.app.data.ComplaintLetterInput
import `in`.billsafe.app.data.ComplaintPdfGenerator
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

    private val _pendingConfirmEmail = MutableStateFlow<String?>(null)
    val pendingConfirmEmail: StateFlow<String?> = _pendingConfirmEmail.asStateFlow()

    private val _pendingResetEmail = MutableStateFlow<String?>(null)
    val pendingResetEmail: StateFlow<String?> = _pendingResetEmail.asStateFlow()

    private val _offlineBypass = MutableStateFlow(false)
    val offlineBypass: StateFlow<Boolean> = _offlineBypass.asStateFlow()

    private var pendingSignUpPassword: String? = null

    private val _toastEvent = MutableStateFlow<ToastEvent?>(null)
    val toastEvent: StateFlow<ToastEvent?> = _toastEvent.asStateFlow()

    init {
        viewModelScope.launch {
            if (AmplifySyncClient.isConfigured()) {
                val restored = AmplifySyncClient.refreshCurrentUser()
                if (restored != null) {
                    cloudStore.saveUserCache(restored)
                    _cloudSettings.value = cloudStore.readState()
                    syncNow(silent = true)
                }
            }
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
            val asset = repo.addAsset(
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
            if (repo.getCurrentState().assets.any { it.id == asset.id }) {
                showMessage("Bill saved")
                autoSyncIfSignedIn()
                onSaved(asset.id)
            } else {
                showMessage(repo.storageIssue.value ?: "Could not save bill to device storage.")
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
            val updated = repo.updateAsset(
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
            if (updated == null) {
                showMessage(repo.storageIssue.value ?: "Could not save changes to device storage.")
                return@launch
            }
            showMessage("Bill updated")
            autoSyncIfSignedIn()
            onSaved()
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
            val outcome = repo.toggleLifecycleDone(lifecycleId)
            if (outcome == null) {
                repo.storageIssue.value?.let { showMessage(it) }
                return@launch
            }
            val prev: LifecycleRecord = outcome.previous
            _toastEvent.value = ToastEvent(
                message = outcome.message,
                actionLabel = "Undo",
                onAction = {
                    viewModelScope.launch {
                        repo.restoreLifecycle(prev)
                    }
                }
            )
            autoSyncIfSignedIn()
        }
    }

    // ==================== Standalone Product Analyzer ====================

    fun saveAnalyzedProduct(record: AnalyzedProductRecord, learnedHint: String? = null) {
        viewModelScope.launch {
            repo.saveAnalyzedProduct(record, learnedHint)
            showMessage("Saved daily tracker for ${record.productName}")
            autoSyncIfSignedIn()
        }
    }

    fun deleteAnalyzedProduct(productId: String) {
        viewModelScope.launch {
            repo.deleteAnalyzedProduct(productId)
            showMessage("Removed from Analyzer")
            autoSyncIfSignedIn()
        }
    }

    fun toggleAnalyzerTaskToday(productId: String, taskId: String) {
        viewModelScope.launch {
            val done = repo.toggleAnalyzerTaskToday(productId, taskId)
            showMessage(if (done) "Nice! Pattern updated" else "Unchecked for today")
            autoSyncIfSignedIn()
        }
    }

    fun skipAnalyzerTaskToday(productId: String, taskId: String) {
        viewModelScope.launch {
            repo.skipAnalyzerTaskToday(productId, taskId)
            showMessage("Noted — Analyzer will adapt future plans")
            autoSyncIfSignedIn()
        }
    }

    // ==================== Online AI & AWS Amplify Cloud Sync ====================

    fun continueOffline() {
        _offlineBypass.value = true
        showMessage("Using local vault on this phone")
    }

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

    fun clearPendingAuthFlows() {
        _pendingConfirmEmail.value = null
        _pendingResetEmail.value = null
        pendingSignUpPassword = null
    }

    fun signIn(email: String, password: String, onAuthenticated: () -> Unit = {}) {
        viewModelScope.launch {
            _cloudSettings.value = cloudStore.readState(isSyncing = true, syncStatusMessage = "Signing in…")
            val result = AmplifySyncClient.signInWithEmail(email, password)
            result.onSuccess { user ->
                cloudStore.saveUserCache(user)
                clearPendingAuthFlows()
                _offlineBypass.value = false
                _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Signed in as ${user.identifier}")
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

    fun signUp(email: String, password: String, onAuthenticated: () -> Unit = {}) {
        viewModelScope.launch {
            _cloudSettings.value = cloudStore.readState(isSyncing = true, syncStatusMessage = "Creating account…")
            val result = AmplifySyncClient.signUpWithEmail(email, password)
            result.onSuccess { outcome ->
                when (outcome) {
                    is AuthSignUpOutcome.SignedIn -> {
                        cloudStore.saveUserCache(outcome.user)
                        clearPendingAuthFlows()
                        _offlineBypass.value = false
                        _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Account ready!")
                        showMessage("Account created & signed in!")
                        onAuthenticated()
                        syncNow(silent = true)
                    }
                    is AuthSignUpOutcome.NeedsConfirmation -> {
                        pendingSignUpPassword = password
                        _pendingConfirmEmail.value = outcome.email
                        _pendingResetEmail.value = null
                        val dest = outcome.destination ?: outcome.email
                        _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Verification code sent to $dest")
                        showMessage("Check your email for the verification code")
                    }
                }
            }.onFailure { err ->
                val msg = formatAuthError(err, isSignUp = true)
                _cloudSettings.value = cloudStore.readState(syncStatusMessage = msg)
                showMessage(msg)
            }
        }
    }

    fun confirmSignUp(code: String, onAuthenticated: () -> Unit = {}) {
        val email = _pendingConfirmEmail.value
        if (email.isNullOrBlank()) {
            showMessage("Enter your email and create an account first.")
            return
        }
        viewModelScope.launch {
            _cloudSettings.value = cloudStore.readState(isSyncing = true, syncStatusMessage = "Verifying code…")
            val res = AmplifySyncClient.confirmSignUp(email, code, pendingSignUpPassword)
            res.onSuccess { signedInUser ->
                if (signedInUser != null) {
                    cloudStore.saveUserCache(signedInUser)
                    clearPendingAuthFlows()
                    _offlineBypass.value = false
                    _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Signed in as ${signedInUser.identifier}")
                    showMessage("Email verified & signed in!")
                    onAuthenticated()
                    syncNow(silent = true)
                } else {
                    clearPendingAuthFlows()
                    _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Email verified — please sign in")
                    showMessage("Email verified! Sign in with your password.")
                }
            }.onFailure { err ->
                val msg = formatAuthError(err, isSignUp = true)
                _cloudSettings.value = cloudStore.readState(syncStatusMessage = msg)
                showMessage(msg)
            }
        }
    }

    fun resendSignUpCode() {
        val email = _pendingConfirmEmail.value ?: return
        viewModelScope.launch {
            _cloudSettings.value = cloudStore.readState(isSyncing = true, syncStatusMessage = "Resending code…")
            AmplifySyncClient.resendSignUpCode(email)
                .onSuccess {
                    _cloudSettings.value = cloudStore.readState(syncStatusMessage = "New code sent to $email")
                    showMessage("Verification code resent")
                }
                .onFailure { err ->
                    val msg = formatAuthError(err, isSignUp = true)
                    _cloudSettings.value = cloudStore.readState(syncStatusMessage = msg)
                    showMessage(msg)
                }
        }
    }

    fun requestPasswordReset(email: String) {
        if (email.isBlank() || !email.contains("@")) {
            showMessage("Enter your email address to reset your password.")
            return
        }
        viewModelScope.launch {
            _cloudSettings.value = cloudStore.readState(isSyncing = true, syncStatusMessage = "Sending reset code…")
            AmplifySyncClient.requestPasswordReset(email)
                .onSuccess { dest ->
                    _pendingResetEmail.value = email.trim().lowercase()
                    _pendingConfirmEmail.value = null
                    _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Reset code sent to ${dest ?: email.trim()}")
                    showMessage("Check your email for the reset code")
                }
                .onFailure { err ->
                    val msg = formatAuthError(err, isSignUp = false)
                    _cloudSettings.value = cloudStore.readState(syncStatusMessage = msg)
                    showMessage(msg)
                }
        }
    }

    fun confirmPasswordReset(code: String, newPassword: String) {
        val email = _pendingResetEmail.value
        if (email.isNullOrBlank()) {
            showMessage("Request a password reset first.")
            return
        }
        viewModelScope.launch {
            _cloudSettings.value = cloudStore.readState(isSyncing = true, syncStatusMessage = "Updating password…")
            AmplifySyncClient.confirmPasswordReset(email, code, newPassword)
                .onSuccess {
                    _pendingResetEmail.value = null
                    _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Password updated — sign in now")
                    showMessage("Password updated! Sign in with your new password.")
                }
                .onFailure { err ->
                    val msg = formatAuthError(err, isSignUp = false)
                    _cloudSettings.value = cloudStore.readState(syncStatusMessage = msg)
                    showMessage(msg)
                }
        }
    }

    private fun formatAuthError(err: Throwable, isSignUp: Boolean): String {
        val raw = err.message.orEmpty()
        return when {
            raw.contains("Incorrect username or password", ignoreCase = true) ||
                raw.contains("UserNotFound", ignoreCase = true) ||
                raw.contains("NotAuthorized", ignoreCase = true) ->
                if (isSignUp) "Could not create account. Check your email and password."
                else "Incorrect email or password. If you're new here, switch to CREATE ACCOUNT."
            raw.contains("UsernameExists", ignoreCase = true) ||
                raw.contains("already exists", ignoreCase = true) ->
                "An account already exists for this email. Switch to SIGN IN."
            raw.contains("InvalidPassword", ignoreCase = true) ||
                raw.contains("password", ignoreCase = true) && raw.contains("length", ignoreCase = true) ->
                "Password must meet length/complexity rules (8+ characters with upper, lower, number, symbol)."
            raw.contains("CodeMismatch", ignoreCase = true) ->
                "Invalid verification code. Please check your email and try again."
            raw.contains("ExpiredCode", ignoreCase = true) ->
                "Verification code expired. Request a new code."
            raw.contains("network", ignoreCase = true) || raw.contains("UnknownHost", ignoreCase = true) ->
                "Network error. Check your internet connection and try again."
            else -> raw.ifBlank { if (isSignUp) "Sign up failed" else "Sign in failed" }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            clearPendingAuthFlows()
            _offlineBypass.value = false
            AmplifySyncClient.signOut()
            cloudStore.clearSession()
            _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Signed out")
            showMessage("Signed out")
        }
    }

    private fun deleteRemoteStoragePaths(paths: List<String>) {
        if (paths.isEmpty()) return
        // Always persist to queue first so offline/failed deletes are retried on next sync.
        cloudStore.enqueueRemoteDeletes(paths)
        _cloudSettings.value = cloudStore.readState()
        if (AmplifySyncClient.currentUser() == null || !AmplifySyncClient.isConfigured()) return
        viewModelScope.launch {
            flushPendingRemoteDeletes()
        }
    }

    private suspend fun flushPendingRemoteDeletes(): Int {
        val pending = cloudStore.getPendingRemoteDeletes()
        if (pending.isEmpty() || AmplifySyncClient.currentUser() == null || !AmplifySyncClient.isConfigured()) return 0
        var failed = 0
        for (path in pending) {
            val res = AmplifySyncClient.deleteAttachment(path)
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
            val res = AmplifySyncClient.deleteAccountAndCloudData(password)
            res.onSuccess {
                repo.wipeAllData()
                cloudStore.clearPendingRemoteDeletes()
                cloudStore.saveGeminiApiKey("")
                cloudStore.clearSession()
                clearPendingAuthFlows()
                _offlineBypass.value = false
                _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Account deleted")
                showMessage("Account and stored bills deleted")
                onResult(null)
            }.onFailure { err ->
                val msg = err.message ?: "Could not delete account. Check your password and try again."
                _cloudSettings.value = cloudStore.readState(syncStatusMessage = msg)
                showMessage(msg)
                onResult(msg)
            }
        }
    }

    fun syncNow(silent: Boolean = false) {
        if (!AmplifySyncClient.isConfigured()) {
            if (!silent) showMessage("Cloud backend not configured yet — saved locally on phone.")
            return
        }
        val currentUser = AmplifySyncClient.currentUser()
        if (currentUser == null) {
            if (!silent) showMessage("Sign in first")
            return
        }

        viewModelScope.launch {
            _cloudSettings.value = cloudStore.readState(isSyncing = true, syncStatusMessage = "Syncing database…")
            // Cross-user upload guard: isolate local data before syncing if account changed.
            val isolated = repo.isolateForAccount(currentUser.uid)
            if (isolated) {
                showMessage("Previous account's local vault was backed up separately and not uploaded.")
            }
            // Retry any pending S3 deletions first.
            val deleteFailures = flushPendingRemoteDeletes()

            val directionLabel: String
            val syncedAtIso: String
            when (val v2Res = VaultV2SyncEngine.syncVault(repo.getCurrentState())) {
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

            // S3 Storage sync: upload local bill files lacking storagePath, download remote files missing locally
            var uploadedCount = 0
            var downloadedCount = 0
            var failedFiles = 0
            val currentAttachments = repo.getCurrentState().attachments

            currentAttachments
                .filter { it.storagePath.isNullOrBlank() && !it.localPath.isNullOrBlank() }
                .forEach { att ->
                    val file = File(att.localPath!!)
                    if (file.exists()) {
                        _cloudSettings.value = cloudStore.readState(
                            isSyncing = true,
                            syncStatusMessage = "Uploading ${att.fileName}…"
                        )
                        val up = AmplifySyncClient.uploadAttachment(
                            assetId = att.assetId,
                            attachmentId = att.id,
                            fileName = att.fileName,
                            mimeType = att.mimeType,
                            file = file
                        )
                        up.onSuccess { path ->
                            repo.updateAttachmentStoragePath(att.id, path)
                            uploadedCount += 1
                        }.onFailure {
                            failedFiles += 1
                        }
                    }
                }

            var finalSyncIso = syncedAtIso
            if (uploadedCount > 0) {
                val pushRes = VaultV2SyncEngine.syncVault(repo.getCurrentState())
                if (pushRes is V2SyncResult.Success) {
                    finalSyncIso = pushRes.syncedAtIso
                }
            }

            val vaultDir = repo.getVaultFilesDir()
            repo.getCurrentState().attachments
                .filter { !it.storagePath.isNullOrBlank() }
                .forEach { att ->
                    val localExists = !att.localPath.isNullOrBlank() && File(att.localPath).exists()
                    if (!localExists) {
                        val safeName = AmplifySyncClient.sanitizeStorageFileName(att.fileName)
                        val targetFile = File(vaultDir, "${att.id}-$safeName")
                        _cloudSettings.value = cloudStore.readState(
                            isSyncing = true,
                            syncStatusMessage = "Downloading ${att.fileName}…"
                        )
                        val dl = AmplifySyncClient.downloadAttachment(
                            storagePath = att.storagePath!!,
                            targetFile = targetFile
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
        if (cs.cloudConfigured && cs.isSignedIn && !cs.isSyncing) {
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
            }
            showMessage("Profile saved")
            autoSyncIfSignedIn()
        }
    }

    fun toggleLocalPushReminders(enabled: Boolean) {
        viewModelScope.launch {
            repo.updateProfile { it.copy(localPushReminders = enabled) }
            if (enabled) {
                DeadlineReminderWorker.schedule(getApplication())
                showMessage("Smart alerts turned on")
            } else {
                DeadlineReminderWorker.cancel(getApplication())
                showMessage("Smart alerts turned off")
            }
        }
    }

    fun wipeAllData() {
        viewModelScope.launch {
            repo.wipeAllData()
            showMessage("Everything deleted from this phone")
        }
    }

    fun generateAndShareComplaintPdf(input: ComplaintLetterInput, activityContext: Context) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                ComplaintPdfGenerator.generate(getApplication(), input)
            }
            shareFile(activityContext, file, "application/pdf", "Share Service Request PDF")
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
                showMessage("Restored ${restored.assets.size} bills & ${restored.analyzedProducts.size} analyzed items")
                autoSyncIfSignedIn()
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
