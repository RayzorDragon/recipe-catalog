package io.github.rayzordragon.recipecatalog

import android.app.Application
import io.github.rayzordragon.recipecatalog.platform.AndroidAppLanguage
import io.github.rayzordragon.recipecatalog.platform.AuthService
import io.github.rayzordragon.recipecatalog.platform.FirebaseAuthService

/** Holds what must live as long as the process, so every activity gets the same instance. */
class RecipeCatalogApplication : Application() {

    val authService: AuthService by lazy {
        FirebaseAuthService(this, webClientId = getString(R.string.default_web_client_id))
    }

    val appLanguage: AndroidAppLanguage by lazy { AndroidAppLanguage(this) }

    override fun onCreate() {
        super.onCreate()
        // Created now so it sees the first activity resume.
        authService
    }
}
