package com.neteinstein.donaclone.core.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.neteinstein.donaclone.core.domain.usecase.SyncAppAutomationsUseCase
import kotlinx.coroutines.CoroutineScope
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.qualifier.named

/** Puts geofences and alarms back after a reboot or an app update (both wipe them), and re-works
 * sun alarms out when the clock, the time zone or the exact-alarm permission changes. */
class AppAutomationRescheduleReceiver :
    BroadcastReceiver(),
    KoinComponent {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val syncAppAutomations: SyncAppAutomationsUseCase = get()
        val clockChanged = intent.action == Intent.ACTION_TIME_CHANGED || intent.action == Intent.ACTION_TIMEZONE_CHANGED
        runAsync(get<CoroutineScope>(named("applicationScope"))) {
            // Neither clock change shows up in the scheduler's change check, so force it.
            if (clockChanged) get<AppAutomationSchedulerImpl>().forgetLastSync()
            syncAppAutomations()
        }
    }
}
