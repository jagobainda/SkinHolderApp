package dev.jagoba.skinholder.dataservice.repository

import dev.jagoba.skinholder.dataservice.api.ExternalApiService
import dev.jagoba.skinholder.dataservice.api.GamerPayApi
import dev.jagoba.skinholder.models.steam.GamerPayItemInfo
import javax.inject.Inject

class ExternalRepository @Inject constructor(
    private val api: ExternalApiService,
    private val gamerPayApi: GamerPayApi,
) {

    suspend fun getGamerPayPrices(): Result<List<GamerPayItemInfo>> = try {
        Result.success(gamerPayApi.fetchPrices())
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun getCSFloatPrices(itemNames: List<String>): Result<Map<String, Double>> = try {
        val response = api.getCSFloatPrices(itemNames)
        if (response.isSuccessful) {
            Result.success(response.body() ?: emptyMap())
        } else {
            Result.failure(Exception("Error ${response.code()}: ${response.message()}"))
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}
