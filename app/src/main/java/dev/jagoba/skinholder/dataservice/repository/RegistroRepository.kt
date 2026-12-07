package dev.jagoba.skinholder.dataservice.repository

import dev.jagoba.skinholder.dataservice.api.RegistroApiService
import dev.jagoba.skinholder.models.registros.CreateRegistroRequest
import java.net.HttpURLConnection
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import retrofit2.HttpException

class RegistroRepository @Inject constructor(private val api: RegistroApiService) {

    private val _updates = MutableStateFlow(0)
    internal val updates = _updates.asStateFlow()

    suspend fun getLatestRegistro() = requestResult {
        val response = api.getLatestRegistro()
        when {
            response.code() == HttpURLConnection.HTTP_NOT_FOUND -> {
                response.errorBody()?.close()
                null
            }

            response.isSuccessful -> checkNotNull(response.body())

            else -> throw HttpException(response)
        }
    }

    suspend fun getRegistros() = requestResult { api.getRegistros() }

    suspend fun createRegistro(request: CreateRegistroRequest) = requestResult {
        api.createRegistro(request).also { _updates.update { revision -> revision + 1 } }
    }

    suspend fun getRegistroPrices(id: Long) = requestResult { api.getRegistroPrices(id) }

    suspend fun deleteRegistro(id: Long) = requestResult {
        api.deleteRegistro(id)
        _updates.update { it + 1 }
    }
}
