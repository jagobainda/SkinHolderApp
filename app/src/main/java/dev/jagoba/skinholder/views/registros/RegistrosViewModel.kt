package dev.jagoba.skinholder.views.registros

import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jagoba.skinholder.R
import dev.jagoba.skinholder.core.BaseViewModel
import dev.jagoba.skinholder.core.SessionExpiredException
import dev.jagoba.skinholder.dataservice.repository.RegistroRepository
import dev.jagoba.skinholder.dataservice.repository.UserItemRepository
import dev.jagoba.skinholder.logic.RegistroPriceLogic
import dev.jagoba.skinholder.models.registros.CreateRegistroRequest
import dev.jagoba.skinholder.models.registros.Registro
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

enum class SortField { FECHA, STEAM, CSFLOAT, BUFF }

data class SortOption(val field: SortField = SortField.FECHA, val ascending: Boolean = false)

sealed class RegistrosUiState {
    data object Loading : RegistrosUiState()
    data object Loaded : RegistrosUiState()
    data class Error(val message: String) : RegistrosUiState()
    data object Empty : RegistrosUiState()
}

sealed class ConsultaState {
    data object Idle : ConsultaState()
    data class Loading(val progreso: Int, val total: Int) : ConsultaState()
    data object Success : ConsultaState()
    data object Error : ConsultaState()
}

sealed class RegistrosEvent {
    data object Deleted : RegistrosEvent()
    data object DeleteError : RegistrosEvent()
    data object ConsultaSuccess : RegistrosEvent()
    data class ConsultaError(@StringRes val messageRes: Int) : RegistrosEvent()
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RegistrosViewModel @Inject constructor(
    private val registroRepository: RegistroRepository,
    private val userItemRepository: UserItemRepository,
    private val registroPriceLogic: RegistroPriceLogic,
) : BaseViewModel<RegistrosUiState>(RegistrosUiState.Loading) {

    private val _allRegistros = MutableStateFlow<List<Registro>>(emptyList())

    private val _dateRange = MutableStateFlow<ClosedRange<LocalDate>?>(null)

    private val _sortOption = MutableStateFlow(SortOption())
    val sortOption: StateFlow<SortOption> = _sortOption

    private val _events = MutableSharedFlow<RegistrosEvent>()
    val events = _events.asSharedFlow()

    private val _consultaState = MutableStateFlow<ConsultaState>(ConsultaState.Idle)
    val consultaState: StateFlow<ConsultaState> = _consultaState.asStateFlow()

    private var loadJob: Job? = null

    private val filteredSorted: Flow<List<Registro>> = combine(
        _allRegistros,
        _dateRange,
        _sortOption,
    ) { registros, range, sort ->
        val filtered = if (range == null) {
            registros
        } else {
            registros.filter { registro ->
                parseRegistroDate(registro.fechaHora)?.toLocalDate()?.let { it in range } == true
            }
        }

        val comparator = when (sort.field) {
            SortField.FECHA -> compareBy<Registro> { parseRegistroDate(it.fechaHora)?.toInstant() }
            SortField.STEAM -> compareBy { it.totalSteam }
            SortField.CSFLOAT -> compareBy { it.totalCsFloat }
            SortField.BUFF -> compareBy { it.totalBuff }
        }
        filtered.sortedWith(if (sort.ascending) comparator else comparator.reversed())
    }

    val pagingData: Flow<PagingData<Registro>> = filteredSorted.flatMapLatest { list ->
        Pager(PagingConfig(pageSize = 20, enablePlaceholders = false)) {
            ListPagingSource(list)
        }.flow
    }.cachedIn(viewModelScope)

    init {
        loadRegistros()
    }

    private fun loadRegistros() {
        loadJob?.cancel()
        _uiState.value = RegistrosUiState.Loading
        loadJob = viewModelScope.launch(exceptionHandler) {
            registroRepository.getRegistros().fold(
                onSuccess = { registros ->
                    _allRegistros.value = registros
                    _uiState.value = if (registros.isEmpty()) {
                        RegistrosUiState.Empty
                    } else {
                        RegistrosUiState.Loaded
                    }
                },
                onFailure = { error ->
                    if (error !is SessionExpiredException) {
                        _uiState.value = RegistrosUiState.Error(
                            error.message ?: "Error inesperado",
                        )
                    }
                },
            )
        }
    }

    fun refresh() {
        loadRegistros()
    }

    fun setDateRange(start: LocalDate, end: LocalDate) {
        _dateRange.value = start..end
    }

    fun clearDateRange() {
        _dateRange.value = null
    }

    fun setSortOption(field: SortField) {
        val current = _sortOption.value
        _sortOption.value = if (current.field == field) {
            current.copy(ascending = !current.ascending)
        } else {
            SortOption(field = field, ascending = false)
        }
    }

    fun deleteRegistro(registroId: Long) {
        viewModelScope.launch(exceptionHandler) {
            registroRepository.deleteRegistro(registroId).fold(
                onSuccess = {
                    loadRegistros()
                    _events.emit(RegistrosEvent.Deleted)
                },
                onFailure = { error ->
                    if (error !is SessionExpiredException) _events.emit(RegistrosEvent.DeleteError)
                },
            )
        }
    }

    fun consultarPrecios() {
        if (_consultaState.value is ConsultaState.Loading) return
        _consultaState.value = ConsultaState.Loading(progreso = 0, total = 0)

        viewModelScope.launch(exceptionHandler) {
            try {
                val positions = userItemRepository.getUserItems().getOrThrow()
                val total = positions.size
                when {
                    total == 0 -> finishConsultaWithError(R.string.registros_consulta_no_positions)

                    total > MAX_POSITIONS -> finishConsultaWithError(R.string.registros_consulta_position_limit)

                    else -> {
                        _consultaState.value = ConsultaState.Loading(progreso = 0, total = total)
                        val prices = registroPriceLogic.collectPrices(positions) { progress ->
                            _consultaState.value = ConsultaState.Loading(progreso = progress, total = total)
                        }
                        val registro = registroRepository.createRegistro(CreateRegistroRequest(prices)).getOrThrow()
                        _allRegistros.value = listOf(registro) + _allRegistros.value.filter {
                            it.registroId != registro.registroId
                        }
                        if (loadJob?.isActive == true) {
                            loadRegistros()
                        } else {
                            _uiState.value = RegistrosUiState.Loaded
                        }
                        _consultaState.value = ConsultaState.Success
                        _events.emit(RegistrosEvent.ConsultaSuccess)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SessionExpiredException) {
                _consultaState.value = ConsultaState.Idle
            } catch (_: Exception) {
                finishConsultaWithError(R.string.registros_consulta_error)
            }
        }
    }

    private suspend fun finishConsultaWithError(@StringRes messageRes: Int) {
        _consultaState.value = ConsultaState.Error
        _events.emit(RegistrosEvent.ConsultaError(messageRes))
    }

    private companion object {
        const val MAX_POSITIONS = 250
    }
}

class ListPagingSource<T : Any>(private val items: List<T>) : PagingSource<Int, T>() {

    override fun getRefreshKey(state: PagingState<Int, T>): Int? = state.anchorPosition?.let { anchor ->
        state.closestPageToPosition(anchor)?.prevKey?.plus(1)
            ?: state.closestPageToPosition(anchor)?.nextKey?.minus(1)
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, T> {
        val page = params.key ?: 0
        val pageSize = params.loadSize
        val fromIndex = page * pageSize
        val toIndex = minOf(fromIndex + pageSize, items.size)

        return if (fromIndex >= items.size) {
            LoadResult.Page(data = emptyList(), prevKey = null, nextKey = null)
        } else {
            LoadResult.Page(
                data = items.subList(fromIndex, toIndex),
                prevKey = if (page == 0) null else page - 1,
                nextKey = if (toIndex >= items.size) null else page + 1,
            )
        }
    }
}
