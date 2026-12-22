package `in`.billsafe.app.core

data class GstinValidationResult(
    val normalized: String,
    val valid: Boolean,
    val formatValid: Boolean,
    val checksumValid: Boolean,
    val expectedChecksum: Char?,
    val stateCode: String?,
    val stateName: String?,
    val pan: String?,
    val entityType: String?,
    val issues: List<String>
)

object GstinEngine {
    const val ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"

    val STATE_CODES: Map<String, String> = mapOf(
        "01" to "Jammu & Kashmir",
        "02" to "Himachal Pradesh",
        "03" to "Punjab",
        "04" to "Chandigarh",
        "05" to "Uttarakhand",
        "06" to "Haryana",
        "07" to "Delhi",
        "08" to "Rajasthan",
        "09" to "Uttar Pradesh",
        "10" to "Bihar",
        "11" to "Sikkim",
        "12" to "Arunachal Pradesh",
        "13" to "Nagaland",
        "14" to "Manipur",
        "15" to "Mizoram",
        "16" to "Tripura",
        "17" to "Meghalaya",
        "18" to "Assam",
        "19" to "West Bengal",
        "20" to "Jharkhand",
        "21" to "Odisha",
        "22" to "Chhattisgarh",
        "23" to "Madhya Pradesh",
        "24" to "Gujarat",
        "26" to "Dadra & Nagar Haveli and Daman & Diu",
        "27" to "Maharashtra",
        "28" to "Andhra Pradesh (pre-2014)",
        "29" to "Karnataka",
        "30" to "Goa",
        "31" to "Lakshadweep",
        "32" to "Kerala",
        "33" to "Tamil Nadu",
        "34" to "Puducherry",
        "35" to "Andaman & Nicobar Islands",
        "36" to "Telangana",
        "37" to "Andhra Pradesh",
        "38" to "Ladakh",
        "97" to "Other Territory"
    )

    private val ENTITY_TYPES: Map<Char, String> = mapOf(
        'C' to "Company",
        'P' to "Proprietorship / Individual",
        'H' to "Hindu Undivided Family (HUF)",
        'F' to "Partnership Firm",
        'A' to "Association of Persons (AOP)",
        'T' to "Trust",
        'B' to "Body of Individuals (BOI)",
        'L' to "Local Body",
        'J' to "Special Entity",
        'G' to "Public Org"
    )

    private val GSTIN_REGEX = Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$")
    private val ALPHANUMERIC_14 = Regex("^[0-9A-Z]{14}$")

    fun normalize(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9]"), "").uppercase()

    /** Computes the official mod-36 Luhn-like check digit for the first 14 chars of a GSTIN. */
    fun computeChecksum(first14: String): Char {
        val input = first14.uppercase()
        require(input.length == 14) { "GSTIN checksum input must be exactly 14 characters." }
        var sum = 0
        for (i in 0 until 14) {
            val codePoint = ALPHABET.indexOf(input[i])
            require(codePoint != -1) { "Invalid character '${input[i]}' in GSTIN." }
            val factor = if (i % 2 == 0) 1 else 2
            val product = codePoint * factor
            sum += (product / 36) + (product % 36)
        }
        val checkCodePoint = (36 - (sum % 36)) % 36
        return ALPHABET[checkCodePoint]
    }

    fun validate(raw: String?): GstinValidationResult {
        val normalized = normalize(raw.orEmpty())
        val issues = mutableListOf<String>()

        if (normalized.isEmpty()) {
            return GstinValidationResult(
                normalized = "",
                valid = false,
                formatValid = false,
                checksumValid = false,
                expectedChecksum = null,
                stateCode = null,
                stateName = null,
                pan = null,
                entityType = null,
                issues = listOf("GSTIN is missing on this invoice.")
            )
        }

        if (normalized.length != 15) {
            issues += "GSTIN must be 15 characters (found ${normalized.length})."
        }

        val formatValid = GSTIN_REGEX.matches(normalized)
        if (normalized.length == 15 && !formatValid) {
            issues += "Does not match the official 15-character structure (2-digit state + 10-char PAN + entity + Z + check char)."
        }

        val stateCode = if (normalized.length >= 2) normalized.substring(0, 2) else null
        val stateName = stateCode?.let { STATE_CODES[it] }
        if (stateCode != null && stateName == null) {
            issues += "State code '$stateCode' is not a recognized Indian GST state code."
        }

        val pan = if (normalized.length >= 12) normalized.substring(2, 12) else null
        val entityType = if (normalized.length >= 6) ENTITY_TYPES[normalized[5]] else null

        var expectedChecksum: Char? = null
        var checksumValid = false
        if (normalized.length == 15 && ALPHANUMERIC_14.matches(normalized.substring(0, 14))) {
            expectedChecksum = computeChecksum(normalized.substring(0, 14))
            checksumValid = normalized[14] == expectedChecksum
            if (!checksumValid) {
                issues += "Invalid checksum digit '${normalized[14]}' (expected '$expectedChecksum'). Possible typo or tampered invoice."
            }
        }

        val valid = formatValid && checksumValid && stateName != null
        return GstinValidationResult(
            normalized = normalized,
            valid = valid,
            formatValid = formatValid,
            checksumValid = checksumValid,
            expectedChecksum = expectedChecksum,
            stateCode = stateCode,
            stateName = stateName,
            pan = pan,
            entityType = entityType,
            issues = issues
        )
    }
}
