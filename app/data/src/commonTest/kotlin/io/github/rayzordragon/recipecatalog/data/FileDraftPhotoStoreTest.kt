package io.github.rayzordragon.recipecatalog.data

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

class FileDraftPhotoStoreTest {

    /** The time the files are written; the store may be asked about them later. */
    private val start = Clock.System.now()
    private val fileSystem = FakeFileSystem(clock = object : Clock {
        override fun now() = start
    })
    private val folder = "/app/draft-photos".toPath()

    private fun TestScope.store(later: Duration = 0.hours) = FileDraftPhotoStore(
        fileSystem,
        folder,
        StandardTestDispatcher(testScheduler),
        object : Clock {
            override fun now() = start + later
        },
    )

    @Test
    fun save_aPhoto_canBeReadByItsName() = runTest {
        val store = store()

        val name = assertNotNull(store.save(byteArrayOf(1, 2, 3)))

        assertContentEquals(byteArrayOf(1, 2, 3), store.read(name))
    }

    @Test
    fun save_folderCantBeMade_returnsNull() = runTest {
        fileSystem.createDirectories("/app".toPath())
        fileSystem.write(folder) { writeUtf8("a file where the folder should be") }

        val name = store().save(byteArrayOf(1))

        assertNull(name)
    }

    @Test
    fun read_noSuchPhoto_returnsNull() = runTest {
        val photo = store().read("gone")

        assertNull(photo)
    }

    @Test
    fun delete_savedAndUnknownPhotos_removesTheSavedOne() = runTest {
        val store = store()
        val name = assertNotNull(store.save(byteArrayOf(1)))

        store.delete(listOf(name, "gone"))

        assertFalse(store.exists(name))
    }

    @Test
    fun deleteLeftovers_twoDaysLater_keepsOnlyTheUsedOnes() = runTest {
        val used = assertNotNull(store().save(byteArrayOf(1)))
        val unused = assertNotNull(store().save(byteArrayOf(2)))

        store(later = 2.days).deleteLeftovers(setOf(used))

        assertEquals(listOf(true, false), listOf(used, unused).map { store().exists(it) })
    }

    @Test
    fun deleteLeftovers_anHourLater_keepsAll() = runTest {
        val unused = assertNotNull(store().save(byteArrayOf(1)))

        store(later = 1.hours).deleteLeftovers(emptySet())

        assertEquals(true, store().exists(unused))
    }
}
