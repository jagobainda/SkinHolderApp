package dev.jagoba.skinholder.models.registros

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

data class RegistroPrice(
    @SerializedName("itemId")
    val itemId: Int,
    @SerializedName("marketHashName")
    val marketHashName: String,
    @SerializedName("cantidad")
    val cantidad: Int,
    @SerializedName("precioMedioCompra")
    val precioMedioCompra: BigDecimal?,
    @SerializedName("precioSteam")
    val precioSteam: BigDecimal?,
    @SerializedName("precioCsFloat")
    val precioCsFloat: BigDecimal?,
    @SerializedName("precioBuff")
    val precioBuff: BigDecimal?,
)
