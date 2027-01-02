package io.github.rayzordragon.recipecatalog.platform

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Writes dates in numbers the way the phone does (RC-40): "1/31/2027" in the
 * United States, "31/1/2027" in Spain. Like [NumberFormat] it follows the
 * phone's region, not the app's language, and has no words, so it fits in a
 * sentence in any language. Each platform's entry point passes one in (ADR 1,
 * tier 1); composables read [LocalDateFormat].
 */
interface DateFormat {
    /** [date], as the API sends it ("2027-01-31"). One that can't be read is returned as it is. */
    fun format(date: String): String
}

/** The phone's [DateFormat], provided by `App`. Screens on their own (tests, previews) write "2027-01-31". */
val LocalDateFormat = staticCompositionLocalOf<DateFormat> {
    object : DateFormat {
        override fun format(date: String): String = date
    }
}
