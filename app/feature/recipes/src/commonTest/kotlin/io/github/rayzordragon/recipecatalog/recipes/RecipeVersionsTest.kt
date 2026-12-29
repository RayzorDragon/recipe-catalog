package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.getString
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.ingredient_linked_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_version_number
import recipecatalog.app.feature.recipes.generated.resources.recipe_version_older
import recipecatalog.app.feature.recipes.generated.resources.recipe_version_open_newest
import recipecatalog.app.feature.recipes.generated.resources.recipe_version_open_newest_spoken
import recipecatalog.app.feature.recipes.generated.resources.recipe_version_used
import recipecatalog.app.feature.recipes.generated.resources.recipe_version_used_newer
import recipecatalog.app.feature.recipes.generated.resources.recipe_versions_older

/** Versions of a recipe on the detail screen (RC-120). */
@OptIn(ExperimentalTestApi::class)
class RecipeVersionsTest : ScreenTest() {

    private fun pie(version: Int?, newer: Int? = null) = Recipe(
        "pie",
        "Pie",
        ingredients = listOf(Ingredient("pie crust", recipeId = "crust", recipeVersion = version, newerRecipeVersion = newer)),
        steps = listOf("Bake."),
    )

    private val olderCrust = Recipe("crust", "Pie Crust", steps = listOf("Chill."), version = 2, newerVersion = 3)

    /** What was opened: a recipe id, with a version unless it's the latest. */
    private val opened = mutableListOf<Pair<String, Int?>>()

    private fun ComposeUiTest.show(recipe: Recipe) = setContent {
        RecipeDetailScreen(
            RecipeDetailUiState.Success(recipe),
            onBack = {},
            onOpenRecipe = { opened += it to null },
            onOpenVersion = { id, version -> opened += id to version },
        )
    }

    @Test
    fun ingredient_staysOnAnOlderVersion_saysSoAndOpensThatVersion() = runComposeUiTest {
        show(pie(version = 2, newer = 3))

        onNodeWithContentDescription(getString(Res.string.ingredient_linked_spoken, "pie crust")).performScrollTo().performClick()

        onNodeWithText(getString(Res.string.recipe_version_used_newer, "2")).assertIsDisplayed()
        assertEquals(listOf<Pair<String, Int?>>("crust" to 2), opened)
    }

    @Test
    fun ingredient_newerVersionTapped_opensTheLatest() = runComposeUiTest {
        show(pie(version = 2, newer = 3))

        onNodeWithContentDescription(getString(Res.string.recipe_version_open_newest_spoken, "pie crust"), useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        assertEquals(listOf<Pair<String, Int?>>("crust" to null), opened)
    }

    @Test
    fun ingredient_staysOnTheLatestVersion_saysWhichWithoutOfferingANewerOne() = runComposeUiTest {
        show(pie(version = 3))

        onNodeWithText(getString(Res.string.recipe_version_used, "3")).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_version_open_newest)).assertDoesNotExist()
    }

    @Test
    fun ingredient_followsTheLatest_opensItWithoutAVersionNote() = runComposeUiTest {
        show(pie(version = null))

        onNodeWithContentDescription(getString(Res.string.ingredient_linked_spoken, "pie crust")).performScrollTo().performClick()

        onNodeWithText("Uses version", substring = true).assertDoesNotExist()
        assertEquals(listOf<Pair<String, Int?>>("crust" to null), opened)
    }

    @Test
    fun content_olderVersion_saysSoAndOpensTheNewest() = runComposeUiTest {
        show(olderCrust)

        onNodeWithText(getString(Res.string.recipe_version_open_newest)).performClick()

        onNodeWithText(getString(Res.string.recipe_version_older, "2")).assertIsDisplayed()
        assertEquals(listOf<Pair<String, Int?>>("crust" to null), opened)
    }

    @Test
    fun olderVersions_ownRecipe_listsThemAndOpensTheOneTapped() = runComposeUiTest {
        show(olderCrust.copy(version = 3, newerVersion = null, canEdit = true, olderVersions = listOf(2, 1)))

        onNodeWithText(getString(Res.string.recipe_versions_older)).performScrollTo().performClick()
        onNodeWithText(getString(Res.string.recipe_version_number, "1")).performClick()

        assertEquals(listOf<Pair<String, Int?>>("crust" to 1), opened)
    }

    @Test
    fun olderVersions_noneToShow_hasNoButton() = runComposeUiTest {
        show(pie(version = null))

        onNodeWithText(getString(Res.string.recipe_versions_older)).assertDoesNotExist()
    }

    /** Every version note and button at once. */
    private val everything = pie(version = 2, newer = 3).copy(version = 2, newerVersion = 3, olderVersions = listOf(1))

    @Test
    fun content_versionNotesInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { RecipeDetailScreen(RecipeDetailUiState.Success(everything), onBack = {}) }

        screen.assertTextFits()
    }

    @Test
    fun content_versionNotesAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent { AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeDetailScreen(RecipeDetailUiState.Success(everything), onBack = {}) } }

        assertNoTextCutOff()
    }

    @Test
    fun olderVersions_listInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { OlderVersionsContent(listOf(2, 1), onOpenVersion = {}) }

        screen.assertTextFits()
    }
}
