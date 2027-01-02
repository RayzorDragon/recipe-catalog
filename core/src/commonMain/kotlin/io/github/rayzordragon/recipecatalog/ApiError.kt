package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.Serializable

/**
 * The body of the API's 400, 409, 413, 415 and 429 responses (RC-68), and
 * of a 503 with a reason.
 *
 * Codes travel as text, so an app that doesn't know one added later can still
 * read the rest and show [message]. Never rename a code: apps in use know it
 * by its old name.
 *
 * @param code an [ApiErrorCode] name; null only from a server older than RC-68.
 * @param message what went wrong, in English, for codes the app doesn't know.
 * @param errors with [ApiErrorCode.INVALID_RECIPE]: every invalid field. With
 *   [ApiErrorCode.INVALID_REQUEST]: the field that couldn't be used, when that's known.
 * @param current with [ApiErrorCode.EDIT_CONFLICT]: the recipe as it's stored now.
 */
@Serializable
data class ApiError(
    val code: String? = null,
    val message: String = "",
    val errors: List<FieldError> = emptyList(),
    val current: Recipe? = null,
) {
    constructor(code: ApiErrorCode, errors: List<FieldError> = emptyList(), current: Recipe? = null) :
        this(code.name, code.message, errors, current)
}

/** Why the API rejected a whole request. [message] is the English text sent with it. */
enum class ApiErrorCode(val message: String) {
    /** Some of the recipe's fields are invalid; [ApiError.errors] says which. */
    INVALID_RECIPE("Some of the recipe's fields are invalid."),

    /** The body isn't what the route takes: broken JSON, or a value of the wrong type. */
    INVALID_REQUEST("The request couldn't be read."),

    /** The recipe was saved since this edit started; [ApiError.current] is what's stored. */
    EDIT_CONFLICT("This recipe was saved somewhere else after you started editing."),

    /** An uploaded photo is over [MAX_IMAGE_BYTES], or has too many pixels to handle (RC-29). */
    IMAGE_TOO_LARGE("The photo is too large. It can be up to 10 MB and 50 megapixels."),

    /** An uploaded photo is in a format the server doesn't take, or is damaged. */
    UNSUPPORTED_IMAGE("The photo couldn't be read. Use a JPEG or PNG file."),

    /** The recipe already has [MAX_RECIPE_IMAGES] photos. */
    TOO_MANY_IMAGES("The recipe already has 10 photos, the most it can have."),

    /** This user asked for as many new translations as one may in a day (RC-81). */
    DAILY_TRANSLATION_LIMIT("You've reached today's limit for new translations. Try again tomorrow."),

    /** This month's spending on translations reached its limit, so nobody gets new ones (RC-81). */
    TRANSLATIONS_PAUSED("New translations are paused until next month. Recipes that are already translated can still be read."),

    TOO_MANY_REQUESTS("Too many requests. Wait a minute, then try again."),
    ;

    companion object {
        /** The code with this name, or null if this app doesn't know it. */
        fun fromName(name: String): ApiErrorCode? = entries.firstOrNull { it.name == name }
    }
}

/**
 * A problem with one field of what was sent, usually a recipe.
 *
 * @param field its path, e.g. `ingredients[2].unit`.
 * @param message what's wrong, in English, for codes the app doesn't know.
 * @param code a [FieldErrorCode] name; null only from a server older than RC-68.
 */
@Serializable
data class FieldError(val field: String, val message: String, val code: String? = null) {
    constructor(field: String, code: FieldErrorCode, message: String) : this(field, message, code.name)
}

/** What's wrong with a field. The app has its own text for each, in the user's language. */
enum class FieldErrorCode {
    TITLE_REQUIRED,
    INGREDIENT_REQUIRED,
    STEP_REQUIRED,
    STEP_EMPTY,
    SERVINGS_REQUIRED,
    INVALID_SERVINGS,
    YIELD_EMPTY,
    EQUIPMENT_EMPTY,
    TAG_EMPTY,
    INVALID_TIME,
    TOTAL_TIME_TOO_SHORT,
    INVALID_LANGUAGE,
    SOURCE_EMPTY,
    INVALID_SOURCE_URL,
    INGREDIENT_NAME_REQUIRED,
    INVALID_QUANTITY,
    INVALID_UNIT,
    UNIT_NEEDS_QUANTITY,
    LINKED_RECIPE_ID_EMPTY,

    /** The ingredient's linked recipe doesn't exist, such as when it was deleted while the form was open (RC-40). */
    LINKED_RECIPE_MISSING,

    /** The ingredient's linked recipe is waiting to be deleted, so nothing new can link to it (RC-54). */
    LINKED_RECIPE_GOING_AWAY,

    /** The ingredient's linked recipe leads back to the recipe being saved. */
    LINK_LOOP,

    /** The ingredient stays on a version its linked recipe doesn't have, or has no linked recipe (RC-120). */
    INVALID_LINKED_VERSION,
    INVALID_ALLERGEN,
    INVALID_DIETARY_LABEL,
    RELATED_TO_ITSELF,
    RELATED_TWICE,

    // The signed-in user's display name (RC-129).
    DISPLAY_NAME_REQUIRED,
    DISPLAY_NAME_TOO_LONG,

    /** Has a line break or a character that doesn't show: see [displayNameError]. */
    INVALID_DISPLAY_NAME,
    ;

    companion object {
        /** The code with this name, or null if this app doesn't know it. */
        fun fromName(name: String): FieldErrorCode? = entries.firstOrNull { it.name == name }
    }
}
