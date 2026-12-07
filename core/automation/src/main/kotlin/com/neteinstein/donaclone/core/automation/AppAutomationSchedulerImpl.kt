package com.neteinstein.donaclone.core.automation

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.neteinstein.donaclone.core.automation.alarm.TriggerAlarmScheduler
import com.neteinstein.donaclone.core.automation.geofence.GeofenceRegistrar
import com.neteinstein.donaclone.core.automation.wifi.WifiWatcher
import com.neteinstein.donaclone.core.domain.repository.AppAutomationScheduler
import com.neteinstein.donaclone.core.model.AppAutomation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import java.util.TimeZone

/**
 * Hands the automations to [GeofenceRegistrar], [TriggerAlarmScheduler] and [WifiWatcher].
 *
 * Callers sync freely (every app start, every return to the automations list), so this skips the
 * work when nothing that matters changed since the last successful sync: the automations, the
 * permissions they need, whether location is on, the time zone, the boot (a reboot wipes geofences and alarms)
 * and the app version (so does an update). Re-adding geofences for no reason isn't free: it
 * makes Play services work out afresh whether the phone is inside each one.
 */
class AppAutomationSchedulerImpl(
    private val context: Context,
    private val geofences: GeofenceRegistrar,
    private val alarms: TriggerAlarmScheduler,
    private val wifiWatcher: WifiWatcher,
    private val store: DataStore<Preferences>,
) : AppAutomationScheduler {
    private val mutex = Mutex()

    override suspend fun sync(automations: List<AppAutomation>) {
        mutex.withLock {
            val signature = signature(automations)
            if (store.data.first()[LAST_SYNC_SIGNATURE] == signature) return

            // Each part runs even if an earlier one failed; only a clean sync is remembered, so a
            // failure gets another go at the next sync.
            val geofencesOk = geofences.sync(automations)
            val alarmsOk = alarms.sync(automations)
            val wifiOk = wifiWatcher.sync(automations)
            if (geofencesOk && alarmsOk && wifiOk) {
                store.edit { it[LAST_SYNC_SIGNATURE] = signature }
            } else {
                store.edit { it.remove(LAST_SYNC_SIGNATURE) }
            }
        }
    }

    /** Makes the next [sync] redo everything, for changes the signature can't see. */
    suspend fun forgetLastSync() {
        store.edit { it.remove(LAST_SYNC_SIGNATURE) }
    }

    private fun signature(automations: List<AppAutomation>): String {
        val parts =
            listOf(
                automations.sortedBy { it.id }.joinToString("\n"),
                Permissions.hasFineLocation(context),
                Permissions.hasBackgroundLocation(context),
                Permissions.canScheduleExactAlarms(context),
                Permissions.isLocationEnabled(context),
                // Clock-time alarms are worked out in the phone's zone.
                TimeZone.getDefault().id,
                Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0),
                appLastUpdated(),
            )
        val digest = MessageDigest.getInstance("SHA-256").digest(parts.joinToString("|").toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun appLastUpdated(): Long =
        runCatching {
            val packageManager = context.packageManager
            val info =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(context.packageName, 0)
                }
            info.lastUpdateTime
        }.getOrDefault(0)

    private companion object {
        val LAST_SYNC_SIGNATURE = stringPreferencesKey("last_sync_signature")
    }
}
