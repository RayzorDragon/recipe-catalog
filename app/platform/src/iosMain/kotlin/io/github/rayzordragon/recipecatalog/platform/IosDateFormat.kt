package io.github.rayzordragon.recipecatalog.platform

import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSTimeZone
import platform.Foundation.currentLocale
import platform.Foundation.timeZoneForSecondsFromGMT

/** [DateFormat] from `NSDateFormatter`. `currentLocale` has the phone's region. */
class IosDateFormat(private val phoneLocale: () -> NSLocale = { NSLocale.currentLocale }) : DateFormat {

    override fun format(date: String): String {
        // Read and written in one time zone, so it stays the same day wherever the phone is.
        val day = formatter(NSLocale("en_US_POSIX")).apply { dateFormat = "yyyy-MM-dd" }.dateFromString(date) ?: return date
        return formatter(phoneLocale()).apply { setLocalizedDateFormatFromTemplate("yMd") }.stringFromDate(day)
    }

    private fun formatter(inLocale: NSLocale) = NSDateFormatter().apply {
        locale = inLocale
        timeZone = NSTimeZone.timeZoneForSecondsFromGMT(0)
    }
}
