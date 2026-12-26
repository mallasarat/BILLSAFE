package `in`.billsafe.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import `in`.billsafe.app.core.AssetRecord
import `in`.billsafe.app.core.AttachmentRecord
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.UserProfile
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ProofPrivacyOptions(
    val hideAddress: Boolean = false,
    val hidePhone: Boolean = false,
    val hidePrice: Boolean = false
)

data class PdfRenderOutcome(
    val pages: List<Bitmap>,
    val totalPages: Int,
    val errorMessage: String? = null
)

/**
 * Generates a single offline "Proof of Purchase" PDF combining key warranty details
 * (with privacy redactions for address, phone number, and price) plus the saved bill
 * image or rendered PDF pages.
 */
object ProofPdfGenerator {
    private const val PAGE_WIDTH = 595 // A4 pt
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 44f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2

    private val inkColor by lazy { Color.rgb(35, 48, 41) }
    private val mutedColor by lazy { Color.rgb(69, 84, 75) }
    private val emeraldColor by lazy { Color.rgb(0, 102, 68) }
    private val boxBgColor by lazy { Color.rgb(238, 247, 218) }
    private val lineColor by lazy { Color.rgb(200, 214, 184) }

    fun sanitizeProofFileName(productName: String, stamp: Long = System.currentTimeMillis() % 100_000L): String {
        val safe = productName.trim()
            .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
            .trim('_')
            .ifBlank { "Item" }
            .take(28)
        return "BillSafe_Proof_${safe}_${stamp}.pdf"
    }

    /**
     * Pure row builder kept Android-free so JUnit tests verify redaction toggles strictly.
     * Never invents missing dates.
     */
    fun buildProofRows(
        asset: AssetRecord,
        profile: UserProfile,
        options: ProofPrivacyOptions,
        addressOverride: String? = null
    ): List<Pair<String, String>> {
        val rows = mutableListOf<Pair<String, String>>()
        rows += "Item" to asset.name
        asset.brand?.takeIf { it.isNotBlank() }?.let { rows += "Brand" to it }
        asset.sellerName?.takeIf { it.isNotBlank() }?.let { rows += "Store / Seller" to it }
        rows += "Purchase date" to (asset.purchaseDate?.takeIf { it.isNotBlank() }?.let {
            DateUtilsIst.formatDisplayDate(it)
        } ?: "Not set")
        rows += "Serial / IMEI" to (asset.serialNumber?.takeIf { it.isNotBlank() } ?: "Not added")
        rows += "Warranty ends" to (asset.warrantyExpiresOn?.takeIf { it.isNotBlank() }?.let {
            DateUtilsIst.formatDisplayDate(it)
        } ?: "Not set")
        asset.invoiceNumber?.takeIf { it.isNotBlank() }?.let { rows += "Invoice number" to it }
        asset.gstin?.takeIf { it.isNotBlank() }?.let { rows += "Seller GSTIN" to it }
        if (!options.hidePrice) {
            rows += "Price paid" to if (asset.amountPaise > 0L) {
                MoneyFormat.formatInrPlainFromPaise(asset.amountPaise)
            } else "Not set"
        }
        profile.name.takeIf { it.isNotBlank() }?.let { rows += "Customer name" to it }
        if (!options.hidePhone) {
            profile.phone.takeIf { it.isNotBlank() }?.let { rows += "Phone number" to it }
        }
        if (!options.hideAddress) {
            val effectiveAddress = (addressOverride ?: profile.address).trim()
            if (effectiveAddress.isNotEmpty()) {
                rows += "Address" to effectiveAddress
            }
        }
        return rows
    }

    fun renderPdfPages(file: File, maxPages: Int = 6, maxDimPx: Int = 1400): PdfRenderOutcome {
        if (!file.exists()) {
            return PdfRenderOutcome(emptyList(), 0, "Saved bill file is missing on this phone.")
        }
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    val count = min(total, maxPages)
                    val bitmaps = mutableListOf<Bitmap>()
                    for (i in 0 until count) {
                        val bmp = renderer.openPage(i).use { page ->
                            val scale = (maxDimPx.toFloat() / max(page.width, page.height).coerceAtLeast(1))
                                .coerceIn(0.6f, 2.5f)
                            val w = (page.width * scale).roundToInt().coerceAtLeast(200)
                            val h = (page.height * scale).roundToInt().coerceAtLeast(200)
                            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                                Canvas(it).drawColor(Color.WHITE)
                                page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            }
                        }
                        bitmaps += bmp
                    }
                    PdfRenderOutcome(bitmaps, total)
                }
            }
        } catch (_: SecurityException) {
            PdfRenderOutcome(emptyList(), 0, "This PDF is password-protected and cannot be previewed.")
        } catch (_: OutOfMemoryError) {
            PdfRenderOutcome(emptyList(), 0, "This PDF is too large to preview on-device.")
        } catch (e: Exception) {
            PdfRenderOutcome(emptyList(), 0, "Could not preview PDF (${e.localizedMessage ?: "unsupported"}). ")
        }
    }

    fun generate(
        context: Context,
        asset: AssetRecord,
        profile: UserProfile,
        attachment: AttachmentRecord?,
        options: ProofPrivacyOptions,
        addressOverride: String? = null
    ): File {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportsDir, sanitizeProofFileName(asset.name))

        val doc = PdfDocument()
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val regularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        // Page 1: High-contrast Proof of Purchase Summary
        val summaryPage = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val c1 = summaryPage.canvas

        fillPaint.color = emeraldColor
        c1.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 12f, fillPaint)

        var y = MARGIN + 22f
        boldPaint.color = emeraldColor
        boldPaint.textSize = 18f
        c1.drawText("PROOF OF PURCHASE & WARRANTY", MARGIN, y, boldPaint)
        y += 18f

        regularPaint.color = mutedColor
        regularPaint.textSize = 9.5f
        val hiddenParts = buildList {
            if (options.hidePrice) add("price hidden")
            if (options.hidePhone) add("phone hidden")
            if (options.hideAddress) add("address hidden")
        }
        val privacyNote = if (hiddenParts.isEmpty()) "Full proof copy" else "Privacy: ${hiddenParts.joinToString(", ")}"
        c1.drawText("Generated offline by BillSafe · $privacyNote", MARGIN, y, regularPaint)
        y += 22f

        val rows = buildProofRows(asset, profile, options, addressOverride)
        val rowHeight = 28f
        val boxHeight = rows.size * rowHeight + 24f
        val boxRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxHeight.coerceAtMost(PAGE_HEIGHT - y - 100f))
        fillPaint.color = boxBgColor
        c1.drawRoundRect(boxRect, 8f, 8f, fillPaint)
        strokePaint.color = lineColor
        c1.drawRoundRect(boxRect, 8f, 8f, strokePaint)

        var ry = y + 28f
        for ((label, value) in rows) {
            if (ry > boxRect.bottom - 10f) break
            boldPaint.color = mutedColor
            boldPaint.textSize = 10f
            c1.drawText(label.uppercase(), MARGIN + 16f, ry, boldPaint)

            boldPaint.color = inkColor
            boldPaint.textSize = 12f
            c1.drawText(value.take(46), MARGIN + 165f, ry, boldPaint)

            if (ry + 10f < boxRect.bottom - 8f) {
                strokePaint.color = lineColor
                c1.drawLine(MARGIN + 16f, ry + 10f, PAGE_WIDTH - MARGIN - 16f, ry + 10f, strokePaint)
            }
            ry += rowHeight
        }

        // Footer
        regularPaint.color = mutedColor
        regularPaint.textSize = 8f
        c1.drawText("BillSafe Offline Proof · Page 1", MARGIN, PAGE_HEIGHT - 24f, regularPaint)
        doc.finishPage(summaryPage)

        // Pages 2+: Attached bill image or rendered PDF pages
        val attFile = attachment?.localPath?.let { File(it) }?.takeIf { it.exists() }
        var pageNum = 2
        if (attFile != null) {
            if (attachment.mimeType.startsWith("image/")) {
                val bmp = runCatching {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(attFile.absolutePath, opts)
                    val sample = BillOcrEngine.computeSampleSize(opts.outWidth, opts.outHeight, 1600)
                    BitmapFactory.decodeFile(
                        attFile.absolutePath,
                        BitmapFactory.Options().apply { inSampleSize = sample }
                    )
                }.getOrNull()
                if (bmp != null) {
                    val imgPage = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                    drawBitmapFitted(imgPage.canvas, bmp, "Attached Bill · ${attachment.fileName}", pageNum, regularPaint, mutedColor)
                    doc.finishPage(imgPage)
                    bmp.recycle()
                }
            } else if (attachment.mimeType == "application/pdf" || attFile.extension.equals("pdf", true)) {
                val rendered = renderPdfPages(attFile, maxPages = 5, maxDimPx = 1400)
                if (rendered.pages.isNotEmpty()) {
                    rendered.pages.forEachIndexed { idx, pageBmp ->
                        val p = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                        drawBitmapFitted(
                            p.canvas,
                            pageBmp,
                            "Attached Bill PDF · Page ${idx + 1} of ${rendered.totalPages}",
                            pageNum,
                            regularPaint,
                            mutedColor
                        )
                        doc.finishPage(p)
                        pageBmp.recycle()
                        pageNum++
                    }
                } else {
                    val notePage = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                    boldPaint.color = inkColor
                    boldPaint.textSize = 13f
                    notePage.canvas.drawText(
                        rendered.errorMessage ?: "Original PDF could not be embedded.",
                        MARGIN,
                        MARGIN + 40f,
                        boldPaint
                    )
                    regularPaint.color = mutedColor
                    regularPaint.textSize = 10f
                    notePage.canvas.drawText(
                        "File saved in BillSafe: ${attachment.fileName}",
                        MARGIN,
                        MARGIN + 64f,
                        regularPaint
                    )
                    doc.finishPage(notePage)
                }
            }
        }

        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    private fun drawBitmapFitted(
        canvas: Canvas,
        bmp: Bitmap,
        caption: String,
        pageNum: Int,
        captionPaint: Paint,
        mutedColor: Int
    ) {
        canvas.drawColor(Color.WHITE)
        captionPaint.color = mutedColor
        captionPaint.textSize = 9f
        canvas.drawText(caption, MARGIN, 30f, captionPaint)

        val maxW = PAGE_WIDTH - MARGIN * 2
        val maxH = PAGE_HEIGHT - 84f
        val scale = min(maxW / bmp.width.coerceAtLeast(1), maxH / bmp.height.coerceAtLeast(1))
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val left = MARGIN + (maxW - drawW) / 2f
        val top = 42f + (maxH - drawH) / 2f
        canvas.drawBitmap(bmp, null, RectF(left, top, left + drawW, top + drawH), Paint(Paint.FILTER_BITMAP_FLAG))

        canvas.drawText("BillSafe Offline Proof · Page $pageNum", MARGIN, PAGE_HEIGHT - 24f, captionPaint)
    }
}
