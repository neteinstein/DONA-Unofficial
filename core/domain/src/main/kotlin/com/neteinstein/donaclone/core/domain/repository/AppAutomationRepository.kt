package com.neteinstein.donaclone.core.domain.repository

import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.GeoPoint
import kotlinx.coroutines.flow.Flow

/** The phone-side automations (see [AppAutomation]), stored on this phone only. */
interface AppAutomationRepository {
    fun observeAutomations(houseName: String): Flow<List<AppAutomation>>

    /** Every house's automations: the phone watches for all of them, not just the open house's. */
    suspend fun getAllAutomations(): List<AppAutomation>

    suspend fun getAutomation(id: Long): AppAutomation?

    /** Inserts when [AppAutomation.id] is 0, replaces otherwise. Returns the stored id. */
    suspend fun saveAutomation(automation: AppAutomation): Long

    suspend fun deleteAutomation(id: Long)

    suspend fun deleteAutomationsForHouse(houseName: String)

    suspend fun setEnabled(
        id: Long,
        enabled: Boolean,
    )
}

/**
 * Hands app automations' triggers to the system: geofences for location triggers, alarms for
 * sunrise/sunset, and Wi-Fi watching. The system then wakes the app when one fires, even when it
 * isn't running.
 */
interface AppAutomationScheduler {
    /** Makes what the system watches match [automations] exactly: registers the enabled ones and
     * drops anything left over from ones that were disabled, changed or deleted. */
    suspend fun sync(automations: List<AppAutomation>)
}

/** What the phone itself knows right now, for filling in a trigger from where the user stands. */
interface PhoneContextRepository {
    /** A fresh fix, or null when location is off or the permission isn't granted. */
    suspend fun currentLocation(): GeoPoint?

    /** Roughly where the phone is, without keeping a tap waiting: the fix the phone already has
     * when it's recent, else a quick coarse one, else the last known one however old. Null when
     * location is off, the permission isn't granted, or the phone has no fix at all. */
    suspend fun recentLocation(): GeoPoint?

    /** The Wi-Fi network the phone is on, or null when it isn't on one (or may not say which). */
    fun currentWifiSsid(): String?
}
