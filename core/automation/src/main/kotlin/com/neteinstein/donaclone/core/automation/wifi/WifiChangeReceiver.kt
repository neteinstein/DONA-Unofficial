package com.neteinstein.donaclone.core.automation.wifi

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.neteinstein.donaclone.core.automation.runAsync
import kotlinx.coroutines.CoroutineScope
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.qualifier.named

/** Android telling us a Wi-Fi network came up (see [WifiWatcher.sync]), even with the app closed. */
class WifiChangeReceiver :
    BroadcastReceiver(),
    KoinComponent {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val tracker: WifiStateTracker = get()
        runAsync(get<CoroutineScope>(named("applicationScope"))) { tracker.check() }
    }
}
