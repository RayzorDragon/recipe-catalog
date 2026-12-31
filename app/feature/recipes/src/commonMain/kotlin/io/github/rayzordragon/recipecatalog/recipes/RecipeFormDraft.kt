package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.SaveKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * What the user typed into the recipe form, as kept on the device while it's
 * unsaved (RC-53).
 *
 * @param base for an edit, the stored recipe it started from: its version
 *   goes with the save, so changes made elsewhere meanwhile still raise a
 *   conflict, and the edit can come back without the network.
 * @param saveKey the form's key and the attempts made so far (RC-126), so
 *   saving after the app was closed is still a retry. Null in drafts from
 *   before it existed.
 * @param photos the photo rows (RC-50). Null in drafts from before the form
 *   had them, which leaves the recipe's photos as they are.
 * @param dietaryLabels the labels' codes (RC-52). Null in drafts from before
 *   the form had them, which leaves the recipe's labels as they are.
 */
@Serializable
data class RecipeFormDraft(
    val title: String,
    val servings: String,
    val languageTag: String,
    val ingredients: List<IngredientDraft>,
    val steps: List<StepDraft>,
    val details: RecipeDetailsDraft,
    val base: Recipe? = null,
    val saveKey: SaveKey? = null,
    val photos: List<PhotoDraft>? = null,
    val dietaryLabels: List<String>? = null,
) {
    /**
     * What the form would save, ignoring what doesn't change it: row keys and
     * blank rows. Two drafts with the same content mean nothing was changed.
     */
    val content: FormContent
        get() = FormContent(
            title = title,
            servings = servings,
            languageTag = languageTag,
            ingredients = ingredients.filterNot { it.isBlank }.map { it.copy(key = 0) },
            steps = steps.map { it.text }.filter { it.isNotBlank() },
            details = details.copy(equipment = details.sentEquipment.map { it.copy(key = 0) }),
            photos = photos.orEmpty().map(PhotoDraft::content),
            dietaryLabels = dietaryLabels.orEmpty(),
        )

    fun encode(): String = json.encodeToString(this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** The draft written by [encode], or null when it can't be read (say, from an older version). */
        fun decode(text: String): RecipeFormDraft? = try {
            json.decodeFromString<RecipeFormDraft>(text)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

/** A form's content without row keys or blank rows; see [RecipeFormDraft.content]. */
data class FormContent(
    val title: String,
    val servings: String,
    val languageTag: String,
    val ingredients: List<IngredientDraft>,
    val steps: List<String>,
    val details: RecipeDetailsDraft,
    val photos: List<PhotoContent> = emptyList(),
    val dietaryLabels: List<String> = emptyList(),
)
