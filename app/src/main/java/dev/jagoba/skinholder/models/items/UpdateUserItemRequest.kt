package dev.jagoba.skinholder.models.items

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

data class UpdateUserItemRequest(
    @SerializedName("cantidad")
    val cantidad: Int,
    @SerializedName("precioMedioCompra")
    val precioMedioCompra: BigDecimal?,
)
