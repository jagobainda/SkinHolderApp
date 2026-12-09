package dev.jagoba.skinholder.views.useritems

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import dev.jagoba.skinholder.R
import dev.jagoba.skinholder.databinding.ItemUserItemBinding
import dev.jagoba.skinholder.logic.POSITION_QUANTITY_RANGE

interface UserItemActions {
    fun onIncrement(userItemId: Long)
    fun onDecrement(userItemId: Long)
    fun onSave(userItemId: Long)
    fun onDelete(userItemId: Long)
    fun purchasePriceText(model: UserItemUiModel): String
    fun onPurchasePriceEdited(userItemId: Long, value: String)
}

class UserItemAdapter(private val actions: UserItemActions) :
    ListAdapter<UserItemUiModel, UserItemAdapter.ViewHolder>(UserItemDiffCallback()) {

    init {
        setHasStableIds(true)
    }

    override fun getItemId(position: Int): Long = getItem(position).userItem.userItemId

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemUserItemBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false,
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(private val binding: ItemUserItemBinding) : RecyclerView.ViewHolder(binding.root) {

        private var purchasePriceWatcher: TextWatcher? = null

        init {
            binding.editPurchasePrice.usePurchasePriceKeyboard()
            binding.textItemName.setHorizontallyScrolling(true)
            binding.textItemName.setOnClickListener { it.isSelected = !it.isSelected }
        }

        fun bind(model: UserItemUiModel) {
            binding.textItemName.text = model.userItem.marketHashName
            binding.textItemName.isSelected = false
            binding.textCantidad.text = model.editedCantidad.toString()

            val id = model.userItem.userItemId
            val editable = !model.isSaving
            binding.btnDecrement.isEnabled = editable && model.editedCantidad > POSITION_QUANTITY_RANGE.first
            binding.btnIncrement.isEnabled = editable && model.editedCantidad < POSITION_QUANTITY_RANGE.last
            binding.btnSave.isEnabled = editable
            binding.btnDelete.isEnabled = editable
            val input = binding.editPurchasePrice
            purchasePriceWatcher?.let(input::removeTextChangedListener)
            val draft = actions.purchasePriceText(model)
            if (input.text.toString() != draft) {
                input.setText(draft)
                input.setSelection(draft.length)
            }
            input.isEnabled = editable
            purchasePriceWatcher = input.doAfterTextChanged { actions.onPurchasePriceEdited(id, it.toString()) }
            binding.btnDelete.setOnClickListener { actions.onDelete(id) }

            binding.btnDecrement.setOnClickListener {
                actions.onDecrement(model.userItem.userItemId)
            }
            binding.btnIncrement.setOnClickListener {
                actions.onIncrement(model.userItem.userItemId)
            }
            binding.btnSave.setOnClickListener {
                actions.onSave(model.userItem.userItemId)
            }

            when (model.saveResult) {
                SaveResult.SUCCESS -> flashNameColor(ContextCompat.getColor(itemView.context, R.color.status_success))

                SaveResult.ERROR -> flashNameColor(ContextCompat.getColor(itemView.context, R.color.status_error))

                null -> {
                    val defaultColor = binding.textItemName.textColors.defaultColor
                    binding.textItemName.setTextColor(defaultColor)
                }
            }
        }

        private fun flashNameColor(color: Int) {
            val defaultColor = binding.textItemName.textColors.defaultColor
            binding.textItemName.setTextColor(color)
            ValueAnimator.ofObject(ArgbEvaluator(), color, defaultColor).apply {
                duration = 1200
                startDelay = 300
                addUpdateListener { animator ->
                    binding.textItemName.setTextColor(animator.animatedValue as Int)
                }
                start()
            }
        }
    }

    class UserItemDiffCallback : DiffUtil.ItemCallback<UserItemUiModel>() {
        override fun areItemsTheSame(oldItem: UserItemUiModel, newItem: UserItemUiModel): Boolean =
            oldItem.userItem.userItemId == newItem.userItem.userItemId

        override fun areContentsTheSame(oldItem: UserItemUiModel, newItem: UserItemUiModel): Boolean =
            oldItem == newItem
    }
}
