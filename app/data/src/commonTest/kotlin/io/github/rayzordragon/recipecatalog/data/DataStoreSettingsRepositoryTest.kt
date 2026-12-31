package io.github.rayzordragon.recipecatalog.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals

class DataStoreSettingsRepositoryTest {

    private val fileSystem = FakeFileSystem()
    private val path = "/app/settings.preferences_pb".toPath()

    @Test
    fun themeMode_nothingSaved_isSystem() = runTest {
        val repository = DataStoreSettingsRepository(openDataStore())

        val mode = repository.themeMode.first()

        assertEquals(ThemeMode.SYSTEM, mode)
    }

    @Test
    fun setThemeMode_dark_themeModeEmitsDark() = runTest {
        val repository = DataStoreSettingsRepository(openDataStore())

        repository.setThemeMode(ThemeMode.DARK)

        assertEquals(ThemeMode.DARK, repository.themeMode.first())
    }

    @Test
    fun setThemeMode_reopened_keepsTheChoice() = runTest {
        val firstJob = Job(backgroundScope.coroutineContext[Job])
        DataStoreSettingsRepository(openDataStore(firstJob)).setThemeMode(ThemeMode.LIGHT)
        firstJob.cancelAndJoin()

        val reopened = DataStoreSettingsRepository(openDataStore())

        assertEquals(ThemeMode.LIGHT, reopened.themeMode.first())
    }

    @Test
    fun themeMode_unknownValueSaved_isSystem() = runTest {
        val dataStore = openDataStore()
        dataStore.edit { it[stringPreferencesKey("theme_mode")] = "SEPIA" }

        val mode = DataStoreSettingsRepository(dataStore).themeMode.first()

        assertEquals(ThemeMode.SYSTEM, mode)
    }

    @Test
    fun themeMode_unreadableFile_isSystem() = runTest {
        fileSystem.createDirectories(path.parent!!)
        fileSystem.write(path) { writeUtf8("not a preferences file") }

        val mode = DataStoreSettingsRepository(openDataStore()).themeMode.first()

        assertEquals(ThemeMode.SYSTEM, mode)
    }

    // Wallpaper colors (RC-63).

    @Test
    fun matchWallpaper_nothingSaved_isOff() = runTest {
        val repository = DataStoreSettingsRepository(openDataStore())

        val on = repository.matchWallpaper.first()

        assertEquals(false, on)
    }

    @Test
    fun setMatchWallpaper_reopened_keepsTheChoiceAndTheTheme() = runTest {
        val firstJob = Job(backgroundScope.coroutineContext[Job])
        val first = DataStoreSettingsRepository(openDataStore(firstJob))
        first.setThemeMode(ThemeMode.DARK)
        first.setMatchWallpaper(true)
        firstJob.cancelAndJoin()

        val reopened = DataStoreSettingsRepository(openDataStore())

        assertEquals(true, reopened.matchWallpaper.first())
        assertEquals(ThemeMode.DARK, reopened.themeMode.first())
    }

    @Test
    fun matchWallpaper_unreadableFile_isOff() = runTest {
        fileSystem.createDirectories(path.parent!!)
        fileSystem.write(path) { writeUtf8("not a preferences file") }

        val on = DataStoreSettingsRepository(openDataStore()).matchWallpaper.first()

        assertEquals(false, on)
    }

    /** A DataStore on the fake file system, closed when [job] is cancelled or the test ends. */
    private fun TestScope.openDataStore(
        job: Job = Job(backgroundScope.coroutineContext[Job]),
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            storage = OkioStorage(fileSystem, PreferencesSerializer) { path },
            scope = CoroutineScope(backgroundScope.coroutineContext + job),
        )
}
