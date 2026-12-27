package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.Serializable

/**
 * One of a recipe's photos (RC-29). The server serves it as a JPEG at
 * [recipeImagePath].
 *
 * @param id picked by the server. A photo never changes once it's stored, so
 *   whatever is loaded for an id can be cached for good.
 * @param altText what the photo shows, in the cook's words, for screen readers. Null
 *   when they wrote none; the app then says the recipe's title.
 */
@Serializable
data class RecipeImage(val id: String, val altText: String? = null)

/**
 * What `PUT /recipes/{id}/images` takes (RC-50): how a recipe's photos should
 * be from now on.
 *
 * @param images the photos in order, the cover first, with their descriptions.
 *   One the recipe doesn't have is ignored; one it has that's neither here nor
 *   in [removed], such as one just added on another phone, stays, after these.
 * @param removed ids of the photos to delete for good.
 */
@Serializable
data class RecipeImageArrangement(val images: List<RecipeImage>, val removed: List<String> = emptyList())

/** The longest key an app can send with an upload, in characters. */
const val MAX_UPLOAD_KEY_LENGTH = 100

/** The largest photo file the server takes, in bytes: 10 MB. */
const val MAX_IMAGE_BYTES = 10 * 1024 * 1024

/** How many photos a recipe can have, its cover included. */
const val MAX_RECIPE_IMAGES = 10

/** The longest [RecipeImage.altText], in characters. */
const val MAX_ALT_TEXT_LENGTH = 500

/** Where photo [id] is, under [API_V1_PATH]: the full photo, or the small one for lists. */
fun recipeImagePath(id: String, thumbnail: Boolean): String = if (thumbnail) "/images/$id/thumbnail" else "/images/$id"
