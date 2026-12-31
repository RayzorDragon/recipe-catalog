package io.github.rayzordragon.recipecatalog.platform

import android.content.Context
import android.content.Intent
import io.github.rayzordragon.recipecatalog.recipeLink

/** [ShareService] for Android. [baseUrl] is where the recipes' web pages are. */
class AndroidShareService(private val context: Context, private val baseUrl: String) : ShareService {

    override fun shareRecipe(recipeId: String, title: String) {
        val link = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, recipeLink(baseUrl, recipeId))
            .putExtra(Intent.EXTRA_SUBJECT, title)
            // The sheet's own preview, on Android 10 and later.
            .putExtra(Intent.EXTRA_TITLE, title)
        context.startActivity(Intent.createChooser(link, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
