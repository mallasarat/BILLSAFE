package `in`.billsafe.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class CloudConfigUiState(
    val geminiApiKey: String = "",
    val geminiKeyFromBuildConfig: Boolean = false,
    val userIdentifier: String? = null,
    val userId: String? = null,
    val lastSyncIso: String? = null,
    val isSyncing: Boolean = false,
    val syncStatusMessage: String? = null,
    val pendingRemoteDeleteCount: Int = 0,
    val appLockEnabled: Boolean = false,
    val preferredLanguage: String = "en",
    val cloudConfigured: Boolean = false
) {
    val hasGeminiKey: Boolean get() = geminiApiKey.isNotBlank()
    val isSignedIn: Boolean get() = !userId.isNullOrBlank()
}

/**
 * Hardware-backed Android Keystore AES-256-GCM helper for encrypting sensitive local prefs
 * (such as user-supplied API keys) without deprecated security-crypto dependencies.
 */
private object KeystorePrefCipher {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "billsafe_local_prefs_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX = "enc:v1:"
    private const val GCM_TAG_BITS = 128

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encrypt(plaintext: String): String {
        val trimmed = plaintext.trim()
        if (trimmed.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val ct = Base64.encodeToString(cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        return "$PREFIX$iv:$ct"
    }

    fun decrypt(stored: String): String? {
        if (!stored.startsWith(PREFIX)) return null
        val payload = stored.removePrefix(PREFIX)
        val parts = payload.split(':', limit = 2)
        if (parts.size != 2) return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
    }

    fun isEncrypted(stored: String): Boolean = stored.startsWith(PREFIX)
}

/**
 * Private SharedPreferences store for optional user-entered Gemini API key, cached sync metadata,
 * and pending remote Cloud Storage delete queue.
 *
 * Build-time GEMINI_API_KEY injection has been removed so no secret is embedded in the APK.
 * User-entered keys are encrypted at rest with Android Keystore AES-256-GCM.
 */
class CloudSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun readState(isSyncing: Boolean = false, syncStatusMessage: String? = null): CloudConfigUiState {
        val effectiveGemini = readDecryptedGeminiKey()
        val cloudUser = AmplifySyncClient.currentUser()
        val effectiveUid = cloudUser?.uid ?: prefs.getString(KEY_USER_ID, null)?.takeIf { it.isNotBlank() }
        val effectiveIdentifier = cloudUser?.identifier
            ?: prefs.getString(KEY_USER_IDENTIFIER, null)?.takeIf { it.isNotBlank() }

        return CloudConfigUiState(
            geminiApiKey = effectiveGemini,
            geminiKeyFromBuildConfig = false,
            userIdentifier = effectiveIdentifier,
            userId = effectiveUid,
            lastSyncIso = prefs.getString(KEY_LAST_SYNC_ISO, null)?.takeIf { it.isNotBlank() },
            isSyncing = isSyncing,
            syncStatusMessage = syncStatusMessage,
            pendingRemoteDeleteCount = getPendingRemoteDeletes().size,
            appLockEnabled = prefs.getBoolean(KEY_APP_LOCK_ENABLED, false),
            preferredLanguage = prefs.getString(KEY_PREFERRED_LANG, "en") ?: "en",
            cloudConfigured = AmplifySyncClient.isConfigured()
        )
    }

    fun setAppLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK_ENABLED, enabled).apply()
    }

    fun isAppLockEnabled(): Boolean = prefs.getBoolean(KEY_APP_LOCK_ENABLED, false)

    fun setPreferredLanguage(langCode: String) {
        val safe = if (langCode in setOf("en", "hi", "te")) langCode else "en"
        prefs.edit().putString(KEY_PREFERRED_LANG, safe).apply()
    }

    fun getPreferredLanguage(): String = prefs.getString(KEY_PREFERRED_LANG, "en") ?: "en"

    private fun readDecryptedGeminiKey(): String {
        val raw = prefs.getString(KEY_GEMINI_API_KEY, "").orEmpty().trim()
        if (raw.isEmpty()) return ""
        if (KeystorePrefCipher.isEncrypted(raw)) {
            return KeystorePrefCipher.decrypt(raw).orEmpty().trim()
        }
        // Migrate legacy plaintext key to Android Keystore encrypted format transparently.
        runCatching {
            val encrypted = KeystorePrefCipher.encrypt(raw)
            prefs.edit().putString(KEY_GEMINI_API_KEY, encrypted).apply()
        }
        return raw
    }

    fun getEffectiveGeminiKey(): String = readDecryptedGeminiKey()

    fun getUserId(): String = AmplifySyncClient.currentUser()?.uid
        ?: prefs.getString(KEY_USER_ID, "").orEmpty()

    fun saveGeminiApiKey(key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_GEMINI_API_KEY).apply()
            return
        }
        val encrypted = runCatching { KeystorePrefCipher.encrypt(trimmed) }.getOrNull()
        if (encrypted != null) {
            prefs.edit().putString(KEY_GEMINI_API_KEY, encrypted).apply()
        } else {
            // Do not silently write plaintext if Keystore fails.
            throw IllegalStateException("Could not encrypt API key with Android Keystore.")
        }
    }

    fun saveUserCache(user: CloudUserInfo) {
        prefs.edit()
            .putString(KEY_USER_ID, user.uid)
            .putString(KEY_USER_IDENTIFIER, user.identifier)
            .apply()
    }

    fun saveLastSyncIso(iso: String) {
        prefs.edit().putString(KEY_LAST_SYNC_ISO, iso).apply()
    }

    fun enqueueRemoteDeletes(paths: Collection<String>) {
        if (paths.isEmpty()) return
        val next = getPendingRemoteDeletes().toMutableSet()
        paths.filter { it.isNotBlank() }.forEach { next.add(it.trim()) }
        prefs.edit().putStringSet(KEY_PENDING_REMOTE_DELETES, next).apply()
    }

    fun getPendingRemoteDeletes(): Set<String> =
        prefs.getStringSet(KEY_PENDING_REMOTE_DELETES, emptySet())?.toSet() ?: emptySet()

    fun removePendingRemoteDelete(path: String) {
        val current = getPendingRemoteDeletes()
        if (path !in current) return
        prefs.edit().putStringSet(KEY_PENDING_REMOTE_DELETES, current - path).apply()
    }

    fun clearPendingRemoteDeletes() {
        prefs.edit().remove(KEY_PENDING_REMOTE_DELETES).apply()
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
        private const val KEY_USER_ID = "cloud_user_id"
        private const val KEY_USER_IDENTIFIER = "cloud_user_identifier"
        private const val KEY_LAST_SYNC_ISO = "cloud_last_sync_iso"
        private const val KEY_PENDING_REMOTE_DELETES = "pending_remote_storage_deletes"
        private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
        private const val KEY_PREFERRED_LANG = "preferred_language"
    }
}
