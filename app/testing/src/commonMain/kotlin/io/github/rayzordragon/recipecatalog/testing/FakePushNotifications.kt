package io.github.rayzordragon.recipecatalog.testing

import io.github.rayzordragon.recipecatalog.platform.PushNotifications
import io.github.rayzordragon.recipecatalog.platform.RecipeToOpen

/**
 * A phone that allows notifications or not. Asking turns [isAllowed] into
 * [answer], as the user's reply to the phone's question would.
 */
class FakePushNotifications(var isAllowed: Boolean = false, var answer: Boolean = true) : PushNotifications {
    override val recipeToOpen = RecipeToOpen()

    var currentToken: String? = "phone-token"
    var questions = 0
        private set
    var phoneSettingsOpened = 0
        private set

    /** Runs while the phone's question is open, such as to hold back the answer. */
    var beforeAnswer: suspend () -> Unit = {}

    override suspend fun allowed(): Boolean = isAllowed

    override suspend fun requestPermission() {
        questions++
        beforeAnswer()
        isAllowed = answer
    }

    override suspend fun token(): String? = currentToken

    override fun openPhoneSettings() {
        phoneSettingsOpened++
    }
}
