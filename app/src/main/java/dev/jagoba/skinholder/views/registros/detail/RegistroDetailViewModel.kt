package dev.jagoba.skinholder.views.registros.detail

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jagoba.skinholder.R
import dev.jagoba.skinholder.core.BaseViewModel
import dev.jagoba.skinholder.core.SessionExpiredException
import dev.jagoba.skinholder.dataservice.repository.RegistroRepository
import dev.jagoba.skinholder.models.registros.Registro
import dev.jagoba.skinholder.models.registros.RegistroPrice
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DetailSortField { NAME, CANTIDAD, STEAM, CSFLOAT, BUFF }

data class DetailSortOption(val field: DetailSortField = DetailSortField.NAME, val ascending: Boolean = true)

sealed class RegistroDetailUiState {
    data object Loading : RegistroDetailUiState()
    data class Success(val registro: Registro, val items: List<RegistroPrice>) : RegistroDetailUiState()
    data class Error(@StringRes val messageRes: Int) : RegistroDetailUiState()
}

@HiltViewModel
class RegistroDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val registroRepository: RegistroRepository,
) : BaseViewModel<RegistroDetailUiState>(RegistroDetailUiState.Loading) {

    private val registroId: Long = savedStateHandle["registroId"] ?: 0L

    private val _sortOption = MutableStateFlow(DetailSortOption())

    val sortedState: StateFlow<RegistroDetailUiState> = combine(
        _uiState,
        _sortOption,
    ) { state, sort ->
        when (state) {
            is RegistroDetailUiState.Success -> {
                val sorted = sortItems(state.items, sort)
                state.copy(items = sorted)
            }

            else -> state
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RegistroDetailUiState.Loading)

    init {
        loadDetail()
    }

    private fun loadDetail() {
        _uiState.value = RegistroDetailUiState.Loading
        viewModelScope.launch(exceptionHandler) {
            val registros = registroRepository.getRegistros().getOrElse { error ->
                if (error !is SessionExpiredException) {
                    _uiState.value = RegistroDetailUiState.Error(R.string.registros_error)
                }
                return@launch
            }
            val registro = registros.find { it.registroId == registroId }
            if (registro == null) {
                _uiState.value = RegistroDetailUiState.Error(R.string.registro_detail_not_found)
                return@launch
            }
            registroRepository.getRegistroPrices(registroId).fold(
                onSuccess = { _uiState.value = RegistroDetailUiState.Success(registro, it) },
                onFailure = { error ->
                    if (error !is SessionExpiredException) {
                        _uiState.value = RegistroDetailUiState.Error(R.string.registro_detail_prices_error)
                    }
                },
            )
        }
    }

    fun setSortOption(field: DetailSortField) {
        val current = _sortOption.value
        _sortOption.value = if (current.field == field) {
            current.copy(ascending = !current.ascending)
        } else {
            DetailSortOption(field = field, ascending = true)
        }
    }

    private fun sortItems(items: List<RegistroPrice>, sort: DetailSortOption): List<RegistroPrice> {
        val comparator = when (sort.field) {
            DetailSortField.NAME -> compareBy<RegistroPrice> { it.marketHashName.lowercase() }
            DetailSortField.CANTIDAD -> compareBy { it.cantidad }
            DetailSortField.STEAM -> compareBy { it.precioSteam }
            DetailSortField.CSFLOAT -> compareBy { it.precioCsFloat }
            DetailSortField.BUFF -> compareBy { it.precioBuff }
        }
        return items.sortedWith(if (sort.ascending) comparator else comparator.reversed())
    }
}
