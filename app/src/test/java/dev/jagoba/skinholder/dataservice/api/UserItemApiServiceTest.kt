package dev.jagoba.skinholder.dataservice.api

import dev.jagoba.skinholder.dataservice.repository.UserItemRepository
import dev.jagoba.skinholder.models.items.CreateUserItemRequest
import dev.jagoba.skinholder.models.items.UpdateUserItemRequest
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException

class UserItemApiServiceTest {

    @Test
    fun sendsExplicitNullWithoutUserIdentityOnCreateAndUpdate() = runBlocking {
        val requests = mutableListOf<Request>()
        val api = contractRetrofit { request ->
            requests += request
            (if (request.method == "POST") 201 else 200) to RESPONSE
        }.create(UserItemApiService::class.java)

        val position = api.addUserItem(CreateUserItemRequest(17, 3, null))
        assertEquals(5_000_000_001L, position.userItemId)
        assertNull(position.precioMedioCompra)
        api.updateUserItem(position.userItemId, UpdateUserItemRequest(3, null))

        val (post, put) = requests
        assertEquals("POST /UserItems", "${post.method} ${post.url.encodedPath}")
        assertEquals(setOf("itemId", "cantidad", "precioMedioCompra"), post.jsonBody().keySet())
        assertTrue(post.jsonBody()["precioMedioCompra"].isJsonNull)
        assertEquals("PUT /UserItems/5000000001", "${put.method} ${put.url.encodedPath}")
        assertEquals(setOf("cantidad", "precioMedioCompra"), put.jsonBody().keySet())
        assertTrue(put.jsonBody()["precioMedioCompra"].isJsonNull)
    }

    @Test
    fun sendsPurchasePriceAsADecimalNumberAndDeletesByRouteId() = runBlocking {
        val requests = mutableListOf<Request>()
        val api = contractRetrofit { request ->
            requests += request
            if (request.method == "DELETE") 204 to "" else 201 to RESPONSE
        }.create(UserItemApiService::class.java)

        api.addUserItem(CreateUserItemRequest(17, 3, BigDecimal("99999999.99")))
        api.deleteUserItem(5_000_000_001L)

        assertEquals(BigDecimal("99999999.99"), requests.first().jsonBody()["precioMedioCompra"].asBigDecimal)
        val delete = requests.last()
        assertEquals("DELETE /UserItems/5000000001", "${delete.method} ${delete.url.encodedPath}")
        assertNull(delete.body)
    }

    @Test
    fun exposesConflictAndMissingPositionStatusesToTheUi() = runBlocking {
        val repo = UserItemRepository(
            contractRetrofit { request -> (if (request.method == "POST") 409 else 404) to "{}" }
                .create(UserItemApiService::class.java),
        )

        val add = repo.addUserItem(CreateUserItemRequest(17, 1, null))
        val update = repo.updateUserItem(5_000_000_001L, UpdateUserItemRequest(1, null))
        val delete = repo.deleteUserItem(5_000_000_001L)

        assertEquals(409, (add.exceptionOrNull() as? HttpException)?.code())
        assertEquals(404, (update.exceptionOrNull() as? HttpException)?.code())
        assertEquals(404, (delete.exceptionOrNull() as? HttpException)?.code())
    }

    private companion object {
        const val RESPONSE = """
            {"userItemId":5000000001,"itemId":17,"marketHashName":"Chroma Case","cantidad":3,"precioMedioCompra":null}
        """
    }
}
