package dev.jagoba.skinholder.dataservice.api

import dev.jagoba.skinholder.models.SteamPriceResponse
import java.net.URI
import java.net.URLEncoder
import javax.inject.Inject
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

class SteamPriceApi @Inject constructor() {

    suspend fun fetchPrice(marketHashName: String): SteamPriceResponse = runInterruptible(Dispatchers.IO) {
        val connection = URI(buildUrl(marketHashName)).toURL().openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            val statusCode = connection.responseCode
            val body = if (statusCode in SUCCESS_CODES) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
            SteamPriceResponse(statusCode, body)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val TIMEOUT_MS = 15_000
        private const val BASE_URL =
            "https://steamcommunity.com/market/priceoverview/?country=ES&currency=3&appid=730&market_hash_name="
        private val SUCCESS_CODES = 200..299

        internal fun buildUrl(marketHashName: String): String =
            BASE_URL + URLEncoder.encode(marketHashName, "UTF-8").replace("+", "%20")
    }
}
