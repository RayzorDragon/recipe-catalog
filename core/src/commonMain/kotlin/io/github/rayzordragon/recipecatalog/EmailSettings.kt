package io.github.rayzordragon.recipecatalog

import kotlinx.serialization.Serializable

/**
 * The body of `/me/email-settings` (RC-42): which notifications the signed-in
 * user gets by email.
 *
 * @param recipeUpdates whether to email them when someone edits a recipe theirs use.
 * @param address where the emails go, or null when their sign-in has no
 *   verified address, so none can be sent. Only in answers: the server takes it
 *   from the sign-in and ignores one that's sent.
 */
@Serializable
data class EmailSettings(val recipeUpdates: Boolean = false, val address: String? = null)
