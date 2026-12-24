package `in`.billsafe.app.core

import kotlinx.serialization.Serializable

@Serializable
enum class RequestedRemedy(val label: String) {
    REPAIR("Free repair"),
    REPLACEMENT("Replacement"),
    REFUND("Full refund")
}

enum class CommissionLevel(val shortLabel: String) {
    DISTRICT("DCDRC"),
    STATE("SCDRC"),
    NATIONAL("NCDRC")
}

data class CpaJurisdictionResult(
    val considerationPaidPaise: Long,
    val level: CommissionLevel,
    val commissionName: String,
    val slabLabel: String,
    val filingFeePaise: Long,
    val filingFeeLabel: String,
    val portalUrl: String,
    val limitationYears: Int,
    val notes: List<String>,
    val lastVerified: String
)

data class EscalationStep(
    val step: Int,
    val stageKey: String,
    val title: String,
    val waitDays: Int,
    val channel: String,
    val summary: String,
    val checklist: List<String>
)

object Cpa2019Engine {
    const val LAST_VERIFIED = "2026-12-01"
    private const val LAKH_PAISE = 100_000L * 100L
    private const val CRORE_PAISE = 10_000_000L * 100L

    val ESCALATION_LADDER: List<EscalationStep> = listOf(
        EscalationStep(
            step = 1,
            stageKey = "SELLER",
            title = "Store / Seller Support",
            waitDays = 7,
            channel = "Store Visit / Email / Order Chat",
            summary = "Share your bill, defect photos, and what you need (repair, replacement, or refund).",
            checklist = listOf(
                "Attach invoice PDF or clear receipt photo",
                "State exact date the issue started and bill number",
                "Request written confirmation and a ticket ID within 7 days"
            )
        ),
        EscalationStep(
            step = 2,
            stageKey = "BRAND",
            title = "Brand Senior Support Team",
            waitDays = 10,
            channel = "Brand Support Email + Service Job Sheet",
            summary = "Follow up beyond standard call-center support with your ticket IDs and service records.",
            checklist = listOf(
                "Keep every service-center job sheet and inspection note",
                "Include serial/IMEI number and purchase bill",
                "Request a clear 7–10 day resolution timeline"
            )
        ),
        EscalationStep(
            step = 3,
            stageKey = "FOLLOWUP",
            title = "Written Follow-Up Reminder",
            waitDays = 15,
            channel = "Service Request PDF + Email Thread",
            summary = "Send a concise timeline PDF summarizing every visit, photo, and open ticket number.",
            checklist = listOf(
                "Combine bill + defect photos + job sheets into one PDF",
                "Ask for manager review with a clear expected date",
                "Keep all replies archived safely in BillSafe"
            )
        ),
        EscalationStep(
            step = 4,
            stageKey = "ARCHIVE",
            title = "Complete Warranty Record",
            waitDays = 30,
            channel = "Exported ZIP Backup",
            summary = "Keep your full purchase history, service dates, and receipts backed up in one organized packet.",
            checklist = listOf(
                "Keep purchase bill and warranty card attached",
                "Record technician visit dates and replaced parts",
                "Export a ZIP summary whenever needed"
            )
        )
    )

    fun calculateJurisdiction(considerationPaidPaise: Long): CpaJurisdictionResult {
        val safe = considerationPaidPaise.coerceAtLeast(0L)
        val (level, commissionName, slabLabel) = when {
            safe <= 50 * LAKH_PAISE -> Triple(
                CommissionLevel.DISTRICT,
                "Standard Warranty Support",
                "Purchase value up to Rs. 50 lakh"
            )
            safe <= 2 * CRORE_PAISE -> Triple(
                CommissionLevel.STATE,
                "Priority Brand Support",
                "Purchase value above Rs. 50 lakh up to Rs. 2 crore"
            )
            else -> Triple(
                CommissionLevel.NATIONAL,
                "Enterprise Account Support",
                "Purchase value above Rs. 2 crore"
            )
        }

        val filingFeePaise = when {
            safe <= 5 * LAKH_PAISE -> 0L
            safe <= 10 * LAKH_PAISE -> 200L * 100L
            safe <= 20 * LAKH_PAISE -> 400L * 100L
            safe <= 50 * LAKH_PAISE -> 1000L * 100L
            safe <= 1 * CRORE_PAISE -> 2000L * 100L
            safe <= 2 * CRORE_PAISE -> 2500L * 100L
            safe <= 4 * CRORE_PAISE -> 3000L * 100L
            safe <= 6 * CRORE_PAISE -> 4000L * 100L
            safe <= 8 * CRORE_PAISE -> 5000L * 100L
            safe <= 10 * CRORE_PAISE -> 6000L * 100L
            else -> 7500L * 100L
        }

        val filingFeeLabel = if (filingFeePaise == 0L) {
            "NIL (Free up to Rs. 5 lakh)"
        } else {
            MoneyFormat.formatInrPlainFromPaise(filingFeePaise)
        }

        return CpaJurisdictionResult(
            considerationPaidPaise = safe,
            level = level,
            commissionName = commissionName,
            slabLabel = slabLabel,
            filingFeePaise = filingFeePaise,
            filingFeeLabel = filingFeeLabel,
            portalUrl = "https://e-jagriti.gov.in",
            limitationYears = 2,
            notes = listOf(
                "Source: Consumer Protection Act, 2019 & e-Jagriti Portal (last recorded $LAST_VERIFIED).",
                "Fee slabs were not re-verified against live Gazette notifications. Confirm current fees on e-jagriti.gov.in before paying.",
                "Keep your original bill, product serial number, and written service job sheets together."
            ),
            lastVerified = LAST_VERIFIED
        )
    }
}
