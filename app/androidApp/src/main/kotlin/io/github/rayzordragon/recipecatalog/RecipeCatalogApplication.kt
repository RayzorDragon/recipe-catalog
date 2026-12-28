package io.github.rayzordragon.recipecatalog

import android.app.Application
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import io.github.rayzordragon.recipecatalog.platform.AndroidAppLanguage
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.github.rayzordragon.recipecatalog.platform.FirebaseAuthService
import io.github.rayzordragon.recipecatalog.platform.FirebasePushNotifications
import io.github.rayzordragon.recipecatalog.platform.RECIPE_UPDATES_CHANNEL

/** Holds what must live as long as the process, so every activity gets the same instance. */
class RecipeCatalogApplication : Application() {

    val authService: AuthService by lazy {
        FirebaseAuthService(this, webClientId = getString(R.string.default_web_client_id))
    }

    val appLanguage: AndroidAppLanguage by lazy { AndroidAppLanguage(this) }

    val push: FirebasePushNotifications by lazy { FirebasePushNotifications(this) }

    override fun onCreate() {
        super.onCreate()
        // Created now so they see the first activity resume.
        authService
        push
        createNotificationChannel()
    }

    /** Where Android 8+ puts "Recipe updates" (RC-41). Creating it again only updates its name. */
    private fun createNotificationChannel() {
        val channel = NotificationChannelCompat.Builder(RECIPE_UPDATES_CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName(getString(R.string.notification_channel_recipe_updates))
            .build()
        NotificationManagerCompat.from(this).createNotificationChannel(channel)
    }
}
