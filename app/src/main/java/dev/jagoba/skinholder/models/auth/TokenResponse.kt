package dev.jagoba.skinholder.models.auth

data class TokenResponse(
    val accessToken: String,
    val accessTokenExpiresAt: String,
    val refreshToken: String,
    val refreshTokenExpiresAt: String,
    val sessionId: String,
    val user: AuthUser,
)

data class AuthUser(val id: Int, val username: String)

data class RefreshTokenRequest(val refreshToken: String)

data class AuthMeResponse(
    val id: Int = 0,
    val username: String = "",
    val createdAt: String = "",
    val client: String = "",
    val sessionId: String = "",
)

data class ProblemDetails(
    val title: String? = null,
    val status: Int? = null,
    val detail: String? = null,
    val code: String? = null,
    val errors: Map<String, List<String>>? = null,
)
