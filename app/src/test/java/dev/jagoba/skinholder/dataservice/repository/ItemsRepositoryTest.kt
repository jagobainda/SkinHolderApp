package dev.jagoba.skinholder.dataservice.repository

import dev.jagoba.skinholder.core.SessionExpiredException
import dev.jagoba.skinholder.dataservice.api.ItemsApiService
import dev.jagoba.skinholder.models.items.Item
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemsRepositoryTest {

    @Test
    fun sharesAndCachesOneDownloadPerSessionAndInvalidatesItOnLogout() = runBlocking {
        val calls = AtomicInteger()
        val requested = CompletableDeferred<Unit>()
        val respond = CompletableDeferred<Unit>()
        var session = SupervisorJob()
        val repo = ItemsRepository(
            object : ItemsApiService {
                override suspend fun getItems(): List<Item> {
                    calls.incrementAndGet()
                    requested.complete(Unit)
                    respond.await()
                    return listOf(Item(2, "Volt"), Item(1, "A case"))
                }
            },
        ) { session }

        try {
            withTimeout(5_000) {
                val abandoned = async { repo.getItems() }
                requested.await()
                abandoned.cancel()
                val first = async { repo.getItems().getOrThrow() }
                val second = async { repo.getItems().getOrThrow() }
                respond.complete(Unit)

                val expected = listOf(Item(1, "A case"), Item(2, "Volt"))
                assertEquals(expected, first.await())
                assertEquals(expected, second.await())
                assertEquals(expected, repo.getItems().getOrThrow())
                assertEquals(1, calls.get())

                session.cancel()
                session = SupervisorJob()
                assertEquals(expected, repo.getItems().getOrThrow())
                assertEquals(2, calls.get())
            }
        } finally {
            session.cancel()
        }
    }

    @Test
    fun doesNotCacheFailedDownloads() = runBlocking {
        val session = SupervisorJob()
        var calls = 0
        val repo = ItemsRepository(
            object : ItemsApiService {
                override suspend fun getItems(): List<Item> {
                    calls++
                    if (calls == 1) throw IOException("offline")
                    return emptyList()
                }
            },
        ) { session }

        try {
            assertTrue(repo.getItems().isFailure)
            assertEquals(emptyList<Item>(), repo.getItems().getOrThrow())
            assertEquals(2, calls)
        } finally {
            session.cancel()
        }
    }

    @Test
    fun cancelsInFlightDownloadOnLogoutAndDownloadsIndependentlyInNextSession() = runBlocking {
        val calls = AtomicInteger()
        val firstStarted = CompletableDeferred<Unit>()
        val firstCancelled = CompletableDeferred<Unit>()
        var currentSession: Job? = SupervisorJob()
        val repo = ItemsRepository(
            object : ItemsApiService {
                override suspend fun getItems(): List<Item> = if (calls.incrementAndGet() == 1) {
                    firstStarted.complete(Unit)
                    try {
                        awaitCancellation()
                    } finally {
                        firstCancelled.complete(Unit)
                    }
                } else {
                    listOf(Item(2, "Gamma Case"), Item(1, "Alpha Case"))
                }
            },
        ) { currentSession }

        try {
            withTimeout(5_000) {
                val firstSession = checkNotNull(currentSession)
                val inFlight = async { repo.getItems() }
                firstStarted.await()

                currentSession = null
                firstSession.cancel()

                firstCancelled.await()
                assertThrows(CancellationException::class.java) {
                    runBlocking { inFlight.await() }
                }

                val loggedOut = repo.getItems()
                assertTrue(loggedOut.exceptionOrNull() is SessionExpiredException)
                assertEquals(1, calls.get())

                currentSession = SupervisorJob()
                assertEquals(
                    listOf(Item(1, "Alpha Case"), Item(2, "Gamma Case")),
                    repo.getItems().getOrThrow(),
                )
                assertEquals(2, calls.get())
            }
        } finally {
            currentSession?.cancel()
        }
    }
}
