package `in`.billsafe.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import `in`.billsafe.app.core.BillValidity
import `in`.billsafe.app.core.InvoiceParser
import `in`.billsafe.app.core.ParsedInvoiceFields
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class BillScanProgress(
    val fraction: Float,
    val stageLabel: String,
    val currentPage: Int = 1,
    val totalPages: Int = 1
)

data class BillOcrResult(
    val rawText: String,
    val parsed: ParsedInvoiceFields,
    val pageCount: Int,
    val usedEnhancedPass: Boolean,
    val usedHandwrittenPass: Boolean = false,
    val usedAiVision: Boolean = false,
    val isHandwritten: Boolean = false,
    val detectedLanguages: List<String> = emptyList(),
    val itemSummary: String? = null,
    val needsAiHint: Boolean = false,
    val autoRotationApplied: Int,
    val scanDurationMs: Long,
    val errorMessage: String? = null
)

/**
 * Multi-script, handwritten-ready OCR & bill scanning engine:
 * - On-device dual-script ML Kit (Latin/English + Devanagari/Hindi)
 * - 3-pass preprocessing:
 *    Pass A: High-res upright luminance-balanced photo (clean PDFs & printed invoices)
 *    Pass B: Shadow-removed grayscale contrast stretch (dim/faded thermal receipts)
 *    Pass C: Ink-darkening high-pass boost (handwritten ballpoint/gel-pen bills & memos)
 * - Auto-rotation fallback (90°/270°/180°)
 * - Automatic Gemini Vision Deep Scan when an API key is available (reads Telugu, Hindi,
 *   English, mixed scripts, cursive handwritten bills & rough estimates thoroughly!)
 */
object BillOcrEngine {
    private const val MAX_DIMENSION_PX = 2800
    private const val MIN_READABLE_PX = 1400
    private const val MAX_PDF_PAGES = 6

    private val latinRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val devanagariRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    suspend fun scanUri(
        context: Context,
        uri: Uri,
        userRotationDegrees: Int = 0,
        geminiApiKey: String = "",
        enableAiDeepScan: Boolean = true,
        onProgress: (BillScanProgress) -> Unit = {}
    ): BillOcrResult = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        try {
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val isPdf = mime == "application/pdf" || uri.toString().lowercase().endsWith(".pdf")

            if (isPdf) {
                scanPdf(context, uri, geminiApiKey, enableAiDeepScan, startedAt, onProgress)
            } else {
                scanImage(context, uri, userRotationDegrees, geminiApiKey, enableAiDeepScan, startedAt, onProgress)
            }
        } catch (_: SecurityException) {
            val msg = "This PDF is password-protected. BillSafe will still save the file so you can enter details manually."
            val emptyParsed = InvoiceParser.parse("")
            BillOcrResult(
                rawText = "",
                parsed = emptyParsed.copy(validityMessage = msg),
                pageCount = 0,
                usedEnhancedPass = false,
                autoRotationApplied = 0,
                scanDurationMs = System.currentTimeMillis() - startedAt,
                errorMessage = "Password-protected PDF"
            )
        } catch (_: OutOfMemoryError) {
            val msg = "This file is very large to read on-device. BillSafe will still save the original file so you can enter details manually."
            val emptyParsed = InvoiceParser.parse("")
            BillOcrResult(
                rawText = "",
                parsed = emptyParsed.copy(validityMessage = msg),
                pageCount = 0,
                usedEnhancedPass = false,
                autoRotationApplied = 0,
                scanDurationMs = System.currentTimeMillis() - startedAt,
                errorMessage = "File too large"
            )
        } catch (e: Exception) {
            val msg = "Couldn't read this file (${e.localizedMessage ?: "unsupported format"}). BillSafe will still save the file for manual entry."
            val emptyParsed = InvoiceParser.parse("")
            BillOcrResult(
                rawText = "",
                parsed = emptyParsed.copy(validityMessage = msg),
                pageCount = 0,
                usedEnhancedPass = false,
                autoRotationApplied = 0,
                scanDurationMs = System.currentTimeMillis() - startedAt,
                errorMessage = msg
            )
        }
    }

    private suspend fun scanImage(
        context: Context,
        uri: Uri,
        userRotationDegrees: Int,
        geminiApiKey: String,
        enableAiDeepScan: Boolean,
        startedAt: Long,
        onProgress: (BillScanProgress) -> Unit
    ): BillOcrResult {
        onProgress(BillScanProgress(0.10f, "Loading & sharpening photo…"))
        val exifDeg = readExifRotation(context, uri)
        val raw = decodeScaledBitmap(context, uri)
            ?: return BillOcrResult(
                rawText = "",
                parsed = InvoiceParser.parse("").copy(
                    validityMessage = "Could not open this image. Try picking another photo or PDF."
                ),
                pageCount = 1,
                usedEnhancedPass = false,
                autoRotationApplied = 0,
                scanDurationMs = System.currentTimeMillis() - startedAt,
                errorMessage = "Unreadable image"
            )

        val totalRot = ((exifDeg + userRotationDegrees) % 360 + 360) % 360
        val upright = ensureReadableSize(rotateIfNeeded(raw, totalRot))
        if (upright !== raw) raw.recycle()

        // Pass A: Dual-script (English + Hindi) natural upright scan
        onProgress(BillScanProgress(0.28f, "Scanning EN + Hindi text…"))
        var bestText = runDualScriptMlKit(upright)
        var bestParsed = InvoiceParser.parse(bestText)
        var usedEnhanced = false
        var usedHandwritten = false
        var autoRot = 0

        // Pass B: Shadow-removed, grayscale, contrast-stretched receipt image
        val needsEnhancement = bestParsed.validity != BillValidity.VALID_BILL || bestParsed.confidence < 78
        if (needsEnhancement) {
            onProgress(BillScanProgress(0.46f, "Enhancing faded & shadowed text…"))
            val enhanced = preprocessForReceipt(upright)
            val enhText = runDualScriptMlKit(enhanced)
            enhanced.recycle()
            val enhParsed = InvoiceParser.parse(enhText)
            if (scoreResult(enhParsed, enhText) > scoreResult(bestParsed, bestText)) {
                bestText = enhText
                bestParsed = enhParsed
                usedEnhanced = true
            }
        }

        // Pass C: Handwritten / thin ballpoint-pen boost when still partial or sparse
        val needsHandwritten = bestParsed.validity != BillValidity.VALID_BILL || bestParsed.confidence < 68
        if (needsHandwritten) {
            onProgress(BillScanProgress(0.62f, "Boosting handwritten ink strokes…"))
            val inkBoosted = preprocessForHandwriting(upright)
            val hwText = runDualScriptMlKit(inkBoosted)
            inkBoosted.recycle()
            val hwParsed = InvoiceParser.parse(hwText)
            if (scoreResult(hwParsed, hwText) > scoreResult(bestParsed, bestText)) {
                bestText = hwText
                bestParsed = hwParsed
                usedHandwritten = true
                usedEnhanced = true
            }
        }

        // Auto-rotation fallback if sideways/upside-down
        var bestBitmapForAi: Bitmap = upright
        var rotatedCopyForAi: Bitmap? = null
        if (bestParsed.validity == BillValidity.NO_TEXT || (bestParsed.confidence < 25 && bestText.length < 40)) {
            for (deg in listOf(90, 270, 180)) {
                onProgress(BillScanProgress(0.74f, "Checking rotated orientation (${deg}°)…"))
                val rotated = rotateIfNeeded(upright, deg)
                val rotText = runDualScriptMlKit(rotated)
                val rotParsed = InvoiceParser.parse(rotText)
                if (scoreResult(rotParsed, rotText) > scoreResult(bestParsed, bestText) + 10) {
                    rotatedCopyForAi?.recycle()
                    rotatedCopyForAi = rotated
                    bestBitmapForAi = rotated
                    bestText = rotText
                    bestParsed = rotParsed
                    autoRot = deg
                    usedEnhanced = false
                    usedHandwritten = false
                    if (bestParsed.validity == BillValidity.VALID_BILL) break
                } else {
                    rotated.recycle()
                }
            }
        }

        // Pass D: AI Vision Deep Scan (reads Telugu, Hindi, English & handwritten bills thoroughly!)
        var usedAiVision = false
        var isHandwritten = false
        var itemSummary: String? = null
        var detectedLangs = InvoiceParser.detectScripts(bestText)
        val cleanKey = geminiApiKey.trim()
        val shouldTryAi = cleanKey.isNotEmpty() && (
            enableAiDeepScan ||
                bestParsed.validity != BillValidity.VALID_BILL ||
                bestParsed.confidence < 82
            )

        if (shouldTryAi) {
            onProgress(BillScanProgress(0.86f, "AI Deep Scan (Telugu, Hindi & handwritten)…"))
            val ai = GeminiBillOcrService.extractBill(
                bitmaps = listOf(bestBitmapForAi),
                apiKey = cleanKey,
                hintOcrText = bestText
            )
            if (ai != null) {
                usedAiVision = true
                isHandwritten = ai.isHandwritten
                itemSummary = ai.itemSummary
                detectedLangs = (ai.detectedLanguages + detectedLangs).distinct()
                bestParsed = InvoiceParser.mergeParsed(bestParsed, ai.parsed)
                if (ai.rawTranscription.length > bestText.length / 2) {
                    bestText = ai.rawTranscription
                }
            }
        }

        rotatedCopyForAi?.recycle()
        upright.recycle()

        val needsAiHint = !usedAiVision && cleanKey.isEmpty() && (
            bestParsed.validity != BillValidity.VALID_BILL || bestParsed.confidence < 70
            )
        onProgress(BillScanProgress(1.0f, "Scan complete"))

        return BillOcrResult(
            rawText = bestText,
            parsed = bestParsed,
            pageCount = 1,
            usedEnhancedPass = usedEnhanced,
            usedHandwrittenPass = usedHandwritten,
            usedAiVision = usedAiVision,
            isHandwritten = isHandwritten,
            detectedLanguages = detectedLangs,
            itemSummary = itemSummary,
            needsAiHint = needsAiHint,
            autoRotationApplied = autoRot,
            scanDurationMs = System.currentTimeMillis() - startedAt
        )
    }

    private suspend fun scanPdf(
        context: Context,
        uri: Uri,
        geminiApiKey: String,
        enableAiDeepScan: Boolean,
        startedAt: Long,
        onProgress: (BillScanProgress) -> Unit
    ): BillOcrResult {
        onProgress(BillScanProgress(0.08f, "Opening PDF bill…"))
        val tmpPdf = File.createTempFile("billsafe_scan_", ".pdf", context.cacheDir)
        val aiPageBitmaps = mutableListOf<Bitmap>()
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmpPdf).use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("Cannot read PDF stream")

            ParcelFileDescriptor.open(tmpPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount.coerceAtLeast(1)
                    val pagesToScan = min(total, MAX_PDF_PAGES)
                    val pageTexts = mutableListOf<String>()
                    var usedEnhancedAny = false
                    var usedHandwrittenAny = false

                    for (i in 0 until pagesToScan) {
                        val frac = 0.14f + (0.64f * i / pagesToScan)
                        onProgress(
                            BillScanProgress(
                                fraction = frac,
                                stageLabel = "Reading page ${i + 1} of $pagesToScan…",
                                currentPage = i + 1,
                                totalPages = pagesToScan
                            )
                        )
                        val pageBitmap = renderer.openPage(i).use { page ->
                            val scale = min(
                                3.0f,
                                MAX_DIMENSION_PX.toFloat() / max(page.width, page.height).coerceAtLeast(1)
                            ).coerceAtLeast(1.8f)
                            val w = (page.width * scale).roundToInt().coerceIn(800, MAX_DIMENSION_PX)
                            val h = (page.height * scale).roundToInt().coerceIn(800, MAX_DIMENSION_PX)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            bmp
                        }

                        var pageText = runDualScriptMlKit(pageBitmap)
                        if (pageText.count { it.isLetterOrDigit() } < 25) {
                            val enhanced = preprocessForReceipt(pageBitmap)
                            val enhText = runDualScriptMlKit(enhanced)
                            enhanced.recycle()
                            if (enhText.length > pageText.length) {
                                pageText = enhText
                                usedEnhancedAny = true
                            }
                        }
                        if (pageText.count { it.isLetterOrDigit() } < 25) {
                            val hw = preprocessForHandwriting(pageBitmap)
                            val hwText = runDualScriptMlKit(hw)
                            hw.recycle()
                            if (hwText.length > pageText.length) {
                                pageText = hwText
                                usedHandwrittenAny = true
                                usedEnhancedAny = true
                            }
                        }

                        // Keep first 2 pages scaled down for optional AI Vision pass
                        if (i < 2 && geminiApiKey.isNotBlank()) {
                            aiPageBitmaps.add(Bitmap.createScaledBitmap(pageBitmap, min(pageBitmap.width, 1600), min(pageBitmap.height, 1600), true))
                        }
                        pageBitmap.recycle()
                        if (pageText.isNotBlank()) pageTexts.add(pageText)
                    }

                    var combined = pageTexts.joinToString("\n\n--- PAGE BREAK ---\n\n")
                    var parsed = InvoiceParser.parse(combined)
                    var detectedLangs = InvoiceParser.detectScripts(combined)
                    var usedAiVision = false
                    var isHandwritten = false
                    var itemSummary: String? = null
                    val cleanKey = geminiApiKey.trim()

                    if (cleanKey.isNotEmpty() && aiPageBitmaps.isNotEmpty() &&
                        (enableAiDeepScan || parsed.validity != BillValidity.VALID_BILL || parsed.confidence < 82)
                    ) {
                        onProgress(BillScanProgress(0.88f, "AI Deep Scan verifying PDF…", pagesToScan, pagesToScan))
                        val ai = GeminiBillOcrService.extractBill(
                            bitmaps = aiPageBitmaps,
                            apiKey = cleanKey,
                            hintOcrText = combined
                        )
                        if (ai != null) {
                            usedAiVision = true
                            isHandwritten = ai.isHandwritten
                            itemSummary = ai.itemSummary
                            detectedLangs = (ai.detectedLanguages + detectedLangs).distinct()
                            parsed = InvoiceParser.mergeParsed(parsed, ai.parsed)
                            if (ai.rawTranscription.length > combined.length / 2) {
                                combined = ai.rawTranscription
                            }
                        }
                    }

                    val needsAiHint = !usedAiVision && cleanKey.isEmpty() && (
                        parsed.validity != BillValidity.VALID_BILL || parsed.confidence < 70
                        )
                    onProgress(BillScanProgress(1.0f, "Scan complete", pagesToScan, pagesToScan))

                    return BillOcrResult(
                        rawText = combined,
                        parsed = parsed,
                        pageCount = pagesToScan,
                        usedEnhancedPass = usedEnhancedAny,
                        usedHandwrittenPass = usedHandwrittenAny,
                        usedAiVision = usedAiVision,
                        isHandwritten = isHandwritten,
                        detectedLanguages = detectedLangs,
                        itemSummary = itemSummary,
                        needsAiHint = needsAiHint,
                        autoRotationApplied = 0,
                        scanDurationMs = System.currentTimeMillis() - startedAt
                    )
                }
            }
        } finally {
            aiPageBitmaps.forEach { it.recycle() }
            tmpPdf.delete()
        }
    }

    private fun scoreResult(parsed: ParsedInvoiceFields, rawText: String): Int {
        val validityBonus = when (parsed.validity) {
            BillValidity.VALID_BILL -> 60
            BillValidity.PARTIAL_BILL -> 25
            BillValidity.NOT_A_BILL -> 5
            BillValidity.NO_TEXT -> 0
        }
        val lengthBonus = (rawText.count { it.isLetterOrDigit() } / 40).coerceAtMost(18)
        val nonLatinBonus = (rawText.count { it in '\u0900'..'\u097F' || it in '\u0C00'..'\u0C7F' } / 15).coerceAtMost(12)
        return validityBonus + parsed.confidence + lengthBonus + nonLatinBonus
    }

    private fun readExifRotation(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    internal fun computeSampleSize(width: Int, height: Int, maxDimPx: Int): Int {
        var sample = 1
        val longest = max(width, height)
        while (longest / (sample * 2) >= maxDimPx) {
            sample *= 2
        }
        return sample
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sample = computeSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        }
    }

    private fun ensureReadableSize(src: Bitmap): Bitmap {
        val longest = max(src.width, src.height)
        val scale = when {
            longest > MAX_DIMENSION_PX -> MAX_DIMENSION_PX.toFloat() / longest
            longest < MIN_READABLE_PX -> MIN_READABLE_PX.toFloat() / longest
            else -> return src
        }
        val targetW = (src.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (src.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, targetW, targetH, true)
    }

    private fun rotateIfNeeded(src: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return src
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    /**
     * Receipt-tuned image enhancement pipeline:
     * 1. Grayscale (removes yellow/thermal paper casts)
     * 2. Illumination/shadow removal via downsampled low-pass background division
     * 3. Smooth contrast stretch for crisp neural OCR edges
     */
    private fun preprocessForReceipt(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val gray = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        Canvas(gray).drawBitmap(src, 0f, 0f, paint)

        val bgW = (w / 18).coerceIn(8, 96)
        val bgH = (h / 18).coerceIn(8, 96)
        val small = Bitmap.createScaledBitmap(gray, bgW, bgH, true)
        val bgMap = Bitmap.createScaledBitmap(small, w, h, true)
        small.recycle()

        val pixels = IntArray(w * h)
        val bgPixels = IntArray(w * h)
        gray.getPixels(pixels, 0, w, 0, 0, w, h)
        bgMap.getPixels(bgPixels, 0, w, 0, 0, w, h)
        bgMap.recycle()

        for (i in pixels.indices) {
            val lum = pixels[i] and 0xFF
            val bg = (bgPixels[i] and 0xFF).coerceAtLeast(32)
            val norm = ((lum * 240) / bg).coerceIn(0, 255)
            val stretched = when {
                norm >= 210 -> 255
                norm <= 75 -> 0
                else -> (((norm - 75) * 255) / 135).coerceIn(0, 255)
            }
            pixels[i] = (0xFF shl 24) or (stretched shl 16) or (stretched shl 8) or stretched
        }

        gray.setPixels(pixels, 0, w, 0, 0, w, h)
        return gray
    }

    /**
     * Handwritten bill enhancement pipeline:
     * Pulls faint blue/black ballpoint & gel-pen strokes out of ruled/cream paper using a tighter
     * local illumination window and aggressive dark-ink curve so cursive letters stay connected.
     */
    private fun preprocessForHandwriting(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val gray = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        // Slight blue-channel reduction helps blue ballpoint ink pop darker against white paper!
        val blueInkMatrix = ColorMatrix(
            floatArrayOf(
                0.42f, 0.45f, 0.13f, 0f, 0f,
                0.42f, 0.45f, 0.13f, 0f, 0f,
                0.42f, 0.45f, 0.13f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(blueInkMatrix) }
        Canvas(gray).drawBitmap(src, 0f, 0f, paint)

        val bgW = (w / 10).coerceIn(12, 128)
        val bgH = (h / 10).coerceIn(12, 128)
        val small = Bitmap.createScaledBitmap(gray, bgW, bgH, true)
        val bgMap = Bitmap.createScaledBitmap(small, w, h, true)
        small.recycle()

        val pixels = IntArray(w * h)
        val bgPixels = IntArray(w * h)
        gray.getPixels(pixels, 0, w, 0, 0, w, h)
        bgMap.getPixels(bgPixels, 0, w, 0, 0, w, h)
        bgMap.recycle()

        for (i in pixels.indices) {
            val lum = pixels[i] and 0xFF
            val bg = (bgPixels[i] and 0xFF).coerceAtLeast(36)
            val norm = ((lum * 245) / bg).coerceIn(0, 255)
            // Keep paper clean white while deepening thin pen strokes cleanly
            val out = when {
                norm >= 220 -> 255
                norm <= 135 -> (norm * 0.45f).roundToInt().coerceIn(0, 90)
                else -> (((norm - 135) * 255) / 85).coerceIn(90, 255)
            }
            pixels[i] = (0xFF shl 24) or (out shl 16) or (out shl 8) or out
        }

        gray.setPixels(pixels, 0, w, 0, 0, w, h)
        return gray
    }

    /**
     * Runs BOTH Latin (English) and Devanagari (Hindi) ML Kit models and merges their positioned
     * lines cleanly in reading order so bilingual Indian bills don't drop Hindi headers/totals.
     */
    private suspend fun runDualScriptMlKit(bitmap: Bitmap): String {
        val image = InputImage.fromBitmap(bitmap, 0)
        val latinText = runCatching { awaitVisionText(latinRecognizer, image) }.getOrNull()
        val devText = runCatching { awaitVisionText(devanagariRecognizer, image) }.getOrNull()

        val latinLines = latinText?.let { extractLines(it) }.orEmpty()
        val devLines = devText?.let { extractLines(it) }.orEmpty()

        // Keep every Latin line, and append Devanagari lines that actually contain Devanagari script
        // (avoids duplicating identical English lines from the Devanagari recognizer!)
        val merged = buildList {
            addAll(latinLines)
            devLines.forEach { line ->
                val hasDevanagari = line.text.any { it in '\u0900'..'\u097F' }
                if (hasDevanagari) add(line)
            }
        }
        return reconstructReadingOrder(merged, fallback = latinText?.text ?: devText?.text.orEmpty())
    }

    private suspend fun awaitVisionText(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        image: InputImage
    ): Text = suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { text -> if (cont.isActive) cont.resume(text) }
            .addOnFailureListener { err -> if (cont.isActive) cont.resumeWithException(err) }
    }

    private fun extractLines(visionText: Text): List<PositionedLine> {
        return visionText.textBlocks.flatMap { it.lines }
            .mapNotNull { line ->
                val box = line.boundingBox ?: return@mapNotNull null
                val clean = line.text.trim()
                if (clean.isEmpty()) null else PositionedLine(
                    box.left,
                    box.top,
                    box.bottom,
                    box.centerY(),
                    box.height().coerceAtLeast(1),
                    clean
                )
            }
    }

    private fun reconstructReadingOrder(lines: List<PositionedLine>, fallback: String): String {
        if (lines.isEmpty()) return fallback

        val sortedHeights = lines.map { it.height }.sorted()
        val medianHeight = sortedHeights[sortedHeights.size / 2].coerceAtLeast(8)
        val rowTolerance = (medianHeight * 0.58f).coerceAtLeast(8f)

        val sortedByY = lines.sortedWith(compareBy<PositionedLine> { it.centerY }.thenBy { it.left })
        val rows = mutableListOf<MutableList<PositionedLine>>()

        for (line in sortedByY) {
            val matchingRow = rows.lastOrNull { row ->
                val avgY = row.map { it.centerY }.average()
                abs(line.centerY - avgY) <= rowTolerance
            }
            if (matchingRow != null) {
                matchingRow.add(line)
            } else {
                rows.add(mutableListOf(line))
            }
        }

        return rows.joinToString("\n") { row ->
            row.sortedBy { it.left }.joinToString("  ") { it.text }
        }
    }

    private data class PositionedLine(
        val left: Int,
        val top: Int,
        val bottom: Int,
        val centerY: Int,
        val height: Int,
        val text: String
    )
}
