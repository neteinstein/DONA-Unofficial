package com.neteinstein.donaclone.core.automation.sun

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.neteinstein.donaclone.core.automation.Permissions
import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.domain.sun.SunCalculator
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppTrigger
import timber.log.Timber

/**
 * One alarm per sunrise/sunset automation, set for its next occurrence; [SunAlarmReceiver] sets
 * the one after when it goes off. Exact (and allowed to wake a dozing phone) when the user lets
 * the app schedule exact alarms; otherwise Android may hold it back a little.
 */
class SunAlarmScheduler(
    private val context: Context,
    private val clock: Clock,
) {
    private val alarmManager by lazy { context.getSystemService(AlarmManager::class.java) }

    fun sync(automations: List<AppAutomation>): Boolean =
        automations
            .map { automation ->
                val trigger = automation.trigger as? AppTrigger.Sun
                if (automation.enabled && trigger != null) {
                    schedule(automation.id, trigger, afterMillis = clock.nowMillis())
                } else {
                    cancel(automation.id)
                    true
                }
            }.all { it }

    /** Sets [automationId]'s alarm for the first occurrence after [afterMillis]. */
    fun schedule(
        automationId: Long,
        trigger: AppTrigger.Sun,
        afterMillis: Long,
    ): Boolean {
        val at = SunCalculator.next(trigger.event, trigger.location, trigger.offsetMinutes, afterMillis)
        if (at == null) {
            Timber.w("No %s within a year at %s", trigger.event, trigger.location)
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
        }.onFailure { Timber.w(it, "Scheduling the sun alarm for automation %d failed", automationId) }
            .isSuccess
    }

    private fun cancel(automationId: Long) = alarmManager.cancel(pendingIntent(automationId))

    private fun pendingIntent(automationId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, SunAlarmReceiver::class.java)
                // The data URI is what makes each automation's alarm a separate PendingIntent.
                .setData(Uri.parse("dona-app-automation://sun/$automationId"))
                .putExtra(SunAlarmReceiver.EXTRA_AUTOMATION_ID, automationId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
