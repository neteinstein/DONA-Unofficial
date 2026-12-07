package com.neteinstein.donaclone.core.automation

import android.annotation.SuppressLint
import android.content.Context
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.neteinstein.donaclone.core.automation.wifi.WifiReader
import com.neteinstein.donaclone.core.automation.wifi.WifiReading
import com.neteinstein.donaclone.core.domain.repository.PhoneContextRepository
import com.neteinstein.donaclone.core.model.GeoPoint
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

class PhoneContextRepositoryImpl(
    private val context: Context,
    private val wifiReader: WifiReader,
) : PhoneContextRepository {
    @SuppressLint("MissingPermission") // Checked first.
    override suspend fun currentLocation(): GeoPoint? {
        if (!Permissions.hasAnyLocation(context)) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        val cancellation = CancellationTokenSource()
        val fresh =
            runCatching {
                withTimeoutOrNull(LOCATION_TIMEOUT_MILLIS) {
                    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancellation.token).await()
                }
            }.onFailure { Timber.w(it, "Getting the current location failed") }.getOrNull()
        cancellation.cancel()
        val location = fresh ?: runCatching { client.lastLocation.await() }.getOrNull()
        return location?.let { GeoPoint(it.latitude, it.longitude) }
    }

    override fun currentWifiSsid(): String? = (wifiReader.read() as? WifiReading.Connected)?.ssid

    private companion object {
        const val LOCATION_TIMEOUT_MILLIS = 15_000L
    }
}
