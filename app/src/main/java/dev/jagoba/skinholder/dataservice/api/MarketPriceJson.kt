package dev.jagoba.skinholder.dataservice.api

import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.Reader
import java.math.BigDecimal

internal fun priceJsonReader(reader: Reader): JsonReader = JsonReader(reader).apply {
    strictness = Strictness.STRICT
}

internal inline fun JsonReader.readObject(field: (String) -> Unit) {
    if (peek() != JsonToken.BEGIN_OBJECT) {
        skipValue()
        return
    }

    beginObject()
    while (hasNext()) field(nextName())
    endObject()
}

internal fun JsonReader.readPositiveNumber(): BigDecimal? {
    if (peek() != JsonToken.NUMBER) {
        skipValue()
        return null
    }

    return nextString().toBigDecimalOrNull()?.takeIf { it.signum() > 0 && it.toDouble().isFinite() }
}
