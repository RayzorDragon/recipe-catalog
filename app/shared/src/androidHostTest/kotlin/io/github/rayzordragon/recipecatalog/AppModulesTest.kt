package io.github.rayzordragon.recipecatalog

import io.github.rayzordragon.recipecatalog.platform.FakeAppLanguage
import io.github.rayzordragon.recipecatalog.platform.FakeAuthService
import io.github.rayzordragon.recipecatalog.platform.FakeLanguageNames
import io.github.rayzordragon.recipecatalog.platform.FakeNumberFormat
import io.github.rayzordragon.recipecatalog.recipes.RecipeDetailViewModel
import io.github.rayzordragon.recipecatalog.recipes.RecipeFormViewModel
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import org.koin.dsl.module
import org.koin.test.verify.definition
import org.koin.test.verify.injectedParameters
import org.koin.test.verify.verify
import kotlin.test.Test

/**
 * Checks the whole Koin graph (ADR 4), so a missing binding fails the tests
 * instead of the app. Koin's verify() is JVM-only, so this runs in the Android
 * host tests; the graph is the same on iOS.
 */
class AppModulesTest {

    @Test
    fun appModules_wholeGraph_resolvesEveryDefinition() {
        val graph = module { includes(appModules(apiBaseUrl = "http://test-server", authService = FakeAuthService(), settingsPath = "/test/settings.preferences_pb", languageNames = FakeLanguageNames(), appLanguage = FakeAppLanguage(), numberFormat = FakeNumberFormat())) }

        graph.verify(
            // HttpClient is built by createHttpClient(), not from its constructor.
            extraTypes = listOf(HttpClientEngine::class, HttpClientConfig::class),
            // The recipe id comes from the destination, through parametersOf.
            injections = injectedParameters(
                definition<RecipeDetailViewModel>(String::class),
                definition<RecipeFormViewModel>(String::class),
            ),
        )
    }
}
