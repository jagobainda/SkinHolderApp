package dev.jagoba.skinholder.models.items

import com.google.gson.annotations.SerializedName

data class Item(
    @SerializedName("itemId")
    val itemId: Int,
    @SerializedName("marketHashName")
    val marketHashName: String,
)
