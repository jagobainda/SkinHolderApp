package dev.jagoba.skinholder.core

import dev.jagoba.skinholder.models.auth.AuthUser
import dev.jagoba.skinholder.models.auth.TokenResponse
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRefreshCoordinatorTest {

    @Test
    fun restoresSessionAndResetsNotifierOnSuccess() = runBlocking {
        val store = FakeStore(persistedRefresh = "persisted-r1")
        val notifier = SessionExpiredNotifier().apply { notifySessionExpired() }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val coordinator = SessionRefreshCoordinator(
                tokenStore = store,
                tokenRefresher = TokenRefresher {
                    RefreshResult.Success(tokenPair("access-1", "refresh-2"))
                },
                sessionExpiredNotifier = notifier,
                scope = scope,
            )

            val result = coordinator.restoreSession()

            assertEquals(StartupRestoreResult.Restored, result)
            assertEquals("access-1", store.getAccessToken())
            assertEquals("refresh-2", store.getRefreshToken())
            assertTrue(notifier.sessionExpired.replayCache.isEmpty())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun clearsSessionOnInvalidSession() = runBlocking {
        val store = FakeStore(persistedRefresh = "revoked-r1")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val coordinator = SessionRefreshCoordinator(
                tokenStore = store,
                tokenRefresher = TokenRefresher { RefreshResult.InvalidSession("Sesión expirada") },
                sessionExpiredNotifier = SessionExpiredNotifier(),
                scope = scope,
            )

            val result = coordinator.restoreSession()

            assertEquals(StartupRestoreResult.InvalidSession, result)
            assertTrue(store.cleared)
            assertNull(store.getRefreshToken())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun preservesSessionOnTransientError() = runBlocking {
        val store = FakeStore(persistedRefresh = "persisted-r1")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val coordinator = SessionRefreshCoordinator(
                tokenStore = store,
                tokenRefresher = TokenRefresher { RefreshResult.TransientError("Sin conexión") },
                sessionExpiredNotifier = SessionExpiredNotifier(),
                scope = scope,
            )

            val result = coordinator.restoreSession()

            assertEquals(StartupRestoreResult.TransientError("Sin conexión"), result)
            assertFalse(store.cleared)
            assertEquals("persisted-r1", store.getRefreshToken())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun activityCancellationDoesNotDropRotatedRefreshToken() = runBlocking {
        val store = FakeStore(persistedRefresh = "persisted-r1")
        val refreshStarted = CompletableDeferred<Unit>()
        val allowFinish = CompletableDeferred<Unit>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val coordinator = SessionRefreshCoordinator(
                tokenStore = store,
                tokenRefresher = TokenRefresher {
                    refreshStarted.complete(Unit)
                    allowFinish.await()
                    RefreshResult.Success(tokenPair("access-rotated", "refresh-rotated"))
                },
                sessionExpiredNotifier = SessionExpiredNotifier(),
                scope = scope,
            )

            val activityJob = launch(Dispatchers.Default) {
                coordinator.restoreSession()
            }
            refreshStarted.await()
            activityJob.cancel()
            allowFinish.complete(Unit)

            val secondActivityResult = coordinator.restoreSession()
            assertEquals(StartupRestoreResult.Restored, secondActivityResult)
            assertEquals("access-rotated", store.getAccessToken())
            assertEquals("refresh-rotated", store.getRefreshToken())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun sharesMutexWithTokenAuthenticatorForSingleFlightRefresh() = runBlocking {
        val store = FakeStore(persistedRefresh = "persisted-r1")
        val refreshCalls = AtomicInteger(0)
        val refreshStarted = CompletableDeferred<Unit>()
        val allowFinish = CompletableDeferred<Unit>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val refresher = TokenRefresher {
                refreshCalls.incrementAndGet()
                refreshStarted.complete(Unit)
                allowFinish.await()
                RefreshResult.Success(tokenPair("shared-access", "shared-refresh"))
            }
            val notifier = SessionExpiredNotifier()
            val coordinator = SessionRefreshCoordinator(
                tokenStore = store,
                tokenRefresher = refresher,
                sessionExpiredNotifier = notifier,
                scope = scope,
            )
            val authenticator = TokenAuthenticator(
                tokenStore = store,
                tokenRefresher = refresher,
                sessionExpiredNotifier = notifier,
                refreshMutex = coordinator.refreshMutex,
            )

            val startupRestore = async(Dispatchers.Default) { coordinator.restoreSession() }
            refreshStarted.await()

            val unauthenticated401 = Response.Builder()
                .request(Request.Builder().url("https://shapi.jagoba.dev/stats/summary").build())
                .protocol(Protocol.HTTP_1_1)
                .code(401)
                .message("Unauthorized")
                .build()
            val authRetry = async(Dispatchers.Default) {
                authenticator.authenticate(null, unauthenticated401)
            }
            delay(50)
            allowFinish.complete(Unit)

            assertEquals(StartupRestoreResult.Restored, startupRestore.await())
            assertEquals(
                "Bearer shared-access",
                authRetry.await()?.header(AuthInterceptor.HEADER_AUTHORIZATION),
            )
            assertEquals(1, refreshCalls.get())
        } finally {
            scope.cancel()
        }
    }

    private fun tokenPair(accessToken: String, refreshToken: String): TokenResponse = TokenResponse(
        accessToken = accessToken,
        accessTokenExpiresAt = "2026-12-01T12:10:00Z",
        refreshToken = refreshToken,
        refreshTokenExpiresAt = "2026-12-31T12:00:00Z",
        sessionId = "231282ff-4208-435a-82fe-ba264942c2bf",
        user = AuthUser(id = 42, username = "demo"),
    )

    private class FakeStore(persistedRefresh: String?) : SessionTokenStore {
        @Volatile
        private var accessToken: String? = null

        @Volatile
        private var refreshToken: String? = persistedRefresh

        @Volatile
        var cleared: Boolean = false

        override fun getAccessToken(): String? = accessToken

        override fun getRefreshToken(): String? = refreshToken

        override suspend fun updateTokens(tokens: TokenResponse, expectedRefreshToken: String?): Boolean =
            synchronized(this) {
                if (expectedRefreshToken != null && refreshToken != expectedRefreshToken) return false
                accessToken = tokens.accessToken
                refreshToken = tokens.refreshToken
                true
            }

        override suspend fun clearSession(keepLastUsername: Boolean): Boolean = synchronized(this) {
            cleared = true
            accessToken = null
            refreshToken = null
            true
        }

        override suspend fun clearSession(keepLastUsername: Boolean, expectedRefreshToken: String?): Boolean =
            synchronized(this) {
                if (refreshToken != expectedRefreshToken) return false
                cleared = true
                accessToken = null
                refreshToken = null
                true
            }
    }
}
