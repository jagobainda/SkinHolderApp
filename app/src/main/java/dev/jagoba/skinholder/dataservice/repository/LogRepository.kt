package dev.jagoba.skinholder.dataservice.repository

import dev.jagoba.skinholder.dataservice.api.LogApiService
import dev.jagoba.skinholder.models.Logger
import javax.inject.Inject
import retrofit2.HttpException

class LogRepository @Inject constructor(private val api: LogApiService) {

    suspend fun addLog(logger: Logger) = requestResult {
        val response = api.addLog(logger)
        if (!response.isSuccessful) throw HttpException(response)
    }
}
