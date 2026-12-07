package com.neteinstein.donaclone.core.automation.geofence

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.neteinstein.donaclone.core.automation.Permissions
import com.neteinstein.donaclone.core.automation.await
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.LocationTransition
import timber.log.Timber

/** Registers one Play services geofence per enabled location automation. */
class GeofenceRegistrar(
    private val context: Context,
) {
    private val client by lazy { LocationServices.getGeofencingClient(context) }

    /** Replaces every geofence this app had with [automations]' ones. False when they couldn't
     * all be registered (no permission yet, location off, Play services missing). */
    @SuppressLint("MissingPermission") // Checked just above the call.
    suspend fun sync(automations: List<AppAutomation>): Boolean {
        val geofences =
            automations
                .filter { it.enabled }
                .mapNotNull { automation -> (automation.trigger as? AppTrigger.Location)?.let { geofence(automation.id, it) } }
                .take(MAX_GEOFENCES)

        runCatching { client.removeGeofences(pendingIntent()).await() }
        if (geofences.isEmpty()) return true
        if (!Permissions.hasFineLocation(context)) {
            Timber.w("Not registering %d geofences: no location permission", geofences.size)
            return false
        }
        val request =
            GeofencingRequest
                .Builder()
                // Don't fire just because the phone is already inside (or outside) when this is
                // registered: only an actual crossing counts as arriving or leaving.
                .setInitialTrigger(0)
                .addGeofences(geofences)
                .build()
        return runCatching { client.addGeofences(request, pendingIntent()).await() }
            .onFailure { Timber.w(it, "Registering geofences failed") }
            .isSuccess
    }

    private fun geofence(
        automationId: Long,
        trigger: AppTrigger.Location,
    ): Geofence =
        Geofence
            .Builder()
            .setRequestId(REQUEST_ID_PREFIX + automationId)
            .setCircularRegion(trigger.center.latitude, trigger.center.longitude, trigger.radiusMeters.toFloat())
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setTransitionTypes(
                when (trigger.transition) {
                    LocationTransition.ARRIVE -> Geofence.GEOFENCE_TRANSITION_ENTER
                    LocationTransition.LEAVE -> Geofence.GEOFENCE_TRANSITION_EXIT
                },
            ).build()

    // Mutable: Play services adds the triggering geofences to the intent.
    private fun pendingIntent(): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, GeofenceTransitionReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )

    companion object {
        private const val REQUEST_ID_PREFIX = "app-automation-"

        /** Play services allows 100 per app. */
        private const val MAX_GEOFENCES = 100

        fun automationId(requestId: String): Long? = requestId.removePrefix(REQUEST_ID_PREFIX).toLongOrNull()
    }
}
