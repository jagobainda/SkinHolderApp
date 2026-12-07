package dev.jagoba.skinholder.models.registros

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

data class Registro(
    @SerializedName("registroId")
    val registroId: Long,
    @SerializedName("fechaHora")
    val fechaHora: String,
    @SerializedName("totalSteam")
    val totalSteam: BigDecimal?,
    @SerializedName("totalCsFloat")
    val totalCsFloat: BigDecimal?,
    @SerializedName("totalBuff")
    val totalBuff: BigDecimal?,
)
