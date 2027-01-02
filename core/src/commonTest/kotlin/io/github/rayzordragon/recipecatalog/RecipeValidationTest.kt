package io.github.rayzordragon.recipecatalog

import kotlin.test.Test
import kotlin.test.assertEquals

class RecipeValidationTest {

    private fun recipeWith(vararg ingredients: Ingredient) = Recipe("a", "A", "", ingredients.toList(), steps = listOf("Mix."), servings = 4)

    @Test
    fun validate_validIngredients_returnsNoErrors() {
        val recipe = recipeWith(
            Ingredient("flour", quantity = 1.75, unit = "cup"),
            Ingredient("acorn squash", quantity = 2.0),
            Ingredient("salt", note = "to taste"),
        )

        val errors = recipe.validate()

        assertEquals(emptyList(), errors)
    }

    private val valid = Recipe("a", "A", "", listOf(Ingredient("flour")), steps = listOf("Mix."), servings = 4)

    @Test
    fun validate_wellFormedLanguageTags_returnsNoErrors() {
        val tags = listOf("en", "fr", "fil", "pt-BR", "zh-Hant", "zh-Hant-TW", "es-419")

        val errors = tags.flatMap { valid.copy(language = it).validate() }

        assertEquals(emptyList(), errors)
    }

    @Test
    fun validate_malformedLanguage_namesTheLanguageField() {
        val tags = listOf("", "english", "EN", "en_US", "en-us", "e", "en-")

        val errors = tags.map { valid.copy(language = it).validate().map(FieldError::field) }

        assertEquals(List(tags.size) { listOf("language") }, errors)
    }

    @Test
    fun validate_sourceWithOnlyAName_returnsNoErrors() {
        val recipe = valid.copy(source = RecipeSource(name = "Grandma's card box"))

        val errors = recipe.validate()

        assertEquals(emptyList(), errors)
    }

    @Test
    fun validate_emptySource_namesTheSourceField() {
        val recipe = valid.copy(source = RecipeSource(name = " ", author = null, url = ""))

        val errors = recipe.validate()

        assertEquals(listOf("source", "source.url"), errors.map { it.field })
    }

    @Test
    fun validate_sourceUrlNotAWebAddress_namesTheUrlField() {
        val urls = listOf("example.com", "ftp://example.com", "javascript:alert(1)", "https://", "https://exa mple.com")

        val errors = urls.map { valid.copy(source = RecipeSource(name = "Site", url = it)).validate().map(FieldError::field) }

        assertEquals(List(urls.size) { listOf("source.url") }, errors)
    }

    @Test
    fun validate_servingsZeroOrNegative_namesTheServingsField() {
        val servings = listOf(0, -1, Int.MIN_VALUE)

        val errors = servings.map { valid.copy(servings = it).validate().map(FieldError::field) }

        assertEquals(List(servings.size) { listOf("servings") }, errors)
    }

    @Test
    fun validate_noServings_namesTheServingsField() {
        val recipe = valid.copy(servings = null)

        val errors = recipe.validate()

        assertEquals(listOf(FieldError("servings", FieldErrorCode.SERVINGS_REQUIRED, "Servings is required.")), errors)
    }

    @Test
    fun validate_oneServingWithYield_returnsNoErrors() {
        val recipe = valid.copy(servings = 1, yieldLabel = "1 loaf")

        val errors = recipe.validate()

        assertEquals(emptyList(), errors)
    }

    @Test
    fun validate_blankYield_namesTheYieldField() {
        val recipe = valid.copy(yieldLabel = "  ")

        val errors = recipe.validate()

        assertEquals(listOf("yield"), errors.map { it.field })
    }

    @Test
    fun validate_noSteps_namesTheStepsField() {
        val recipe = valid.copy(steps = emptyList())

        val errors = recipe.validate()

        assertEquals(listOf(FieldError("steps", FieldErrorCode.STEP_REQUIRED, "At least one step is required.")), errors)
    }

    @Test
    fun validate_emptyOrWhitespaceStep_namesThatStep() {
        val recipe = valid.copy(steps = listOf("Mix.", "", "Bake.", " \t\n "))

        val errors = recipe.validate()

        assertEquals(listOf("steps[1]", "steps[3]"), errors.map { it.field })
        assertEquals("A step can't be empty.", errors.first().message)
    }

    @Test
    fun validate_unitNotOnTheList_namesTheUnitField() {
        val recipe = recipeWith(Ingredient("flour", 1.0, "cup"), Ingredient("milk", 2.0, "cups"))

        val errors = recipe.validate()

        assertEquals(listOf("ingredients[1].unit"), errors.map { it.field })
        assertEquals(
            "Unknown unit \"cups\". Use one of: g, kg, ml, l, tsp, tbsp, cup, oz, lb, pinch.",
            errors.single().message,
        )
    }

    @Test
    fun validate_blankName_namesTheNameField() {
        val recipe = recipeWith(Ingredient("  ", 1.0, "cup"))

        val errors = recipe.validate()

        assertEquals(listOf("ingredients[0].name"), errors.map { it.field })
    }

    @Test
    fun validate_quantityZeroNegativeOrNotFinite_namesTheQuantityField() {
        val recipe = recipeWith(
            Ingredient("a", 0.0),
            Ingredient("b", -1.0),
            Ingredient("c", Double.NaN),
            Ingredient("d", Double.POSITIVE_INFINITY),
        )

        val errors = recipe.validate()

        assertEquals((0..3).map { "ingredients[$it].quantity" }, errors.map { it.field })
    }

    @Test
    fun validate_ingredientLinkedToARecipe_returnsNoErrors() {
        val recipe = recipeWith(Ingredient("pie crust", quantity = 1.0, recipeId = "pie-crust"))

        val errors = recipe.validate()

        assertEquals(emptyList(), errors)
    }

    @Test
    fun validate_blankLinkedRecipeId_namesTheRecipeIdField() {
        val recipe = recipeWith(Ingredient("pie crust", recipeId = " "))

        val errors = recipe.validate()

        assertEquals(listOf("ingredients[0].recipeId"), errors.map { it.field })
    }

    @Test
    fun validate_linkedVersion_needsALinkAndAPositiveNumber() {
        val recipe = recipeWith(
            Ingredient("pie crust", recipeId = "pie-crust", recipeVersion = 2),
            Ingredient("butter", recipeVersion = 1),
            Ingredient("filling", recipeId = "filling", recipeVersion = 0),
        )

        val errors = recipe.validate()

        assertEquals(listOf("ingredients[1].recipeVersion", "ingredients[2].recipeVersion"), errors.map { it.field })
    }

    @Test
    fun validate_unitWithoutQuantity_namesTheUnitField() {
        val recipe = recipeWith(Ingredient("salt", unit = "pinch"))

        val errors = recipe.validate()

        assertEquals(listOf(FieldError("ingredients[0].unit", FieldErrorCode.UNIT_NEEDS_QUANTITY, "A unit needs a quantity.")), errors)
    }

    @Test
    fun validate_blankEquipmentItem_namesThatItem() {
        val recipe = valid.copy(equipment = listOf("stand mixer", "  "))

        val errors = recipe.validate()

        assertEquals(listOf("equipment[1]"), errors.map { it.field })
    }

    @Test
    fun validate_negativeTimes_namesEachTimeField() {
        val recipe = valid.copy(prepMinutes = -1, cookMinutes = -5, totalMinutes = -10)

        val errors = recipe.validate()

        assertEquals(listOf("prepMinutes", "cookMinutes", "totalMinutes"), errors.map { it.field })
    }

    @Test
    fun validate_totalLessThanPrepPlusCook_namesTheTotalField() {
        val recipe = valid.copy(prepMinutes = 15, cookMinutes = 45, totalMinutes = 50)

        val errors = recipe.validate()

        assertEquals(listOf("totalMinutes"), errors.map { it.field })
    }

    @Test
    fun validate_totalWithOvernightChilling_returnsNoErrors() {
        val recipe = valid.copy(prepMinutes = 20, cookMinutes = 0, totalMinutes = 740)

        val errors = recipe.validate()

        assertEquals(emptyList(), errors)
    }

    @Test
    fun validate_blankTag_namesThatTag() {
        val recipe = valid.copy(tags = listOf("dessert", "  "))

        val errors = recipe.validate()

        assertEquals(listOf("tags[1]"), errors.map { it.field })
    }

    @Test
    fun validate_blankTitle_namesTheTitleField() {
        val recipes = listOf("", "  ").map { valid.copy(title = it) }

        val errors = recipes.map { it.validate() }

        assertEquals(List(2) { listOf(FieldError("title", FieldErrorCode.TITLE_REQUIRED, "Title is required.")) }, errors)
    }

    @Test
    fun validate_noIngredients_namesTheIngredientsField() {
        val recipe = valid.copy(ingredients = emptyList())

        val errors = recipe.validate()

        assertEquals(listOf(FieldError("ingredients", FieldErrorCode.INGREDIENT_REQUIRED, "At least one ingredient is required.")), errors)
    }

    @Test
    fun isWebUrl_httpAndHttpsAddresses_returnsTrue() {
        val urls = listOf("https://example.com", "http://example.com/pie?x=1#top", "HTTPS://Example.com/a")

        val results = urls.map(::isWebUrl)

        assertEquals(listOf(true, true, true), results)
    }

    @Test
    fun isWebUrl_notAWebAddress_returnsFalse() {
        val urls = listOf("example.com", "ftp://example.com", "https://", "https://exa mple.com", "")

        val results = urls.map(::isWebUrl)

        assertEquals(listOf(false, false, false, false, false), results)
    }

    @Test
    fun validate_everyAllergenAndDietaryLabel_returnsNoErrors() {
        val recipe = valid.copy(
            ingredients = listOf(Ingredient("everything", allergens = Allergen.entries.map { it.code })),
            dietaryLabels = DietaryLabel.entries.map { it.code },
        )

        val errors = recipe.validate()

        assertEquals(emptyList(), errors)
    }

    @Test
    fun validate_unknownAllergenAndLabel_namesTheirFields() {
        val recipe = valid.copy(
            ingredients = listOf(Ingredient("flour"), Ingredient("bread", allergens = listOf("wheat", "gluten"))),
            dietaryLabels = listOf("vegan", "keto"),
        )

        val errors = recipe.validate()

        assertEquals(
            listOf("ingredients[1].allergens" to "INVALID_ALLERGEN", "dietaryLabels" to "INVALID_DIETARY_LABEL"),
            errors.map { it.field to it.code },
        )
    }

    @Test
    fun validate_relatedToItselfOrListedTwice_namesEachEntry() {
        val related = listOf("gravy", "roast", "gravy", "salad").map { RecipeReference(it, it) }
        val roast = valid.copy(id = "roast", relatedRecipes = related)

        val errors = roast.validate()

        assertEquals(
            listOf("relatedRecipes[1].id" to "RELATED_TO_ITSELF", "relatedRecipes[2].id" to "RELATED_TWICE"),
            errors.map { it.field to it.code },
        )
    }

    @Test
    fun validate_differentRelatedRecipes_returnsNoErrors() {
        val roast = valid.copy(id = "roast", relatedRecipes = listOf(RecipeReference("gravy", "Gravy"), RecipeReference("salad", "Salad")))

        val errors = roast.validate()

        assertEquals(emptyList(), errors)
    }

    @Test
    fun validate_everyKindOfProblem_givesEachItsOwnCode() {
        val recipes = listOf(
            Recipe("a", "", language = "english", source = RecipeSource(url = "")),
            valid.copy(
                ingredients = listOf(Ingredient("", quantity = 0.0, unit = "cups", recipeId = "", recipeVersion = 0, allergens = listOf("gluten")), Ingredient("salt", unit = "pinch")),
                steps = listOf(""),
                servings = 0,
                yieldLabel = "",
                equipment = listOf(""),
                tags = listOf(""),
                dietaryLabels = listOf("keto"),
                prepMinutes = -1,
                cookMinutes = 5,
                totalMinutes = 1,
                relatedRecipes = listOf("a", "gravy", "gravy").map { RecipeReference(it, "") },
            ).copy(id = "a"),
        )

        val codes = recipes.flatMap { it.validate() }.map { it.code }

        // Only the server can tell whether links lead somewhere or make a loop, and display names aren't part of a recipe.
        val expected = FieldErrorCode.entries - setOf(
            FieldErrorCode.LINKED_RECIPE_MISSING,
            FieldErrorCode.LINKED_RECIPE_GOING_AWAY,
            FieldErrorCode.LINK_LOOP,
            FieldErrorCode.DISPLAY_NAME_REQUIRED,
            FieldErrorCode.DISPLAY_NAME_TOO_LONG,
            FieldErrorCode.INVALID_DISPLAY_NAME,
        )
        assertEquals(expected.map { it.name }.sorted(), codes.map { it.orEmpty() }.sorted())
    }

    @Test
    fun fromName_codeAddedLater_returnsNull() {
        val names = listOf("INVALID_UNIT", "ADDED_LATER")

        val codes = names.map { FieldErrorCode.fromName(it) }

        assertEquals(listOf(FieldErrorCode.INVALID_UNIT, null), codes)
    }

    @Test
    fun validate_yieldPartsWithOneForm_returnsNoErrors() {
        val recipe = valid.copy(yieldLabel = "24 cookies", yieldParts = YieldParts(24.0, plural = "cookies"))

        val errors = recipe.validate()

        assertEquals(emptyList(), errors)
    }

    @Test
    fun validate_badYieldParts_namesEachField() {
        val recipes = listOf(
            valid.copy(yieldParts = YieldParts(1.0, "pie")),
            valid.copy(yieldLabel = "0 pies", yieldParts = YieldParts(0.0, "pie")),
            valid.copy(yieldLabel = "1", yieldParts = YieldParts(1.0)),
            valid.copy(yieldLabel = "1 pie", yieldParts = YieldParts(1.0, "pie", " ")),
        )

        val fields = recipes.map { recipe -> recipe.validate().map { it.field } }

        assertEquals(listOf(listOf("yield"), listOf("yieldParts.amount"), listOf("yieldParts.singular"), listOf("yieldParts.plural")), fields)
    }
}
