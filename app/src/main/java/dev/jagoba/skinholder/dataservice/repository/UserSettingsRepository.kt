package dev.jagoba.skinholder.dataservice.repository

import dev.jagoba.skinholder.core.ProblemDetailsParser
import dev.jagoba.skinholder.dataservice.api.UserSettingsApiService
import dev.jagoba.skinholder.models.UserInfoResponse
import dev.jagoba.skinholder.models.auth.ChangePasswordRequest
import dev.jagoba.skinholder.models.auth.DeleteAccountRequest
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

class UserSettingsRepository @Inject constructor(private val api: UserSettingsApiService) {

    suspend fun getUserInfo(): Result<UserInfoResponse> = try {
        val response = api.getUserInfo()
        if (response.isSuccessful) {
            Result.success(response.body() ?: UserInfoResponse())
        } else {
            val message = ProblemDetailsParser.parseErrorMessage(response, "Error ${response.code()}")
            Result.failure(Exception(message))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun changePassword(currentPassword: String, newPassword: String): Result<String> = try {
        val response = api.changePassword(ChangePasswordRequest(currentPassword, newPassword))
        if (response.isSuccessful) {
            Result.success("Contraseña actualizada correctamente.")
        } else {
            val message = ProblemDetailsParser.parseErrorMessage(response, "Error al cambiar la contraseña.")
            Result.failure(Exception(message))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteAccount(currentPassword: String): Result<String> = try {
        val response = api.deleteAccount(DeleteAccountRequest(currentPassword))
        if (response.isSuccessful) {
            Result.success("Cuenta eliminada correctamente.")
        } else {
            val message = ProblemDetailsParser.parseErrorMessage(response, "Error al eliminar la cuenta.")
            Result.failure(Exception(message))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
