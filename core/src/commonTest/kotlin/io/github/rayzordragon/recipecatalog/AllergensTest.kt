package io.github.rayzordragon.recipecatalog

import kotlin.test.Test
import kotlin.test.assertEquals

class AllergensTest {

    private fun recipeWith(vararg ingredients: Ingredient, labels: List<String> = emptyList()) =
        Recipe("a", "A", ingredients = ingredients.toList(), dietaryLabels = labels)

    @Test
    fun containedAllergens_severalIngredients_listsEachOnceInOrder() {
        val recipe = recipeWith(
            Ingredient("custard", allergens = listOf("eggs", "milk")),
            Ingredient("butter", allergens = listOf("milk")),
            Ingredient("sugar"),
        )

        val contained = recipe.containedAllergens()

        assertEquals(listOf("milk", "eggs"), contained)
    }

    @Test
    fun containedAllergens_linkedRecipeHasSome_includesThem() {
        val recipe = recipeWith(
            Ingredient("pie crust", recipeId = "crust", linkedAllergens = listOf("milk", "wheat")),
            Ingredient("eggs", allergens = listOf("eggs")),
        )

        val contained = recipe.containedAllergens()

        assertEquals(listOf("milk", "eggs", "wheat"), contained)
    }

    @Test
    fun containedAllergens_codeAddedLater_keepsItLast() {
        val recipe = recipeWith(Ingredient("celery salt", allergens = listOf("celery", "sesame")))

        val contained = recipe.containedAllergens()

        assertEquals(listOf("sesame", "celery"), contained)
    }

    @Test
    fun labelConflicts_veganWithMilkAndEggs_namesBoth() {
        val recipe = recipeWith(Ingredient("custard", allergens = listOf("eggs", "milk", "wheat")), labels = listOf("vegan"))

        val conflicts = recipe.labelConflicts()

        assertEquals(listOf(LabelConflict(DietaryLabel.VEGAN, listOf(Allergen.MILK, Allergen.EGGS))), conflicts)
    }

    @Test
    fun labelConflicts_onlyTheLinkedRecipeContradictsIt_isFound() {
        val recipe = recipeWith(Ingredient("pie crust", recipeId = "crust", linkedAllergens = listOf("milk")), labels = listOf("dairy-free"))

        val conflicts = recipe.labelConflicts()

        assertEquals(listOf(LabelConflict(DietaryLabel.DAIRY_FREE, listOf(Allergen.MILK))), conflicts)
    }

    @Test
    fun labelConflicts_everyAllergenAndLabel_pairsEachLabelWithWhatItExcludes() {
        val recipe = recipeWith(
            Ingredient("everything", allergens = Allergen.entries.map { it.code }),
            labels = DietaryLabel.entries.map { it.code },
        )

        val conflicts = recipe.labelConflicts().associate { it.label.code to it.allergens.map(Allergen::code) }

        assertEquals(
            mapOf(
                "vegan" to listOf("milk", "eggs", "fish", "shellfish"),
                "vegetarian" to listOf("fish", "shellfish"),
                "gluten-free" to listOf("wheat"),
                "dairy-free" to listOf("milk"),
                "nut-free" to listOf("tree-nuts", "peanuts"),
            ),
            conflicts,
        )
    }

    @Test
    fun labelConflicts_labelsThatHold_findsNone() {
        val recipe = recipeWith(Ingredient("tofu", allergens = listOf("soy")), labels = listOf("vegan", "nut-free", "added-later"))

        val conflicts = recipe.labelConflicts()

        assertEquals(emptyList(), conflicts)
    }

    @Test
    fun normalized_repeatedAllergensAndLabels_keepsEachOnceInOrder() {
        val recipe = recipeWith(Ingredient("custard", allergens = listOf("eggs", "milk", "eggs")), labels = listOf("nut-free", "vegan", "vegan"))

        val normalized = recipe.normalized()

        assertEquals(listOf("milk", "eggs"), normalized.ingredients.single().allergens)
        assertEquals(listOf("vegan", "nut-free"), normalized.dietaryLabels)
    }
}
