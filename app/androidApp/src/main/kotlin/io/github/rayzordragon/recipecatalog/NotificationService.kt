package io.github.rayzordragon.recipecatalog

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import io.github.rayzordragon.recipecatalog.platform.NOTIFICATION_RECIPE_ID_EXTRA
import io.github.rayzordragon.recipecatalog.platform.RECIPE_UPDATES_CHANNEL

/**
 * Shows a notification that arrives while the app is open, as Firebase does
 * itself when it isn't (RC-41). A new token needs nothing here: the app sends
 * the current one whenever it comes to the front (`PushSync`).
 */
class NotificationService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        val text = message.notification ?: return
        val recipeId = message.data[NOTIFICATION_RECIPE_ID_EXTRA] ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val open = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(NOTIFICATION_RECIPE_ID_EXTRA, recipeId)
        // Extras don't tell two pending intents apart, so each notification has a number of its own.
        val number = message.messageId.hashCode()
        val notification = NotificationCompat.Builder(this, RECIPE_UPDATES_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(text.title)
            .setContentText(text.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.body))
            .setContentIntent(PendingIntent.getActivity(this, number, open, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(this).notify(number, notification)
    }
}
