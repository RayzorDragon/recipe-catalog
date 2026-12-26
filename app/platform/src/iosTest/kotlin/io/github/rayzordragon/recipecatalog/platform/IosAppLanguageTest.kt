package io.github.rayzordragon.recipecatalog.platform

import platform.Foundation.NSLocale
import platform.Foundation.preferredLanguages
import kotlin.test.Test
import kotlin.test.assertEquals

class IosAppLanguageTest {

    @Test
    fun current_phoneLanguageList_isTheFirst() {
        val current = IosAppLanguage().current()

        assertEquals(NSLocale.preferredLanguages.first(), current)
    }
}
