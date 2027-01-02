package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A recipe as exchanged between the server and the apps.
 *
 * The content is structured: ingredients, steps, servings and so on (epic
 * RC-12). The MVP's free-form [body] is retired (RC-23).
 */
@Serializable
data class Recipe(
    val id: String,
    val title: String,
    /**
     * Always empty. The MVP's free-form text, kept only so apps from before
     * RC-23, which require the field, can still read recipes. The server keeps
     * the old text in its database and never sends it.
     */
    val body: String = "",
    /** In the order they're listed in the recipe. */
    val ingredients: List<Ingredient> = emptyList(),
    /**
     * The instructions, one string per step, in order. [validate] requires at
     * least one.
     */
    val steps: List<String> = emptyList(),
    /** Tips and variations, in the author's words. Null when there are none. */
    val notes: String? = null,
    /**
     * The language the recipe is written in, as a BCP 47 tag such as `en` or
     * `pt-BR` ([validate] checks the form). Translations (RC-17) treat this as
     * the original language, so it never changes when a translation is added.
     */
    val language: String = DEFAULT_LANGUAGE,
    /**
     * The other languages the server has the recipe's text in, as BCP 47 tags
     * in alphabetical order (RC-74). The server fills this in when reading and
     * ignores it when saving: translations are stored apart. See
     * [availableLanguages] for all of them.
     */
    val translationLanguages: List<String> = emptyList(),
    /** Where the recipe came from, for credit. Null when it's the cook's own. */
    val source: RecipeSource? = null,
    /**
     * How many people it serves, a whole number above 0. [validate] requires
     * it. Scaling (RC-26) starts from this number.
     */
    val servings: Int? = null,
    /** What the recipe makes, such as "1 loaf" or "24 cookies". Sent as `yield`. */
    @SerialName("yield")
    val yieldLabel: String? = null,
    /**
     * [yieldLabel] as an amount and an item, so a scaled recipe can say "2
     * pies" (RC-118). Null when the yield is only free text, such as "2-3
     * dozen". Apps from before RC-118 don't know it and show [yieldLabel],
     * which [validate] therefore requires too.
     */
    val yieldParts: YieldParts? = null,
    /**
     * Special equipment the recipe needs, such as "stand mixer" or "8-inch
     * springform pan", in the order listed. Only what a standard kitchen
     * doesn't have; empty when it needs nothing special. Saved recipes have
     * no duplicates: see [withDistinctEquipment].
     */
    val equipment: List<String> = emptyList(),
    /** Hands-on preparation time in whole minutes, or null when not given. */
    val prepMinutes: Int? = null,
    /** Time on the heat or in the oven in whole minutes, or null when not given. */
    val cookMinutes: Int? = null,
    /**
     * The whole time from start to finish in minutes, when it's more than prep
     * plus cook, such as resting or overnight chilling. Null to use the sum:
     * see [totalTimeMinutes].
     */
    val totalMinutes: Int? = null,
    /**
     * Words to find the recipe by, such as "dessert" or "weeknight". Saved
     * recipes have each tag once, trimmed, lower-case and in alphabetical
     * order: see [withNormalizedTags].
     */
    val tags: List<String> = emptyList(),
    /**
     * The [DietaryLabel.code]s the cook gave the recipe, such as `vegan`
     * (RC-31). Nothing checks them against the ingredients when saving: the
     * app warns about [labelConflicts], and the cook decides. Saved recipes
     * have each once, in the list's order.
     */
    val dietaryLabels: List<String> = emptyList(),
    /**
     * The recipe's photos in order (RC-29): the first is the cover, the rest
     * the gallery. The server fills this in when reading and ignores it when
     * saving: photos are uploaded apart from the recipe.
     */
    val images: List<RecipeImage> = emptyList(),
    /**
     * Recipes that go with this one, such as a sauce for a roast, picked by
     * the author and in their order (RC-117). Not tied to an ingredient, and
     * kept apart from [usedIn]: a recipe can be in both. [validate] rejects
     * the recipe itself and duplicates. Only the ids are saved; the server
     * fills in the titles when reading.
     */
    val relatedRecipes: List<RecipeReference> = emptyList(),
    /**
     * The recipes with an ingredient made from this one ([Ingredient.recipeId]),
     * each once, in the order they were added. The server fills this in when
     * reading and ignores it when saving: it follows from the other recipes.
     */
    val usedIn: List<RecipeReference> = emptyList(),
    /**
     * Which save of the recipe this is: 1 when added, one more on each edit
     * (RC-46). The server sets it. An edit sends the version it started from,
     * and the server refuses it (409) if the recipe has been saved since.
     */
    val version: Int = 1,
    /**
     * The recipe's latest version when this is an older one (RC-120), read
     * with `GET /recipes/{id}?version=n`; null when this is the latest. The
     * server fills this in when reading and ignores it when saving.
     */
    val newerVersion: Int? = null,
    /**
     * The older versions that can be read, the newest first (RC-120). The
     * server fills this in for the owner's `GET /recipes/{id}` only, and
     * ignores it when saving.
     */
    val olderVersions: List<Int> = emptyList(),
    /**
     * True when the user who asked may edit the recipe: they sent a sign-in
     * token and own it (RC-46). The server fills this in for `GET /recipes/{id}`
     * and the answers to writes, and ignores it when saving.
     */
    val canEdit: Boolean = false,
    /**
     * True when the server can translate this recipe for someone who asks
     * (RC-76): it has a translator, and the recipe isn't too long for it.
     * Translations it already has can be read either way. Filled in for
     * `GET /recipes/{id}` only, and ignored when saving.
     */
    val canTranslate: Boolean = false,
    /**
     * The name the recipe's owner chose to show others ([DisplayName], RC-129).
     * Null when they haven't set one or the recipe has no owner. The server
     * fills this in for `GET /recipes/{id}` and the answers to writes, not in
     * the list, and ignores it when saving. Not the same as [source]'s author,
     * who may be anyone.
     */
    val ownerName: String? = null,
    /**
     * The recipe this one was copied from (RC-43), or null when it isn't a
     * copy. Set when the copy is made; the server fills it in where it does
     * [ownerName] and ignores it when saving, so an edit can't remove it.
     */
    val adaptedFrom: AdaptedFrom? = null,
    /**
     * The last day the recipe is there, such as `2027-01-31`, when its owner
     * removed it while other people's recipes link to it (RC-40). Null when it
     * stays. The server fills this in when reading and ignores it when saving.
     */
    val removalDate: String? = null,
    /**
     * True when other people's recipes link to this one, so deleting it gives
     * them 30 days' notice first (RC-54). The server fills this in for the
     * owner's `GET /recipes/{id}` only, and ignores it when saving.
     */
    val usedByOthers: Boolean = false,
) {
    companion object {
        /** The language of recipes written before [language] existed. */
        const val DEFAULT_LANGUAGE = "en"
    }
}

/** Every language the recipe can be read in, each once: its own [Recipe.language] first, then its translations (RC-74). */
fun Recipe.availableLanguages(): List<String> = (listOf(language) + translationLanguages).distinct()

/**
 * How long the recipe takes from start to finish, in minutes: [Recipe.totalMinutes]
 * when given, otherwise prep plus cook (RC-27). Null when the recipe has no times.
 */
fun Recipe.totalTimeMinutes(): Int? =
    totalMinutes ?: if (prepMinutes == null && cookMinutes == null) null else (prepMinutes ?: 0) + (cookMinutes ?: 0)

/**
 * This recipe with each piece of equipment trimmed and listed once. Two items
 * are the same when they match ignoring case and surrounding spaces; the first
 * one's spelling is kept, in its place. The server applies this before saving
 * (RC-22).
 */
fun Recipe.withDistinctEquipment(): Recipe =
    copy(equipment = equipment.map { it.trim() }.distinctBy { it.lowercase() })

/** A tag as it's stored and matched: trimmed and lower-case, so "Dessert " is "dessert" (RC-28). */
fun normalizeTag(tag: String): String = tag.trim().lowercase()

/** This recipe with each tag normalized ([normalizeTag]), listed once, in alphabetical order. */
fun Recipe.withNormalizedTags(): Recipe =
    copy(tags = tags.map(::normalizeTag).distinct().sorted())

/** This recipe with each ingredient's allergens and its own dietary labels listed once, in their lists' order (RC-31). */
fun Recipe.withOrderedAllergensAndLabels(): Recipe = copy(
    ingredients = ingredients.map { it.copy(allergens = it.allergens.inAllergenOrder()) },
    dietaryLabels = dietaryLabels.inLabelOrder(),
)

/**
 * This recipe as the server stores it: equipment listed once
 * ([withDistinctEquipment]), tags normalized ([withNormalizedTags]), and
 * allergens and dietary labels in order ([withOrderedAllergensAndLabels]).
 */
fun Recipe.normalized(): Recipe = withDistinctEquipment().withNormalizedTags().withOrderedAllergensAndLabels()

/**
 * What a recipe makes, as an amount and an item (RC-118): 1 and "pie", "pies".
 * Either form can be missing when nobody gave it, but not both.
 */
@Serializable
data class YieldParts(
    val amount: Double,
    /** The item's name for one or less: "pie". */
    val singular: String? = null,
    /** The item's name for more than one: "pies". */
    val plural: String? = null,
)

/** Another recipe, named by its [id] and [title], e.g. in [Recipe.usedIn] or [Recipe.relatedRecipes]. */
@Serializable
data class RecipeReference(val id: String, val title: String)

/**
 * Tells someone that a recipe theirs are made from is going away (RC-40).
 * `GET /me/removal-notices` lists them, for as long as their recipes link to it.
 */
@Serializable
data class RemovalNotice(
    /** The recipe that goes away: someone else's. */
    val recipe: RecipeReference,
    /** Its [Recipe.removalDate]. */
    val removalDate: String,
    /** The person's own recipes that link to it, by title. */
    val usedBy: List<RecipeReference>,
)

/** Credit for the recipe another one was copied from ([Recipe.adaptedFrom], RC-43). */
@Serializable
data class AdaptedFrom(
    /** The original's title when it was copied. */
    val title: String,
    /** The original, or null once it's deleted. */
    val recipeId: String? = null,
    /**
     * The name the original's owner shows others now ([DisplayName]). Null
     * when they show none, the original had no owner, or [formerMember].
     */
    val author: String? = null,
    /** True once the original's owner has deleted their account. */
    val formerMember: Boolean = false,
)

/** Credit for a recipe taken from elsewhere: a book, site or person. Any part may be missing. */
@Serializable
data class RecipeSource(
    /** The book, site or publication, e.g. "Salt, Fat, Acid, Heat". */
    val name: String? = null,
    val author: String? = null,
    /** A web page for the recipe; [validate] allows only http and https. */
    val url: String? = null,
)
