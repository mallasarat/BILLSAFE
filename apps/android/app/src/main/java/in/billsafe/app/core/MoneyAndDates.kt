package `in`.billsafe.app.core

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object MoneyFormat {
    private val indianLocale: Locale = Locale.forLanguageTag("en-IN")

    fun formatInrFromPaise(amountPaise: Long, forceDecimals: Int? = null): String {
        val safePaise = amountPaise.coerceAtLeast(0L)
        val rupees = safePaise / 100.0
        val decimals = forceDecimals ?: if (safePaise % 100L == 0L) 0 else 2
        val formatter = NumberFormat.getCurrencyInstance(indianLocale).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
        }
        return formatter.format(rupees)
    }

    fun formatInrPlainFromPaise(amountPaise: Long): String {
        val safePaise = amountPaise.coerceAtLeast(0L)
        val rupees = safePaise / 100.0
        val decimals = if (safePaise % 100L == 0L) 0 else 2
        val formatter = NumberFormat.getNumberInstance(indianLocale).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
        }
        return "Rs. ${formatter.format(rupees)}"
    }

    fun rupeesToPaise(input: String): Long {
        val cleaned = input.replace(Regex("(?i)rs\\.?|inr|[₹,\\s]"), "")
        val parsed = cleaned.toDoubleOrNull() ?: return 0L
        if (!parsed.isFinite() || parsed < 0.0) return 0L
        return (parsed * 100.0).roundToLong()
    }
}

enum class WarrantyStatus {
    COVERED,
    EXPIRING_SOON,
    EXPIRED,
    UNKNOWN
}

data class WarrantySummary(
    val status: WarrantyStatus,
    val daysRemaining: Long?,
    val expiresOn: String?,
    val extendedCutoffDate: String?,
    val extendedCutoffDaysRemaining: Long?,
    val label: String
)

object DateUtilsIst {
    val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
    private val ISO_DATE_PREFIX = Regex("^(\\d{4}-\\d{2}-\\d{2})(?:$|[T\\s])")
    private val DMY_DATE = Regex("^(\\d{1,2})[-/.](\\d{1,2})[-/.]((?:19|20)\\d{2})$")
    private val DISPLAY_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("en-IN"))

    /** Resolves an IANA timezone ID, canonicalizing Asia/Calcutta -> Asia/Kolkata and falling back to IST. */
    fun resolveZoneId(timezone: String?): ZoneId {
        val raw = timezone?.trim().orEmpty()
        if (raw.isEmpty() || raw.equals("Asia/Calcutta", ignoreCase = true)) return IST_ZONE
        return runCatching { ZoneId.of(raw) }.getOrDefault(IST_ZONE)
    }

    fun todayIso(timezone: String? = null): String = LocalDate.now(resolveZoneId(timezone)).toString()

    fun nowIso(): String = Instant.now().toString()

    fun parseIsoOrNull(iso: String?): LocalDate? {
        if (iso.isNullOrBlank()) return null
        val match = ISO_DATE_PREFIX.find(iso.trim()) ?: return null
        return runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull()
    }

    /** Accepts either YYYY-MM-DD or Indian DD-MM-YYYY / DD/MM/YYYY / DD.MM.YYYY and normalizes to YYYY-MM-DD. */
    fun normalizeDateInput(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val t = raw.trim()
        parseIsoOrNull(t)?.let { return it.toString() }
        DMY_DATE.find(t)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return null
            val mo = m.groupValues[2].toIntOrNull() ?: return null
            val y = m.groupValues[3].toIntOrNull() ?: return null
            return runCatching { LocalDate.of(y, mo, d).toString() }.getOrNull()
        }
        return null
    }

    fun addDays(iso: String, days: Long): String {
        val d = parseIsoOrNull(iso) ?: LocalDate.now(IST_ZONE)
        return d.plusDays(days).toString()
    }

    fun addMonths(iso: String, months: Long): String {
        val d = parseIsoOrNull(iso) ?: LocalDate.now(IST_ZONE)
        return d.plusMonths(months).toString()
    }

    fun diffDays(fromIso: String, toIso: String): Long {
        val from = parseIsoOrNull(fromIso) ?: return 0L
        val to = parseIsoOrNull(toIso) ?: return 0L
        return ChronoUnit.DAYS.between(from, to)
    }

    fun formatDisplayDate(iso: String?): String {
        val d = parseIsoOrNull(iso) ?: return if (iso.isNullOrBlank()) "—" else iso
        return d.format(DISPLAY_FORMAT)
    }

    fun computeWarrantyExpiry(purchaseDate: String?, warrantyMonths: Int): String? {
        val normalized = normalizeDateInput(purchaseDate) ?: return null
        if (warrantyMonths <= 0) return null
        val d = parseIsoOrNull(normalized) ?: return null
        return d.plusMonths(warrantyMonths.toLong()).toString()
    }

    /**
     * Returns a realistic extended-warranty purchase cutoff in days from purchase date,
     * or null when an extended warranty reminder doesn't apply.
     */
    fun extendedWarrantyCutoffDays(
        category: AssetCategory,
        brand: String?,
        warrantyMonths: Int
    ): Int? {
        if (warrantyMonths <= 0 || warrantyMonths >= 36) return null
        val b = brand.orEmpty().lowercase()
        return when {
            b.contains("apple") -> 60 // AppleCare+ window
            b.contains("samsung") && category == AssetCategory.SMARTPHONE -> 30 // Samsung Care+
            category in setOf(
                AssetCategory.AC,
                AssetCategory.REFRIGERATOR,
                AssetCategory.WASHING_MACHINE,
                AssetCategory.TV,
                AssetCategory.RO_PURIFIER,
                AssetCategory.WATER_HEATER,
                AssetCategory.LAPTOP,
                AssetCategory.TABLET,
                AssetCategory.MICROWAVE,
                AssetCategory.SMARTPHONE
            ) -> 300
            else -> null
        }
    }

    fun getWarrantySummary(
        purchaseDate: String?,
        warrantyExpiresOn: String?,
        todayIso: String = todayIso(),
        expiringWindowDays: Long = 30L,
        extendedCutoffDays: Int? = 300
    ): WarrantySummary {
        val extendedCutoffDate = if (purchaseDate != null && extendedCutoffDays != null) {
            addDays(purchaseDate, extendedCutoffDays.toLong())
        } else null
        val extendedCutoffDaysRemaining = extendedCutoffDate?.let { diffDays(todayIso, it) }

        if (warrantyExpiresOn.isNullOrBlank() || parseIsoOrNull(warrantyExpiresOn) == null) {
            return WarrantySummary(
                status = WarrantyStatus.UNKNOWN,
                daysRemaining = null,
                expiresOn = null,
                extendedCutoffDate = extendedCutoffDate,
                extendedCutoffDaysRemaining = extendedCutoffDaysRemaining,
                label = "No expiry set"
            )
        }

        val daysRemaining = diffDays(todayIso, warrantyExpiresOn)
        return when {
            daysRemaining < 0 -> WarrantySummary(
                status = WarrantyStatus.EXPIRED,
                daysRemaining = daysRemaining,
                expiresOn = warrantyExpiresOn,
                extendedCutoffDate = extendedCutoffDate,
                extendedCutoffDaysRemaining = extendedCutoffDaysRemaining,
                label = "Ended ${abs(daysRemaining)}d ago"
            )
            daysRemaining == 0L -> WarrantySummary(
                status = WarrantyStatus.EXPIRING_SOON,
                daysRemaining = 0L,
                expiresOn = warrantyExpiresOn,
                extendedCutoffDate = extendedCutoffDate,
                extendedCutoffDaysRemaining = extendedCutoffDaysRemaining,
                label = "Ends today"
            )
            daysRemaining <= expiringWindowDays -> WarrantySummary(
                status = WarrantyStatus.EXPIRING_SOON,
                daysRemaining = daysRemaining,
                expiresOn = warrantyExpiresOn,
                extendedCutoffDate = extendedCutoffDate,
                extendedCutoffDaysRemaining = extendedCutoffDaysRemaining,
                label = "${daysRemaining}d left"
            )
            else -> WarrantySummary(
                status = WarrantyStatus.COVERED,
                daysRemaining = daysRemaining,
                expiresOn = warrantyExpiresOn,
                extendedCutoffDate = extendedCutoffDate,
                extendedCutoffDaysRemaining = extendedCutoffDaysRemaining,
                label = "${daysRemaining}d left"
            )
        }
    }
}
