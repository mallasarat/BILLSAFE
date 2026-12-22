package `in`.billsafe.app.core

data class BrandWarrantyGuide(
    val slug: String,
    val brand: String,
    val categories: List<String>,
    val standardWarranty: String,
    val extendedCutoff: String,
    val supportPhone: String,
    val supportEmail: String,
    val grievanceEmail: String,
    val officialPortal: String,
    val commonClaimTraps: List<String>,
    val winningTips: List<String>,
    val lastVerified: String = BrandGuides.LAST_VERIFIED
)

object BrandGuides {
    const val LAST_VERIFIED = "2026-12-01"

    val ALL: List<BrandWarrantyGuide> = listOf(
        BrandWarrantyGuide(
            "lg", "LG India", listOf("AC", "Refrigerator", "Washing Machine", "Smart TV", "Microwave"),
            "1 year comprehensive; 5–10 years on inverter compressor/motor (varies by model).",
            "Best purchased within 300 days of invoice via LG AMC or retail partner.",
            "1800-315-9999 / 1800-180-9999", "serviceindia@lge.com", "grievance.officer@lge.com",
            "https://www.lg.com/in/support",
            listOf(
                "Service center classifying PCB burn or gas leak as 'voltage fluctuation / external damage'.",
                "Refusing compressor warranty when installation was not done by an authorized LG technician.",
                "Missing serial-number sticker on outdoor AC units exposed to monsoon rain."
            ),
            listOf(
                "Keep both the tax invoice and the LG installation job sheet inside BillSafe.",
                "Ask the technician to record exact fault codes and error readings on the written job sheet.",
                "If support stalls beyond 7 days, follow up with the RN/RNP ticket ID to LG senior support email."
            )
        ),
        BrandWarrantyGuide(
            "samsung", "Samsung India", listOf("Smartphone", "Smart TV", "AC", "Refrigerator", "Washing Machine"),
            "1 year comprehensive (6 months accessories); 10–20 years on digital inverter motors/compressors.",
            "Samsung Care+ typically within 30 days (phones) or 300 days (appliances) of purchase.",
            "1800-40-7267864", "support.india@samsung.com", "grievance.officer@samsung.com",
            "https://www.samsung.com/in/support",
            listOf(
                "Green-line AMOLED screen claims rejected due to minor cosmetic scuffs on the frame.",
                "TV panel warranty denied after Day 365 without an extended cover plan.",
                "Marketplace order summary uploaded instead of the GST tax invoice."
            ),
            listOf(
                "Always store the 15-digit IMEI or TV serial number alongside the seller GST invoice.",
                "Photograph the screen/body condition under bright light before handing over to any service center.",
                "Quote the official service ticket number whenever following up with Samsung support."
            )
        ),
        BrandWarrantyGuide(
            "apple", "Apple India", listOf("iPhone", "MacBook", "iPad", "AirPods", "Apple Watch"),
            "1 year limited hardware warranty (no accidental damage).",
            "AppleCare+ must be purchased within 60 days of original device purchase.",
            "000800-100-9009", "Check Apple Support app / online chat", "Check Apple Support escalation options",
            "https://support.apple.com/en-in",
            listOf(
                "Reseller mismatch: invoice purchase date differs from Apple’s online activation date.",
                "Unregistered Indian GST invoice when bought via unauthorized grey-market sellers.",
                "Liquid Contact Indicator (LCI) triggered by humidity cited to deny unrelated faults."
            ),
            listOf(
                "Save the invoice showing the exact serial number and GSTIN to fix activation-date mismatches immediately.",
                "Use Apple Support chat to get a written Case ID before visiting an AASP.",
                "If repair is denied, save the AASP diagnostic report and invoice together for a senior support review."
            )
        ),
        BrandWarrantyGuide(
            "daikin", "Daikin India", listOf("Split AC", "Window AC", "Air Purifier"),
            "1 year product; 5 years PCB (select models); 10 years compressor.",
            "Daikin AMC / extended cover recommended before the first 12 months end.",
            "011-4031-9300 / 1860-180-3900", "customerservice@daikinindia.com", "grievance@daikinindia.com",
            "https://www.daikinindia.com/support",
            listOf(
                "Mandatory periodic service clause cited to deny PCB or compressor claims in Year 2+.",
                "Third-party installation voiding copper-coil or gas-leak claims."
            ),
            listOf(
                "Log every annual pre-summer service bill inside BillSafe under the AC asset.",
                "Retain the stabilizer invoice too — brands often ask whether voltage protection was used."
            )
        ),
        BrandWarrantyGuide(
            "voltas", "Voltas", listOf("AC", "Refrigerator", "Air Cooler", "Water Dispenser"),
            "1 year comprehensive; 5–10 years on inverter compressor.",
            "Before standard 12-month warranty expiry (confirm during summer AMC drives).",
            "1860-599-4555 / 96506-94555", "vcare@voltas.com", "grievance.officer@voltas.com",
            "https://www.myvoltas.com/support",
            listOf(
                "Peak-summer technician delays stretching 10–15 days without written escalation.",
                "Gas refilling billed as consumable during Year 1 coil-leak disputes."
            ),
            listOf(
                "Book pre-summer coil cleaning in February/March before peak queues begin.",
                "Record every technician visit date and insist on a closed/open job sheet SMS or PDF."
            )
        ),
        BrandWarrantyGuide(
            "bluestar", "Blue Star", listOf("AC", "Refrigerator", "Water Purifier"),
            "1 year comprehensive; 5–10 years compressor (varies by series).",
            "Purchase extended cover/AMC within 10–12 months of invoice.",
            "1800-209-1177", "customerservice@bluestarindia.com", "grievance@bluestarindia.com",
            "https://www.bluestarindia.com/customer-service",
            listOf(
                "Non-authorized gas top-up or wiring work cited as warranty exclusion.",
                "Outdoor unit serial plate unreadable on high-rise balconies."
            ),
            listOf("Save a close-up photo of both indoor and outdoor unit serial stickers on installation day.")
        ),
        BrandWarrantyGuide(
            "kent", "Kent RO", listOf("RO Water Purifier", "Air Purifier", "Kitchen Appliances"),
            "1 year warranty on electrical parts; consumables (filters/membranes) usually excluded.",
            "Annual AMC typically evaluated around Month 11.",
            "92-789-12345", "service@kent.co.in", "grievance@kent.co.in",
            "https://www.kent.co.in/support",
            listOf(
                "High-TDS borewell water blamed when membrane drops early.",
                "Unnecessary full filter kit billed instead of checking just sediment/carbon stage."
            ),
            listOf(
                "Log every filter change date and TDS reading in BillSafe’s service history.",
                "Compare official AMC cost against genuine filter replacement costs before renewing."
            )
        ),
        BrandWarrantyGuide(
            "aquaguard", "Aquaguard (Eureka Forbes)", listOf("RO / UV Water Purifier", "Vacuum Cleaner"),
            "1 year standard warranty; filters & UV lamps treated as consumables.",
            "Check Eureka Forbes AMC options before Month 12 ends.",
            "1860-266-1177", "deepa.customercare@eurekaforbes.com", "grievance.officer@eurekaforbes.com",
            "https://www.eurekaforbes.com/support",
            listOf(
                "Warranty refusal after third-party technician replaces a sediment cartridge.",
                "Unresolved repeat technician visits near AMC renewal date."
            ),
            listOf("Keep every AMC receipt and note the exact filter serial number swapped at each visit.")
        ),
        BrandWarrantyGuide(
            "dell", "Dell India", listOf("Laptop", "Desktop", "Monitor"),
            "1 year hardware / Onsite or Carry-in (check Service Tag).",
            "Best extended before Day 300 while standard warranty is still active.",
            "1800-425-4026", "india_consumer_support@dell.com", "Check Dell India Support Escalation page",
            "https://www.dell.com/support/home/en-in",
            listOf(
                "Ownership transfer delay when bought through a corporate or family GSTIN.",
                "Battery warranty capped at 1 year even on 3-year ProSupport plans."
            ),
            listOf(
                "Save the 7-character Service Tag in BillSafe’s serial number field.",
                "Run Dell ePSA diagnostics and save the error code photo before calling support."
            )
        ),
        BrandWarrantyGuide(
            "hp", "HP India", listOf("Laptop", "Printer", "Desktop", "Monitor"),
            "1 year limited hardware warranty (batteries & chargers often 1 year).",
            "HP Care Pack must be registered before base warranty expires.",
            "1800-258-7170", "in.contact@hp.com", "Check HP India Support page",
            "https://support.hp.com/in-en",
            listOf(
                "Warranty start date set to factory ship date instead of retail invoice date.",
                "Hinge/body damage automatically blamed on 'accidental drop'."
            ),
            listOf("Dispute the warranty start date early by attaching your GST invoice via HP Support.")
        ),
        BrandWarrantyGuide(
            "lenovo", "Lenovo India", listOf("Laptop", "Tablet", "Monitor"),
            "1 year depot/onsite (select Legion/ThinkPad models carry longer tiers).",
            "Lenovo warranty upgrades are cheapest within 30–300 days of invoice.",
            "1800-419-7555", "consumerts@lenovo.com", "Check Lenovo India Escalation Matrix",
            "https://support.lenovo.com/in/en",
            listOf(
                "Keyboard/motherboard repair delays waiting for imported spares.",
                "Missing invoice copy when updating warranty end date online."
            ),
            listOf("Screenshot Lenovo Vantage’s warranty status screen and save it beside the GST bill.")
        ),
        BrandWarrantyGuide(
            "oneplus", "OnePlus India", listOf("Smartphone", "Smart TV", "Audio", "Tablet"),
            "1 year handset warranty; 6 months accessories.",
            "Extended plans usually available within 30–365 days depending on plan.",
            "1800-102-8411", "onepluscare@oneplus.com", "grievance.officer@oneplus.com",
            "https://www.oneplus.in/support",
            listOf(
                "Display line replacement stock shortages causing 2–3 week downtime.",
                "Cosmetic dent cited to charge full screen assembly price."
            ),
            listOf("Ask for a written voucher or timeline commitment if a part is out of stock beyond 15 days.")
        ),
        BrandWarrantyGuide(
            "xiaomi", "Xiaomi / Redmi / Poco", listOf("Smartphone", "Smart TV", "Air Purifier"),
            "1 year device warranty (2 years panel on select Xiaomi TV models).",
            "Mi Extended Warranty usually available inside 30–300 days of invoice.",
            "1800-103-6286", "service.in@xiaomi.com", "grievance.officer@xiaomi.com",
            "https://www.mi.com/in/support",
            listOf(
                "Authorized service center marking motherboard fault as 'liquid damage' without clear photo proof.",
                "Software-update bootloop issues past Day 365."
            ),
            listOf("Request photographic proof of any claimed liquid/physical damage before signing a denial slip.")
        ),
        BrandWarrantyGuide(
            "sony", "Sony India", listOf("Smart TV", "Audio / Headphones", "Camera", "PlayStation"),
            "1 year standard warranty on TVs, audio & electronics.",
            "Sony extended warranty must be bought before the initial 12 months lapse.",
            "1800-103-7799", "sonyindia.care@ap.sony.com", "Check Sony India Support Contact page",
            "https://www.sony.co.in/support",
            listOf(
                "High out-of-warranty panel quote (>65% of TV price) making replacement smarter than repair.",
                "Grey-market camera imports lacking an Indian GST warranty card."
            ),
            listOf("Use BillSafe’s Repair vs. Replace Calculator before approving any out-of-warranty panel quote.")
        ),
        BrandWarrantyGuide(
            "ifb", "IFB Appliances", listOf("Washing Machine", "Microwave", "Dishwasher", "AC"),
            "4 years machine warranty on most washing machines; 10 years spare parts support.",
            "Extended care/AMC evaluated before Month 48 (or Month 12 for ACs).",
            "1800-3000-5678 / 080-6954-5678", "customerservice@ifbglobal.com", "grievance@ifbglobal.com",
            "https://www.ifbappliances.com/support",
            listOf(
                "Claiming stabilizer/hard-water descaler purchase is required to clear warranty faults.",
                "Inlet hose or drum spider wear classified as non-warranty."
            ),
            listOf("Log every 6-month tub descale cycle to counter hard-water denial arguments.")
        ),
        BrandWarrantyGuide(
            "whirlpool", "Whirlpool India", listOf("Refrigerator", "Washing Machine", "AC", "Microwave"),
            "1–2 years comprehensive; up to 10 years on compressor/motor.",
            "Check Whirlpool extended plan before first-year coverage expires.",
            "1800-208-1800", "helpdeskindia@whirlpool.com", "grievance@whirlpool.com",
            "https://www.whirlpoolindia.com/support",
            listOf(
                "Unregistered promotional bonus warranty (e.g., extra 1 year) missing after initial term.",
                "Multi-visit repair loops without replacement approval."
            ),
            listOf("Save any online extended-warranty confirmation email right next to the original bill.")
        )
    )

    fun bySlug(slug: String): BrandWarrantyGuide? =
        ALL.firstOrNull { it.slug.equals(slug, ignoreCase = true) }

    fun matchBrand(brand: String?): BrandWarrantyGuide? {
        if (brand.isNullOrBlank()) return null
        val q = brand.trim().lowercase()
        return ALL.firstOrNull { it.brand.lowercase().contains(q) || it.slug.contains(q) }
    }
}
