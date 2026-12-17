package io.github.rayzordragon.recipecatalog.recipes

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QuantityFormatTest {

    @Test
    fun displayQuantity_wholeAndThreeQuarters_showsMixedFraction() {
        val shown = displayQuantity(1.75)

        assertEquals("1 ¾", shown.text())
    }

    @Test
    fun displayQuantity_belowOne_showsTheFractionAlone() {
        val texts = listOf(0.5, 0.25, 0.125)

        val shown = texts.map { displayQuantity(it).text() }

        assertEquals(listOf("½", "¼", "⅛"), shown)
    }

    @Test
    fun displayQuantity_closeToAThird_roundsToTheFraction() {
        val texts = listOf(0.33, 0.333, 1.6667)

        val shown = texts.map { displayQuantity(it).text() }

        assertEquals(listOf("⅓", "⅓", "1 ⅔"), shown)
    }

    @Test
    fun displayQuantity_wholeNumber_showsNoFraction() {
        val texts = listOf(2.0, 1.999, 400.0)

        val shown = texts.map { displayQuantity(it).text() }

        assertEquals(listOf("2", "2", "400"), shown)
    }

    @Test
    fun displayQuantity_noFractionFits_showsADecimal() {
        val texts = listOf(0.3, 1.15, 2.05)

        val shown = texts.map { displayQuantity(it) }

        assertEquals(listOf("0.3", "1.15", "2.05").map { DisplayQuantity.Decimal(it) }, shown)
    }

    @Test
    fun displayQuantity_metricUnit_showsAPlainNumber() {
        val amounts = listOf(1.25 to "kg", 0.5 to "l", 250.0 to "g")

        val shown = amounts.map { (quantity, unit) -> displayQuantity(quantity, unit).text() }

        assertEquals(listOf("1.25", "0.5", "250"), shown)
    }

    @Test
    fun takesPluralUnit_moreThanOne_isTrue() {
        val quantities = listOf(1.75, 2.0, 1.15)

        val plural = quantities.map { takesPluralUnit(it) }

        assertTrue(plural.all { it })
    }

    @Test
    fun takesPluralUnit_oneOrLess_isFalse() {
        val quantities = listOf(1.0, 0.5, 0.3, 1.001)

        val plural = quantities.map { takesPluralUnit(it) }

        assertFalse(plural.any { it })
    }
}
