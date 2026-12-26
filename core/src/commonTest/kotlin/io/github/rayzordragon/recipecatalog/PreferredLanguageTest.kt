package io.github.rayzordragon.recipecatalog

import kotlin.test.Test
import kotlin.test.assertEquals

class PreferredLanguageTest {

    @Test
    fun isLanguageTag_languageScriptAndRegion_isTrue() {
        val tags = listOf("en", "fil", "pt-BR", "es-419", "zh-Hant", "zh-Hant-TW")

        val rejected = tags.filterNot(::isLanguageTag)

        assertEquals(emptyList(), rejected)
    }

    @Test
    fun isLanguageTag_anythingElse_isFalse() {
        val tags = listOf("", "Spanish", "ES", "es_PR", "es-pr", "en-US-u-fw-mon", "en\n")

        val accepted = tags.filter(::isLanguageTag)

        assertEquals(emptyList(), accepted)
    }

    @Test
    fun languageTagOf_plainTags_keepsThem() {
        val tags = listOf("en", "es-PR", "zh-Hant-TW")

        val results = tags.map(::languageTagOf)

        assertEquals<List<String?>>(tags, results)
    }

    @Test
    fun languageTagOf_phoneExtensionsAndVariants_dropsThem() {
        val tags = listOf("en-US-u-fw-mon", "ar-u-nu-latn", "ca-ES-valencia")

        val results = tags.map(::languageTagOf)

        assertEquals(listOf<String?>("en-US", "ar", "ca-ES"), results)
    }

    @Test
    fun languageTagOf_noLanguage_isNull() {
        val results = listOf("", "x-klingon", "english").map(::languageTagOf)

        assertEquals(listOf<String?>(null, null, null), results)
    }
}
