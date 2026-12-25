package `in`.billsafe.app.data

import `in`.billsafe.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Zero-dependency HTTPS client for Supabase Storage & Edge Functions using Firebase Third-Party Auth.
 * Uses ONLY the publishable key + user's verified Firebase ID token (zero secret keys in app).
 */
object SupabaseStorageClient {
    const val BUCKET = "billsafe-vault"
    const val MAX_UPLOAD_BYTES = 10L * 1024L * 1024L // 10 MiB
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    private val json = Json { ignoreUnknownKeys = true }

    private fun baseUrl(): String = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
    private fun pubKey(): String = BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim()

    private fun encodePath(storagePath: String): String =
        storagePath.trim().trimStart('/').split("/").joinToString("/") { seg ->
            URLEncoder.encode(seg, Charsets.UTF_8.name()).replace("+", "%20")
        }

    private fun openConn(url: String, method: String, idToken: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.setRequestProperty("apikey", pubKey())
        conn.setRequestProperty("Authorization", "Bearer $idToken")
        return conn
    }

    private fun readErrorMessage(conn: HttpURLConnection, fallback: String): String {
        val raw = runCatching {
            (conn.errorStream ?: conn.inputStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull().orEmpty()
        if (raw.isBlank()) return fallback
        return runCatching {
            val obj = json.parseToJsonElement(raw).jsonObject
            obj["error"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: obj["message"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: fallback
        }.getOrDefault(fallback)
    }

    /** Calls the `set-auth-role` Edge Function to assign `role: 'authenticated'` on Firebase Auth. */
    suspend fun ensureAuthenticatedRole(idToken: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = openConn("${baseUrl()}/functions/v1/set-auth-role", "POST", idToken)
                try {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
                    conn.responseCode in 200..299
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun uploadAttachment(
        idToken: String,
        storagePath: String,
        mimeType: String,
        file: File
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists()) throw IllegalStateException("Local file missing: ${file.name}")
            if (file.length() > MAX_UPLOAD_BYTES) {
                throw IllegalStateException("File exceeds 10 MB Supabase Storage limit.")
            }
            val safeMime = when {
                mimeType.equals("application/pdf", true) -> "application/pdf"
                mimeType.equals("image/webp", true) -> "image/webp"
                mimeType.equals("image/png", true) -> "image/png"
                mimeType.startsWith("image/", true) -> "image/jpeg"
                else -> "image/jpeg"
            }
            val url = "${baseUrl()}/storage/v1/object/$BUCKET/${encodePath(storagePath)}"
            val conn = openConn(url, "POST", idToken)
            try {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", safeMime)
                conn.setRequestProperty("x-upsert", "true")
                conn.setFixedLengthStreamingMode(file.length())
                file.inputStream().use { input ->
                    conn.outputStream.use { output -> input.copyTo(output) }
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException(readErrorMessage(conn, "Upload failed (HTTP $code)."))
                }
                storagePath
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadAttachment(
        idToken: String,
        storagePath: String,
        targetFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${baseUrl()}/storage/v1/object/authenticated/$BUCKET/${encodePath(storagePath)}"
            val conn = openConn(url, "GET", idToken)
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException(readErrorMessage(conn, "Download failed (HTTP $code)."))
                }
                targetFile.parentFile?.mkdirs()
                val tmp = File(targetFile.parentFile, "${targetFile.name}.dl")
                conn.inputStream.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                if (targetFile.exists()) targetFile.delete()
                tmp.renameTo(targetFile)
                targetFile
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun deleteAttachment(idToken: String, storagePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${baseUrl()}/storage/v1/object/$BUCKET/${encodePath(storagePath)}"
                val conn = openConn(url, "DELETE", idToken)
                try {
                    val code = conn.responseCode
                    if (code !in 200..299 && code != 404) {
                        throw IllegalStateException(readErrorMessage(conn, "Delete failed (HTTP $code)."))
                    }
                    Unit
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun cleanupAllUserFiles(idToken: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = openConn("${baseUrl()}/functions/v1/storage-cleanup", "POST", idToken)
                try {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    if (code !in 200..299 && code != 404 && code != 503) {
                        throw IllegalStateException(readErrorMessage(conn, "Storage cleanup failed (HTTP $code)."))
                    }
                    Unit
                } finally {
                    conn.disconnect()
                }
            }
        }
}
