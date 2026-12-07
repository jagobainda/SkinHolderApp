package dev.jagoba.skinholder.views.useritems.add

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import dev.jagoba.skinholder.R
import dev.jagoba.skinholder.databinding.ItemAvailableItemBinding
import dev.jagoba.skinholder.models.items.Item

class AvailableItemAdapter(private val onSelect: (Item) -> Unit) :
    RecyclerView.Adapter<AvailableItemAdapter.ViewHolder>() {

    private var selectedItemId: Int? = null
    private var items: List<Item> = emptyList()

    init {
        setHasStableIds(true)
        stateRestorationPolicy = StateRestorationPolicy.PREVENT_WHEN_EMPTY
    }

    override fun getItemCount(): Int = items.size

    override fun getItemId(position: Int): Long = items[position].itemId.toLong()

    fun submitItems(items: List<Item>) {
        if (this.items === items) return
        val previousSize = this.items.size
        this.items = items
        if (previousSize > 0) notifyItemRangeRemoved(0, previousSize)
        if (items.isNotEmpty()) notifyItemRangeInserted(0, items.size)
    }

    fun select(itemId: Int?, recyclerView: RecyclerView) {
        val previous = selectedItemId
        if (previous == itemId) return
        selectedItemId = itemId
        updateAttachedSelection(recyclerView, previous)
        updateAttachedSelection(recyclerView, itemId)
    }

    private fun updateAttachedSelection(recyclerView: RecyclerView, id: Int?) {
        if (id == null) return
        val holder = recyclerView.findViewHolderForItemId(id.toLong()) as? ViewHolder
        holder?.updateSelection(id.toLong())
    }

    override fun onViewAttachedToWindow(holder: ViewHolder) {
        super.onViewAttachedToWindow(holder)
        holder.updateSelection(holder.itemId)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemAvailableItemBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false,
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    inner class ViewHolder(private val binding: ItemAvailableItemBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: Item) {
            binding.textItemNombre.text = item.marketHashName
            updateSelection(item.itemId.toLong())
            binding.rowRoot.setOnClickListener { onSelect(item) }
        }

        fun updateSelection(id: Long) {
            val ctx = itemView.context
            val isSelected = id == selectedItemId?.toLong()
            binding.rowRoot.isSelected = isSelected
            if (isSelected) {
                binding.rowRoot.setBackgroundColor(
                    ContextCompat.getColor(ctx, R.color.surface_container_highest),
                )
                binding.textItemNombre.setTextColor(
                    ContextCompat.getColor(ctx, R.color.primary),
                )
            } else {
                binding.rowRoot.setBackgroundColor(Color.TRANSPARENT)
                binding.textItemNombre.setTextColor(
                    ContextCompat.getColor(ctx, R.color.on_surface),
                )
            }
        }
    }
}
