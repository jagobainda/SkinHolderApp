package dev.jagoba.skinholder.dataservice.repository

import android.os.Build
import dev.jagoba.skinholder.core.ProblemDetailsParser
import dev.jagoba.skinholder.core.RefreshResult
import dev.jagoba.skinholder.dataservice.api.AuthApi
import dev.jagoba.skinholder.di.Unauthenticated
import dev.jagoba.skinholder.models.auth.LoginRequest
import dev.jagoba.skinholder.models.auth.RefreshTokenRequest
import dev.jagoba.skinholder.models.auth.TokenResponse
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException

@Singleton
class AuthRepository @Inject constructor(@param:Unauthenticated private val authApi: AuthApi) {

    suspend fun login(username: String, password: String): Result<TokenResponse> = try {
        val request = LoginRequest(
            username = username,
            password = password,
            deviceName = buildDeviceName(),
        )
        val response = authApi.login(request)
        if (response.isSuccessful) {
            val body = response.body()
            if (body != null && body.accessToken.isNotBlank() && body.refreshToken.isNotBlank()) {
                Result.success(body)
            } else {
                Result.failure(AuthException("Respuesta inválida del servidor"))
            }
        } else {
            val message = ProblemDetailsParser.parseErrorMessage(response, "Usuario o contraseña incorrectos")
            Result.failure(AuthException(message))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: SocketTimeoutException) {
        Result.failure(AuthException("Tiempo de espera agotado al iniciar sesión"))
    } catch (_: IOException) {
        Result.failure(AuthException("Error de conexión con el servidor"))
    } catch (_: Exception) {
        Result.failure(AuthException("Error inesperado durante el login"))
    }

    suspend fun refresh(refreshToken: String): RefreshResult = try {
        val response = authApi.refresh(RefreshTokenRequest(refreshToken))
        if (response.isSuccessful) {
            val body = response.body()
            if (body != null && body.accessToken.isNotBlank() && body.refreshToken.isNotBlank()) {
                RefreshResult.Success(body)
            } else {
                RefreshResult.TransientError("Respuesta inválida del servidor")
            }
        } else {
            val code = response.code()
            val isInvalidSession =
                code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_BAD_REQUEST
            val fallback = if (isInvalidSession) "Sesión expirada" else "Error de conexión con el servidor"
            val message = ProblemDetailsParser.parseErrorMessage(response, fallback)
            if (isInvalidSession) {
                RefreshResult.InvalidSession(message)
            } else {
                RefreshResult.TransientError(message)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: SocketTimeoutException) {
        RefreshResult.TransientError("Tiempo de espera agotado al conectar con el servidor", e)
    } catch (e: IOException) {
        RefreshResult.TransientError("Error de conexión con el servidor", e)
    } catch (e: Exception) {
        RefreshResult.TransientError("Error de conexión con el servidor", e)
    }

    suspend fun logout(refreshToken: String?) {
        if (refreshToken.isNullOrBlank()) return
        try {
            authApi.logout(RefreshTokenRequest(refreshToken))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Network errors during logout are ignored; local session is cleared regardless.
        }
    }

    private fun buildDeviceName(): String? = listOfNotNull(Build.MANUFACTURER, Build.MODEL)
        .joinToString(" ")
        .trim()
        .take(MAX_DEVICE_NAME_LENGTH)
        .ifEmpty { null }

    companion object {
        private const val MAX_DEVICE_NAME_LENGTH = 100
    }
}

class AuthException(message: String) : Exception(message)
