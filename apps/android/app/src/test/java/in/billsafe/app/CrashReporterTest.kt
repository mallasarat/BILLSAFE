package `in`.billsafe.app

import `in`.billsafe.app.data.CrashReporter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReporterTest {
    @Test
    fun redactPii_scrubsSensitiveInvoiceAndAccountFields() {
        val sample = listOf(
            "email=alice@example.in",
            "phone=+91 98765 43210",
            "gst=29ABCDE1234F1Z5",
            "token=bs-0123456789abcdef0123456789abcdef",
            "Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig",
            "Invoice #INV-2026-9988",
            "imei=890123456789012",
            "path=/data/user/0/in.billsafe.app/files/secret.pdf",
            "data:image/jpeg;base64,AAAA1111BBBB2222"
        ).joinToString(" | ")

        val redacted = CrashReporter.redactPii(sample)

        assertFalse(redacted.contains("alice@example.in"))
        assertFalse(redacted.contains("98765"))
        assertFalse(redacted.contains("29ABCDE1234F1Z5"))
        assertFalse(redacted.contains("0123456789abcdef"))
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(redacted.contains("INV-2026-9988"))
        assertFalse(redacted.contains("890123456789012"))
        assertFalse(redacted.contains("secret.pdf"))
        assertFalse(redacted.contains("AAAA1111BBBB2222"))

        assertTrue(redacted.contains("[redacted-email]"))
        assertTrue(redacted.contains("[redacted-gstin]"))
        assertTrue(redacted.contains("[redacted-token]"))
        assertTrue(redacted.contains("[redacted-data-url]"))
    }

    @Test
    fun buildRedactedReport_boundsLengthAndPreservesExceptionType() {
        val longPayload = "alice@example.com " + "x".repeat(20_000)
        val report = CrashReporter.buildRedactedReport(
            throwable = IllegalStateException(longPayload),
            threadName = "main",
            appVersion = "1.0.0",
            sdkInt = 35,
            timestampIso = "2026-12-25T00:00:00Z"
        )

        assertTrue(report.length <= 16_000)
        assertTrue(report.contains("exception=java.lang.IllegalStateException"))
        assertFalse(report.contains("alice@example.com"))
        assertTrue(report.contains("[redacted-email]"))
    }
}
