package io.github.rayzordragon.recipecatalog.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import okio.Path.Companion.toPath

/** Light or dark colors: as the phone is set, or always one of them (RC-57). */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** The user's app settings, kept on this device only. */
interface SettingsRepository {
    /** The chosen theme, [ThemeMode.SYSTEM] until one is chosen. Emits again on every change. */
    val themeMode: Flow<ThemeMode>

    /** Saves [mode]; [themeMode] emits it once it's stored. */
    suspend fun setThemeMode(mode: ThemeMode)
}

/**
 * Settings in a DataStore Preferences file. Only one DataStore may use a file
 * at a time, so the app creates one per process ([createSettingsDataStore],
 * a Koin single).
 */
class DataStoreSettingsRepository(private val dataStore: DataStore<Preferences>) : SettingsRepository {

    override val themeMode: Flow<ThemeMode> = dataStore.data
        .map { preferences -> preferences[THEME_MODE]?.let(::themeModeOrNull) ?: ThemeMode.SYSTEM }
        // A file that can't be read shouldn't break the app: use the phone's setting.
        .catch { if (it is CancellationException) throw it else emit(ThemeMode.SYSTEM) }
        .distinctUntilChanged()

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_MODE] = mode.name }
    }

    private companion object {
        val THEME_MODE = stringPreferencesKey("theme_mode")

        /** Null for a value this version doesn't know, such as one a newer version wrote. */
        fun themeModeOrNull(name: String): ThemeMode? = ThemeMode.entries.firstOrNull { it.name == name }
    }
}

/** Opens the settings file at [path], an absolute path ending in `.preferences_pb`. */
fun createSettingsDataStore(path: String): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(produceFile = { path.toPath() })
