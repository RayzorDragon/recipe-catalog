package io.github.rayzordragon.recipecatalog

/**
 * The allergens an ingredient can be flagged with (RC-31): the 9 major ones
 * in the US. In the order they're listed on a recipe. The [code] is what's
 * stored and sent; never change one.
 */
enum class Allergen(val code: String) {
    MILK("milk"),
    EGGS("eggs"),
    FISH("fish"),
    SHELLFISH("shellfish"),
    TREE_NUTS("tree-nuts"),
    PEANUTS("peanuts"),
    WHEAT("wheat"),
    SOY("soy"),
    SESAME("sesame"),
    ;

    companion object {
        /** The allergen with this [code], or null if there's none. */
        fun fromCode(code: String): Allergen? = entries.firstOrNull { it.code == code }
    }
}

/**
 * The dietary labels a recipe can have (RC-31), in the order they're listed.
 * [excludes] are the allergens that contradict the label. The [code] is what's
 * stored and sent; never change one.
 */
enum class DietaryLabel(val code: String, val excludes: Set<Allergen>) {
    VEGAN("vegan", setOf(Allergen.MILK, Allergen.EGGS, Allergen.FISH, Allergen.SHELLFISH)),
    VEGETARIAN("vegetarian", setOf(Allergen.FISH, Allergen.SHELLFISH)),
    GLUTEN_FREE("gluten-free", setOf(Allergen.WHEAT)),
    DAIRY_FREE("dairy-free", setOf(Allergen.MILK)),
    NUT_FREE("nut-free", setOf(Allergen.TREE_NUTS, Allergen.PEANUTS)),
    ;

    companion object {
        /** The label with this [code], or null if there's none. */
        fun fromCode(code: String): DietaryLabel? = entries.firstOrNull { it.code == code }
    }
}

/** A [label] that the recipe's ingredients contradict: they contain [allergens]. */
data class LabelConflict(val label: DietaryLabel, val allergens: List<Allergen>)

/**
 * The codes of every allergen in the recipe, each once: its ingredients' own
 * ([Ingredient.allergens]) and those of the recipes they're made from
 * ([Ingredient.linkedAllergens]). Codes this app doesn't know come last, never
 * left out: missing an allergen is worse than showing its code.
 */
fun Recipe.containedAllergens(): List<String> =
    ingredients.flatMap { it.allergens + it.linkedAllergens }.inAllergenOrder()

/** The recipe's dietary labels that its [containedAllergens] contradict, such as vegan with eggs. */
fun Recipe.labelConflicts(): List<LabelConflict> {
    val contained = containedAllergens().mapNotNull(Allergen::fromCode)
    return dietaryLabels.inLabelOrder().mapNotNull(DietaryLabel::fromCode).mapNotNull { label ->
        val against = contained.filter { it in label.excludes }
        if (against.isEmpty()) null else LabelConflict(label, against)
    }
}

/** [Allergen] codes, each once, in the list's order; unknown ones last, in alphabetical order. */
fun Iterable<String>.inAllergenOrder(): List<String> = inOrderOf(Allergen.entries.map { it.code })

/** [DietaryLabel] codes, each once, in the list's order; unknown ones last, in alphabetical order. */
fun Iterable<String>.inLabelOrder(): List<String> = inOrderOf(DietaryLabel.entries.map { it.code })

private fun Iterable<String>.inOrderOf(known: List<String>): List<String> {
    val codes = toSet()
    return known.filter { it in codes } + (codes - known.toSet()).sorted()
}
