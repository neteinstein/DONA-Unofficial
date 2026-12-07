package com.neteinstein.donaclone.feature.ambiences.appautomation

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** What Android currently lets app automations do on this phone. */
data class AppAutomationPermissions(
    /** Foreground location: enough to fill in "use my current location" and read the Wi-Fi name. */
    val location: Boolean,
    /** "Allow all the time": what lets geofences and Wi-Fi checks work with the app closed. */
    val backgroundLocation: Boolean,
    /** Sun triggers on the minute rather than roughly then. Always true before Android 12. */
    val exactAlarms: Boolean,
    val notifications: Boolean,
) {
    companion object {
        fun read(context: Context): AppAutomationPermissions {
            fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            return AppAutomationPermissions(
                location = granted(Manifest.permission.ACCESS_FINE_LOCATION),
                backgroundLocation = granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
                exactAlarms =
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms(),
                notifications =
                    NotificationManagerCompat.from(context).areNotificationsEnabled() &&
                        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(Manifest.permission.POST_NOTIFICATIONS)),
            )
        }
    }
}
