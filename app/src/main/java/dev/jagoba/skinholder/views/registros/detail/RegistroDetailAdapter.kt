package dev.jagoba.skinholder.views.registros.detail

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import dev.jagoba.skinholder.R
import dev.jagoba.skinholder.databinding.ItemRegistroDetailBinding
import dev.jagoba.skinholder.models.registros.RegistroPrice
import dev.jagoba.skinholder.views.priceText

class RegistroDetailAdapter :
    ListAdapter<RegistroPrice, RegistroDetailAdapter.ViewHolder>(
        ItemDetalleDiffCallback(),
    ) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemRegistroDetailBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false,
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(private val binding: ItemRegistroDetailBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(model: RegistroPrice) {
            binding.textItemName.text = model.marketHashName
            binding.textCantidad.text = model.cantidad.toString()
            binding.textPrecioSteam.text = itemView.context.priceText(model.precioSteam)
            binding.textPrecioCsfloat.text = itemView.context.priceText(model.precioCsFloat)
            binding.textPrecioBuff.text = itemView.context.priceText(model.precioBuff)
            binding.textPurchasePrice.text = itemView.context.getString(
                R.string.registro_detail_purchase_price,
                itemView.context.priceText(model.precioMedioCompra),
            )
        }
    }

    class ItemDetalleDiffCallback : DiffUtil.ItemCallback<RegistroPrice>() {
        override fun areItemsTheSame(oldItem: RegistroPrice, newItem: RegistroPrice): Boolean =
            oldItem.itemId == newItem.itemId

        override fun areContentsTheSame(oldItem: RegistroPrice, newItem: RegistroPrice): Boolean = oldItem == newItem
    }
}
