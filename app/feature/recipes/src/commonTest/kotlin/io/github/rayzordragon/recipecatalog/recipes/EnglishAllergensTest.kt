package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.Allergen
import io.github.rayzordragon.recipecatalog.Allergen.EGGS
import io.github.rayzordragon.recipecatalog.Allergen.FISH
import io.github.rayzordragon.recipecatalog.Allergen.MILK
import io.github.rayzordragon.recipecatalog.Allergen.PEANUTS
import io.github.rayzordragon.recipecatalog.Allergen.SESAME
import io.github.rayzordragon.recipecatalog.Allergen.SHELLFISH
import io.github.rayzordragon.recipecatalog.Allergen.SOY
import io.github.rayzordragon.recipecatalog.Allergen.TREE_NUTS
import io.github.rayzordragon.recipecatalog.Allergen.WHEAT
import kotlin.test.Test
import kotlin.test.assertEquals

class EnglishAllergensTest {

    private fun assertSuggested(vararg expected: Pair<String, List<Allergen>>) {
        val suggested = expected.map { (name, _) -> name to suggestAllergens(name) }

        assertEquals(expected.toList(), suggested)
    }

    @Test
    fun suggestAllergens_commonIngredients_namesTheirAllergen() = assertSuggested(
        "butter" to listOf(MILK),
        "Unsalted Butter, softened" to listOf(MILK),
        "large eggs" to listOf(EGGS),
        "anchovies" to listOf(FISH),
        "shrimp" to listOf(SHELLFISH),
        "chopped walnuts" to listOf(TREE_NUTS),
        "peanuts" to listOf(PEANUTS),
        "all-purpose flour" to listOf(WHEAT),
        "tofu" to listOf(SOY),
        "tahini" to listOf(SESAME),
    )

    @Test
    fun suggestAllergens_severalAllergens_namesEachInTheListsOrder() = assertSuggested(
        "egg noodles" to listOf(EGGS, WHEAT),
        "soy sauce" to listOf(WHEAT, SOY),
        "macaroni and cheese" to listOf(MILK, WHEAT),
        "half-and-half" to listOf(MILK),
    )

    @Test
    fun suggestAllergens_madeOfSomethingElse_namesOnlyWhatItsMadeOf() = assertSuggested(
        "peanut butter" to listOf(PEANUTS),
        "almond milk" to listOf(TREE_NUTS),
        "soy milk" to listOf(SOY),
        "almond flour" to listOf(TREE_NUTS),
        "oat milk" to emptyList(),
        "coconut cream cheese" to emptyList(),
        "cocoa butter" to emptyList(),
        "rice noodles" to emptyList(),
    )

    @Test
    fun suggestAllergens_onlySoundsLikeOne_suggestsNothing() = assertSuggested(
        "butternut squash" to emptyList(),
        "butter beans" to emptyList(),
        "eggplant" to emptyList(),
        "nutmeg" to emptyList(),
        "buckwheat" to emptyList(),
        "oyster mushrooms" to emptyList(),
        "cream of tartar" to emptyList(),
        "coconut" to emptyList(),
        "salt" to emptyList(),
        "" to emptyList(),
    )

    @Test
    fun suggestAllergens_saysItsFreeOfOne_leavesThatOut() = assertSuggested(
        "gluten-free flour" to emptyList(),
        "vegan mayonnaise" to emptyList(),
        "dairy-free butter" to emptyList(),
        "egg-free pasta" to listOf(WHEAT),
    )
}
