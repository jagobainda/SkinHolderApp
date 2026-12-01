package dev.jagoba.skinholder.core

import com.google.gson.Gson
import dev.jagoba.skinholder.models.auth.ProblemDetails
import retrofit2.Response

object ProblemDetailsParser {

    const val CODE_INVALID_CREDENTIALS = "invalid_credentials"
    const val CODE_LOCKED_OUT = "locked_out"
    const val CODE_RATE_LIMITED = "rate_limited"
    const val CODE_VALIDATION_FAILED = "validation_failed"
    const val CODE_INVALID_CURRENT_PASSWORD = "invalid_current_password"

    private const val HTTP_TOO_MANY_REQUESTS = 429
    private const val HEADER_RETRY_AFTER = "Retry-After"

    private val gson = Gson()

    fun parse(errorBody: String?): ProblemDetails? {
        if (errorBody.isNullOrBlank()) return null
        return runCatching { gson.fromJson(errorBody, ProblemDetails::class.java) }.getOrNull()
    }

    fun parseRetryAfterSeconds(headerValue: String?): Int? = headerValue?.trim()?.toIntOrNull()?.takeIf { it > 0 }

    fun parseErrorMessage(response: Response<*>, fallback: String): String {
        val errorBody = runCatching { response.errorBody()?.string() }.getOrNull()
        val problem = parse(errorBody)
        val retryAfter = parseRetryAfterSeconds(response.headers()[HEADER_RETRY_AFTER])
        return resolveMessage(response.code(), problem, retryAfter, fallback)
    }

    fun resolveMessage(statusCode: Int, problem: ProblemDetails?, retryAfterSeconds: Int?, fallback: String): String =
        when (problem?.code) {
            CODE_INVALID_CREDENTIALS -> "Usuario o contraseña incorrectos"

            CODE_LOCKED_OUT -> formatWaitMessage("Cuenta bloqueada temporalmente.", retryAfterSeconds)

            CODE_RATE_LIMITED -> formatWaitMessage("Demasiados intentos.", retryAfterSeconds)

            CODE_INVALID_CURRENT_PASSWORD -> "La contraseña actual es incorrecta."

            CODE_VALIDATION_FAILED ->
                firstValidationError(problem)
                    ?: problem.detail?.takeIf { it.isNotBlank() }
                    ?: problem.title?.takeIf { it.isNotBlank() }
                    ?: "Los datos introducidos no son válidos."

            else -> when (statusCode) {
                HTTP_TOO_MANY_REQUESTS -> formatWaitMessage("Demasiados intentos.", retryAfterSeconds)

                else ->
                    problem?.detail?.takeIf { it.isNotBlank() }
                        ?: problem?.title?.takeIf { it.isNotBlank() }
                        ?: fallback
            }
        }

    private fun firstValidationError(problem: ProblemDetails): String? =
        problem.errors?.values?.flatten()?.firstOrNull { it.isNotBlank() }

    private fun formatWaitMessage(prefix: String, retryAfterSeconds: Int?): String =
        if (retryAfterSeconds != null && retryAfterSeconds > 0) {
            "$prefix Inténtalo de nuevo en ${formatDuration(retryAfterSeconds)}."
        } else {
            "$prefix Inténtalo más tarde."
        }

    private fun formatDuration(seconds: Int): String = when {
        seconds >= 60 -> {
            val minutes = (seconds + 59) / 60
            if (minutes == 1) "1 minuto" else "$minutes minutos"
        }

        seconds == 1 -> "1 segundo"

        else -> "$seconds segundos"
    }
}
