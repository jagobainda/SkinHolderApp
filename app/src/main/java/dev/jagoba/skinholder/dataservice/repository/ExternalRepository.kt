package dev.jagoba.skinholder.dataservice.repository

import dev.jagoba.skinholder.dataservice.api.CSFloatApi
import dev.jagoba.skinholder.dataservice.api.GamerPayApi
import dev.jagoba.skinholder.models.steam.GamerPayItemInfo
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

class ExternalRepository @Inject constructor(
    private val gamerPayApi: GamerPayApi,
    private val csFloatApi: CSFloatApi,
) {

    suspend fun getGamerPayPrices(): Result<List<GamerPayItemInfo>> = try {
        Result.success(gamerPayApi.fetchPrices())
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun getCSFloatPrices(): Result<Map<String, Double>> = try {
        Result.success(csFloatApi.fetchPrices())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
