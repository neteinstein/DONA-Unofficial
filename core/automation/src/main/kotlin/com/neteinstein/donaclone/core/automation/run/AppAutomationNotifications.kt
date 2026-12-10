package com.neteinstein.donaclone.core.automation.run

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ForegroundInfo
import com.neteinstein.donaclone.core.automation.Permissions
import com.neteinstein.donaclone.core.automation.R
import com.neteinstein.donaclone.core.model.AppAutomation

/**
 * The quiet notifications that tell the user an app automation ran (or why it couldn't), and the
 * louder one an automation that asks first puts its question in.
 */
class AppAutomationNotifications(
    private val context: Context,
) {
    fun ensureChannel() {
        val results =
            NotificationChannel(CHANNEL_ID, "App automations", NotificationManager.IMPORTANCE_LOW).apply {
                description = "When an automation on this phone runs, or can't reach your house"
            }
        // High importance: a question nobody notices is an automation that never runs.
        val questions =
            NotificationChannel(QUESTION_CHANNEL_ID, "Automation questions", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "When an automation asks before it runs"
            }
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(results, questions))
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

    /**
     * Asks whether to run [automation] now, with a yes and a no on the notification itself (see
     * [AppAutomationAnswerReceiver]). False when the phone doesn't let the app notify, or the
     * user turned off just the questions, in which case nobody was asked and nothing will run.
     * An earlier question for the same automation still waiting is replaced, and one nobody
     * answers goes away by itself: a yes to "close the blinds?" hours later is unlikely to be
     * what's wanted then. Tapping the notification rather than an answer opens the app and
     * leaves the question up.
     */
    @SuppressLint("MissingPermission") // Checked by canNotify() first.
    fun ask(automation: AppAutomation): Boolean {
        if (!canNotify()) return false
        ensureChannel()
        val manager = NotificationManagerCompat.from(context)
        if (manager.getNotificationChannel(QUESTION_CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        val count = automation.actions.size
        val text = "${if (count == 1) "1 action" else "$count actions"} for ${automation.houseName}. Nothing is sent unless you say yes."
        val yes =
            NotificationCompat.Action
                .Builder(0, "Yes, run it", answerIntent(automation.id, AppAutomationAnswerReceiver.ACTION_RUN))
                // Opening blinds or a gate from a locked phone left on a table shouldn't be possible.
                .setAuthenticationRequired(true)
                .build()
        val notification =
            NotificationCompat
                .Builder(context, QUESTION_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_app_automation)
                .setContentTitle("Run “${automation.name}”?")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(openAppIntent())
                .setAutoCancel(false)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setTimeoutAfter(QUESTION_TIMEOUT_MILLIS)
                .addAction(yes)
                .addAction(0, "Not now", answerIntent(automation.id, AppAutomationAnswerReceiver.ACTION_DISMISS))
                .build()
        manager.notify(questionId(automation.id), notification)
        return true
    }

    /** Takes [automationId]'s question down, once it's answered. */
    fun dismissQuestion(automationId: Long) = NotificationManagerCompat.from(context).cancel(questionId(automationId))

    private fun questionId(automationId: Long): Int = QUESTION_NOTIFICATION_BASE + automationId.toInt()

    private fun answerIntent(
        automationId: Long,
        action: String,
    ): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AppAutomationAnswerReceiver::class.java)
                .setAction(action)
                // The data URI is what makes each automation's answer a separate PendingIntent.
                .setData(Uri.parse("dona-app-automation://answer/$automationId"))
                .putExtra(AppAutomationAnswerReceiver.EXTRA_AUTOMATION_ID, automationId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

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
        const val QUESTION_CHANNEL_ID = "app_automation_questions"
        const val FOREGROUND_NOTIFICATION_ID = 40_999
        const val RESULT_NOTIFICATION_BASE = 41_000

        // Far enough from the results' ids that the two never meet, however many automations.
        const val QUESTION_NOTIFICATION_BASE = 1_041_000
        const val QUESTION_TIMEOUT_MILLIS = 6 * 60 * 60 * 1_000L
    }
}
