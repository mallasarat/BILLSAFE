package `in`.billsafe.app.data

import android.graphics.Bitmap
import android.util.Base64
import `in`.billsafe.app.core.AssetCategory
import `in`.billsafe.app.core.BillValidity
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.GstinEngine
import `in`.billsafe.app.core.MoneyFormat
import `in`.billsafe.app.core.ParsedInvoiceFields
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max
import kotlin.math.roundToInt

data class AiBillExtraction(
    val parsed: ParsedInvoiceFields,
    val rawTranscription: String,
    val detectedLanguages: List<String>,
    val isHandwritten: Boolean,
    val itemSummary: String?
)

@Serializable
private data class GeminiBillDto(
    val isBill: Boolean = false,
    val detectedLanguages: List<String> = emptyList(),
    val isHandwritten: Boolean = false,
    val productName: String? = null,
    val brand: String? = null,
    val category: String? = null,
    val sellerName: String? = null,
    val invoiceNumber: String? = null,
    val gstin: String? = null,
    val purchaseDate: String? = null,
    val amountRupees: String? = null,
    val warrantyMonths: Int? = null,
    val serialNumber: String? = null,
    val itemSummary: String? = null,
    val rawTranscription: String? = null
)

/**
 * Multimodal Gemini Vision bill reader engineered for:
 * - Telugu (తెలుగు), Hindi (हिन्दी), English, and mixed-script Indian invoices
 * - Handwritten bills, cash memos, kachcha bills, and estimates
 * - Faded thermal receipts, crumpled photos, skewed tables, and multi-column GST bills
 */
object GeminiBillOcrService {
    private val MODELS = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private const val MAX_VISION_EDGE_PX = 1600

    suspend fun extractBill(
        bitmaps: List<Bitmap>,
        apiKey: String,
        hintOcrText: String = ""
    ): AiBillExtraction? = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty() || bitmaps.isEmpty()) return@withContext null

        val encodedImages = bitmaps.take(2).mapNotNull { bmp ->
            encodeBitmapJpegBase64(bmp)
        }
        if (encodedImages.isEmpty()) return@withContext null

        val prompt = """
            You are an expert Indian invoice & receipt OCR extractor.
            Carefully read EVERY line of the attached bill image(s) from top to bottom — including:
            - Printed English bills
            - Telugu (తెలుగు) bills & receipts
            - Hindi (हिन्दी / Devanagari) bills & receipts
            - Mixed-language bills
            - Handwritten bills, cash memos, kachcha bills, and rough shop estimates
            - Faded thermal paper or skewed/shadowed smartphone photos

            Convert Telugu (౦-౯) and Devanagari (०-९) numerals to standard ASCII digits (0-9).
            Transliterate or translate extracted field values cleanly to readable English (while preserving the original script in rawTranscription).

            Return ONLY valid JSON matching this exact schema:
            {
              "isBill": true,
              "detectedLanguages": ["English", "Telugu"],
              "isHandwritten": false,
              "productName": "Main item/product bought (or concise list if multiple items)",
              "brand": "Brand name if visible, else null",
              "category": "AC|REFRIGERATOR|WASHING_MACHINE|RO_PURIFIER|WATER_HEATER|TV|SMARTPHONE|LAPTOP|TABLET|INVERTER_BATTERY|TYRES|VEHICLE|AUDIO|MICROWAVE|OTHER",
              "sellerName": "Shop / merchant / company name",
              "invoiceNumber": "Bill/Invoice/Memo/Order number",
              "gstin": "15-char Indian GSTIN if visible, else null",
              "purchaseDate": "YYYY-MM-DD",
              "amountRupees": "Final grand total payable as plain number string e.g. 1450.50",
              "warrantyMonths": 12,
              "serialNumber": "Serial/IMEI number if visible, else null",
              "itemSummary": "Brief line-item summary (e.g. 'Item 1 x1 ₹500; Item 2 x2 ₹950')",
              "rawTranscription": "Complete top-to-bottom text read from the bill"
            }

            Rules:
            - Set unknown fields to null (do NOT invent values).
            - Set "isBill": false ONLY if the image is clearly not a bill, receipt, invoice, cash memo, or estimate.
            - Prefer the final payable Grand Total (कुल राशि / మొత్తం) over subtotals or tax amounts.
            ${if (hintOcrText.isNotBlank()) "Auxiliary on-device OCR hint (may contain errors, trust the image over this):\n${hintOcrText.take(1200)}" else ""}
        """.trimIndent()

        val partsJson = buildJsonArray {
            add(buildJsonObject { put("text", prompt) })
            encodedImages.forEach { b64 ->
                add(
                    buildJsonObject {
                        put(
                            "inline_data",
                            buildJsonObject {
                                put("mime_type", "image/jpeg")
                                put("data", b64)
                            }
                        )
                    }
                )
            }
        }

        val body = buildJsonObject {
            put(
                "contents",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put("parts", partsJson)
                        }
                    )
                }
            )
            put(
                "generationConfig",
                buildJsonObject {
                    put("responseMimeType", "application/json")
                    put("temperature", 0.1)
                }
            )
        }.toString()

        val responseText = callGeminiVision(body, cleanKey) ?: return@withContext null
        val dto = runCatching {
            json.decodeFromString<GeminiBillDto>(stripJsonFences(responseText))
        }.getOrNull() ?: return@withContext null

        val cleanGstin = dto.gstin?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", true) }
            ?.let { GstinEngine.normalize(it) }
            ?.takeIf { it.length == 15 }
        val gstinValid = cleanGstin != null && GstinEngine.validate(cleanGstin).valid

        val cleanDate = dto.purchaseDate?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", true) }
            ?.let { DateUtilsIst.normalizeDateInput(it) }

        val amountPaise = dto.amountRupees?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("null", true) }
            ?.let { MoneyFormat.rupeesToPaise(it) }
            ?.takeIf { it > 0L }

        val category = runCatching {
            val rawCat = dto.category?.trim()?.uppercase().orEmpty()
            AssetCategory.entries.firstOrNull { it.name == rawCat } ?: AssetCategory.OTHER
        }.getOrDefault(AssetCategory.OTHER)

        val productName = cleanStr(dto.productName)
        val brand = cleanStr(dto.brand)
        val seller = cleanStr(dto.sellerName)
        val invoiceNo = cleanStr(dto.invoiceNumber)?.uppercase()
        val serial = cleanStr(dto.serialNumber)?.uppercase()
        val warranty = dto.warrantyMonths?.takeIf { it in 1..240 }
        val rawTranscription = cleanStr(dto.rawTranscription).orEmpty()
        val langs = dto.detectedLanguages.map { it.trim() }.filter { it.isNotBlank() }.distinct()

        val filled = buildList {
            if (productName != null) add("Name")
            if (amountPaise != null) add("Price")
            if (cleanDate != null) add("Date")
            if (seller != null) add("Store")
            if (invoiceNo != null) add("Bill #")
            if (cleanGstin != null) add("GST")
            if (brand != null) add("Brand")
            if (serial != null) add("Serial")
            if (warranty != null) add("Warranty")
        }
        val missing = buildList {
            if (productName == null) add("Name")
            if (amountPaise == null) add("Price")
            if (cleanDate == null) add("Date")
            if (seller == null) add("Store")
            if (invoiceNo == null) add("Bill #")
            if (cleanGstin == null) add("GST")
        }

        val coreFound = listOfNotNull(amountPaise, cleanDate, invoiceNo, cleanGstin, seller, productName).size
        val confidence = when {
            !dto.isBill && coreFound <= 1 -> 10
            else -> (30 + coreFound * 12 + (if (gstinValid) 8 else 0)).coerceIn(35, 98)
        }
        val validity = when {
            !dto.isBill && coreFound == 0 && rawTranscription.length < 10 -> BillValidity.NO_TEXT
            !dto.isBill && coreFound <= 1 -> BillValidity.NOT_A_BILL
            coreFound >= 3 || (productName != null && amountPaise != null) -> BillValidity.VALID_BILL
            else -> BillValidity.PARTIAL_BILL
        }

        val tags = buildList {
            if (dto.isHandwritten) add("Handwritten")
            addAll(langs.take(2))
        }.joinToString(" · ")
        val validityMsg = when (validity) {
            BillValidity.VALID_BILL ->
                "AI Deep Scan filled ${filled.size} details" +
                    (if (tags.isNotBlank()) " ($tags)" else "") +
                    ". Please review before saving."
            BillValidity.PARTIAL_BILL ->
                "AI read ${filled.size} details" +
                    (if (missing.isNotEmpty()) ", couldn't confirm: ${missing.take(3).joinToString(", ")}" else "") + "."
            BillValidity.NOT_A_BILL ->
                "This doesn't look like a valid bill or receipt — no clear items, store, date, or total found."
            BillValidity.NO_TEXT ->
                "No readable bill text found. Retake closer in brighter light."
        }

        val parsed = ParsedInvoiceFields(
            productName = productName,
            sellerName = seller,
            brand = brand,
            category = category,
            invoiceNumber = invoiceNo,
            purchaseDate = cleanDate,
            amountPaise = amountPaise,
            warrantyMonths = warranty,
            gstin = cleanGstin,
            gstinValid = gstinValid,
            serialNumber = serial,
            confidence = confidence,
            validity = validity,
            invoiceSignalCount = if (dto.isBill) 4 else 0,
            filledFieldLabels = filled,
            missingFieldLabels = missing,
            validityMessage = validityMsg
        )

        AiBillExtraction(
            parsed = parsed,
            rawTranscription = rawTranscription,
            detectedLanguages = langs,
            isHandwritten = dto.isHandwritten,
            itemSummary = cleanStr(dto.itemSummary)
        )
    }

    private fun cleanStr(raw: String?): String? {
        val t = raw?.trim().orEmpty()
        return if (t.isBlank() || t.equals("null", ignoreCase = true) || t.equals("n/a", ignoreCase = true)) {
            null
        } else t
    }

    private fun encodeBitmapJpegBase64(src: Bitmap): String? {
        return runCatching {
            val longest = max(src.width, src.height)
            val scaled = if (longest > MAX_VISION_EDGE_PX) {
                val ratio = MAX_VISION_EDGE_PX.toFloat() / longest
                Bitmap.createScaledBitmap(
                    src,
                    (src.width * ratio).roundToInt().coerceAtLeast(1),
                    (src.height * ratio).roundToInt().coerceAtLeast(1),
                    true
                )
            } else src
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            if (scaled !== src) scaled.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun callGeminiVision(body: String, apiKey: String): String? {
        for (model in MODELS) {
            val result = runCatching {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 35_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("x-goog-api-key", apiKey)
                }
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use(BufferedReader::readText) }.orEmpty()
                conn.disconnect()
                if (code !in 200..299) return@runCatching null

                val root = json.parseToJsonElement(raw).jsonObject
                val candidates = root["candidates"]?.jsonArray ?: return@runCatching null
                val parts = candidates.firstOrNull()?.jsonObject
                    ?.get("content")?.jsonObject
                    ?.get("parts")?.jsonArray ?: return@runCatching null
                parts.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            }.getOrNull()

            if (!result.isNullOrBlank()) return result
        }
        return null
    }

    private fun stripJsonFences(raw: String): String {
        return raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }
}
