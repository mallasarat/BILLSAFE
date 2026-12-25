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
import `in`.billsafe.app.data.CloudConfigUiState
import `in`.billsafe.app.data.CloudSettingsStore
import `in`.billsafe.app.data.ComplaintLetterInput
import `in`.billsafe.app.data.ComplaintPdfGenerator
import `in`.billsafe.app.data.SavedAttachmentDraft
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
        _cloudSettings.value = cloudStore.readState()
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

    // ==================== Local Vault & Optional Cloud Hooks ====================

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
        showMessage("No cloud backend is configured yet.")
    }

    fun signUp(email: String, password: String, onAuthenticated: () -> Unit = {}) {
        showMessage("No cloud backend is configured yet.")
    }

    fun confirmSignUp(code: String, onAuthenticated: () -> Unit = {}) {
        clearPendingAuthFlows()
        showMessage("No cloud backend is configured yet.")
    }

    fun resendSignUpCode() {
        showMessage("No cloud backend is configured yet.")
    }

    fun requestPasswordReset(email: String) {
        showMessage("No cloud backend is configured yet.")
    }

    fun confirmPasswordReset(code: String, newPassword: String) {
        showMessage("No cloud backend is configured yet.")
    }

    fun signOut() {
        clearPendingAuthFlows()
        _offlineBypass.value = false
        cloudStore.clearSession()
        _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Local mode")
    }

    private fun deleteRemoteStoragePaths(paths: List<String>) {
        // No cloud storage backend configured.
    }

    fun deleteAccountAndData(password: String?, onResult: (errorMessage: String?) -> Unit) {
        viewModelScope.launch {
            val res = repo.wipeAllData()
            if (res.isFailure) {
                onResult(res.exceptionOrNull()?.message ?: "Could not clear local vault.")
                return@launch
            }
            cloudStore.saveGeminiApiKey("")
            cloudStore.clearSession()
            clearPendingAuthFlows()
            _cloudSettings.value = cloudStore.readState(syncStatusMessage = "Local data cleared")
            showMessage("Local vault cleared")
            onResult(null)
        }
    }

    fun syncNow(silent: Boolean = false) {
        if (!silent) showMessage("No cloud backend configured — all data stays on this phone.")
    }

    private fun autoSyncIfSignedIn() {
        // No-op in local-first mode.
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
