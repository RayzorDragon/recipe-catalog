package io.github.rayzordragon.recipecatalog.translations

import kotlin.test.Test
import kotlin.test.assertEquals

class EnglishStringsTest {

    @Test
    fun parse_stringsAndPlurals_readsEachTextWithItsNote() {
        val xml = """
            <resources>
                <!-- Button. -->
                <string name="retry">Retry</string>
                <!-- Cups
                     after an amount. -->
                <plurals name="cup">
                    <item quantity="one">cup</item>
                    <item quantity="other">cups</item>
                </plurals>
            </resources>
        """.trimIndent()

        val strings = EnglishStrings.parse(xml, "recipes")

        assertEquals(
            listOf(
                EnglishString("recipes", "retry", null, "Retry", "Button."),
                EnglishString("recipes", "cup", "one", "cup", "Cups after an amount."),
                EnglishString("recipes", "cup", "other", "cups", "Cups after an amount."),
            ),
            strings,
        )
        assertEquals(listOf("recipes/retry", "recipes/cup#one", "recipes/cup#other"), strings.map { it.id })
    }

    @Test
    fun parse_sectionCommentOrNoComment_leavesTheNoteEmpty() {
        val xml = """
            <resources>
                <!-- Recipe list (RC-1) -->

                <string name="first">First</string>
                <string name="second">Second</string>
            </resources>
        """.trimIndent()

        val strings = EnglishStrings.parse(xml, "recipes")

        assertEquals(listOf(null, null), strings.map { it.note })
    }
}
