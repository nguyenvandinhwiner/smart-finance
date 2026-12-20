package vn.smartfinance.data.market

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketPriceParsersTest {

    @Test fun `VPS uses matched price in session, close price after hours, reference as last resort`() {
        val body = """[
            {"sym":"FPT","lastPrice":95.4,"closePrice":"94000.0","r":93.5},
            {"sym":"SHS","lastPrice":0,"closePrice":"47750.0","r":47.1},
            {"sym":"E1VFVN30","lastPrice":0,"closePrice":"","r":25.62},
            {"sym":"XXX","lastPrice":0,"closePrice":null,"r":0}
        ]"""
        assertEquals(
            mapOf("FPT" to 95_400L, "SHS" to 47_750L, "E1VFVN30" to 25_620L),
            MarketPriceRepositoryImpl.parseVps(body),
        )
    }

    @Test fun `VNDirect keeps the newest row per code in thousands`() {
        val body = """{"data":[
            {"code":"FPT","date":"2026-12-16","close":95.1},
            {"code":"FPT","date":"2026-12-15","close":90.0},
            {"code":"VCB","date":"2026-12-16","close":61.25}
        ],"total":3}"""
        assertEquals(mapOf("FPT" to 95_100L, "VCB" to 61_250L), MarketPriceRepositoryImpl.parseVndirect(body))
    }

    @Test fun `CoinGecko reads vnd price and skips missing ids`() {
        val body = """{"bitcoin":{"vnd":1149050216.4},"ethereum":{"vnd":0},"tether":{}}"""
        assertEquals(mapOf("bitcoin" to 1_149_050_216L), MarketPriceRepositoryImpl.parseCoinGecko(body))
    }

    @Test fun `garbage or html never throws`() {
        listOf("", "<html>502</html>", "{", "null", "[1,2]", """{"data":"x"}""").forEach {
            assertTrue(MarketPriceRepositoryImpl.parseVps(it).isEmpty())
            assertTrue(MarketPriceRepositoryImpl.parseVndirect(it).isEmpty())
            assertTrue(MarketPriceRepositoryImpl.parseCoinGecko(it).isEmpty())
        }
    }
}
