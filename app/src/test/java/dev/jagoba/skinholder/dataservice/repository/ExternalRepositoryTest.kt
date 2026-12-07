package dev.jagoba.skinholder.dataservice.repository

import dev.jagoba.skinholder.dataservice.api.BuffPriceApi
import dev.jagoba.skinholder.dataservice.api.CSFloatApi
import dev.jagoba.skinholder.dataservice.api.MarketFeedClient
import dev.jagoba.skinholder.dataservice.api.testHttpClient
import java.math.BigDecimal
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExternalRepositoryTest {

    @Test
    fun stillUsesTheSharedRateForBuffIfTheCsFloatListFails() = runBlocking {
        val sources = Sources(csFloatResponse = 500 to "{}")
        val (csFloat, buff) = sources.repository.getMarketPrices()

        assertNull(csFloat["Case"])
        assertEquals(BigDecimal("3.11"), buff["Case"])
        sources.assertOneRequestPerSource()
        assertEquals("CSFloat price list unavailable (category=http, http=500)", sources.warnings.single())
    }

    @Test
    fun stillUsesTheSharedRateForCsFloatIfBuffJsonFails() = runBlocking {
        val sources = Sources(buffResponse = 200 to """{"Case":{"starting_at":{"price":3.46}}""")
        val (csFloat, buff) = sources.repository.getMarketPrices()

        assertEquals(BigDecimal("3.11"), csFloat["Case"])
        assertNull(buff["Case"])
        sources.assertOneRequestPerSource()
        assertEquals("Buff price list unavailable (category=json, http=none)", sources.warnings.single())
    }

    @Test
    fun skipsBothFeedsAndLeavesBothMarketsEmptyWhenTheRateIsMissing() = runBlocking {
        listOf(
            (200 to """{"data":{"usd":1}}""") to
                "CSFloat EUR exchange rate unavailable (category=missing-eur, http=none)",
            (500 to "{}") to "CSFloat EUR exchange rate unavailable (category=http, http=500)",
        ).forEach { (rateResponse, expectedWarning) ->
            val sources = Sources(rateResponse = rateResponse)
            val (csFloat, buff) = sources.repository.getMarketPrices()

            assertEquals(0, csFloat.size)
            assertEquals(0, buff.size)
            assertEquals(listOf(EUR_URL), sources.requests.toList())
            assertEquals(expectedWarning, sources.warnings.single())
        }
    }

    private class Sources(
        rateResponse: Pair<Int, String> = 200 to """{"data":{"eur":0.90}}""",
        csFloatResponse: Pair<Int, String> = 200 to """[{"market_hash_name":"Case","min_price":346}]""",
        buffResponse: Pair<Int, String> = 200 to """{"Case":{"starting_at":{"price":3.46}}}""",
    ) {
        val requests = ConcurrentLinkedQueue<String>()
        val warnings = ConcurrentLinkedQueue<String>()

        private val feed = MarketFeedClient(
            testHttpClient { request ->
                assertEquals("GET", request.method)
                assertNull(request.header("Authorization"))
                val endpoint = request.url.host + request.url.encodedPath
                requests.add(endpoint)
                when (endpoint) {
                    EUR_URL -> rateResponse
                    CSFLOAT_URL -> csFloatResponse
                    BUFF_URL -> buffResponse
                    else -> error("Unexpected market request")
                }
            },
        )

        val repository = ExternalRepository(CSFloatApi(feed, ::warn), BuffPriceApi(feed, ::warn))

        private fun warn(message: String) {
            check(warnings.add(message))
        }

        fun assertOneRequestPerSource() {
            assertEquals(listOf(EUR_URL, CSFLOAT_URL, BUFF_URL).sorted(), requests.sorted())
        }
    }

    private companion object {
        const val EUR_URL = "csfloat.com/api/v1/meta/exchange-rates"
        const val CSFLOAT_URL = "csfloat.com/api/v1/listings/price-list"
        const val BUFF_URL = "prices.csgotrader.app/latest/buff163.json"
    }
}
