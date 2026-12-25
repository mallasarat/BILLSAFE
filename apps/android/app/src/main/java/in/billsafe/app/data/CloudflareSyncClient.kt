package `in`.billsafe.app.data

import `in`.billsafe.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class CloudflareMutation(
    val subcollection: String,
    val id: String,
    val payload: Map<String, Any?>
)

data class CloudflareVaultPayload(
    val profile: Map<String, Any?>,
    val assets: Map<String, Map<String, Any?>>,
    val attachments: Map<String, Map<String, Any?>>,
    val lifecycles: Map<String, Map<String, Any?>>,
    val claims: Map<String, Map<String, Any?>>,
    val analyzedProducts: Map<String, Map<String, Any?>>
)

class CloudflareApiException(
    val statusCode: Int,
    val errorCode: String,
    message: String
) : IllegalStateException(message)

/**
 * Lightweight zero-dependency HTTPS client for BillSafe's Cloudflare Workers API (D1 + R2).
 * Authenticates every request with a verified Firebase Auth ID token (`Authorization: Bearer`).
 */
object CloudflareSyncClient {
    const val MAX_UPLOAD_BYTES = 10L * 1024L * 1024L // 10 MiB
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    private val json = Json { ignoreUnknownKeys = true }

    private fun baseUrl(): String =
        BuildConfig.CLOUDFLARE_API_BASE_URL.trim().trimEnd('/')

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private fun openConnection(url: String, method: String, idToken: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.setRequestProperty("Authorization", "Bearer $idToken")
        return conn
    }

    private fun readError(conn: HttpURLConnection): CloudflareApiException {
        val status = runCatching { conn.responseCode }.getOrDefault(0)
        val raw = runCatching {
            (conn.errorStream ?: conn.inputStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull().orEmpty()
        var message = "Cloudflare request failed (HTTP $status)."
        var code = ""
        if (raw.isNotBlank()) {
            runCatching {
                val obj = json.parseToJsonElement(raw).jsonObject
                obj["error"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }?.let { message = it }
                obj["code"]?.jsonPrimitive?.content?.let { code = it }
            }
        }
        return CloudflareApiException(status, code, message)
    }

    private fun toJsonElement(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is JsonElement -> value
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        is List<*> -> JsonArray(value.map { toJsonElement(it) })
        is Map<*, *> -> JsonObject(
            value.entries
                .filter { it.key is String }
                .associate { (k, v) -> (k as String) to toJsonElement(v) }
        )
        else -> JsonPrimitive(value.toString())
    }

    private fun fromJsonElement(el: JsonElement): Any? = when (el) {
        JsonNull -> null
        is JsonPrimitive -> when {
            el.isString -> el.content
            el.booleanOrNull != null -> el.booleanOrNull
            el.longOrNull != null -> el.longOrNull
            el.doubleOrNull != null -> el.doubleOrNull
            else -> el.content
        }
        is JsonArray -> el.map { fromJsonElement(it) }
        is JsonObject -> el.entries.associate { (k, v) -> k to fromJsonElement(v) }
    }

    private fun jsonArrayToMapById(el: JsonElement?): Map<String, Map<String, Any?>> {
        val arr = el as? JsonArray ?: return emptyMap()
        val out = linkedMapOf<String, Map<String, Any?>>()
        for (item in arr) {
            val obj = item as? JsonObject ?: continue
            val map = obj.entries.associate { (k, v) -> k to fromJsonElement(v) }
            val id = (map["id"] as? String)?.takeIf { it.isNotBlank() } ?: continue
            out[id] = map
        }
        return out
    }

    suspend fun fetchVault(idToken: String): Result<CloudflareVaultPayload> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = openConnection("${baseUrl()}/api/vault", "GET", idToken)
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) throw readError(conn)
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val root = json.parseToJsonElement(body).jsonObject
                    val snap = root["snapshot"]?.jsonObject
                        ?: throw IllegalStateException("Malformed vault response from Cloudflare.")
                    val profile = (snap["profile"] as? JsonObject)
                        ?.entries?.associate { (k, v) -> k to fromJsonElement(v) }
                        ?: emptyMap()
                    CloudflareVaultPayload(
                        profile = profile,
                        assets = jsonArrayToMapById(snap["assets"]),
                        attachments = jsonArrayToMapById(snap["attachments"]),
                        lifecycles = jsonArrayToMapById(snap["lifecycles"]),
                        claims = jsonArrayToMapById(snap["claims"]),
                        analyzedProducts = jsonArrayToMapById(snap["analyzedProducts"])
                    )
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun syncMutations(idToken: String, mutations: List<CloudflareMutation>): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (mutations.isEmpty()) return@runCatching Unit
                val bodyObj = JsonObject(
                    mapOf(
                        "mutations" to JsonArray(
                            mutations.map { m ->
                                JsonObject(
                                    mapOf(
                                        "subcollection" to JsonPrimitive(m.subcollection),
                                        "id" to JsonPrimitive(m.id),
                                        "payload" to toJsonElement(m.payload)
                                    )
                                )
                            }
                        )
                    )
                )
                val conn = openConnection("${baseUrl()}/api/vault/sync", "POST", idToken)
                try {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { os ->
                        os.write(bodyObj.toString().toByteArray(Charsets.UTF_8))
                    }
                    val code = conn.responseCode
                    if (code !in 200..299) throw readError(conn)
                    Unit
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun uploadAttachment(
        idToken: String,
        assetId: String,
        attachmentId: String,
        fileName: String,
        mimeType: String,
        file: File
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists()) throw IllegalStateException("Local file missing: ${file.name}")
            if (file.length() > MAX_UPLOAD_BYTES) {
                throw IllegalStateException("File exceeds 10 MB Cloudflare R2 limit.")
            }
            val safeMime = when {
                mimeType.equals("application/pdf", true) -> "application/pdf"
                mimeType.equals("image/webp", true) -> "image/webp"
                mimeType.equals("image/png", true) -> "image/png"
                mimeType.startsWith("image/", true) -> "image/jpeg"
                else -> "image/jpeg"
            }
            val url = "${baseUrl()}/api/files?assetId=${urlEncode(assetId)}&attachmentId=${urlEncode(attachmentId)}&fileName=${urlEncode(fileName)}"
            val conn = openConnection(url, "PUT", idToken)
            try {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", safeMime)
                conn.setFixedLengthStreamingMode(file.length())
                file.inputStream().use { input ->
                    conn.outputStream.use { output ->
                        input.copyTo(output)
                    }
                }
                val code = conn.responseCode
                if (code !in 200..299) throw readError(conn)
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val obj = json.parseToJsonElement(body).jsonObject
                obj["storagePath"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Upload succeeded without returning storagePath.")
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
            val encodedPath = storagePath.split("/").joinToString("/") { urlEncode(it) }
            val conn = openConnection("${baseUrl()}/api/files/$encodedPath", "GET", idToken)
            try {
                val code = conn.responseCode
                if (code !in 200..299) throw readError(conn)
                targetFile.parentFile?.mkdirs()
                val tmp = File(targetFile.parentFile, "${targetFile.name}.dl")
                conn.inputStream.use { input ->
                    tmp.outputStream().use { output ->
                        input.copyTo(output)
                    }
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
                val encodedPath = storagePath.split("/").joinToString("/") { urlEncode(it) }
                val conn = openConnection("${baseUrl()}/api/files/$encodedPath", "DELETE", idToken)
                try {
                    val code = conn.responseCode
                    if (code !in 200..299 && code != 404) throw readError(conn)
                    Unit
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun deleteAccountData(idToken: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = openConnection("${baseUrl()}/api/account", "DELETE", idToken)
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        val err = readError(conn)
                        if (err.errorCode == "billsafe/reauth-required") {
                            throw ReauthRequiredException(err.message ?: "Re-authentication required.")
                        }
                        throw err
                    }
                    Unit
                } finally {
                    conn.disconnect()
                }
            }
        }
}
