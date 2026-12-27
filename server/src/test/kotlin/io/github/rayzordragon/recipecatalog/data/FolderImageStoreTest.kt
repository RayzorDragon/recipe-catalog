package io.github.rayzordragon.recipecatalog.data

import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.io.path.*
import kotlin.test.*

class FolderImageStoreTest {

    private val root: Path = Files.createTempDirectory("recipe-images")
    private val folder = root.resolve("images")
    private val store = FolderImageStore(folder)
    private val id = UUID.randomUUID().toString()
    private val photo = ProcessedPhoto(full = byteArrayOf(1, 2, 3), thumbnail = byteArrayOf(4))

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun deleteFolder() = root.deleteRecursively()

    @Test
    fun save_newPhoto_canBeReadAsBothSizes() = runBlocking {
        store.save(id, photo)

        assertContentEquals(photo.full, store.read(id, thumbnail = false))
        assertContentEquals(photo.thumbnail, store.read(id, thumbnail = true))
        assertEquals(setOf("$id.jpg", "$id-thumbnail.jpg"), folder.listDirectoryEntries().map { it.name }.toSet())
    }

    @Test
    fun save_folderCannotBeWritten_failsAndKeepsNothing() {
        folder.writeText("a file where the folder should be")

        assertFails { runBlocking { store.save(id, photo) } }

        assertEquals(listOf(folder), root.listDirectoryEntries())
    }

    @Test
    fun read_unknownPhoto_returnsNull() = runBlocking {
        val bytes = store.read(id, thumbnail = false)

        assertNull(bytes)
    }

    @Test
    fun read_idThatLeavesTheFolder_returnsNull() = runBlocking {
        root.resolve("secret.jpg").writeText("secret")

        val bytes = store.read("../secret", thumbnail = false)

        assertNull(bytes)
    }

    @Test
    fun delete_storedPhoto_removesBothFiles() = runBlocking {
        store.save(id, photo)

        store.delete(id)

        assertEquals(emptyList(), folder.listDirectoryEntries())
    }

    @Test
    fun fromEnvironment_folderUnsetOrBlank_meansNoStore() {
        val stores = listOf(null, " ").map { value -> FolderImageStore.fromEnvironment { value } }

        assertEquals(listOf<FolderImageStore?>(null, null), stores)
    }

    @Test
    fun fromEnvironment_folderSet_keepsPhotosThere() = runBlocking {
        val fromEnvironment = FolderImageStore.fromEnvironment { name -> folder.toString().takeIf { name == "IMAGES_DIR" } }

        fromEnvironment?.save(id, photo)

        assertContentEquals(photo.full, store.read(id, thumbnail = false))
    }
}
