package dev.jagoba.skinholder.dataservice

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class MarketPricesTest {

    @Test
    fun matchesExactNamesBeforeCaseInsensitiveNamesAndKeepsFirstExactDuplicate() {
        val prices = MarketPrices()
        prices.add(" Sticker | NiKo | Paris 2023 ", BigDecimal("1.11"))
        prices.add("Sticker | niko | Paris 2023", BigDecimal("2.22"))
        prices.add("Sticker | NiKo | Paris 2023", BigDecimal("3.33"))

        assertEquals(BigDecimal("1.11"), prices[" Sticker | NiKo | Paris 2023 "])
        assertEquals(BigDecimal("2.22"), prices["Sticker | niko | Paris 2023"])
        assertNull(prices["Sticker | NIKO | Paris 2023"])
    }

    @Test
    fun fallsBackToTheOnlyCaseVariantWithAValidPriceAndPreservesDoubleSpace() {
        val prices = MarketPrices()
        prices.add("Volt", null)
        prices.add("VOLT", BigDecimal.ZERO)
        prices.add("volt", BigDecimal("2.34"))
        prices.add("Sticker | Ninjas in Pyjamas  | Katowice 2015", BigDecimal("4.56"))

        assertEquals(BigDecimal("2.34"), prices["Volt"])
        assertEquals(BigDecimal("4.56"), prices["Sticker | Ninjas in Pyjamas  | Katowice 2015"])
        assertNull(prices["Sticker | Ninjas in Pyjamas | Katowice 2015"])
        assertNull(prices["missing"])
    }

    @Test
    fun roundsMarketPricesHalfEvenAndChecksTheConvertedRange() {
        fun convert(dollars: String, eur: String = "1") = convertMarketPrice(BigDecimal(dollars), BigDecimal(eur))
        assertEquals(BigDecimal("1.24"), convert("2.49", "0.5"))
        assertEquals(BigDecimal("1.26"), convert("2.51", "0.5"))
        assertEquals(BigDecimal("0.01"), convert("0.0051"))
        assertEquals(BigDecimal("99999999.99"), convert("99999999.994"))
        assertNull(convert("0.005"))
        assertNull(convert("0"))
        assertNull(convert("-1"))
        assertNull(convert("1", "-1"))
        assertNull(convert("99999999.995"))
        assertNull(convert("1e400"))
    }

    @Test
    fun enforcesRetainedEntryLimitWithoutCountingInvalidOrExactDuplicates() {
        assertEquals(200_000, MAX_MARKET_PRICE_ENTRIES)

        val prices = MarketPrices(maxEntries = 2)
        prices.add("A", BigDecimal("1.00"))
        prices.add("Invalid", null)
        prices.add("Zero", BigDecimal.ZERO)
        prices.add("A", BigDecimal("2.00"))
        prices.add("B", BigDecimal("3.00"))
        assertEquals(2, prices.size)

        assertThrows(MarketFeedLimitException::class.java) {
            prices.add("C", BigDecimal("4.00"))
        }
    }
}
