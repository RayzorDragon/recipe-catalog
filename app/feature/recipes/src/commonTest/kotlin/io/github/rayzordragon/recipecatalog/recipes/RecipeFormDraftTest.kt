package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.SaveKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class RecipeFormDraftTest {

    private val draft = RecipeFormDraft(
        title = "Soup",
        servings = "4",
        languageTag = "es",
        ingredients = listOf(IngredientDraft(3, "tomatoes", "1 ½", "cup", loaded = LoadedQuantity(1.5, "1 ½"))),
        steps = listOf(StepDraft(0, "Simmer.")),
        details = RecipeDetailsDraft(notes = "Spicy", cook = DurationDraft("1", "x"), tags = listOf("soup"), tagInput = "win"),
        base = Recipe(id = "soup", title = "Soup", version = 2),
        saveKey = SaveKey("7d0f4c3e-2f43-4f7a-9d3b-0f6a5a1c9e21", 2),
        dietaryLabels = listOf("vegan"),
    )

    @Test
    fun decode_encodedDraft_givesTheSameDraft() {
        val text = draft.encode()

        val decoded = RecipeFormDraft.decode(text)

        assertEquals(draft, decoded)
    }

    @Test
    fun decode_notADraft_returnsNull() {
        val text = """{"title": 3}"""

        val decoded = RecipeFormDraft.decode(text)

        assertNull(decoded)
    }

    @Test
    fun decode_draftFromBeforeSaveKeys_hasNone() {
        val text = """{"title":"Soup","servings":"4","languageTag":"es","ingredients":[],"steps":[],"details":{}}"""

        val decoded = RecipeFormDraft.decode(text)

        assertEquals(RecipeFormDraft("Soup", "4", "es", emptyList(), emptyList(), RecipeDetailsDraft()), decoded)
    }

    @Test
    fun content_onlyRowKeysAndBlankRowsDiffer_isTheSame() {
        val other = draft.copy(
            ingredients = draft.ingredients.map { it.copy(key = 9) } + IngredientDraft(10),
            steps = listOf(StepDraft(4, "Simmer."), StepDraft(5, " ")),
            details = draft.details.copy(equipment = listOf(EquipmentDraft(7))),
        )

        val same = draft.content == other.content

        assertEquals(true, same)
    }

    @Test
    fun content_tagBeingTypedDiffers_isNotTheSame() {
        val other = draft.copy(details = draft.details.copy(tagInput = "winter"))

        val content = other.content

        assertNotEquals(draft.content, content)
    }
}
