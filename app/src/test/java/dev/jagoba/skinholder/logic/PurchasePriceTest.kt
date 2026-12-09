package dev.jagoba.skinholder.logic

import java.math.BigDecimal
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PurchasePriceTest {

    private val spanish = Locale.forLanguageTag("es-ES")

    @Test
    fun blankIsNullAndExplicitZeroIsValid() {
        assertNull(PurchasePrice.parse("   ", spanish).getOrThrow())
        assertEquals(BigDecimal.ZERO, PurchasePrice.parse("0", Locale.US).getOrThrow())
    }

    @Test
    fun acceptsDotOrCommaAsDecimalSeparatorInAnyLocaleAndFormatsWithTheLocaleOne() {
        listOf(spanish, Locale.US).forEach { locale ->
            assertEquals(BigDecimal("12.34"), PurchasePrice.parse(" 12,34 ", locale).getOrThrow())
            assertEquals(BigDecimal("12.34"), PurchasePrice.parse("12.34", locale).getOrThrow())
            assertEquals(BigDecimal("7.25"), PurchasePrice.parse("7.25", locale).getOrThrow())
            assertEquals(BigDecimal("7.25"), PurchasePrice.parse("7,25", locale).getOrThrow())
            assertEquals(BigDecimal("0.10"), PurchasePrice.parse(",10", locale).getOrThrow())
            assertEquals(BigDecimal("0.10"), PurchasePrice.parse(".10", locale).getOrThrow())
            listOf("1.200,50", "1,200.50", "1.200.50", "1,200,50", "12.,3", "12,.3", "12..3", "12.", ".", "12.345")
                .forEach { invalid -> assertTrue(invalid, PurchasePrice.parse(invalid, locale).isFailure) }
        }
        assertEquals("12,34", PurchasePrice.format(BigDecimal("12.34"), spanish))
        assertEquals("", PurchasePrice.format(null, Locale.US))
    }

    @Test
    fun enforcesRangeScaleAndFullInput() {
        assertEquals(BigDecimal("99999999.99"), PurchasePrice.parse("99999999,99", spanish).getOrThrow())
        listOf(
            "100000000",
            "-1",
            "-0",
            "+1",
            "12,345",
            "12,340",
            "12,3,4",
            "12,34 EUR",
            "12,34xyz",
            "1,23E2",
            "1.200,50",
            "NaN",
            "1 2",
            "12,",
            ",",
            "\u0000",
            "12,34\u0000",
            "\u000012,34",
            "12,\u0000",
            "\u200B",
            "12,34\u200B",
            "\u200B12,34",
            "\u221212,34",
            "\uFF0D12,34",
            "\uFF0B12,34",
            "٥",
            "١٢,٣٤",
            "५",
            "१२,३४",
            "５",
            "１２,３４",
        ).forEach { invalid ->
            assertTrue(invalid, PurchasePrice.parse(invalid, spanish).isFailure)
        }
        listOf("٥", "١٢.٣٤", "５", "１２.３４", "12.34\u0000", "12.34\u200B", "\u221212.34").forEach { invalid ->
            assertTrue(invalid, PurchasePrice.parse(invalid, Locale.US).isFailure)
        }
        assertTrue(PurchasePrice.parse("١٢٫٣٤", Locale.forLanguageTag("ar-EG")).isFailure)
    }

    @Test(timeout = 2_000)
    fun handlesHugeAndInfiniteInputsInBoundedTime() {
        listOf("9".repeat(1_000_000), "∞", "Infinity").forEach { invalid ->
            assertTrue(invalid, PurchasePrice.parse(invalid, spanish).isFailure)
            assertTrue(invalid, PurchasePrice.parse(invalid, Locale.US).isFailure)
        }
        assertEquals(BigDecimal("1.50"), PurchasePrice.parse("0".repeat(1_000_000) + "1,50", spanish).getOrThrow())
    }

    @Test
    fun positionQuantityAcceptsOnlyUnsignedAsciiDigitsWithinRange() {
        assertEquals(1, parsePositionQuantity(" 1 "))
        assertEquals(1_000_000, parsePositionQuantity("1000000"))
        listOf(
            "",
            " ",
            "0",
            "1000001",
            "+5",
            "-5",
            "\u22125",
            "\uFF0D5",
            "\uFF0B5",
            "5.0",
            "1 000",
            "5\u0000",
            "\u00005",
            "5\u200B",
            "\u200B5",
            "٥",
            "५",
            "５",
            "99999999999",
        ).forEach { invalid ->
            assertNull(invalid, parsePositionQuantity(invalid))
        }
    }
}
