package io.github.rayzordragon.recipecatalog.platform

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith

/** Checks the order of a date really comes from the platform's locale data (RC-40). */
@RunWith(AndroidJUnit4::class)
class AndroidDateFormatTest {

    private val timeZone = TimeZone.getDefault()

    @AfterTest
    fun tearDown() = TimeZone.setDefault(timeZone)

    @Test
    fun format_regions_writesTheDateTheirWay() {
        val phones = listOf("en-US", "es-ES", "de-DE")

        val texts = phones.map { tag -> AndroidDateFormat { Locale.forLanguageTag(tag) }.format("2027-01-31") }

        assertEquals(listOf("1/31/2027", "31/1/2027", "31.1.2027"), texts)
    }

    @Test
    fun format_phoneFarWestOrEast_staysTheSameDay() {
        val texts = listOf("Pacific/Honolulu", "Pacific/Kiritimati").map { zone ->
            TimeZone.setDefault(TimeZone.getTimeZone(zone))
            AndroidDateFormat { Locale.US }.format("2027-01-31")
        }

        assertEquals(listOf("1/31/2027", "1/31/2027"), texts)
    }

    @Test
    fun format_notADate_returnsItAsItIs() {
        val text = AndroidDateFormat { Locale.US }.format("soon")

        assertEquals("soon", text)
    }
}
