package `in`.billsafe.app.core

enum class RiskSeverity { HIGH, MEDIUM, LOW }

enum class ReadinessStatus(val label: String) {
    READY("All set"),
    REVIEW("Missing details"),
    AT_RISK("Needs bill")
}

data class ClaimRiskFlag(
    val code: String,
    val severity: RiskSeverity,
    val title: String,
    val action: String
)

data class ClaimReadinessReport(
    val score: Int,
    val status: ReadinessStatus,
    val flags: List<ClaimRiskFlag>
)

object ClaimReadinessEngine {
    fun assess(
        sellerName: String?,
        invoiceNumber: String?,
        purchaseDate: String?,
        amountPaise: Long,
        gstin: String?,
        serialNumber: String?,
        hasAttachment: Boolean
    ): ClaimReadinessReport {
        val flags = mutableListOf<ClaimRiskFlag>()
        var score = 100

        if (!hasAttachment) {
            flags += ClaimRiskFlag(
                "missing_attachment",
                RiskSeverity.HIGH,
                "No bill photo or PDF",
                "Tap Edit to attach a clear bill — brands reject warranty claims without proof of purchase."
            )
            score -= 30
        }

        if (purchaseDate.isNullOrBlank()) {
            flags += ClaimRiskFlag(
                "missing_purchase_date",
                RiskSeverity.HIGH,
                "Missing purchase date",
                "Tap Edit to add the date you bought it so warranty expiry can be tracked."
            )
            score -= 20
        }

        if (invoiceNumber.isNullOrBlank()) {
            flags += ClaimRiskFlag(
                "missing_invoice_number",
                RiskSeverity.MEDIUM,
                "Missing bill number",
                "Tap Edit to add the invoice number so support can find your order quickly."
            )
            score -= 15
        }

        val gstinTrim = gstin?.trim().orEmpty()
        if (gstinTrim.isEmpty()) {
            flags += ClaimRiskFlag(
                "missing_gstin",
                RiskSeverity.LOW,
                "Shop GST not added",
                "Optional for small items, helpful for brand warranty claims."
            )
            score -= 8
        } else {
            val check = GstinEngine.validate(gstinTrim)
            if (!check.valid) {
                flags += ClaimRiskFlag(
                    "invalid_gstin",
                    RiskSeverity.HIGH,
                    "Shop GST looks mistyped",
                    check.issues.firstOrNull() ?: "Check the 15-character GST number on your bill."
                )
                score -= 18
            }
        }

        if (sellerName.isNullOrBlank()) {
            flags += ClaimRiskFlag(
                "missing_seller",
                RiskSeverity.LOW,
                "Store name not added",
                "Helps when escalating marketplace orders (Amazon, Flipkart, Croma)."
            )
            score -= 8
        }

        if (amountPaise <= 0L) {
            flags += ClaimRiskFlag(
                "missing_amount",
                RiskSeverity.LOW,
                "Price not added",
                "Needed for cost-per-day, Fix or Buy New?, and replacement value checks."
            )
            score -= 8
        }

        if (serialNumber.isNullOrBlank()) {
            flags += ClaimRiskFlag(
                "missing_serial",
                RiskSeverity.LOW,
                "Serial / IMEI not added",
                "Optional, helpful if the sticker on the product fades."
            )
            score -= 5
        }

        val clamped = score.coerceAtLeast(0)
        val hasHigh = flags.any { it.severity == RiskSeverity.HIGH }
        val status = when {
            clamped >= 85 && !hasHigh -> ReadinessStatus.READY
            clamped >= 60 -> ReadinessStatus.REVIEW
            else -> ReadinessStatus.AT_RISK
        }
        return ClaimReadinessReport(clamped, status, flags)
    }

    fun buildDuplicateKey(sellerName: String?, invoiceNumber: String?, purchaseDate: String?): String? {
        val inv = invoiceNumber.orEmpty().replace(Regex("[^a-zA-Z0-9]"), "").uppercase()
        if (inv.isEmpty()) return null
        val seller = sellerName.orEmpty().replace(Regex("[^a-zA-Z0-9]"), "").uppercase().take(24)
        val date = purchaseDate.orEmpty().trim()
        return "$seller::$inv::$date"
    }
}
