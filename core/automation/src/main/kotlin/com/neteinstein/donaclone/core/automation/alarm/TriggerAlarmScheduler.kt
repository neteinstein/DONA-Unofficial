package com.neteinstein.donaclone.core.automation.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.neteinstein.donaclone.core.automation.Permissions
import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.domain.appautomation.TriggerTimes
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppTrigger
import timber.log.Timber

/**
 * One alarm per automation set off at a time of day (sunrise, sunset or a clock time), set for
 * its next occurrence; [TriggerAlarmReceiver] sets the one after when it goes off. Exact (and
 * allowed to wake a dozing phone) when the user lets the app schedule exact alarms; otherwise
 * Android may hold it back a little.
 */
class TriggerAlarmScheduler(
    private val context: Context,
    private val clock: Clock,
) {
    private val alarmManager by lazy { context.getSystemService(AlarmManager::class.java) }

    fun sync(automations: List<AppAutomation>): Boolean =
        automations
            .map { automation ->
                if (automation.enabled && isTimed(automation.trigger)) {
                    schedule(automation.id, automation.trigger, afterMillis = clock.nowMillis())
                } else {
                    cancel(automation.id)
                    true
                }
            }.all { it }

    /** Sets [automationId]'s alarm for the first occurrence of [trigger] after [afterMillis]. */
    fun schedule(
        automationId: Long,
        trigger: AppTrigger,
        afterMillis: Long,
    ): Boolean {
        val at = TriggerTimes.next(trigger, afterMillis, clock.zone())
        if (at == null) {
            Timber.w("Automation %d has no next time for %s", automationId, trigger)
            cancel(automationId)
            return true
        }
        val pendingIntent = pendingIntent(automationId)
        return runCatching {
            if (Permissions.canScheduleExactAlarms(context)) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent)
            }
        }.onFailure { Timber.w(it, "Scheduling the alarm for automation %d failed", automationId) }
            .isSuccess
    }

    private fun cancel(automationId: Long) = alarmManager.cancel(pendingIntent(automationId))

    private fun pendingIntent(automationId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, TriggerAlarmReceiver::class.java)
                // The data URI is what makes each automation's alarm a separate PendingIntent.
                .setData(Uri.parse("dona-app-automation://alarm/$automationId"))
                .putExtra(TriggerAlarmReceiver.EXTRA_AUTOMATION_ID, automationId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        /** Whether [trigger] goes off at a time of day, and so needs an alarm. */
        fun isTimed(trigger: AppTrigger): Boolean = trigger is AppTrigger.Sun || trigger is AppTrigger.Time
    }
}
