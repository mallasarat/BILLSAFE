package `in`.billsafe.app.data

import android.content.Context
import `in`.billsafe.app.BuildConfig

data class CloudConfigUiState(
    val geminiApiKey: String = "",
    val geminiKeyFromBuildConfig: Boolean = false,
    val userIdentifier: String? = null,
    val userId: String? = null,
    val lastSyncIso: String? = null,
    val isSyncing: Boolean = false,
    val syncStatusMessage: String? = null
) {
    val hasGeminiKey: Boolean get() = geminiApiKey.isNotBlank()
    val isSignedIn: Boolean get() = !userId.isNullOrBlank()
}

/**
 * Private SharedPreferences store for Gemini API key and cached sync metadata.
 * Firebase Auth persists and refreshes user sessions securely via the Firebase SDK.
 * Kept separate from VaultState so secrets are never written into exported ZIP backups.
 */
class CloudSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun readState(isSyncing: Boolean = false, syncStatusMessage: String? = null): CloudConfigUiState {
        val storedGemini = prefs.getString(KEY_GEMINI_API_KEY, "").orEmpty().trim()
        val buildGemini = BuildConfig.GEMINI_API_KEY.trim()
        val effectiveGemini = storedGemini.ifBlank { buildGemini }

        val fbUser = FirebaseSyncClient.currentUser()
        val effectiveUid = fbUser?.uid ?: prefs.getString(KEY_USER_ID, null)?.takeIf { it.isNotBlank() }
        val effectiveIdentifier = fbUser?.identifier
            ?: prefs.getString(KEY_USER_IDENTIFIER, null)?.takeIf { it.isNotBlank() }

        return CloudConfigUiState(
            geminiApiKey = effectiveGemini,
            geminiKeyFromBuildConfig = storedGemini.isBlank() && buildGemini.isNotBlank(),
            userIdentifier = effectiveIdentifier,
            userId = effectiveUid,
            lastSyncIso = prefs.getString(KEY_LAST_SYNC_ISO, null)?.takeIf { it.isNotBlank() },
            isSyncing = isSyncing,
            syncStatusMessage = syncStatusMessage
        )
    }

    fun getEffectiveGeminiKey(): String = readState().geminiApiKey

    fun getUserId(): String = FirebaseSyncClient.currentUser()?.uid
        ?: prefs.getString(KEY_USER_ID, "").orEmpty()

    fun saveGeminiApiKey(key: String) {
        prefs.edit().putString(KEY_GEMINI_API_KEY, key.trim()).apply()
    }

    fun saveUserCache(user: FirebaseUserInfo) {
        prefs.edit()
            .putString(KEY_USER_ID, user.uid)
            .putString(KEY_USER_IDENTIFIER, user.identifier)
            .apply()
    }

    fun saveLastSyncIso(iso: String) {
        prefs.edit().putString(KEY_LAST_SYNC_ISO, iso).apply()
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_USER_ID)
            .remove(KEY_USER_IDENTIFIER)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "billsafe_cloud_settings"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_USER_ID = "firebase_user_id"
        private const val KEY_USER_IDENTIFIER = "firebase_user_identifier"
        private const val KEY_LAST_SYNC_ISO = "firebase_last_sync_iso"
    }
}
