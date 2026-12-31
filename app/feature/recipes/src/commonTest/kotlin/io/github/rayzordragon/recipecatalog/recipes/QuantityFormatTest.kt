package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.displayQuantity
import io.github.rayzordragon.recipecatalog.testing.FakeNumberFormat
import kotlin.test.Test
import kotlin.test.assertEquals

class QuantityFormatTest {

    @Test
    fun text_phoneThatWritesAComma_usesItInDecimalsOnly() {
        val amounts = listOf(1.25 to "kg", 0.3 to null, 1.75 to "cup", 0.5 to null, 1500.0 to "g")

        val shown = amounts.map { (quantity, unit) -> displayQuantity(quantity, unit).text(FakeNumberFormat(',')) }

        assertEquals(listOf("1,25", "0,3", "1 ¾", "½", "1500"), shown)
    }
}
