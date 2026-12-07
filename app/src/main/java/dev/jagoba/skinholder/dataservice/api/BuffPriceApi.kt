package dev.jagoba.skinholder.dataservice.api

import android.util.Log
import com.google.gson.stream.JsonToken
import dev.jagoba.skinholder.dataservice.MAX_MARKET_PRICE_ENTRIES
import dev.jagoba.skinholder.dataservice.MarketPrices
import dev.jagoba.skinholder.dataservice.convertMarketPrice
import java.io.Reader
import java.math.BigDecimal
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

class BuffPriceApi internal constructor(
    private val feed: MarketFeedClient,
    private val warn: (String) -> Unit,
    private val priceListUrl: String = PRICE_LIST_URL,
    private val pause: suspend () -> Unit = { delay(RETRY_DELAY_MS) },
) {

    @Inject
    constructor() : this(MarketFeedClient(buffClient()), { Log.w(TAG, it) })

    internal suspend fun fetchPrices(eur: BigDecimal?): MarketPrices = try {
        retryBuffDownload(pause = pause) { feed.download(priceListUrl) { parsePriceList(it, eur) } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        warn(marketFailureLog(SOURCE, e))
        MarketPrices()
    }

    companion object {
        private const val TAG = "BuffPriceApi"
        private const val SOURCE = "Buff price list"
        private const val PRICE_LIST_URL = "https://prices.csgotrader.app/latest/buff163.json"
        private const val RETRY_DELAY_MS = 5_000L

        internal fun buffClient() = marketClientBuilder()
            .retryOnConnectionFailure(false)
            .addNetworkInterceptor { chain ->
                val response = chain.proceed(chain.request())
                if (response.code == 503) response.newBuilder().removeHeader("Retry-After").build() else response
            }
            .build()

        internal fun parsePriceList(
            reader: Reader,
            eur: BigDecimal?,
            maxEntries: Int = MAX_MARKET_PRICE_ENTRIES,
        ): MarketPrices {
            val prices = MarketPrices(maxEntries)
            val json = priceJsonReader(reader)
            json.beginObject()
            while (json.hasNext()) {
                val name = json.nextName()
                var usd: BigDecimal? = null
                json.readObject { field ->
                    if (field == "starting_at") {
                        usd = null
                        json.readObject { quote ->
                            if (quote == "price") usd = json.readPositiveNumber() else json.skipValue()
                        }
                    } else {
                        json.skipValue()
                    }
                }
                val amount = usd
                if (amount != null && eur != null) prices.add(name, convertMarketPrice(amount, eur))
            }
            json.endObject()
            check(json.peek() == JsonToken.END_DOCUMENT)
            return prices
        }
    }
}
