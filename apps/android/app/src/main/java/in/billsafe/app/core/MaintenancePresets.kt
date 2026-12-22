package `in`.billsafe.app.core

data class MaintenancePreset(
    val id: String,
    val title: String,
    val kind: LifecycleKind,
    val category: AssetCategory?, // null means all categories
    val repeatIntervalDays: Int?,
    val defaultRemindDays: List<Int>,
    val estimatedCostHint: String,
    val whyItMatters: String
)

object MaintenancePresets {
    val ALL: List<MaintenancePreset> = listOf(
        MaintenancePreset(
            "ro-sediment-filter", "RO Sediment & Carbon Filter Change",
            LifecycleKind.CONSUMABLE, AssetCategory.RO_PURIFIER, 180, listOf(14, 3),
            "Rs. 800 – Rs. 1,800", "Clogged pre-filters burn out the costly RO membrane prematurely."
        ),
        MaintenancePreset(
            "ro-membrane", "RO Membrane & TDS Check",
            LifecycleKind.MAINTENANCE, AssetCategory.RO_PURIFIER, 365, listOf(30, 7),
            "Rs. 1,800 – Rs. 3,200", "High TDS in Indian borewell/tanker water cuts membrane life if unchecked."
        ),
        MaintenancePreset(
            "ac-pre-summer-service", "AC Pre-Summer Coil & Filter Service",
            LifecycleKind.MAINTENANCE, AssetCategory.AC, 365, listOf(21, 7),
            "Rs. 500 – Rs. 900", "Clean coils cut summer electricity bills and catch gas leaks before peak heat."
        ),
        MaintenancePreset(
            "inverter-water", "Inverter Battery Distilled Water Top-Up",
            LifecycleKind.MAINTENANCE, AssetCategory.INVERTER_BATTERY, 90, listOf(7, 1),
            "Rs. 80 – Rs. 150", "Dry plates permanently destroy backup capacity and void battery warranty."
        ),
        MaintenancePreset(
            "laptop-thermal-clean", "Laptop Fan Clean & Battery Health Check",
            LifecycleKind.MAINTENANCE, AssetCategory.LAPTOP, 540, listOf(14, 3),
            "Rs. 600 – Rs. 1,500", "Indian dust clogs vents fast, throttling performance and cooking capacitors."
        ),
        MaintenancePreset(
            "washing-machine-descale", "Washing Machine Tub Clean & Descale",
            LifecycleKind.MAINTENANCE, AssetCategory.WASHING_MACHINE, 180, listOf(7, 1),
            "Rs. 150 – Rs. 300", "Prevents hard-water scaling on heating rods and bearings."
        ),
        MaintenancePreset(
            "vehicle-puc", "Vehicle PUC Certificate Renewal",
            LifecycleKind.INSURANCE, AssetCategory.VEHICLE, 180, listOf(14, 3, 1),
            "Rs. 60 – Rs. 100", "Avoids traffic challans (up to Rs. 10,000 in several states) and keeps claims clean."
        ),
        MaintenancePreset(
            "vehicle-insurance", "Vehicle Insurance Renewal",
            LifecycleKind.INSURANCE, AssetCategory.VEHICLE, 365, listOf(30, 14, 3, 1),
            "Varies by IDV", "Preventing a lapse preserves your No-Claim Bonus (NCB) and avoids inspection delays."
        ),
        MaintenancePreset(
            "tyre-rotation", "Tyre Alignment, Balancing & Rotation",
            LifecycleKind.MAINTENANCE, AssetCategory.TYRES, 180, listOf(7, 1),
            "Rs. 400 – Rs. 800", "Required to keep pro-rata tread warranties valid and avoid uneven wear."
        ),
        MaintenancePreset(
            "extended-warranty-day300", "Extended Warranty Cutoff (Day 300)",
            LifecycleKind.EXTENDED_WARRANTY_CUTOFF, null, null, listOf(30, 7, 1),
            "Typically 8–12% of MRP", "Most Indian brands & insurers block extended warranty purchase after 10–12 months."
        )
    )

    fun forCategory(category: AssetCategory): List<MaintenancePreset> =
        ALL.filter { it.category == category || it.category == null }
}
