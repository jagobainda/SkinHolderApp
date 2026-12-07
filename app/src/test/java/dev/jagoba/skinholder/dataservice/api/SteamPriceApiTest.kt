package dev.jagoba.skinholder.dataservice.api

import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SteamPriceApiTest {

    @Test
    fun buildsUrlWithFixedParametersAndEncodedName() {
        val url = SteamPriceApi.buildUrl("AK-47 | Redline (Field-Tested)")

        assertEquals(
            "https://steamcommunity.com/market/priceoverview/?country=ES&currency=3&appid=730" +
                "&market_hash_name=AK-47%20%7C%20Redline%20%28Field-Tested%29",
            url,
        )
    }

    @Test
    fun encodesEachSpaceOnceAndKeepsDoubleSpaces() {
        assertEquals("Chroma%20Case", assertSingleMarketHashName("Chroma Case"))
        assertEquals(
            "Sticker%20%7C%20Ninjas%20in%20Pyjamas%20%20%7C%20Katowice%202015",
            assertSingleMarketHashName("Sticker | Ninjas in Pyjamas  | Katowice 2015"),
        )
    }

    @Test
    fun specialCharactersStayInsideTheSingleMarketHashNameParameter() {
        val names = listOf(
            "★ Karambit | Doppler (Factory New)",
            "StatTrak™ M4A4 | Howl (Minimal Wear)",
            "Sticker | Team & Friends",
            "Name #1 = a?b+c%20d",
            "100% & more",
        )

        names.forEach { name ->
            val encodedName = assertSingleMarketHashName(name)

            assertEquals(name, URI("?q=$encodedName").query.substringAfter("q="))
            assertTrue(encodedName.none { it in " &#=?+|" })
        }
    }

    @Test
    fun controlCharactersLoneSurrogatesEmptyAndHugeNamesKeepTheUrlShape() {
        val names = listOf("a\r\nb\t\u0000", "\uD83D", "x\uDC00y", "", "a".repeat(100_000))

        names.forEach { assertSingleMarketHashName(it) }
    }

    private fun assertSingleMarketHashName(name: String): String {
        val uri = URI(SteamPriceApi.buildUrl(name))
        val parameters = uri.rawQuery.split("&").map { it.substringBefore("=") to it.substringAfter("=") }

        assertEquals("https", uri.scheme)
        assertEquals("steamcommunity.com", uri.host)
        assertEquals("/market/priceoverview/", uri.path)
        assertNull(uri.rawFragment)
        assertEquals(listOf("country", "currency", "appid", "market_hash_name"), parameters.map { it.first })
        return parameters.last().second
    }
}
