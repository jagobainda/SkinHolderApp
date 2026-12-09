package dev.jagoba.skinholder.views.useritems

import java.text.Normalizer

private val combiningMarks = Regex("\\p{M}+")

private fun lettersAndDigits(value: String, separator: String): String = buildString {
    combiningMarks.replace(Normalizer.normalize(value, Normalizer.Form.NFKD), "").lowercase().codePoints().forEach {
        if (Character.isLetterOrDigit(it)) appendCodePoint(it) else append(separator)
    }
}

internal class ItemSearch(query: String) {
    private val terms = lettersAndDigits(query, " ").split(' ').filter { it.isNotEmpty() }.distinct()

    fun matches(name: String): Boolean {
        if (terms.isEmpty()) return true
        val compactName = lettersAndDigits(name, "")
        return terms.all { it in compactName }
    }
}
