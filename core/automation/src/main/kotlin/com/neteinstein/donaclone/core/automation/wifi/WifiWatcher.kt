package com.neteinstein.donaclone.core.automation.wifi

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppTrigger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Gets [WifiStateTracker] checked whenever the Wi-Fi may have changed:
 * - a network callback with a PendingIntent, which Android delivers when a Wi-Fi network comes up
 *   even if the app isn't running (it has no such thing for one going away);
 * - while the app process is alive, an ordinary callback that also hears networks being lost;
 * - a 15-minute WorkManager check as the backstop for disconnects with the app closed.
 */
class WifiWatcher(
    private val context: Context,
    private val tracker: WifiStateTracker,
    private val scope: CoroutineScope,
) {
    private val connectivityManager by lazy { context.getSystemService(ConnectivityManager::class.java) }
    private val inProcessCallbackRegistered = AtomicBoolean(false)

    fun sync(automations: List<AppAutomation>): Boolean {
        val needed = automations.any { it.enabled && it.trigger is AppTrigger.Wifi }
        runCatching { connectivityManager.unregisterNetworkCallback(pendingIntent()) }
        if (!needed) {
            WifiCheckWorker.cancelPeriodic(context)
            return true
        }
        WifiCheckWorker.schedulePeriodic(context)
        return runCatching { connectivityManager.registerNetworkCallback(wifiRequest(), pendingIntent()) }
            .onFailure { Timber.w(it, "Registering the Wi-Fi callback failed") }
            .isSuccess
    }

    /** For as long as this process lives. Cheap, so registered whether or not any Wi-Fi
     * automation exists: the tracker also needs a starting point before the first one is made. */
    fun registerInProcessCallback() {
        if (!inProcessCallbackRegistered.compareAndSet(false, true)) return
        runCatching {
            connectivityManager.registerNetworkCallback(
                wifiRequest(),
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) = checkSoon()

                    override fun onLost(network: Network) = checkSoon()
                },
            )
        }.onFailure { Timber.w(it, "Registering the in-process Wi-Fi callback failed") }
    }

    private fun checkSoon() {
        scope.launch {
            // Give the connection a moment to finish, so the network's name is readable.
            delay(2_000)
            tracker.check()
        }
    }

    private fun wifiRequest(): NetworkRequest =
        NetworkRequest
            .Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()

    // Mutable: Android adds the network that came up to the intent.
    private fun pendingIntent(): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, WifiChangeReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
}
