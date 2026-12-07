package dev.jagoba.skinholder.dataservice.repository

import dev.jagoba.skinholder.dataservice.MarketPrices
import dev.jagoba.skinholder.dataservice.api.BuffPriceApi
import dev.jagoba.skinholder.dataservice.api.CSFloatApi
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

class ExternalRepository @Inject constructor(
    private val csFloatApi: CSFloatApi,
    private val buffPriceApi: BuffPriceApi,
) {

    internal suspend fun getMarketPrices() = coroutineScope {
        val eur = csFloatApi.fetchEurRate() ?: return@coroutineScope MarketPrices() to MarketPrices()
        val csFloat = async { csFloatApi.fetchPrices(eur) }
        val buff = async { buffPriceApi.fetchPrices(eur) }
        csFloat.await() to buff.await()
    }
}
