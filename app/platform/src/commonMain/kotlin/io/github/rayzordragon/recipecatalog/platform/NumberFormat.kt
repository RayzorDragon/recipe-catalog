package io.github.rayzordragon.recipecatalog.platform

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Writes decimals the way the phone does (RC-67): "1.5" in Puerto Rico and the
 * Philippines, "1,5" in Spain. The mark comes from the platform's own locale
 * formatter and follows the phone's region, not the app's language. Each
 * platform's entry point passes one in (ADR 1, tier 1).
 *
 * ViewModels get it through their constructor; composables read
 * [LocalNumberFormat].
 */
interface NumberFormat {
    /**
     * [number] with up to two decimals, no trailing zeros and no thousands
     * mark ("1500"), in the digits 0 to 9 so it can be typed back in.
     */
    fun format(number: Double): String

    /**
     * The mark the phone puts between thousands (RC-123): the comma of "1,000"
     * in the United States, the point of "1.000" in Spain, or null for none.
     * [format] never writes it, but people type it.
     */
    val thousandsMark: Char?
}

/** The phone's [NumberFormat], provided by `App`. Screens on their own (tests, previews) write "1.5". */
val LocalNumberFormat = staticCompositionLocalOf<NumberFormat> {
    object : NumberFormat {
        override fun format(number: Double): String = number.toString().removeSuffix(".0")
        override val thousandsMark: Char = ','
    }
}
