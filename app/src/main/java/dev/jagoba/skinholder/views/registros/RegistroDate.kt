package dev.jagoba.skinholder.views.registros

import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

internal fun parseRegistroDate(value: String): OffsetDateTime? = try {
    OffsetDateTime.parse(value)
} catch (_: DateTimeParseException) {
    null
}

private val registroDateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

internal fun formatRegistroDate(value: String): String = parseRegistroDate(value)?.format(registroDateFormat) ?: value
