package dev.jagoba.skinholder.dataservice.api

import dev.jagoba.skinholder.dataservice.MarketFeedLimitException
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketFeedClientTest {

    @Test
    fun cancelsTheOkHttpCallWhenTheQueryIsCancelled() = runBlocking<Unit> {
        val requestStarted = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Call>()
        val releaseCall = CountDownLatch(1)
        val client = OkHttpClient.Builder()
            .eventListener(
                object : EventListener() {
                    override fun canceled(call: Call) {
                        cancelled.complete(call)
                    }
                },
            )
            .addInterceptor {
                requestStarted.complete(Unit)
                releaseCall.await(5, TimeUnit.SECONDS)
                throw IOException("No response")
            }
            .build()

        try {
            withTimeout(5_000) {
                val query = launch {
                    val body = MarketFeedClient(client).download("https://prices.example/") { it.readText() }
                    error("Unexpected response: $body")
                }
                requestStarted.await()
                query.cancelAndJoin()
                assertTrue(cancelled.await().isCanceled())
            }
        } finally {
            releaseCall.countDown()
        }
    }

    @Test
    fun followsRedirectAcrossOriginsWithoutApiCredentials() = runBlocking {
        LocalHttpServer { _, output ->
            LocalHttpServer.writeResponse(
                output,
                "200 OK",
                """{"ok":true}""".toByteArray(Charsets.UTF_8),
                mapOf("Content-Type" to "application/json"),
            )
        }.use { target ->
            LocalHttpServer { _, output ->
                LocalHttpServer.writeResponse(
                    output,
                    "302 Found",
                    headers = mapOf(
                        "Location" to target.url("/feed.json"),
                        "Set-Cookie" to "session=secret",
                    ),
                )
            }.use { origin ->
                listOf(marketClientBuilder().build(), BuffPriceApi.buffClient()).forEach { client ->
                    val body = MarketFeedClient(client).download(origin.url("/start")) { it.readText() }
                    assertEquals("""{"ok":true}""", body)
                }

                assertEquals(2, origin.requests.size)
                assertEquals(2, target.requests.size)
                (origin.requests + target.requests).forEach { request ->
                    assertEquals("GET", request.method)
                    assertNull(request.header("Authorization"))
                    assertNull(request.header("Cookie"))
                }
            }
        }
    }

    @Test
    fun cancelsInFlightDownloadAfterHeadersWhileReadingBody() = runBlocking<Unit> {
        val readingBody = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Call>()
        val releaseServer = CountDownLatch(1)
        val client = marketClientBuilder()
            .eventListener(
                object : EventListener() {
                    override fun canceled(call: Call) {
                        cancelled.complete(call)
                    }
                },
            )
            .build()

        LocalHttpServer { _, output ->
            output.write(
                (
                    "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: application/json\r\n" +
                        "Connection: close\r\n\r\n" +
                        "{\"A\":"
                    ).toByteArray(Charsets.UTF_8),
            )
            output.flush()
            releaseServer.await(5, TimeUnit.SECONDS)
        }.use { server ->
            try {
                withTimeout(5_000) {
                    val query = launch {
                        val body = MarketFeedClient(client).download(server.url("/slow")) { reader ->
                            val chunk = CharArray(5)
                            assertTrue(reader.read(chunk) > 0)
                            readingBody.complete(Unit)
                            reader.readText()
                        }
                        error("Unexpected response: $body")
                    }
                    readingBody.await()
                    query.cancelAndJoin()
                    assertTrue(cancelled.await().isCanceled())
                }
            } finally {
                releaseServer.countDown()
            }
        }
    }

    @Test
    fun timesOutWhenBodyStallsAfterHeaders() {
        val releaseServer = CountDownLatch(1)
        val client = marketClientBuilder()
            .callTimeout(300, TimeUnit.MILLISECONDS)
            .build()

        LocalHttpServer { _, output ->
            output.write(
                (
                    "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: application/json\r\n" +
                        "Connection: close\r\n\r\n" +
                        "{\"A\":"
                    ).toByteArray(Charsets.UTF_8),
            )
            output.flush()
            releaseServer.await(5, TimeUnit.SECONDS)
        }.use { server ->
            try {
                val error = assertThrows(InterruptedIOException::class.java) {
                    runBlocking {
                        withTimeout(5_000) {
                            val body = MarketFeedClient(client).download(server.url("/stall")) { it.readText() }
                            error("Unexpected response: $body")
                        }
                    }
                }
                assertEquals(
                    "Buff price list unavailable (category=timeout, http=none)",
                    marketFailureLog("Buff price list", error),
                )
            } finally {
                releaseServer.countDown()
            }
        }
    }

    @Test
    fun enforcesDecompressedByteLimitForPlainAndGzipResponses() = runBlocking<Unit> {
        assertEquals(32L * 1024 * 1024, MAX_FEED_DECOMPRESSED_BYTES)

        val limit = 1024L
        val exactPayload = "a".repeat(limit.toInt()).toByteArray(Charsets.UTF_8)
        val oversizedPayload = "a".repeat(limit.toInt() + 1).toByteArray(Charsets.UTF_8)
        val gzipBombPayload = "a".repeat(limit.toInt() * 8).toByteArray(Charsets.UTF_8)
        val feed = MarketFeedClient(marketClientBuilder().build(), maxDecompressedBytes = limit)

        LocalHttpServer { request, output ->
            when (request.path) {
                "/plain-exact" -> LocalHttpServer.writeResponse(output, "200 OK", exactPayload)
                "/plain-over" -> LocalHttpServer.writeResponse(output, "200 OK", oversizedPayload)
                "/gzip-exact" -> LocalHttpServer.writeGzipResponse(output, "200 OK", exactPayload)
                "/gzip-over" -> LocalHttpServer.writeGzipResponse(output, "200 OK", gzipBombPayload)
                else -> LocalHttpServer.writeResponse(output, "404 Not Found")
            }
        }.use { server ->
            assertEquals(limit.toInt(), feed.download(server.url("/plain-exact")) { it.readText() }.length)
            assertEquals(limit.toInt(), feed.download(server.url("/gzip-exact")) { it.readText() }.length)

            assertThrows(MarketFeedLimitException::class.java) {
                runBlocking {
                    val body = feed.download(server.url("/plain-over")) { it.readText() }
                    error("Unexpected response: $body")
                }
            }
            assertThrows(MarketFeedLimitException::class.java) {
                runBlocking {
                    val body = feed.download(server.url("/gzip-over")) { it.readText() }
                    error("Unexpected response: $body")
                }
            }
        }
    }
}
