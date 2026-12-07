package dev.jagoba.skinholder.dataservice.api

import dev.jagoba.skinholder.dataservice.MarketFeedLimitException
import dev.jagoba.skinholder.dataservice.MarketPrices
import java.io.StringReader
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CSFloatApiTest {

    @Test
    fun parsesValidPriceListIntoEurPricesByTrimmedName() {
        val prices = parse(
            """
            [
              {"market_hash_name":" AK-47 | Redline (Field-Tested) ","quantity":120,"min_price":2039},
              {"market_hash_name":"★ Karambit | Doppler (Factory New)","quantity":3,"min_price":123146},
              {"market_hash_name":"Kilowatt Case","quantity":5000,"min_price":6}
            ]
            """,
        )

        assertPrices(
            mapOf(
                "AK-47 | Redline (Field-Tested)" to "18.85",
                "★ Karambit | Doppler (Factory New)" to "1138.25",
                "Kilowatt Case" to "0.06",
            ),
            prices,
        )
    }

    @Test
    fun parsesEmptyPriceList() {
        assertEquals(0, parse("[]").size)
    }

    @Test
    fun rejectsPriceListWhoseRootIsNotAnArray() {
        listOf("""{"data":[]}""", "null", "42", "\"text\"").forEach { body ->
            assertThrows(Exception::class.java) { parse(body) }
        }
    }

    @Test
    fun rejectsInvalidOrTruncatedPriceList() {
        listOf(
            "",
            "[",
            """[{"market_hash_name":"Kilowatt Case","min_price":6}""",
            """[{"market_hash_name":"Kilowatt Case","min_price":6},{"market_hash_name":"AK""",
            """[{"market_hash_name":"Kilowatt Case","min_price":6}] trailing""",
            """[{"market_hash_name":"Kilowatt Case","min_price":6},,]""",
            "not json",
        ).forEach { body ->
            assertThrows(Exception::class.java) { parse(body) }
        }
    }

    @Test
    fun skipsEntriesWithoutUsableName() {
        val prices = parse(
            """
            [
              {"market_hash_name":null,"min_price":100},
              {"min_price":100},
              {"market_hash_name":"","min_price":100},
              {"market_hash_name":"   ","min_price":100},
              {"market_hash_name":42,"min_price":100},
              {"market_hash_name":["AK"],"min_price":100},
              {"market_hash_name":{"name":"AK"},"min_price":100},
              {"market_hash_name":true,"min_price":100},
              {"market_hash_name":false,"min_price":100},
              {"market_hash_name":"Kilowatt Case","min_price":6}
            ]
            """,
        )

        assertPrices(mapOf("Kilowatt Case" to "0.06"), prices)
    }

    @Test
    fun skipsEntriesWithoutPositiveNumericMinPrice() {
        val prices = parse(
            """
            [
              {"market_hash_name":"Null","min_price":null},
              {"market_hash_name":"Missing"},
              {"market_hash_name":"Text","min_price":"2039"},
              {"market_hash_name":"Negative","min_price":-5},
              {"market_hash_name":"Zero","min_price":0},
              {"market_hash_name":"Huge","min_price":1e400},
              {"market_hash_name":"Object","min_price":{"value":5}},
              {"market_hash_name":"Array","min_price":[2039]},
              {"market_hash_name":"True","min_price":true},
              {"market_hash_name":"False","min_price":false},
              {"market_hash_name":"Decimal","min_price":2039.4},
              {"market_hash_name":"Kilowatt Case","min_price":6}
            ]
            """,
        )

        assertPrices(mapOf("Decimal" to "18.85", "Kilowatt Case" to "0.06"), prices)
    }

    @Test
    fun skipsEntriesThatAreNotObjects() {
        val prices = parse(
            """[null, 42, "AK", true, ["AK", 2039], {"market_hash_name":"Kilowatt Case","min_price":6}]""",
        )

        assertPrices(mapOf("Kilowatt Case" to "0.06"), prices)
    }

    @Test
    fun skipsEntriesWhoseConvertedPriceIsNotFinite() {
        val prices = CSFloatApi.parsePriceList(
            StringReader(
                """[{"market_hash_name":"Overflow","min_price":1e308},{"market_hash_name":"Kilowatt Case","min_price":6}]""",
            ),
            BigDecimal.TEN,
        )

        assertPrices(mapOf("Kilowatt Case" to "0.60"), prices)
    }

    @Test
    fun exactCaseVariantsRemainSeparateAndOnlyExactDuplicatesUseFirstPrice() {
        val prices = parse(
            """
            [
              {"market_hash_name":"AK-47 | Redline (Field-Tested)","min_price":2039},
              {"market_hash_name":"  ak-47 | redline (field-tested) ","min_price":1},
              {"market_hash_name":"  AK-47 | Redline (Field-Tested) ","min_price":999999}
            ]
            """,
        )

        assertPrices(
            mapOf("AK-47 | Redline (Field-Tested)" to "18.85", "ak-47 | redline (field-tested)" to "0.01"),
            prices,
        )
        assertNull(prices["AK-47 | REDLINE (FIELD-TESTED)"])
    }

    @Test
    fun firstValidEntryWinsWhenAnEarlierDuplicateIsInvalid() {
        val prices = parse(
            """
            [
              {"market_hash_name":"AK-47 | Redline (Field-Tested)","min_price":0},
              {"market_hash_name":"ak-47 | redline (field-tested)","min_price":"2039"},
              {"market_hash_name":" AK-47 | REDLINE (FIELD-TESTED) ","min_price":2039},
              {"market_hash_name":"AK-47 | REDLINE (FIELD-TESTED)","min_price":999999}
            ]
            """,
        )

        assertPrices(mapOf("AK-47 | REDLINE (FIELD-TESTED)" to "18.85"), prices)
    }

    @Test
    fun deeplyNestedEntryFailsWithExceptionInsteadOfError() {
        val nested = "[".repeat(10_000) + "]".repeat(10_000)
        val bodies = listOf(
            """[{"market_hash_name":"Kilowatt Case","min_price":6},$nested]""",
            """[{"market_hash_name":"Kilowatt Case","min_price":6,"extra":$nested}]""",
        )

        bodies.forEach { body ->
            assertThrows(Exception::class.java) { parse(body) }
        }
    }

    @Test
    fun lookupWithSpacesOrDifferentCaseFindsTheSameEntryAndKeepsSymbols() {
        val prices = parse(
            """
            [
              {"market_hash_name":"AK-47 | Redline (Field-Tested)","min_price":2039},
              {"market_hash_name":"StatTrak™ M4A4 | Howl (Minimal Wear)","min_price":500001},
              {"market_hash_name":"★ Karambit | Doppler (Factory New)","min_price":123146}
            ]
            """,
        )

        listOf(
            " AK-47 | Redline (Field-Tested) ",
            "ak-47 | redline (field-tested)",
            "AK-47 | REDLINE (FIELD-TESTED)",
        ).forEach { lookup ->
            assertEquals(BigDecimal("18.85"), prices[lookup])
        }
        assertEquals(BigDecimal("4621.57"), prices[" stattrak™ m4a4 | howl (minimal wear)"])
        assertEquals(BigDecimal("1138.25"), prices["  ★ KARAMBIT | Doppler (Factory New)"])
        assertNull(prices["StatTrak M4A4 | Howl (Minimal Wear)"])
        assertNull(prices["Karambit | Doppler (Factory New)"])
        assertEquals(3, prices.size)
    }

    @Test
    fun parsesValidEurRate() {
        val rate = CSFloatApi.parseEurRate(
            StringReader("""{"data":{"eur":0.924313,"usd":1,"gbp":0.79}}"""),
        )

        assertEquals(EUR, rate)
    }

    @Test
    fun returnsNullWhenEurRateIsMissingOrUnusable() {
        listOf(
            """{"data":{"usd":1}}""",
            """{"data":{"eur":null,"usd":1}}""",
            """{"data":{"eur":0,"usd":1}}""",
            """{"data":{"eur":-0.92,"usd":1}}""",
            """{"data":{"eur":"0.92","usd":1}}""",
            """{"data":{"eur":1e400,"usd":1}}""",
            """{"data":null}""",
            """{"data":[0.92]}""",
            """{"data":{"eur":true,"usd":1}}""",
            """{"data":{"eur":false,"usd":1}}""",
            """{"data":{"eur":[0.92],"usd":1}}""",
            """{"data":{"eur":{"value":0.92},"usd":1}}""",
            """{"eur":0.92}""",
            "[]",
            "",
        ).forEach { body ->
            assertNull(body, CSFloatApi.parseEurRate(StringReader(body)))
        }
    }

    @Test
    fun rejectsInvalidExchangeRatesJson() {
        listOf("""{"data":{"eur":0.92""", "not json {", """{"data":{"eur":0.92}} extra""").forEach { body ->
            assertThrows(Exception::class.java) { CSFloatApi.parseEurRate(StringReader(body)) }
        }
    }

    @Test
    fun convertsCentsToEurRoundedToTwoDecimals() {
        assertEquals(BigDecimal("18.85"), CSFloatApi.toEur(BigDecimal("2039"), EUR))
        assertEquals(BigDecimal("1138.25"), CSFloatApi.toEur(BigDecimal("123146"), EUR))
        assertEquals(BigDecimal("0.06"), CSFloatApi.toEur(BigDecimal("6"), EUR))
        assertEquals(BigDecimal("0.01"), CSFloatApi.toEur(BigDecimal("1"), EUR))
    }

    @Test
    fun exactHalfCentRoundsToEven() {
        assertEquals(BigDecimal("17.82"), CSFloatApi.toEur(BigDecimal("2036"), BigDecimal("0.875")))
        assertEquals(BigDecimal("17.74"), CSFloatApi.toEur(BigDecimal("2028"), BigDecimal("0.875")))
    }

    @Test
    fun parsesLargePriceListInReasonableTime() {
        val count = 30_000
        val body = (0 until count).joinToString(prefix = "[", postfix = "]", separator = ",") {
            """{"market_hash_name":"Item $it (Field-Tested)","quantity":${it % 50},"min_price":${it + 1}}"""
        }

        val start = System.nanoTime()
        val prices = parse(body)
        val elapsedMs = (System.nanoTime() - start) / 1_000_000

        assertEquals(count, prices.size)
        assertEquals(BigDecimal("18.85"), prices["Item 2038 (Field-Tested)"])
        assertTrue("Parsing took $elapsedMs ms", elapsedMs < 5_000)
    }

    @Test
    fun duplicateInternalFieldsUseTheLastValueInPriceListAndExchangeRates() {
        val prices = parse(
            """
            [
              {"market_hash_name":"SecondPriceNull","min_price":2039,"min_price":null},
              {"market_hash_name":"SecondPriceString","min_price":2039,"min_price":"2039"},
              {"market_hash_name":"SecondPriceArray","min_price":2039,"min_price":[2039]},
              {"market_hash_name":"SecondPriceZero","min_price":2039,"min_price":0},
              {"market_hash_name":"SecondPriceValid","min_price":2039,"min_price":500},
              {"market_hash_name":"SecondNameNull","market_hash_name":null,"min_price":2039},
              {"market_hash_name":"SecondNameNumber","market_hash_name":42,"min_price":2039},
              {"market_hash_name":"ValidThenInvalid","min_price":2039},
              {"market_hash_name":"ValidThenInvalid","min_price":null}
            ]
            """,
        )

        assertPrices(mapOf("SecondPriceValid" to "4.62", "ValidThenInvalid" to "18.85"), prices)

        listOf(
            """{"data":{"eur":0.92,"eur":null}}""",
            """{"data":{"eur":0.92,"eur":"0.92"}}""",
            """{"data":{"eur":0.92,"eur":[0.92]}}""",
            """{"data":{"eur":0.92,"eur":0}}""",
            """{"data":{"eur":0.92},"data":null}""",
            """{"data":{"eur":0.92},"data":{"usd":1}}""",
            """{"data":{"eur":0.92},"data":"bad"}""",
        ).forEach { body ->
            assertNull(body, CSFloatApi.parseEurRate(StringReader(body)))
        }

        assertEquals(
            BigDecimal("0.95"),
            CSFloatApi.parseEurRate(StringReader("""{"data":{"eur":null,"eur":0.95}}""")),
        )
        assertEquals(
            BigDecimal("0.95"),
            CSFloatApi.parseEurRate(StringReader("""{"data":null,"data":{"eur":0.95}}""")),
        )
    }

    @Test
    fun enforcesRetainedEntryLimitAndDecompressedByteLimitWithSanitizedLogs() = runBlocking {
        val exact = """
            [
              {"market_hash_name":"A","min_price":100},
              {"market_hash_name":"Invalid","min_price":0},
              {"market_hash_name":"A","min_price":200},
              {"market_hash_name":"B","min_price":300}
            ]
        """.trimIndent()
        assertEquals(2, CSFloatApi.parsePriceList(StringReader(exact), EUR, maxEntries = 2).size)

        val overEntries = """
            [
              {"market_hash_name":"A","min_price":100},
              {"market_hash_name":"B","min_price":200},
              {"market_hash_name":"C","min_price":300}
            ]
        """.trimIndent()
        assertThrows(MarketFeedLimitException::class.java) {
            CSFloatApi.parsePriceList(StringReader(overEntries), EUR, maxEntries = 2)
        }

        LocalHttpServer { request, output ->
            when (request.path) {
                "/rates-over" -> LocalHttpServer.writeGzipResponse(
                    output,
                    "200 OK",
                    """{"data":{"eur":0.92,"pad":"${"x".repeat(256)}"}}""".toByteArray(Charsets.UTF_8),
                )

                "/prices-over" -> LocalHttpServer.writeGzipResponse(
                    output,
                    "200 OK",
                    """[{"market_hash_name":"${"x".repeat(256)}","min_price":100}]""".toByteArray(Charsets.UTF_8),
                )

                "/prices-502" -> LocalHttpServer.writeResponse(
                    output,
                    "502 UpstreamGatewayMarker",
                    "SECRET_GATEWAY_BODY".toByteArray(Charsets.UTF_8),
                )

                else -> LocalHttpServer.writeResponse(output, "404 Not Found")
            }
        }.use { server ->
            val warnings = mutableListOf<String>()
            val limitedApi = CSFloatApi(
                feed = MarketFeedClient(marketClientBuilder().build(), maxDecompressedBytes = 64L),
                warn = warnings::add,
                priceListUrl = server.url("/prices-over"),
                exchangeRatesUrl = server.url("/rates-over"),
            )
            assertNull(limitedApi.fetchEurRate())
            assertEquals(0, limitedApi.fetchPrices(EUR).size)
            assertEquals(
                listOf(
                    "CSFloat EUR exchange rate unavailable (category=json, http=none)",
                    "CSFloat price list unavailable (category=json, http=none)",
                ),
                warnings,
            )

            val httpWarnings = mutableListOf<String>()
            val httpApi = CSFloatApi(
                feed = MarketFeedClient(marketClientBuilder().build()),
                warn = httpWarnings::add,
                priceListUrl = server.url("/prices-502"),
            )
            assertEquals(0, httpApi.fetchPrices(EUR).size)
            assertEquals("CSFloat price list unavailable (category=http, http=502)", httpWarnings.single())
            assertFalse(httpWarnings.single().contains("UpstreamGatewayMarker"))
            assertFalse(httpWarnings.single().contains("SECRET_GATEWAY_BODY"))
        }
    }

    private fun parse(body: String): MarketPrices = CSFloatApi.parsePriceList(StringReader(body.trimIndent()), EUR)

    private fun assertPrices(expected: Map<String, String>, prices: MarketPrices) {
        assertEquals(expected.size, prices.size)
        expected.forEach { (name, amount) -> assertEquals(name, BigDecimal(amount), prices[name]) }
    }

    private companion object {
        val EUR = BigDecimal("0.924313")
    }
}
