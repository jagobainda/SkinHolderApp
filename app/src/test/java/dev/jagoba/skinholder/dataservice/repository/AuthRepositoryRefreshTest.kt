package dev.jagoba.skinholder.dataservice.repository

import dev.jagoba.skinholder.core.RefreshResult
import dev.jagoba.skinholder.dataservice.api.AuthApi
import dev.jagoba.skinholder.models.auth.AuthMeResponse
import dev.jagoba.skinholder.models.auth.AuthUser
import dev.jagoba.skinholder.models.auth.LoginRequest
import dev.jagoba.skinholder.models.auth.RefreshTokenRequest
import dev.jagoba.skinholder.models.auth.TokenResponse
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response as RetrofitResponse

class AuthRepositoryRefreshTest {

    @Test
    fun returnsSuccessForValid200Response() = runBlocking {
        val tokens = TokenResponse(
            accessToken = "new-access",
            accessTokenExpiresAt = "2026-12-01T12:10:00Z",
            refreshToken = "new-refresh",
            refreshTokenExpiresAt = "2026-12-31T12:00:00Z",
            sessionId = "231282ff-4208-435a-82fe-ba264942c2bf",
            user = AuthUser(id = 42, username = "demo"),
        )
        val repository = AuthRepository(FakeAuthApi { RetrofitResponse.success(tokens) })

        val result = repository.refresh("old-refresh")

        assertEquals(RefreshResult.Success(tokens), result)
    }

    @Test
    fun returnsInvalidSessionFor401And400() = runBlocking {
        val repo401 = AuthRepository(
            FakeAuthApi {
                errorResponse(401, """{"title":"Refresh no válido","status":401,"code":"invalid_refresh_token"}""")
            },
        )
        val repo400 = AuthRepository(
            FakeAuthApi {
                errorResponse(400, """{"title":"Invalid","status":400,"code":"validation_failed"}""")
            },
        )

        assertTrue(repo401.refresh("bad") is RefreshResult.InvalidSession)
        assertTrue(repo400.refresh("bad") is RefreshResult.InvalidSession)
    }

    @Test
    fun returnsTransientErrorFor429And5xx() = runBlocking {
        val repo429 = AuthRepository(
            FakeAuthApi {
                errorResponse(
                    code = 429,
                    json = """{"title":"Demasiadas peticiones","status":429,"code":"rate_limited"}""",
                    retryAfter = "30",
                )
            },
        )
        val repo503 = AuthRepository(
            FakeAuthApi { errorResponse(503, "") },
        )

        val result429 = repo429.refresh("valid")
        val result503 = repo503.refresh("valid")

        assertTrue(result429 is RefreshResult.TransientError)
        assertTrue((result429 as RefreshResult.TransientError).message.contains("30 segundos"))
        assertTrue(result503 is RefreshResult.TransientError)
    }

    @Test
    fun returnsTransientErrorOnIOExceptionAndTimeout() = runBlocking {
        val repoIO = AuthRepository(FakeAuthApi { throw IOException("Offline") })
        val repoTimeout = AuthRepository(FakeAuthApi { throw SocketTimeoutException("Timeout") })

        val resultIO = repoIO.refresh("valid")
        val resultTimeout = repoTimeout.refresh("valid")

        assertTrue(resultIO is RefreshResult.TransientError)
        assertTrue((resultIO as RefreshResult.TransientError).cause is IOException)
        assertTrue(resultTimeout is RefreshResult.TransientError)
        assertTrue((resultTimeout as RefreshResult.TransientError).cause is SocketTimeoutException)
    }

    private fun errorResponse(code: Int, json: String, retryAfter: String? = null): RetrofitResponse<TokenResponse> {
        val body = json.toResponseBody("application/problem+json".toMediaType())
        val rawBuilder = Response.Builder()
            .code(code)
            .message("Error")
            .protocol(Protocol.HTTP_1_1)
            .request(Request.Builder().url("https://shapi.jagoba.dev/auth/refresh").build())
        if (retryAfter != null) {
            rawBuilder.header("Retry-After", retryAfter)
        }
        return RetrofitResponse.error(body, rawBuilder.build())
    }

    private class FakeAuthApi(private val onRefresh: suspend (RefreshTokenRequest) -> RetrofitResponse<TokenResponse>) :
        AuthApi {
        override suspend fun login(request: LoginRequest): RetrofitResponse<TokenResponse> =
            throw UnsupportedOperationException()

        override suspend fun refresh(request: RefreshTokenRequest): RetrofitResponse<TokenResponse> = onRefresh(request)

        override suspend fun logout(request: RefreshTokenRequest): RetrofitResponse<Unit> =
            throw UnsupportedOperationException()

        override suspend fun me(): RetrofitResponse<AuthMeResponse> = throw UnsupportedOperationException()
    }
}
