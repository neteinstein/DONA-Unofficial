package com.neteinstein.donaclone.core.automation.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.neteinstein.donaclone.core.automation.run.RunAppAutomationWorker
import com.neteinstein.donaclone.core.automation.runAsync
import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.domain.usecase.GetAppAutomationUseCase
import kotlinx.coroutines.CoroutineScope
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.qualifier.named

/** A sunrise, sunset or clock-time alarm going off: run the automation, and set the next alarm. */
class TriggerAlarmReceiver :
    BroadcastReceiver(),
    KoinComponent {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val automationId = intent.getLongExtra(EXTRA_AUTOMATION_ID, -1)
        if (automationId < 0) return
        RunAppAutomationWorker.enqueue(context, automationId)

        val getAppAutomation: GetAppAutomationUseCase = get()
        val scheduler: TriggerAlarmScheduler = get()
        val clock: Clock = get()
        runAsync(get<CoroutineScope>(named("applicationScope"))) {
            val automation = getAppAutomation(automationId) ?: return@runAsync
            if (!automation.enabled || !TriggerAlarmScheduler.isTimed(automation.trigger)) return@runAsync
            // A minute on, so this same occurrence isn't picked again.
            scheduler.schedule(automationId, automation.trigger, afterMillis = clock.nowMillis() + 60_000)
        }
    }

    companion object {
        const val EXTRA_AUTOMATION_ID = "automationId"
    }
}
