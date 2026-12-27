package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.test.FakeImageLoaderEngine
import io.github.rayzordragon.recipecatalog.Recipe
import io.github.rayzordragon.recipecatalog.RecipeImage
import io.github.rayzordragon.recipecatalog.data.RecipePhoto
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.getString
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.recipe_photo_position
import recipecatalog.app.feature.recipes.generated.resources.recipe_photo_position_spoken

/** Recipe photos in the list and on the recipe's screen (RC-29). */
@OptIn(ExperimentalTestApi::class, DelicateCoilApi::class)
class RecipePhotosTest : ScreenTest() {

    private val recipe = Recipe("a", "Potato Casserole", steps = listOf("Layer and bake."))
    private val photographed = recipe.copy(
        images = listOf(RecipeImage("cover", altText = "Golden crust"), RecipeImage("inside"), RecipeImage("served")),
    )

    /** What the screens asked to load. */
    private val requested = mutableListOf<Any>()

    @BeforeTest
    fun loadPlainColorsInsteadOfPhotos() = SingletonImageLoader.setUnsafe { context ->
        val engine = FakeImageLoaderEngine.Builder()
            .intercept({ requested.add(it) }, ColorImage(Color.Red.toArgb()))
            .build()
        ImageLoader.Builder(context).components { add(engine) }.build()
    }

    @AfterTest
    fun forgetTheLoader() = SingletonImageLoader.reset()

    private fun ComposeUiTest.showDetail(recipe: Recipe) =
        setContent { RecipeDetailScreen(RecipeDetailUiState.Success(recipe), onBack = {}) }

    private fun ComposeUiTest.showList(vararg recipes: Recipe) =
        setContent { RecipeListScreen(RecipeListUiState.Success(recipes.toList()), onRetry = {}, onRecipeClick = {}) }

    @Test
    fun titleInitials_anyTitle_takesTheFirstLettersOfTwoWords() {
        val titles = listOf("Rice", "Pancakes", "Potato Casserole", "slow roasted tomato soup", "Mac & Cheese", " 7  Layer Dip", "(Vegan) Ñoquis", "🍕", "")

        val initials = titles.map(::titleInitials)

        assertEquals(listOf("R", "P", "PC", "SR", "MC", "7L", "VÑ", "", ""), initials)
    }

    @Test
    fun list_recipeWithPhotos_loadsOnlyTheCoversThumbnail() = runComposeUiTest {
        showList(photographed)

        waitUntil { requested.isNotEmpty() }

        assertEquals(listOf<Any>(RecipePhoto("cover", thumbnail = true)), requested)
        onNodeWithContentDescription("Golden crust").assertIsDisplayed()
    }

    @Test
    fun list_withAndWithoutPhoto_rowsLineUp() = runComposeUiTest {
        showList(photographed, recipe.copy(id = "b", title = "Rice"))

        val withPhoto = onNodeWithText("Potato Casserole", useUnmergedTree = true).getBoundsInRoot()
        val without = onNodeWithText("Rice", useUnmergedTree = true).getBoundsInRoot()

        assertEquals(withPhoto.left, without.left)
        assertEquals(withPhoto.height, without.height)
    }

    @Test
    fun list_noPhoto_screenReadersHearOnlyTheTitle() = runComposeUiTest {
        showList(recipe)

        onNodeWithText("Potato Casserole").assertIsDisplayed()
        onNodeWithText("PC", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun detail_recipeWithPhotos_showsTheCoverFirstAndSwipesToTheNext() = runComposeUiTest {
        showDetail(photographed)
        onNodeWithContentDescription("Golden crust").assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_photo_position, "1", "3")).assertIsDisplayed()

        onNode(hasScrollAction() and hasAnyDescendant(hasContentDescription("Golden crust")) and !hasAnyDescendant(hasScrollAction()))
            .performTouchInput { swipeLeft() }

        onNodeWithText(getString(Res.string.recipe_photo_position, "2", "3")).assertIsDisplayed()
        onNodeWithContentDescription(getString(Res.string.recipe_photo_position_spoken, "2", "3")).assertIsDisplayed()
        // The second photo has no description of its own, so it's the title.
        onNodeWithContentDescription("Potato Casserole").assertIsDisplayed()
    }

    @Test
    fun detail_onePhoto_showsNoCounter() = runComposeUiTest {
        showDetail(photographed.copy(images = photographed.images.take(1)))

        onNodeWithContentDescription("Golden crust").assertIsDisplayed()
        onNodeWithText(getString(Res.string.recipe_photo_position, "1", "1")).assertDoesNotExist()
    }

    @Test
    fun detail_noPhotos_loadsNoneAndStartsWithTheRecipe() = runComposeUiTest {
        showDetail(recipe)

        onNodeWithText("Layer and bake.").assertIsDisplayed()
        onNodeWithContentDescription("Potato Casserole").assertDoesNotExist()
        assertEquals(emptyList(), requested)
    }

    @Test
    fun detail_phoneOnItsSide_leavesRoomForTheRecipe() = runComposeUiTest {
        setContent {
            Box(Modifier.requiredSize(width = 800.dp, height = 360.dp)) {
                RecipeDetailScreen(RecipeDetailUiState.Success(photographed), onBack = {})
            }
        }

        val photo = onNodeWithContentDescription("Golden crust").getBoundsInRoot()

        assertTrue(photo.height <= 180.dp, "The photo is ${photo.height} high")
    }

    @Test
    fun detail_photosAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) { RecipeDetailScreen(RecipeDetailUiState.Success(photographed), onBack = {}) }
        }

        onNodeWithText(getString(Res.string.recipe_photo_position, "1", "3")).assertIsDisplayed()
        assertNoTextCutOff()
    }

    @Test
    fun detail_photosInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { RecipeDetailScreen(RecipeDetailUiState.Success(photographed), onBack = {}) }

        screen.assertTextFits()
    }

    @Test
    fun list_photosInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText {
            RecipeListScreen(RecipeListUiState.Success(listOf(photographed, recipe.copy(id = "b"))), onRetry = {}, onRecipeClick = {})
        }

        screen.assertTextFits()
    }
}
