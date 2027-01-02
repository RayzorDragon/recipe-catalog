package io.github.rayzordragon.recipecatalog.platform

import android.app.LocaleManager
import android.content.Context
import android.content.res.Resources
import android.icu.math.BigDecimal
import android.icu.text.DecimalFormatSymbols
import android.os.Build
import java.util.Locale

/** [NumberFormat] from Android's ICU locale data, for the locale [phoneLocale] returns at that moment. */
class AndroidNumberFormat(private val phoneLocale: () -> Locale) : NumberFormat {

    /**
     * Follows the phone's first language and its region. The app's own
     * language (RC-66) is left out: it has no region, so Spanish picked on a
     * phone from Puerto Rico would otherwise write "1,5".
     */
    constructor(context: Context) : this({ firstPhoneLocale(context) })

    override fun format(number: Double): String =
        android.icu.text.NumberFormat.getInstance(latinDigitsLocale()).apply {
            maximumFractionDigits = 2
            isGroupingUsed = false
            roundingMode = BigDecimal.ROUND_HALF_UP
        }.format(number)

    override val thousandsMark: Char
        get() = DecimalFormatSymbols.getInstance(latinDigitsLocale()).groupingSeparator

    /** The phone's locale, writing the digits 0 to 9. */
    private fun latinDigitsLocale(): Locale =
        Locale.Builder().setLocale(phoneLocale()).setUnicodeLocaleKeyword("nu", "latn").build()
}

internal fun firstPhoneLocale(context: Context): Locale {
    // From Android 13 the app's language can replace the phone's in every Configuration.
    val locales = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.getSystemService(LocaleManager::class.java).systemLocales
    } else {
        Resources.getSystem().configuration.locales
    }
    return if (locales.isEmpty) Locale.getDefault() else locales[0]
}
