package com.neteinstein.donaclone.core.model

/**
 * A configured DPU/hub connection profile. Mirrors the original app's `Home` Room entity
 * (one row per site the phone knows about) so multi-house setups keep working the same way.
 */
data class House(
    val name: String,
    val dns: String? = null,
    val secureDns: Boolean = true,
    val localIp: String? = null,
    val secureLocalIp: Boolean = false,
    val username: String = "",
    val password: String = "",
    val stayConnected: Boolean = true,
    val notificationId: String? = null,
    val codeOnDisarmAlarm: Boolean = false,
    /** Where the house is, saved from the phone's location while standing there. Null until the
     * user sets it. With it (and location access), a tap made far from the house is double-checked
     * before it's sent; see [FarFromHouse]. */
    val location: GeoPoint? = null,
)

/**
 * The phone being [distanceMeters] from the house named [houseName]: far enough that a tap there
 * is more likely a pocket or a slip than someone at home, so the app asks before sending it.
 */
data class FarFromHouse(
    val houseName: String,
    val distanceMeters: Int,
)

/** A hub announcement received in reply to a LAN `domobroadcast` discovery probe. */
data class DiscoveredHouse(
    val mac: String,
    val ip: String,
    val gateway: String?,
    val subnetMask: String?,
    val dhcp: Boolean,
    val hubType: HubType,
    val serialNumber: String?,
    val hardwareVersion: String?,
    val firmwareVersion: String?,
)

enum class HubType {
    DPU,
    D815,
    D808,
    WIFI_SHUTTER,
    WIFI_LIGHT,
    WIFI_OUTLET,
    UNKNOWN,
}
