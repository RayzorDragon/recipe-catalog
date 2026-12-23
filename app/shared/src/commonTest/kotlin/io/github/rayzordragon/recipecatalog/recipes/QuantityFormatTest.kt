package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.platform.FakeNumberFormat
import kotlin.test.Test
import kotlin.test.assertEquals

class QuantityFormatTest {

    @Test
    fun displayQuantity_wholeAndThreeQuarters_showsMixedFraction() {
        val shown = displayQuantity(1.75)

        assertEquals("1 ¾", shown.text(FakeNumberFormat()))
    }

    @Test
    fun displayQuantity_belowOne_showsTheFractionAlone() {
        val texts = listOf(0.5, 0.25, 0.125)

        val shown = texts.map { displayQuantity(it).text(FakeNumberFormat()) }

        assertEquals(listOf("½", "¼", "⅛"), shown)
    }

    @Test
    fun displayQuantity_closeToAThird_roundsToTheFraction() {
        val texts = listOf(0.33, 0.333, 1.6667)

        val shown = texts.map { displayQuantity(it).text(FakeNumberFormat()) }

        assertEquals(listOf("⅓", "⅓", "1 ⅔"), shown)
    }

    @Test
    fun displayQuantity_wholeNumber_showsNoFraction() {
        val texts = listOf(2.0, 1.999, 400.0)

        val shown = texts.map { displayQuantity(it).text(FakeNumberFormat()) }

        assertEquals(listOf("2", "2", "400"), shown)
    }

    @Test
    fun displayQuantity_noFractionFits_showsADecimal() {
        val texts = listOf(0.3, 1.15, 2.05)

        val shown = texts.map { displayQuantity(it) }

        assertEquals(texts.map { DisplayQuantity.Decimal(it) }, shown)
    }

    @Test
    fun displayQuantity_metricUnit_showsAPlainNumber() {
        val amounts = listOf(1.25 to "kg", 0.5 to "l", 250.0 to "g")

        val shown = amounts.map { (quantity, unit) -> displayQuantity(quantity, unit).text(FakeNumberFormat()) }

        assertEquals(listOf("1.25", "0.5", "250"), shown)
    }

    @Test
    fun text_phoneThatWritesAComma_usesItInDecimalsOnly() {
        val amounts = listOf(1.25 to "kg", 0.3 to null, 1.75 to "cup", 0.5 to null, 1500.0 to "g")

        val shown = amounts.map { (quantity, unit) -> displayQuantity(quantity, unit).text(FakeNumberFormat(',')) }

        assertEquals(listOf("1,25", "0,3", "1 ¾", "½", "1500"), shown)
    }

    @Test
    fun pluralCount_moreThanOne_isPlural() {
        val quantities = listOf(1.75, 1.15, 2.0, 2.5, 5.0)

        val counts = quantities.map { pluralCount(it) }

        assertEquals(listOf(2, 2, 2, 2, 5), counts)
    }

    @Test
    fun pluralCount_oneOrLess_isSingular() {
        val quantities = listOf(1.0, 0.5, 0.3, 1.001)

        val counts = quantities.map { pluralCount(it) }

        assertEquals(listOf(1, 1, 1, 1), counts)
    }

    @Test
    fun pluralCount_metricUnit_countsTheDecimalShown() {
        val quantities = listOf(0.25, 1.0, 1.25, 250.0)

        val counts = quantities.map { pluralCount(it, "kg") }

        assertEquals(listOf(1, 1, 2, 250), counts)
    }
}
