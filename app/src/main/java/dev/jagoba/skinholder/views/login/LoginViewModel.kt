package dev.jagoba.skinholder.views.login

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jagoba.skinholder.core.AuthSessionManager
import dev.jagoba.skinholder.core.BaseViewModel
import dev.jagoba.skinholder.core.SessionExpiredNotifier
import dev.jagoba.skinholder.dataservice.repository.AuthRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class LoginUiState {
    data object Idle : LoginUiState()
    data object Loading : LoginUiState()
    data class Success(val username: String) : LoginUiState()
    data class Error(val message: String) : LoginUiState()
}

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val authSessionManager: AuthSessionManager,
    private val sessionExpiredNotifier: SessionExpiredNotifier,
) : BaseViewModel<LoginUiState>(LoginUiState.Idle) {

    private val _keepSession = MutableStateFlow(false)
    val keepSession: StateFlow<Boolean> = _keepSession.asStateFlow()

    private val _lastUsername = MutableStateFlow<String?>(null)
    val lastUsername: StateFlow<String?> = _lastUsername.asStateFlow()

    init {
        viewModelScope.launch(exceptionHandler) {
            _lastUsername.value = authSessionManager.getLastUsername()
        }
    }

    fun setKeepSession(value: Boolean) {
        _keepSession.value = value
    }

    fun login(username: String, password: String) {
        if (username.isBlank() || password.isEmpty()) {
            _uiState.value = LoginUiState.Error("Debes introducir usuario y contraseña.")
            return
        }

        _uiState.value = LoginUiState.Loading

        viewModelScope.launch(exceptionHandler) {
            val result = authRepository.login(username.trim(), password)
            result.fold(
                onSuccess = { response ->
                    val previousRefreshToken = authSessionManager.loadPersistedRefreshToken()
                    if (!previousRefreshToken.isNullOrBlank() && previousRefreshToken != response.refreshToken) {
                        authRepository.logout(previousRefreshToken)
                    }
                    authSessionManager.saveSession(response, keepSession = _keepSession.value)
                    sessionExpiredNotifier.reset()
                    _uiState.value = LoginUiState.Success(response.user.username)
                },
                onFailure = { error ->
                    _uiState.value = LoginUiState.Error(
                        error.message ?: "Error inesperado durante el login",
                    )
                },
            )
        }
    }
}
