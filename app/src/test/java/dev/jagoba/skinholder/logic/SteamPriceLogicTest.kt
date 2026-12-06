package dev.jagoba.skinholder.logic

import dev.jagoba.skinholder.models.SteamPriceResponse
import dev.jagoba.skinholder.models.steam.SteamItemInfo
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SteamPriceLogicTest {

    @Test
    fun parsesLowestPriceFormats() = runBlocking {
        val cases = mapOf(
            "25,--€" to 25.0,
            "1.234,56€" to 1234.56,
            "0,03€" to 0.03,
            "12.345,--€" to 12345.0,
            "1 234,56 €" to 1234.56,
            "7,50 €" to 7.5,
        )

        cases.forEach { (lowestPrice, expected) ->
            val result = priceFor("""{"success":true,"lowest_price":"$lowestPrice","volume":"77"}""")

            assertEquals(SteamItemInfo(hashName = NAME, price = expected), result)
        }
    }

    @Test
    fun usesMedianPriceAsWarningWhenLowestPriceIsMissing() = runBlocking {
        val result = priceFor("""{"success":true,"volume":"77","median_price":"24,18€"}""")

        assertEquals(SteamItemInfo(hashName = NAME, price = 24.18, isWarning = true), result)
    }

    @Test
    fun usesMedianPriceAsWarningWhenLowestPriceIsNotNumeric() = runBlocking {
        val result = priceFor("""{"success":true,"lowest_price":"N/A","median_price":"1.000,--€"}""")

        assertEquals(SteamItemInfo(hashName = NAME, price = 1000.0, isWarning = true), result)
    }

    @Test
    fun usesMedianPriceAsWarningWhenLowestPriceIsANumber() = runBlocking {
        val result = priceFor("""{"success":true,"lowest_price":25.5,"median_price":"24,18€"}""")

        assertEquals(SteamItemInfo(hashName = NAME, price = 24.18, isWarning = true), result)
    }

    @Test
    fun lowestPriceWithNonAsciiDigitsIsNotParseable() = runBlocking {
        val result = priceFor("""{"success":true,"lowest_price":"٢٥,٠٠€"}""")

        assertEquals(SteamItemInfo(hashName = NAME, price = -1.0, isWarning = true), result)
    }

    @Test
    fun bodiesWithoutPriceAreWarningsWithoutPrice() = runBlocking {
        val bodies = listOf(
            null,
            "",
            "null",
            "{not json",
            "[1,2]",
            "\"text\"",
            """{"success":false}""",
            """{"success":true,"volume":"3"}""",
            """{"success":true,"lowest_price":"abc"}""",
            """{"success":true,"lowest_price":{"value":1}}""",
        )

        bodies.forEach { body ->
            assertEquals(SteamItemInfo(hashName = NAME, price = -1.0, isWarning = true), priceFor(body))
        }
    }

    @Test
    fun extremeLowestPricesAndDeepNestingAreWarningsWithoutPrice() = runBlocking {
        val bodies = listOf("9".repeat(400), "-5,00€", "0,--€", "\\ud800")
            .map { """{"success":true,"lowest_price":"$it"}""" } + "[".repeat(100_000)

        bodies.forEach { body ->
            assertEquals(SteamItemInfo(hashName = NAME, price = -1.0, isWarning = true), priceFor(body))
        }
    }

    @Test
    fun cancellationWhileFetchIsSuspendedReleasesTheLock() = runBlocking {
        val started = CompletableDeferred<Unit>()
        var calls = 0
        val logic = FakeClock().logic { _ ->
            calls++
            if (calls == 1) {
                started.complete(Unit)
                awaitCancellation()
            }
            ok()
        }

        val job = launch { logic.fetchPrice(NAME) }
        started.await()
        job.cancelAndJoin()

        assertEquals(SteamItemInfo(hashName = NAME, price = 25.0), withTimeout(1_000) { logic.fetchPrice(NAME) })
    }

    @Test
    fun unexpectedFetchExceptionPropagatesAndReleasesTheLock() = runBlocking {
        var calls = 0
        val logic = FakeClock().logic { _ ->
            calls++
            if (calls == 1) throw IllegalStateException("unexpected")
            ok()
        }

        val thrown = runCatching { logic.fetchPrice(NAME) }.exceptionOrNull()

        assertTrue(thrown is IllegalStateException)
        assertEquals(SteamItemInfo(hashName = NAME, price = 25.0), withTimeout(1_000) { logic.fetchPrice(NAME) })
    }

    @Test
    fun keepsAtLeastMinimumIntervalAndAtMostEighteenRequestsPerMinute() = runBlocking {
        val clock = FakeClock()
        val starts = mutableListOf<Long>()
        var calls = 0
        val logic = clock.logic { _ ->
            starts.add(clock.time)
            calls++
            when {
                calls % 7 == 0 -> SteamPriceResponse(429, null)
                calls % 5 == 0 -> throw IOException("reset")
                calls % 3 == 0 -> SteamPriceResponse(503, null)
                else -> ok()
            }
        }

        repeat(30) { logic.fetchPrice("$NAME $it") }

        assertTrue(starts.size >= 40)
        starts.zipWithNext().forEach { (previous, next) -> assertTrue(next - previous >= 3_400) }
        starts.forEach { start -> assertTrue(starts.count { it >= start && it < start + 60_000 } <= 18) }
    }

    @Test
    fun waitsThreeTimesOnRateLimitAndSucceedsOnFourthAttempt() = runBlocking {
        val clock = FakeClock()
        var calls = 0
        val logic = clock.logic { _ ->
            calls++
            if (calls <= 3) SteamPriceResponse(429, null) else ok()
        }

        val result = logic.fetchPrice(NAME)

        assertEquals(SteamItemInfo(hashName = NAME, price = 25.0), result)
        assertEquals(4, calls)
        assertEquals(listOf(65_000L, 65_000L, 65_000L), clock.sleeps)
    }

    @Test
    fun failsAfterFourRateLimitedRequests() = runBlocking {
        val clock = FakeClock()
        var calls = 0
        val logic = clock.logic { _ ->
            calls++
            SteamPriceResponse(429, null)
        }

        val result = logic.fetchPrice(NAME)

        assertEquals(SteamItemInfo(hashName = NAME, price = -1.0, isError = true), result)
        assertEquals(4, calls)
        assertEquals(listOf(65_000L, 65_000L, 65_000L), clock.sleeps)
    }

    @Test
    fun failsAfterThreeTransientFailures() = runBlocking {
        val clock = FakeClock()
        val failures = listOf<() -> SteamPriceResponse>(
            { SteamPriceResponse(500, null) },
            { throw SocketTimeoutException("timeout") },
            { SteamPriceResponse(403, null) },
        )
        var calls = 0
        val logic = clock.logic { _ -> failures[calls++]() }

        val result = logic.fetchPrice(NAME)

        assertEquals(SteamItemInfo(hashName = NAME, price = -1.0, isError = true), result)
        assertEquals(3, calls)
        assertEquals(listOf(5_000L, 5_000L), clock.sleeps)
    }

    @Test
    fun succeedsAfterTransientFailureWithoutWarning() = runBlocking {
        val clock = FakeClock()
        var calls = 0
        val logic = clock.logic { _ ->
            calls++
            if (calls == 1) SteamPriceResponse(502, null) else ok()
        }

        assertEquals(SteamItemInfo(hashName = NAME, price = 25.0), logic.fetchPrice(NAME))
    }

    @Test
    fun mixedFailuresNeverExceedSixRequestsPerItem() = runBlocking {
        val endings = listOf(SteamPriceResponse(429, null), SteamPriceResponse(500, null))

        endings.forEach { ending ->
            val clock = FakeClock()
            var calls = 0
            val logic = clock.logic { _ ->
                calls++
                when (calls) {
                    1, 3, 5 -> SteamPriceResponse(429, null)
                    2 -> SteamPriceResponse(500, null)
                    4 -> throw IOException("reset")
                    else -> ending
                }
            }

            val result = logic.fetchPrice(NAME)

            assertEquals(SteamItemInfo(hashName = NAME, price = -1.0, isError = true), result)
            assertEquals(6, calls)
        }
    }

    @Test
    fun cancellationDuringRateLimitWaitPropagates() = runBlocking {
        val waiting = CompletableDeferred<Unit>()
        var calls = 0
        var thrown: Throwable? = null
        val logic = SteamPriceLogic(
            fetch = {
                calls++
                SteamPriceResponse(429, null)
            },
            now = { 0L },
            sleep = {
                waiting.complete(Unit)
                awaitCancellation()
            },
            logWarning = {},
            logError = {},
        )

        val job = launch {
            try {
                logic.fetchPrice(NAME)
            } catch (e: CancellationException) {
                thrown = e
                throw e
            }
        }
        waiting.await()
        job.cancelAndJoin()

        assertTrue(job.isCancelled)
        assertTrue(thrown is CancellationException)
        assertEquals(1, calls)
    }

    @Test
    fun cancellationDuringTransientFailurePropagatesInsteadOfError() = runBlocking {
        var calls = 0
        var result: SteamItemInfo? = null
        var thrown: Throwable? = null
        val logic = FakeClock().logic { _ ->
            calls++
            if (calls == 3) currentCoroutineContext().cancel()
            throw InterruptedIOException("interrupted")
        }

        val job = launch {
            try {
                result = logic.fetchPrice(NAME)
            } catch (e: CancellationException) {
                thrown = e
                throw e
            }
        }
        job.join()

        assertTrue(job.isCancelled)
        assertTrue(thrown is CancellationException)
        assertNull(result)
        assertEquals(3, calls)
    }

    private suspend fun priceFor(body: String?): SteamItemInfo =
        FakeClock().logic { _ -> SteamPriceResponse(200, body) }.fetchPrice(NAME)

    private fun ok() = SteamPriceResponse(200, """{"success":true,"lowest_price":"25,--€","volume":"77"}""")

    private class FakeClock {
        var time = 0L
        val sleeps = mutableListOf<Long>()

        fun logic(fetch: suspend (String) -> SteamPriceResponse) = SteamPriceLogic(
            fetch = fetch,
            now = { time },
            sleep = {
                sleeps.add(it)
                time += it
            },
            logWarning = {},
            logError = {},
        )
    }

    private companion object {
        const val NAME = "AK-47 | Redline (Field-Tested)"
    }
}
