package dev.jagoba.skinholder.dataservice

import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.TreeMap

internal const val MAX_MARKET_PRICE_ENTRIES = 200_000

internal class MarketFeedLimitException(message: String) : IOException(message)

internal class MarketPrices(private val maxEntries: Int = MAX_MARKET_PRICE_ENTRIES) {
    private val exact = mutableMapOf<String, BigDecimal>()
    private val byCase = TreeMap<String, BigDecimal?>(String.CASE_INSENSITIVE_ORDER)

    val size: Int get() = exact.size

    fun add(name: String, price: BigDecimal?) {
        val key = name.trim()
        if (key.isEmpty() || price == null || price.signum() <= 0 || exact.containsKey(key)) return
        if (exact.size >= maxEntries) throw MarketFeedLimitException("Feed exceeds $maxEntries entries")
        exact[key] = price
        byCase[key] = if (byCase.containsKey(key)) null else price
    }

    operator fun get(name: String): BigDecimal? {
        val key = name.trim()
        return exact[key] ?: byCase[key]
    }
}

private val MIN_HALF_CENT = BigDecimal("0.005")
private val MAX_HALF_CENT = BigDecimal("99999999.995")

internal fun roundMarketPrice(price: BigDecimal): BigDecimal? =
    price.takeIf { it > MIN_HALF_CENT && it < MAX_HALF_CENT }?.setScale(2, RoundingMode.HALF_EVEN)

internal fun convertMarketPrice(dollars: BigDecimal, eur: BigDecimal): BigDecimal? {
    if (dollars.signum() <= 0 || eur.signum() <= 0) return null
    return try {
        roundMarketPrice(dollars.multiply(eur))
    } catch (_: ArithmeticException) {
        null
    }
}
