package io.github.rayzordragon.recipecatalog.data

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.Uri
import coil3.map.Mapper
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import coil3.toUri
import io.github.rayzordragon.recipecatalog.API_V1_PATH
import io.github.rayzordragon.recipecatalog.recipeImagePath
import io.ktor.client.HttpClient
import okio.Path

/**
 * A recipe photo for a screen to show (RC-29): pass it to Coil's `AsyncImage`
 * as the model. Screens name the photo; where it's loaded from stays here.
 *
 * @param thumbnail the small one, for lists.
 */
data class RecipePhoto(val imageId: String, val thumbnail: Boolean)

/**
 * A photo added to a recipe form but not uploaded yet (RC-50), for a screen to
 * show like a [RecipePhoto]. [name] is its name in the [DraftPhotoStore].
 */
data class DraftPhoto(val name: String)

/**
 * Loads [DraftPhoto]s from [draftPhotosFolder], and [RecipePhoto]s from the server at [baseUrl] with the app's own HTTP
 * client, and keeps them in memory and on the device: a photo never changes.
 */
class PhotoLoaderFactory(
    private val client: HttpClient,
    private val baseUrl: String,
    private val draftPhotosFolder: Path,
) {
    fun create(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(Mapper<RecipePhoto, Uri> { photo, _ -> photoUrl(baseUrl, photo).toUri() })
                add(Mapper<DraftPhoto, Path> { photo, _ -> draftPhotoFile(draftPhotosFolder, photo.name) })
                add(KtorNetworkFetcherFactory(httpClient = { client }))
            }
            .crossfade(true)
            .build()
}

internal fun photoUrl(baseUrl: String, photo: RecipePhoto): String =
    baseUrl.trimEnd('/') + API_V1_PATH + recipeImagePath(photo.imageId, photo.thumbnail)
