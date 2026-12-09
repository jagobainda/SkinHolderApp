package dev.jagoba.skinholder.views.useritems

import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jagoba.skinholder.R
import dev.jagoba.skinholder.core.BaseViewModel
import dev.jagoba.skinholder.core.SessionExpiredException
import dev.jagoba.skinholder.dataservice.repository.UserItemRepository
import dev.jagoba.skinholder.logic.POSITION_QUANTITY_RANGE
import dev.jagoba.skinholder.logic.PurchasePrice
import dev.jagoba.skinholder.models.items.UpdateUserItemRequest
import dev.jagoba.skinholder.models.items.UserItem
import java.net.HttpURLConnection
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class UserItemUiModel(
    val userItem: UserItem,
    val editedCantidad: Int = userItem.cantidad,
    val isSaving: Boolean = false,
    val saveResult: SaveResult? = null,
)

enum class SaveResult { SUCCESS, ERROR }

sealed class UserItemsUiState {
    data object Loading : UserItemsUiState()
    data class Success(val items: List<UserItemUiModel>) : UserItemsUiState()
    data object Error : UserItemsUiState()
    data object Empty : UserItemsUiState()
}

@HiltViewModel
class UserItemsViewModel @Inject constructor(private val userItemRepository: UserItemRepository) :
    BaseViewModel<UserItemsUiState>(UserItemsUiState.Loading) {

    val searchQuery = MutableStateFlow("")
    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    private val priceDrafts = mutableMapOf<Long, String>()
    private var loadJob: Job? = null
    private var reloadPending = false

    val filteredItems: StateFlow<UserItemsUiState> = combine(_uiState, searchQuery) { state, query ->
        if (state is UserItemsUiState.Success) {
            val search = ItemSearch(query)
            val items = state.items.filter { search.matches(it.userItem.marketHashName) }
            if (items.isEmpty()) UserItemsUiState.Empty else UserItemsUiState.Success(items)
        } else {
            state
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserItemsUiState.Loading)

    init {
        refresh()
    }

    fun refresh() {
        if (currentItems().any { it.isSaving }) {
            reloadPending = true
            return
        }
        reloadPending = false
        loadJob?.cancel()
        _uiState.value = UserItemsUiState.Loading
        loadJob = viewModelScope.launch(exceptionHandler) {
            userItemRepository.getUserItems().fold(
                onSuccess = { items ->
                    val sorted = items.sortedBy { it.marketHashName.lowercase() }
                    priceDrafts.keys.retainAll(sorted.map { it.userItemId }.toSet())
                    setItems(sorted.map(::UserItemUiModel))
                },
                onFailure = { error ->
                    if (error !is SessionExpiredException) _uiState.value = UserItemsUiState.Error
                },
            )
        }
    }

    fun incrementCantidad(id: Long) = adjustQuantity(id, 1)

    fun decrementCantidad(id: Long) = adjustQuantity(id, -1)

    private fun adjustQuantity(id: Long, delta: Int) {
        updateItem(id) { item ->
            if (item.isSaving) {
                item
            } else {
                item.copy(
                    editedCantidad = (item.editedCantidad + delta).coerceIn(POSITION_QUANTITY_RANGE),
                )
            }
        }
    }

    fun purchasePriceText(model: UserItemUiModel): String =
        priceDrafts[model.userItem.userItemId] ?: PurchasePrice.format(model.userItem.precioMedioCompra)

    fun editPurchasePrice(id: Long, value: String) {
        if (currentItem(id)?.isSaving == false) priceDrafts[id] = value
    }

    fun saveItem(id: Long) {
        val item = currentItem(id) ?: return
        if (item.isSaving || item.editedCantidad !in POSITION_QUANTITY_RANGE) return
        val price = PurchasePrice.parse(purchasePriceText(item)).getOrElse {
            showMessage(R.string.user_item_invalid_purchase_price)
            return
        }

        updateItem(id) { it.copy(isSaving = true, saveResult = null) }
        viewModelScope.launch(exceptionHandler) {
            val request = UpdateUserItemRequest(item.editedCantidad, price)
            userItemRepository.updateUserItem(id, request).fold(
                onSuccess = { saved ->
                    priceDrafts.remove(id)
                    updateItem(id) { UserItemUiModel(saved, saveResult = SaveResult.SUCCESS) }
                },
                onFailure = { error ->
                    updateItem(id) { it.copy(isSaving = false, saveResult = SaveResult.ERROR) }
                    reportFailure(error, R.string.user_items_save_error)
                },
            )
            if (reloadPending) refresh()
            val savedState = currentItem(id)
            delay(1500)
            updateItem(id) { if (it === savedState) it.copy(saveResult = null) else it }
        }
    }

    fun deleteItem(id: Long) {
        if (currentItem(id)?.isSaving != false) return

        updateItem(id) { it.copy(isSaving = true, saveResult = null) }
        viewModelScope.launch(exceptionHandler) {
            userItemRepository.deleteUserItem(id).fold(
                onSuccess = {
                    priceDrafts.remove(id)
                    setItems(currentItems().filterNot { it.userItem.userItemId == id })
                    showMessage(R.string.user_items_deleted)
                },
                onFailure = { error ->
                    updateItem(id) { it.copy(isSaving = false) }
                    reportFailure(error, R.string.user_items_delete_error)
                },
            )
            if (reloadPending) refresh()
        }
    }

    private fun reportFailure(error: Throwable, @StringRes messageRes: Int) {
        when {
            error is SessionExpiredException -> Unit

            (error as? HttpException)?.code() == HttpURLConnection.HTTP_NOT_FOUND -> {
                showMessage(R.string.user_items_not_found)
                reloadPending = true
            }

            else -> showMessage(messageRes)
        }
    }

    private fun showMessage(@StringRes messageRes: Int) {
        _messages.tryEmit(messageRes)
    }

    private fun currentItems(): List<UserItemUiModel> = (_uiState.value as? UserItemsUiState.Success)?.items.orEmpty()

    private fun currentItem(id: Long): UserItemUiModel? = currentItems().find { it.userItem.userItemId == id }

    private fun updateItem(id: Long, update: (UserItemUiModel) -> UserItemUiModel) {
        val state = _uiState.value as? UserItemsUiState.Success ?: return
        setItems(state.items.map { if (it.userItem.userItemId == id) update(it) else it })
    }

    private fun setItems(items: List<UserItemUiModel>) {
        _uiState.value = if (items.isEmpty()) UserItemsUiState.Empty else UserItemsUiState.Success(items)
    }

    fun ownedItemIds(): List<Int> = currentItems().map { it.userItem.itemId }
}
