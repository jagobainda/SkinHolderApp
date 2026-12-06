package dev.jagoba.skinholder.dataservice.api

import java.io.StringReader
import org.junit.Assert.assertEquals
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

        assertEquals(
            mapOf(
                "AK-47 | Redline (Field-Tested)" to 18.85,
                "★ Karambit | Doppler (Factory New)" to 1138.25,
                "Kilowatt Case" to 0.06,
            ),
            prices,
        )
    }

    @Test
    fun parsesEmptyPriceList() {
        assertEquals(emptyMap<String, Double>(), parse("[]"))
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

        assertEquals(mapOf("Kilowatt Case" to 0.06), prices)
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

        assertEquals(mapOf("Decimal" to 18.85, "Kilowatt Case" to 0.06), prices)
    }

    @Test
    fun skipsEntriesThatAreNotObjects() {
        val prices = parse(
            """[null, 42, "AK", true, ["AK", 2039], {"market_hash_name":"Kilowatt Case","min_price":6}]""",
        )

        assertEquals(mapOf("Kilowatt Case" to 0.06), prices)
    }

    @Test
    fun skipsEntriesWhoseConvertedPriceIsNotFinite() {
        val prices = CSFloatApi.parsePriceList(
            StringReader(
                """[{"market_hash_name":"Overflow","min_price":1e308},{"market_hash_name":"Kilowatt Case","min_price":6}]""",
            ),
            10.0,
        )

        assertEquals(mapOf("Kilowatt Case" to 0.6), prices)
    }

    @Test
    fun firstEntryWinsAmongNamesThatDifferOnlyInSpacesOrCase() {
        val prices = parse(
            """
            [
              {"market_hash_name":"AK-47 | Redline (Field-Tested)","min_price":2039},
              {"market_hash_name":"  ak-47 | redline (field-tested) ","min_price":1},
              {"market_hash_name":"AK-47 | REDLINE (FIELD-TESTED)","min_price":999999}
            ]
            """,
        )

        assertEquals(mapOf("AK-47 | Redline (Field-Tested)" to 18.85), prices)
    }

    @Test
    fun firstValidEntryWinsWhenAnEarlierDuplicateIsInvalid() {
        val prices = parse(
            """
            [
              {"market_hash_name":"AK-47 | Redline (Field-Tested)","min_price":0},
              {"market_hash_name":"ak-47 | redline (field-tested)","min_price":"2039"},
              {"market_hash_name":" AK-47 | REDLINE (FIELD-TESTED) ","min_price":2039},
              {"market_hash_name":"AK-47 | Redline (Field-Tested)","min_price":999999}
            ]
            """,
        )

        assertEquals(mapOf("AK-47 | REDLINE (FIELD-TESTED)" to 18.85), prices)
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
            assertEquals(18.85, prices.getValue(lookup.trim()), 0.0)
        }
        assertEquals(4621.57, prices.getValue(" stattrak™ m4a4 | howl (minimal wear)".trim()), 0.0)
        assertEquals(1138.25, prices.getValue("  ★ KARAMBIT | Doppler (Factory New)".trim()), 0.0)
        assertNull(prices["StatTrak M4A4 | Howl (Minimal Wear)"])
        assertNull(prices["Karambit | Doppler (Factory New)"])
        assertEquals(
            setOf(
                "AK-47 | Redline (Field-Tested)",
                "StatTrak™ M4A4 | Howl (Minimal Wear)",
                "★ Karambit | Doppler (Factory New)",
            ),
            prices.keys,
        )
    }

    @Test
    fun parsesValidEurRate() {
        val rate = CSFloatApi.parseEurRate(
            StringReader("""{"data":{"eur":0.924313,"usd":1,"gbp":0.79}}"""),
        )

        assertEquals(0.924313, rate ?: 0.0, 0.0)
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
        assertEquals(18.85, CSFloatApi.toEur(2039.0, EUR), 0.0)
        assertEquals(1138.25, CSFloatApi.toEur(123146.0, EUR), 0.0)
        assertEquals(0.06, CSFloatApi.toEur(6.0, EUR), 0.0)
        assertEquals(0.01, CSFloatApi.toEur(1.0, EUR), 0.0)
    }

    @Test
    fun exactHalfCentRoundsToEven() {
        assertEquals(17.82, CSFloatApi.toEur(2036.0, 0.875), 0.0)
        assertEquals(17.74, CSFloatApi.toEur(2028.0, 0.875), 0.0)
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
        assertEquals(CSFloatApi.toEur(2039.0, EUR), prices.getValue("Item 2038 (Field-Tested)"), 0.0)
        assertTrue("Parsing took $elapsedMs ms", elapsedMs < 5_000)
    }

    private fun parse(body: String): Map<String, Double> =
        CSFloatApi.parsePriceList(StringReader(body.trimIndent()), EUR)

    private companion object {
        const val EUR = 0.924313
    }
}
