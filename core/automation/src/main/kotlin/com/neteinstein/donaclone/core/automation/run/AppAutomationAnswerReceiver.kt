package com.neteinstein.donaclone.core.automation.run

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/**
 * The user answering an automation's question from its notification (see
 * [AppAutomationNotifications.ask]): yes queues the run, this time without asking; no just takes
 * the question down.
 */
class AppAutomationAnswerReceiver :
    BroadcastReceiver(),
    KoinComponent {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val automationId = intent.getLongExtra(EXTRA_AUTOMATION_ID, -1)
        if (automationId < 0) return
        get<AppAutomationNotifications>().dismissQuestion(automationId)
        if (intent.action == ACTION_RUN) RunAppAutomationWorker.enqueue(context, automationId, confirmed = true)
    }

    companion object {
        const val ACTION_RUN = "com.neteinstein.donaclone.core.automation.action.RUN"
        const val ACTION_DISMISS = "com.neteinstein.donaclone.core.automation.action.DISMISS"
        const val EXTRA_AUTOMATION_ID = "automationId"
    }
}
