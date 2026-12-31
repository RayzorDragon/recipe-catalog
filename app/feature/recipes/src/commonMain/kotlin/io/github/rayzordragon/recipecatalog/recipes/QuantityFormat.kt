package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.DisplayQuantity
import io.github.rayzordragon.recipecatalog.platform.NumberFormat
import io.github.rayzordragon.recipecatalog.text

/** The visible text, with decimals as the phone writes them (RC-67). */
fun DisplayQuantity.text(numbers: NumberFormat): String = text(numbers::format)
