package io.github.rayzordragon.recipecatalog

import io.github.rayzordragon.recipecatalog.testing.FakeAppLanguage
import io.github.rayzordragon.recipecatalog.testing.FakeAuthService
import io.github.rayzordragon.recipecatalog.testing.FakeLanguageNames
import io.github.rayzordragon.recipecatalog.testing.FakeNumberFormat
import io.github.rayzordragon.recipecatalog.testing.FakePushNotifications
import io.github.rayzordragon.recipecatalog.testing.FakeShareService
import io.github.rayzordragon.recipecatalog.recipes.RecipeDetailViewModel
import io.github.rayzordragon.recipecatalog.recipes.RecipeFormViewModel
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import org.koin.dsl.module
import org.koin.test.verify.definition
import org.koin.test.verify.injectedParameters
import org.koin.test.verify.verify
import kotlinx.coroutines.CoroutineDispatcher
import okio.FileSystem
import okio.Path
import kotlin.test.Test
import kotlin.time.Clock

/**
 * Checks the whole Koin graph (ADR 4), so a missing binding fails the tests
 * instead of the app. Koin's verify() is JVM-only, so this runs in the Android
 * host tests; the graph is the same on iOS.
 */
class AppModulesTest {

    @Test
    fun appModules_wholeGraph_resolvesEveryDefinition() {
        val graph = module { includes(appModules(apiBaseUrl = "http://test-server", authService = FakeAuthService(), settingsPath = "/test/settings.preferences_pb", draftPhotosPath = "/test/draft-photos", languageNames = FakeLanguageNames(), appLanguage = FakeAppLanguage(), numberFormat = FakeNumberFormat(), push = FakePushNotifications(), shareService = FakeShareService())) }

        graph.verify(
            // HttpClient is built by createHttpClient(), not from its constructor. The
            // draft photos' folder and what reads it are made in dataModule.
            extraTypes = listOf(
                HttpClientEngine::class, HttpClientConfig::class,
                Path::class, FileSystem::class, CoroutineDispatcher::class, Clock::class,
            ),
            // The recipe id and version come from the destination, through parametersOf.
            injections = injectedParameters(
                definition<RecipeDetailViewModel>(String::class, Int::class),
                definition<RecipeFormViewModel>(String::class),
            ),
        )
    }
}
