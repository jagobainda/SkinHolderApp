package dev.jagoba.skinholder.views.useritems.add

import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import dagger.hilt.android.AndroidEntryPoint
import dev.jagoba.skinholder.R
import dev.jagoba.skinholder.databinding.BottomSheetAddUserItemBinding
import dev.jagoba.skinholder.views.useritems.usePurchasePriceKeyboard
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@AndroidEntryPoint
class AddUserItemBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetAddUserItemBinding? = null
    private val binding get() = _binding!!
    private val viewModel: AddUserItemViewModel by viewModels()
    private lateinit var adapter: AvailableItemAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = BottomSheetAddUserItemBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val ownedIds = arguments?.getIntArray(ARG_OWNED_IDS)?.toList().orEmpty()
        viewModel.setOwnedItemIds(ownedIds)

        setupSheet()
        setupRecycler()
        setupInputs()
        setupButton()
        observeState()
        observeEvents()
    }

    private fun setupSheet() {
        (dialog as? BottomSheetDialog)?.behavior?.apply {
            skipCollapsed = true
            state = BottomSheetBehavior.STATE_EXPANDED
        }
    }

    private fun setupRecycler() {
        adapter = AvailableItemAdapter(viewModel::onSelectItem)
        binding.recyclerAvailableItems.apply {
            layoutManager = LinearLayoutManager(requireContext())
            itemAnimator = null
            adapter = this@AddUserItemBottomSheet.adapter
            addOnItemTouchListener(KeepSheetStillWhileTouched())
        }
    }

    private inner class KeepSheetStillWhileTouched : RecyclerView.SimpleOnItemTouchListener() {
        override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
            val released = e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL
            (dialog as? BottomSheetDialog)?.behavior?.isDraggable = released
            return false
        }
    }

    private fun setupInputs() {
        binding.editSearchItems.doAfterTextChanged { text ->
            viewModel.searchQuery.value = text?.toString().orEmpty()
        }
        binding.editPurchasePrice.usePurchasePriceKeyboard()
    }

    private fun setupButton() {
        binding.btnAddItem.setOnClickListener {
            viewModel.submit(binding.editQuantity.text.toString(), binding.editPurchasePrice.text.toString())
        }
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.filteredItems.collectLatest { state ->
                        val items = (state as? AddUserItemUiState.Ready)?.items.orEmpty()
                        adapter.submitItems(items)
                        binding.textEmptyItems.isVisible = items.isEmpty()
                        binding.textEmptyItems.setText(
                            when (state) {
                                AddUserItemUiState.Loading -> R.string.add_item_loading
                                AddUserItemUiState.Error -> R.string.add_item_catalog_error
                                is AddUserItemUiState.Ready -> R.string.add_item_no_items_found
                            },
                        )
                    }
                }
                launch {
                    viewModel.selectedItemId.collectLatest { id ->
                        adapter.select(id, binding.recyclerAvailableItems)
                    }
                }
                launch {
                    viewModel.isSaving.collectLatest { saving ->
                        binding.progressAdd.isVisible = saving
                        binding.btnAddItem.isEnabled = !saving
                    }
                }
            }
        }
    }

    private fun observeEvents() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.events.collectLatest { event ->
                    val ctx = context ?: return@collectLatest
                    when (event) {
                        is AddUserItemEvent.Message -> {
                            Toast.makeText(
                                ctx,
                                getString(event.messageRes),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }

                        AddUserItemEvent.Saved -> {
                            if (isAdded) {
                                parentFragmentManager.setFragmentResult(RESULT_KEY, Bundle.EMPTY)
                            }
                            dismissAllowingStateLoss()
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        binding.recyclerAvailableItems.adapter = null
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val RESULT_KEY = "add_user_item_result"
        private const val ARG_OWNED_IDS = "owned_ids"
        const val TAG = "AddUserItemBottomSheet"

        fun newInstance(ownedIds: List<Int>): AddUserItemBottomSheet = AddUserItemBottomSheet().apply {
            arguments = Bundle().apply { putIntArray(ARG_OWNED_IDS, ownedIds.toIntArray()) }
        }
    }
}
