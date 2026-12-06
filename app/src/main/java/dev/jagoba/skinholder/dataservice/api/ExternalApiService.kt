package dev.jagoba.skinholder.dataservice.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface ExternalApiService {

    @POST("ApiQuery/GetCSFloatPrices")
    suspend fun getCSFloatPrices(@Body itemNames: List<String>): Response<Map<String, Double>>
}
