package dev.jagoba.skinholder.core

import dev.jagoba.skinholder.models.auth.TokenResponse
import java.io.IOException
import java.net.HttpURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

interface SessionTokenStore {
    fun getAccessToken(): String?
    fun getRefreshToken(): String?
    suspend fun loadPersistedRefreshToken(): String? = getRefreshToken()
    suspend fun updateTokens(tokens: TokenResponse, expectedRefreshToken: String? = null): Boolean
    suspend fun clearSession(keepLastUsername: Boolean = false, expectedRefreshToken: String? = null): Boolean
}

fun interface TokenRefresher {
    suspend fun refresh(refreshToken: String): RefreshResult
}

class TokenAuthenticator(
    private val tokenStore: SessionTokenStore,
    private val tokenRefresher: TokenRefresher,
    private val sessionExpiredNotifier: SessionExpiredNotifier,
    private val refreshMutex: Mutex = Mutex(),
) : Authenticator {

    override fun authenticate(route: Route?, response: Response): Request? {
        val request = response.request
        if (AuthInterceptor.isAnonymousAuthPath(request.url.encodedPath)) return null

        val authHeader = request.header(AuthInterceptor.HEADER_AUTHORIZATION)
        if (authHeader != null && !authHeader.startsWith(AuthInterceptor.BEARER_PREFIX)) return null

        val requestToken = authHeader?.removePrefix(AuthInterceptor.BEARER_PREFIX)

        return runBlocking {
            refreshMutex.withLock {
                if (hasPriorUnauthorized(response)) {
                    expireSession()
                    throw SessionExpiredException()
                }

                val currentToken = tokenStore.getAccessToken()
                if (!currentToken.isNullOrBlank() && currentToken != requestToken) {
                    return@withLock request.withBearer(currentToken)
                }

                val refreshToken = tokenStore.loadPersistedRefreshToken()
                if (refreshToken.isNullOrBlank()) {
                    expireSession()
                    throw SessionExpiredException()
                }

                val result = try {
                    withContext(NonCancellable) {
                        tokenRefresher.refresh(refreshToken)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    throw e
                } catch (e: Exception) {
                    throw IOException(e.message ?: "Error al renovar la sesión", e)
                }

                when (result) {
                    is RefreshResult.Success -> {
                        val tokens = result.tokens
                        if (tokens.accessToken.isBlank() || tokens.refreshToken.isBlank()) {
                            throw IOException("Respuesta inválida del servidor")
                        }
                        val updated = withContext(NonCancellable) {
                            tokenStore.updateTokens(tokens, expectedRefreshToken = refreshToken)
                        }
                        if (!updated) {
                            throw SessionExpiredException()
                        }
                        request.withBearer(tokens.accessToken)
                    }

                    is RefreshResult.InvalidSession -> {
                        expireSession(expectedRefreshToken = refreshToken)
                        throw SessionExpiredException()
                    }

                    is RefreshResult.TransientError -> {
                        val ioCause = result.cause as? IOException
                        throw ioCause ?: IOException(result.message, result.cause)
                    }
                }
            }
        }
    }

    private suspend fun expireSession(expectedRefreshToken: String? = null) {
        val cleared = withContext(NonCancellable) {
            tokenStore.clearSession(keepLastUsername = true, expectedRefreshToken = expectedRefreshToken)
        }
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
}
