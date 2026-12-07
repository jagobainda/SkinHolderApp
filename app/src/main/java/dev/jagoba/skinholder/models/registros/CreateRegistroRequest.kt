package dev.jagoba.skinholder.models.registros

import com.google.gson.annotations.SerializedName

data class CreateRegistroRequest(
    @SerializedName("precios")
    val precios: List<RegistroPriceInput>,
)
