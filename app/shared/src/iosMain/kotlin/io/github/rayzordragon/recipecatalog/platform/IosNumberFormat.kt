package io.github.rayzordragon.recipecatalog.platform

import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.NSNumberFormatterRoundHalfUp
import platform.Foundation.currentLocale
import platform.Foundation.localeIdentifier

/**
 * [NumberFormat] from `NSNumberFormatter`. `currentLocale` has the phone's
 * region and the Number Format chosen in Settings.
 */
class IosNumberFormat(private val phoneLocale: () -> NSLocale = { NSLocale.currentLocale }) : NumberFormat {

    override fun format(number: Double): String {
        val locale = phoneLocale()
        val text = format(number, locale)
        if (text.none { it.isDigit() && it !in '0'..'9' }) return text
        // Only regions with other digits: a locale made from an identifier loses the Number Format setting.
        return format(number, NSLocale(localeIdentifier = locale.localeIdentifier.substringBefore('@') + "@numbers=latn"))
    }

    private fun format(number: Double, inLocale: NSLocale): String {
        val formatter = NSNumberFormatter().apply {
            locale = inLocale
            numberStyle = NSNumberFormatterDecimalStyle
            maximumFractionDigits = 2u
            usesGroupingSeparator = false
            roundingMode = NSNumberFormatterRoundHalfUp
        }
        return checkNotNull(formatter.stringFromNumber(NSNumber(double = number)))
    }
}
