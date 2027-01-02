package io.github.rayzordragon.recipecatalog

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A date such as [Recipe.removalDate] as "January 31, 2027", for the server's own text, which is in English until RC-69. */
internal fun englishDate(date: String): String = LocalDate.parse(date).format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH))
