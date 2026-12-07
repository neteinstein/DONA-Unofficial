package com.neteinstein.donaclone.core.automation.wifi

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.neteinstein.donaclone.core.automation.run.RunAppAutomationWorker
import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.domain.usecase.GetWifiTriggeredAutomationsUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Compares the phone's Wi-Fi now with what it was at the last check (kept on disk, since the app
 * process comes and goes between checks) and runs the Wi-Fi automations a change sets off. Called
 * whenever anything hints the Wi-Fi changed; see [WifiWatcher] for what does.
 */
class WifiStateTracker(
    private val context: Context,
    private val reader: WifiReader,
    private val getWifiTriggeredAutomations: GetWifiTriggeredAutomationsUseCase,
    private val clock: Clock,
    private val store: DataStore<Preferences>,
) {
    private val mutex = Mutex()

    suspend fun check() {
        mutex.withLock {
            val currentSsid =
                when (val reading = reader.read()) {
                    is WifiReading.Connected -> reading.ssid
                    WifiReading.Disconnected -> null
                    WifiReading.Unknown -> return
                }
            val (newState, decision) = WifiTransitionRules.decide(load(), currentSsid, clock.nowMillis())
            save(newState)
            when (decision) {
                WifiDecision.NoChange -> Unit
                WifiDecision.ConfirmLater ->
                    WifiCheckWorker.scheduleConfirmation(context, WifiTransitionRules.DISCONNECT_GRACE_MILLIS + 5_000)
                is WifiDecision.Changed ->
                    getWifiTriggeredAutomations(decision.previousSsid, decision.currentSsid)
                        .forEach { RunAppAutomationWorker.enqueue(context, it.id) }
            }
        }
    }

    private suspend fun load(): WifiState {
        val prefs = store.data.first()
        val confirmed = prefs[CONFIRMED_SSID]
        return WifiState(
            observed = confirmed != null,
            confirmedSsid = confirmed?.ifEmpty { null },
            disconnectedSinceMillis = prefs[DISCONNECTED_SINCE],
        )
    }

    private suspend fun save(state: WifiState) {
        store.edit { prefs ->
            // "" stands for "observed, on no network", so absent can keep meaning "never observed".
            prefs[CONFIRMED_SSID] = state.confirmedSsid.orEmpty()
            val since = state.disconnectedSinceMillis
            if (since == null) prefs.remove(DISCONNECTED_SINCE) else prefs[DISCONNECTED_SINCE] = since
        }
    }

    private companion object {
        val CONFIRMED_SSID = stringPreferencesKey("wifi_confirmed_ssid")
        val DISCONNECTED_SINCE = longPreferencesKey("wifi_disconnected_since")
    }
}
