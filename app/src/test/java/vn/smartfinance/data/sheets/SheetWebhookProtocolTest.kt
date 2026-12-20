package vn.smartfinance.data.sheets

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.smartfinance.data.local.entity.SheetSyncEntity

class SheetWebhookProtocolTest {

    private val row = SheetSyncEntity(
        id = "abc", profileId = 1, timestamp = 10, formattedTime = "2026-12-20 09:15:00", bankCode = "MBB",
        direction = "Chi", amount = 50_000, description = "AN SANG", rawText = "MB | -50,000",
    )

    @Test
    fun encode_tokenAndTransactionFields() {
        val root = Json.parseToJsonElement(SheetWebhookProtocol.encode("secret", listOf(row))).jsonObject
        assertEquals("secret", root["token"]!!.jsonPrimitive.content)
        val tx = root["transactions"]!!.jsonArray.single().jsonObject
        assertEquals("abc", tx["id"]!!.jsonPrimitive.content)
        assertEquals("2026-12-20 09:15:00", tx["time"]!!.jsonPrimitive.content)
        assertEquals(50_000L, tx["amount"]!!.jsonPrimitive.long)
        assertEquals("Chi", tx["direction"]!!.jsonPrimitive.content)
        assertEquals("", tx["category"]!!.jsonPrimitive.content)
    }

    @Test
    fun accepted_okAndDuplicateOnly() {
        assertTrue(SheetWebhookProtocol.isAccepted("""{"status":"ok","inserted":1}"""))
        assertTrue(SheetWebhookProtocol.isAccepted("""{"status":"duplicate","duplicates":1}"""))
        assertFalse(SheetWebhookProtocol.isAccepted("""{"status":"error","message":"unauthorized"}"""))
        assertFalse(SheetWebhookProtocol.isAccepted("<html>Sign in</html>"))
        assertFalse(SheetWebhookProtocol.isAccepted(""))
    }

    @Test
    fun validateUrl_httpsOnly() {
        assertNull(SheetWebhookProtocol.validateUrl("https://script.google.com/macros/s/x/exec"))
        assertNotNull(SheetWebhookProtocol.validateUrl("http://script.google.com/macros/s/x/exec"))
        assertNotNull(SheetWebhookProtocol.validateUrl("https://a b"))
    }
}
