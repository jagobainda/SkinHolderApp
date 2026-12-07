package dev.jagoba.skinholder.dataservice.repository

import dev.jagoba.skinholder.dataservice.api.UserItemApiService
import dev.jagoba.skinholder.models.items.CreateUserItemRequest
import dev.jagoba.skinholder.models.items.UpdateUserItemRequest
import javax.inject.Inject

class UserItemRepository @Inject constructor(private val api: UserItemApiService) {

    suspend fun getUserItems() = requestResult { api.getUserItems() }

    suspend fun addUserItem(request: CreateUserItemRequest) = requestResult { api.addUserItem(request) }

    suspend fun updateUserItem(id: Long, request: UpdateUserItemRequest) =
        requestResult { api.updateUserItem(id, request) }

    suspend fun deleteUserItem(id: Long) = requestResult { api.deleteUserItem(id) }
}
