package `in`.billsafe.app.data

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.RequestedRemedy
import java.io.File
import java.io.FileOutputStream

data class ComplaintLetterInput(
    val consumerName: String,
    val consumerEmail: String? = null,
    val consumerPhone: String? = null,
    val consumerAddress: String? = null,
    val recipientName: String,
    val recipientEmail: String? = null,
    val productName: String,
    val brand: String? = null,
    val serialNumber: String? = null,
    val invoiceNumber: String? = null,
    val gstin: String? = null,
    val purchaseDate: String? = null,
    val amountPaise: Long = 0L,
    val defectSummary: String,
    val priorTicketId: String? = null,
    val requestedRemedy: RequestedRemedy = RequestedRemedy.REPAIR,
    val deadlineDays: Int = 7,
    val letterDate: String = DateUtilsIst.todayIso()
)

object ComplaintPdfGenerator {
    private const val PAGE_WIDTH = 595 // A4 points
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 48f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2

    private val inkColor = Color.rgb(15, 31, 29)
    private val mutedColor = Color.rgb(82, 100, 97)
    private val emeraldColor = Color.rgb(10, 107, 92)
    private val boxBgColor = Color.rgb(242, 250, 247)
    private val lineColor = Color.rgb(214, 226, 222)

    private fun remedyPhrase(remedy: RequestedRemedy): String = when (remedy) {
        RequestedRemedy.REPAIR -> "free-of-cost repair restoring the product to full working condition"
        RequestedRemedy.REPLACEMENT -> "free replacement with a new, defect-free unit of equivalent or higher specification"
        RequestedRemedy.REFUND -> "full refund of the invoice amount paid to my original payment method"
    }

    private fun wrapLines(text: String, paint: Paint, maxWidth: Float): List<String> {
        val out = mutableListOf<String>()
        for (para in text.split('\n')) {
            val trimmed = para.trim()
            if (trimmed.isEmpty()) {
                out += ""
                continue
            }
            var current = ""
            for (word in trimmed.split(Regex("\\s+"))) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) out += current
                    current = word
                }
            }
            if (current.isNotEmpty()) out += current
        }
        return out
    }

    fun generate(context: Context, input: ComplaintLetterInput): File {
        require(input.defectSummary.isNotBlank()) {
            "Describe the issue in your own words before exporting a complaint PDF."
        }
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeBrand = (input.brand ?: "Service").replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24)
        val stamp = System.currentTimeMillis() % 100_000L
        val outFile = File(exportsDir, "BillSafe_ServiceRequest_${safeBrand}_${stamp}.pdf")

        val doc = PdfDocument()
        var pageNumber = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        var canvas = page.canvas
        var y = MARGIN + 12f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        fun drawFooter() {
            strokePaint.color = lineColor
            canvas.drawLine(MARGIN, PAGE_HEIGHT - 36f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 36f, strokePaint)
            regularPaint.color = mutedColor
            regularPaint.textSize = 7.5f
            canvas.drawText(
                "BillSafe Warranty & Service Request  |  Customer template  |  Page $pageNumber",
                MARGIN,
                PAGE_HEIGHT - 22f,
                regularPaint
            )
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > PAGE_HEIGHT - 54f) {
                drawFooter()
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                y = MARGIN
            }
        }

        fun drawTextBlock(text: String, paint: Paint, size: Float, color: Int, lineFactor: Float = 1.42f) {
            paint.textSize = size
            paint.color = color
            val step = size * lineFactor
            for (line in wrapLines(text, paint, CONTENT_WIDTH)) {
                ensureSpace(step)
                if (line.isNotEmpty()) {
                    canvas.drawText(line, MARGIN, y, paint)
                }
                y += step
            }
        }

        // Top emerald accent bar
        fillPaint.color = emeraldColor
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 10f, fillPaint)

        y = MARGIN + 16f
        boldPaint.color = emeraldColor
        boldPaint.textSize = 16f
        canvas.drawText("WARRANTY & SERVICE REQUEST LETTER", MARGIN, y, boldPaint)
        y += 16f

        regularPaint.color = mutedColor
        regularPaint.textSize = 9f
        canvas.drawText(
            "Date: ${DateUtilsIst.formatDisplayDate(input.letterDate)}  |  Generated via BillSafe Android",
            MARGIN,
            y,
            regularPaint
        )
        y += 12f
        strokePaint.color = lineColor
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, strokePaint)
        y += 20f

        drawTextBlock("TO:", boldPaint, 10f, emeraldColor)
        drawTextBlock(
            listOfNotNull(
                input.recipientName.ifBlank { "Brand Support / Service Manager" },
                input.recipientEmail?.takeIf { it.isNotBlank() }?.let { "Email: $it" }
            ).joinToString("\n"),
            regularPaint,
            10.5f,
            inkColor
        )
        y += 8f

        drawTextBlock(
            "SUBJECT: Service & ${input.requestedRemedy.label} Request - ${input.productName}" +
                (input.invoiceNumber?.takeIf { it.isNotBlank() }?.let { " (Invoice No: $it)" } ?: ""),
            boldPaint,
            11f,
            inkColor
        )
        y += 10f

        val hasAmount = input.amountPaise > 0L
        val amountStr = if (hasAmount) MoneyFormat.formatInrPlainFromPaise(input.amountPaise) else "Not provided"
        val purchaseDateDisplay = if (!input.purchaseDate.isNullOrBlank()) DateUtilsIst.formatDisplayDate(input.purchaseDate) else "Not provided"

        val rows = listOf(
            "Product / Asset" to "${input.productName}${input.brand?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}",
            "Purchase Date" to purchaseDateDisplay,
            "Amount Paid" to amountStr,
            "Invoice Number" to (input.invoiceNumber?.ifBlank { null } ?: "Not specified"),
            "Seller GSTIN" to (input.gstin?.ifBlank { null } ?: "Not provided"),
            "Serial / IMEI" to (input.serialNumber?.ifBlank { null } ?: "Not provided"),
            "Prior Ticket ID" to (input.priorTicketId?.ifBlank { null } ?: "First formal notice")
        )

        val boxHeight = rows.size * 17f + 16f
        ensureSpace(boxHeight + 12f)
        val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxHeight)
        fillPaint.color = boxBgColor
        canvas.drawRoundRect(rect, 6f, 6f, fillPaint)
        strokePaint.color = lineColor
        canvas.drawRoundRect(rect, 6f, 6f, strokePaint)

        var ry = y + 20f
        for ((label, value) in rows) {
            boldPaint.color = mutedColor
            boldPaint.textSize = 9f
            canvas.drawText(label, MARGIN + 12f, ry, boldPaint)
            regularPaint.color = inkColor
            regularPaint.textSize = 9.5f
            canvas.drawText(value.take(62), MARGIN + 135f, ry, regularPaint)
            ry += 17f
        }
        y += boxHeight + 18f

        drawTextBlock("Dear Sir / Madam,", regularPaint, 10.5f, inkColor)
        y += 4f
        val purchasedClause = if (!input.purchaseDate.isNullOrBlank()) " on $purchaseDateDisplay" else ""
        val paidClause = if (hasAmount) " for $amountStr" else ""
        drawTextBlock(
            "I, ${input.consumerName.ifBlank { "the undersigned customer" }}, purchased the above-mentioned product$purchasedClause$paidClause. " +
                "I am reaching out to request warranty support for the issue described below.",
            regularPaint,
            10.2f,
            inkColor
        )
        y += 8f

        drawTextBlock("SUMMARY OF ISSUE:", boldPaint, 10f, emeraldColor)
        drawTextBlock(input.defectSummary.trim(), regularPaint, 10.2f, inkColor)
        y += 8f

        drawTextBlock("REQUESTED RESOLUTION:", boldPaint, 10f, emeraldColor)
        drawTextBlock(
            "As part of the product's warranty and support coverage, I kindly request a ${remedyPhrase(input.requestedRemedy)} " +
                "within ${input.deadlineDays} days, along with written confirmation of the service timeline.",
            regularPaint,
            10.2f,
            inkColor
        )
        y += 8f

        drawTextBlock("FOLLOW-UP PLAN IF UNRESOLVED:", boldPaint, 10f, emeraldColor)
        drawTextBlock(
            "If we cannot resolve this within ${input.deadlineDays} days, please escalate this ticket to:\n" +
                "1. The store manager or authorized distributor where this product was purchased\n" +
                "2. Senior brand customer care / regional service manager\n" +
                "Please reply with your ticket reference ID and next scheduled service action.",
            regularPaint,
            9.6f,
            inkColor
        )
        y += 8f

        drawTextBlock("SUPPORTING ANNEXURES (attach copies when sending):", boldPaint, 9.2f, mutedColor)
        drawTextBlock(
            "- Copy of Tax Invoice / Receipt\n" +
                "- Photos / video showing the defect or error code\n" +
                "- Service-center job sheets / prior support ticket emails\n" +
                "- Warranty terms / extended coverage document (if applicable)",
            regularPaint,
            9.2f,
            mutedColor
        )
        y += 12f

        drawTextBlock("Sincerely,", regularPaint, 10.2f, inkColor)
        drawTextBlock(input.consumerName.ifBlank { "____________________________" }, boldPaint, 10.5f, inkColor)
        input.consumerPhone?.takeIf { it.isNotBlank() }?.let { drawTextBlock("Phone: $it", regularPaint, 9.4f, mutedColor) }
        input.consumerEmail?.takeIf { it.isNotBlank() }?.let { drawTextBlock("Email: $it", regularPaint, 9.4f, mutedColor) }
        input.consumerAddress?.takeIf { it.isNotBlank() }?.let { drawTextBlock("Address: $it", regularPaint, 9.4f, mutedColor) }

        drawFooter()
        doc.finishPage(page)

        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }
}
