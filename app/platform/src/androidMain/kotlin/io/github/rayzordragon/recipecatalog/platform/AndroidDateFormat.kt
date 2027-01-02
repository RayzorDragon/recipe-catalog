package io.github.rayzordragon.recipecatalog.platform

import android.content.Context
import android.icu.util.TimeZone
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale

/** [DateFormat] from Android's ICU locale data, for the locale [phoneLocale] returns at that moment. */
class AndroidDateFormat(private val phoneLocale: () -> Locale) : DateFormat {

    /** Follows the phone's first language and its region, as [AndroidNumberFormat] does. */
    constructor(context: Context) : this({ firstPhoneLocale(context) })

    override fun format(date: String): String {
        // Read and written in one time zone, so it stays the same day wherever the phone is.
        val day = try {
            SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse(date)
        } catch (_: ParseException) {
            null
        } ?: return date
        return android.icu.text.DateFormat.getInstanceForSkeleton("yMd", phoneLocale())
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(day)
    }
}
