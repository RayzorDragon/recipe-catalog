package io.github.rayzordragon.recipecatalog.translations

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TranslationsTest {

    private val title = english("title", "New title")

    @Test
    fun syncedWith_reviewedAndEnglishChanged_keepsTheWordingButFlagsIt() {
        val before = translations(title.id to reviewed("Old title", "Título"))

        val after = before.syncedWith(listOf(title))

        assertEquals(Translation("Old title", "Título", ReviewStatus.ENGLISH_CHANGED), after.strings[title.id])
    }

    @Test
    fun syncedWith_englishChangedBack_isReviewedAgain() {
        val flagged = Translation("New title", "Título", ReviewStatus.ENGLISH_CHANGED, Suggestion("Other title", "Otro"))

        val after = translations(title.id to flagged).syncedWith(listOf(title))

        assertEquals(reviewed("New title", "Título"), after.strings[title.id])
    }

    @Test
    fun syncedWith_stringRemovedFromTheApp_dropsIt() {
        val before = translations("recipes/gone" to reviewed("Gone", "Fuera"))

        val after = before.syncedWith(listOf(title))

        assertTrue(after.strings.isEmpty())
    }

    @Test
    fun toDraft_newChangedAndReviewedStrings_listsOnlyWhatNeedsADraft() {
        val new = english("new", "New")
        val changed = english("changed", "Changed")
        val same = english("same", "Same")
        val reviewed = english("reviewed", "Reviewed")
        val suggested = english("suggested", "Suggested")
        val existing = translations(
            changed.id to unreviewed("Before", "Antes"),
            same.id to unreviewed("Same", "Igual"),
            reviewed.id to reviewed("Reviewed", "Revisado"),
            suggested.id to Translation("Before", "Antes", ReviewStatus.ENGLISH_CHANGED, Suggestion("Suggested", "Sugerido")),
        )

        val todo = existing.toDraft(listOf(new, changed, same, reviewed, suggested))

        assertEquals(listOf(new, changed), todo)
    }

    @Test
    fun save_everyStatus_loadsBackTheSame() {
        val root = Files.createTempDirectory("translations").toFile()
        val original = translations(
            "recipes/a" to unreviewed("A “quote”", "Una “cita”"),
            "recipes/b" to reviewed("B", "Be"),
            "recipes/c" to Translation("C", "Ce", ReviewStatus.ENGLISH_CHANGED, Suggestion("C2", "Ce 2")),
        )

        original.save(root, Language.SPANISH)

        assertEquals(original, Translations.load(root, Language.SPANISH))
        val json = Translations.fileFor(root, Language.SPANISH).readText()
        assertTrue("\"status\": \"needs review\"" in json, json)
        root.deleteRecursively()
    }
}
