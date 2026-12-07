package com.neteinstein.donaclone.core.automation.run

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ForegroundInfo
import com.neteinstein.donaclone.core.automation.Permissions
import com.neteinstein.donaclone.core.automation.R
import com.neteinstein.donaclone.core.model.AppAutomation

/** The quiet notifications that tell the user an app automation ran (or why it couldn't). */
class AppAutomationNotifications(
    private val context: Context,
) {
    fun ensureChannel() {
        val channel =
            NotificationChannel(CHANNEL_ID, "App automations", NotificationManager.IMPORTANCE_LOW).apply {
                description = "When an automation on this phone runs, or can't reach your house"
            }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Only shown on Android 11, where WorkManager runs urgent work as a foreground service; newer
     * versions run it as an expedited job with nothing on screen. */
    fun foregroundInfo(): ForegroundInfo {
        ensureChannel()
        val notification =
            builder()
                .setContentTitle("Running an automation")
                .setProgress(0, 0, true)
                .build()
        return ForegroundInfo(FOREGROUND_NOTIFICATION_ID, notification)
    }

    /** [failureMessage] null means every action went through. */
    @SuppressLint("MissingPermission") // Checked by canNotify() first.
    fun showResult(
        automation: AppAutomation,
        failureMessage: String?,
    ) {
        if (!canNotify()) return
        ensureChannel()
        val notification =
            if (failureMessage == null) {
                val count = automation.actions.size
                builder()
                    .setContentTitle("Ran “${automation.name}”")
                    .setContentText("${if (count == 1) "1 action" else "$count actions"} sent to ${automation.houseName}")
                    .build()
            } else {
                builder()
                    .setContentTitle("Couldn't run “${automation.name}”")
                    .setContentText(failureMessage)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(failureMessage))
                    .build()
            }
        NotificationManagerCompat.from(context).notify(RESULT_NOTIFICATION_BASE + automation.id.toInt(), notification)
    }

    private fun canNotify(): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || Permissions.has(context, Manifest.permission.POST_NOTIFICATIONS))

    private fun builder(): NotificationCompat.Builder =
        NotificationCompat
            .Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_app_automation)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_STATUS)

    private fun openAppIntent(): PendingIntent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
            PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

    private companion object {
        const val CHANNEL_ID = "app_automations"
        const val FOREGROUND_NOTIFICATION_ID = 40_999
        const val RESULT_NOTIFICATION_BASE = 41_000
    }
}
