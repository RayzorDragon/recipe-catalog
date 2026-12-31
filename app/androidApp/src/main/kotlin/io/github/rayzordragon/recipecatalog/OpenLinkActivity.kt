package io.github.rayzordragon.recipecatalog

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import io.github.rayzordragon.recipecatalog.navigation.recipeIdInLink
import io.github.rayzordragon.recipecatalog.platform.NOTIFICATION_RECIPE_ID_EXTRA

/**
 * Hands a tapped recipe link (RC-44) to the app and is gone before anything
 * shows. Android starts it inside the app the link was in; [MainActivity]
 * there would be a second copy of the app, so this brings the one there is
 * to the front, the same way a tapped notification does.
 */
class OpenLinkActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        // Without a recipe in the link the app just opens.
        intent.dataString?.let(::recipeIdInLink)?.let { app.putExtra(NOTIFICATION_RECIPE_ID_EXTRA, it) }
        startActivity(app)
        finish()
    }
}
