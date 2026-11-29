package dk.schulz.quiettype.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import dk.schulz.quiettype.R

/**
 * Shared notification plumbing for the two services (dictation foreground
 * notification and accessibility ready notification), previously duplicated
 * with per-service copies of the same channel/builder code.
 */

fun Context.ensureNotificationChannel(
    channelId: String,
    nameRes: Int,
    descriptionRes: Int,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = getSystemService(NotificationManager::class.java)
    if (manager.getNotificationChannel(channelId) == null) {
        manager.createNotificationChannel(
            NotificationChannel(
                channelId,
                getString(nameRes),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(descriptionRes)
            },
        )
    }
}

fun Context.buildQuietTypeNotification(
    channelId: String,
    titleRes: Int,
    text: String,
    // When set the notification grows a Stop action, so dictation can be
    // ended from the notification without reaching the overlay.
    stopActionTextRes: Int? = null,
    stopActionIntent: PendingIntent? = null,
    // Discard ends the session and drops the buffer without inserting —
    // the cancel path for tap-to-toggle users, who have no hold gesture.
    discardActionTextRes: Int? = null,
    discardActionIntent: PendingIntent? = null,
): Notification = NotificationCompat.Builder(this, channelId)
    .setSmallIcon(R.drawable.ic_launcher_foreground)
    .setContentTitle(getString(titleRes))
    .setContentText(text)
    .setOngoing(true)
    .setSilent(true)
    .apply {
        if (stopActionTextRes != null && stopActionIntent != null) {
            addAction(0, getString(stopActionTextRes), stopActionIntent)
        }
        if (discardActionTextRes != null && discardActionIntent != null) {
            addAction(0, getString(discardActionTextRes), discardActionIntent)
        }
    }
    .build()
