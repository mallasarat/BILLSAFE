package `in`.billsafe.app.data

import android.content.Context
import android.util.Log
import com.amplifyframework.AmplifyException
import com.amplifyframework.api.aws.AWSApiPlugin
import com.amplifyframework.api.graphql.SimpleGraphQLRequest
import com.amplifyframework.api.aws.GsonVariablesSerializer
import com.amplifyframework.auth.AuthException
import com.amplifyframework.auth.AuthUserAttributeKey
import com.amplifyframework.auth.cognito.AWSCognitoAuthPlugin
import com.amplifyframework.auth.cognito.AWSCognitoAuthSession
import com.amplifyframework.auth.options.AuthSignUpOptions
import com.amplifyframework.auth.result.step.AuthResetPasswordStep
import com.amplifyframework.auth.result.step.AuthSignInStep
import com.amplifyframework.auth.result.step.AuthSignUpStep
import com.amplifyframework.core.configuration.AmplifyOutputs
import com.amplifyframework.kotlin.core.Amplify
import com.amplifyframework.storage.StorageException
import com.amplifyframework.storage.StoragePath
import com.amplifyframework.storage.options.StoragePagedListOptions
import com.amplifyframework.storage.s3.AWSS3StoragePlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class CloudUserInfo(
    val uid: String,
    val identifier: String,
    val email: String? = null,
    val identityId: String? = null
)

sealed class AuthSignUpOutcome {
    data class SignedIn(val user: CloudUserInfo) : AuthSignUpOutcome()
    data class NeedsConfirmation(val email: String, val destination: String? = null) : AuthSignUpOutcome()
}

/**
 * AWS Amplify Gen 2 client (Free-Tier optimized) for BillSafe Android:
 * - Auth: Amazon Cognito email/password only (10,000 MAU/mo indefinite free tier; zero SMS costs).
 * - Data: AWS AppSync GraphQL + DynamoDB on-demand (strict owner-only; no WebSocket subscriptions).
 * - Storage: Amazon S3 private per-user prefix `private/{entity_id}/{assetId}/{attId}-{fileName}`.
 *
 * Gracefully stays in local-only mode if `res/raw/amplify_outputs.json` has not been generated yet.
 */
object AmplifySyncClient {
    private const val TAG = "BillSafeAmplify"
    const val STORAGE_ROOT = "private"
    const val MAX_UPLOAD_BYTES = 10L * 1024L * 1024L // 10 MiB

    private val ALLOWED_MIME_TYPES = setOf(
        "application/pdf",
        "image/jpeg",
        "image/png",
        "image/webp"
    )

    @Volatile
    private var initialized = false

    @Volatile
    private var configured = false

    @Volatile
    private var cachedUser: CloudUserInfo? = null

    fun isConfigured(): Boolean = configured

    fun initialize(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
            val resId = context.resources.getIdentifier("amplify_outputs", "raw", context.packageName)
            if (resId == 0) {
                configured = false
                Log.i(TAG, "amplify_outputs.json not found in res/raw; running in local-only mode.")
                return
            }
            try {
                Amplify.addPlugin(AWSCognitoAuthPlugin())
                Amplify.addPlugin(AWSApiPlugin())
                Amplify.addPlugin(AWSS3StoragePlugin())
                Amplify.configure(AmplifyOutputs(resId), context.applicationContext)
                configured = true
                Log.i(TAG, "AWS Amplify Gen 2 initialized.")
            } catch (e: AmplifyException) {
                configured = false
                Log.w(TAG, "Amplify initialization failed; continuing in local-only mode.", e)
            }
        }
    }

    fun isPhoneIdentifier(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.contains("@")) return false
        val digits = trimmed.filter { it.isDigit() }
        return digits.length in 10..15 && trimmed.all { it.isDigit() || it in "+- ()" }
    }

    fun sanitizeStorageFileName(fileName: String): String {
        val trimmed = fileName.trim().lowercase(Locale.ROOT)
        val ext = trimmed.substringAfterLast('.', "").filter { it.isLetterOrDigit() }.take(8)
        val baseRaw = if (ext.isNotEmpty() && trimmed.contains('.')) {
            trimmed.substringBeforeLast('.')
        } else {
            trimmed
        }
        val base = baseRaw
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(48)
            .ifBlank { "bill" }
        return if (ext.isNotEmpty()) "$base.$ext" else base
    }

    fun buildStorageObjectPath(
        identityId: String,
        assetId: String,
        attachmentId: String,
        fileName: String
    ): String {
        val safeName = sanitizeStorageFileName(fileName)
        return "$STORAGE_ROOT/$identityId/$assetId/$attachmentId-$safeName"
    }

    fun isAllowedMimeType(mimeType: String): Boolean =
        mimeType.trim().lowercase(Locale.ROOT) in ALLOWED_MIME_TYPES

    private fun requireConfigured(): Result<Unit> =
        if (configured) Result.success(Unit)
        else Result.failure(
            IllegalStateException(
                "AWS Amplify backend is not configured yet. Deploy amplify/ and add amplify_outputs.json to res/raw/."
            )
        )

    // ==================== Cognito Email/Password Auth ====================

    fun currentUser(): CloudUserInfo? = cachedUser

    suspend fun refreshCurrentUser(): CloudUserInfo? = withContext(Dispatchers.IO) {
        if (!configured) return@withContext null
        runCatching {
            val authUser = Amplify.Auth.getCurrentUser()
            val session = Amplify.Auth.fetchAuthSession() as? AWSCognitoAuthSession
            val identityId = session?.identityIdResult?.value
            val attrs = runCatching { Amplify.Auth.fetchUserAttributes() }.getOrNull().orEmpty()
            val email = attrs.firstOrNull { it.key == AuthUserAttributeKey.email() }?.value
                ?: authUser.username.takeIf { it.contains("@") }
            val info = CloudUserInfo(
                uid = authUser.userId,
                identifier = email ?: authUser.username,
                email = email,
                identityId = identityId
            )
            cachedUser = info
            info
        }.onFailure {
            cachedUser = null
        }.getOrNull()
    }

    suspend fun signUpWithEmail(email: String, password: String): Result<AuthSignUpOutcome> =
        withContext(Dispatchers.IO) {
            requireConfigured().onFailure { return@withContext Result.failure(it) }
            val cleanEmail = email.trim().lowercase(Locale.ROOT)
            runCatching {
                val options = AuthSignUpOptions.builder()
                    .userAttribute(AuthUserAttributeKey.email(), cleanEmail)
                    .build()
                val res = Amplify.Auth.signUp(cleanEmail, password, options)
                when (res.nextStep.signUpStep) {
                    AuthSignUpStep.CONFIRM_SIGN_UP_STEP -> {
                        val dest = res.nextStep.codeDeliveryDetails?.destination
                        AuthSignUpOutcome.NeedsConfirmation(cleanEmail, dest)
                    }
                    AuthSignUpStep.DONE -> {
                        val user = signInWithEmail(cleanEmail, password).getOrThrow()
                        AuthSignUpOutcome.SignedIn(user)
                    }
                    else -> AuthSignUpOutcome.NeedsConfirmation(cleanEmail)
                }
            }
        }

    suspend fun confirmSignUp(
        email: String,
        code: String,
        password: String?
    ): Result<CloudUserInfo?> = withContext(Dispatchers.IO) {
        requireConfigured().onFailure { return@withContext Result.failure(it) }
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        runCatching {
            val res = Amplify.Auth.confirmSignUp(cleanEmail, code.trim())
            if (!res.isSignUpComplete) {
                throw IllegalStateException("Verification incomplete. Check the code and try again.")
            }
            if (!password.isNullOrBlank()) {
                signInWithEmail(cleanEmail, password).getOrThrow()
            } else {
                null
            }
        }
    }

    suspend fun resendSignUpCode(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        requireConfigured().onFailure { return@withContext Result.failure(it) }
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        runCatching {
            Amplify.Auth.resendSignUpCode(cleanEmail)
            Unit
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<CloudUserInfo> =
        withContext(Dispatchers.IO) {
            requireConfigured().onFailure { return@withContext Result.failure(it) }
            val cleanEmail = email.trim().lowercase(Locale.ROOT)
            runCatching {
                val res = Amplify.Auth.signIn(cleanEmail, password)
                if (!res.isSignedIn) {
                    when (res.nextStep.signInStep) {
                        AuthSignInStep.CONFIRM_SIGN_UP ->
                            throw IllegalStateException("Please verify your email first with the code sent to $cleanEmail.")
                        AuthSignInStep.RESET_PASSWORD ->
                            throw IllegalStateException("Password reset required. Tap FORGOT PASSWORD? to continue.")
                        else ->
                            throw IllegalStateException("Sign-in requires an additional step (${res.nextStep.signInStep}).")
                    }
                }
                refreshCurrentUser()
                    ?: throw IllegalStateException("Signed in, but could not load account profile.")
            }
        }

    suspend fun requestPasswordReset(email: String): Result<String?> = withContext(Dispatchers.IO) {
        requireConfigured().onFailure { return@withContext Result.failure(it) }
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        runCatching {
            val res = Amplify.Auth.resetPassword(cleanEmail)
            when (res.nextStep.resetPasswordStep) {
                AuthResetPasswordStep.CONFIRM_RESET_PASSWORD_WITH_CODE ->
                    res.nextStep.codeDeliveryDetails?.destination ?: cleanEmail
                AuthResetPasswordStep.DONE -> cleanEmail
            }
        }
    }

    suspend fun confirmPasswordReset(
        email: String,
        code: String,
        newPassword: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        requireConfigured().onFailure { return@withContext Result.failure(it) }
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        runCatching {
            Amplify.Auth.confirmResetPassword(cleanEmail, newPassword, code.trim())
            Unit
        }
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        cachedUser = null
        if (!configured) return@withContext
        runCatching { Amplify.Auth.signOut() }
    }

    // ==================== Private Per-User S3 Storage ====================

    suspend fun uploadAttachment(
        assetId: String,
        attachmentId: String,
        fileName: String,
        mimeType: String,
        file: File
    ): Result<String> = withContext(Dispatchers.IO) {
        requireConfigured().onFailure { return@withContext Result.failure(it) }
        if (!file.exists() || !file.isFile) {
            return@withContext Result.failure(IllegalArgumentException("Attachment file does not exist."))
        }
        if (file.length() > MAX_UPLOAD_BYTES) {
            return@withContext Result.failure(IllegalArgumentException("File exceeds 10 MB upload limit."))
        }
        if (!isAllowedMimeType(mimeType)) {
            return@withContext Result.failure(IllegalArgumentException("Only PDF, JPEG, PNG, and WebP bills are supported."))
        }
        runCatching {
            val user = refreshCurrentUser()
                ?: throw IllegalStateException("Please sign in to upload attachments.")
            val identityId = user.identityId?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Missing Cognito identity ID for private S3 upload.")
            val objectPath = buildStorageObjectPath(identityId, assetId, attachmentId, fileName)
            val upload = Amplify.Storage.uploadFile(StoragePath.fromString(objectPath), file)
            upload.result().path
        }
    }

    suspend fun downloadAttachment(
        storagePath: String,
        targetFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        requireConfigured().onFailure { return@withContext Result.failure(it) }
        runCatching {
            targetFile.parentFile?.mkdirs()
            val download = Amplify.Storage.downloadFile(StoragePath.fromString(storagePath), targetFile)
            download.result().file
        }
    }

    suspend fun deleteAttachment(storagePath: String): Result<Unit> = withContext(Dispatchers.IO) {
        requireConfigured().onFailure { return@withContext Result.failure(it) }
        runCatching {
            Amplify.Storage.remove(StoragePath.fromString(storagePath))
            Unit
        }
    }

    // ==================== Account & Cloud Data Deletion ====================

    suspend fun deleteAccountAndCloudData(password: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            requireConfigured().onFailure { return@withContext Result.failure(it) }
            val user = refreshCurrentUser()
                ?: return@withContext Result.failure(IllegalStateException("Please sign in before deleting your account."))

            // If user supplied a password, verify credentials before destructive deletion.
            if (!password.isNullOrBlank() && !user.email.isNullOrBlank()) {
                val verify = runCatching { Amplify.Auth.signIn(user.email, password) }
                val verifyErr = verify.exceptionOrNull()
                if (verifyErr != null && verifyErr is AuthException) {
                    val msg = verifyErr.message.orEmpty()
                    if (!msg.contains("already signed in", ignoreCase = true)) {
                        return@withContext Result.failure(
                            IllegalStateException("Incorrect password. Account deletion cancelled.")
                        )
                    }
                }
            }

            runCatching {
                // Prefer server-side atomic Lambda deletion (DynamoDB + S3 + inboundToken + Cognito user).
                val mutationDoc = """
                    mutation DeleteAccountData(${'$'}identityId: String) {
                        deleteAccountData(identityId: ${'$'}identityId) {
                            deletedRecords
                            deletedFiles
                            deletedUser
                        }
                    }
                """.trimIndent()
                val req = SimpleGraphQLRequest<String>(
                    mutationDoc,
                    mapOf("identityId" to user.identityId),
                    String::class.java,
                    GsonVariablesSerializer()
                )
                val res = Amplify.API.mutate(req)
                if (res.hasErrors()) {
                    throw IllegalStateException(res.errors.joinToString("; ") { it.message })
                }
                cachedUser = null
                runCatching { Amplify.Auth.signOut() }
            }.recoverCatching { err ->
                Log.w(TAG, "Server deleteAccountData failed, falling back to client cleanup", err)
                // Clean up S3 private prefix on best effort, then delete Cognito user.
                if (!user.identityId.isNullOrBlank()) {
                    runCatching {
                        val prefix = "$STORAGE_ROOT/${user.identityId}/"
                        var nextToken: String? = null
                        do {
                            val options = StoragePagedListOptions.builder()
                                .setPageSize(1000)
                                .setNextToken(nextToken)
                                .build()
                            val listed = Amplify.Storage.list(StoragePath.fromString(prefix), options)
                            listed.items.forEach { item ->
                                runCatching { Amplify.Storage.remove(StoragePath.fromString(item.path)) }
                            }
                            nextToken = listed.nextToken
                        } while (!nextToken.isNullOrBlank())
                    }
                }
                Amplify.Auth.deleteUser()
                cachedUser = null
            }.map { Unit }
        }
}
