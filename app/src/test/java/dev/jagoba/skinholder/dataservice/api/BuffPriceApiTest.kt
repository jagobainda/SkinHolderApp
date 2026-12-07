package dev.jagoba.skinholder.dataservice.api

import dev.jagoba.skinholder.dataservice.MarketFeedLimitException
import dev.jagoba.skinholder.dataservice.MarketPrices
import java.io.IOException
import java.io.StringReader
import java.math.BigDecimal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BuffPriceApiTest {

    @Test
    fun acceptsPositiveNumericStartingPriceInUsdAndIgnoresOtherFields() {
        val prices = parse(
            """
            {
              " A ": {"starting_at":{"price":3.46,"extras":{"price":1}},"highest_order":{"price":12}},
              "B": {"starting_at":{"price":9},"ignored":[{"price":0}]},
              "C": {"highest_order":{"price":9}},
              "D": {"starting_at":{"price":0.001}}
            }
            """,
            BigDecimal("0.90"),
        )

        assertEquals(2, prices.size)
        assertEquals(BigDecimal("3.11"), prices["A"])
        assertEquals(BigDecimal("8.10"), prices["B"])
        assertNull(prices["D"])
    }

    @Test
    fun skipsInvalidEntriesAndKeepsTheRestOfTheDocument() {
        val prices = parse(
            """
            {
              "Null": {"starting_at":{"price":null}},
              "String": {"starting_at":{"price":"3.46"}},
              "Negative": {"starting_at":{"price":-3.46}},
              "Zero": {"starting_at":{"price":0}},
              "Huge": {"starting_at":{"price":100000000}},
              "ExponentOverflow": {"starting_at":{"price":1e2147483648}},
              "HugeExponent": {"starting_at":{"price":1e300}},
              "TinyExponent": {"starting_at":{"price":1e-2147483647}},
              "NaN": {"starting_at":{"price":"NaN"}},
              "Infinity": {"starting_at":{"price":"Infinity"}},
              "Missing": {"starting_at":{"entries":[{"price":99}]}},
              "UnexpectedArray": {"starting_at":[{"price":3}]},
              "UnexpectedObject": {"starting_at":{"price":{"nested":[3]}}},
              "UnexpectedBoolean": {"starting_at":{"price":true}},
              "UnexpectedScalar": 3,
              "UnexpectedEntry": [{"starting_at":{"price":2}}],
              "Valid": {"starting_at":{"price":3.46}}
            }
            """,
        )

        assertEquals(1, prices.size)
        assertEquals(BigDecimal("3.46"), prices["Valid"])
    }

    @Test
    fun rejectsNonObjectRootMalformedAndTruncatedDocuments() {
        listOf(
            "",
            "null",
            "[]",
            """{"a":{"starting_at":{"price":2}}""",
            """{"a":{"starting_at":{"price":NaN}}}""",
            """{"a":{"starting_at":{"price":2}}} {}""",
        ).forEach { body ->
            assertThrows(Exception::class.java) { parse(body) }
        }
    }

    @Test
    fun skipsNestedFieldsAndRejectsExtremeNestingWithoutStackOverflow() {
        fun json(depth: Int): String {
            val nested = "[".repeat(depth) + "]".repeat(depth)
            return """{"A":{"extras":$nested,"starting_at":{"price":3.46}}}"""
        }

        assertEquals(BigDecimal("3.46"), parse(json(20))["A"])
        assertThrows(Exception::class.java) { parse(json(10_000)) }
    }

    @Test
    fun streamsSeveralMegabytesAndKeepsOnlyQuotedItems() {
        val count = 49_000
        val body = (0 until count).joinToString(prefix = "{", postfix = "}", separator = ",") {
            val price = if (it % 4 != 0) "3.46" else "null"
            """"Sticker | Market item $it | Paris 2023":{"starting_at":{"price":$price},"highest_order":{"price":1.55}}"""
        }
        assertTrue(body.length >= 5_000_000)

        val start = System.nanoTime()
        val prices = parse(body, BigDecimal("0.90"))
        val elapsedMs = (System.nanoTime() - start) / 1_000_000

        assertEquals(36_750, prices.size)
        assertNull(prices["Sticker | Market item 100 | Paris 2023"])
        assertEquals(BigDecimal("3.11"), prices["Sticker | Market item 101 | Paris 2023"])
        assertTrue("Parsing took $elapsedMs ms", elapsedMs < 5_000)
    }

    @Test
    fun returnsEmptyPricesWithoutEurAndUsesTheCsFloatEurRateWhenAvailable() {
        val rate = CSFloatApi.parseEurRate(StringReader("""{"data":{"eur":0.90}}"""))
        val buff = """{"Case":{"starting_at":{"price":3.46}}}"""
        val csFloat = """[{"market_hash_name":"Case","min_price":346}]"""
        assertEquals(0, parse(buff, eur = null).size)
        assertEquals(0, CSFloatApi.parsePriceList(StringReader(csFloat), eur = null).size)
        assertEquals(BigDecimal("3.11"), parse(buff, rate)["Case"])
        assertEquals(parse(buff, rate)["Case"], CSFloatApi.parsePriceList(StringReader(csFloat), rate)["Case"])
    }

    @Test
    fun retriesNetworkAndServerFailuresOnlyOnce() {
        listOf(IOException("network"), MarketHttpException(503)).forEach { failure ->
            var attempts = 0
            var pauses = 0
            val error = assertThrows(IOException::class.java) {
                runBlocking {
                    retryBuffDownload(pause = { pauses++ }) {
                        attempts++
                        throw failure
                    }
                }
            }

            assertSame(failure, error)
            assertEquals(2, attempts)
            assertEquals(1, pauses)
        }
    }

    @Test
    fun acceptsTheSecondAttemptIfItSucceeds() = runBlocking {
        var attempts = 0
        val result = retryBuffDownload(pause = {}) {
            attempts++
            if (attempts == 1) throw MarketHttpException(500)
            parse("""{"Case":{"starting_at":{"price":3.46}}}""")
        }

        assertEquals(2, attempts)
        assertEquals(BigDecimal("3.46"), result["Case"])
    }

    @Test
    fun doesNotRetryClientErrorsInvalidJsonOrCancellation() {
        var attempts = 0
        var pauses = 0
        listOf(
            { throw MarketHttpException(429) },
            { parse("""{"A":{"starting_at":{"price":3.46}}""") },
            { parse("""{"A":{"starting_at":{"price":NaN}}}""") },
            { throw CancellationException() },
        ).forEach { download ->
            assertThrows(Exception::class.java) {
                runBlocking {
                    val unexpected = retryBuffDownload(pause = { pauses++ }) {
                        attempts++
                        download()
                    }
                    assertNull(unexpected)
                }
            }
        }

        assertEquals(4, attempts)
        assertEquals(0, pauses)
    }

    @Test
    fun duplicateInternalFieldsUseTheLastValueAndExactDuplicateNamesKeepFirstValidEntry() {
        val prices = parse(
            """
            {
              "SecondStartingAtNull": {"starting_at":{"price":3.46},"starting_at":null},
              "SecondStartingAtString": {"starting_at":{"price":3.46},"starting_at":"bad"},
              "SecondStartingAtArray": {"starting_at":{"price":3.46},"starting_at":[3.46]},
              "SecondStartingAtEmpty": {"starting_at":{"price":3.46},"starting_at":{}},
              "SecondPriceNull": {"starting_at":{"price":3.46,"price":null}},
              "SecondPriceString": {"starting_at":{"price":3.46,"price":"3.46"}},
              "SecondStartingAtValid": {"starting_at":null,"starting_at":{"price":4.20}},
              "SecondStartingAtOverrides": {"starting_at":{"price":3.46},"starting_at":{"price":5.00}},
              "RepeatedName": {"starting_at":{"price":null}},
              "RepeatedName": {"starting_at":{"price":2.50}},
              "RepeatedName": {"starting_at":{"price":9.99}},
              "ValidThenInvalidName": {"starting_at":{"price":6.00}},
              "ValidThenInvalidName": {"starting_at":{"price":null}}
            }
            """,
        )

        assertEquals(4, prices.size)
        assertNull(prices["SecondStartingAtNull"])
        assertNull(prices["SecondStartingAtString"])
        assertNull(prices["SecondStartingAtArray"])
        assertNull(prices["SecondStartingAtEmpty"])
        assertNull(prices["SecondPriceNull"])
        assertNull(prices["SecondPriceString"])
        assertEquals(BigDecimal("4.20"), prices["SecondStartingAtValid"])
        assertEquals(BigDecimal("5.00"), prices["SecondStartingAtOverrides"])
        assertEquals(BigDecimal("2.50"), prices["RepeatedName"])
        assertEquals(BigDecimal("6.00"), prices["ValidThenInvalidName"])
    }

    @Test
    fun enforcesRetainedEntryLimit() {
        val body = """
            {
              "A": {"starting_at":{"price":1.00}},
              "Invalid": {"starting_at":{"price":null}},
              "A": {"starting_at":{"price":2.00}},
              "B": {"starting_at":{"price":3.00}}
            }
        """.trimIndent()
        assertEquals(2, BuffPriceApi.parsePriceList(StringReader(body), BigDecimal.ONE, maxEntries = 2).size)

        val overLimit = """
            {
              "A": {"starting_at":{"price":1.00}},
              "B": {"starting_at":{"price":2.00}},
              "C": {"starting_at":{"price":3.00}}
            }
        """.trimIndent()
        assertThrows(MarketFeedLimitException::class.java) {
            BuffPriceApi.parsePriceList(StringReader(overLimit), BigDecimal.ONE, maxEntries = 2)
        }
    }

    @Test
    fun makesExactlyTwoHttpRequestsForTwo503ResponsesWithZeroRetryAfterAndSanitizesLog() = runBlocking {
        val warnings = mutableListOf<String>()
        var pauses = 0
        LocalHttpServer { _, output ->
            LocalHttpServer.writeResponse(
                output,
                "503 UpstreamSecretPhrase",
                "UPSTREAM_BODY_MARKER".toByteArray(Charsets.UTF_8),
                mapOf("Retry-After" to "0"),
            )
        }.use { server ->
            val api = BuffPriceApi(
                feed = MarketFeedClient(BuffPriceApi.buffClient()),
                warn = warnings::add,
                priceListUrl = server.url("/latest/buff163.json"),
                pause = { pauses++ },
            )
            val prices = api.fetchPrices(BigDecimal("0.90"))

            assertEquals(0, prices.size)
            assertEquals(2, server.requests.size)
            assertEquals(1, pauses)
            val warning = warnings.single()
            assertEquals("Buff price list unavailable (category=http, http=503)", warning)
            assertFalse(warning.contains("UpstreamSecretPhrase"))
            assertFalse(warning.contains("UPSTREAM_BODY_MARKER"))
        }
    }

    @Test
    fun makesOneHttpRequestFor404TruncatedJsonOrOversizedGzipFeed() = runBlocking {
        LocalHttpServer { request, output ->
            when (request.path) {
                "/404" -> LocalHttpServer.writeResponse(
                    output,
                    "404 SecretNotFound",
                    "SECRET_404_BODY".toByteArray(Charsets.UTF_8),
                )

                "/truncated" -> LocalHttpServer.writeResponse(
                    output,
                    "200 OK",
                    """{"Case":{"starting_at":{"price":3.46}""".toByteArray(Charsets.UTF_8),
                )

                "/oversized" -> LocalHttpServer.writeGzipResponse(
                    output,
                    "200 OK",
                    ("""{"Case":{"starting_at":{"price":3.46},"pad":"${"x".repeat(256)}"}}""")
                        .toByteArray(Charsets.UTF_8),
                )

                else -> LocalHttpServer.writeResponse(output, "500 Internal Server Error")
            }
        }.use { server ->
            val warnings404 = mutableListOf<String>()
            var pauses = 0
            val api404 = BuffPriceApi(
                feed = MarketFeedClient(BuffPriceApi.buffClient()),
                warn = warnings404::add,
                priceListUrl = server.url("/404"),
                pause = { pauses++ },
            )
            assertEquals(0, api404.fetchPrices(BigDecimal("0.90")).size)
            assertEquals(1, server.requests.count { it.path == "/404" })
            assertEquals("Buff price list unavailable (category=http, http=404)", warnings404.single())
            assertFalse(warnings404.single().contains("SecretNotFound"))
            assertFalse(warnings404.single().contains("SECRET_404_BODY"))

            val warningsTruncated = mutableListOf<String>()
            val apiTruncated = BuffPriceApi(
                feed = MarketFeedClient(BuffPriceApi.buffClient()),
                warn = warningsTruncated::add,
                priceListUrl = server.url("/truncated"),
                pause = { pauses++ },
            )
            assertEquals(0, apiTruncated.fetchPrices(BigDecimal("0.90")).size)
            assertEquals(1, server.requests.count { it.path == "/truncated" })
            assertEquals("Buff price list unavailable (category=json, http=none)", warningsTruncated.single())

            val warningsOversized = mutableListOf<String>()
            val apiOversized = BuffPriceApi(
                feed = MarketFeedClient(BuffPriceApi.buffClient(), maxDecompressedBytes = 64L),
                warn = warningsOversized::add,
                priceListUrl = server.url("/oversized"),
                pause = { pauses++ },
            )
            assertEquals(0, apiOversized.fetchPrices(BigDecimal("0.90")).size)
            assertEquals(1, server.requests.count { it.path == "/oversized" })
            assertEquals("Buff price list unavailable (category=json, http=none)", warningsOversized.single())
            assertEquals(0, pauses)
        }
    }

    private fun parse(body: String, eur: BigDecimal? = BigDecimal.ONE): MarketPrices =
        BuffPriceApi.parsePriceList(StringReader(body.trimIndent()), eur)
}
