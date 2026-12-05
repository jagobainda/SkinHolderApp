package dev.jagoba.skinholder.core

import dev.jagoba.skinholder.models.auth.TokenResponse
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed class RefreshResult {
    data class Success(val tokens: TokenResponse) : RefreshResult()
    data class InvalidSession(val message: String) : RefreshResult()
    data class TransientError(val message: String, val cause: Throwable? = null) : RefreshResult()
}

sealed class StartupRestoreResult {
    data object Restored : StartupRestoreResult()
    data object NoSession : StartupRestoreResult()
    data object InvalidSession : StartupRestoreResult()
    data class TransientError(val message: String) : StartupRestoreResult()
}

class SessionRefreshCoordinator(
    private val tokenStore: SessionTokenStore,
    private val tokenRefresher: TokenRefresher,
    private val sessionExpiredNotifier: SessionExpiredNotifier,
    val refreshMutex: Mutex = Mutex(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {

    private val restoreLock = Any()
    private var inFlightRestore: Deferred<StartupRestoreResult>? = null

    suspend fun restoreSession(): StartupRestoreResult {
        val deferred = synchronized(restoreLock) {
            inFlightRestore?.takeIf { it.isActive } ?: scope.async {
                executeRestore()
            }.also { created ->
                inFlightRestore = created
                created.invokeOnCompletion {
                    synchronized(restoreLock) {
                        if (inFlightRestore === created) {
                            inFlightRestore = null
                        }
                    }
                }
            }
        }
        return deferred.await()
    }

    private suspend fun executeRestore(): StartupRestoreResult = withContext(NonCancellable) {
        refreshMutex.withLock {
            if (!tokenStore.getAccessToken().isNullOrBlank()) {
                return@withLock StartupRestoreResult.Restored
            }

            val refreshToken = tokenStore.loadPersistedRefreshToken()
                ?: return@withLock StartupRestoreResult.NoSession

            val result = try {
                tokenRefresher.refresh(refreshToken)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                RefreshResult.TransientError(e.message ?: DEFAULT_CONNECTION_ERROR, e)
            } catch (e: Exception) {
                RefreshResult.TransientError(e.message ?: DEFAULT_CONNECTION_ERROR, e)
            }

            when (result) {
                is RefreshResult.Success -> {
                    val tokens = result.tokens
                    if (tokens.accessToken.isBlank() || tokens.refreshToken.isBlank()) {
                        StartupRestoreResult.TransientError(DEFAULT_CONNECTION_ERROR)
                    } else if (tokenStore.updateTokens(tokens, expectedRefreshToken = refreshToken)) {
                        sessionExpiredNotifier.reset()
                        StartupRestoreResult.Restored
                    } else {
                        StartupRestoreResult.NoSession
                    }
                }

                is RefreshResult.InvalidSession -> {
                    tokenStore.clearSession(keepLastUsername = true, expectedRefreshToken = refreshToken)
                    StartupRestoreResult.InvalidSession
                }

                is RefreshResult.TransientError -> StartupRestoreResult.TransientError(result.message)
            }
        }
    }

    companion object {
        private const val DEFAULT_CONNECTION_ERROR = "Error de conexión con el servidor"
    }
}
