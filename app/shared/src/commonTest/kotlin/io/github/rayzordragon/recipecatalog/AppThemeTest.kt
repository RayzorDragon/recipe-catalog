package io.github.rayzordragon.recipecatalog

import io.github.rayzordragon.recipecatalog.data.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals

class AppThemeTest {

    @Test
    fun isDarkTheme_systemMode_followsThePhone() {
        val results = listOf(true, false).map { isDarkTheme(ThemeMode.SYSTEM, systemDark = it) }

        assertEquals(listOf(true, false), results)
    }

    @Test
    fun isDarkTheme_lightMode_isLightEvenWhenThePhoneIsDark() {
        val dark = isDarkTheme(ThemeMode.LIGHT, systemDark = true)

        assertEquals(false, dark)
    }

    @Test
    fun isDarkTheme_darkMode_isDarkEvenWhenThePhoneIsLight() {
        val dark = isDarkTheme(ThemeMode.DARK, systemDark = false)

        assertEquals(true, dark)
    }
}
