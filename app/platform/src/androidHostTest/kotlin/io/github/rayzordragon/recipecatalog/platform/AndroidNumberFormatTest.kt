package io.github.rayzordragon.recipecatalog.platform

import android.app.Application
import android.app.LocaleManager
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Checks the decimal mark really comes from the platform's locale data (RC-67 AC1). */
@RunWith(AndroidJUnit4::class)
class AndroidNumberFormatTest {

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val phoneLocales = LocaleList.getDefault()

    @AfterTest
    fun tearDown() {
        LocaleList.setDefault(phoneLocales)
    }

    @Test
    fun format_regionsWithAPoint_writesAPoint() {
        val phones = listOf("en-US", "es-PR", "es-US", "es-MX", "en-PH", "fil-PH")

        val texts = phones.map { tag -> AndroidNumberFormat { Locale.forLanguageTag(tag) }.format(1.5) }

        assertEquals(phones.map { "1.5" }, texts)
    }

    @Test
    fun format_regionsWithAComma_writesAComma() {
        val phones = listOf("es-ES", "es-CO", "es-AR", "de-DE")

        val texts = phones.map { tag -> AndroidNumberFormat { Locale.forLanguageTag(tag) }.format(1.5) }

        assertEquals(phones.map { "1,5" }, texts)
    }

    @Test
    fun format_wholeLongAndLargeNumbers_keepsThemShort() {
        val numbers = listOf(2.0, 0.333, 1.255, 1500.0)

        val texts = numbers.map(AndroidNumberFormat { Locale.US }::format)

        assertEquals(listOf("2", "0.33", "1.26", "1500"), texts)
    }

    @Test
    fun format_regionWithOtherDigits_writesDigitsThatCanBeTypedBack() {
        val text = AndroidNumberFormat { Locale.forLanguageTag("ar-EG") }.format(1.5)

        assertEquals(1.5, parseTyped(text))
    }

    @Test
    @Config(sdk = [30])
    fun format_appInSpanishOnAPuertoRicanPhone_followsThePhone() {
        RuntimeEnvironment.setQualifiers("es-rPR")
        LocaleList.setDefault(LocaleList.forLanguageTags("es"))

        val text = AndroidNumberFormat(application).format(1.5)

        assertEquals("1.5", text)
    }

    @Test
    @Config(sdk = [33])
    fun format_appLanguageSetInPhoneSettings_followsThePhone() {
        RuntimeEnvironment.setQualifiers("en-rUS")
        application.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags("es")
        LocaleList.setDefault(LocaleList.forLanguageTags("es"))

        val text = AndroidNumberFormat(application).format(1.5)

        assertEquals("1.5", text)
    }

    @Test
    fun thousandsMark_regions_isTheOneTheyUse() {
        val phones = listOf("en-US", "es-PR", "es-MX", "en-PH", "es-ES", "es-AR", "de-DE")

        val marks = phones.map { tag -> AndroidNumberFormat { Locale.forLanguageTag(tag) }.thousandsMark }

        assertEquals(listOf<Char?>(',', ',', ',', ',', '.', '.', '.'), marks)
    }

    @Test
    fun thousandsMark_regionWithOtherDigits_isTheOneForDigitsTypedBack() {
        val mark = AndroidNumberFormat { Locale.forLanguageTag("ar-EG") }.thousandsMark

        assertEquals(',', mark)
    }

    private fun parseTyped(text: String): Double? =
        text.takeIf { typed -> typed.all { it in '0'..'9' || it in ".," } }?.replace(',', '.')?.toDoubleOrNull()
}
