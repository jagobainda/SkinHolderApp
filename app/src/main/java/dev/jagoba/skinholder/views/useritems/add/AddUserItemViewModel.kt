package dev.jagoba.skinholder.views.useritems.add

import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jagoba.skinholder.R
import dev.jagoba.skinholder.core.BaseViewModel
import dev.jagoba.skinholder.core.SessionExpiredException
import dev.jagoba.skinholder.dataservice.repository.ItemsRepository
import dev.jagoba.skinholder.dataservice.repository.UserItemRepository
import dev.jagoba.skinholder.logic.PurchasePrice
import dev.jagoba.skinholder.logic.parsePositionQuantity
import dev.jagoba.skinholder.models.items.CreateUserItemRequest
import dev.jagoba.skinholder.models.items.Item
import dev.jagoba.skinholder.views.useritems.ItemSearch
import java.net.HttpURLConnection
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException

sealed class AddUserItemUiState {
    data object Loading : AddUserItemUiState()
    data class Ready(val items: List<Item>) : AddUserItemUiState()
    data object Error : AddUserItemUiState()
}

sealed class AddUserItemEvent {
    data class Message(@StringRes val messageRes: Int) : AddUserItemEvent()
    data object Saved : AddUserItemEvent()
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AddUserItemViewModel @Inject constructor(
    private val itemsRepository: ItemsRepository,
    private val userItemRepository: UserItemRepository,
) : BaseViewModel<AddUserItemUiState>(AddUserItemUiState.Loading) {

    val searchQuery = MutableStateFlow("")
    private val _selectedItemId = MutableStateFlow<Int?>(null)
    val selectedItemId = _selectedItemId.asStateFlow()
    private val _isSaving = MutableStateFlow(false)
    val isSaving = _isSaving.asStateFlow()

    private val ownedItemIds = MutableStateFlow<Set<Int>>(emptySet())

    private val _events = MutableSharedFlow<AddUserItemEvent>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events = _events.asSharedFlow()

    val filteredItems = combine(_uiState, searchQuery, ownedItemIds, ::Triple)
        .mapLatest { (state, query, owned) ->
            if (state !is AddUserItemUiState.Ready) return@mapLatest state
            withContext(Dispatchers.Default) {
                val context = currentCoroutineContext()
                val search = ItemSearch(query)
                AddUserItemUiState.Ready(
                    state.items.filter {
                        context.ensureActive()
                        it.itemId !in owned && search.matches(it.marketHashName)
                    },
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AddUserItemUiState.Loading)

    init {
        viewModelScope.launch(exceptionHandler) {
            itemsRepository.getItems().fold(
                onSuccess = { _uiState.value = AddUserItemUiState.Ready(it) },
                onFailure = { if (it !is SessionExpiredException) _uiState.value = AddUserItemUiState.Error },
            )
        }
    }

    fun setOwnedItemIds(ids: Collection<Int>) {
        ownedItemIds.value = ids.toSet()
    }

    fun onSelectItem(item: Item) {
        _selectedItemId.value = item.itemId
    }

    fun submit(quantityText: String, priceText: String) {
        if (_isSaving.value) return

        val state = _uiState.value
        if (state !is AddUserItemUiState.Ready || state.items.isEmpty()) {
            showMessage(R.string.add_item_error_no_items)
            return
        }

        val id = _selectedItemId.value
        if (id == null) {
            showMessage(R.string.add_item_error_select)
            return
        }

        if (id in ownedItemIds.value) {
            showMessage(R.string.add_item_error_already_owned)
            return
        }

        val quantity = parsePositionQuantity(quantityText)
        if (quantity == null) {
            showMessage(R.string.add_item_error_invalid_qty)
            return
        }

        val price = PurchasePrice.parse(priceText).getOrElse {
            showMessage(R.string.user_item_invalid_purchase_price)
            return
        }

        _isSaving.value = true
        viewModelScope.launch(exceptionHandler) {
            try {
                userItemRepository.addUserItem(CreateUserItemRequest(id, quantity, price)).fold(
                    onSuccess = { _events.emit(AddUserItemEvent.Saved) },
                    onFailure = { error ->
                        when {
                            error is SessionExpiredException -> Unit

                            (error as? HttpException)?.code() == HttpURLConnection.HTTP_CONFLICT ->
                                showMessage(R.string.add_item_error_already_owned)

                            else -> showMessage(R.string.add_item_error_add)
                        }
                    },
                )
            } finally {
                _isSaving.value = false
            }
        }
    }

    private fun showMessage(@StringRes messageRes: Int) {
        _events.tryEmit(AddUserItemEvent.Message(messageRes))
    }
}
