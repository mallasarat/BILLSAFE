package `in`.billsafe.app

import `in`.billsafe.app.core.AssetCategory
import `in`.billsafe.app.core.ClaimReadinessEngine
import `in`.billsafe.app.core.Cpa2019Engine
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.GstinEngine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SharedParityTest {
    private val vectorsFile = File("src/main/assets/shared/sharedTestVectors.json")

    @Test
    fun kotlinCoreMatchesSharedParityVectors() {
        assertTrue("Expected sharedTestVectors.json at ${vectorsFile.absolutePath}", vectorsFile.exists())
        val root = Json.parseToJsonElement(vectorsFile.readText()).jsonObject

        for (el in root.getValue("gstinVectors").jsonArray) {
            val obj = el.jsonObject
            val base14 = obj.getValue("base14").jsonPrimitive.content
            val expectedChecksum = obj.getValue("expectedChecksum").jsonPrimitive.content
            val actualChecksum = GstinEngine.computeChecksum(base14).toString()
            assertEquals("Checksum mismatch for $base14", expectedChecksum, actualChecksum)
            val res = GstinEngine.validate("$base14$actualChecksum")
            assertEquals(obj.getValue("valid").jsonPrimitive.content.toBoolean(), res.valid)
            assertEquals(obj.getValue("stateName").jsonPrimitive.content, res.stateName)
        }

        for (el in root.getValue("dateVectors").jsonArray) {
            val obj = el.jsonObject
            val input = obj.getValue("input").jsonPrimitive.content
            val expectedEl = obj.getValue("expected")
            val expected = if (expectedEl is JsonNull) null else expectedEl.jsonPrimitive.content
            assertEquals("Date normalization mismatch for $input", expected, DateUtilsIst.normalizeDateInput(input))
        }

        for (el in root.getValue("cutoffVectors").jsonArray) {
            val obj = el.jsonObject
            val catName = obj.getValue("category").jsonPrimitive.content.uppercase()
            val category = AssetCategory.valueOf(catName)
            val brand = obj.getValue("brand").jsonPrimitive.content
            val warrantyMonths = obj.getValue("warrantyMonths").jsonPrimitive.intOrNull ?: 0
            val expectedEl = obj.getValue("expectedDays")
            val expected = if (expectedEl is JsonNull) null else expectedEl.jsonPrimitive.intOrNull
            assertEquals(
                "Cutoff mismatch for $category/$brand/$warrantyMonths",
                expected,
                DateUtilsIst.extendedWarrantyCutoffDays(category, brand, warrantyMonths)
            )
        }

        for (el in root.getValue("cpaVectors").jsonArray) {
            val obj = el.jsonObject
            val amountPaise = obj.getValue("amountPaise").jsonPrimitive.longOrNull ?: 0L
            val j = Cpa2019Engine.calculateJurisdiction(amountPaise)
            assertEquals(obj.getValue("expectedLevel").jsonPrimitive.content, j.level.name.lowercase())
            assertEquals(obj.getValue("expectedFeePaise").jsonPrimitive.longOrNull, j.filingFeePaise)
        }

        for (el in root.getValue("warrantySummaryVectors").jsonArray) {
            val obj = el.jsonObject
            val purchaseEl = obj.getValue("purchaseDate")
            val expiresEl = obj.getValue("expiresOn")
            val purchase = if (purchaseEl is JsonNull) null else purchaseEl.jsonPrimitive.content
            val expires = if (expiresEl is JsonNull) null else expiresEl.jsonPrimitive.content
            val today = obj.getValue("today").jsonPrimitive.content
            val ws = DateUtilsIst.getWarrantySummary(purchase, expires, todayIso = today)
            assertEquals(obj.getValue("expectedStatus").jsonPrimitive.content, ws.status.name.lowercase())
            val expectedDaysEl = obj.getValue("expectedDaysRemaining")
            val expectedDays = if (expectedDaysEl is JsonNull) null else expectedDaysEl.jsonPrimitive.longOrNull
            assertEquals(expectedDays, ws.daysRemaining)
        }

        for (el in root.getValue("duplicateKeyVectors").jsonArray) {
            val obj = el.jsonObject
            val seller = obj.getValue("sellerName").let { if (it is JsonNull) null else it.jsonPrimitive.content }
            val invoice = obj.getValue("invoiceNumber").let { if (it is JsonNull) null else it.jsonPrimitive.content }
            val date = obj.getValue("purchaseDate").let { if (it is JsonNull) null else it.jsonPrimitive.content }
            val expected = obj.getValue("expectedKey").let { if (it is JsonNull) null else it.jsonPrimitive.content }
            assertEquals(expected, ClaimReadinessEngine.buildDuplicateKey(seller, invoice, date))
        }
    }
}
