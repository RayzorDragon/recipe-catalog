package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import io.github.rayzordragon.recipecatalog.testing.AtTextScale
import io.github.rayzordragon.recipecatalog.testing.LARGEST_SUPPORTED_TEXT_SCALE
import io.github.rayzordragon.recipecatalog.RECIPE_LANGUAGES
import io.github.rayzordragon.recipecatalog.testing.ScreenTest
import io.github.rayzordragon.recipecatalog.testing.assertNoTextCutOff
import io.github.rayzordragon.recipecatalog.testing.FakeLanguageNames
import io.github.rayzordragon.recipecatalog.platform.LanguageLabel
import io.github.rayzordragon.recipecatalog.platform.label
import io.github.rayzordragon.recipecatalog.platform.recipeLanguages
import io.github.rayzordragon.recipecatalog.testing.setContentInLongerText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.getString
import recipecatalog.app.designsystem.generated.resources.Res
import recipecatalog.app.designsystem.generated.resources.language_field_label
import recipecatalog.app.designsystem.generated.resources.language_search_label
import recipecatalog.app.designsystem.generated.resources.language_search_no_results
import recipecatalog.app.designsystem.generated.resources.language_unknown

@OptIn(ExperimentalTestApi::class)
class LanguagePickerTest : ScreenTest() {

    private val names = FakeLanguageNames(appLanguage = "en-US")
    private val languages = names.recipeLanguages()
    private val spanish = LanguageLabel("es", "Español", "Spanish")

    @Test
    fun languageField_spanishSelected_showsBothNamesAndNoCode() = runComposeUiTest {
        setContent { LanguageField(selected = spanish, languages = languages, onSelect = {}) }

        onNodeWithText(getString(Res.string.language_field_label)).assertIsDisplayed()
        onNodeWithText("Español / Spanish").assertIsDisplayed()
        assertNoCodeShown()
    }

    @Test
    fun languageField_tapped_listsEveryLanguageByNameWithItsAppName() = runComposeUiTest {
        setContent { LanguageField(selected = spanish, languages = languages, onSelect = {}) }

        onNodeWithText("Español / Spanish").performClick()

        listOf("English", "Español", "Filipino", "Français", "Português (Brasil)").forEach {
            onNodeWithText(it).assertIsDisplayed()
        }
        listOf("Spanish", "French", "Portuguese (Brazil)").forEach { onNodeWithText(it).assertIsDisplayed() }
        assertNoCodeShown()
    }

    @Test
    fun languageField_nameTapped_savesItsCode() = runComposeUiTest {
        val picked = mutableListOf<String>()
        setContent { LanguageField(selected = spanish, languages = languages, onSelect = { picked += it }) }
        onNodeWithText("Español / Spanish").performClick()

        onNodeWithText("Português (Brasil)").performClick()

        assertEquals(listOf("pt-BR"), picked)
    }

    @Test
    fun languageField_languageNotOffered_showsItsNameAndCanBeChanged() = runComposeUiTest {
        val german = names.label("de")
        val picked = mutableListOf<String>()
        setContent { LanguageField(selected = german, languages = languages, onSelect = { picked += it }) }
        onNodeWithText("Deutsch / German").assertIsDisplayed().performClick()

        onNodeWithText("English").performClick()

        assertEquals(listOf("en"), picked)
    }

    @Test
    fun languageField_phoneKnowsNoName_showsUnknownLanguage() = runComposeUiTest {
        setContent { LanguageField(selected = null, languages = languages, onSelect = {}) }

        onNodeWithText(getString(Res.string.language_unknown)).assertIsDisplayed()
    }

    @Test
    fun languageList_searchInAppLanguage_showsOnlyMatches() = runComposeUiTest {
        setContent { LanguageList(languages = languages, selectedTag = "en", onSelect = {}) }

        onNode(hasSetTextAction()).performTextInput("span")

        onNodeWithText("Español").assertIsDisplayed()
        onNodeWithText("Français").assertDoesNotExist()
        onNodeWithText("English").assertDoesNotExist()
    }

    @Test
    fun languageList_searchInTheLanguageItself_showsOnlyMatches() = runComposeUiTest {
        setContent { LanguageList(languages = languages, selectedTag = "en", onSelect = {}) }

        onNode(hasSetTextAction()).performTextInput("portu")

        onNodeWithText("Português (Brasil)").assertIsDisplayed()
        onNodeWithText("Español").assertDoesNotExist()
    }

    @Test
    fun languageList_searchWithNoMatch_saysSo() = runComposeUiTest {
        setContent { LanguageList(languages = languages, selectedTag = "en", onSelect = {}) }

        onNode(hasSetTextAction()).performTextInput("Klingon")

        onNodeWithText(getString(Res.string.language_search_no_results, "Klingon")).assertIsDisplayed()
    }

    @Test
    fun languageList_selectedLanguage_isMarkedSelected() = runComposeUiTest {
        setContent { LanguageList(languages = languages, selectedTag = "fr", onSelect = {}) }

        val selected = onAllNodes(isSelected()).fetchSemanticsNodes()

        assertEquals(1, selected.size, "only one language should be selected")
        onNode(isSelected()).assert(hasText("Français"))
    }

    @Test
    fun languageList_textAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                RecipeCatalogTheme { LanguageList(languages = languages, selectedTag = "pt-BR", onSelect = {}) }
            }
        }

        assertNoTextCutOff()
    }

    @Test
    fun languageField_textAt200Percent_cutsNoTextOff() = runComposeUiTest {
        setContent {
            AtTextScale(LARGEST_SUPPORTED_TEXT_SCALE) {
                RecipeCatalogTheme { LanguageField(selected = names.label("pt-BR"), languages = languages, onSelect = {}) }
            }
        }

        assertNoTextCutOff()
    }

    /** No language code may appear as text or be read aloud (AC1, AC6). */
    private fun ComposeUiTest.assertNoCodeShown() {
        val codes = RECIPE_LANGUAGES.toSet() + "de"
        val shown = onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { node ->
                node.config.getOrElseNullable(SemanticsProperties.Text) { null }.orEmpty().map { it.text } +
                    node.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }.orEmpty()
            }
        val words = shown.flatMap { it.split(' ', '/', ',', '(', ')') }.filter { it.isNotBlank() }
        assertTrue(words.none { it in codes }, "a language code is shown or spoken: $shown")
    }

    // Longer text, as in a translation (RC-70).

    @Test
    fun languageField_longerText_textFits() = runComposeUiTest {
        var selected by mutableStateOf<LanguageLabel?>(names.label("pt-BR"))

        val screen = setContentInLongerText { LanguageField(selected, languages = languages, onSelect = {}) }

        listOf(names.label("pt-BR"), null).forEach {
            selected = it
            screen.assertTextFits()
        }
    }

    @Test
    fun languageList_nothingFoundInLongerText_textFits() = runComposeUiTest {
        val screen = setContentInLongerText { LanguageList(languages = languages, selectedTag = "fr", onSelect = {}) }

        onNodeWithText(getString(Res.string.language_search_label)).performTextInput("Klingon")

        screen.assertTextFits()
    }
}
