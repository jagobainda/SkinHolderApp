package dev.jagoba.skinholder.core

import dev.jagoba.skinholder.models.auth.TokenResponse
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthInterceptorTest {

    @Test
    fun addsBearerHeaderForProtectedEndpoints() {
        val protectedUrls = listOf(
            "https://shapi.jagoba.dev/Registros",
            "https://shapi.jagoba.dev/stats/summary",
            "https://shapi.jagoba.dev/auth/me",
            "https://shapi.jagoba.dev/UserSettings",
        )

        protectedUrls.forEach { url ->
            val sentRequest = executeThroughInterceptor(accessToken = "jwt-123", url = url)
            assertEquals("Bearer jwt-123", sentRequest.header(AuthInterceptor.HEADER_AUTHORIZATION))
        }
    }

    @Test
    fun omitsAuthorizationHeaderWhenNoAccessToken() {
        val sentRequest = executeThroughInterceptor(accessToken = null, url = "https://shapi.jagoba.dev/Registros")

        assertNull(sentRequest.header(AuthInterceptor.HEADER_AUTHORIZATION))
    }

    @Test
    fun excludesAnonymousAuthEndpointsEvenWhenTokenExists() {
        val anonymousUrls = listOf(
            "https://shapi.jagoba.dev/auth/login",
            "https://shapi.jagoba.dev/Auth/Login",
            "https://shapi.jagoba.dev/auth/refresh",
            "https://shapi.jagoba.dev/auth/logout",
        )

        anonymousUrls.forEach { url ->
            val sentRequest = executeThroughInterceptor(accessToken = "jwt-123", url = url)
            assertNull(sentRequest.header(AuthInterceptor.HEADER_AUTHORIZATION))
        }
    }

    private fun executeThroughInterceptor(accessToken: String?, url: String): Request {
        var capturedRequest: Request? = null
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(FakeTokenStore(accessToken)))
            .addInterceptor(
                Interceptor { chain ->
                    capturedRequest = chain.request()
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .build()
                },
            )
            .build()

        client.newCall(Request.Builder().url(url).build()).execute().close()
        return requireNotNull(capturedRequest)
    }

    private class FakeTokenStore(private val accessToken: String?) : SessionTokenStore {
        override fun getAccessToken(): String? = accessToken
        override fun getRefreshToken(): String? = null
        override suspend fun updateTokens(tokens: TokenResponse, expectedRefreshToken: String?): Boolean = false
        override suspend fun clearSession(keepLastUsername: Boolean): Boolean = false
        override suspend fun clearSession(keepLastUsername: Boolean, expectedRefreshToken: String?): Boolean = false
    }
}
