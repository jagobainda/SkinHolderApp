package dev.jagoba.skinholder.views.registros

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import dev.jagoba.skinholder.databinding.ItemRegistroBinding
import dev.jagoba.skinholder.models.registros.Registro
import dev.jagoba.skinholder.views.priceText

interface RegistroActions {
    fun onViewDetail(registroId: Long)
    fun onDelete(registroId: Long)
}

class RegistrosAdapter(private val actions: RegistroActions) :
    PagingDataAdapter<Registro, RegistrosAdapter.ViewHolder>(RegistroDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemRegistroBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false,
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        getItem(position)?.let { holder.bind(it) }
    }

    inner class ViewHolder(private val binding: ItemRegistroBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(registro: Registro) {
            binding.textFecha.text = formatRegistroDate(registro.fechaHora)
            binding.textTotalSteam.text = itemView.context.priceText(registro.totalSteam)
            binding.textTotalCsfloat.text = itemView.context.priceText(registro.totalCsFloat)
            binding.textTotalBuff.text = itemView.context.priceText(registro.totalBuff)

            binding.btnViewDetail.setOnClickListener {
                actions.onViewDetail(registro.registroId)
            }
            binding.btnDelete.setOnClickListener {
                actions.onDelete(registro.registroId)
            }
        }
    }

    class RegistroDiffCallback : DiffUtil.ItemCallback<Registro>() {
        override fun areItemsTheSame(oldItem: Registro, newItem: Registro): Boolean =
            oldItem.registroId == newItem.registroId

        override fun areContentsTheSame(oldItem: Registro, newItem: Registro): Boolean = oldItem == newItem
    }
}
