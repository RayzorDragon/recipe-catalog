package io.github.rayzordragon.recipecatalog.recipes

import io.github.rayzordragon.recipecatalog.Allergen
import io.github.rayzordragon.recipecatalog.DietaryLabel

/**
 * The allergens an ingredient with this English [name] usually has (RC-52):
 * milk for "butter", but none for "cocoa butter". Like the word forms in
 * `EnglishForms.kt` they only make a suggestion, which the cook has to
 * confirm, so they needn't know every ingredient. In the list's order.
 */
fun suggestAllergens(name: String): List<Allergen> {
    val words = name.lowercase().map { if (it.isLetter()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }
    val found = mutableSetOf<Allergen>()
    // The last word that was only called milk or flour: in "vegan cream cheese" neither word is.
    var substitute = -1
    words.forEachIndexed { index, word ->
        val allergen = allergenOf(word) ?: return@forEachIndexed
        val before = words.getOrNull(index - 1)
        val after = words.getOrNull(index + 1)
        val isSubstitute = before in SUBSTITUTES[allergen].orEmpty() || (allergen == Allergen.MILK && index > 0 && substitute == index - 1)
        if (isSubstitute) substitute = index
        if (!isSubstitute && after !in OTHER_FOODS[word.singular()].orEmpty()) found += allergen
    }
    val text = words.joinToString(" ", prefix = " ", postfix = " ")
    PHRASES.forEach { (phrase, allergens) -> if (" $phrase " in text) found += allergens }
    FREE_FROM.forEach { (phrase, allergens) -> if (" $phrase " in text) found -= allergens }
    return found.sorted()
}

/** True when [languageTag] is English, the only language the form makes suggestions in. */
internal fun isEnglish(languageTag: String): Boolean = languageTag.substringBefore('-').equals("en", ignoreCase = true)

private fun allergenOf(word: String): Allergen? = ALLERGEN_BY_WORD[word] ?: ALLERGEN_BY_WORD[word.singular()]

private fun String.singular(): String = englishSingular(this).ifEmpty { this }

/** Singular words that name one allergen by themselves. */
private val ALLERGEN_BY_WORD: Map<String, Allergen> = mapOf(
    Allergen.MILK to "milk butter buttermilk cream creme crème cheese yogurt yoghurt ghee whey casein kefir leche parmesan " +
        "parmigiano pecorino mozzarella cheddar feta ricotta mascarpone gruyere gruyère brie gouda halloumi paneer " +
        "gorgonzola provolone",
    Allergen.EGGS to "egg mayonnaise mayo meringue aioli",
    Allergen.FISH to "fish salmon tuna cod anchovy sardine halibut tilapia trout haddock mackerel herring snapper bass " +
        "swordfish catfish monkfish flounder worcestershire",
    Allergen.SHELLFISH to "shellfish shrimp prawn crab lobster crayfish crawfish langoustine scallop clam mussel oyster",
    Allergen.TREE_NUTS to "nut almond walnut pecan cashew pistachio hazelnut macadamia marzipan praline frangipane",
    Allergen.PEANUTS to "peanut groundnut",
    Allergen.WHEAT to "wheat flour bread breadcrumb panko pasta spaghetti macaroni penne linguine fettuccine lasagna orzo " +
        "noodle ramen udon couscous semolina bulgur farro spelt durum seitan cracker pita naan baguette brioche bagel " +
        "croissant pastry phyllo filo dough",
    Allergen.SOY to "soy soya soybean tofu tempeh edamame miso tamari shoyu natto",
    Allergen.SESAME to "sesame tahini hummus halva",
).flatMap { (allergen, words) -> words.split(' ').map { it to allergen } }.toMap()

/** Words that, right before one of the allergen's words, say it's made of something else: "oat milk", "rice noodles". */
private val SUBSTITUTES: Map<Allergen, Set<String>> = mapOf(
    Allergen.MILK to "almond cashew hazelnut macadamia peanut nut soy soya coconut oat rice hemp pea cocoa cacao shea apple pumpkin " +
        "sunflower seed",
    Allergen.WHEAT to "almond cashew hazelnut chestnut coconut oat rice corn maize masa potato tapioca cassava plantain banana " +
        "buckwheat sorghum millet quinoa teff chickpea gram lentil bean soy soya glass shirataki zucchini",
    Allergen.TREE_NUTS to "corn tiger soy",
).mapValues { (_, words) -> words.split(' ').toSet() }

/** Words that, right after this one, make it another food: "butter beans", "oyster mushrooms". */
private val OTHER_FOODS: Map<String, Set<String>> = mapOf(
    "butter" to setOf("bean", "beans", "lettuce"),
    "cream" to setOf("soda"),
    "crab" to setOf("apple", "apples"),
    "oyster" to setOf("mushroom", "mushrooms", "cracker", "crackers"),
)

/** Allergens that only words together name. */
private val PHRASES: Map<String, Set<Allergen>> = mapOf(
    "half and half" to setOf(Allergen.MILK),
    "soy sauce" to setOf(Allergen.SOY, Allergen.WHEAT),
    "pie crust" to setOf(Allergen.WHEAT),
)

/** Allergens that words together rule out: "gluten-free flour", "vegan mayonnaise". */
private val FREE_FROM: Map<String, Set<Allergen>> = mapOf(
    "vegan" to DietaryLabel.VEGAN.excludes,
    "plant based" to DietaryLabel.VEGAN.excludes,
    "vegetarian" to DietaryLabel.VEGETARIAN.excludes,
    "gluten free" to DietaryLabel.GLUTEN_FREE.excludes,
    "wheat free" to DietaryLabel.GLUTEN_FREE.excludes,
    "dairy free" to DietaryLabel.DAIRY_FREE.excludes,
    "nut free" to DietaryLabel.NUT_FREE.excludes,
    "cream of tartar" to setOf(Allergen.MILK),
    "egg free" to setOf(Allergen.EGGS),
    "soy free" to setOf(Allergen.SOY),
)
