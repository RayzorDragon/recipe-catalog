package io.github.rayzordragon.recipecatalog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM
import org.koin.dsl.module

/**
 * Koin bindings for the data layer (ADR 4).
 *
 * The HTTP client lives as long as the app's process: Koin starts once and
 * keeps running across Android configuration changes, so ViewModels that
 * survive a rotation keep a working client.
 *
 * @param apiBaseUrl address of the recipe server, chosen by each app per build type.
 * @param settingsPath where the settings file lives, an absolute path chosen
 * by each platform. One DataStore per file and process, hence a single; the
 * unsaved recipe drafts (RC-53), the last language sent (RC-73) and the
 * notification choices (RC-41) share it.
 * @param draftPhotosPath the folder for the drafts' photos (RC-50), likewise.
 */
fun dataModule(apiBaseUrl: String, settingsPath: String, draftPhotosPath: String) = module {
    single { createHttpClient() }
    single<RecipeRepository> { KtorRecipeRepository(get(), apiBaseUrl, get()) }
    single { PhotoLoaderFactory(get(), apiBaseUrl, draftPhotosPath.toPath()) }
    single<UserRepository> { KtorUserRepository(get(), apiBaseUrl, get(), get()) }
    single<NotificationRepository> { KtorNotificationRepository(get(), apiBaseUrl, get(), get()) }
    single { createSettingsDataStore(settingsPath) }
    single<SettingsRepository> { DataStoreSettingsRepository(get()) }
    single<DraftRepository> { DataStoreDraftRepository(get(), get()) }
    single<DraftPhotoStore> { FileDraftPhotoStore(FileSystem.SYSTEM, draftPhotosPath.toPath(), Dispatchers.IO) }
}
