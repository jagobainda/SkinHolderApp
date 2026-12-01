package dev.jagoba.skinholder.core

import dev.jagoba.skinholder.models.auth.AuthUser
import dev.jagoba.skinholder.models.auth.TokenResponse
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenAuthenticatorTest {

    @Test
    fun refreshesTokenAndRetriesOnceOn401() {
        val store = FakeSessionTokenStore(accessToken = "old-access", refreshToken = "old-refresh")
        val notifier = SessionExpiredNotifier()
        val refreshCalls = AtomicInteger(0)
        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher { refreshToken ->
                refreshCalls.incrementAndGet()
                assertEquals("old-refresh", refreshToken)
                RefreshResult.Success(tokenPair("new-access", "new-refresh"))
            },
            sessionExpiredNotifier = notifier,
        )

        val retried = authenticator.authenticate(null, unauthorizedResponse("old-access"))

        assertNotNull(retried)
        assertEquals("Bearer new-access", retried?.header(AuthInterceptor.HEADER_AUTHORIZATION))
        assertEquals(1, refreshCalls.get())
        assertEquals("new-access", store.getAccessToken())
        assertEquals("new-refresh", store.getRefreshToken())
        assertTrue(notifier.sessionExpired.replayCache.isEmpty())
    }

    @Test
    fun concurrent401sTriggerSingleRefresh() = runBlocking {
        val store = FakeSessionTokenStore(accessToken = "stale-access", refreshToken = "stale-refresh")
        val notifier = SessionExpiredNotifier()
        val refreshCalls = AtomicInteger(0)
        val refreshStarted = CompletableDeferred<Unit>()
        val allowFinish = CompletableDeferred<Unit>()

        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher {
                refreshCalls.incrementAndGet()
                refreshStarted.complete(Unit)
                allowFinish.await()
                RefreshResult.Success(tokenPair("fresh-access", "fresh-refresh"))
            },
            sessionExpiredNotifier = notifier,
        )

        val first = async(Dispatchers.Default) {
            authenticator.authenticate(null, unauthorizedResponse("stale-access", "https://shapi.jagoba.dev/Registros"))
        }
        refreshStarted.await()

        val second = async(Dispatchers.Default) {
            authenticator.authenticate(null, unauthorizedResponse("stale-access", "https://shapi.jagoba.dev/UserItems"))
        }
        delay(50)
        allowFinish.complete(Unit)

        val retriedFirst = first.await()
        val retriedSecond = second.await()

        assertEquals(1, refreshCalls.get())
        assertEquals("Bearer fresh-access", retriedFirst?.header(AuthInterceptor.HEADER_AUTHORIZATION))
        assertEquals("Bearer fresh-access", retriedSecond?.header(AuthInterceptor.HEADER_AUTHORIZATION))
        assertEquals("fresh-access", store.getAccessToken())
        assertEquals("fresh-refresh", store.getRefreshToken())
        assertTrue(notifier.sessionExpired.replayCache.isEmpty())
    }

    @Test
    fun skipsRefreshWhenStoreAlreadyHasNewerToken() {
        val store = FakeSessionTokenStore(accessToken = "current-access", refreshToken = "current-refresh")
        val notifier = SessionExpiredNotifier()
        val refreshCalls = AtomicInteger(0)
        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher {
                refreshCalls.incrementAndGet()
                RefreshResult.Success(tokenPair("unexpected", "unexpected"))
            },
            sessionExpiredNotifier = notifier,
        )

        val retried = authenticator.authenticate(null, unauthorizedResponse("older-access"))

        assertEquals(0, refreshCalls.get())
        assertEquals("Bearer current-access", retried?.header(AuthInterceptor.HEADER_AUTHORIZATION))
        assertTrue(notifier.sessionExpired.replayCache.isEmpty())
    }

    @Test
    fun doesNotRetryTwiceAndExpiresSessionWhenRetryGets401() {
        val store = FakeSessionTokenStore(accessToken = "new-access", refreshToken = "new-refresh")
        val notifier = SessionExpiredNotifier()
        val refreshCalls = AtomicInteger(0)
        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher {
                refreshCalls.incrementAndGet()
                RefreshResult.Success(tokenPair("never-used", "never-used"))
            },
            sessionExpiredNotifier = notifier,
        )

        val firstUnauthorized = unauthorizedResponse("old-access")
        val secondUnauthorized = unauthorizedResponse("new-access", prior = firstUnauthorized)

        assertThrows(SessionExpiredException::class.java) {
            authenticator.authenticate(null, secondUnauthorized)
        }

        assertEquals(0, refreshCalls.get())
        assertTrue(store.cleared)
        assertTrue(store.lastClearKeptUsername)
        assertNull(store.getAccessToken())
        assertNull(store.getRefreshToken())
        assertEquals(1, notifier.sessionExpired.replayCache.size)
    }

    @Test
    fun invalidSessionOnRefreshClearsSessionAndThrowsSessionExpired() {
        val store = FakeSessionTokenStore(accessToken = "expired-access", refreshToken = "revoked-refresh")
        val notifier = SessionExpiredNotifier()
        val refreshCalls = AtomicInteger(0)
        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher {
                refreshCalls.incrementAndGet()
                RefreshResult.InvalidSession("Sesión expirada")
            },
            sessionExpiredNotifier = notifier,
        )

        assertThrows(SessionExpiredException::class.java) {
            authenticator.authenticate(null, unauthorizedResponse("expired-access"))
        }

        assertEquals(1, refreshCalls.get())
        assertTrue(store.cleared)
        assertTrue(store.lastClearKeptUsername)
        assertNull(store.getAccessToken())
        assertNull(store.getRefreshToken())
        assertEquals(1, notifier.sessionExpired.replayCache.size)
    }

    @Test
    fun refreshThrowingIOExceptionPropagatesWithoutClearingSession() {
        val store = FakeSessionTokenStore(accessToken = "expired-access", refreshToken = "valid-refresh")
        val notifier = SessionExpiredNotifier()
        val refreshCalls = AtomicInteger(0)
        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher {
                refreshCalls.incrementAndGet()
                throw IOException("Network unreachable")
            },
            sessionExpiredNotifier = notifier,
        )

        val thrown = assertThrows(IOException::class.java) {
            authenticator.authenticate(null, unauthorizedResponse("expired-access"))
        }

        assertFalse(thrown is SessionExpiredException)
        assertEquals("Network unreachable", thrown.message)
        assertEquals(1, refreshCalls.get())
        assertFalse(store.cleared)
        assertEquals("expired-access", store.getAccessToken())
        assertEquals("valid-refresh", store.getRefreshToken())
        assertTrue(notifier.sessionExpired.replayCache.isEmpty())
    }

    @Test
    fun refreshTransientErrorPropagatesIOExceptionWithoutClearingSession() {
        val store = FakeSessionTokenStore(accessToken = "expired-access", refreshToken = "valid-refresh")
        val notifier = SessionExpiredNotifier()
        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher {
                RefreshResult.TransientError("Servicio no disponible")
            },
            sessionExpiredNotifier = notifier,
        )

        val thrown = assertThrows(IOException::class.java) {
            authenticator.authenticate(null, unauthorizedResponse("expired-access"))
        }

        assertFalse(thrown is SessionExpiredException)
        assertEquals("Servicio no disponible", thrown.message)
        assertFalse(store.cleared)
        assertEquals("valid-refresh", store.getRefreshToken())
        assertTrue(notifier.sessionExpired.replayCache.isEmpty())
    }

    @Test
    fun concurrent401sWhenRefreshFailsRefreshOnlyOnce() = runBlocking {
        val store = FakeSessionTokenStore(accessToken = "expired-access", refreshToken = "revoked-refresh")
        val notifier = SessionExpiredNotifier()
        val refreshCalls = AtomicInteger(0)
        val refreshStarted = CompletableDeferred<Unit>()
        val allowFinish = CompletableDeferred<Unit>()

        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher {
                refreshCalls.incrementAndGet()
                refreshStarted.complete(Unit)
                allowFinish.await()
                RefreshResult.InvalidSession("Sesión expirada")
            },
            sessionExpiredNotifier = notifier,
        )

        val first = async(Dispatchers.Default) {
            runCatching { authenticator.authenticate(null, unauthorizedResponse("expired-access")) }.exceptionOrNull()
        }
        refreshStarted.await()

        val second = async(Dispatchers.Default) {
            runCatching { authenticator.authenticate(null, unauthorizedResponse("expired-access")) }.exceptionOrNull()
        }
        delay(50)
        allowFinish.complete(Unit)

        assertTrue(first.await() is SessionExpiredException)
        assertTrue(second.await() is SessionExpiredException)
        assertEquals(1, refreshCalls.get())
        assertTrue(store.cleared)
        assertEquals(1, notifier.sessionExpired.replayCache.size)
    }

    @Test
    fun unauthorizedWithoutBearerRefreshesWhenRefreshTokenExists() {
        val store = FakeSessionTokenStore(accessToken = null, refreshToken = "persisted-refresh")
        val notifier = SessionExpiredNotifier()
        val refreshCalls = AtomicInteger(0)
        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher { refreshToken ->
                refreshCalls.incrementAndGet()
                assertEquals("persisted-refresh", refreshToken)
                RefreshResult.Success(tokenPair("restored-access", "rotated-refresh"))
            },
            sessionExpiredNotifier = notifier,
        )

        val retried = authenticator.authenticate(null, unauthorizedResponse(token = null))

        assertNotNull(retried)
        assertEquals("Bearer restored-access", retried?.header(AuthInterceptor.HEADER_AUTHORIZATION))
        assertEquals(1, refreshCalls.get())
        assertEquals("restored-access", store.getAccessToken())
        assertEquals("rotated-refresh", store.getRefreshToken())
        assertFalse(store.cleared)
        assertTrue(notifier.sessionExpired.replayCache.isEmpty())
    }

    @Test
    fun unauthorizedWithoutBearerExpiresSessionWhenNoRefreshToken() {
        val store = FakeSessionTokenStore(accessToken = null, refreshToken = null)
        val notifier = SessionExpiredNotifier()
        val refreshCalls = AtomicInteger(0)
        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher {
                refreshCalls.incrementAndGet()
                RefreshResult.Success(tokenPair("x", "y"))
            },
            sessionExpiredNotifier = notifier,
        )

        assertThrows(SessionExpiredException::class.java) {
            authenticator.authenticate(null, unauthorizedResponse(token = null))
        }

        assertEquals(0, refreshCalls.get())
        assertTrue(store.cleared)
        assertEquals(1, notifier.sessionExpired.replayCache.size)
    }

    @Test
    fun ignoresAnonymousAuthEndpointsAndNonBearerAuth() {
        val store = FakeSessionTokenStore(accessToken = "valid-access", refreshToken = "valid-refresh")
        val notifier = SessionExpiredNotifier()
        val refreshCalls = AtomicInteger(0)
        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher {
                refreshCalls.incrementAndGet()
                RefreshResult.Success(tokenPair("x", "y"))
            },
            sessionExpiredNotifier = notifier,
        )

        val loginResponse = unauthorizedResponse("valid-access", "https://shapi.jagoba.dev/auth/login")
        val refreshResponse = unauthorizedResponse("valid-access", "https://shapi.jagoba.dev/auth/refresh")
        val logoutResponse = unauthorizedResponse("valid-access", "https://shapi.jagoba.dev/auth/logout")
        val basicAuthResponse = Response.Builder()
            .request(
                Request.Builder()
                    .url("https://shapi.jagoba.dev/Registros")
                    .header(AuthInterceptor.HEADER_AUTHORIZATION, "Basic dXNlcjpwYXNz")
                    .build(),
            )
            .protocol(Protocol.HTTP_1_1)
            .code(401)
            .message("Unauthorized")
            .build()

        assertNull(authenticator.authenticate(null, loginResponse))
        assertNull(authenticator.authenticate(null, refreshResponse))
        assertNull(authenticator.authenticate(null, logoutResponse))
        assertNull(authenticator.authenticate(null, basicAuthResponse))

        assertEquals(0, refreshCalls.get())
        assertFalse(store.cleared)
        assertTrue(notifier.sessionExpired.replayCache.isEmpty())
    }

    @Test
    fun logoutDuringInFlightRefreshDiscardsRotatedTokens() = runBlocking {
        val store = FakeSessionTokenStore(accessToken = "old-access", refreshToken = "old-refresh")
        val notifier = SessionExpiredNotifier()
        val refreshStarted = CompletableDeferred<Unit>()
        val allowFinish = CompletableDeferred<Unit>()

        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher {
                refreshStarted.complete(Unit)
                allowFinish.await()
                RefreshResult.Success(tokenPair("leaked-access", "leaked-refresh"))
            },
            sessionExpiredNotifier = notifier,
        )

        val authAttempt = async(Dispatchers.Default) {
            runCatching { authenticator.authenticate(null, unauthorizedResponse("old-access")) }.exceptionOrNull()
        }
        refreshStarted.await()
        store.clearSession(keepLastUsername = false)
        allowFinish.complete(Unit)

        assertTrue(authAttempt.await() is SessionExpiredException)
        assertNull(store.getAccessToken())
        assertNull(store.getRefreshToken())
        assertTrue(notifier.sessionExpired.replayCache.isEmpty())
    }

    @Test
    fun concurrent401sShareRecentTransientRefreshFailure() = runBlocking {
        val store = FakeSessionTokenStore(accessToken = "expired-access", refreshToken = "valid-refresh")
        val notifier = SessionExpiredNotifier()
        val refreshCalls = AtomicInteger(0)
        val refreshStarted = CompletableDeferred<Unit>()
        val allowFinish = CompletableDeferred<Unit>()

        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher {
                refreshCalls.incrementAndGet()
                refreshStarted.complete(Unit)
                allowFinish.await()
                RefreshResult.TransientError("Servicio no disponible")
            },
            sessionExpiredNotifier = notifier,
        )

        val first = async(Dispatchers.Default) {
            runCatching {
                authenticator.authenticate(
                    null,
                    unauthorizedResponse("expired-access", "https://shapi.jagoba.dev/Registros"),
                )
            }.exceptionOrNull()
        }
        refreshStarted.await()

        val second = async(Dispatchers.Default) {
            runCatching {
                authenticator.authenticate(
                    null,
                    unauthorizedResponse("expired-access", "https://shapi.jagoba.dev/UserItems"),
                )
            }.exceptionOrNull()
        }
        delay(50)
        allowFinish.complete(Unit)

        val firstError = first.await()
        val secondError = second.await()

        assertTrue(firstError is IOException && firstError !is SessionExpiredException)
        assertTrue(secondError is IOException && secondError !is SessionExpiredException)
        assertEquals("Servicio no disponible", firstError?.message)
        assertEquals("Servicio no disponible", secondError?.message)
        assertEquals(1, refreshCalls.get())
        assertFalse(store.cleared)
        assertEquals("valid-refresh", store.getRefreshToken())
        assertTrue(notifier.sessionExpired.replayCache.isEmpty())
    }

    @Test
    fun retriesRefreshAfterTransientCooldownOrRefreshTokenChange() {
        val store = FakeSessionTokenStore(accessToken = "expired-access", refreshToken = "refresh-1")
        val notifier = SessionExpiredNotifier()
        val refreshCalls = AtomicInteger(0)
        var now = 1_000L
        var nextResult: RefreshResult = RefreshResult.TransientError("Temporal")

        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher {
                refreshCalls.incrementAndGet()
                nextResult
            },
            sessionExpiredNotifier = notifier,
            nowMillis = { now },
        )

        assertThrows(IOException::class.java) {
            authenticator.authenticate(null, unauthorizedResponse("expired-access"))
        }
        assertEquals(1, refreshCalls.get())

        now += TokenAuthenticator.TRANSIENT_FAILURE_COOLDOWN_MS - 1
        assertThrows(IOException::class.java) {
            authenticator.authenticate(null, unauthorizedResponse("expired-access"))
        }
        assertEquals(1, refreshCalls.get())

        store.replaceSession("login-access", "refresh-2")
        assertThrows(IOException::class.java) {
            authenticator.authenticate(null, unauthorizedResponse("login-access"))
        }
        assertEquals(2, refreshCalls.get())

        now += TokenAuthenticator.TRANSIENT_FAILURE_COOLDOWN_MS
        nextResult = RefreshResult.Success(tokenPair("fresh-access", "refresh-3"))
        val retried = authenticator.authenticate(null, unauthorizedResponse("login-access"))

        assertEquals(3, refreshCalls.get())
        assertEquals("Bearer fresh-access", retried?.header(AuthInterceptor.HEADER_AUTHORIZATION))
        assertEquals("refresh-3", store.getRefreshToken())
    }

    @Test
    fun missingRefreshTokenDoesNotClearConcurrentLoginSession() {
        var store: FakeSessionTokenStore? = null
        store = FakeSessionTokenStore(
            accessToken = null,
            refreshToken = null,
            onAfterLoadPersistedRefresh = {
                store?.replaceSession("login-access", "login-refresh")
            },
        )
        val notifier = SessionExpiredNotifier()
        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher { RefreshResult.Success(tokenPair("x", "y")) },
            sessionExpiredNotifier = notifier,
        )

        assertThrows(SessionExpiredException::class.java) {
            authenticator.authenticate(null, unauthorizedResponse(token = null))
        }

        assertFalse(store.cleared)
        assertEquals("login-access", store.getAccessToken())
        assertEquals("login-refresh", store.getRefreshToken())
        assertTrue(notifier.sessionExpired.replayCache.isEmpty())
    }

    @Test
    fun invalidSessionOnRefreshDoesNotClearConcurrentLoginSession() = runBlocking {
        val store = FakeSessionTokenStore(accessToken = "old-access", refreshToken = "old-refresh")
        val notifier = SessionExpiredNotifier()
        val refreshStarted = CompletableDeferred<Unit>()
        val allowFinish = CompletableDeferred<Unit>()

        val authenticator = TokenAuthenticator(
            tokenStore = store,
            tokenRefresher = TokenRefresher {
                refreshStarted.complete(Unit)
                allowFinish.await()
                RefreshResult.InvalidSession("Sesión expirada")
            },
            sessionExpiredNotifier = notifier,
        )

        val authAttempt = async(Dispatchers.Default) {
            runCatching { authenticator.authenticate(null, unauthorizedResponse("old-access")) }.exceptionOrNull()
        }
        refreshStarted.await()
        store.replaceSession("login-access", "login-refresh")
        allowFinish.complete(Unit)

        assertTrue(authAttempt.await() is SessionExpiredException)
        assertFalse(store.cleared)
        assertEquals("login-access", store.getAccessToken())
        assertEquals("login-refresh", store.getRefreshToken())
        assertTrue(notifier.sessionExpired.replayCache.isEmpty())
    }

    private fun unauthorizedResponse(
        token: String?,
        url: String = "https://shapi.jagoba.dev/Registros",
        prior: Response? = null,
    ): Response {
        val requestBuilder = Request.Builder().url(url)
        if (token != null) {
            requestBuilder.header(AuthInterceptor.HEADER_AUTHORIZATION, "${AuthInterceptor.BEARER_PREFIX}$token")
        }
        val responseBuilder = Response.Builder()
            .request(requestBuilder.build())
            .protocol(Protocol.HTTP_1_1)
            .code(401)
            .message("Unauthorized")
        if (prior != null) {
            responseBuilder.priorResponse(prior)
        }
        return responseBuilder.build()
    }

    private fun tokenPair(accessToken: String, refreshToken: String): TokenResponse = TokenResponse(
        accessToken = accessToken,
        accessTokenExpiresAt = "2026-12-01T12:10:00Z",
        refreshToken = refreshToken,
        refreshTokenExpiresAt = "2026-12-31T12:00:00Z",
        sessionId = "231282ff-4208-435a-82fe-ba264942c2bf",
        user = AuthUser(id = 42, username = "demo"),
    )

    private class FakeSessionTokenStore(
        @Volatile private var accessToken: String?,
        @Volatile private var refreshToken: String?,
        private val onAfterLoadPersistedRefresh: (() -> Unit)? = null,
    ) : SessionTokenStore {

        @Volatile
        var cleared: Boolean = false

        @Volatile
        var lastClearKeptUsername: Boolean = false

        override fun getAccessToken(): String? = accessToken

        override fun getRefreshToken(): String? = refreshToken

        override suspend fun loadPersistedRefreshToken(): String? {
            val current = refreshToken
            onAfterLoadPersistedRefresh?.invoke()
            return current
        }

        fun replaceSession(newAccessToken: String?, newRefreshToken: String?) = synchronized(this) {
            accessToken = newAccessToken
            refreshToken = newRefreshToken
        }

        override suspend fun updateTokens(tokens: TokenResponse, expectedRefreshToken: String?): Boolean =
            synchronized(this) {
                if (expectedRefreshToken != null && refreshToken != expectedRefreshToken) {
                    return false
                }
                accessToken = tokens.accessToken
                refreshToken = tokens.refreshToken
                true
            }

        override suspend fun clearSession(keepLastUsername: Boolean): Boolean = synchronized(this) {
            cleared = true
            lastClearKeptUsername = keepLastUsername
            accessToken = null
            refreshToken = null
            true
        }

        override suspend fun clearSession(keepLastUsername: Boolean, expectedRefreshToken: String?): Boolean =
            synchronized(this) {
                if (refreshToken != expectedRefreshToken) {
                    return false
                }
                cleared = true
                lastClearKeptUsername = keepLastUsername
                accessToken = null
                refreshToken = null
                true
            }
    }
}
