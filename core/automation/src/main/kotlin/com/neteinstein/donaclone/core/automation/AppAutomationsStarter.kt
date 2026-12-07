package com.neteinstein.donaclone.core.automation

import com.neteinstein.donaclone.core.automation.run.AppAutomationNotifications
import com.neteinstein.donaclone.core.automation.wifi.WifiStateTracker
import com.neteinstein.donaclone.core.automation.wifi.WifiWatcher
import com.neteinstein.donaclone.core.domain.usecase.SyncAppAutomationsUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean

/** Called once per app process from the Application class: makes sure what the system watches is
 * current, and starts listening to Wi-Fi changes for as long as the process lives. */
class AppAutomationsStarter(
    private val scope: CoroutineScope,
    private val notifications: AppAutomationNotifications,
    private val syncAppAutomations: SyncAppAutomationsUseCase,
    private val wifiWatcher: WifiWatcher,
    private val wifiTracker: WifiStateTracker,
) {
    private val started = AtomicBoolean(false)

    fun start() {
        if (!started.compareAndSet(false, true)) return
        notifications.ensureChannel()
        wifiWatcher.registerInProcessCallback()
        scope.launch {
            runCatching { syncAppAutomations() }.onFailure { Timber.w(it, "Syncing app automations failed") }
            runCatching { wifiTracker.check() }.onFailure { Timber.w(it, "Wi-Fi check failed") }
        }
    }
}
