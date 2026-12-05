package dev.jagoba.skinholder.dataservice.api

import dev.jagoba.skinholder.models.dashboard.StatsSummaryResponse
import retrofit2.Response
import retrofit2.http.GET

interface StatsApiService {

    @GET("stats/summary")
    suspend fun getSummary(): Response<StatsSummaryResponse>
}
