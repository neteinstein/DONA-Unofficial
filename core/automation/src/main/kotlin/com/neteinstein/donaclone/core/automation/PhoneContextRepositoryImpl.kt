package com.neteinstein.donaclone.core.automation

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import com.google.android.gms.location.CurrentLocationRequest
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
        return location?.toGeoPoint()
    }

    @SuppressLint("MissingPermission") // Checked first.
    override suspend fun recentLocation(): GeoPoint? {
        if (!Permissions.hasAnyLocation(context)) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        // Hands back the phone's cached fix straight away when it's young enough, and only
        // otherwise asks for a new one: Wi-Fi/cell accuracy is plenty for "is this the house or
        // across town", and it comes in far quicker than GPS.
        val request =
            CurrentLocationRequest
                .Builder()
                .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                .setMaxUpdateAgeMillis(RECENT_MAX_AGE_MILLIS)
                .setDurationMillis(RECENT_TIMEOUT_MILLIS)
                .build()
        val cancellation = CancellationTokenSource()
        val fresh =
            runCatching {
                withTimeoutOrNull(RECENT_TIMEOUT_MILLIS) { client.getCurrentLocation(request, cancellation.token).await() }
            }.onFailure { Timber.w(it, "Getting a recent location failed") }.getOrNull()
        cancellation.cancel()
        val location = fresh ?: runCatching { client.lastLocation.await() }.getOrNull()
        return location?.toGeoPoint()
    }

    override fun currentWifiSsid(): String? = (wifiReader.read() as? WifiReading.Connected)?.ssid

    private fun Location.toGeoPoint() = GeoPoint(latitude, longitude)

    private companion object {
        const val LOCATION_TIMEOUT_MILLIS = 15_000L

        /** How old a cached fix may be and still say where a tap was made. */
        const val RECENT_MAX_AGE_MILLIS = 2 * 60_000L

        /** How long a tap may wait for a new fix before settling for the last known one. */
        const val RECENT_TIMEOUT_MILLIS = 3_000L
    }
}
