package io.github.rayzordragon.recipecatalog.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import platform.Foundation.NSLocale

/** Checks the decimal mark really comes from the platform's locale data (RC-67 AC1). */
class IosNumberFormatTest {

    @Test
    fun format_regionsWithAPoint_writesAPoint() {
        val phones = listOf("en_US", "es_PR", "es_US", "es_MX", "en_PH", "fil_PH")

        val texts = phones.map { IosNumberFormat { NSLocale(it) }.format(1.5) }

        assertEquals(phones.map { "1.5" }, texts)
    }

    @Test
    fun format_regionsWithAComma_writesAComma() {
        val phones = listOf("es_ES", "en_ES", "es_CO", "es_AR", "de_DE")

        val texts = phones.map { IosNumberFormat { NSLocale(it) }.format(1.5) }

        assertEquals(phones.map { "1,5" }, texts)
    }

    @Test
    fun format_wholeLongAndLargeNumbers_keepsThemShort() {
        val numbers = listOf(2.0, 0.333, 1.255, 1500.0)

        val texts = numbers.map(IosNumberFormat { NSLocale("en_US") }::format)

        assertEquals(listOf("2", "0.33", "1.26", "1500"), texts)
    }

    @Test
    fun format_regionWithOtherDigits_writesDigitsThatCanBeTypedBack() {
        val text = IosNumberFormat { NSLocale("ar_EG") }.format(1.5)

        assertEquals("1.5", text)
    }

    @Test
    fun thousandsMark_regions_isTheOneTheyUse() {
        val phones = listOf("en_US", "es_PR", "es_MX", "en_PH", "es_ES", "es_AR", "de_DE")

        val marks = phones.map { IosNumberFormat { NSLocale(it) }.thousandsMark }

        assertEquals(listOf<Char?>(',', ',', ',', ',', '.', '.', '.'), marks)
    }

    @Test
    fun thousandsMark_regionWithOtherDigits_isTheOneForDigitsTypedBack() {
        val mark = IosNumberFormat { NSLocale("ar_EG") }.thousandsMark

        assertEquals(',', mark)
    }
}
