package io.github.rayzordragon.recipecatalog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Where the server keeps recipe photos (RC-29). Which recipe a photo belongs
 * to is in the [RecipeRepository]. An interface, so a cloud host without a
 * disk of its own can keep them in a storage bucket instead.
 */
interface ImageStore {
    /** Keeps [photo] as [id], a new random UUID. If this fails, nothing is kept. */
    suspend fun save(id: String, photo: ProcessedPhoto)

    /** Photo [id] as a JPEG file, or its thumbnail. Null if there's no such photo. */
    suspend fun read(id: String, thumbnail: Boolean): ByteArray?

    /** Removes photo [id] and its thumbnail, if they exist. */
    suspend fun delete(id: String)
}

/** Keeps photos as files in [folder]: `<id>.jpg`, with `<id>-thumbnail.jpg` next to it. */
class FolderImageStore(private val folder: Path) : ImageStore {

    override suspend fun save(id: String, photo: ProcessedPhoto) {
        try {
            withContext(Dispatchers.IO) {
                Files.createDirectories(folder)
                write(fileOf(id, thumbnail = true), photo.thumbnail)
                write(fileOf(id, thumbnail = false), photo.full)
            }
        } catch (e: Throwable) {
            delete(id)
            throw e
        }
    }

    /** Writes under another name first, so a backup or a reader never sees half a file. */
    private fun write(file: Path, bytes: ByteArray) {
        val partial = file.resolveSibling("${file.fileName}.partial")
        try {
            Files.write(partial, bytes)
            Files.move(partial, file, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            Files.deleteIfExists(partial)
        }
    }

    override suspend fun read(id: String, thumbnail: Boolean): ByteArray? {
        // Ids come from the address, so one that isn't ours must never reach the file system.
        if (!isImageId(id)) return null
        return withContext(Dispatchers.IO) {
            try {
                Files.readAllBytes(fileOf(id, thumbnail))
            } catch (_: NoSuchFileException) {
                null
            }
        }
    }

    override suspend fun delete(id: String) = withContext(Dispatchers.IO + NonCancellable) {
        Files.deleteIfExists(fileOf(id, thumbnail = false))
        Files.deleteIfExists(fileOf(id, thumbnail = true))
        Unit
    }

    private fun fileOf(id: String, thumbnail: Boolean): Path {
        require(isImageId(id)) { "Not a photo id" }
        return folder.resolve(if (thumbnail) "$id-thumbnail.jpg" else "$id.jpg")
    }

    companion object {
        /**
         * The store in the folder `IMAGES_DIR`, or null when it's unset or
         * blank: the server then runs without photos and refuses uploads.
         */
        fun fromEnvironment(env: (String) -> String? = System::getenv): FolderImageStore? {
            val folder = env("IMAGES_DIR")?.trim()?.ifEmpty { null }?.let(Path::of) ?: return null
            // Reading recipes must go on without photos, so this is only a warning.
            val exists = runCatching { Files.createDirectories(folder) }.isSuccess
            if (!exists || !Files.isWritable(folder)) {
                LoggerFactory.getLogger(FolderImageStore::class.java).warn("Can't write to IMAGES_DIR, so photo uploads will fail")
            }
            return FolderImageStore(folder)
        }
    }
}

/** Whether [id] is a UUID as the server writes them. */
private fun isImageId(id: String): Boolean = runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false)
