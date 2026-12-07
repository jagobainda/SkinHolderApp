package dev.jagoba.skinholder.views

import android.content.Context
import dev.jagoba.skinholder.R
import java.math.BigDecimal

internal fun Context.priceText(price: BigDecimal?): String =
    if (price == null) getString(R.string.price_missing) else getString(R.string.price_eur, price)
