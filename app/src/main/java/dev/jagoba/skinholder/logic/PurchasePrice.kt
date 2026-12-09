package dev.jagoba.skinholder.logic

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.NumberFormat
import java.text.ParsePosition
import java.util.Locale

internal val POSITION_QUANTITY_RANGE = 1..1_000_000

internal fun parsePositionQuantity(input: String): Int? = input.trim()
    .takeIf { text -> text.isNotEmpty() && text.all { it in '0'..'9' } }
    ?.toIntOrNull()
    ?.takeIf { it in POSITION_QUANTITY_RANGE }

internal object PurchasePrice {
    private val maxPrice = BigDecimal("99999999.99")

    fun parse(input: String, locale: Locale = Locale.getDefault()): Result<BigDecimal?> {
        if (input.isBlank()) return Result.success(null)

        val format = decimalFormat(locale)
        val separator = format.decimalFormatSymbols.decimalSeparator
        val text = input.trim().replace('.', separator).replace(',', separator)
        val position = ParsePosition(0)
        val fitsMaxPrice = text.trimStart('0').length <= maxPrice.toPlainString().length
        val price = if (fitsMaxPrice) format.parse(text, position) as? BigDecimal else null
        return if (
            price != null && position.index == text.length && price.scale() in 0..2 &&
            price in BigDecimal.ZERO..maxPrice && text.all { it in '0'..'9' || it == separator } &&
            text.last() != separator
        ) {
            Result.success(price)
        } else {
            Result.failure(IllegalArgumentException("Invalid purchase price"))
        }
    }

    fun format(price: BigDecimal?, locale: Locale = Locale.getDefault()): String =
        price?.let { decimalFormat(locale).format(it) }.orEmpty()

    private fun decimalFormat(locale: Locale) = (NumberFormat.getNumberInstance(locale) as DecimalFormat).apply {
        isGroupingUsed = false
        isParseBigDecimal = true
        maximumFractionDigits = 2
    }
}
