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
import kotlin.test.assertNull

class DataStoreDraftRepositoryTest {

    private val fileSystem = FakeFileSystem()
    private val path = "/app/settings.preferences_pb".toPath()
    private val soup = RecipeDraft("soup", "Soup", "{\"title\":\"Soup\"}")
    private val bread = RecipeDraft(null, "Bread", "{\"title\":\"Bread\"}")

    @Test
    fun drafts_nothingSaved_isEmpty() = runTest {
        val repository = DataStoreDraftRepository(openDataStore())

        val drafts = repository.drafts("cook-1").first()

        assertEquals(emptyList(), drafts)
    }

    @Test
    fun saveDraft_twoRecipes_listsBothForThatUserOnly() = runTest {
        val repository = DataStoreDraftRepository(openDataStore())

        repository.saveDraft("cook-1", soup)
        repository.saveDraft("cook-1", bread)

        assertEquals(listOf(soup, bread), repository.drafts("cook-1").first())
        assertEquals(emptyList(), repository.drafts("cook-2").first())
    }

    @Test
    fun saveDraft_sameRecipeAgain_replacesTheEarlierDraft() = runTest {
        val repository = DataStoreDraftRepository(openDataStore())
        repository.saveDraft("cook-1", soup)

        repository.saveDraft("cook-1", soup.copy(title = "Soup!"))

        assertEquals(listOf(soup.copy(title = "Soup!")), repository.drafts("cook-1").first())
    }

    @Test
    fun draft_newRecipeSaved_findsItByNoRecipeId() = runTest {
        val repository = DataStoreDraftRepository(openDataStore())
        repository.saveDraft("cook-1", soup)
        repository.saveDraft("cook-1", bread)

        val draft = repository.draft("cook-1", null)

        assertEquals(bread, draft)
    }

    @Test
    fun deleteDraft_savedDraft_removesOnlyThatOne() = runTest {
        val repository = DataStoreDraftRepository(openDataStore())
        repository.saveDraft("cook-1", soup)
        repository.saveDraft("cook-2", soup)

        repository.deleteDraft("cook-1", "soup")

        assertNull(repository.draft("cook-1", "soup"))
        assertEquals(soup, repository.draft("cook-2", "soup"))
    }

    @Test
    fun saveDraft_reopened_keepsTheDraft() = runTest {
        val firstJob = Job(backgroundScope.coroutineContext[Job])
        DataStoreDraftRepository(openDataStore(firstJob)).saveDraft("cook-1", soup)
        firstJob.cancelAndJoin()

        val reopened = DataStoreDraftRepository(openDataStore())

        assertEquals(listOf(soup), reopened.drafts("cook-1").first())
    }

    @Test
    fun drafts_unreadableValue_isEmpty() = runTest {
        val dataStore = openDataStore()
        dataStore.edit { it[stringPreferencesKey("recipe_drafts")] = "not json" }

        val drafts = DataStoreDraftRepository(dataStore).drafts("cook-1").first()

        assertEquals(emptyList(), drafts)
    }

    @Test
    fun saveDraft_besideTheSettings_leavesTheThemeAlone() = runTest {
        val dataStore = openDataStore()
        DataStoreSettingsRepository(dataStore).setThemeMode(ThemeMode.DARK)

        DataStoreDraftRepository(dataStore).saveDraft("cook-1", soup)

        assertEquals(ThemeMode.DARK, DataStoreSettingsRepository(dataStore).themeMode.first())
    }

    private fun TestScope.openDataStore(job: Job = Job(backgroundScope.coroutineContext[Job])): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            storage = OkioStorage(fileSystem, PreferencesSerializer) { path },
            scope = CoroutineScope(backgroundScope.coroutineContext + job),
        )
}
