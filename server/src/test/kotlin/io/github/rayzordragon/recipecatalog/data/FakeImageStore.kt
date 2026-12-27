package io.github.rayzordragon.recipecatalog.data

/** An in-memory [ImageStore] fake for route tests. */
class FakeImageStore : ImageStore {
    val photos = LinkedHashMap<String, ProcessedPhoto>()

    override suspend fun save(id: String, photo: ProcessedPhoto) {
        photos[id] = photo
    }

    override suspend fun read(id: String, thumbnail: Boolean) = photos[id]?.let { if (thumbnail) it.thumbnail else it.full }

    override suspend fun delete(id: String) {
        photos.remove(id)
    }
}
