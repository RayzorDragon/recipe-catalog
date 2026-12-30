package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.YieldParts
import kotlin.test.Test
import kotlin.test.assertEquals

class YieldInputTest {

    @Test
    fun splitYield_numberThenWords_returnsAmountAndItem() {
        val yields = listOf("1 pie", " 24  cookies ", "1,5 l", "2 loaves of bread", "1 (9-inch) pie")

        val split = yields.map(::splitYield)

        val expected = listOf(SplitYield(1.0, "pie"), SplitYield(24.0, "cookies"), SplitYield(1.5, "l"), SplitYield(2.0, "loaves of bread"), SplitYield(1.0, "(9-inch) pie"))
        assertEquals(expected, split)
    }

    @Test
    fun splitYield_notAnAmountAndAnItem_isNull() {
        val yields = listOf("", "12", "one loaf", "2-3 dozen", "2 - 3 dozen", "2 to 3 dozen", "1 1/2 loaves", "1 ½ loaves", "1 and a half loaves", "1,000 cookies", "0 pies")

        val split = yields.map(::splitYield)

        assertEquals(yields.map { null }, split)
    }

    @Test
    fun withOtherForm_typedPluralOrSingular_putsEachInItsPlace() {
        val yields = listOf(splitYield("1 pie")!! to " pies ", splitYield("24 cookies")!! to "cookie", splitYield("2 panes")!! to " ")

        val parts = yields.map { (split, other) -> split.withOtherForm(other) }

        assertEquals(listOf(YieldParts(1.0, "pie", "pies"), YieldParts(24.0, "cookie", "cookies"), YieldParts(2.0, null, "panes")), parts)
    }

    @Test
    fun suggestedOtherForm_recipeLanguage_suggestsOnlyForEnglish() {
        val pie = splitYield("1 pie")!!

        val suggested = listOf("en", "en-GB", "es", "fil").map(pie::suggestedOtherForm)

        assertEquals(listOf("pies", "pies", "", ""), suggested)
    }
}
