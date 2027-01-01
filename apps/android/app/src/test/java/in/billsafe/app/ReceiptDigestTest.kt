package `in`.billsafe.app

import `in`.billsafe.app.core.ReceiptDigest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReceiptDigestTest {
    @get:Rule val files = TemporaryFolder()

    @Test
    fun verifiesOriginalBytesAndRejectsChanges() {
        val receipt = files.newFile("receipt.pdf")
        val digest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        receipt.writeText("abc")
        assertTrue(ReceiptDigest.matches(receipt, digest))
        assertFalse(ReceiptDigest.matches(receipt, "invalid"))

        receipt.appendText("d")
        assertFalse(ReceiptDigest.matches(receipt, digest))
    }
}
