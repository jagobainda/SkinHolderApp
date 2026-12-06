package dev.jagoba.skinholder.logic

import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import dev.jagoba.skinholder.models.SteamPriceResponse
import dev.jagoba.skinholder.models.steam.SteamItemInfo
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SteamPriceLogic(
    private val fetch: suspend (String) -> SteamPriceResponse,
    private val now: () -> Long = { TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) },
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    private val logWarning: (String) -> Unit = { Log.w(TAG, it) },
    private val logError: (String) -> Unit = { Log.e(TAG, it) },
) {

    private val requestMutex = Mutex()
    private var lastRequestStart: Long? = null

    suspend fun fetchPrice(marketHashName: String): SteamItemInfo {
        var rateLimitWaits = 0
        var transientFailures = 0
        while (true) {
            val response = try {
                request(marketHashName)
            } catch (_: IOException) {
                currentCoroutineContext().ensureActive()
                null
            }
            when {
                response != null && response.statusCode in 200..299 -> return parse(marketHashName, response.body)

                response?.statusCode == TOO_MANY_REQUESTS -> {
                    if (rateLimitWaits == MAX_RATE_LIMIT_WAITS) return failed(marketHashName)
                    rateLimitWaits++
                    logWarning("Steam rate limit for $marketHashName, waiting $RATE_LIMIT_WAIT_MS ms")
                    sleep(RATE_LIMIT_WAIT_MS)
                }

                else -> {
                    transientFailures++
                    if (transientFailures == MAX_TRANSIENT_FAILURES) return failed(marketHashName)
                    sleep(TRANSIENT_WAIT_MS)
                }
            }
        }
    }

    private suspend fun request(marketHashName: String): SteamPriceResponse = requestMutex.withLock {
        lastRequestStart?.let { awaitInterval(it) }
        lastRequestStart = now()
        fetch(marketHashName)
    }

    private suspend fun awaitInterval(lastStart: Long) {
        while (true) {
            val remaining = MIN_REQUEST_INTERVAL_MS - (now() - lastStart)
            if (remaining <= 0) return
            sleep(remaining)
        }
    }

    private fun failed(marketHashName: String): SteamItemInfo {
        logError("Steam price failed for $marketHashName")
        return SteamItemInfo(hashName = marketHashName, price = -1.0, isError = true)
    }

    private fun parse(marketHashName: String, body: String?): SteamItemInfo {
        val json = parseObject(body)
        val lowestPrice = json?.priceOf("lowest_price")
        if (lowestPrice != null) return SteamItemInfo(hashName = marketHashName, price = lowestPrice)
        val medianPrice = json?.priceOf("median_price")
        return SteamItemInfo(hashName = marketHashName, price = medianPrice ?: -1.0, isWarning = true)
    }

    private fun parseObject(body: String?): JsonObject? = try {
        JsonParser.parseString(body.orEmpty()).takeIf { it.isJsonObject }?.asJsonObject
    } catch (_: JsonParseException) {
        null
    }

    private fun JsonObject.priceOf(field: String): Double? = get(field)
        ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
        ?.asString
        ?.filter { it in '0'..'9' || it == ',' || it == '.' || it == '-' }
        ?.replace("--", "00")
        ?.replace(".", "")
        ?.replace(',', '.')
        ?.toDoubleOrNull()
        ?.takeIf { it.isFinite() && it > 0 }

    companion object {
        private const val TAG = "SteamPriceLogic"
        private const val TOO_MANY_REQUESTS = 429
        private const val MIN_REQUEST_INTERVAL_MS = 3_400L
        private const val RATE_LIMIT_WAIT_MS = 65_000L
        private const val TRANSIENT_WAIT_MS = 5_000L
        private const val MAX_RATE_LIMIT_WAITS = 3
        private const val MAX_TRANSIENT_FAILURES = 3
    }
}
