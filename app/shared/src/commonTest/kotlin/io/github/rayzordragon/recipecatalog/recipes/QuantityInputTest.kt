package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.platform.FakeNumberFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QuantityInputTest {

    @Test
    fun parseQuantity_mixedNumberWithSlash_returnsItsValue() {
        val quantity = parseQuantity("1 1/2")

        assertEquals(1.5, quantity)
    }

    @Test
    fun parseQuantity_decimal_returnsItsValue() {
        val quantity = parseQuantity("1.5")

        assertEquals(1.5, quantity)
    }

    @Test
    fun parseQuantity_fractionCharacter_returnsItsValue() {
        val quantity = parseQuantity("½")

        assertEquals(0.5, quantity)
    }

    @Test
    fun parseQuantity_otherWaysOfWritingAnAmount_returnsTheirValues() {
        val typed = listOf("2", " 3 ", "1,5", ".5", "1½", "1 ¾", "3/4", "1⁄2", "2 1/3")

        val quantities = typed.map(::parseQuantity)

        assertEquals(listOf(2.0, 3.0, 1.5, 0.5, 1.5, 1.75, 0.75, 0.5, 2 + 1.0 / 3), quantities)
    }

    @Test
    fun parseQuantity_notAnAmount_returnsNull() {
        val typed = listOf("", "  ", "a few", "0", "0/4", "1/0", "1 1", "1.5.2", "-1", "½ ½")

        val quantities = typed.map(::parseQuantity)

        assertEquals(List(typed.size) { null }, quantities)
    }

    @Test
    fun parseQuantity_shownQuantity_readsBackTheSameValue() {
        val shown = displayQuantity(1.75).text(FakeNumberFormat())

        val quantity = parseQuantity(shown)

        assertEquals(1.75, quantity)
    }

    @Test
    fun parseQuantity_veryLongNumber_doesNotOverflow() {
        val quantity = parseQuantity("12345678901 1/2")

        assertEquals(12345678901.5, quantity)
    }

    @Test
    fun parseQuantity_wordsAroundANumber_returnsNull() {
        val quantity = parseQuantity("about 2")

        assertNull(quantity)
    }

    @Test
    fun parseQuantity_shownWithAComma_readsBackTheSameValue() {
        val shown = displayQuantity(1.25, "kg").text(FakeNumberFormat(','))

        val quantity = parseQuantity(shown)

        assertEquals(1.25, quantity)
    }
}
