package io.github.rayzordragon.recipecatalog.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.uuid.Uuid

/**
 * Photos added to a recipe form but not uploaded yet (RC-50), kept as files on
 * this device only. A form's draft names the ones it needs
 * ([RecipeDraft.photos]); the [DraftRepository] deletes a photo once no draft
 * names it.
 */
interface DraftPhotoStore {
    /** Keeps [jpeg] and returns the name to find it by, a random UUID. Null if it couldn't be written. */
    suspend fun save(jpeg: ByteArray): String?

    /** The photo called [name], or null if it isn't there. */
    suspend fun read(name: String): ByteArray?

    /** Whether there's a photo called [name]. */
    suspend fun exists(name: String): Boolean

    /** Removes the photos called [names]. */
    suspend fun delete(names: Collection<String>)

    /**
     * Removes the photos that aren't among [used], left behind when the app was
     * closed before their form's draft was written. Ones from the last day
     * stay: their draft may be about to be.
     */
    suspend fun deleteLeftovers(used: Set<String>)
}

/** Keeps them in [folder], as `<name>.jpg`. */
class FileDraftPhotoStore(
    private val fileSystem: FileSystem,
    private val folder: Path,
    private val dispatcher: CoroutineDispatcher,
    private val clock: Clock = Clock.System,
) : DraftPhotoStore {

    override suspend fun save(jpeg: ByteArray): String? = withContext(dispatcher) {
        val name = Uuid.random().toString()
        try {
            fileSystem.createDirectories(folder)
            fileSystem.write(draftPhotoFile(folder, name)) { write(jpeg) }
            name
        } catch (_: IOException) {
            delete(listOf(name))
            null
        }
    }

    override suspend fun read(name: String): ByteArray? = withContext(dispatcher) {
        try {
            fileSystem.read(draftPhotoFile(folder, name)) { readByteArray() }
        } catch (_: IOException) {
            null
        }
    }

    override suspend fun exists(name: String): Boolean = withContext(dispatcher) {
        fileSystem.exists(draftPhotoFile(folder, name))
    }

    override suspend fun delete(names: Collection<String>) = withContext(dispatcher) {
        names.forEach { deleteQuietly(draftPhotoFile(folder, it)) }
    }

    override suspend fun deleteLeftovers(used: Set<String>) = withContext(dispatcher) {
        val yesterday = (clock.now() - 1.days).toEpochMilliseconds()
        val keep = used.map { draftPhotoFile(folder, it) }.toSet()
        fileSystem.listOrNull(folder).orEmpty()
            .filter { it !in keep && (fileSystem.metadataOrNull(it)?.lastModifiedAtMillis ?: 0) < yesterday }
            .forEach(::deleteQuietly)
    }

    /** A file that can't be deleted only takes up room, so it's no reason to fail. */
    private fun deleteQuietly(file: Path) {
        try {
            fileSystem.delete(file)
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
        }
    }
}

internal fun draftPhotoFile(folder: Path, name: String): Path = folder / "$name.jpg"
