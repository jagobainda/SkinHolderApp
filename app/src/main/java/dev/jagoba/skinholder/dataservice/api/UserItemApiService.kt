package dev.jagoba.skinholder.dataservice.api

import dev.jagoba.skinholder.models.items.CreateUserItemRequest
import dev.jagoba.skinholder.models.items.UpdateUserItemRequest
import dev.jagoba.skinholder.models.items.UserItem
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface UserItemApiService {
    @GET("UserItems")
    suspend fun getUserItems(): List<UserItem>

    @POST("UserItems")
    suspend fun addUserItem(@Body request: CreateUserItemRequest): UserItem

    @PUT("UserItems/{id}")
    suspend fun updateUserItem(@Path("id") id: Long, @Body request: UpdateUserItemRequest): UserItem

    @DELETE("UserItems/{id}")
    suspend fun deleteUserItem(@Path("id") id: Long)
}
