package dev.jagoba.skinholder.models.registros

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

data class RegistroPriceInput(
    @SerializedName("itemId")
    val itemId: Int,
    @SerializedName("precioSteam")
    val precioSteam: BigDecimal?,
    @SerializedName("precioCsFloat")
    val precioCsFloat: BigDecimal?,
    @SerializedName("precioBuff")
    val precioBuff: BigDecimal?,
)
