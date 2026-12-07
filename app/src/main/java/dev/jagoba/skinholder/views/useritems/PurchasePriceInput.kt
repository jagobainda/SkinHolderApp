package dev.jagoba.skinholder.views.useritems

import android.text.InputType
import android.widget.EditText

internal fun EditText.usePurchasePriceKeyboard() {
    val keyboard =
        InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
    setRawInputType(keyboard)
}
