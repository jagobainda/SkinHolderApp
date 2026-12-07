package dev.jagoba.skinholder.dataservice.api

import dev.jagoba.skinholder.dataservice.repository.RegistroRepository
import dev.jagoba.skinholder.models.registros.CreateRegistroRequest
import dev.jagoba.skinholder.models.registros.RegistroPriceInput
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RegistroApiServiceTest {

    @Test
    fun createsAnAtomicRegistroWithOnePostAndReadsServerTotals() = runBlocking {
        val requests = mutableListOf<Request>()
        val repo = RegistroRepository(
            contractRetrofit {
                requests += it
                201 to
                    """{"registroId":7,"fechaHora":"2026-12-06T23:10:00+01:00","totalSteam":null,"totalCsFloat":8.85,"totalBuff":null}"""
            }.create(RegistroApiService::class.java),
        )

        val response = repo.createRegistro(
            CreateRegistroRequest(
                listOf(
                    RegistroPriceInput(17, null, BigDecimal("2.95"), null),
                    RegistroPriceInput(18, null, null, null),
                ),
            ),
        ).getOrThrow()

        val request = requests.single()
        assertEquals("POST /Registros", "${request.method} ${request.url.encodedPath}")
        val body = request.jsonBody()
        assertEquals(setOf("precios"), body.keySet())
        val prices = body["precios"].asJsonArray
        assertEquals(2, prices.size())
        val first = prices[0].asJsonObject
        val second = prices[1].asJsonObject
        assertEquals(setOf("itemId", "precioSteam", "precioCsFloat", "precioBuff"), first.keySet())
        assertEquals(first.keySet(), second.keySet())
        assertEquals(17, first["itemId"].asInt)
        assertEquals(18, second["itemId"].asInt)
        assertTrue(first["precioSteam"].isJsonNull)
        assertTrue(first["precioBuff"].isJsonNull)
        assertEquals(BigDecimal("2.95"), first["precioCsFloat"].asBigDecimal)
        assertNull(response.totalSteam)
        assertNull(response.totalBuff)
        assertEquals(BigDecimal("8.85"), response.totalCsFloat)
        assertEquals("2026-12-06T23:10:00+01:00", response.fechaHora)
    }

    @Test
    fun readsHistoryAndTreatsAMissingLastRegistroAsEmpty() = runBlocking {
        val requests = mutableListOf<Request>()
        val repo = RegistroRepository(
            contractRetrofit { request ->
                requests += request
                when (request.url.encodedPath) {
                    "/Registros" -> 200 to "[]"

                    "/Registros/last" -> 404 to "{}"

                    "/Registros/7/precios" -> 200 to """
                        [{"itemId":17,"marketHashName":"Chroma Case","cantidad":3,"precioMedioCompra":2.15,
                        "precioSteam":null,"precioCsFloat":2.95,"precioBuff":2.80}]
                    """.trimIndent()

                    "/Registros/7" -> 204 to ""

                    else -> error("Unexpected path")
                }
            }.create(RegistroApiService::class.java),
        )

        assertEquals(emptyList<Any>(), repo.getRegistros().getOrThrow())
        assertNull(repo.getLatestRegistro().getOrThrow())
        val detail = repo.getRegistroPrices(7).getOrThrow().single()
        assertEquals(17, detail.itemId)
        assertEquals(3, detail.cantidad)
        assertEquals(BigDecimal("2.15"), detail.precioMedioCompra)
        assertNull(detail.precioSteam)
        assertEquals(BigDecimal("2.80"), detail.precioBuff)
        repo.deleteRegistro(7).getOrThrow()
        assertEquals(
            listOf("GET /Registros", "GET /Registros/last", "GET /Registros/7/precios", "DELETE /Registros/7"),
            requests.map { "${it.method} ${it.url.encodedPath}" },
        )
        assertTrue(requests.all { it.url.query == null })
    }
}
