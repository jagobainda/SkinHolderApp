package dev.jagoba.skinholder.models.items

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

data class UserItem(
    @SerializedName("userItemId")
    val userItemId: Long,
    @SerializedName("itemId")
    val itemId: Int,
    @SerializedName("marketHashName")
    val marketHashName: String,
    @SerializedName("cantidad")
    val cantidad: Int,
    @SerializedName("precioMedioCompra")
    val precioMedioCompra: BigDecimal?,
)
