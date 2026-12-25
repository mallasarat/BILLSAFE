package `in`.billsafe.app

import `in`.billsafe.app.core.AnalyzerAnswer
import `in`.billsafe.app.core.AnalyzedProductRecord
import `in`.billsafe.app.core.AssetCategory
import `in`.billsafe.app.core.AssetRecord
import `in`.billsafe.app.core.BillValidity
import `in`.billsafe.app.core.ClaimReadinessEngine
import `in`.billsafe.app.core.CommissionLevel
import `in`.billsafe.app.core.Cpa2019Engine
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.GstinEngine
import `in`.billsafe.app.core.InvoiceParser
import `in`.billsafe.app.core.LifecycleKind
import `in`.billsafe.app.core.LifespanEngine
import `in`.billsafe.app.core.ReadinessStatus
import `in`.billsafe.app.core.RepairVerdict
import `in`.billsafe.app.core.TombstoneEntry
import `in`.billsafe.app.core.UsagePatternProfile
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.core.WarrantyStatus
import `in`.billsafe.app.data.AmplifySyncClient
import `in`.billsafe.app.data.GeminiAnalyzerService
import `in`.billsafe.app.data.VaultFileStorage
import `in`.billsafe.app.data.VaultV2SyncLogic
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class CoreEnginesTest {
    @Test
    fun gstinChecksumValidationWorks() {
        val base = "29AABCA1234F1Z"
        val valid = "$base${GstinEngine.computeChecksum(base)}"
        val res = GstinEngine.validate(valid)
        assertTrue(res.valid)
        assertEquals("Karnataka", res.stateName)
        assertEquals("AABCA1234F", res.pan)

        val tampered = base + if (valid.last() == 'A') 'B' else 'A'
        assertFalse(GstinEngine.validate(tampered).valid)

        val oldAp = "28AABCA1234F1Z${GstinEngine.computeChecksum("28AABCA1234F1Z")}"
        assertEquals("Andhra Pradesh (pre-2014)", GstinEngine.validate(oldAp).stateName)
    }

    @Test
    fun cpa2019JurisdictionSlabs() {
        val freeDistrict = Cpa2019Engine.calculateJurisdiction(40_000L * 100L)
        assertEquals(CommissionLevel.DISTRICT, freeDistrict.level)
        assertEquals(0L, freeDistrict.filingFeePaise)

        val stateSlab = Cpa2019Engine.calculateJurisdiction(7_500_000L * 100L)
        assertEquals(CommissionLevel.STATE, stateSlab.level)
        assertEquals(2000L * 100L, stateSlab.filingFeePaise)

        val nationalSlab = Cpa2019Engine.calculateJurisdiction(30_000_000L * 100L)
        assertEquals(CommissionLevel.NATIONAL, nationalSlab.level)
    }

    @Test
    fun lifespanAndRepairVsReplace() {
        val health = LifespanEngine.calculateAssetHealth(
            amountPaise = 36_500L * 100L,
            purchaseDate = "2025-12-01",
            expectedLifespanMonths = 120,
            todayIso = "2026-12-01"
        )
        assertEquals(365L, health.ageDays)
        assertEquals(10_000L, health.costPerDayPaise) // ₹100/day

        val replace = LifespanEngine.evaluateRepairVsReplace(
            replacementPricePaise = 40_000L * 100L,
            repairQuotePaise = 28_000L * 100L,
            ageMonths = 100.0,
            expectedLifespanMonths = 120,
            repeatFailure = true
        )
        assertEquals(RepairVerdict.REPLACE, replace.verdict)

        val underWarranty = LifespanEngine.evaluateRepairVsReplace(
            replacementPricePaise = 40_000L * 100L,
            repairQuotePaise = 30_000L * 100L,
            ageMonths = 6.0,
            expectedLifespanMonths = 120,
            underWarranty = true
        )
        assertEquals(RepairVerdict.REPAIR, underWarranty.verdict)
    }

    @Test
    fun invoiceParserExtractsIndianFieldsAndDistinctBrands() {
        val gstin = "29AABCA1234F1Z${GstinEngine.computeChecksum("29AABCA1234F1Z")}"
        val text = """
            Sold by Appario Retail Private Limited
            GSTIN: $gstin
            Tax Invoice No: BLR8-449021
            Invoice Date: 14 Aug 2025
            LG 1.5 Ton 5 Star Dual Inverter Split AC
            Serial No: 408KPNT019284
            Grand Total: Rs. 39,990.00
        """.trimIndent()

        val parsed = InvoiceParser.parse(text)
        assertEquals("Appario Retail Private Limited", parsed.sellerName)
        assertEquals("LG", parsed.brand)
        assertEquals(AssetCategory.AC, parsed.category)
        assertEquals("BLR8-449021", parsed.invoiceNumber)
        assertEquals("2025-08-14", parsed.purchaseDate)
        assertEquals(39_990L * 100L, parsed.amountPaise)
        assertTrue(parsed.gstinValid)
        assertEquals("408KPNT019284", parsed.serialNumber)

        assertEquals("Exide", InvoiceParser.parse("Exide 150Ah Inverter Battery").brand)
        assertEquals("Amaron", InvoiceParser.parse("Amaron Hi-Way Battery").brand)
        assertEquals("CEAT", InvoiceParser.parse("CEAT Milaze X3 Tyre").brand)
        assertEquals("Redmi", InvoiceParser.parse("Redmi Note 14 Pro 5G Smartphone").brand)
        assertEquals("Poco", InvoiceParser.parse("Poco X6 Pro Smartphone").brand)
        assertEquals("Racold", InvoiceParser.parse("Racold Eterno 25L Geyser").brand)
        assertEquals("Havells", InvoiceParser.parse("Havells Monza Water Heater").brand)

        // Invalid calendar date should not parse
        assertNull(InvoiceParser.parse("Invoice Date: 31-02-2026\nTotal: Rs. 1,000").purchaseDate)
    }

    @Test
    fun dateNormalizationAndExtendedWarrantyCutoffs() {
        assertEquals("2026-08-14", DateUtilsIst.normalizeDateInput("2026-08-14"))
        assertEquals("2026-08-14", DateUtilsIst.normalizeDateInput("14-08-2026"))
        assertEquals("2026-08-14", DateUtilsIst.normalizeDateInput("14/08/2026"))
        assertNull(DateUtilsIst.normalizeDateInput("31-02-2026"))
        assertNull(DateUtilsIst.normalizeDateInput("not-a-date"))

        assertEquals(60, DateUtilsIst.extendedWarrantyCutoffDays(AssetCategory.LAPTOP, "Apple", 12))
        assertEquals(30, DateUtilsIst.extendedWarrantyCutoffDays(AssetCategory.SMARTPHONE, "Samsung", 12))
        assertEquals(300, DateUtilsIst.extendedWarrantyCutoffDays(AssetCategory.AC, "LG", 12))
        assertNull(DateUtilsIst.extendedWarrantyCutoffDays(AssetCategory.AC, "LG", 60))
        assertNull(DateUtilsIst.extendedWarrantyCutoffDays(AssetCategory.AC, "LG", 0))
        assertNull(DateUtilsIst.extendedWarrantyCutoffDays(AssetCategory.TYRES, "MRF", 24))
        assertNull(DateUtilsIst.extendedWarrantyCutoffDays(AssetCategory.AUDIO, "Sony", 12))
    }

    @Test
    fun claimReadinessAndWarrantySummary() {
        val ready = ClaimReadinessEngine.assess(
            sellerName = "Croma",
            invoiceNumber = "INV-123",
            purchaseDate = "2026-01-01",
            amountPaise = 50_000L * 100L,
            gstin = "29AABCA1234F1Z${GstinEngine.computeChecksum("29AABCA1234F1Z")}",
            serialNumber = "SN999",
            hasAttachment = true
        )
        assertEquals(ReadinessStatus.READY, ready.status)
        assertEquals(100, ready.score)

        // Missing GSTIN is a soft LOW penalty (-8)
        val noGstin = ClaimReadinessEngine.assess(
            sellerName = "Croma",
            invoiceNumber = "INV-123",
            purchaseDate = "2026-01-01",
            amountPaise = 50_000L * 100L,
            gstin = null,
            serialNumber = "SN999",
            hasAttachment = true
        )
        assertEquals(92, noGstin.score)

        val ws = DateUtilsIst.getWarrantySummary("2026-01-01", "2027-01-01", todayIso = "2026-12-20")
        assertEquals(WarrantyStatus.EXPIRING_SOON, ws.status)
        assertEquals(12L, ws.daysRemaining)
    }

    @Test
    fun legacyVaultJsonDeserializesCleanly() {
        val legacyJson = """
            {
              "profile": {
                "inboundEmailToken": "old-token",
                "lastVerificationCode": "123456",
                "emailReminders": true,
                "localPushReminders": true
              },
              "assets": [],
              "attachments": [],
              "lifecycles": [],
              "claims": [],
              "feedback": [{ "id": "f1", "message": "hi" }]
            }
        """.trimIndent()
        val json = Json { ignoreUnknownKeys = true }
        val state = json.decodeFromString<VaultState>(legacyJson)
        assertTrue(state.profile.localPushReminders)
        assertEquals("", state.profile.email)
        assertTrue(state.assets.isEmpty())
    }

    @Test
    fun ocrPostProcessingRepairsConfusionsAndValidatesBills() {
        // 1. Blank / unreadable photo
        assertEquals(BillValidity.NO_TEXT, InvoiceParser.parse("  ...  ").validity)

        // 2. Non-bill random text (recipe / chat)
        val nonBill = InvoiceParser.parse(
            "Hey buddy! Let's meet at the coffee shop tomorrow evening around 6pm and talk about our weekend trip."
        )
        assertEquals(BillValidity.NOT_A_BILL, nonBill.validity)

        // 3. Noisy OCR invoice with broken Rs ., comma decimal, GSTIN O/I confusion, warranty & product line
        val cleanBase = "29AABCA1234F1Z"
        val validGstin = "$cleanBase${GstinEngine.computeChecksum(cleanBase)}"
        val noisyGstin = validGstin.replaceFirst('1', 'I').replaceFirst('2', 'Z')
        val noisyInvoice = """
            TAX INVOICE
            Sold by: Reliance Digital
            GSTIN: $noisyGstin
            Invoice No: RD-2026-8812
            Invoice Date: 12 Aug 2026
            Samsung 55 inch Crystal 4K UHD Smart TV
            2 Year Comprehensive Warranty
            Grand Total: Rs . 44,990,00
        """.trimIndent()

        val parsed = InvoiceParser.parse(noisyInvoice)
        assertEquals(BillValidity.VALID_BILL, parsed.validity)
        assertEquals("Reliance Digital", parsed.sellerName)
        assertEquals(validGstin, parsed.gstin)
        assertTrue(parsed.gstinValid)
        assertEquals("RD-2026-8812", parsed.invoiceNumber)
        assertEquals("2026-08-12", parsed.purchaseDate)
        assertEquals(44_990L * 100L, parsed.amountPaise)
        assertEquals(24, parsed.warrantyMonths)
        assertTrue(parsed.productName?.contains("Samsung") == true)
    }

    @Test
    fun analyzerFallbackGeneratesQuestionsAndDailyPlan() {
        val profile = UsagePatternProfile(
            usageIntensity = "Balanced",
            totalCheckIns = 3,
            learnedHints = listOf("Phone: heavy usage pattern")
        )
        val questions = GeminiAnalyzerService.buildFallbackQuestions("Phone", profile)
        assertEquals(3, questions.size)
        assertTrue(questions.all { it.options.size >= 3 })

        val answers = questions.map { AnalyzerAnswer(it.prompt, it.options.last()) }
        val (heavyRecord, hint) = GeminiAnalyzerService.buildFallbackPlan(
            recordId = "anl-test",
            productName = "Daily Phone",
            categoryLabel = "Phone",
            brand = "Samsung",
            ageMonths = 24,
            answers = answers,
            usageProfile = profile
        )
        assertTrue(heavyRecord.estimatedTotalMonths < 42)
        assertTrue(heavyRecord.lifeUsedPercent in 1..100)
        assertTrue(heavyRecord.dailyPlan.size >= 3)
        assertTrue(hint.contains("Phone"))
    }

    @Test
    fun parsesHindiTeluguAndHandwrittenBills() {
        // Hindi / Devanagari numerals & keywords
        val hindiBill = """
            बिल नं: HI-१२३
            दिनांक: १५/०९/२०२६
            LG Split AC 1.5 Ton
            वारंटी: 2 साल
            कुल राशि: रु. ३८,५००
        """.trimIndent()
        val hiParsed = InvoiceParser.parse(hindiBill)
        assertTrue(InvoiceParser.detectScripts(hindiBill).contains("Hindi"))
        assertEquals("HI-123", hiParsed.invoiceNumber)
        assertEquals("2026-09-15", hiParsed.purchaseDate)
        assertEquals(38_500L * 100L, hiParsed.amountPaise)
        assertEquals(24, hiParsed.warrantyMonths)

        // Telugu numerals & keywords
        val teluguBill = """
            బిల్లు సంఖ్య: TE-౪౫౬
            తేదీ: ౨౧/౧౦/౨౦౨౬
            మొత్తం: రూ. ౧౨,౪౫౦
        """.trimIndent()
        val teParsed = InvoiceParser.parse(teluguBill)
        assertTrue(InvoiceParser.detectScripts(teluguBill).contains("Telugu"))
        assertEquals("TE-456", teParsed.invoiceNumber)
        assertEquals("2026-10-21", teParsed.purchaseDate)
        assertEquals(12_450L * 100L, teParsed.amountPaise)

        // Handwritten cash-memo style
        val handwritten = """
            Cash Memo
            Bill no - 74
            Date = 05/12/26
            Philips Mixer Grinder
            Amt 3450/-
        """.trimIndent()
        val hwParsed = InvoiceParser.parse(handwritten)
        assertEquals("74", hwParsed.invoiceNumber)
        assertEquals("2026-12-05", hwParsed.purchaseDate)
        assertEquals(3_450L * 100L, hwParsed.amountPaise)
        assertEquals("Philips", hwParsed.brand)
    }

    @Test
    fun amplifyStoragePathMatchesPrivateConvention() {
        val clean = AmplifySyncClient.sanitizeStorageFileName("My AC Tax Invoice (Final)!.PDF")
        assertEquals("my-ac-tax-invoice-final.pdf", clean)

        val path = AmplifySyncClient.buildStorageObjectPath(
            identityId = "ap-south-1:user-123",
            assetId = "asset-abc",
            attachmentId = "att-xyz",
            fileName = "Receipt #1.webp"
        )
        assertEquals("private/ap-south-1:user-123/asset-abc/att-xyz-receipt-1.webp", path)
        assertTrue(path.startsWith("private/ap-south-1:user-123/"))
        assertTrue(AmplifySyncClient.isAllowedMimeType("application/pdf"))
        assertTrue(AmplifySyncClient.isAllowedMimeType("image/webp"))
        assertFalse(AmplifySyncClient.isAllowedMimeType("application/x-msdownload"))
    }

    @Test
    fun vaultFileStorageCreatesBackupAndRecoversFromCorruption() {
        val dir = createTempDirectory("billsafe-vault-test").toFile()
        try {
            val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
            val vaultFile = File(dir, "billsafe_vault.json")
            val backupFile = File(dir, "billsafe_vault.json.bak")

            val firstState = VaultState(lastUpdatedIso = "2026-12-01T10:00:00Z")
            val secondState = VaultState(lastUpdatedIso = "2026-12-02T10:00:00Z")

            assertTrue(VaultFileStorage.writeAtomicWithBackup(vaultFile, backupFile, json.encodeToString(firstState)).isSuccess)
            assertFalse(backupFile.exists()) // No previous file to back up yet

            assertTrue(VaultFileStorage.writeAtomicWithBackup(vaultFile, backupFile, json.encodeToString(secondState)).isSuccess)
            assertTrue(backupFile.exists())
            assertEquals("2026-12-01T10:00:00Z", json.decodeFromString<VaultState>(backupFile.readText()).lastUpdatedIso)

            // Corrupt the main vault file
            vaultFile.writeText("{ broken json")
            val recovered = VaultFileStorage.loadWithRecovery(vaultFile, backupFile, json)
            assertTrue(recovered.restoredFromBackup)
            assertNotNull(recovered.warningMessage)
            assertNotNull(recovered.corruptBackupFile)
            assertTrue(recovered.corruptBackupFile!!.exists())
            assertEquals("{ broken json", recovered.corruptBackupFile.readText())
            assertEquals("2026-12-01T10:00:00Z", recovered.state.lastUpdatedIso)
            // Main vault file should now be repaired from backup
            assertEquals("2026-12-01T10:00:00Z", json.decodeFromString<VaultState>(vaultFile.readText()).lastUpdatedIso)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun vaultFileStoragePreservesCorruptFileWithoutBackupAndWarns() {
        val dir = createTempDirectory("billsafe-vault-nobak").toFile()
        try {
            val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
            val vaultFile = File(dir, "billsafe_vault.json")
            val backupFile = File(dir, "billsafe_vault.json.bak")
            vaultFile.writeText("not-json-at-all")

            val result = VaultFileStorage.loadWithRecovery(vaultFile, backupFile, json)
            assertFalse(result.restoredFromBackup)
            assertNotNull(result.warningMessage)
            assertNotNull(result.corruptBackupFile)
            assertEquals("not-json-at-all", result.corruptBackupFile!!.readText())
            assertTrue(result.state.assets.isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun v2SyncLogicPreventsCrossUserUploadAndDeletedItemResurrection() {
        // Owner guard
        assertFalse(VaultV2SyncLogic.checkOwnerGuard("user-a", "user-b", 2).canUploadLocal)
        assertFalse(VaultV2SyncLogic.checkOwnerGuard(null, "user-b", 1).canUploadLocal)
        assertTrue(VaultV2SyncLogic.checkOwnerGuard("user-a", "user-b", 0).canUploadLocal)
        assertTrue(VaultV2SyncLogic.checkOwnerGuard("user-b", "user-b", 4).canUploadLocal)

        // Tombstone dominance & LWW merge
        val tombstone = TombstoneEntry(
            collection = VaultV2SyncLogic.SUB_ASSETS,
            id = "asset-1",
            updatedAtMs = 2000L,
            deletedAtMs = 2000L,
            version = 2L
        )
        val (activeIds, winningTombs, localWins) = VaultV2SyncLogic.mergeByMeta(
            collection = VaultV2SyncLogic.SUB_ASSETS,
            localActive = emptyMap(),
            localTombstones = listOf(tombstone),
            remoteDocs = mapOf(
                "asset-1" to Triple(1000L, 1L, null), // stale remote active copy
                "asset-2" to Triple(1500L, 1L, null)  // remote-only item
            )
        )
        assertEquals(setOf("asset-2"), activeIds)
        assertEquals(1, winningTombs.size)
        assertEquals("asset-1", winningTombs.first().id)
        assertEquals(setOf("asset-1"), localWins)

        // CSPRNG token matches inbound email token regex
        val token = VaultV2SyncLogic.generateInboundToken()
        assertTrue(Regex("^bs-[0-9a-f]{32}$").matches(token))
    }

    @Test
    fun legacyMigrationMergesAndroidAndWebAndHandlesCorruptJson() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val androidLegacy = json.encodeToString(
            VaultState(
                assets = listOf(
                    AssetRecord(
                        id = "a-android",
                        name = "LG Fridge",
                        brand = "LG",
                        category = AssetCategory.REFRIGERATOR,
                        amountPaise = 3200000L,
                        createdAtIso = "2026-01-10T10:00:00Z"
                    )
                ),
                analyzedProducts = listOf(
                    AnalyzedProductRecord(
                        id = "p-1",
                        productName = "Water Heater",
                        categoryLabel = "Water Heater",
                        ageMonths = 12,
                        estimatedTotalMonths = 72,
                        estimatedRemainingDays = 1800,
                        lifeUsedPercent = 17,
                        confidenceNote = "Good",
                        lastAnalyzedIso = "2026-02-01T00:00:00Z"
                    )
                )
            )
        )
        val webLegacy = """
            {
              "profile": {
                "user_id": "uid-ravi",
                "email": "ravi@example.com",
                "inbound_email_token": "bs-0123456789abcdef0123456789abcdef",
                "email_reminders": false,
                "push_reminders": true,
                "default_remind_days": [30, 7, 1],
                "timezone": "Asia/Kolkata"
              },
              "assets": [
                { "id": "a-web", "name": "Voltas 1.5T AC", "brand": "Voltas", "category": "ac", "amount_paise": 4199000, "warranty_months": 12, "created_at": "2026-03-01T14:30:00+05:30" },
                { "id": "a-android", "name": "LG Fridge (Updated)", "category": "refrigerator", "amount_paise": 3300000, "created_at": "2026-05-01T09:00:00Z" }
              ],
              "attachments": [
                { "id": "att-1", "asset_id": "a-web", "file_name": "ac.pdf", "mime_type": "application/pdf", "size_bytes": 1024, "kind": "invoice", "storage_path": "billsafe-vault/uid-ravi/a-web/att-1-ac.pdf", "created_at": "2026-03-01T09:00:00Z" }
              ],
              "lifecycles": [
                { "id": "lc-1", "asset_id": "a-web", "kind": "extended_warranty_cutoff", "title": "Buy AMC", "due_date": "2027-02-01", "remind_days": [14, 7] }
              ],
              "claims": [
                {
                  "id": "c-1",
                  "asset_id": "a-web",
                  "stage": "brand",
                  "requested_remedy": "replacement",
                  "defect_summary": "Cooling coil leak",
                  "timeline_json": [{ "date": "2026-04-01", "note": "Raised ticket with Voltas" }],
                  "created_at": "2026-04-01T09:00:00Z"
                }
              ]
            }
        """.trimIndent()

        val merged = VaultV2SyncLogic.parseAndMergeLegacyJson(
            uid = "uid-ravi",
            androidStateJson = androidLegacy,
            webStateJson = webLegacy,
            localSeed = VaultState(ownerUid = "uid-ravi"),
            nowMs = 1760000000000L
        )
        assertTrue(merged.warnings.isEmpty())
        assertEquals("uid-ravi", merged.state.ownerUid)
        assertEquals(2, merged.state.assets.size)
        // Newer Web version of a-android wins deduplication
        assertEquals("LG Fridge (Updated)", merged.state.assets.first { it.id == "a-android" }.name)
        assertEquals(1, merged.state.attachments.size)
        assertEquals("billsafe-vault/uid-ravi/a-web/att-1-ac.pdf", merged.state.attachments.first().storagePath)
        assertEquals(1, merged.state.lifecycles.size)
        assertEquals(LifecycleKind.EXTENDED_WARRANTY_CUTOFF, merged.state.lifecycles.first().kind)
        assertEquals(1, merged.state.claims.size)
        assertEquals(1, merged.state.claims.first().timeline.size)
        assertEquals("Raised ticket with Voltas", merged.state.claims.first().timeline.first().note)
        assertEquals(1, merged.state.analyzedProducts.size)
        assertEquals("ravi@example.com", merged.state.profile.email)
        assertEquals("bs-0123456789abcdef0123456789abcdef", merged.state.profile.inboundEmailToken)
        assertFalse(merged.state.profile.emailReminders)
        assertTrue(merged.state.profile.pushReminders)
        assertEquals(listOf(30, 7, 1), merged.state.profile.defaultRemindDays)
        assertEquals("Asia/Kolkata", merged.state.profile.timezone)

        // Corrupt legacy JSON records a warning instead of crashing
        val corrupt = VaultV2SyncLogic.parseAndMergeLegacyJson(
            uid = "uid-ravi",
            androidStateJson = "{bad json",
            webStateJson = "not-json",
            localSeed = VaultState(ownerUid = "uid-ravi"),
            nowMs = 1760000000000L
        )
        assertEquals(2, corrupt.warnings.size)
    }

    @Test
    fun syncReliabilityHandlesOfflineEditsReplacedWarrantyTombstonesProfileLwwAndFailedSaves() {
        // 1. Offline edit on Android (bumped updatedAtMs + version) beats stale web copy
        assertTrue(
            VaultV2SyncLogic.compareRecordVersions(
                localUpdatedAtMs = 5_000L,
                localVersion = 2L,
                localDeleted = false,
                remoteUpdatedAtMs = 4_000L,
                remoteVersion = 2L,
                remoteDeleted = false
            ) > 0
        )
        // Same timestamp, deleted tombstone beats active record
        assertTrue(
            VaultV2SyncLogic.compareRecordVersions(
                localUpdatedAtMs = 5_000L,
                localVersion = 2L,
                localDeleted = true,
                remoteUpdatedAtMs = 5_000L,
                remoteVersion = 2L,
                remoteDeleted = false
            ) > 0
        )

        // 2. Replaced warranty lifecycle tombstone prevents resurrection while new lifecycle pushes
        val oldWarrantyTomb = TombstoneEntry(
            collection = VaultV2SyncLogic.SUB_LIFECYCLES,
            id = "lc-old-warranty",
            updatedAtMs = 9_000L,
            deletedAtMs = 9_000L,
            version = 2L
        )
        val (activeLcs, winningTombs, localWins) = VaultV2SyncLogic.mergeByMeta(
            collection = VaultV2SyncLogic.SUB_LIFECYCLES,
            localActive = mapOf("lc-new-warranty" to (9_000L to 1L)),
            localTombstones = listOf(oldWarrantyTomb),
            remoteDocs = mapOf("lc-old-warranty" to Triple(8_000L, 1L, null))
        )
        assertEquals(setOf("lc-new-warranty"), activeLcs)
        assertEquals(listOf("lc-old-warranty"), winningTombs.map { it.id })
        assertEquals(setOf("lc-new-warranty", "lc-old-warranty"), localWins)

        // 3. Profile LWW: newer local profile beats stale remote profile
        assertTrue(
            VaultV2SyncLogic.compareRecordVersions(
                localUpdatedAtMs = 12_000L,
                localVersion = 3L,
                localDeleted = false,
                remoteUpdatedAtMs = 10_000L,
                remoteVersion = 2L,
                remoteDeleted = false
            ) > 0
        )

        // 4. Failed disk write leaves previous backup untouched and returns failure
        val dir = createTempDirectory("billsafe-save-fail").toFile()
        try {
            val backupFile = File(dir, "billsafe_vault.json.bak")
            backupFile.writeText("""{"lastUpdatedIso":"2026-12-01T00:00:00Z"}""")
            val unreadableDirTarget = File(dir, "vault_as_dir").apply { mkdirs() }
            val result = VaultFileStorage.writeAtomicWithBackup(unreadableDirTarget, backupFile, "{}")
            assertTrue(result.isFailure)
            assertEquals("""{"lastUpdatedIso":"2026-12-01T00:00:00Z"}""", backupFile.readText())
        } finally {
            dir.deleteRecursively()
        }
    }
}
