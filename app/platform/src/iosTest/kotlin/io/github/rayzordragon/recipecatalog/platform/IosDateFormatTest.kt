package io.github.rayzordragon.recipecatalog.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import platform.Foundation.NSLocale

/** Checks the order of a date really comes from the platform's locale data (RC-40). */
class IosDateFormatTest {

    @Test
    fun format_regions_writesTheDateTheirWay() {
        val phones = listOf("en_US", "es_ES", "de_DE")

        val texts = phones.map { IosDateFormat { NSLocale(it) }.format("2027-01-31") }

        assertEquals(listOf("1/31/2027", "31/1/2027", "31.1.2027"), texts)
    }

    @Test
    fun format_notADate_returnsItAsItIs() {
        val text = IosDateFormat { NSLocale("en_US") }.format("soon")

        assertEquals("soon", text)
    }
}
