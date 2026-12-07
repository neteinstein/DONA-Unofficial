package com.neteinstein.donaclone.core.model

/**
 * An automation that lives on this phone rather than on the hub: the phone itself notices the
 * [trigger] (its own location, the sun, its Wi-Fi) and then sends [actions] to the house's hub,
 * the same way a tap in the app would. The hub has no idea these exist, which is the point: the
 * hub can't know where the phone is.
 *
 * Scoped to one saved house ([houseName]), since that's whose hub the actions go to.
 */
data class AppAutomation(
    val id: Long = 0,
    val houseName: String,
    val name: String,
    val enabled: Boolean = true,
    val trigger: AppTrigger,
    val actions: List<AppAction>,
)

data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
)

sealed interface AppTrigger {
    /** The phone entering ([LocationTransition.ARRIVE]) or leaving ([LocationTransition.LEAVE])
     * a circle of [radiusMeters] around [center], usually the house. */
    data class Location(
        val center: GeoPoint,
        val radiusMeters: Int,
        val transition: LocationTransition,
    ) : AppTrigger

    /** Every day at [event], shifted by [offsetMinutes] (negative is before), as seen from
     * [location] — sunrise and sunset depend on where on Earth the house is. */
    data class Sun(
        val event: SunEvent,
        val offsetMinutes: Int,
        val location: GeoPoint,
    ) : AppTrigger

    /** The phone joining ([WifiTransition.CONNECT]) or dropping ([WifiTransition.DISCONNECT])
     * the Wi-Fi network named [ssid]. */
    data class Wifi(
        val ssid: String,
        val transition: WifiTransition,
    ) : AppTrigger
}

enum class LocationTransition { ARRIVE, LEAVE }

enum class SunEvent { SUNRISE, SUNSET }

enum class WifiTransition { CONNECT, DISCONNECT }

sealed interface AppAction {
    data class RunScene(
        val ambienceId: Int,
        val ambienceName: String,
    ) : AppAction

    /** [deviceName] is only for showing the action back to the user; [command] carries the id. */
    data class ControlDevice(
        val deviceName: String,
        val command: DeviceCommand,
    ) : AppAction
}

/** Smallest and largest circle offered for a location trigger. Below ~100 m the system's
 * geofencing gets unreliable (it's tuned for Wi-Fi/cell positioning, not GPS-only fixes). */
const val MIN_GEOFENCE_RADIUS_METERS = 100
const val MAX_GEOFENCE_RADIUS_METERS = 5_000
