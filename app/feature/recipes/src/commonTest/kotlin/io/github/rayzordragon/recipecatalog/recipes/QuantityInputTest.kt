package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.displayQuantity
import io.github.rayzordragon.recipecatalog.testing.FakeNumberFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QuantityInputTest {

    @Test
    fun parseQuantity_mixedNumberWithSlash_returnsItsValue() {
        val quantity = parseQuantity("1 1/2", thousandsMark = ',')

        assertEquals(1.5, quantity)
    }

    @Test
    fun parseQuantity_decimal_returnsItsValue() {
        val quantity = parseQuantity("1.5", thousandsMark = ',')

        assertEquals(1.5, quantity)
    }

    @Test
    fun parseQuantity_fractionCharacter_returnsItsValue() {
        val quantity = parseQuantity("½", thousandsMark = ',')

        assertEquals(0.5, quantity)
    }

    @Test
    fun parseQuantity_otherWaysOfWritingAnAmount_returnsTheirValues() {
        val typed = listOf("2", " 3 ", "1,5", ".5", "1½", "1 ¾", "3/4", "1⁄2", "2 1/3")

        val quantities = typed.map { parseQuantity(it, thousandsMark = ',') }

        assertEquals(listOf(2.0, 3.0, 1.5, 0.5, 1.5, 1.75, 0.75, 0.5, 2 + 1.0 / 3), quantities)
    }

    @Test
    fun parseQuantity_notAnAmount_returnsNull() {
        val typed = listOf("", "  ", "a few", "0", "0/4", "1/0", "1 1", "1.5.2", "-1", "½ ½")

        val quantities = typed.map { parseQuantity(it, thousandsMark = ',') }

        assertEquals(List(typed.size) { null }, quantities)
    }

    @Test
    fun parseQuantity_shownQuantity_readsBackTheSameValue() {
        val shown = displayQuantity(1.75).text(FakeNumberFormat())

        val quantity = parseQuantity(shown, thousandsMark = ',')

        assertEquals(1.75, quantity)
    }

    @Test
    fun parseQuantity_veryLongNumber_doesNotOverflow() {
        val quantity = parseQuantity("12345678901 1/2", thousandsMark = ',')

        assertEquals(12345678901.5, quantity)
    }

    @Test
    fun parseQuantity_wordsAroundANumber_returnsNull() {
        val quantity = parseQuantity("about 2", thousandsMark = ',')

        assertNull(quantity)
    }

    @Test
    fun parseQuantity_shownWithAComma_readsBackTheSameValue() {
        val shown = displayQuantity(1.25, "kg").text(FakeNumberFormat(','))

        val quantity = parseQuantity(shown, thousandsMark = '.')

        assertEquals(1.25, quantity)
    }

    @Test
    fun parseQuantity_thousandsWithTheirMark_returnsThousands() {
        val withCommas = listOf("1,000", "12,500", "1,234,567", "1,000.5")
        val withPoints = listOf("1.000", "12.500", "1.234.567", "1.000,5")

        val quantities = withCommas.map { parseQuantity(it, ',') } to withPoints.map { parseQuantity(it, '.') }

        val expected = listOf(1000.0, 12500.0, 1234567.0, 1000.5)
        assertEquals(expected to expected, quantities)
    }

    @Test
    fun parseQuantity_oneOrTwoDigitsAfterEitherMark_returnsADecimal() {
        val typed = listOf("1,5", "1.5", "1,25", "1.25")

        val quantities = listOf(',', '.').map { mark -> typed.map { parseQuantity(it, mark) } }

        assertEquals(List(2) { listOf(1.5, 1.5, 1.25, 1.25) }, quantities)
    }

    @Test
    fun parseQuantity_threeDigitsAfterTheDecimalMark_returnsADecimal() {
        val quantities = listOf(parseQuantity("1.125", ','), parseQuantity("1,125", '.'))

        assertEquals(listOf<Double?>(1.125, 1.125), quantities)
    }

    @Test
    fun parseQuantity_thousandsMarkAfterZero_returnsADecimal() {
        val quantities = listOf(parseQuantity("0,125", ','), parseQuantity(",125", ','), parseQuantity("0.125", '.'))

        assertEquals(listOf<Double?>(0.125, 0.125, 0.125), quantities)
    }

    @Test
    fun parseQuantity_groupedWrongly_returnsNull() {
        val typed = listOf("1,00,0", "1,0000", "1000,000", "1,000,00", "1,,000", "1,000,", "1.000,5", "0,000", "1,00.5")

        val quantities = typed.map { parseQuantity(it, thousandsMark = ',') }

        assertEquals(List(typed.size) { null }, quantities)
    }

    @Test
    fun parseQuantity_phoneWithAnotherThousandsMark_readsBothMarksAsDecimal() {
        val quantities = listOf('\u2019', '\u00A0', null).flatMap { mark -> listOf(parseQuantity("1,125", mark), parseQuantity("1.125", mark)) }

        assertEquals(List<Double?>(6) { 1.125 }, quantities)
    }
}
