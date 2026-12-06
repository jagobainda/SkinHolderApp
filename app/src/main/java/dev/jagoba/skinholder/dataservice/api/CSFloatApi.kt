package dev.jagoba.skinholder.dataservice.api

import android.util.Log
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.IOException
import java.io.Reader
import java.util.TreeMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.coroutines.resumeWithException
import kotlin.math.round
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

class CSFloatApi @Inject constructor() {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun fetchPrices(): Map<String, Double> = try {
        val eur = download(EXCHANGE_RATES_URL, ::parseEurRate)
        if (eur == null) {
            Log.w(TAG, "CSFloat EUR exchange rate missing or invalid")
            emptyMap()
        } else {
            download(PRICE_LIST_URL) { parsePriceList(it, eur) }
                .also { Log.d(TAG, "CSFloat parsed ${it.size} items") }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Error fetching CSFloat prices", e)
        emptyMap()
    }

    private suspend fun <T> download(url: String, read: (Reader) -> T): T =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(Request.Builder().url(url).build())
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)

                    override fun onResponse(call: Call, response: Response) = continuation.resumeWith(
                        runCatching {
                            response.use {
                                if (!it.isSuccessful) throw IOException("CSFloat HTTP ${it.code} for $url")
                                read(it.body.charStream())
                            }
                        },
                    )
                },
            )
        }

    companion object {
        private const val TAG = "CSFloatApi"
        private const val PRICE_LIST_URL = "https://csfloat.com/api/v1/listings/price-list"
        private const val EXCHANGE_RATES_URL = "https://csfloat.com/api/v1/meta/exchange-rates"

        internal fun toEur(minPriceCents: Double, eur: Double): Double = round(minPriceCents * eur) / 100.0

        internal fun parseEurRate(reader: Reader): Double? = JsonParser.parseReader(reader)
            .objectOrNull()
            ?.get("data")
            ?.objectOrNull()
            ?.get("eur")
            ?.positiveNumberOrNull()

        internal fun parsePriceList(reader: Reader, eur: Double): Map<String, Double> {
            val prices = TreeMap<String, Double>(String.CASE_INSENSITIVE_ORDER)
            val json = JsonReader(reader)
            json.beginArray()
            while (json.hasNext()) {
                val entry = JsonParser.parseReader(json).objectOrNull() ?: continue
                val name = entry.get("market_hash_name")
                    ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
                    ?.asString
                    ?.takeIf { it.isNotBlank() }
                    ?: continue
                val minPrice = entry.get("min_price")?.positiveNumberOrNull() ?: continue
                val price = toEur(minPrice, eur).takeIf { it.isFinite() } ?: continue
                prices.putIfAbsent(name.trim(), price)
            }
            json.endArray()
            check(json.peek() == JsonToken.END_DOCUMENT)
            return prices
        }

        private fun JsonElement.objectOrNull() = takeIf { it.isJsonObject }?.asJsonObject

        private fun JsonElement.positiveNumberOrNull(): Double? =
            takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
                ?.asDouble
                ?.takeIf { it.isFinite() && it > 0 }
    }
}
