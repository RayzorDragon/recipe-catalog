package io.github.rayzordragon.recipecatalog.data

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
 * unsaved recipe drafts (RC-53) and the last language sent (RC-73) share it.
 */
fun dataModule(apiBaseUrl: String, settingsPath: String) = module {
    single { createHttpClient() }
    single<RecipeRepository> { KtorRecipeRepository(get(), apiBaseUrl, get()) }
    single { PhotoLoaderFactory(get(), apiBaseUrl) }
    single<UserRepository> { KtorUserRepository(get(), apiBaseUrl, get(), get()) }
    single { createSettingsDataStore(settingsPath) }
    single<SettingsRepository> { DataStoreSettingsRepository(get()) }
    single<DraftRepository> { DataStoreDraftRepository(get()) }
}
