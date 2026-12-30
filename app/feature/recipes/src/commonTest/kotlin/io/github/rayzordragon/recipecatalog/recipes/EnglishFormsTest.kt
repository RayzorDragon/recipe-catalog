package io.github.rayzordragon.recipecatalog.recipes

import kotlin.test.Test
import kotlin.test.assertEquals

class EnglishFormsTest {

    private val pairs = listOf(
        "pie" to "pies",
        "cookie" to "cookies",
        "loaf" to "loaves",
        "loaf of bread" to "loaves of bread",
        "batch" to "batches",
        "quiche" to "quiches",
        "glass" to "glasses",
        "pastry" to "pastries",
        "tray" to "trays",
        "9-inch cake" to "9-inch cakes",
        "dozen" to "dozen",
        "kg" to "kg",
    )

    @Test
    fun englishPlural_commonYields_followsTheRules() {
        val singulars = pairs.map { it.first }

        val plurals = singulars.map(::englishPlural)

        assertEquals(pairs.map { it.second }, plurals)
    }

    @Test
    fun englishSingular_commonYields_followsTheRules() {
        val plurals = pairs.map { it.second }

        val singulars = plurals.map(::englishSingular)

        assertEquals(pairs.map { it.first }, singulars)
    }

    @Test
    fun englishForms_nothingToGoBy_suggestNothing() {
        val suggested = listOf(englishPlural("pie (deep)"), englishSingular("people"), englishSingular("glass"))

        assertEquals(listOf("", "", ""), suggested)
    }
}
