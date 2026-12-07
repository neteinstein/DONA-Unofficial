package com.neteinstein.donaclone.core.automation.geofence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import com.neteinstein.donaclone.core.automation.run.RunAppAutomationWorker
import timber.log.Timber

/** Play services telling us the phone crossed one of [GeofenceRegistrar]'s circles. Each geofence
 * only listens for its own automation's direction, so every one reported here should run. */
class GeofenceTransitionReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) {
            Timber.w("Geofence error: %s", GeofenceStatusCodes.getStatusCodeString(event.errorCode))
            return
        }
        event.triggeringGeofences
            .orEmpty()
            .mapNotNull { GeofenceRegistrar.automationId(it.requestId) }
            .forEach { RunAppAutomationWorker.enqueue(context, it) }
    }
}
