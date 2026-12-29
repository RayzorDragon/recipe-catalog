package io.github.rayzordragon.recipecatalog.recipes

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import kotlin.math.roundToInt

/**
 * Where the recipe form's fields are, so that it can scroll to the first one
 * the server rejected (RC-127). Fields report their place with
 * [formField]; the first is the highest one, so nothing has to list the
 * fields in the order the form shows them.
 */
internal class FormFieldPlaces {
    /** The scrolling content the fields are in. */
    var content: LayoutCoordinates? = null

    private val places = mutableMapOf<FormField, LayoutCoordinates>()

    fun place(field: FormField, coordinates: LayoutCoordinates) {
        places[field] = coordinates
    }

    /**
     * Scrolls [scroll] to the highest of [fields], with [margin] pixels around
     * it. Doesn't move when all of it shows already. The error is under the
     * field, so of one taller than the form's visible part the end shows.
     */
    suspend fun scrollToFirst(fields: Set<FormField>, scroll: ScrollState, margin: Int) {
        val content = content?.takeIf { it.isAttached } ?: return
        val (top, height) = fields
            .mapNotNull { places[it] }
            .filter { it.isAttached }
            .map { content.localPositionOf(it, Offset.Zero).y.roundToInt() to it.size.height }
            .minByOrNull { (top, _) -> top } ?: return
        val start = top - margin
        val end = top + height + margin
        val target = when {
            end - start > scroll.viewportSize -> end - scroll.viewportSize
            start < scroll.value -> start
            end > scroll.value + scroll.viewportSize -> end - scroll.viewportSize
            else -> return
        }
        scroll.animateScrollTo(target.coerceIn(0, scroll.maxValue))
    }
}

/** The places of the fields of the form being shown; null outside a form, such as in a test of one field. */
internal val LocalFormFieldPlaces = compositionLocalOf<FormFieldPlaces?> { null }

/** Marks what shows [field] and its error, to scroll to when the server rejects it. */
@Composable
internal fun Modifier.formField(field: FormField): Modifier {
    val places = LocalFormFieldPlaces.current ?: return this
    return onPlaced { places.place(field, it) }
}
