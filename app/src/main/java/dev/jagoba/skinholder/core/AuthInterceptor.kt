package dev.jagoba.skinholder.core

import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(private val tokenStore: SessionTokenStore) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (isAnonymousAuthPath(request.url.encodedPath)) {
            return chain.proceed(request)
        }

        val token = tokenStore.getAccessToken()
        val outgoingRequest = if (!token.isNullOrBlank()) {
            request.newBuilder()
                .header(HEADER_AUTHORIZATION, "$BEARER_PREFIX$token")
                .build()
        } else {
            request
        }

        return chain.proceed(outgoingRequest)
    }

    companion object {
        const val HEADER_AUTHORIZATION = "Authorization"
        const val BEARER_PREFIX = "Bearer "

        fun isAnonymousAuthPath(encodedPath: String): Boolean {
            val normalized = encodedPath.lowercase()
            return normalized.endsWith("/auth/login") ||
                normalized.endsWith("/auth/refresh") ||
                normalized.endsWith("/auth/logout")
        }
    }
}
