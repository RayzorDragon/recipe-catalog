package io.github.rayzordragon.recipecatalog

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import io.github.rayzordragon.recipecatalog.platform.AndroidDateFormat
import io.github.rayzordragon.recipecatalog.platform.AndroidLanguageNames
import io.github.rayzordragon.recipecatalog.platform.AndroidNumberFormat
import io.github.rayzordragon.recipecatalog.platform.AndroidShareService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val requestLocalNetwork =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { showApp() }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        // Android 12 and older only: shows this activity in the language chosen in the app (RC-66).
        (newBase.applicationContext as RecipeCatalogApplication).appLanguage.applyTo(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The launch screen has done its job; it stays up until the app's first frame.
        setTheme(R.style.Theme_RecipeCatalog)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // A new choice shows once the activity is created again, as a phone setting would do it.
        val appLanguage = (application as RecipeCatalogApplication).appLanguage
        val shown = appLanguage.chosen.value
        lifecycleScope.launch {
            appLanguage.chosen.first { it != shown }
            recreate()
        }

        // From a tapped notification (RC-41) or link (OpenLinkActivity); an activity created again has opened it already.
        if (savedInstanceState == null) push.handleIntent(intent)

        // Ask once, before the first request goes out. On recreation (rotation
        // while the dialog is open) the pending result still calls showApp().
        if (savedInstanceState == null && needsLocalNetworkPermission()) {
            requestLocalNetwork.launch(LOCAL_NETWORK_PERMISSION)
        } else {
            showApp()
        }
    }

    /** A notification or link tapped while the app is open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        push.handleIntent(intent)
    }

    private val push get() = (application as RecipeCatalogApplication).push

    private fun showApp() {
        val authService = (application as RecipeCatalogApplication).authService
        // Debug builds launched with the emulator flag only (RC-122); before the UI touches Firebase.
        useAuthEmulatorIfAsked(intent, authService)
        // The settings file lives in the app's private files directory.
        val settingsPath = filesDir.resolve("settings.preferences_pb").absolutePath
        // Not backed up: a few photos would fill up the small backup Android gives an app.
        val draftPhotosPath = noBackupFilesDir.resolve("draft-photos").absolutePath
        setContent {
            App(
                apiBaseUrl = BuildConfig.API_BASE_URL,
                authService = authService,
                settingsPath = settingsPath,
                draftPhotosPath = draftPhotosPath,
                languageNames = AndroidLanguageNames(),
                appLanguage = (application as RecipeCatalogApplication).appLanguage,
                numberFormat = AndroidNumberFormat(applicationContext),
                dateFormat = AndroidDateFormat(applicationContext),
                push = push,
                shareService = AndroidShareService(applicationContext, BuildConfig.SHARE_BASE_URL),
            )
        }
    }

    /**
     * True when this build declares the local network permission (debug builds
     * do, to reach the dev server) and it hasn't been granted yet.
     */
    private fun needsLocalNetworkPermission(): Boolean {
        if (Build.VERSION.SDK_INT < API_LEVEL_LOCAL_NETWORK_PERMISSION) return false
        @Suppress("DEPRECATION") // The flags overload needs API 33; minSdk is 24.
        val requested = packageManager
            .getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions
            .orEmpty()
        return LOCAL_NETWORK_PERMISSION in requested &&
            checkSelfPermission(LOCAL_NETWORK_PERMISSION) != PackageManager.PERMISSION_GRANTED
    }

    private companion object {
        const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

        /** Android 17, where access to private network addresses became a runtime permission. */
        const val API_LEVEL_LOCAL_NETWORK_PERMISSION = 37
    }
}
