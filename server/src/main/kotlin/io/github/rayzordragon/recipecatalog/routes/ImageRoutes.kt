package io.github.rayzordragon.recipecatalog.routes

import io.github.rayzordragon.recipecatalog.ApiError
import io.github.rayzordragon.recipecatalog.ApiErrorCode
import io.github.rayzordragon.recipecatalog.MAX_ALT_TEXT_LENGTH
import io.github.rayzordragon.recipecatalog.MAX_IMAGE_BYTES
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.data.AddImageResult
import io.github.rayzordragon.recipecatalog.data.ImageStore
import io.github.rayzordragon.recipecatalog.data.PhotoResult
import io.github.rayzordragon.recipecatalog.data.RecipeRepository
import io.github.rayzordragon.recipecatalog.data.processPhoto
import io.github.rayzordragon.recipecatalog.recipeImagePath
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.contentLength
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import java.util.UUID

/** Room for an upload's other parts and headers, on top of the photo. */
private const val OTHER_PARTS_BYTES = 64 * 1024

/** `GET /images/{id}` and `/images/{id}/thumbnail` (RC-29): the photo as a JPEG. Public, like the recipes. */
fun Route.imageRoutes(images: ImageStore?) {
    for (thumbnail in listOf(false, true)) {
        get(recipeImagePath("{id}", thumbnail)) {
            val bytes = images?.read(call.parameters["id"]!!, thumbnail)
            if (bytes == null) {
                call.respond(HttpStatusCode.NotFound)
                return@get
            }
            // A photo never changes, so apps needn't ask for it again.
            call.response.header(HttpHeaders.CacheControl, "public, max-age=31536000, immutable")
            call.respondBytes(bytes, ContentType.Image.JPEG)
        }
    }
}

/**
 * `POST /recipes/{id}/images` (RC-29), for the recipe's owner: adds a photo
 * after the ones it has, so the first one is the cover. The body is a form
 * (`multipart/form-data`) with the file as `image` and, if the cook wrote one,
 * its description as `altText`. Answers 201 with the [RecipeImage]; 413 for a
 * file that's too large, 415 for one that isn't a JPEG or PNG, and 503 when
 * the server has nowhere to keep photos.
 */
fun Route.imageUploadRoute(recipes: RecipeRepository, images: ImageStore?) {
    post("/recipes/{id}/images") {
        val recipeId = call.parameters["id"]!!
        if (!call.requireOwner(recipes, recipeId)) return@post
        if (images == null) {
            call.respond(HttpStatusCode.ServiceUnavailable)
            return@post
        }
        if ((call.request.contentLength() ?: 0) > MAX_IMAGE_BYTES + OTHER_PARTS_BYTES) {
            call.respondError(HttpStatusCode.PayloadTooLarge, ApiErrorCode.IMAGE_TOO_LARGE)
            return@post
        }
        val upload = call.receiveUpload()
        if (upload.file.size > MAX_IMAGE_BYTES) {
            call.respondError(HttpStatusCode.PayloadTooLarge, ApiErrorCode.IMAGE_TOO_LARGE)
            return@post
        }
        val photo = when (val result = processPhoto(upload.file)) {
            is PhotoResult.Processed -> result.photo
            PhotoResult.TooManyPixels -> return@post call.respondError(HttpStatusCode.PayloadTooLarge, ApiErrorCode.IMAGE_TOO_LARGE)
            PhotoResult.Unreadable -> return@post call.respondError(HttpStatusCode.UnsupportedMediaType, ApiErrorCode.UNSUPPORTED_IMAGE)
        }
        val image = RecipeImage(UUID.randomUUID().toString(), upload.altText)
        // The files first: a recipe must never name a photo that isn't there.
        images.save(image.id, photo)
        val result = try {
            recipes.addImage(recipeId, image)
        } catch (e: Throwable) {
            images.delete(image.id)
            throw e
        }
        if (result != AddImageResult.Added) images.delete(image.id)
        when (result) {
            AddImageResult.Added -> call.respond(HttpStatusCode.Created, image)
            AddImageResult.Full -> call.respondError(HttpStatusCode.BadRequest, ApiErrorCode.TOO_MANY_IMAGES)
            // Deleted between the owner check and now.
            AddImageResult.Missing -> call.respond(HttpStatusCode.NotFound)
        }
    }
}

/** [file] is cut off one byte over [MAX_IMAGE_BYTES], enough to tell it's too large. */
private class Upload(val file: ByteArray, val altText: String?)

private suspend fun ApplicationCall.receiveUpload(): Upload {
    var file: ByteArray? = null
    var altText: String? = null
    receiveMultipart(formFieldLimit = MAX_IMAGE_BYTES + OTHER_PARTS_BYTES.toLong()).forEachPart { part ->
        when {
            part is PartData.FileItem && part.name == "image" && file == null ->
                file = part.provider().readRemaining(MAX_IMAGE_BYTES + 1L).readByteArray()
            part is PartData.FormItem && part.name == "altText" -> altText = part.value.trim().ifEmpty { null }
        }
        part.dispose()
    }
    if (altText.orEmpty().length > MAX_ALT_TEXT_LENGTH) throw BadRequestException("altText is too long")
    return Upload(file ?: throw BadRequestException("No image part"), altText)
}

private suspend fun ApplicationCall.respondError(status: HttpStatusCode, code: ApiErrorCode) = respond(status, ApiError(code))
