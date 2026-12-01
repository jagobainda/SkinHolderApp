package dev.jagoba.skinholder.core

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response as RetrofitResponse

class ProblemDetailsParserTest {

    @Test
    fun parsesInvalidCredentialsProblemDetails() {
        val response = errorResponse(
            code = 401,
            json = """{"title":"Credenciales no válidas","status":401,"code":"invalid_credentials"}""",
        )

        val message = ProblemDetailsParser.parseErrorMessage(response, "Fallback")

        assertEquals("Usuario o contraseña incorrectos", message)
    }

    @Test
    fun parsesLockedOutWithRetryAfterSeconds() {
        val response = errorResponse(
            code = 429,
            json = """{"title":"Cuenta bloqueada","status":429,"code":"locked_out"}""",
            retryAfter = "45",
        )

        val message = ProblemDetailsParser.parseErrorMessage(response, "Fallback")

        assertTrue(message.contains("bloqueada"))
        assertTrue(message.contains("45 segundos"))
    }

    @Test
    fun parsesLockedOutWithRetryAfterMinutes() {
        val response = errorResponse(
            code = 429,
            json = """{"title":"Cuenta bloqueada","status":429,"code":"locked_out"}""",
            retryAfter = "120",
        )

        val message = ProblemDetailsParser.parseErrorMessage(response, "Fallback")

        assertTrue(message.contains("bloqueada"))
        assertTrue(message.contains("2 minutos"))
    }

    @Test
    fun parsesRateLimitedWithAndWithoutRetryAfter() {
        val withHeader = errorResponse(
            code = 429,
            json = """{"title":"Demasiadas peticiones","status":429,"code":"rate_limited"}""",
            retryAfter = "60",
        )
        val withoutHeader = errorResponse(
            code = 429,
            json = """{"title":"Demasiadas peticiones","status":429,"code":"rate_limited"}""",
        )

        assertTrue(ProblemDetailsParser.parseErrorMessage(withHeader, "Fallback").contains("1 minuto"))
        assertEquals(
            "Demasiados intentos. Inténtalo más tarde.",
            ProblemDetailsParser.parseErrorMessage(withoutHeader, "Fallback"),
        )
    }

    @Test
    fun parsesValidationFailedUsingFirstFieldError() {
        val json = """
            {
                "title": "One or more validation errors occurred.",
                "status": 400,
                "code": "validation_failed",
                "errors": {
                    "newPassword": ["La nueva contraseña debe tener entre 15 y 128 caracteres."]
                }
            }
        """.trimIndent()
        val response = errorResponse(code = 400, json = json)

        val message = ProblemDetailsParser.parseErrorMessage(response, "Fallback")

        assertEquals("La nueva contraseña debe tener entre 15 y 128 caracteres.", message)
    }

    @Test
    fun parsesInvalidCurrentPassword() {
        val response = errorResponse(
            code = 400,
            json = """{"title":"Contraseña actual incorrecta","status":400,"code":"invalid_current_password"}""",
        )

        val message = ProblemDetailsParser.parseErrorMessage(response, "Fallback")

        assertEquals("La contraseña actual es incorrecta.", message)
    }

    @Test
    fun fallsBackGracefullyWhenBodyIsMalformedOrEmpty() {
        assertNull(ProblemDetailsParser.parse("{not-json"))
        assertNull(ProblemDetailsParser.parse(""))
        assertNull(ProblemDetailsParser.parseRetryAfterSeconds("invalid"))
        assertNull(ProblemDetailsParser.parseRetryAfterSeconds("0"))

        val response = errorResponse(code = 500, json = "not json")
        assertEquals("Error genérico", ProblemDetailsParser.parseErrorMessage(response, "Error genérico"))
    }

    private fun errorResponse(code: Int, json: String, retryAfter: String? = null): RetrofitResponse<Unit> {
        val body = json.toResponseBody("application/problem+json".toMediaType())
        val rawBuilder = Response.Builder()
            .code(code)
            .message("Error")
            .protocol(Protocol.HTTP_1_1)
            .request(Request.Builder().url("https://shapi.jagoba.dev/auth/login").build())
        if (retryAfter != null) {
            rawBuilder.header("Retry-After", retryAfter)
        }
        return RetrofitResponse.error(body, rawBuilder.build())
    }
}
