package `in`.billsafe.app.core

import kotlinx.serialization.Serializable

/**
 * Fixed, deterministic offline safety classification.
 * Runs on-device before any AI request and ALWAYS overrides AI output.
 */
@Serializable
enum class SafetyLevel(val label: String) {
    STOP_USING("Stop using"),
    GET_IT_CHECKED("Get it checked"),
    NO_WARNING_REPORTED("No warning sign reported")
}

@Serializable
data class SafetyAssessment(
    val level: SafetyLevel,
    val triggeredSigns: List<String>,
    val headline: String,
    val immediateActions: List<String>,
    val note: String
)

@Serializable
data class AnalyzerFollowUpQuestion(
    val id: String,
    val prompt: String,
    val options: List<String>
)

@Serializable
data class AnalyzerFollowUpAnswer(
    val question: String,
    val answer: String
)

/**
 * Exact sanitized payload that leaves the device (previewed to the user before sending).
 * Never contains names, addresses, phone numbers, saved bill files, GSTINs, invoice #s, or serial numbers.
 */
@Serializable
data class AnalyzerRequestPayload(
    val category: String,
    val brand: String,
    val model: String,
    val ageMonths: Int?,
    val problemDescription: String,
    val followUpAnswers: List<AnalyzerFollowUpAnswer> = emptyList(),
    val faultyPart: String? = null,
    val repairQuoteInr: Long? = null,
    val replacementPriceInr: Long? = null
)

@Serializable
data class ExtractedLabelInfo(
    val brand: String = "",
    val model: String = "",
    val barcodeValue: String = "",
    val redactedFieldsCount: Int = 0
)

/**
 * Pure Kotlin safety rules, privacy redaction, label parsing, and follow-up builder.
 * Zero Android dependencies so JVM JUnit tests verify every safety rule strictly.
 */
object FaultSafetyEngine {
    private val STOP_USING_PATTERNS: List<Pair<String, Regex>> = listOf(
        "Burning smell or smoke" to Regex(
            """\b(burn(ing|t|ed)?|smoke|smok(y|ing)|charred|melt(ing|ed)?|plastic smell|rubber smell|fumes?)\b|जलने|धुआं|కాలిన|పొగ""",
            RegexOption.IGNORE_CASE
        ),
        "Sparks or fire" to Regex(
            """\b(spark(s|ing|ed)?|arc(ing|ed)?|short\s*circuit|fire|flame(s)?|catch(ing)?\s+fire|explosion|blast)\b|चिंगारी|आग|మంట""",
            RegexOption.IGNORE_CASE
        ),
        "Electric shock" to Regex(
            """\b(electric\s+shock|electrocut(e|ed|ion)?|shock(ing|ed)?|body\s+current|tingl(e|ing)\s+(from|on)|zap(ped)?|live\s+wire|current\s+lag)\b|करंट|झटका|షాక్""",
            RegexOption.IGNORE_CASE
        ),
        "Gas or chemical leak" to Regex(
            """\b(gas\s+leak|leaking\s+gas|lpg|refrigerant\s+leak|freon|hissing\s+gas|rotten\s+egg|chemical\s+smell|gas\s+smell|smells?\s+like\s+gas)\b|गैस\s*लीक|గ్యాస్""",
            RegexOption.IGNORE_CASE
        ),
        "Swollen battery" to Regex(
            """\b(swollen|bloat(ed|ing)?|bulg(e|ing|ed)|puff(y|ed)|inflat(ed|ing)|battery\s+(expand|pop|lift)|screen\s+lift(ed|ing)?\s+(by|from)\s+battery)\b|फूल\s*गई|बैटरी\s*फूल|ఉబ్బిన""",
            RegexOption.IGNORE_CASE
        )
    )

    private val CHECK_WARNING_PATTERNS: List<Pair<String, Regex>> = listOf(
        "Repeated breaker/MCB trip" to Regex(
            """\b(trip(s|ping|ped)?\s+(the\s+)?(mcb|breaker|fuse|switch)|keeps?\s+tripping|blow(s|ing)?\s+fuse)\b""",
            RegexOption.IGNORE_CASE
        ),
        "Water near power or cord" to Regex(
            """\b(water\s+(near|on|in|inside|leaking\s+onto)\s+(plug|cord|wire|socket|motor|switch|power)|wet\s+(plug|cord|charger))\b""",
            RegexOption.IGNORE_CASE
        ),
        "Extreme overheating" to Regex(
            """\b(too\s+hot\s+to\s+touch|extreme(ly)?\s+hot|overheat(s|ing|ed)?|boiling\s+hot|scorching|hot\s+plug)\b""",
            RegexOption.IGNORE_CASE
        ),
        "Damaged power cord or plug" to Regex(
            """\b(frayed|exposed\s+wire|damaged\s+(cord|cable|plug)|loose\s+spark|cracked\s+charger|melted\s+plug)\b""",
            RegexOption.IGNORE_CASE
        ),
        "Loud grinding or abnormal banging" to Regex(
            """\b(grind(ing)?|metal\s+screech|violent(ly)?\s+shak|loud\s+bang|clicking\s+nonstop)\b""",
            RegexOption.IGNORE_CASE
        )
    )

    /**
     * Evaluates user text + follow-up answers strictly offline.
     * NEVER promises a product is safe — the calmest outcome is "No warning sign reported".
     */
    fun assess(
        problemDescription: String,
        followUpAnswers: List<AnalyzerFollowUpAnswer> = emptyList(),
        faultyPart: String? = null
    ): SafetyAssessment {
        val combined = buildString {
            append(problemDescription)
            append(' ')
            if (!faultyPart.isNullOrBlank()) {
                append(faultyPart)
                append(' ')
            }
            followUpAnswers.forEach {
                append(it.answer)
                append(' ')
            }
        }

        val stopHits = STOP_USING_PATTERNS
            .filter { (_, rx) -> rx.containsMatchIn(combined) }
            .map { it.first }

        if (stopHits.isNotEmpty()) {
            val actions = buildList {
                if (stopHits.any { it.contains("Gas") }) {
                    add("Turn off the supply valve only if safe to reach, open windows, and leave the area.")
                    add("Do not light matches, flip switches, or unplug nearby devices until the area is aired out.")
                } else {
                    add("Stop using it right away. Unplug only if the plug and floor are dry and safe to touch.")
                }
                if (stopHits.any { it.contains("Swollen") }) {
                    add("Do not press, puncture, charge, or place the battery in household trash.")
                }
                add("Do not open the unit or touch wiring, gas lines, or sealed parts.")
                add("Contact an authorised service centre or qualified technician.")
            }
            return SafetyAssessment(
                level = SafetyLevel.STOP_USING,
                triggeredSigns = stopHits,
                headline = "Stop using this product right away.",
                immediateActions = actions,
                note = "Fixed safety rule triggered on your phone (offline). This overrides any AI suggestion."
            )
        }

        val checkHits = CHECK_WARNING_PATTERNS
            .filter { (_, rx) -> rx.containsMatchIn(combined) }
            .map { it.first }

        if (checkHits.isNotEmpty()) {
            return SafetyAssessment(
                level = SafetyLevel.GET_IT_CHECKED,
                triggeredSigns = checkHits,
                headline = "Get it checked by a qualified technician before regular use.",
                immediateActions = listOf(
                    "Limit use until a technician inspects the outside connections and tests the issue.",
                    "Do not open the body or touch wiring, gas lines, or sealed parts."
                ),
                note = "Fixed warning rule triggered on your phone (offline). This is not a safety guarantee."
            )
        }

        return SafetyAssessment(
            level = SafetyLevel.NO_WARNING_REPORTED,
            triggeredSigns = emptyList(),
            headline = "No warning sign reported.",
            immediateActions = listOf(
                "Only try simple external checks (power outlet, filter dust, door seal).",
                "Do not open the unit or touch wiring, gas lines, or sealed parts."
            ),
            note = "Based only on what you typed. BillSafe cannot guarantee a faulty device is safe — stop using it if you notice smoke, smell, sparks, shock, leak, or swelling."
        )
    }

    /**
     * Generates up to 3 short, everyday follow-up questions tailored to the category & fault.
     * Zero AI or network needed.
     */
    fun buildFollowUpQuestions(category: String): List<AnalyzerFollowUpQuestion> {
        val cat = category.lowercase()
        val safetyQ = AnalyzerFollowUpQuestion(
            id = "safety_sign",
            prompt = "Did you notice any danger sign?",
            options = listOf("None", "Overheating / trip", "Burning smell", "Sparks / shock", "Swollen battery / gas leak")
        )
        val patternQ = AnalyzerFollowUpQuestion(
            id = "frequency",
            prompt = "How often does the problem happen?",
            options = listOf("Every time", "Sometimes", "Started suddenly", "After power cut / drop")
        )
        val historyQ = when {
            cat.contains("ac") || cat.contains("fridge") || cat.contains("washer") || cat.contains("ro") ->
                AnalyzerFollowUpQuestion(
                    id = "previous_fix",
                    prompt = "Has it been repaired before?",
                    options = listOf("Never", "Once before", "Two or more times", "Not sure")
                )
            else ->
                AnalyzerFollowUpQuestion(
                    id = "previous_fix",
                    prompt = "Was it repaired or dropped before?",
                    options = listOf("No", "Repaired once", "Dropped / liquid spill", "Not sure")
                )
        }
        return listOf(safetyQ, patternQ, historyQ)
    }

    // ==================== Privacy Sanitization ====================

    private val emailRegex = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
    private val phoneRegex = Regex("""(?:\+?91[\s-]?)?[6-9]\d{4}[\s-]?\d{5}\b|\b\d{10,12}\b""")
    private val imeiOrSerialLongRegex = Regex("""\b\d{14,17}\b""")
    private val labeledSerialRegex = Regex(
        """(?i)(?:s/?n|serial(?:\s*(?:no|number|#))?|imei(?:\s*(?:no|number))?|invoice(?:\s*(?:no|number|#))?|order\s*id|bill\s*(?:no|#))\s*[:#\-]?\s*[A-Za-z0-9\-/]{5,24}"""
    )
    private val gstinRegex = Regex("""\b\d{2}[A-Z]{5}\d{4}[A-Z][1-9A-Z]Z[0-9A-Z]\b""", RegexOption.IGNORE_CASE)
    private val pinCodeAddressRegex = Regex("""\b\d{6}\b""")

    /** Removes accidental emails, phone numbers, GSTINs, invoice #s, IMEIs, serial numbers, and PIN codes. */
    fun stripSensitiveText(raw: String): Pair<String, Int> {
        var text = raw.trim()
        var removals = 0
        listOf(labeledSerialRegex, emailRegex, gstinRegex, imeiOrSerialLongRegex, phoneRegex, pinCodeAddressRegex).forEach { rx ->
            val matches = rx.findAll(text).count()
            if (matches > 0) {
                removals += matches
                text = rx.replace(text, "[removed]")
            }
        }
        return text.replace(Regex("""\s{2,}"""), " ").trim() to removals
    }

    /**
     * Parses a scanned model label / nameplate OCR text and returns ONLY brand + model,
     * explicitly dropping serial numbers, IMEIs, addresses, and phone numbers.
     */
    fun extractBrandAndModelFromLabel(rawOcr: String, knownBrands: List<String> = DEFAULT_BRANDS): ExtractedLabelInfo {
        var redacted = 0
        val lines = rawOcr.lines().map { it.trim() }.filter { it.isNotEmpty() }

        var detectedBrand = ""
        var detectedModel = ""

        val modelLabelRx = Regex("""(?i)(?:model(?:\s*(?:no|number|name))?|mod\.?|art\.?\s*no\.?)\s*[:#\-]?\s*([A-Za-z0-9][A-Za-z0-9\-/_]{2,26})""")
        val skipLineRx = Regex("""(?i)(s/?n|serial|imei|address|phone|tel|helpline|toll\s*free|manufactured|marketed|customer\s*care|email|www\.|pin\s*\d|batch|lot)""")

        for (line in lines) {
            if (skipLineRx.containsMatchIn(line)) {
                redacted += 1
                continue
            }
            if (detectedBrand.isEmpty()) {
                val hit = knownBrands.firstOrNull { b ->
                    Regex("""\b${Regex.escape(b)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(line)
                }
                if (hit != null) detectedBrand = hit
            }
            if (detectedModel.isEmpty()) {
                modelLabelRx.find(line)?.groupValues?.getOrNull(1)?.let { candidate ->
                    detectedModel = candidate.trim()
                }
            }
        }

        // Clean any accidental sensitive digits from extracted model
        val (cleanModel, modelRedactions) = stripSensitiveText(detectedModel)
        redacted += modelRedactions

        return ExtractedLabelInfo(
            brand = detectedBrand,
            model = cleanModel.replace("[removed]", "").trim(),
            redactedFieldsCount = redacted
        )
    }

    fun buildSanitizedPayload(
        category: String,
        brand: String,
        model: String,
        ageMonths: Int?,
        problemDescription: String,
        followUpAnswers: List<AnalyzerFollowUpAnswer>,
        faultyPart: String?,
        repairQuoteInr: Long?,
        replacementPriceInr: Long?
    ): Pair<AnalyzerRequestPayload, Int> {
        val (cleanBrand, r1) = stripSensitiveText(brand)
        val (cleanModel, r2) = stripSensitiveText(model)
        val (cleanProblem, r3) = stripSensitiveText(problemDescription)
        val (cleanPart, r4) = stripSensitiveText(faultyPart.orEmpty())
        val payload = AnalyzerRequestPayload(
            category = category.trim().ifBlank { "Appliance" },
            brand = cleanBrand,
            model = cleanModel,
            ageMonths = ageMonths?.takeIf { it >= 0 },
            problemDescription = cleanProblem,
            followUpAnswers = followUpAnswers.map {
                val (cleanAns, _) = stripSensitiveText(it.answer)
                AnalyzerFollowUpAnswer(it.question, cleanAns)
            },
            faultyPart = cleanPart.takeIf { it.isNotBlank() },
            repairQuoteInr = repairQuoteInr?.takeIf { it > 0L },
            replacementPriceInr = replacementPriceInr?.takeIf { it > 0L }
        )
        return payload to (r1 + r2 + r3 + r4)
    }

    private val DEFAULT_BRANDS = listOf(
        "LG", "Samsung", "Whirlpool", "Voltas", "Daikin", "Blue Star", "Hitachi",
        "Panasonic", "Bosch", "IFB", "Haier", "Godrej", "Lloyd", "Carrier",
        "Sony", "TCL", "Mi", "Xiaomi", "Redmi", "Realme", "OnePlus", "Apple",
        "Dell", "HP", "Lenovo", "Asus", "Acer", "Kent", "Aquaguard", "Pureit",
        "Havells", "Bajaj", "Crompton", "Philips", "Prestige", "Pigeon", "Butterfly",
        "V-Guard", "Racold", "A.O. Smith", "AO Smith", "boAt", "JBL", "Noise"
    )
}
