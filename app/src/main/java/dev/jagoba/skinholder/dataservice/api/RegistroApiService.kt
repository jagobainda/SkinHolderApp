package dev.jagoba.skinholder.dataservice.api

import dev.jagoba.skinholder.models.registros.CreateRegistroRequest
import dev.jagoba.skinholder.models.registros.Registro
import dev.jagoba.skinholder.models.registros.RegistroPrice
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface RegistroApiService {
    @GET("Registros")
    suspend fun getRegistros(): List<Registro>

    @GET("Registros/last")
    suspend fun getLatestRegistro(): Response<Registro>

    @POST("Registros")
    suspend fun createRegistro(@Body request: CreateRegistroRequest): Registro

    @GET("Registros/{id}/precios")
    suspend fun getRegistroPrices(@Path("id") id: Long): List<RegistroPrice>

    @DELETE("Registros/{id}")
    suspend fun deleteRegistro(@Path("id") id: Long)
}
