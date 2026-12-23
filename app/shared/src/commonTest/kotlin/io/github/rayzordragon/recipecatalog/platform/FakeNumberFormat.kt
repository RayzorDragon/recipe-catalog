package io.github.rayzordragon.recipecatalog.platform

/** Writes decimals with [decimalMark]: a comma stands for a phone from Spain. */
class FakeNumberFormat(private val decimalMark: Char = '.') : NumberFormat {
    override fun format(number: Double): String = number.toString().removeSuffix(".0").replace('.', decimalMark)
}
