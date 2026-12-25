package `in`.billsafe.app.data

import android.app.Activity
import android.net.Uri
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.firestore
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageReference
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.VaultState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.concurrent.TimeUnit

data class FirebaseUserInfo(
    val uid: String,
    val identifier: String
)

data class FirebaseSyncOutcome(
    val mergedState: VaultState,
    val directionLabel: String,
    val syncedAtIso: String
)

class ReauthRequiredException(message: String) : IllegalStateException(message)

/**
 * Firebase Auth, Cloud Firestore, and Cloud Storage client for BillSafe Android.
 *
 * - Auth: Email/Password sign-up & sign-in (instant login), Phone SMS OTP, password reset
 * - Firestore: `vault_states/{uid}` (strict owner-only rules in firestore.rules)
 * - Storage: `billsafe-vault/{uid}/{assetId}/{attId}-{fileName}` (strict owner-only rules in storage.rules)
 */
object FirebaseSyncClient {
    const val DATABASE_ID = "ai-studio-billsafeindia-dc7f6de7-d923-4459-8001-8452a4cd8ec7"
    const val COLLECTION_VAULT_STATES = "vault_states"
    const val COLLECTION_WEB_VAULT_STATES = "web_vault_states"
    const val COLLECTION_INBOUND_TOKENS = "inbound_tokens"
    const val STORAGE_ROOT = "billsafe-vault"
    const val MAX_UPLOAD_BYTES = 10L * 1024L * 1024L // 10 MiB (matches storage.rules)
    private const val MAX_FIRESTORE_STATE_CHARS = 950_000
    private const val SCHEMA_VERSION = 1L
    private const val REAUTH_WINDOW_MS = 5L * 60L * 1000L

    private fun db() = Firebase.firestore(DATABASE_ID)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Produces a safe URL-friendly filename while preserving its extension. */
    fun sanitizeStorageFileName(fileName: String): String {
        val trimmed = fileName.trim().ifBlank { "bill.bin" }
        val dotIdx = trimmed.lastIndexOf('.')
        val baseRaw = if (dotIdx > 0) trimmed.substring(0, dotIdx) else trimmed
        val extRaw = if (dotIdx > 0 && dotIdx < trimmed.lastIndex) {
            "." + trimmed.substring(dotIdx + 1).lowercase().replace(Regex("[^a-z0-9]"), "")
        } else ""
        val cleanBase = baseRaw
            .lowercase()
            .replace(Regex("[^a-z0-9_-]+"), "-")
            .trim('-', '_')
            .ifBlank { "bill" }
            .take(48)
        return "$cleanBase$extRaw"
    }

    /** Canonical Cloud Storage path matching storage.rules: billsafe-vault/{uid}/{assetId}/{attId}-{fileName}. */
    fun buildStorageObjectPath(
        userId: String,
        assetId: String,
        attachmentId: String,
        fileName: String
    ): String {
        val safeName = sanitizeStorageFileName(fileName)
        return "$STORAGE_ROOT/${userId.trim()}/${assetId.trim()}/${attachmentId.trim()}-$safeName"
    }

    /** Normalizes a user-entered phone number to E.164 format (defaults 10-digit numbers to +91). */
    fun normalizePhoneE164(raw: String): String {
        val compact = raw.trim().replace(Regex("[\\s\\-().]"), "")
        return when {
            compact.startsWith("+") -> compact
            compact.length == 10 && compact.all { it.isDigit() } -> "+91$compact"
            compact.length == 12 && compact.startsWith("91") && compact.all { it.isDigit() } -> "+$compact"
            else -> "+$compact"
        }
    }

    /** True when the input looks like a phone number rather than an email address. */
    fun isPhoneIdentifier(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.contains("@")) return false
        val digits = trimmed.filter { it.isDigit() }
        return digits.length in 10..15 && trimmed.all { it.isDigit() || it in "+- ()" }
    }

    // ==================== Firebase Auth ====================

    fun currentUser(): FirebaseUserInfo? =
        runCatching { Firebase.auth.currentUser?.toInfo() }.getOrNull()

    private fun FirebaseUser.toInfo(): FirebaseUserInfo =
        FirebaseUserInfo(
            uid = uid,
            identifier = email?.takeIf { it.isNotBlank() }
                ?: phoneNumber?.takeIf { it.isNotBlank() }
                ?: uid
        )

    suspend fun signUpWithEmail(email: String, password: String): Result<FirebaseUserInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val res = Firebase.auth.createUserWithEmailAndPassword(email.trim(), password).await()
                val user = res.user ?: throw IllegalStateException("Account created but user session was empty.")
                user.toInfo()
            }
        }

    suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUserInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val res = Firebase.auth.signInWithEmailAndPassword(email.trim(), password).await()
                val user = res.user ?: throw IllegalStateException("Sign in succeeded but user session was empty.")
                user.toInfo()
            }
        }

    suspend fun signInWithGoogle(activity: Activity): Result<FirebaseUserInfo> =
        runCatching {
            val resId = activity.resources.getIdentifier(
                "default_web_client_id",
                "string",
                activity.packageName
            )
            if (resId == 0) {
                throw IllegalStateException(
                    "Google Sign-In is missing default_web_client_id. Add google-services.json with SHA-1 configured to apps/android/app/."
                )
            }
            val serverClientId = activity.getString(resId)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(serverClientId)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val credentialManager = CredentialManager.create(activity)
            val response = try {
                credentialManager.getCredential(activity, request)
            } catch (_: GetCredentialCancellationException) {
                throw IllegalStateException("Google sign-in was cancelled.")
            }

            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                val authResult = withContext(Dispatchers.IO) {
                    Firebase.auth.signInWithCredential(firebaseCred).await()
                }
                val user = authResult.user
                    ?: throw IllegalStateException("Google sign-in succeeded but user session was empty.")
                user.toInfo()
            } else {
                throw IllegalStateException("Unsupported credential returned from Google Sign-In.")
            }
        }

    fun startPhoneVerification(
        activity: Activity,
        rawPhone: String,
        onCodeSent: (verificationId: String, normalizedPhone: String) -> Unit,
        onAutoVerified: (PhoneAuthCredential) -> Unit,
        onFailed: (String) -> Unit
    ) {
        val phone = normalizePhoneE164(rawPhone)
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                onAutoVerified(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                val msg = e.message ?: "Phone verification failed."
                if (msg.contains("BILLING", ignoreCase = true) ||
                    msg.contains("SMS", ignoreCase = true) ||
                    msg.contains("disabled", ignoreCase = true)
                ) {
                    onFailed("Enable Phone provider in Firebase Console → Authentication → Sign-in method (or use email).")
                } else {
                    onFailed(msg)
                }
            }

            override fun onCodeSent(verificationId: String, token: PhoneAuthProvider.ForceResendingToken) {
                onCodeSent(verificationId, phone)
            }
        }

        val options = PhoneAuthOptions.newBuilder(Firebase.auth)
            .setPhoneNumber(phone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
            .build()
        PhoneAuthProvider.verifyPhoneNumber(options)
    }

    suspend fun signInWithPhoneCredential(credential: PhoneAuthCredential): Result<FirebaseUserInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val res = Firebase.auth.signInWithCredential(credential).await()
                val user = res.user ?: throw IllegalStateException("Phone sign-in succeeded but user session was empty.")
                user.toInfo()
            }
        }

    suspend fun verifyPhoneOtp(verificationId: String, smsCode: String): Result<FirebaseUserInfo> =
        signInWithPhoneCredential(PhoneAuthProvider.getCredential(verificationId.trim(), smsCode.trim()))

    suspend fun sendPasswordReset(email: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                Firebase.auth.sendPasswordResetEmail(email.trim()).await()
                Unit
            }
        }

    fun signOut() {
        runCatching { Firebase.auth.signOut() }
    }

    // ==================== Cloud Firestore ====================

    suspend fun syncVault(localState: VaultState): Result<FirebaseSyncOutcome> =
        withContext(Dispatchers.IO) {
            runCatching {
                val user = Firebase.auth.currentUser
                    ?: throw IllegalStateException("Please sign in to sync your vault.")
                val uid = user.uid
                val nowIso = DateUtilsIst.nowIso()
                val docRef = db().collection(COLLECTION_VAULT_STATES).document(uid)

                val snap = docRef.get().await()
                val remoteState = if (snap.exists()) {
                    snap.getString("stateJson")?.let { raw ->
                        runCatching { json.decodeFromString<VaultState>(raw) }.getOrNull()
                    }
                } else null
                val remoteUpdated = remoteState?.lastUpdatedIso.orEmpty()
                val localUpdated = localState.lastUpdatedIso.orEmpty()

                val localHasData = localState.assets.isNotEmpty() || localState.analyzedProducts.isNotEmpty()
                val remoteHasData = remoteState != null &&
                    (remoteState.assets.isNotEmpty() || remoteState.analyzedProducts.isNotEmpty())

                val shouldPull = when {
                    remoteState == null -> false
                    !localHasData && remoteHasData -> true
                    localHasData && !remoteHasData -> false
                    remoteUpdated > localUpdated -> true
                    else -> false
                }

                if (shouldPull) {
                    return@runCatching FirebaseSyncOutcome(
                        mergedState = remoteState!!.copy(lastUpdatedIso = remoteUpdated.ifBlank { nowIso }),
                        directionLabel = "Pulled latest from cloud",
                        syncedAtIso = nowIso
                    )
                }

                val stamped = localState.copy(lastUpdatedIso = nowIso)
                val encoded = json.encodeToString(stamped)
                if (encoded.length > MAX_FIRESTORE_STATE_CHARS) {
                    throw IllegalStateException("Vault data exceeds Firestore document size limit.")
                }
                docRef.set(
                    mapOf(
                        "uid" to uid,
                        "stateJson" to encoded,
                        "updatedAt" to FieldValue.serverTimestamp(),
                        "schemaVersion" to SCHEMA_VERSION
                    )
                ).await()

                FirebaseSyncOutcome(
                    mergedState = stamped,
                    directionLabel = "Synced to cloud",
                    syncedAtIso = nowIso
                )
            }
        }

    suspend fun pushVaultState(state: VaultState): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uid = Firebase.auth.currentUser?.uid
                    ?: throw IllegalStateException("Not signed in.")
                val nowIso = DateUtilsIst.nowIso()
                val stamped = state.copy(lastUpdatedIso = nowIso)
                val encoded = json.encodeToString(stamped)
                if (encoded.length > MAX_FIRESTORE_STATE_CHARS) {
                    throw IllegalStateException("Vault data exceeds Firestore document size limit.")
                }
                db().collection(COLLECTION_VAULT_STATES).document(uid).set(
                    mapOf(
                        "uid" to uid,
                        "stateJson" to encoded,
                        "updatedAt" to FieldValue.serverTimestamp(),
                        "schemaVersion" to SCHEMA_VERSION
                    )
                ).await()
                nowIso
            }
        }

    // ==================== Cloud Storage ====================

    suspend fun uploadAttachment(
        userId: String,
        assetId: String,
        attachmentId: String,
        fileName: String,
        mimeType: String,
        file: File
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists()) throw IllegalStateException("Local file missing: ${file.name}")
            if (file.length() > MAX_UPLOAD_BYTES) {
                throw IllegalStateException("File exceeds 10 MB Cloud Storage limit.")
            }
            val safeMime = when {
                mimeType.equals("application/pdf", true) -> "application/pdf"
                mimeType.equals("image/webp", true) -> "image/webp"
                mimeType.equals("image/png", true) -> "image/png"
                mimeType.startsWith("image/", true) -> "image/jpeg"
                else -> "image/jpeg"
            }
            val objectPath = buildStorageObjectPath(userId, assetId, attachmentId, fileName)
            val meta = storageMetadata { contentType = safeMime }
            Firebase.storage.reference.child(objectPath)
                .putFile(Uri.fromFile(file), meta)
                .await()
            objectPath
        }
    }

    suspend fun downloadAttachment(
        storagePath: String,
        targetFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            targetFile.parentFile?.mkdirs()
            val tmp = File(targetFile.parentFile, "${targetFile.name}.dl")
            Firebase.storage.reference.child(storagePath)
                .getFile(tmp)
                .await()
            if (targetFile.exists()) targetFile.delete()
            tmp.renameTo(targetFile)
            targetFile
        }
    }

    suspend fun deleteAttachment(storagePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                try {
                    Firebase.storage.reference.child(storagePath).delete().await()
                } catch (e: StorageException) {
                    if (e.errorCode != StorageException.ERROR_OBJECT_NOT_FOUND) throw e
                }
                Unit
            }
        }

    private suspend fun collectAllStorageRefs(ref: StorageReference): List<StorageReference> {
        val result = ref.listAll().await()
        val nested = result.prefixes.flatMap { collectAllStorageRefs(it) }
        return result.items + nested
    }

    private fun extractPathsFromStateJson(raw: String?): Pair<List<String>, String?> {
        if (raw.isNullOrBlank()) return emptyList<String>() to null
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            val paths = obj["attachments"]?.jsonArray?.mapNotNull { el ->
                val item = el.jsonObject
                item["storagePath"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                    ?: item["storage_path"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            } ?: emptyList()
            val token = obj["profile"]?.jsonObject?.get("inbound_email_token")?.jsonPrimitive?.content
                ?.takeIf { it.isNotBlank() }
            paths to token
        }.getOrElse { emptyList<String>() to null }
    }

    /**
     * Safely deletes the user's cloud Storage files, both Android (`vault_states`) and Web
     * (`web_vault_states`) Firestore documents, and the Firebase Auth user.
     * Re-authenticates BEFORE deleting any data so deletion cannot half-finish.
     */
    suspend fun deleteAccountAndCloudData(password: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val user = Firebase.auth.currentUser
                    ?: throw IllegalStateException("Please sign in to delete your account.")
                val uid = user.uid

                // 1. Re-authenticate first before removing any files or records.
                if (!password.isNullOrEmpty() && !user.email.isNullOrBlank()) {
                    val cred = EmailAuthProvider.getCredential(user.email!!, password)
                    user.reauthenticate(cred).await()
                } else {
                    val lastSignIn = user.metadata?.lastSignInTimestamp ?: 0L
                    val isRecent = lastSignIn > 0L && (System.currentTimeMillis() - lastSignIn) <= REAUTH_WINDOW_MS
                    if (!isRecent) {
                        throw ReauthRequiredException(
                            "Enter your password to confirm account deletion before any data is removed."
                        )
                    }
                }

                // 2. Collect stored file paths from both Android and Web vault documents.
                val pathsToDelete = linkedSetOf<String>()
                var tokenToRelease: String? = null
                val firestore = db()
                for (col in listOf(COLLECTION_VAULT_STATES, COLLECTION_WEB_VAULT_STATES)) {
                    val snap = firestore.collection(col).document(uid).get().await()
                    if (snap.exists()) {
                        val (paths, token) = extractPathsFromStateJson(snap.getString("stateJson"))
                        pathsToDelete.addAll(paths)
                        if (tokenToRelease == null && token != null) {
                            tokenToRelease = token
                        }
                    }
                }

                // 3. List and delete all Storage objects under billsafe-vault/{uid}.
                val userRootPrefix = "$STORAGE_ROOT/$uid/"
                try {
                    val refs = collectAllStorageRefs(Firebase.storage.reference.child("$STORAGE_ROOT/$uid"))
                    refs.forEach { pathsToDelete.add(it.path.trimStart('/')) }
                } catch (e: StorageException) {
                    if (e.errorCode != StorageException.ERROR_OBJECT_NOT_FOUND &&
                        e.errorCode != StorageException.ERROR_BUCKET_NOT_FOUND
                    ) {
                        throw IllegalStateException(
                            "Could not verify stored bill files for deletion. No account data was deleted."
                        )
                    }
                }

                for (path in pathsToDelete) {
                    if (!path.startsWith(userRootPrefix)) continue
                    deleteAttachment(path).getOrThrow()
                }

                // 4. Release inbound token mapping (best-effort if rules not yet deployed) and delete both docs.
                if (!tokenToRelease.isNullOrBlank()) {
                    runCatching {
                        firestore.collection(COLLECTION_INBOUND_TOKENS).document(tokenToRelease).delete().await()
                    }
                }
                firestore.collection(COLLECTION_VAULT_STATES).document(uid).delete().await()
                firestore.collection(COLLECTION_WEB_VAULT_STATES).document(uid).delete().await()

                // 5. Delete Firebase Auth account.
                user.delete().await()
                Unit
            }
        }
}
