package `in`.billsafe.app.core

import java.time.LocalDate
import java.time.ZoneId

enum class BillValidity {
    VALID_BILL,
    PARTIAL_BILL,
    NO_TEXT,
    NOT_A_BILL
}

data class ParsedInvoiceFields(
    val productName: String? = null,
    val sellerName: String?,
    val brand: String?,
    val category: AssetCategory,
    val invoiceNumber: String?,
    val purchaseDate: String?,
    val amountPaise: Long?,
    val warrantyMonths: Int? = null,
    val gstin: String?,
    val gstinValid: Boolean,
    val serialNumber: String?,
    val confidence: Int,
    val validity: BillValidity = BillValidity.PARTIAL_BILL,
    val invoiceSignalCount: Int = 0,
    val filledFieldLabels: List<String> = emptyList(),
    val missingFieldLabels: List<String> = emptyList(),
    val validityMessage: String = ""
)

object InvoiceParser {
    private val KNOWN_SELLERS = listOf(
        Regex("appario\\s*retail", RegexOption.IGNORE_CASE) to "Appario Retail Private Limited",
        Regex("retail\\s*ez", RegexOption.IGNORE_CASE) to "RetailEZ Private Limited",
        Regex("clicktech\\s*retail", RegexOption.IGNORE_CASE) to "Clicktech Retail Private Limited",
        Regex("darshita\\s*etch", RegexOption.IGNORE_CASE) to "Darshita Etel Private Limited",
        Regex("cocoblu\\s*retail", RegexOption.IGNORE_CASE) to "Cocoblu Retail Limited",
        Regex("e\\s*trade\\s*online", RegexOption.IGNORE_CASE) to "E-Trade Online",
        Regex("(amazon\\.in|amazon\\s+seller\\s+services|\\bamazon\\b)", RegexOption.IGNORE_CASE) to "Amazon India",
        Regex("supercom\\s*net", RegexOption.IGNORE_CASE) to "SuperComNet",
        Regex("omni\\s*tech\\s*retail", RegexOption.IGNORE_CASE) to "OmniTech Retail",
        Regex("consultingrooms", RegexOption.IGNORE_CASE) to "ConsultingRooms",
        Regex("\\bflipkart\\b", RegexOption.IGNORE_CASE) to "Flipkart",
        Regex("(reliance\\s+digital|reliance\\s+retail)", RegexOption.IGNORE_CASE) to "Reliance Digital",
        Regex("(infiniti\\s+retail|\\bcroma\\b)", RegexOption.IGNORE_CASE) to "Croma (Infiniti Retail)",
        Regex("vijay\\s+sales", RegexOption.IGNORE_CASE) to "Vijay Sales",
        Regex("\\bmyntra\\b", RegexOption.IGNORE_CASE) to "Myntra",
        Regex("\\bajio\\b", RegexOption.IGNORE_CASE) to "AJIO",
        Regex("tata\\s*cliq", RegexOption.IGNORE_CASE) to "Tata CLiQ",
        Regex("jio\\s*mart", RegexOption.IGNORE_CASE) to "JioMart",
        Regex("big\\s*basket", RegexOption.IGNORE_CASE) to "BigBasket",
        Regex("\\bblinkit\\b", RegexOption.IGNORE_CASE) to "Blinkit",
        Regex("\\bnykaa\\b", RegexOption.IGNORE_CASE) to "Nykaa",
        Regex("\\bpoorvika\\b", RegexOption.IGNORE_CASE) to "Poorvika Mobiles",
        Regex("\\bsangeetha\\b", RegexOption.IGNORE_CASE) to "Sangeetha Mobiles",
        Regex("pai\\s+international", RegexOption.IGNORE_CASE) to "Pai International",
        Regex("bajaj\\s+electronics", RegexOption.IGNORE_CASE) to "Bajaj Electronics",
        Regex("(apple\\s+india|imagine\\s+store|unicorn\\s+store)", RegexOption.IGNORE_CASE) to "Apple India"
    )

    // Individual brand rules with proper regex grouping so brands never get mislabeled
    private val BRAND_RULES = listOf(
        Triple(Regex("\\bdaikin\\b", RegexOption.IGNORE_CASE), "Daikin", AssetCategory.AC),
        Triple(Regex("\\bvoltas\\s*beko\\b", RegexOption.IGNORE_CASE), "Voltas Beko", AssetCategory.WASHING_MACHINE),
        Triple(Regex("\\bvoltas\\b", RegexOption.IGNORE_CASE), "Voltas", AssetCategory.AC),
        Triple(Regex("\\bblue\\s*star\\b", RegexOption.IGNORE_CASE), "Blue Star", AssetCategory.AC),
        Triple(Regex("\\blloyd\\b", RegexOption.IGNORE_CASE), "Lloyd", AssetCategory.AC),
        Triple(Regex("\\bcarrier\\b", RegexOption.IGNORE_CASE), "Carrier", AssetCategory.AC),
        Triple(Regex("\\bhitachi\\b", RegexOption.IGNORE_CASE), "Hitachi", AssetCategory.AC),
        Triple(Regex("\\bo\\s*general\\b", RegexOption.IGNORE_CASE), "O General", AssetCategory.AC),
        Triple(Regex("\\bpanasonic\\b", RegexOption.IGNORE_CASE), "Panasonic", AssetCategory.AC),
        Triple(Regex("\\blg\\b", RegexOption.IGNORE_CASE), "LG", AssetCategory.AC),
        Triple(Regex("\\bkent\\b", RegexOption.IGNORE_CASE), "Kent", AssetCategory.RO_PURIFIER),
        Triple(Regex("\\blivpure\\b", RegexOption.IGNORE_CASE), "Livpure", AssetCategory.RO_PURIFIER),
        Triple(Regex("\\b(aquaguard|eureka\\s+forbes)\\b", RegexOption.IGNORE_CASE), "Aquaguard", AssetCategory.RO_PURIFIER),
        Triple(Regex("\\b(apple|iphone|macbook|ipad|airpods)\\b", RegexOption.IGNORE_CASE), "Apple", AssetCategory.SMARTPHONE),
        Triple(Regex("\\boneplus\\b", RegexOption.IGNORE_CASE), "OnePlus", AssetCategory.SMARTPHONE),
        Triple(Regex("\\bsamsung\\b", RegexOption.IGNORE_CASE), "Samsung", AssetCategory.SMARTPHONE),
        Triple(Regex("\\bmotorola\\b|\\bmoto\\s+[ge]\\d+", RegexOption.IGNORE_CASE), "Motorola", AssetCategory.SMARTPHONE),
        Triple(Regex("\\bnothing\\s+phone\\b|\\bcmf\\s+by\\s+nothing\\b", RegexOption.IGNORE_CASE), "Nothing", AssetCategory.SMARTPHONE),
        Triple(Regex("\\bgoogle\\s+pixel\\b", RegexOption.IGNORE_CASE), "Google", AssetCategory.SMARTPHONE),
        Triple(Regex("\\brealme\\b", RegexOption.IGNORE_CASE), "Realme", AssetCategory.SMARTPHONE),
        Triple(Regex("\\bvivo\\b", RegexOption.IGNORE_CASE), "Vivo", AssetCategory.SMARTPHONE),
        Triple(Regex("\\boppo\\b", RegexOption.IGNORE_CASE), "Oppo", AssetCategory.SMARTPHONE),
        Triple(Regex("\\biqoo\\b", RegexOption.IGNORE_CASE), "iQOO", AssetCategory.SMARTPHONE),
        Triple(Regex("\\bxiaomi\\b", RegexOption.IGNORE_CASE), "Xiaomi", AssetCategory.SMARTPHONE),
        Triple(Regex("\\bredmi\\b", RegexOption.IGNORE_CASE), "Redmi", AssetCategory.SMARTPHONE),
        Triple(Regex("\\bpoco\\b", RegexOption.IGNORE_CASE), "Poco", AssetCategory.SMARTPHONE),
        Triple(Regex("\\bdell\\b", RegexOption.IGNORE_CASE), "Dell", AssetCategory.LAPTOP),
        Triple(Regex("\\b(h\\.?p\\.?|hewlett\\s*packard)\\b", RegexOption.IGNORE_CASE), "HP", AssetCategory.LAPTOP),
        Triple(Regex("\\b(lenovo|thinkpad|ideapad)\\b", RegexOption.IGNORE_CASE), "Lenovo", AssetCategory.LAPTOP),
        Triple(Regex("\\basus\\b", RegexOption.IGNORE_CASE), "ASUS", AssetCategory.LAPTOP),
        Triple(Regex("\\bacer\\b", RegexOption.IGNORE_CASE), "Acer", AssetCategory.LAPTOP),
        Triple(Regex("\\bmsi\\b", RegexOption.IGNORE_CASE), "MSI", AssetCategory.LAPTOP),
        Triple(Regex("\\bwhirlpool\\b", RegexOption.IGNORE_CASE), "Whirlpool", AssetCategory.WASHING_MACHINE),
        Triple(Regex("\\bifb\\b", RegexOption.IGNORE_CASE), "IFB", AssetCategory.WASHING_MACHINE),
        Triple(Regex("\\bbosch\\b", RegexOption.IGNORE_CASE), "Bosch", AssetCategory.WASHING_MACHINE),
        Triple(Regex("\\bsiemens\\b", RegexOption.IGNORE_CASE), "Siemens", AssetCategory.WASHING_MACHINE),
        Triple(Regex("\\bgodrej\\b", RegexOption.IGNORE_CASE), "Godrej", AssetCategory.REFRIGERATOR),
        Triple(Regex("\\bliebherr\\b", RegexOption.IGNORE_CASE), "Liebherr", AssetCategory.REFRIGERATOR),
        Triple(Regex("\\bhaier\\b", RegexOption.IGNORE_CASE), "Haier", AssetCategory.REFRIGERATOR),
        Triple(Regex("\\bsony\\b", RegexOption.IGNORE_CASE), "Sony", AssetCategory.TV),
        Triple(Regex("\\btcl\\b", RegexOption.IGNORE_CASE), "TCL", AssetCategory.TV),
        Triple(Regex("\\bhisense\\b", RegexOption.IGNORE_CASE), "Hisense", AssetCategory.TV),
        Triple(Regex("\\bjbl\\b", RegexOption.IGNORE_CASE), "JBL", AssetCategory.AUDIO),
        Triple(Regex("\\bboat\\b", RegexOption.IGNORE_CASE), "boAt", AssetCategory.AUDIO),
        Triple(Regex("\\bsennheiser\\b", RegexOption.IGNORE_CASE), "Sennheiser", AssetCategory.AUDIO),
        Triple(Regex("\\bbose\\b", RegexOption.IGNORE_CASE), "Bose", AssetCategory.AUDIO),
        Triple(Regex("\\bdyson\\b", RegexOption.IGNORE_CASE), "Dyson", AssetCategory.OTHER),
        Triple(Regex("\\bphilips\\b", RegexOption.IGNORE_CASE), "Philips", AssetCategory.OTHER),
        Triple(Regex("\\bluminous\\b", RegexOption.IGNORE_CASE), "Luminous", AssetCategory.INVERTER_BATTERY),
        Triple(Regex("\\bmicrotek\\b", RegexOption.IGNORE_CASE), "Microtek", AssetCategory.INVERTER_BATTERY),
        Triple(Regex("\\bv\\s*-?\\s*guard\\b", RegexOption.IGNORE_CASE), "V-Guard", AssetCategory.INVERTER_BATTERY),
        Triple(Regex("\\bexide\\b", RegexOption.IGNORE_CASE), "Exide", AssetCategory.INVERTER_BATTERY),
        Triple(Regex("\\bamaron\\b", RegexOption.IGNORE_CASE), "Amaron", AssetCategory.INVERTER_BATTERY),
        Triple(Regex("\\bmrf\\b", RegexOption.IGNORE_CASE), "MRF", AssetCategory.TYRES),
        Triple(Regex("\\bceat\\b", RegexOption.IGNORE_CASE), "CEAT", AssetCategory.TYRES),
        Triple(Regex("\\bapollo\\s+tyres?\\b", RegexOption.IGNORE_CASE), "Apollo Tyres", AssetCategory.TYRES),
        Triple(Regex("\\bbridgestone\\b", RegexOption.IGNORE_CASE), "Bridgestone", AssetCategory.TYRES),
        Triple(Regex("\\bgoodyear\\b", RegexOption.IGNORE_CASE), "Goodyear", AssetCategory.TYRES),
        Triple(Regex("\\bjk\\s*tyres?\\b", RegexOption.IGNORE_CASE), "JK Tyre", AssetCategory.TYRES),
        Triple(Regex("\\bmichelin\\b", RegexOption.IGNORE_CASE), "Michelin", AssetCategory.TYRES),
        Triple(Regex("\\bao\\s*smith\\b", RegexOption.IGNORE_CASE), "AO Smith", AssetCategory.WATER_HEATER),
        Triple(Regex("\\bracold\\b", RegexOption.IGNORE_CASE), "Racold", AssetCategory.WATER_HEATER),
        Triple(Regex("\\bhavells\\b", RegexOption.IGNORE_CASE), "Havells", AssetCategory.WATER_HEATER),
        Triple(Regex("\\bcrompton\\b", RegexOption.IGNORE_CASE), "Crompton", AssetCategory.WATER_HEATER),
        Triple(Regex("\\bbajaj\\b", RegexOption.IGNORE_CASE), "Bajaj", AssetCategory.WATER_HEATER),
        Triple(Regex("\\broyal\\s+enfield\\b", RegexOption.IGNORE_CASE), "Royal Enfield", AssetCategory.VEHICLE),
        Triple(Regex("\\bhonda\\b", RegexOption.IGNORE_CASE), "Honda", AssetCategory.VEHICLE),
        Triple(Regex("\\bhero\\b", RegexOption.IGNORE_CASE), "Hero", AssetCategory.VEHICLE),
        Triple(Regex("\\btvs\\b", RegexOption.IGNORE_CASE), "TVS", AssetCategory.VEHICLE),
        Triple(Regex("\\bmaruti\\b", RegexOption.IGNORE_CASE), "Maruti Suzuki", AssetCategory.VEHICLE),
        Triple(Regex("\\bhyundai\\b", RegexOption.IGNORE_CASE), "Hyundai", AssetCategory.VEHICLE)
    )

    private val MONTH_MAP = mapOf(
        "jan" to 1, "january" to 1,
        "feb" to 2, "february" to 2,
        "mar" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "may" to 5,
        "jun" to 6, "june" to 6,
        "jul" to 7, "july" to 7,
        "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "dec" to 12, "december" to 12
    )

    private val INVOICE_KEYWORDS = listOf(
        Regex("\\btax\\s+invoice\\b", RegexOption.IGNORE_CASE),
        Regex("\\binvoice\\b", RegexOption.IGNORE_CASE),
        Regex("\\breceipt\\b", RegexOption.IGNORE_CASE),
        Regex("\\bcash\\s*memo\\b|\\bestimate\\b|\\bquotation\\b", RegexOption.IGNORE_CASE),
        Regex("\\bbill\\s*(?:no|number|date|amount|of\\s+supply)\\b", RegexOption.IGNORE_CASE),
        Regex("\\bgstin\\b|\\bgst\\s*(?:no|reg|in)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(?:cgst|sgst|igst|utgst)\\b", RegexOption.IGNORE_CASE),
        Regex("\\bhsn\\b|\\bsac\\b", RegexOption.IGNORE_CASE),
        Regex("\\bsold\\s+by\\b|\\bbilled\\s+to\\b|\\bshipped\\s+to\\b", RegexOption.IGNORE_CASE),
        Regex("\\border\\s*(?:id|no|number|date)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(?:grand\\s+total|net\\s+payable|amount\\s+payable|sub\\s*-?\\s*total|total\\s+amount|amt)\\b", RegexOption.IGNORE_CASE),
        Regex("\\bm\\.?r\\.?p\\.?\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(?:qty|quantity|unit\\s+price|taxable\\s+value|rate)\\b", RegexOption.IGNORE_CASE),
        Regex("\\bwarranty\\b", RegexOption.IGNORE_CASE),
        Regex("₹|\\brs\\.?\\s*\\d|\\binr\\s*\\d|\\d\\s*/-", RegexOption.IGNORE_CASE),
        // Hindi / Devanagari bill keywords
        Regex("बिल|रसीद|कैश\\s*मेमो|कुल|योग|राशि|दिनांक|तारीख|रुपये|रु\\.?|जीएसटी|वारंटी|बीजक|विक्रेता|ग्राहक|मूल्य|दर"),
        // Telugu bill keywords
        Regex("బిల్లు|బిల్ల|రసీదు|మొత్తం|తేదీ|రూపాయలు|రూ\\.?|జీఎస్టీ|వారంటీ|నగదు|సంఖ్య|వివరములు|ధర|ఖరీదు|కొనుగోలు")
    )

    private val NON_PRODUCT_LINE = Regex(
        "(?i)\\b(tax\\s+invoice|sold\\s+by|billing\\s+address|shipping\\s+address|gstin|pan\\s+no|cin\\s+no|state/ut|place\\s+of\\s+(?:supply|delivery)|hsn|cgst|sgst|igst|subtotal|grand\\s+total|amount\\s+in\\s+words|authorized\\s+signatory|registered\\s+office|customer\\s+care|terms\\s+and\\s+conditions|thank\\s+you|page\\s+\\d|declaration|original\\s+for\\s+recipient|order\\s+id|invoice\\s+(?:no|number|date)|irn|ack\\s+no)\\b|कुल\\s*राशि|दिनांक|జీఎస్టీ|మొత్తం|ధన్యవాదములు"
    )

    private val PRODUCT_SPEC_REGEX = Regex(
        "(?i)\\b(ton|star|split\\s*ac|window\\s*ac|inverter|refrigerator|fridge|washing\\s+machine|front\\s+load|top\\s+load|litre|liter|ltr|\\d+\\s*l\\b|geyser|water\\s+heater|purifier|tv|oled|qled|led|4k|uhd|inch|smart\\s*phone|mobile|5g|gb|tb|ram|ssd|laptop|notebook|macbook|iphone|ipad|tablet|battery|ah|tyre|tire|microwave|otg|headphone|earbud|airpods|soundbar|speaker)\\b"
    )

    /** Normalizes Devanagari (०-९) and Telugu (౦-౯) numerals to ASCII digits (0-9). */
    fun normalizeIndicDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val mapped = when (ch) {
                in '\u0966'..'\u096F' -> ('0'.code + (ch.code - '\u0966'.code)).toChar() // Devanagari ०-९
                in '\u0C66'..'\u0C6F' -> ('0'.code + (ch.code - '\u0C66'.code)).toChar() // Telugu ౦-౯
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
    }

    /** Detects which scripts appear in OCR text (English, Hindi, Telugu). */
    fun detectScripts(text: String): List<String> = buildList {
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        val hasTelugu = text.any { it in '\u0C00'..'\u0C7F' }
        val hasLatin = text.any { (it in 'A'..'Z') || (it in 'a'..'z') }
        if (hasTelugu) add("Telugu")
        if (hasDevanagari) add("Hindi")
        if (hasLatin) add("English")
    }

    /** Merges on-device OCR fields with Gemini Vision extraction, keeping verified GSTIN checksums. */
    fun mergeParsed(onDevice: ParsedInvoiceFields, ai: ParsedInvoiceFields): ParsedInvoiceFields {
        val useAiGstin = ai.gstin != null && (ai.gstinValid || !onDevice.gstinValid)
        val mergedGstin = if (useAiGstin) ai.gstin else onDevice.gstin ?: ai.gstin
        val mergedGstinValid = if (mergedGstin != null) {
            GstinEngine.validate(mergedGstin).valid
        } else false

        val mergedName = ai.productName ?: onDevice.productName
        val mergedSeller = ai.sellerName ?: onDevice.sellerName
        val mergedBrand = ai.brand ?: onDevice.brand
        val mergedCat = if (ai.category != AssetCategory.OTHER) ai.category else onDevice.category
        val mergedInv = ai.invoiceNumber ?: onDevice.invoiceNumber
        val mergedDate = ai.purchaseDate ?: onDevice.purchaseDate
        val mergedAmount = ai.amountPaise ?: onDevice.amountPaise
        val mergedWarranty = ai.warrantyMonths ?: onDevice.warrantyMonths
        val mergedSerial = ai.serialNumber ?: onDevice.serialNumber

        val filled = buildList {
            if (mergedName != null) add("Name")
            if (mergedAmount != null) add("Price")
            if (mergedDate != null) add("Date")
            if (mergedSeller != null) add("Store")
            if (mergedInv != null) add("Bill #")
            if (mergedGstin != null) add("GST")
            if (mergedBrand != null) add("Brand")
            if (mergedSerial != null) add("Serial")
            if (mergedWarranty != null) add("Warranty")
        }
        val missing = buildList {
            if (mergedName == null) add("Name")
            if (mergedAmount == null) add("Price")
            if (mergedDate == null) add("Date")
            if (mergedSeller == null) add("Store")
            if (mergedInv == null) add("Bill #")
            if (mergedGstin == null) add("GST")
        }
        val bestValidity = when {
            ai.validity == BillValidity.VALID_BILL || onDevice.validity == BillValidity.VALID_BILL -> BillValidity.VALID_BILL
            ai.validity == BillValidity.PARTIAL_BILL || onDevice.validity == BillValidity.PARTIAL_BILL -> BillValidity.PARTIAL_BILL
            ai.validity == BillValidity.NOT_A_BILL -> BillValidity.NOT_A_BILL
            else -> onDevice.validity
        }
        return ParsedInvoiceFields(
            productName = mergedName,
            sellerName = mergedSeller,
            brand = mergedBrand,
            category = mergedCat,
            invoiceNumber = mergedInv,
            purchaseDate = mergedDate,
            amountPaise = mergedAmount,
            warrantyMonths = mergedWarranty,
            gstin = mergedGstin,
            gstinValid = mergedGstinValid,
            serialNumber = mergedSerial,
            confidence = maxOf(ai.confidence, onDevice.confidence),
            validity = bestValidity,
            invoiceSignalCount = maxOf(ai.invoiceSignalCount, onDevice.invoiceSignalCount),
            filledFieldLabels = filled,
            missingFieldLabels = missing,
            validityMessage = ai.validityMessage.ifBlank { onDevice.validityMessage }
        )
    }

    /** Clean common OCR artifacts & normalize Indic numerals before regex extraction. */
    fun cleanOcrText(rawText: String): String {
        return normalizeIndicDigits(rawText)
            .replace("\uFEFF", "")
            .replace("\u200B", "")
            .replace("\u00A0", " ")
            .replace("ﬁ", "fi")
            .replace("ﬂ", "fl")
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('“', '"')
            .replace('”', '"')
            .replace('–', '-')
            .replace('—', '-')
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            // Normalize broken rupee markers like "Rs ." or "R s."
            .replace(Regex("(?i)\\bR\\s*s\\s*\\.?"), "Rs.")
            .replace(Regex("रु\\s*\\.?"), "Rs.")
            .replace(Regex("రూ\\s*\\.?"), "Rs.")
            .replace(Regex("[ \\t]{2,}"), "  ")
            .lineSequence()
            .map { it.trimEnd() }
            .joinToString("\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun inferCategory(text: String, fallback: AssetCategory): AssetCategory = when {
        Regex("\\b(macbook|laptop|notebook|thinkpad|ideapad|ultrabook)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.LAPTOP
        Regex("\\b(ipad|tablet|galaxy\\s+tab)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.TABLET
        Regex("\\b(iphone|smartphone|mobile\\s+phone|5g\\s+phone|handset|imei)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.SMARTPHONE
        Regex("\\b(split\\s*ac|window\\s*ac|air\\s+conditioner|1\\.5\\s*ton|1\\.0\\s*ton|2\\.0\\s*ton|1\\s*ton|2\\s*ton)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.AC
        Regex("\\b(ro\\s+purifier|water\\s+purifier|aquaguard|uv\\+?\\s*ro)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.RO_PURIFIER
        Regex("\\b(refrigerator|fridge|double\\s+door|single\\s+door|side\\s+by\\s+side)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.REFRIGERATOR
        Regex("\\b(washing\\s+machine|front\\s+load|top\\s+load|washer\\s+dryer)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.WASHING_MACHINE
        Regex("\\b(geyser|water\\s+heater|storage\\s+heater|instant\\s+heater)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.WATER_HEATER
        Regex("\\b(led\\s*tv|oled\\s*tv|qled|smart\\s*tv|television|uhd\\s*tv)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.TV
        Regex("\\b(inverter|tubular\\s+battery|ups\\s+battery)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.INVERTER_BATTERY
        Regex("\\b(tyre|tire|radial\\s+tyre)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.TYRES
        Regex("\\b(microwave|otg|convection\\s+oven)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.MICROWAVE
        Regex("\\b(headphone|earbud|airpods|soundbar|speaker|tws)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.AUDIO
        Regex("\\b(motorcycle|scooter|car|hatchback|sedan|suv|chassis\\s*no|engine\\s*no)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) -> AssetCategory.VEHICLE
        else -> fallback
    }

    private fun safeIso(year: Int, month: Int, day: Int): String? {
        val local = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
        val maxFuture = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(2)
        if (year < 2000 || local.isAfter(maxFuture)) return null
        return local.toString()
    }

    private fun fixNumericOcr(token: String): String {
        return token
            .replace('O', '0').replace('o', '0').replace('Q', '0').replace('D', '0')
            .replace('I', '1').replace('l', '1').replace('|', '1')
            .replace('S', '5').replace('s', '5')
            .replace('B', '8')
    }

    /**
     * Repairs typical OCR digit/letter confusions in the 15-char Indian GSTIN layout:
     * [0..1] state digits | [2..6] alpha | [7..10] digits | [11] alpha | [12] alnum | [13] Z | [14] check
     * Only trusts a repaired GSTIN if its mod-36 checksum passes strictly!
     */
    private fun tryRepairGstin(raw: String): String? {
        val s = raw.uppercase().filter { it.isLetterOrDigit() }
        if (s.length != 15) return null
        if (GstinEngine.validate(s).valid) return s

        val chars = s.toCharArray()
        fun toDigit(c: Char) = when (c) {
            'O', 'Q', 'D' -> '0'
            'I', 'L' -> '1'
            'Z' -> '2'
            'S' -> '5'
            'G' -> '6'
            'B' -> '8'
            else -> c
        }
        fun toAlpha(c: Char) = when (c) {
            '0' -> 'O'
            '1' -> 'I'
            '2' -> 'Z'
            '5' -> 'S'
            '6' -> 'G'
            '8' -> 'B'
            else -> c
        }

        for (i in 0..1) chars[i] = toDigit(chars[i])
        for (i in 2..6) chars[i] = toAlpha(chars[i])
        for (i in 7..10) chars[i] = toDigit(chars[i])
        chars[11] = toAlpha(chars[11])
        chars[13] = 'Z'
        val repaired = String(chars)
        return if (GstinEngine.validate(repaired).valid) repaired else null
    }

    private fun parseIndianDate(raw: String): String? {
        val fixed = raw.replace(Regex("(?<=\\d)[OlI](?=\\d)"), "0")
            .replace(Regex("2[Oo](\\d{2})"), "20$1")

        Regex("\\b(20\\d{2})[-/.\\s](\\d{1,2})[-/.\\s](\\d{1,2})\\b").find(fixed)?.let { m ->
            val y = m.groupValues[1].toIntOrNull() ?: return@let
            val mo = m.groupValues[2].toIntOrNull() ?: return@let
            val d = m.groupValues[3].toIntOrNull() ?: return@let
            safeIso(y, mo, d)?.let { return it }
        }
        Regex("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](20\\d{2})\\b").find(fixed)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@let
            val mo = m.groupValues[2].toIntOrNull() ?: return@let
            val y = m.groupValues[3].toIntOrNull() ?: return@let
            safeIso(y, mo, d)?.let { return it }
        }
        Regex("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{2})\\b").find(fixed)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@let
            val mo = m.groupValues[2].toIntOrNull() ?: return@let
            val y = 2000 + (m.groupValues[3].toIntOrNull() ?: return@let)
            safeIso(y, mo, d)?.let { return it }
        }
        Regex("\\b(\\d{1,2})[\\s,\\-']+([A-Za-z]{3,9})[\\s,\\-']+(20\\d{2})\\b").find(fixed)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@let
            val mo = MONTH_MAP[m.groupValues[2].lowercase()] ?: return@let
            val y = m.groupValues[3].toIntOrNull() ?: return@let
            safeIso(y, mo, d)?.let { return it }
        }
        Regex("\\b([A-Za-z]{3,9})[\\s,\\-']+(\\d{1,2})[\\s,\\-']+(20\\d{2})\\b").find(fixed)?.let { m ->
            val mo = MONTH_MAP[m.groupValues[1].lowercase()] ?: return@let
            val d = m.groupValues[2].toIntOrNull() ?: return@let
            val y = m.groupValues[3].toIntOrNull() ?: return@let
            safeIso(y, mo, d)?.let { return it }
        }
        return null
    }

    private fun parseOcrAmountPaise(rawNumber: String): Long {
        var cleaned = rawNumber.trim()
            .replace(Regex("/-\\s*$"), "")
            .replace(" ", "")
        // Handle OCR turning decimal point into comma at end: 39,990,00 -> 39,990.00
        cleaned = cleaned.replace(Regex(",(\\d{2})$"), ".$1")
        // Fix letters inside numeric amount
        cleaned = fixNumericOcr(cleaned)
        return MoneyFormat.rupeesToPaise(cleaned)
    }

    private fun extractWarrantyMonths(text: String): Int? {
        Regex("\\b(\\d{1,2})\\s*(?:year|years|yr|yrs|साल|वर्ष|సంవత్సర[ా-్]*)\\s*(?:comprehensive\\s+|standard\\s+|manufacturer\\s+|brand\\s+)?(?:warranty|वारंटी|వారంటీ)?\\b", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { y ->
                if (y in 1..10 && Regex("warranty|वारंटी|వారంటీ", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
                    return y * 12
                }
            }
        Regex("(?:warranty|वारंटी|వారంటీ)\\s*[:\\-=]?\\s*(\\d{1,2})\\s*(?:year|years|yr|yrs|साल|वर्ष|సంవత్సర[ా-్]*)", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { y ->
                if (y in 1..10) return y * 12
            }
        Regex("\\b(\\d{1,3})\\s*(?:month|months|mo|mos|महीने|माह|నెల[ా-్]*)\\s*(?:warranty|वारंटी|వారంటీ)\\b", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { m ->
                if (m in 3..120) return m
            }
        Regex("(?:warranty|वारंटी|వారంటీ)\\s*[:\\-=]?\\s*(\\d{1,3})\\s*(?:month|months|mo|mos|महीने|माह|నెల[ా-్]*)", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { m ->
                if (m in 3..120) return m
            }
        return null
    }

    private fun extractProductName(text: String, brand: String?, category: AssetCategory): String? {
        val lines = text.lineSequence().map { it.trim() }.filter { it.length in 6..90 }.toList()
        val brandRegex = brand?.let { Regex("\\b${Regex.escape(it)}\\b", RegexOption.IGNORE_CASE) }

        val candidates = lines.filter { line ->
            !NON_PRODUCT_LINE.containsMatchIn(line) &&
                !Regex("^[\\d\\s,./₹:|\\-]+$").matches(line) &&
                (
                    (brandRegex != null && brandRegex.containsMatchIn(line) && PRODUCT_SPEC_REGEX.containsMatchIn(line)) ||
                        (brandRegex != null && brandRegex.containsMatchIn(line) && line.split(" ").size in 2..12) ||
                        PRODUCT_SPEC_REGEX.containsMatchIn(line)
                    )
        }

        val best = candidates.firstOrNull { brandRegex != null && brandRegex.containsMatchIn(it) && PRODUCT_SPEC_REGEX.containsMatchIn(it) }
            ?: candidates.firstOrNull { brandRegex != null && brandRegex.containsMatchIn(it) }
            ?: candidates.firstOrNull()

        if (best != null) {
            val cleaned = best
                .replace(Regex("\\s*\\|\\s*.*$"), "")
                .replace(Regex("\\s+(?:qty|rate|taxable|cgst|sgst|igst|hsn|₹|rs\\.?).*$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("^\\d+\\s*[.)]\\s*"), "")
                .replace(Regex("\\s{2,}"), " ")
                .trim(' ', '-', ':', '|', ',')
            if (cleaned.length >= 4) return cleaned.take(64)
        }

        if (brand != null && category != AssetCategory.OTHER) {
            return "$brand ${category.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }}"
        }
        return null
    }

    fun parse(rawText: String): ParsedInvoiceFields {
        val text = cleanOcrText(rawText)
        val alphaNumLen = text.count { it.isLetterOrDigit() }

        if (alphaNumLen < 8) {
            return ParsedInvoiceFields(
                productName = null,
                sellerName = null,
                brand = null,
                category = AssetCategory.OTHER,
                invoiceNumber = null,
                purchaseDate = null,
                amountPaise = null,
                warrantyMonths = null,
                gstin = null,
                gstinValid = false,
                serialNumber = null,
                confidence = 0,
                validity = BillValidity.NO_TEXT,
                invoiceSignalCount = 0,
                filledFieldLabels = emptyList(),
                missingFieldLabels = listOf("Name", "Price", "Date", "Store", "Bill #", "GST"),
                validityMessage = "No readable text found. Retake the photo in brighter light, keep it flat, or rotate it."
            )
        }

        // 1. GSTIN (prefer checksum-valid match, including OCR-repaired candidates!)
        var gstin: String? = null
        var gstinValid = false
        val gstCandidates = buildList {
            Regex("\\b[0-9A-Za-z]{15}\\b").findAll(text).forEach { add(it.value) }
            // Also handle OCR splitting a GSTIN with a space: e.g. "29AABCA 1234F1Z5"
            Regex("gstin\\s*[:\\-]?\\s*([0-9A-Za-z\\s]{15,19})", RegexOption.IGNORE_CASE)
                .findAll(text).forEach { add(it.groupValues[1].replace(Regex("\\s+"), "")) }
        }
        for (rawCand in gstCandidates) {
            val repaired = tryRepairGstin(rawCand)
            if (repaired != null) {
                gstin = repaired
                gstinValid = true
                break
            }
            val norm = GstinEngine.normalize(rawCand)
            if (gstin == null && norm.length == 15 && GstinEngine.validate(norm).formatValid) {
                gstin = norm
            }
        }

        // 2. Seller
        var sellerName = KNOWN_SELLERS.firstOrNull { it.first.containsMatchIn(text) }?.second
        if (sellerName == null) {
            Regex("(?:sold\\s+by|seller|merchant|retailer|store)\\s*[:\\-]?\\s*([A-Za-z0-9 &.,()'-]{3,60})", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)
                ?.lineSequence()?.firstOrNull()
                ?.replace(Regex("\\s*\\|.*$"), "")
                ?.trim()
                ?.takeIf { it.length >= 3 && !Regex("(?i)^(gstin|pan|address|signature)$").matches(it) }
                ?.let { sellerName = it }
        }

        // 3. Brand & Category
        var brand: String? = null
        var category = AssetCategory.OTHER
        for ((regex, bName, bCat) in BRAND_RULES) {
            if (regex.containsMatchIn(text)) {
                brand = bName
                category = bCat
                break
            }
        }
        category = inferCategory(text, category)

        // 4. Invoice / Bill / Order number (English + Hindi + Telugu + handwritten separators)
        var invoiceNumber: String? = null
        val invPatterns = listOf(
            Regex("tax\\s+invoice\\s*(?:no|number|#)\\s*[:.\\-=]?\\s*([A-Z0-9][A-Z0-9\\-/]{1,32})", RegexOption.IGNORE_CASE),
            Regex("invoice\\s*(?:no|number|#|id)\\s*[:.\\-=]?\\s*([A-Z0-9][A-Z0-9\\-/]{1,32})", RegexOption.IGNORE_CASE),
            Regex("\\binv\\s*(?:no|#)\\s*[:.\\-=]?\\s*([A-Z0-9][A-Z0-9\\-/]{1,32})", RegexOption.IGNORE_CASE),
            Regex("bill\\s*(?:no|number|#)\\s*[:.\\-=]?\\s*([A-Z0-9][A-Z0-9\\-/]{1,32})", RegexOption.IGNORE_CASE),
            Regex("receipt\\s*(?:no|number|#)\\s*[:.\\-=]?\\s*([A-Z0-9][A-Z0-9\\-/]{1,32})", RegexOption.IGNORE_CASE),
            Regex("(?:बिल|रसीद|బీజక|బిల్లు|రసీదు)\\s*(?:सं|संख्या|नं|నెం|నం|సంఖ్య|no)?\\s*[:.\\-=]?\\s*([A-Z0-9][A-Z0-9\\-/]{1,32})", RegexOption.IGNORE_CASE),
            Regex("order\\s*(?:id|no|number|#)\\s*[:.\\-=]?\\s*([A-Z0-9][A-Z0-9\\-/]{4,32})", RegexOption.IGNORE_CASE)
        )
        for (pat in invPatterns) {
            val cand = pat.find(text)?.groupValues?.getOrNull(1)?.trim() ?: continue
            if (!Regex("^(date|amount|total|gstin|details|copy|value)$", RegexOption.IGNORE_CASE).matches(cand)) {
                invoiceNumber = cand.uppercase()
                break
            }
        }

        // 5. Purchase date (prioritize labeled English/Hindi/Telugu dates!)
        val labeledDate = Regex("(?:invoice|order|bill|purchase|receipt|दिनांक|तारीख|తేదీ)\\s*(?:date)?\\s*[:\\-=]?\\s*([^\\n|]{6,28})", RegexOption.IGNORE_CASE)
            .findAll(text)
            .mapNotNull { parseIndianDate(it.groupValues[1]) }
            .firstOrNull()
        val purchaseDate = labeledDate ?: parseIndianDate(text)

        // 6. Total amount (INR) — English, Hindi, Telugu & handwritten cash-memo totals
        var amountPaise: Long? = null
        val labeledAmountPatterns = listOf(
            Regex("(?:grand\\s+total|net\\s+payable|amount\\s+payable|total\\s+payable|final\\s+amount|invoice\\s+total|total\\s+amount|bill\\s+total|total\\s+price|amount\\s+paid|कुल\\s*(?:राशि|योग|रकम|मूल्य)|మొత్తం\\s*(?:ధర|రూపాయలు|మొత్తం)?)\\s*(?:\\(.*?\\))?\\s*[:\\-|=]?\\s*(?:rs\\.?|inr|₹)?\\s*([0-9OIl][0-9OIl,\\s]{0,14}(?:[.,]\\d{1,2})?(?:/-)?)", RegexOption.IGNORE_CASE),
            Regex("(?:^|\\s)(?:total|amt|amount|कुल|योग|మొత్తం)\\s*[:\\-|=]\\s*(?:rs\\.?|inr|₹)?\\s*([0-9OIl][0-9OIl,\\s]{0,14}(?:[.,]\\d{1,2})?(?:/-)?)", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
        )
        for (pat in labeledAmountPatterns) {
            val values = pat.findAll(text)
                .map { parseOcrAmountPaise(it.groupValues[1]) }
                .filter { it in 10_00L..500_000_000L } // ₹10 to ₹50 lakh
                .toList()
            if (values.isNotEmpty()) {
                amountPaise = values.last() // Grand Total sits at the bottom of the bill
                break
            }
        }
        if (amountPaise == null) {
            val fallbackValues = Regex("(?:₹|rs\\.?|inr)\\s*([0-9OIl][0-9OIl,]{1,12}(?:\\.\\d{1,2})?)", RegexOption.IGNORE_CASE)
                .findAll(text)
                .map { parseOcrAmountPaise(it.groupValues[1]) }
                .filter { it in 10_000L..500_000_000L } // ₹100 to ₹50 lakh to avoid grabbing small GST fees
                .toList()
            if (fallbackValues.isNotEmpty()) {
                amountPaise = fallbackValues.maxOrNull()
            }
        }
        // Handwritten cash-memo fallback: "2450/-"
        if (amountPaise == null) {
            val slashValues = Regex("\\b([1-9][0-9,]{1,9})\\s*/-").findAll(text)
                .map { parseOcrAmountPaise(it.groupValues[1]) }
                .filter { it in 10_00L..500_000_000L }
                .toList()
            if (slashValues.isNotEmpty()) {
                amountPaise = slashValues.maxOrNull()
            }
        }

        // 7. Serial / IMEI
        val serialNumber = Regex(
            "(?:serial\\s*(?:no|number)|s/n|sr\\.?\\s*no|imei(?:\\s*1|\\s*no)?)\\s*[:.\\-#]?\\s*([A-Z0-9][A-Z0-9\\-]{5,24})",
            RegexOption.IGNORE_CASE
        ).find(text)?.groupValues?.getOrNull(1)?.trim()?.uppercase()

        // 8. Warranty months & product name
        val warrantyMonths = extractWarrantyMonths(text)
        val productName = extractProductName(text, brand, category)

        // 9. Invoice signal check (distinguish real bills from random photos/text!)
        val invoiceSignalCount = INVOICE_KEYWORDS.count { it.containsMatchIn(text) }

        val filled = buildList {
            if (productName != null) add("Name")
            if (amountPaise != null) add("Price")
            if (purchaseDate != null) add("Date")
            if (sellerName != null) add("Store")
            if (invoiceNumber != null) add("Bill #")
            if (gstin != null) add("GST")
            if (brand != null) add("Brand")
            if (serialNumber != null) add("Serial")
            if (warrantyMonths != null) add("Warranty")
        }
        val missing = buildList {
            if (productName == null) add("Name")
            if (amountPaise == null) add("Price")
            if (purchaseDate == null) add("Date")
            if (sellerName == null) add("Store")
            if (invoiceNumber == null) add("Bill #")
            if (gstin == null) add("GST")
        }

        val coreFound = listOfNotNull(amountPaise, purchaseDate, invoiceNumber, gstin, sellerName).size

        var confidence = 0
        if (gstin != null) confidence += if (gstinValid) 25 else 10
        if (invoiceNumber != null) confidence += 20
        if (purchaseDate != null) confidence += 20
        if (amountPaise != null) confidence += 20
        if (sellerName != null) confidence += 10
        if (brand != null) confidence += 5
        if (warrantyMonths != null) confidence += 3
        if (productName != null) confidence += 2
        confidence = confidence.coerceAtMost(100)

        val validity = when {
            invoiceSignalCount == 0 && coreFound <= 1 -> BillValidity.NOT_A_BILL
            invoiceSignalCount <= 1 && coreFound == 0 -> BillValidity.NOT_A_BILL
            confidence >= 60 && coreFound >= 3 -> BillValidity.VALID_BILL
            else -> BillValidity.PARTIAL_BILL
        }

        val validityMessage = when (validity) {
            BillValidity.VALID_BILL -> "Auto-filled ${filled.size} details ($confidence% match). Please review before saving."
            BillValidity.PARTIAL_BILL -> {
                val missText = missing.take(3).joinToString(", ")
                if (missText.isNotEmpty()) {
                    "Filled ${filled.size} details, but couldn't read: $missText. Please check or enter them."
                } else {
                    "Some details were filled. Please verify every field before saving."
                }
            }
            BillValidity.NOT_A_BILL -> "This doesn't look like a valid bill or receipt — no clear invoice, store, date, or total amount was found."
            BillValidity.NO_TEXT -> "No readable text found. Retake in brighter light, keep the bill flat, or rotate it."
        }

        return ParsedInvoiceFields(
            productName = productName,
            sellerName = sellerName,
            brand = brand,
            category = category,
            invoiceNumber = invoiceNumber,
            purchaseDate = purchaseDate,
            amountPaise = amountPaise,
            warrantyMonths = warrantyMonths,
            gstin = gstin,
            gstinValid = gstinValid,
            serialNumber = serialNumber,
            confidence = confidence,
            validity = validity,
            invoiceSignalCount = invoiceSignalCount,
            filledFieldLabels = filled,
            missingFieldLabels = missing,
            validityMessage = validityMessage
        )
    }
}
