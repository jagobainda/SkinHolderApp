package dev.jagoba.skinholder.core

import dev.jagoba.skinholder.models.auth.TokenResponse
import java.io.IOException
import java.net.HttpURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

interface SessionTokenStore {
    fun getAccessToken(): String?
    fun getRefreshToken(): String?
    suspend fun loadPersistedRefreshToken(): String? = getRefreshToken()
    suspend fun updateTokens(tokens: TokenResponse, expectedRefreshToken: String? = null): Boolean
    suspend fun clearSession(keepLastUsername: Boolean = false): Boolean
    suspend fun clearSession(keepLastUsername: Boolean = false, expectedRefreshToken: String?): Boolean
}

fun interface TokenRefresher {
    suspend fun refresh(refreshToken: String): RefreshResult
}

class TokenAuthenticator(
    private val tokenStore: SessionTokenStore,
    private val tokenRefresher: TokenRefresher,
    private val sessionExpiredNotifier: SessionExpiredNotifier,
    private val refreshMutex: Mutex = Mutex(),
    private val nowMillis: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
) : Authenticator {

    private data class TransientFailure(
        val refreshToken: String,
        val timestampMillis: Long,
        val message: String,
        val cause: Throwable?,
    ) {
        fun toIOException(): IOException = IOException(message, cause)
    }

    private var lastTransientFailure: TransientFailure? = null

    override fun authenticate(route: Route?, response: Response): Request? {
        val request = response.request
        if (AuthInterceptor.isAnonymousAuthPath(request.url.encodedPath)) return null

        val authHeader = request.header(AuthInterceptor.HEADER_AUTHORIZATION)
        if (authHeader != null && !authHeader.startsWith(AuthInterceptor.BEARER_PREFIX)) return null

        val requestToken = authHeader?.removePrefix(AuthInterceptor.BEARER_PREFIX)

        return runBlocking {
            refreshMutex.withLock {
                if (hasPriorUnauthorized(response)) {
                    val currentToken = tokenStore.getAccessToken()
                    if (currentToken.isNullOrBlank() || currentToken == requestToken) {
                        expireSession(expectedRefreshToken = tokenStore.loadPersistedRefreshToken())
                    }
                    throw SessionExpiredException()
                }

                val currentToken = tokenStore.getAccessToken()
                if (!currentToken.isNullOrBlank() && currentToken != requestToken) {
                    return@withLock request.withBearer(currentToken)
                }

                val refreshToken = tokenStore.loadPersistedRefreshToken()
                if (refreshToken.isNullOrBlank()) {
                    expireSession(expectedRefreshToken = refreshToken)
                    throw SessionExpiredException()
                }

                val recentFailure = lastTransientFailure
                if (recentFailure != null &&
                    recentFailure.refreshToken == refreshToken &&
                    nowMillis() - recentFailure.timestampMillis in 0 until TRANSIENT_FAILURE_COOLDOWN_MS
                ) {
                    throw recentFailure.toIOException()
                }

                val result = try {
                    tokenRefresher.refresh(refreshToken)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    recordTransientFailure(refreshToken, e.message ?: DEFAULT_REFRESH_ERROR, e)
                    throw e
                } catch (e: Exception) {
                    val io = IOException(e.message ?: DEFAULT_REFRESH_ERROR, e)
                    recordTransientFailure(refreshToken, io.message ?: DEFAULT_REFRESH_ERROR, io)
                    throw io
                }

                when (result) {
                    is RefreshResult.Success -> {
                        val tokens = result.tokens
                        if (tokens.accessToken.isBlank() || tokens.refreshToken.isBlank()) {
                            val io = IOException("Respuesta inválida del servidor")
                            recordTransientFailure(refreshToken, io.message ?: DEFAULT_REFRESH_ERROR, io)
                            throw io
                        }
                        lastTransientFailure = null
                        val updated = tokenStore.updateTokens(tokens, expectedRefreshToken = refreshToken)
                        if (!updated) {
                            throw SessionExpiredException()
                        }
                        request.withBearer(tokens.accessToken)
                    }

                    is RefreshResult.InvalidSession -> {
                        lastTransientFailure = null
                        expireSession(expectedRefreshToken = refreshToken)
                        throw SessionExpiredException()
                    }

                    is RefreshResult.TransientError -> {
                        val io = (result.cause as? IOException) ?: IOException(result.message, result.cause)
                        recordTransientFailure(refreshToken, io.message ?: result.message, io)
                        throw io
                    }
                }
            }
        }
    }

    private fun recordTransientFailure(refreshToken: String, message: String, cause: Throwable?) {
        lastTransientFailure = TransientFailure(
            refreshToken = refreshToken,
            timestampMillis = nowMillis(),
            message = message,
            cause = cause,
        )
    }

    private suspend fun expireSession(expectedRefreshToken: String?) {
        val cleared = tokenStore.clearSession(
            keepLastUsername = true,
            expectedRefreshToken = expectedRefreshToken,
        )
        if (cleared) {
            sessionExpiredNotifier.notifySessionExpired()
        }
    }

    private fun hasPriorUnauthorized(response: Response): Boolean {
        var prior = response.priorResponse
        while (prior != null) {
            if (prior.code == HttpURLConnection.HTTP_UNAUTHORIZED) return true
            prior = prior.priorResponse
        }
        return false
    }

    private fun Request.withBearer(token: String): Request = newBuilder()
        .header(AuthInterceptor.HEADER_AUTHORIZATION, "${AuthInterceptor.BEARER_PREFIX}$token")
        .build()

    companion object {
        private const val NANOS_PER_MILLI = 1_000_000L
        private const val DEFAULT_REFRESH_ERROR = "Error al renovar la sesión"
        internal const val TRANSIENT_FAILURE_COOLDOWN_MS = 3_000L
    }
}
