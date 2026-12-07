package dev.jagoba.skinholder.models.items

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

data class CreateUserItemRequest(
    @SerializedName("itemId")
    val itemId: Int,
    @SerializedName("cantidad")
    val cantidad: Int,
    @SerializedName("precioMedioCompra")
    val precioMedioCompra: BigDecimal?,
)
