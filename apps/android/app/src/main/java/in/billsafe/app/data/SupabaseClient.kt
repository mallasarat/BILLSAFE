package `in`.billsafe.app.data

import `in`.billsafe.app.BuildConfig
import `in`.billsafe.app.core.ReceiptDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class SupabaseSession(
    val userId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMs: Long,
    val lastSignInMs: Long = System.currentTimeMillis()
)

class ReauthRequiredException(message: String) : IllegalStateException(message)

/**
 * Zero-dependency HTTPS client for Supabase Auth, PostgREST, Storage, and Edge Functions.
 * Uses ONLY the public publishable key (`SUPABASE_PUBLISHABLE_KEY`) and the user's JWT.
 * Never embeds a service role or secret key in the Android app.
 */
object SupabaseClient {
    const val BUCKET = "billsafe-vault"
    const val MAX_UPLOAD_BYTES = 10L * 1024L * 1024L // 10 MiB (enforced server-side too)
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val REAUTH_WINDOW_MS = 5L * 60L * 1000L

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var activeSession: SupabaseSession? = null

    fun setActiveSession(session: SupabaseSession?) {
        activeSession = session
    }

    fun currentSession(): SupabaseSession? = activeSession

    fun baseUrl(): String = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
    fun pubKey(): String = BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim()

    /** Produces a safe URL-friendly filename while preserving its extension. */
    fun sanitizeStorageFileName(fileName: String): String {
        val trimmed = fileName.trim().ifBlank { "bill.bin" }
        val dotIdx = trimmed.lastIndexOf('.')
        val baseRaw = if (dotIdx > 0) trimmed.substring(0, dotIdx) else trimmed
        val extRaw = if (dotIdx > 0 && dotIdx < trimmed.lastIndex) {
            "." + trimmed.substring(dotIdx + 1).lowercase().replace(Regex("[^a-z0-9]"), "").take(8)
        } else ""
        val cleanBase = baseRaw
            .lowercase()
            .replace(Regex("[^a-z0-9_-]+"), "-")
            .trim('-', '_')
            .ifBlank { "bill" }
            .take(48)
        return "$cleanBase$extRaw"
    }

    /** Matches Supabase Storage RLS: `{auth.uid()}/{assetId}/{attId}-{safeFileName}`. */
    fun buildStorageObjectPath(
        userId: String,
        assetId: String,
        attachmentId: String,
        fileName: String
    ): String = "${userId.trim()}/${assetId.trim()}/${attachmentId.trim()}-${sanitizeStorageFileName(fileName)}"

    private fun encodePath(storagePath: String): String =
        storagePath.trim().trimStart('/').split("/").joinToString("/") { seg ->
            URLEncoder.encode(seg, Charsets.UTF_8.name()).replace("+", "%20")
        }

    private fun openConn(url: String, method: String, bearerToken: String? = null): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.setRequestProperty("apikey", pubKey())
        if (!bearerToken.isNullOrBlank()) {
            conn.setRequestProperty("Authorization", "Bearer $bearerToken")
        }
        return conn
    }

    private fun readBody(conn: HttpURLConnection): String = runCatching {
        (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
    }.getOrNull().orEmpty()

    private fun extractError(raw: String, fallback: String): String {
        if (raw.isBlank()) return fallback
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            obj["error_description"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: obj["msg"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: obj["error"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: obj["message"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: fallback
        }.getOrDefault(fallback)
    }

    private fun parseSessionResponse(raw: String, fallbackEmail: String, lastSignInMs: Long): SupabaseSession {
        val obj = json.parseToJsonElement(raw).jsonObject
        val accessToken = obj["access_token"]?.jsonPrimitive?.content.orEmpty()
        val refreshToken = obj["refresh_token"]?.jsonPrimitive?.content.orEmpty()
        val expiresInSec = obj["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
        val userObj = obj["user"]?.jsonObject
        val userId = userObj?.get("id")?.jsonPrimitive?.content.orEmpty()
        val email = userObj?.get("email")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: fallbackEmail
        if (accessToken.isBlank() || userId.isBlank()) {
            throw IllegalStateException("Please verify your email address before signing in.")
        }
        return SupabaseSession(
            userId = userId,
            email = email,
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtMs = System.currentTimeMillis() + (expiresInSec * 1000L),
            lastSignInMs = lastSignInMs
        )
    }

    // ==================== Supabase Auth ====================

    suspend fun signUpWithEmail(email: String, password: String): Result<SupabaseSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("email", email.trim())
                    put("password", password)
                }.toString()
                val conn = openConn("${baseUrl()}/auth/v1/signup", "POST")
                try {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    val raw = readBody(conn)
                    if (conn.responseCode !in 200..299) {
                        throw IllegalStateException(extractError(raw, "Sign up failed (HTTP ${conn.responseCode})."))
                    }
                    val session = parseSessionResponse(raw, email.trim(), System.currentTimeMillis())
                    activeSession = session
                    session
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun signInWithEmail(email: String, password: String): Result<SupabaseSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("email", email.trim())
                    put("password", password)
                }.toString()
                val conn = openConn("${baseUrl()}/auth/v1/token?grant_type=password", "POST")
                try {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    val raw = readBody(conn)
                    if (conn.responseCode !in 200..299) {
                        throw IllegalStateException(extractError(raw, "Sign in failed (HTTP ${conn.responseCode})."))
                    }
                    val session = parseSessionResponse(raw, email.trim(), System.currentTimeMillis())
                    activeSession = session
                    session
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun refreshSession(session: SupabaseSession, onRefreshed: (SupabaseSession) -> Unit = {}): Result<SupabaseSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (session.refreshToken.isBlank()) {
                    throw IllegalStateException("Session expired. Please sign in again.")
                }
                val payload = buildJsonObject {
                    put("refresh_token", session.refreshToken)
                }.toString()
                val conn = openConn("${baseUrl()}/auth/v1/token?grant_type=refresh_token", "POST")
                try {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    val raw = readBody(conn)
                    if (conn.responseCode !in 200..299) {
                        throw IllegalStateException(extractError(raw, "Session refresh failed. Please sign in again."))
                    }
                    val updated = parseSessionResponse(raw, session.email, session.lastSignInMs)
                    activeSession = updated
                    onRefreshed(updated)
                    updated
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun requireValidAccessToken(onRefreshed: (SupabaseSession) -> Unit = {}): String {
        val current = activeSession ?: throw IllegalStateException("Please sign in first.")
        if (System.currentTimeMillis() + 60_000L < current.expiresAtMs) {
            return current.accessToken
        }
        return refreshSession(current, onRefreshed).getOrThrow().accessToken
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject { put("email", email.trim()) }.toString()
                val conn = openConn("${baseUrl()}/auth/v1/recover", "POST")
                try {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    val raw = readBody(conn)
                    if (conn.responseCode !in 200..299) {
                        throw IllegalStateException(extractError(raw, "Could not send password reset email."))
                    }
                    Unit
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun signOutRemote() = withContext(Dispatchers.IO) {
        val token = activeSession?.accessToken
        activeSession = null
        if (!token.isNullOrBlank()) {
            runCatching {
                val conn = openConn("${baseUrl()}/auth/v1/logout", "POST", token)
                try {
                    conn.responseCode
                } finally {
                    conn.disconnect()
                }
            }
        }
    }

    // ==================== PostgREST Helpers ====================

    suspend fun restSelect(table: String, query: String, accessToken: String): Result<JsonArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = openConn("${baseUrl()}/rest/v1/$table?$query", "GET", accessToken)
                try {
                    val raw = readBody(conn)
                    if (conn.responseCode !in 200..299) {
                        throw IllegalStateException(extractError(raw, "Database read failed (HTTP ${conn.responseCode})."))
                    }
                    json.parseToJsonElement(raw) as? JsonArray ?: JsonArray(emptyList())
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun restUpsert(
        table: String,
        rows: List<JsonObject>,
        onConflict: String,
        accessToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (rows.isEmpty()) return@runCatching Unit
            val payload = JsonArray(rows).toString()
            val conn = openConn(
                "${baseUrl()}/rest/v1/$table?on_conflict=$onConflict",
                "POST",
                accessToken
            )
            try {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal")
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val raw = readBody(conn)
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException(extractError(raw, "Database write failed (HTTP ${conn.responseCode})."))
                }
                Unit
            } finally {
                conn.disconnect()
            }
        }
    }

    // ==================== Supabase Storage ====================

    suspend fun uploadAttachment(
        userId: String,
        assetId: String,
        attachmentId: String,
        fileName: String,
        mimeType: String,
        file: File,
        expectedDigest: String? = null,
        onRefreshed: (SupabaseSession) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists()) throw IllegalStateException("Local file missing: ${file.name}")
            if (expectedDigest != null && !ReceiptDigest.matches(file, expectedDigest)) {
                throw IllegalStateException("The saved receipt no longer matches its original bytes.")
            }
            if (file.length() > MAX_UPLOAD_BYTES) {
                throw IllegalStateException("File exceeds 10 MB Supabase Storage limit.")
            }
            val token = requireValidAccessToken(onRefreshed)
            val storagePath = buildStorageObjectPath(userId, assetId, attachmentId, fileName)
            val safeMime = when {
                mimeType.equals("application/pdf", true) -> "application/pdf"
                mimeType.equals("image/webp", true) -> "image/webp"
                mimeType.equals("image/png", true) -> "image/png"
                mimeType.equals("image/jpeg", true) -> "image/jpeg"
                else -> throw IllegalStateException("This file type is stored locally but is unsupported by cloud backup.")
            }
            val url = "${baseUrl()}/storage/v1/object/$BUCKET/${encodePath(storagePath)}"
            val conn = openConn(url, "POST", token)
            try {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", safeMime)
                conn.setRequestProperty("x-upsert", "true")
                conn.setFixedLengthStreamingMode(file.length())
                file.inputStream().use { input ->
                    conn.outputStream.use { output -> input.copyTo(output) }
                }
                val raw = readBody(conn)
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException(extractError(raw, "Upload failed (HTTP ${conn.responseCode})."))
                }
                storagePath
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadAttachment(
        storagePath: String,
        targetFile: File,
        expectedDigest: String? = null,
        onRefreshed: (SupabaseSession) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireValidAccessToken(onRefreshed)
            val url = "${baseUrl()}/storage/v1/object/authenticated/$BUCKET/${encodePath(storagePath)}"
            val conn = openConn(url, "GET", token)
            val tmp = File(targetFile.parentFile, "${targetFile.name}.dl")
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    val raw = readBody(conn)
                    throw IllegalStateException(extractError(raw, "Download failed (HTTP $code)."))
                }
                targetFile.parentFile?.mkdirs()
                conn.inputStream.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                if (expectedDigest != null && !ReceiptDigest.matches(tmp, expectedDigest)) {
                    throw IllegalStateException("Downloaded receipt does not match the saved file.")
                }
                Files.move(tmp.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                targetFile
            } finally {
                tmp.delete()
                conn.disconnect()
            }
        }
    }

    suspend fun deleteAttachment(
        storagePath: String,
        onRefreshed: (SupabaseSession) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireValidAccessToken(onRefreshed)
            val url = "${baseUrl()}/storage/v1/object/$BUCKET/${encodePath(storagePath)}"
            val conn = openConn(url, "DELETE", token)
            try {
                val code = conn.responseCode
                if (code !in 200..299 && code != 404) {
                    val raw = readBody(conn)
                    throw IllegalStateException(extractError(raw, "Delete failed (HTTP $code)."))
                }
                Unit
            } finally {
                conn.disconnect()
            }
        }
    }

    // ==================== Full Server-Side Account Deletion ====================

    /**
     * Re-authenticates first when needed, then calls `delete-account` Edge Function to remove
     * all Storage files, all Postgres rows (ON DELETE CASCADE), and the `auth.users` account.
     */
    suspend fun deleteAccountAndCloudData(
        password: String?,
        onRefreshed: (SupabaseSession) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val current = activeSession ?: throw IllegalStateException("Please sign in first.")
            val token: String = if (!password.isNullOrEmpty() && current.email.isNotBlank()) {
                val fresh = signInWithEmail(current.email, password).getOrThrow()
                onRefreshed(fresh)
                fresh.accessToken
            } else {
                val recent = System.currentTimeMillis() - current.lastSignInMs <= REAUTH_WINDOW_MS
                if (!recent) {
                    throw ReauthRequiredException(
                        "Enter your password to confirm account deletion before any data is removed."
                    )
                }
                requireValidAccessToken(onRefreshed)
            }

            val conn = openConn("${baseUrl()}/functions/v1/delete-account", "POST", token)
            try {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
                val raw = readBody(conn)
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException(extractError(raw, "Account deletion failed (HTTP ${conn.responseCode})."))
                }
                activeSession = null
                Unit
            } finally {
                conn.disconnect()
            }
        }
    }
}
