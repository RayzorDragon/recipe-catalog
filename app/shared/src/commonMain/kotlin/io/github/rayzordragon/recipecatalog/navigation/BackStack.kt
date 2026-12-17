package io.github.rayzordragon.recipecatalog.navigation

import androidx.navigation3.runtime.NavKey

/**
 * Shows [key]: pushes it, or, when it's already on the stack, goes back to it
 * by removing everything above it. Linked recipes can lead in a circle (Apple
 * Pie → Pie Crust → "Used in" Apple Pie, RC-30), and each key may be on the
 * stack only once: its saved state and ViewModels are kept by key.
 */
internal fun MutableList<NavKey>.openOrReturnTo(key: NavKey) {
    val existing = indexOf(key)
    if (existing == -1) {
        add(key)
    } else {
        while (lastIndex > existing) removeAt(lastIndex)
    }
}
