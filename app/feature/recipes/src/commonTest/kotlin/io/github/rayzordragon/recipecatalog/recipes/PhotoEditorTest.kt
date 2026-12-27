package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.test.FakeImageLoaderEngine
import io.github.rayzordragon.recipecatalog.data.DataError
import io.github.rayzordragon.recipecatalog.data.DraftPhoto
import io.github.rayzordragon.recipecatalog.data.RecipePhoto
import io.github.rayzordragon.recipecatalog.platform.label
import io.github.rayzordragon.recipecatalog.platform.recipeLanguages
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.testing.FakeLanguageNames
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import recipecatalog.app.feature.recipes.generated.resources.Res
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_move_down
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_move_up
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_add
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_camera_blocked
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_choose
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_cover
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_error_network
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_full
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_make_cover_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_remove
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_retry_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_take
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_text_spoken
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photo_uploading
import recipecatalog.app.feature.recipes.generated.resources.new_recipe_photos_left
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The photo rows of the recipe form (RC-50). */
@OptIn(ExperimentalTestApi::class, DelicateCoilApi::class)
class PhotoEditorTest : ScreenTest() {

    private val names = FakeLanguageNames(appLanguage = "en-US")
    private val form = RecipeFormUiState(
        title = "Tomato Soup",
        servings = "4",
        language = names.label("en"),
        languages = names.recipeLanguages(),
        ingredients = listOf(IngredientDraft(key = 0, name = "tomatoes")),
        steps = listOf(StepDraft(key = 0, text = "Simmer.")),
    )
    private val withPhotos = form.copy(
        photos = listOf(PhotoDraft(0, imageId = "a", altText = "Red soup"), PhotoDraft(1, file = "new-file")),
    )

    /** One of everything the section can say. */
    private val everything = withPhotos.copy(
        photos = withPhotos.photos + PhotoDraft(2, file = "other-file"),
        photoUploads = mapOf(1L to PhotoUpload.Failed(DataError.Network), 2L to PhotoUpload.Running),
        photosLeft = true,
        preparingPhotos = 1,
        photoProblem = PhotoProblem.CameraBlocked,
    )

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

    private fun ComposeUiTest.show(
        state: RecipeFormUiState,
        callbacks: PhotoEditorCallbacks = PhotoEditorCallbacks(),
        hasCamera: Boolean = true,
    ) = setContent { RecipeFormScreen(state, onBack = {}, hasCamera = hasCamera, photoCallbacks = callbacks) }

    @Test
    fun content_storedAndNewPhoto_showsBothAndLabelsTheCover() = runComposeUiTest {
        show(withPhotos)

        onNodeWithText(getString(Res.string.new_recipe_photo_cover)).performScrollTo().assertIsDisplayed()
        onNodeWithContentDescription(getString(Res.string.new_recipe_photo_make_cover_spoken, "2")).performScrollTo().assertIsDisplayed()
        waitUntil { requested.size >= 2 }
        assertEquals(setOf(RecipePhoto("a", thumbnail = true), DraftPhoto("new-file")), requested.toSet())
    }

    @Test
    fun content_addPhotoTapped_offersPhotosAndCamera() = runComposeUiTest {
        val taps = mutableListOf<String>()
        show(form, PhotoEditorCallbacks(onChoose = { taps += "choose" }, onTake = { taps += "take" }))
        val add = onNodeWithText(getString(Res.string.new_recipe_photo_add))

        add.performScrollTo().performClick()
        onNodeWithText(getString(Res.string.new_recipe_photo_choose)).performClick()
        add.performClick()
        onNodeWithText(getString(Res.string.new_recipe_photo_take)).performClick()

        assertEquals(listOf("choose", "take"), taps)
    }

    @Test
    fun content_addPhotoTappedWithoutACamera_opensThePhotosRightAway() = runComposeUiTest {
        var chosen = 0
        show(form, PhotoEditorCallbacks(onChoose = { chosen++ }), hasCamera = false)

        onNodeWithText(getString(Res.string.new_recipe_photo_add)).performScrollTo().performClick()

        assertEquals(1, chosen)
    }

    @Test
    fun content_rowButtonsTapped_reportThePhoto() = runComposeUiTest {
        val taps = mutableListOf<Pair<String, Long>>()
        show(
            withPhotos.copy(photoUploads = mapOf(1L to PhotoUpload.Failed(DataError.Network))),
            PhotoEditorCallbacks(
                onRemove = { taps += "remove" to it },
                onMakeCover = { taps += "cover" to it },
                onRetry = { taps += "retry" to it },
            ),
        )

        onNodeWithContentDescription(getString(Res.string.new_recipe_photo_remove, "1")).performScrollTo().performClick()
        onNodeWithContentDescription(getString(Res.string.new_recipe_photo_retry_spoken, "2")).performScrollTo().performClick()
        onNodeWithContentDescription(getString(Res.string.new_recipe_photo_make_cover_spoken, "2")).performScrollTo().performClick()

        assertEquals(listOf("remove" to 0L, "retry" to 1L, "cover" to 1L), taps)
    }

    @Test
    fun content_descriptionTyped_reportsThePhotoAndText() = runComposeUiTest {
        val typed = mutableListOf<Pair<Long, String>>()
        show(withPhotos, PhotoEditorCallbacks(onTextChange = { key, text -> typed += key to text }))

        onNode(hasSetTextAction() and descriptionOf("2")).performScrollTo().performTextInput("Bowl")

        assertEquals(listOf(1L to "Bowl"), typed)
    }

    @Test
    fun content_screenReaderMoveActions_reportTheMove() = runComposeUiTest {
        val moves = mutableListOf<Pair<Int, Int>>()
        show(withPhotos, PhotoEditorCallbacks(onMove = { from, to -> moves += from to to }))
        val moveUp = getString(Res.string.new_recipe_move_up)
        val moveDown = getString(Res.string.new_recipe_move_down)
        val first = onNode(hasSetTextAction() and descriptionOf("1"))
        val second = onNode(hasSetTextAction() and descriptionOf("2"))

        first.performCustomAccessibilityActionWithLabel(moveDown)
        second.performCustomAccessibilityActionWithLabel(moveUp)

        assertEquals(listOf(0 to 1, 1 to 0), moves)
        assertEquals(listOf(moveDown), first.fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label })
    }

    private suspend fun descriptionOf(number: String) = hasText(getString(Res.string.new_recipe_photo_text_spoken, number)) or
        hasContentDescription(getString(Res.string.new_recipe_photo_text_spoken, number))

    @Test
    fun content_someUploadsUnfinished_saysWhatHappenedToEach() = runComposeUiTest {
        show(everything)

        listOf(
            Res.string.new_recipe_photo_error_network,
            Res.string.new_recipe_photo_uploading,
            Res.string.new_recipe_photo_camera_blocked,
        ).forEach { onNodeWithText(getString(it)).performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun content_savedWithoutAllPhotos_scrollsToTheMessage() = runComposeUiTest {
        val manySteps = withPhotos.copy(steps = List(12) { StepDraft(it.toLong(), "Stir.") })
        var state by mutableStateOf(manySteps)
        setContent { RecipeFormScreen(state, onBack = {}) }

        state = manySteps.copy(photosLeft = true)

        onNodeWithText(getString(Res.string.new_recipe_photos_left)).assertIsDisplayed()
    }

    @Test
    fun content_tenPhotos_saysThatsTheMostInsteadOfTheButton() = runComposeUiTest {
        show(form.copy(photos = List(10) { PhotoDraft(it.toLong(), imageId = "$it") }))

        onNodeWithText(getPluralString(Res.plurals.new_recipe_photo_full, 10, "10")).performScrollTo().assertIsDisplayed()
        onNodeWithText(getString(Res.string.new_recipe_photo_add)).assertDoesNotExist()
    }

    @Test
    fun content_saving_photosCantBeRemoved() = runComposeUiTest {
        show(withPhotos.copy(saving = true))

        onNodeWithContentDescription(getString(Res.string.new_recipe_photo_remove, "1")).assertIsNotEnabled()
        onNodeWithText(getString(Res.string.new_recipe_photo_add)).assertIsNotEnabled()
    }

    @Test
    fun content_narrowScreenAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                Box(Modifier.requiredWidth(320.dp)) { RecipeFormScreen(everything, onBack = {}) }
            }
        }

        assertNoTextCutOff()
    }

    @Test
    fun content_photosInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { RecipeFormScreen(everything, onBack = {}) }

        screen.assertTextFits()
    }
}
