package `in`.billsafe.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import `in`.billsafe.app.core.ExtractedLabelInfo
import `in`.billsafe.app.core.FaultSafetyEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * On-device model-label OCR + barcode scanner.
 * Discards the image immediately after reading and strips serial numbers, IMEIs,
 * phone numbers, emails, and addresses via [FaultSafetyEngine.extractBrandAndModelFromLabel].
 */
object LabelScanHelper {
    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val barcodeScanner by lazy {
        BarcodeScanning.getClient()
    }

    suspend fun scanLabelUri(context: Context, uri: Uri): ExtractedLabelInfo =
        withContext(Dispatchers.IO) {
            val bmp = runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                val sample = BillOcrEngine.computeSampleSize(opts.outWidth, opts.outHeight, 1600)
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                }
            }.getOrNull() ?: return@withContext ExtractedLabelInfo()

            try {
                scanBitmap(bmp)
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }

    suspend fun scanBitmap(bitmap: Bitmap): ExtractedLabelInfo = withContext(Dispatchers.IO) {
        val image = InputImage.fromBitmap(bitmap, 0)

        val rawText = suspendCancellableCoroutine<String> { cont ->
            textRecognizer.process(image)
                .addOnSuccessListener { if (cont.isActive) cont.resume(it.text) }
                .addOnFailureListener { if (cont.isActive) cont.resume("") }
        }

        val barcodeVal = suspendCancellableCoroutine<String> { cont ->
            barcodeScanner.process(image)
                .addOnSuccessListener { list ->
                    // Only keep short product barcodes (EAN/UPC); never keep long IMEI/serial barcodes!
                    val clean = list.firstOrNull { b ->
                        val raw = b.rawValue.orEmpty().trim()
                        raw.length in 6..13
                    }?.rawValue.orEmpty()
                    if (cont.isActive) cont.resume(clean)
                }
                .addOnFailureListener { if (cont.isActive) cont.resume("") }
        }

        val parsed = FaultSafetyEngine.extractBrandAndModelFromLabel(rawText)
        parsed.copy(barcodeValue = barcodeVal)
    }
}
