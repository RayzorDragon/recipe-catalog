package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.data.DataError
import kotlinx.serialization.Serializable

/**
 * A photo row of the recipe form (RC-50): one the recipe has already, with an
 * [imageId], or one still to upload, with a [file].
 *
 * @param key tells the rows apart while they move.
 * @param imageId the stored photo's [RecipeImage.id], once it's uploaded.
 * @param file its name in the `DraftPhotoStore`, until then. It's also the key
 *   of its upload, so trying again never adds the photo twice.
 * @param altText what it shows, as typed.
 */
@Serializable
data class PhotoDraft(
    val key: Long,
    val imageId: String? = null,
    val file: String? = null,
    val altText: String = "",
) {
    /** The photo as the recipe should have it; null while it isn't uploaded. */
    val image: RecipeImage?
        get() = imageId?.let { RecipeImage(it, sentAltText) }

    /** What's typed, or null when that's nothing. */
    val sentAltText: String? get() = altText.trim().ifEmpty { null }

    /** What makes the form changed: which photo it is and its text, not its row. */
    internal val content: PhotoContent get() = PhotoContent(imageId ?: file.orEmpty(), sentAltText)
}

/** A photo in [FormContent]; [id] is the stored photo's id, or the file's name before it's uploaded. */
data class PhotoContent(val id: String, val altText: String?)

internal fun List<RecipeImage>.toDrafts(): List<PhotoDraft> =
    mapIndexed { index, image -> PhotoDraft(index.toLong(), imageId = image.id, altText = image.altText.orEmpty()) }

/** How far a photo's upload is; a photo without one is stored, or waits for Save. */
sealed interface PhotoUpload {
    data object Running : PhotoUpload

    /** It failed because of [error]; the row offers to try again. */
    data class Failed(val error: DataError) : PhotoUpload
}

/** Why a photo couldn't be added to the form. */
enum class PhotoProblem {
    /** The picked file isn't a photo the phone can read, or there's no room to keep it. */
    Unreadable,

    /** The app isn't allowed to use the camera. */
    CameraBlocked,
}
