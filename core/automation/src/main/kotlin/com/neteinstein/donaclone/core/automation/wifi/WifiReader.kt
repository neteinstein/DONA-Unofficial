package com.neteinstein.donaclone.core.automation.wifi

import android.content.Context
import android.net.wifi.SupplicantState
import android.net.wifi.WifiManager

/** What the phone's Wi-Fi is doing, as far as Android will say. */
sealed interface WifiReading {
    data class Connected(
        val ssid: String,
    ) : WifiReading

    data object Disconnected : WifiReading

    /** Connected, but Android won't name the network (no location permission, or location off).
     * Not the same as disconnected: nothing should fire on this. */
    data object Unknown : WifiReading
}

class WifiReader(
    private val context: Context,
) {
    /**
     * Uses `WifiManager.getConnectionInfo()`, deprecated but still the only way to get the
     * network's name without a live callback: the replacement (`NetworkCapabilities`'
     * transport info) only carries the name inside a `NetworkCallback` registered with
     * location info, which a 15-minute background check or a broadcast doesn't have.
     */
    @Suppress("DEPRECATION")
    fun read(): WifiReading {
        val info = context.getSystemService(WifiManager::class.java)?.connectionInfo ?: return WifiReading.Disconnected
        if (info.supplicantState != SupplicantState.COMPLETED) return WifiReading.Disconnected
        val ssid = info.ssid?.removeSurrounding("\"")
        if (ssid.isNullOrBlank() || ssid == UNKNOWN_SSID) return WifiReading.Unknown
        return WifiReading.Connected(ssid)
    }

    private companion object {
        const val UNKNOWN_SSID = "<unknown ssid>"
    }
}
