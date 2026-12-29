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
        val formatter = latinDigitsFormatter().apply {
            maximumFractionDigits = 2u
            usesGroupingSeparator = false
            roundingMode = NSNumberFormatterRoundHalfUp
        }
        return formatter.write(number)
    }

    override val thousandsMark: Char?
        get() = latinDigitsFormatter().groupingSeparator.singleOrNull()

    /** A formatter for the phone's locale that writes the digits 0 to 9. */
    private fun latinDigitsFormatter(): NSNumberFormatter {
        val locale = phoneLocale()
        val formatter = decimalFormatter(locale)
        if (formatter.write(0.0).none { it.isDigit() && it !in '0'..'9' }) return formatter
        // Only regions with other digits: a locale made from an identifier loses the Number Format setting.
        return decimalFormatter(NSLocale(localeIdentifier = locale.localeIdentifier.substringBefore('@') + "@numbers=latn"))
    }

    private fun decimalFormatter(inLocale: NSLocale) = NSNumberFormatter().apply {
        locale = inLocale
        numberStyle = NSNumberFormatterDecimalStyle
    }

    private fun NSNumberFormatter.write(number: Double): String =
        checkNotNull(stringFromNumber(NSNumber(double = number)))
}
