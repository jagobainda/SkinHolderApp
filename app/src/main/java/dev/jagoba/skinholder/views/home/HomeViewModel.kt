package dev.jagoba.skinholder.views.home

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jagoba.skinholder.core.BaseViewModel
import dev.jagoba.skinholder.core.SessionExpiredException
import dev.jagoba.skinholder.dataservice.repository.DashboardRepository
import dev.jagoba.skinholder.models.dashboard.DashboardStats
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed class DashboardUiState {
    data object Loading : DashboardUiState()
    data class Success(val stats: DashboardStats) : DashboardUiState()
    data class Error(val message: String) : DashboardUiState()
}

@HiltViewModel
class HomeViewModel @Inject constructor(private val dashboardRepository: DashboardRepository) :
    BaseViewModel<DashboardUiState>(DashboardUiState.Loading) {

    private val manualRefresh = MutableStateFlow(0)

    init {
        viewModelScope.launch(exceptionHandler) {
            combine(dashboardRepository.registroUpdates, manualRefresh, ::Pair).collectLatest {
                while (isActive) {
                    _uiState.value = DashboardUiState.Loading
                    try {
                        _uiState.value = DashboardUiState.Success(dashboardRepository.getDashboardStats())
                    } catch (_: SessionExpiredException) {
                        return@collectLatest
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _uiState.value = DashboardUiState.Error(e.message ?: "Error cargando el dashboard")
                    }
                    delay(REFRESH_INTERVAL_MS)
                }
            }
        }
    }

    fun loadDashboard() {
        manualRefresh.update { it + 1 }
    }

    companion object {
        private const val REFRESH_INTERVAL_MS = 30_000L
    }
}
