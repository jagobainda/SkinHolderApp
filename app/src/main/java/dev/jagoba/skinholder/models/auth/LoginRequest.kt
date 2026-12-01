package dev.jagoba.skinholder.models.auth

data class LoginRequest(
    val username: String,
    val password: String,
    val client: String = "android",
    val deviceName: String? = null,
)
