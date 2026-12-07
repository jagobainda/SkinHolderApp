package dev.jagoba.skinholder.dataservice.api

import android.util.Log
import com.google.gson.stream.JsonToken
import dev.jagoba.skinholder.dataservice.MAX_MARKET_PRICE_ENTRIES
import dev.jagoba.skinholder.dataservice.MarketPrices
import dev.jagoba.skinholder.dataservice.convertMarketPrice
import java.io.EOFException
import java.io.Reader
import java.math.BigDecimal
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

class CSFloatApi internal constructor(
    private val feed: MarketFeedClient,
    private val warn: (String) -> Unit,
    private val priceListUrl: String = PRICE_LIST_URL,
    private val exchangeRatesUrl: String = EXCHANGE_RATES_URL,
) {

    @Inject
    constructor() : this(MarketFeedClient(marketClientBuilder().build()), { Log.w(TAG, it) })

    internal suspend fun fetchEurRate(): BigDecimal? = try {
        feed.download(exchangeRatesUrl, ::parseEurRate)
            .also { if (it == null) warn(marketFailureLog(EUR_SOURCE, "missing-eur")) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        warn(marketFailureLog(EUR_SOURCE, e))
        null
    }

    internal suspend fun fetchPrices(eur: BigDecimal?): MarketPrices = try {
        feed.download(priceListUrl) { parsePriceList(it, eur) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        warn(marketFailureLog(PRICE_LIST_SOURCE, e))
        MarketPrices()
    }

    companion object {
        private const val TAG = "CSFloatApi"
        private const val EUR_SOURCE = "CSFloat EUR exchange rate"
        private const val PRICE_LIST_SOURCE = "CSFloat price list"
        private const val PRICE_LIST_URL = "https://csfloat.com/api/v1/listings/price-list"
        private const val EXCHANGE_RATES_URL = "https://csfloat.com/api/v1/meta/exchange-rates"

        internal fun toEur(minPriceCents: BigDecimal, eur: BigDecimal): BigDecimal? = try {
            convertMarketPrice(minPriceCents.scaleByPowerOfTen(-2), eur)
        } catch (_: ArithmeticException) {
            null
        }

        internal fun parseEurRate(reader: Reader): BigDecimal? {
            val json = priceJsonReader(reader)
            try {
                if (json.peek() == JsonToken.END_DOCUMENT) return null
            } catch (_: EOFException) {
                return null
            }
            var eur: BigDecimal? = null
            json.readObject { field ->
                if (field == "data") {
                    eur = null
                    json.readObject { rate ->
                        if (rate == "eur") eur = json.readPositiveNumber() else json.skipValue()
                    }
                } else {
                    json.skipValue()
                }
            }
            check(json.peek() == JsonToken.END_DOCUMENT)
            return eur
        }

        internal fun parsePriceList(
            reader: Reader,
            eur: BigDecimal?,
            maxEntries: Int = MAX_MARKET_PRICE_ENTRIES,
        ): MarketPrices {
            val prices = MarketPrices(maxEntries)
            val json = priceJsonReader(reader)
            json.beginArray()
            while (json.hasNext()) {
                var name: String? = null
                var minPrice: BigDecimal? = null
                json.readObject { field ->
                    when (field) {
                        "market_hash_name" -> name = if (json.peek() == JsonToken.STRING) {
                            json.nextString()
                        } else {
                            json.skipValue()
                            null
                        }

                        "min_price" -> minPrice = json.readPositiveNumber()

                        else -> json.skipValue()
                    }
                }
                val key = name
                val cents = minPrice
                if (key != null && cents != null && eur != null) prices.add(key, toEur(cents, eur))
            }
            json.endArray()
            check(json.peek() == JsonToken.END_DOCUMENT)
            return prices
        }
    }
}
