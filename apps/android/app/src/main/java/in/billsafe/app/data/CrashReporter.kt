package `in`.billsafe.app.data

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

/**
 * Privacy-safe, local-only crash recorder.
 *
 * - Never sends data over the network (remote SDKs such as Firebase Crashlytics / Sentry
 *   are intentionally omitted until approved by the project owner).
 * - Redacts emails, phone numbers, GSTINs, bearer/inbound tokens, invoice numbers,
 *   local paths, and long numeric identifiers before persisting to app-private storage.
 * - `last_crash.log` is excluded from Android cloud backup and device transfer.
 */
object CrashReporter {
    const val CRASH_LOG_FILE_NAME = "last_crash.log"
    private const val MAX_REPORT_CHARS = 16_000
    private const val MAX_MESSAGE_CHARS = 320

    private val dataUrlRegex = Regex("""data:[a-z0-9.+-]+/[a-z0-9.+-]+;base64,[a-z0-9+/=]+""", RegexOption.IGNORE_CASE)
    private val bearerRegex = Regex("""Bearer\s+[A-Za-z0-9\-._~+/]+=*""", RegexOption.IGNORE_CASE)
    private val apiKeyRegex = Regex("""\bAIza[0-9A-Za-z\-_]{20,}\b""")
    private val inboundTokenRegex = Regex("""\bbs-[a-f0-9]{12,}\b""", RegexOption.IGNORE_CASE)
    private val emailRegex = Regex("""[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}""", RegexOption.IGNORE_CASE)
    private val gstinRegex = Regex("""\b\d{2}[A-Z]{5}\d{4}[A-Z][1-9A-Z]Z[0-9A-Z]\b""", RegexOption.IGNORE_CASE)
    private val invoiceRegex = Regex("""\b(inv(?:oice)?|bill)(?:\s*(?:no|num|number))?[\s:=#]+[A-Z0-9/-]{4,}\b""", RegexOption.IGNORE_CASE)
    private val indianPhoneRegex = Regex("""(?:\+91[\s-]?)?[6-9]\d{4}[\s-]?\d{5}\b""")
    private val intlPhoneRegex = Regex("""\+\d{1,3}[\s-]?\d{6,12}\b""")
    private val longIdRegex = Regex("""\b\d{8,}\b""")
    private val winPathRegex = Regex("""[A-Za-z]:\\Users\\[^\\\s]+(?:\\[^\s]+)*""", RegexOption.IGNORE_CASE)
    private val unixPathRegex = Regex("""/(?:Users|home|data/user/\d+)/[^\s)]+""")

    @Volatile
    private var installed = false

    fun redactPii(input: String): String {
        if (input.isEmpty()) return ""
        return input
            .replace(dataUrlRegex, "[redacted-data-url]")
            .replace(bearerRegex, "Bearer [redacted-token]")
            .replace(apiKeyRegex, "[redacted-api-key]")
            .replace(inboundTokenRegex, "bs-[redacted-token]")
            .replace(emailRegex, "[redacted-email]")
            .replace(gstinRegex, "[redacted-gstin]")
            .replace(invoiceRegex) { "${it.groupValues[1]} [redacted-invoice]" }
            .replace(indianPhoneRegex, "[redacted-phone]")
            .replace(intlPhoneRegex, "[redacted-phone]")
            .replace(longIdRegex, "[redacted-id]")
            .replace(winPathRegex, "[redacted-path]")
            .replace(unixPathRegex, "[redacted-path]")
    }

    fun buildRedactedReport(
        throwable: Throwable,
        threadName: String,
        appVersion: String,
        sdkInt: Int,
        timestampIso: String = Instant.now().toString()
    ): String {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val safeMessage = redactPii(throwable.message.orEmpty()).take(MAX_MESSAGE_CHARS)
        val safeStack = redactPii(sw.toString())

        val raw = buildString {
            appendLine("timestamp=$timestampIso")
            appendLine("appVersion=$appVersion")
            appendLine("sdkInt=$sdkInt")
            appendLine("thread=${redactPii(threadName).take(64)}")
            appendLine("exception=${throwable::class.java.name}")
            appendLine("message=$safeMessage")
            appendLine("stack:")
            append(safeStack)
        }
        return if (raw.length > MAX_REPORT_CHARS) raw.take(MAX_REPORT_CHARS) else raw
    }

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            installed = true
            val appContext = context.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            val versionName = runCatching {
                appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName.orEmpty()
            }.getOrDefault("unknown")

            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try {
                    val report = buildRedactedReport(
                        throwable = throwable,
                        threadName = thread.name,
                        appVersion = versionName,
                        sdkInt = Build.VERSION.SDK_INT
                    )
                    File(appContext.filesDir, CRASH_LOG_FILE_NAME).writeText(report)
                } catch (_: Throwable) {
                    // Never mask the original crash
                }
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    fun readLastCrash(context: Context): String? {
        val file = File(context.applicationContext.filesDir, CRASH_LOG_FILE_NAME)
        return if (file.exists()) file.readText() else null
    }

    fun clearLastCrash(context: Context) {
        try {
            val file = File(context.applicationContext.filesDir, CRASH_LOG_FILE_NAME)
            if (file.exists()) file.delete()
        } catch (_: Throwable) {
            // Ignore cleanup failure
        }
    }
}
