package io.github.rayzordragon.recipecatalog.testing

import io.github.rayzordragon.recipecatalog.data.DraftPhotoStore

/** Keeps photos in memory, named "photo-1", "photo-2" and so on. */
class FakeDraftPhotoStore : DraftPhotoStore {
    val photos = mutableMapOf<String, ByteArray>()

    /** What [deleteLeftovers] was told is in use, each time. */
    val leftoverChecks = mutableListOf<Set<String>>()

    /** True makes [save] fail, as on a full phone. */
    var full = false
    private var saved = 0

    override suspend fun save(jpeg: ByteArray): String? {
        if (full) return null
        return "photo-${++saved}".also { photos[it] = jpeg }
    }

    override suspend fun read(name: String): ByteArray? = photos[name]

    override suspend fun exists(name: String): Boolean = name in photos

    override suspend fun delete(names: Collection<String>) = names.forEach { photos.remove(it) }

    override suspend fun deleteLeftovers(used: Set<String>) {
        leftoverChecks += used
    }
}
