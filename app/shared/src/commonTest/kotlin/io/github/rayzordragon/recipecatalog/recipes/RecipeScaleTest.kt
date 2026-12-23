package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.platform.FakeNumberFormat
import kotlin.test.Test
import kotlin.test.assertEquals

class RecipeScaleTest {

    private fun assertQuantities(expected: List<Double>, actual: List<Double>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (e, a) -> assertEquals(e, a, 1e-9) }
    }

    @Test
    fun scaleQuantity_atOne_returnsItAsWritten() {
        val quantities = listOf(0.3, 1.15, 333.0)

        val scaled = quantities.map { scaleQuantity(it, "cup", RecipeScale.ONE) }

        assertQuantities(listOf(0.3, 1.15, 333.0), scaled)
    }

    @Test
    fun scaleQuantity_doubledAndTripled_multipliesEveryAmount() {
        val doubled = scaleQuantity(1.75, "cup", RecipeScale.DOUBLE)

        val tripled = scaleQuantity(2.0, null, RecipeScale.TRIPLE)

        assertQuantities(listOf(3.5, 6.0), listOf(doubled, tripled))
    }

    @Test
    fun scaleQuantity_oddCountHalved_keepsTheFraction() {
        val eggs = 3.0

        val scaled = scaleQuantity(eggs, null, RecipeScale.HALF)

        assertEquals(1.5, scaled, 1e-9)
    }

    @Test
    fun scaleQuantity_awkwardResult_roundsToTheNearestEighthOrThird() {
        val scaled = listOf(
            scaleQuantity(0.3, "cup", RecipeScale.DOUBLE),
            scaleQuantity(1.15, "tbsp", RecipeScale.TRIPLE),
            scaleQuantity(0.22, null, RecipeScale.TRIPLE),
        )

        val shown = scaled.map { displayQuantity(it).text(FakeNumberFormat()) }

        assertEquals(listOf("⅝", "3 ½", "⅔"), shown)
    }

    @Test
    fun scaleQuantity_gramsAndMillilitres_roundsToWholeNumbers() {
        val scaled = listOf(scaleQuantity(333.0, "g", RecipeScale.HALF), scaleQuantity(125.0, "ml", RecipeScale.TRIPLE))

        val shown = scaled.mapIndexed { i, it -> displayQuantity(it, listOf("g", "ml")[i]).text(FakeNumberFormat()) }

        assertEquals(listOf("167", "375"), shown)
    }

    @Test
    fun scaleQuantity_kilogramsAndLitres_roundsToHundredths() {
        val scaled = listOf(scaleQuantity(1.333, "kg", RecipeScale.DOUBLE), scaleQuantity(1.5, "l", RecipeScale.HALF))

        val shown = scaled.mapIndexed { i, it -> displayQuantity(it, listOf("kg", "l")[i]).text(FakeNumberFormat()) }

        assertEquals(listOf("2.67", "0.75"), shown)
    }

    @Test
    fun scaleQuantity_tinyAmountHalved_neverRoundsToZero() {
        val scaled = listOf(scaleQuantity(0.1, "tsp", RecipeScale.HALF), scaleQuantity(0.8, "g", RecipeScale.HALF))

        val shown = scaled.mapIndexed { i, it -> displayQuantity(it, listOf("tsp", "g")[i]).text(FakeNumberFormat()) }

        assertEquals(listOf("⅛", "1"), shown)
    }

    @Test
    fun scaleYield_leadingNumber_scalesIt() {
        val yields = listOf("24 cookies" to RecipeScale.DOUBLE, "1 pie" to RecipeScale.HALF, "12" to RecipeScale.TRIPLE)

        val scaled = yields.map { (label, scale) -> scaleYield(label, scale, FakeNumberFormat()) }

        assertEquals(listOf("48 cookies", "½ pie", "36"), scaled)
    }

    @Test
    fun scaleYield_noLeadingNumberWhenScaled_isNull() {
        val yields = listOf("one loaf", "2-3 dozen", "  ")

        val scaled = yields.map { scaleYield(it, RecipeScale.DOUBLE, FakeNumberFormat()) }

        assertEquals(listOf(null, null, null), scaled)
    }

    @Test
    fun scaleYield_atOne_returnsItAsWritten() {
        val yields = listOf("2-3 dozen", "1 loaf")

        val scaled = yields.map { scaleYield(it, RecipeScale.ONE, FakeNumberFormat()) }

        assertEquals(listOf("2-3 dozen", "1 loaf"), scaled)
    }

    @Test
    fun scaleYield_decimalWithEitherMark_scalesIt() {
        val yields = listOf("1,5 l", "1.5 l", "0,55 l")

        val scaled = yields.map { scaleYield(it, RecipeScale.DOUBLE, FakeNumberFormat(',')) }

        assertEquals(listOf("3 l", "3 l", "1 ⅛ l"), scaled)
    }

    @Test
    fun scaleYield_thousandsMark_isNull() {
        val yields = listOf("1,000 cookies", "1.000 galletas")

        val scaled = yields.map { scaleYield(it, RecipeScale.DOUBLE, FakeNumberFormat()) }

        assertEquals(listOf(null, null), scaled)
    }
}
