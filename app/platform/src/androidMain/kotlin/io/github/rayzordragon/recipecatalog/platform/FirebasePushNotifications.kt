package io.github.rayzordragon.recipecatalog.platform

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.tasks.await
import java.lang.ref.WeakReference
import kotlin.coroutines.cancellation.CancellationException

/** The channel of the "Recipe updates" notifications; the server names it in each message. */
const val RECIPE_UPDATES_CHANNEL = "recipe_updates"

/** The intent extra with the recipe a notification or link opens: the server's data key, which Firebase copies there. */
const val NOTIFICATION_RECIPE_ID_EXTRA = "recipeId"

/**
 * [PushNotifications] for Android. Create one per process, in the
 * `Application`: it follows the resumed activity, which asks for the
 * permission on Android 13+.
 */
class FirebasePushNotifications(private val application: Application) : PushNotifications {

    override val recipeToOpen = RecipeToOpen()

    private val notifications = NotificationManagerCompat.from(application)
    private var resumedActivity = WeakReference<Activity>(null)
    private var question: CompletableDeferred<Unit>? = null

    init {
        application.registerActivityLifecycleCallbacks(ActivityTracker())
    }

    override suspend fun allowed(): Boolean {
        val channelOff = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            notifications.getNotificationChannelCompat(RECIPE_UPDATES_CHANNEL)?.importance == NotificationManagerCompat.IMPORTANCE_NONE
        return notifications.areNotificationsEnabled() && !channelOff
    }

    /** Before Android 13 there is no question: notifications are allowed until turned off in the settings. */
    override suspend fun requestPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || notifications.areNotificationsEnabled()) return
        val activity = resumedActivity.get() as? ComponentActivity ?: return
        val answered = CompletableDeferred<Unit>().also { question = it }
        val launcher = activity.activityResultRegistry.register("notificationPermission", ActivityResultContracts.RequestPermission()) {
            answered.complete(Unit)
        }
        try {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            answered.await()
        } finally {
            launcher.unregister()
            question = null
        }
    }

    override suspend fun token(): String? =
        try {
            FirebaseMessaging.getInstance().token.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Offline, no Google Play services, or a build with the placeholder Firebase config.
            null
        }

    override fun openPhoneSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, application.packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", application.packageName, null))
        }
        application.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /**
     * Opens the recipe of the notification that started the app with [intent],
     * if one did. Call it for each new intent, but not for one Android brings
     * back: an activity created again, or the app opened from Recents.
     */
    fun handleIntent(intent: Intent) {
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        intent.getStringExtra(NOTIFICATION_RECIPE_ID_EXTRA)?.takeIf { it.isNotBlank() }?.let(recipeToOpen::open)
    }

    private inner class ActivityTracker : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            resumedActivity = WeakReference(activity)
        }

        override fun onActivityDestroyed(activity: Activity) {
            if (resumedActivity.get() === activity) resumedActivity = WeakReference(null)
            // Turned while the question was open: its answer goes to an activity that's gone.
            question?.complete(Unit)
        }

        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    }
}
