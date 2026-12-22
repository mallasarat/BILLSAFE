package `in`.billsafe.app.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class CategoryBenchmark(
    val category: AssetCategory,
    val label: String,
    val defaultWarrantyMonths: Int,
    val expectedLifespanMonths: Int,
    val annualMaintenanceHintPaise: Long,
    val peakResaleMonths: Int,
    val resaleNote: String
)

enum class HealthBand(val label: String) {
    PRIME("In good shape"),
    MATURE("Halfway through"),
    AGING("Getting old"),
    PAST_EXPECTED("Older than usual")
}

data class AssetHealthMetrics(
    val ageDays: Long,
    val ageMonths: Double,
    val expectedLifespanMonths: Int,
    val lifespanUsedPercent: Int,
    val remainingMonths: Double,
    val costPerDayPaise: Long,
    val projectedDailyCostAtLifespanPaise: Long,
    val healthBand: HealthBand
)

enum class RepairVerdict(val label: String) {
    REPAIR("Worth fixing"),
    BORDERLINE("Think twice"),
    REPLACE("Better to buy new")
}

data class RepairVsReplaceResult(
    val score: Int,
    val verdict: RepairVerdict,
    val repairRatioPercent: Int,
    val lifespanRemainingPercent: Int,
    val headline: String,
    val reasons: List<String>
)

object LifespanEngine {
    val BENCHMARKS: Map<AssetCategory, CategoryBenchmark> = mapOf(
        AssetCategory.AC to CategoryBenchmark(
            AssetCategory.AC, "Air Conditioner (AC)", 12, 120, 120_000L, 60,
            "Inverter PCB & compressor coverage often runs longer than comprehensive warranty."
        ),
        AssetCategory.REFRIGERATOR to CategoryBenchmark(
            AssetCategory.REFRIGERATOR, "Refrigerator", 12, 120, 50_000L, 72,
            "Check 10-year compressor warranty vs 1-year comprehensive cover."
        ),
        AssetCategory.WASHING_MACHINE to CategoryBenchmark(
            AssetCategory.WASHING_MACHINE, "Washing Machine", 24, 96, 80_000L, 48,
            "Hard water scale kills drums early in Indian metros — descale every 6 months."
        ),
        AssetCategory.RO_PURIFIER to CategoryBenchmark(
            AssetCategory.RO_PURIFIER, "RO Water Purifier", 12, 84, 350_000L, 42,
            "Sediment/carbon filters typically need replacement every 6–12 months."
        ),
        AssetCategory.WATER_HEATER to CategoryBenchmark(
            AssetCategory.WATER_HEATER, "Water Heater / Geyser", 24, 96, 60_000L, 60,
            "Inner tank warranty often differs from heating element coverage."
        ),
        AssetCategory.TV to CategoryBenchmark(
            AssetCategory.TV, "Smart TV", 12, 84, 0L, 36,
            "Panel failures dominate post-warranty cost — verify extended cover before Day 300."
        ),
        AssetCategory.SMARTPHONE to CategoryBenchmark(
            AssetCategory.SMARTPHONE, "Smartphone", 12, 42, 150_000L, 24,
            "Resale value drops sharply after 24–30 months or major OS support cutoff."
        ),
        AssetCategory.LAPTOP to CategoryBenchmark(
            AssetCategory.LAPTOP, "Laptop", 12, 60, 150_000L, 36,
            "Clean vents and thermal paste every 18 months to extend board lifespan."
        ),
        AssetCategory.TABLET to CategoryBenchmark(
            AssetCategory.TABLET, "Tablet / iPad", 12, 54, 0L, 30,
            "Original GST invoice boosts resale quotes significantly."
        ),
        AssetCategory.INVERTER_BATTERY to CategoryBenchmark(
            AssetCategory.INVERTER_BATTERY, "Inverter / Battery", 36, 60, 60_000L, 42,
            "Top up distilled water every 3 months; pro-rata warranty depends on invoice date."
        ),
        AssetCategory.TYRES to CategoryBenchmark(
            AssetCategory.TYRES, "Car / Bike Tyres", 36, 48, 80_000L, 36,
            "Alignment & rotation every 5,000–10,000 km keeps tread warranty valid."
        ),
        AssetCategory.VEHICLE to CategoryBenchmark(
            AssetCategory.VEHICLE, "Two-Wheeler / Car", 36, 120, 600_000L, 60,
            "Track PUC (6 mo) and insurance (12 mo) religiously."
        ),
        AssetCategory.AUDIO to CategoryBenchmark(
            AssetCategory.AUDIO, "Headphones / Speaker", 12, 36, 0L, 18,
            "Small batteries degrade fastest — claim warranty immediately if drain spikes."
        ),
        AssetCategory.MICROWAVE to CategoryBenchmark(
            AssetCategory.MICROWAVE, "Microwave / Oven", 12, 96, 50_000L, 60,
            "Magnetron warranty often exceeds the 1-year comprehensive warranty."
        ),
        AssetCategory.OTHER to CategoryBenchmark(
            AssetCategory.OTHER, "Other Household Asset", 12, 60, 0L, 36,
            "Keep the GST invoice and serial number photo together for faster claims."
        )
    )

    fun benchmark(category: AssetCategory): CategoryBenchmark =
        BENCHMARKS[category] ?: BENCHMARKS.getValue(AssetCategory.OTHER)

    fun calculateAssetHealth(
        amountPaise: Long,
        purchaseDate: String?,
        expectedLifespanMonths: Int,
        todayIso: String = DateUtilsIst.todayIso()
    ): AssetHealthMetrics {
        val safeLifespan = max(1, expectedLifespanMonths)
        val expectedDays = (safeLifespan * 30.4375).roundToLong()
        val ageDays = if (!purchaseDate.isNullOrBlank()) {
            max(1L, DateUtilsIst.diffDays(purchaseDate, todayIso))
        } else {
            1L
        }
        val ageMonths = ((ageDays / 30.4375) * 10.0).roundToInt() / 10.0
        val lifespanUsedPercent = min(100, ((ageMonths / safeLifespan) * 100.0).roundToInt())
        val remainingMonths = max(0.0, ((safeLifespan - ageMonths) * 10.0).roundToInt() / 10.0)
        val safeAmount = max(0L, amountPaise)
        val costPerDayPaise = (safeAmount.toDouble() / ageDays).roundToLong()
        val projectedDailyCostPaise = (safeAmount.toDouble() / expectedDays).roundToLong()

        val band = when {
            ageMonths >= safeLifespan -> HealthBand.PAST_EXPECTED
            lifespanUsedPercent >= 75 -> HealthBand.AGING
            lifespanUsedPercent >= 45 -> HealthBand.MATURE
            else -> HealthBand.PRIME
        }

        return AssetHealthMetrics(
            ageDays = ageDays,
            ageMonths = ageMonths,
            expectedLifespanMonths = safeLifespan,
            lifespanUsedPercent = lifespanUsedPercent,
            remainingMonths = remainingMonths,
            costPerDayPaise = costPerDayPaise,
            projectedDailyCostAtLifespanPaise = projectedDailyCostPaise,
            healthBand = band
        )
    }

    fun evaluateRepairVsReplace(
        replacementPricePaise: Long,
        repairQuotePaise: Long,
        ageMonths: Double,
        expectedLifespanMonths: Int,
        underWarranty: Boolean = false,
        repeatFailure: Boolean = false
    ): RepairVsReplaceResult {
        val replacement = max(1L, replacementPricePaise)
        val repair = max(0L, repairQuotePaise)
        val lifespan = max(1, expectedLifespanMonths)
        val age = max(0.0, ageMonths)

        val repairRatioPercent = ((repair.toDouble() / replacement) * 100.0).roundToInt()
        val lifespanRemainingPercent = max(0, (((lifespan - age) / lifespan) * 100.0).roundToInt())

        if (underWarranty) {
            return RepairVsReplaceResult(
                score = 98,
                verdict = RepairVerdict.REPAIR,
                repairRatioPercent = repairRatioPercent,
                lifespanRemainingPercent = lifespanRemainingPercent,
                headline = "Claim Warranty First — Do Not Pay Out of Pocket",
                reasons = listOf(
                    "Your asset appears to be under warranty. Raise a written brand complaint before approving any paid quote.",
                    "If the brand refuses or delays beyond 10 days, follow up with their senior support desk and your invoice."
                )
            )
        }

        val reasons = mutableListOf<String>()
        var score = 100.0 - repairRatioPercent * 1.15
        when {
            repairRatioPercent >= 50 ->
                reasons += "Repair quote is $repairRatioPercent% of a brand-new replacement (above the classic 50% threshold)."
            repairRatioPercent >= 35 ->
                reasons += "Repair quote is $repairRatioPercent% of replacement cost — meaningful spend for a single fix."
            else ->
                reasons += "Repair quote is only $repairRatioPercent% of replacement cost — economical if the unit is healthy."
        }

        val ageUsedPercent = min(130, ((age / lifespan) * 100.0).roundToInt())
        when {
            ageUsedPercent >= 85 -> {
                score -= 28.0
                reasons += "Asset has already used ~$ageUsedPercent% of its expected $lifespan-month household lifespan."
            }
            ageUsedPercent >= 60 -> {
                score -= 14.0
                reasons += "Asset is past mid-life ($ageUsedPercent% of expected $lifespan months used)."
            }
            else -> {
                score += 8.0
                reasons += "Only $ageUsedPercent% of expected lifespan used — plenty of useful life left."
            }
        }

        if (repeatFailure) {
            score -= 22.0
            reasons += "Repeat failure signals cascading wear (likely another repair bill within 6–12 months)."
        }

        val clamped = score.roundToInt().coerceIn(0, 100)
        val (verdict, headline) = when {
            clamped >= 60 -> RepairVerdict.REPAIR to "Repair Makes Financial Sense"
            clamped >= 38 -> RepairVerdict.BORDERLINE to "Borderline — Get a Second Quote & Check Exchange Value"
            else -> RepairVerdict.REPLACE to "Replace — Repair Costs Too Much for Remaining Life"
        }

        return RepairVsReplaceResult(
            score = clamped,
            verdict = verdict,
            repairRatioPercent = repairRatioPercent,
            lifespanRemainingPercent = lifespanRemainingPercent,
            headline = headline,
            reasons = reasons
        )
    }
}
