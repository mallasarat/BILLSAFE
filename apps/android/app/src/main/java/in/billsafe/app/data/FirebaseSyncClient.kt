package `in`.billsafe.app.data

import android.app.Activity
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

data class FirebaseUserInfo(
    val uid: String,
    val identifier: String
)

class ReauthRequiredException(message: String) : IllegalStateException(message)

/**
 * Identity & Cloudflare delegation layer for BillSafe Android.
 *
 * - **Auth (Firebase Auth only):** Email/Password sign-up & sign-in, Phone SMS OTP, password reset
 * - **Database & Storage (Cloudflare D1 + R2):** delegated via [CloudflareSyncClient] using verified Firebase ID tokens
 */
object FirebaseSyncClient {
    const val STORAGE_ROOT = "billsafe-vault"
    const val MAX_UPLOAD_BYTES = CloudflareSyncClient.MAX_UPLOAD_BYTES
    private const val REAUTH_WINDOW_MS = 5L * 60L * 1000L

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

    /** Canonical R2 object path: billsafe-vault/{uid}/{assetId}/{attId}-{fileName}. */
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

    suspend fun getIdToken(forceRefresh: Boolean = false): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                Firebase.auth.currentUser?.getIdToken(forceRefresh)?.await()?.token
            }.getOrNull()
        }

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

    // ==================== Cloudflare R2 File Operations ====================

    suspend fun uploadAttachment(
        userId: String,
        assetId: String,
        attachmentId: String,
        fileName: String,
        mimeType: String,
        file: File
    ): Result<String> = withContext(Dispatchers.IO) {
        val token = getIdToken(false)
            ?: return@withContext Result.failure(IllegalStateException("Please sign in to upload files."))
        CloudflareSyncClient.uploadAttachment(
            idToken = token,
            assetId = assetId,
            attachmentId = attachmentId,
            fileName = fileName,
            mimeType = mimeType,
            file = file
        )
    }

    suspend fun downloadAttachment(
        storagePath: String,
        targetFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        val token = getIdToken(false)
            ?: return@withContext Result.failure(IllegalStateException("Please sign in to download files."))
        CloudflareSyncClient.downloadAttachment(token, storagePath, targetFile)
    }

    suspend fun deleteAttachment(storagePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val token = getIdToken(false)
                ?: return@withContext Result.failure(IllegalStateException("Please sign in to delete files."))
            CloudflareSyncClient.deleteAttachment(token, storagePath)
        }

    // ==================== Account Deletion (Cloudflare D1 + R2 -> Firebase Auth) ====================

    suspend fun deleteAccountAndCloudData(password: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val user = Firebase.auth.currentUser
                    ?: throw IllegalStateException("Please sign in to delete your account.")

                // 1. Re-authenticate first before removing any Cloudflare data or the Auth account.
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

                // 2. Refresh ID token so server sees recent auth_time, then wipe D1 + R2 data.
                val freshToken = user.getIdToken(true).await()?.token
                    ?: throw IllegalStateException("Could not verify session for deletion.")
                CloudflareSyncClient.deleteAccountData(freshToken).getOrThrow()

                // 3. Delete Firebase Auth account.
                user.delete().await()
                Unit
            }
        }
}
