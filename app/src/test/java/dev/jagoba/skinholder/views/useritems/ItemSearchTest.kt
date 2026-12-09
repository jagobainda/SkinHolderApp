package dev.jagoba.skinholder.views.useritems

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemSearchTest {

    private val skeletonKnife = "★ Skeleton Knife | Tiger Tooth (Factory New)"
    private val statTrakRedline = "StatTrak™ AK-47 | Redline (Field-Tested)"
    private val redline = "AK-47 | Redline (Field-Tested)"
    private val hyperBeast = "M4A1-S | Hyper Beast (Minimal Wear)"

    private fun matches(query: String, name: String) = ItemSearch(query).matches(name)

    @Test
    fun matchesEveryWordInAnyOrderIgnoringSymbolsAndCase() {
        assertTrue(matches("skeleton tiger factory", skeletonKnife))
        assertTrue(matches("Tiger skeleton", skeletonKnife))
        assertTrue(matches("stattrak ak redline", statTrakRedline))
        assertTrue(matches("★ SKELETON | (factory new)", skeletonKnife))
    }

    @Test
    fun doesNotTolerateTyposOrMissingWords() {
        assertFalse(matches("sketon tiger", skeletonKnife))
        assertFalse(matches("skeleton tiger minimal", skeletonKnife))
        assertFalse(matches("stattrak redline", redline))
    }

    @Test
    fun blankOrSymbolOnlyQueriesMatchEverything() {
        listOf("", "   ", "★ | ( ) - .", "\t\n").forEach { query ->
            assertTrue(query, matches(query, skeletonKnife))
            assertTrue(query, matches(query, ""))
        }
    }

    @Test
    fun ignoresSymbolsAndSpacesInsideTheName() {
        assertTrue(matches("ak47", redline))
        assertTrue(matches("ak-47", redline))
        assertTrue(matches("ak 47", redline))
        assertTrue(matches("m4a1s", hyperBeast))
        assertTrue(matches("m4a1 s hyper", hyperBeast))
        assertTrue(matches("tigertooth", skeletonKnife))
        assertFalse(matches("ak47", hyperBeast))
    }

    @Test
    fun ignoresAccentsAndCompatibilityForms() {
        assertTrue(matches("ÉLITE", "Dual Berettas | Elite Build (Field-Tested)"))
        assertTrue(matches("elite", "Dual Berettas | Élite Build (Field-Tested)"))
        assertTrue(matches("ＡＫ－４７ redline", redline))
        assertTrue(matches("stattraktm", statTrakRedline))
    }

    @Test
    fun treatsControlFormatAndEmojiCharactersAsSeparators() {
        assertTrue(matches("\u0000skeleton\u200Btiger\u202E", skeletonKnife))
        assertTrue(matches("🔥tiger🔥", skeletonKnife))
        assertFalse(matches("\u0000sketon\u0000", skeletonKnife))
    }

    @Test
    fun treatsLoneSurrogatesAsSeparatorsAndSupplementaryLettersAsLetters() {
        assertTrue(matches("ak\uD800redline", statTrakRedline))
        assertTrue(matches("\uDC00", skeletonKnife))
        assertTrue(matches("knife skeleton", "★ Skeleton\uDC00Knife | Tiger Tooth (Factory New)"))
        assertTrue(matches("𠀀", "Sticker | 𠀀 (Foil)"))
        assertFalse(matches("𠀀", redline))
    }

    @Test
    fun keepsTheOrderOfTheFilteredList() {
        val names = listOf(statTrakRedline, skeletonKnife, redline, hyperBeast)
        val search = ItemSearch("redline")
        assertEquals(listOf(statTrakRedline, redline), names.filter(search::matches))
    }

    @Test(timeout = 2_000)
    fun resolvesHostileRepeatedQueriesInBoundedTime() {
        val search = ItemSearch(List(5_000) { "skeleton" }.joinToString(" "))
        val names = List(20_000) { if (it % 2 == 0) skeletonKnife else redline }
        assertEquals(10_000, names.count(search::matches))
    }

    @Test(timeout = 2_000)
    fun resolvesHostileDistinctLongAndExpandingInputsInBoundedTime() {
        val names = List(20_000) { if (it % 2 == 0) skeletonKnife else redline }
        assertEquals(0, names.count(ItemSearch(List(5_000) { "w$it" }.joinToString(" "))::matches))
        assertEquals(10_000, names.count(ItemSearch("skeleton ".repeat(111_112))::matches))
        assertEquals(0, names.count(ItemSearch("ﷺ".repeat(50_000))::matches))
        assertFalse(matches("tiger", "x".repeat(1_000_000)))
    }
}
