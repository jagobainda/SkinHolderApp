package dev.jagoba.skinholder.dataservice.api

import dev.jagoba.skinholder.models.Logger
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Test

class LogApiServiceTest {

    @Test
    fun postsLogWithoutAnyUserIdentity() = runBlocking {
        val requests = mutableListOf<Request>()
        val api = contractRetrofit {
            requests += it
            204 to ""
        }.create(LogApiService::class.java)

        api.addLog(Logger("Market unavailable", 2, 2))

        val request = requests.single()
        assertEquals("POST /Log/AddLog", "${request.method} ${request.url.encodedPath}")
        assertEquals(setOf("logDescription", "logTypeId", "logPlaceId"), request.jsonBody().keySet())
    }
}
