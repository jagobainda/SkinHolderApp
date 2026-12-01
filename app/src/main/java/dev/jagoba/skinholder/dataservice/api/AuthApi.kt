package dev.jagoba.skinholder.dataservice.api

import dev.jagoba.skinholder.models.auth.AuthMeResponse
import dev.jagoba.skinholder.models.auth.LoginRequest
import dev.jagoba.skinholder.models.auth.RefreshTokenRequest
import dev.jagoba.skinholder.models.auth.TokenResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface AuthApi {

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<TokenResponse>

    @POST("auth/refresh")
    suspend fun refresh(@Body request: RefreshTokenRequest): Response<TokenResponse>

    @POST("auth/logout")
    suspend fun logout(@Body request: RefreshTokenRequest): Response<Unit>

    @GET("auth/me")
    suspend fun me(): Response<AuthMeResponse>
}
