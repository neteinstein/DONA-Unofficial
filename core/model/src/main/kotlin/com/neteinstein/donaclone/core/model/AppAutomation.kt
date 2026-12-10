package com.neteinstein.donaclone.core.model

import java.time.DayOfWeek
import java.time.MonthDay

/**
 * An automation that lives on this phone rather than on the hub: the phone itself notices the
 * [trigger] (its own location, the sun, its Wi-Fi) and then sends [actions] to the house's hub,
 * the same way a tap in the app would. The hub has no idea these exist, which is the point: the
 * hub can't know where the phone is.
 *
 * When the trigger fires, every one of [conditions] must hold as well (it's dark, the phone is at
 * home, the kitchen light is off, ...) or nothing is sent: the trigger says *when* to look, the
 * conditions say whether to act.
 *
 * With [askFirst], a trigger whose conditions all hold doesn't send anything yet: the phone asks
 * its user (a notification with a yes and a no) and only sends the actions on a yes.
 *
 * Scoped to one saved house ([houseName]), since that's whose hub the actions go to.
 */
data class AppAutomation(
    val id: Long = 0,
    val houseName: String,
    val name: String,
    val enabled: Boolean = true,
    val trigger: AppTrigger,
    val conditions: List<AppCondition> = emptyList(),
    val actions: List<AppAction>,
    val askFirst: Boolean = false,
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

    /** At [time] on the phone's clock, on [days] (every day when empty). */
    data class Time(
        val time: TimeOfDay,
        val days: Set<DayOfWeek> = emptySet(),
    ) : AppTrigger
}

/** A time on the clock, in the phone's own time zone. */
data class TimeOfDay(
    val hour: Int,
    val minute: Int,
) : Comparable<TimeOfDay> {
    init {
        require(hour in 0..23 && minute in 0..59) { "Not a time of day: $hour:$minute" }
    }

    val minuteOfDay: Int get() = hour * 60 + minute

    override fun compareTo(other: TimeOfDay): Int = minuteOfDay.compareTo(other.minuteOfDay)

    override fun toString(): String = "%02d:%02d".format(hour, minute)

    companion object {
        fun ofMinuteOfDay(minutes: Int): TimeOfDay = TimeOfDay(minutes.mod(MINUTES_PER_DAY) / 60, minutes.mod(MINUTES_PER_DAY) % 60)

        const val MINUTES_PER_DAY = 24 * 60
    }
}

/**
 * Something that has to be true, at the moment an automation's trigger fires, for it to go
 * ahead. An automation's conditions are all required (AND); the only OR is inside a device
 * condition, across its devices ([DeviceMatch.ANY]).
 */
sealed interface AppCondition {
    /**
     * The phone's clock reads between [from] (included) and [until] (not), on one of [days]
     * (any day when empty). A window that wraps past midnight (22:00 to 06:00) counts as part
     * of the day it starts on; [from] equal to [until] is the whole day.
     */
    data class TimeWindow(
        val from: TimeOfDay,
        val until: TimeOfDay,
        val days: Set<DayOfWeek> = emptySet(),
    ) : AppCondition

    /**
     * It's dark or light at [location]. [offsetMinutes] narrows the period at both ends when
     * positive and widens it when negative: dark with 30 runs from 30 minutes after sunset to
     * 30 minutes before sunrise.
     */
    data class Sun(
        val period: SunPeriod,
        val offsetMinutes: Int,
        val location: GeoPoint,
    ) : AppCondition

    /** The phone is within [radiusMeters] of [center] ([PlacePresence.AT]), or isn't. */
    data class Location(
        val center: GeoPoint,
        val radiusMeters: Int,
        val presence: PlacePresence,
    ) : AppCondition

    /** The phone is on the Wi-Fi network named [ssid] ([connected]), or isn't. */
    data class Wifi(
        val ssid: String,
        val connected: Boolean,
    ) : AppCondition

    /**
     * Devices of the house are in a given state, as the hub reports it when the trigger fires:
     * any one of [devices] or every one of them, as [match] says (with a single device the two
     * are the same). [value] is the threshold for [DeviceStateCheck.AT_LEAST] and
     * [DeviceStateCheck.AT_MOST]: a percentage for dimmers and blinds, the reading itself for a
     * measurement. All of [devices] are of one [kind], which says which of the hub's lists their
     * ids are in.
     */
    data class DeviceState(
        val devices: List<DeviceRef>,
        val kind: DeviceStateKind,
        val check: DeviceStateCheck,
        val value: Double? = null,
        val match: DeviceMatch = DeviceMatch.ANY,
    ) : AppCondition {
        init {
            require(devices.isNotEmpty()) { "A device condition needs a device" }
        }

        /** A condition on one device. */
        constructor(
            deviceId: Int,
            deviceName: String,
            kind: DeviceStateKind,
            check: DeviceStateCheck,
            value: Double? = null,
        ) : this(listOf(DeviceRef(deviceId, deviceName)), kind, check, value)
    }

    /**
     * Today is ([isHoliday]) or isn't a public holiday on [calendar], going by the phone's own
     * date. [includeOptional] also counts the days most people get off without their being
     * official (see [HolidayCalendar]); [extraDays] adds days of the user's own every year, for
     * a town's holiday.
     */
    data class Holiday(
        val calendar: HolidayCalendar,
        val isHoliday: Boolean,
        val includeOptional: Boolean = false,
        val extraDays: Set<MonthDay> = emptySet(),
    ) : AppCondition

    /**
     * The weather at [location] right now, as an online forecast service reports it: [measure]
     * is [value] or more, or [value] or less. Nothing to do with the house's own sensors, which
     * is the point when one of those can't be trusted.
     */
    data class Weather(
        val measure: WeatherMeasure,
        val comparison: Comparison,
        val value: Double,
        val location: GeoPoint,
    ) : AppCondition

    /** Whether checking this needs the hub (a device's state) rather than just the phone. */
    val needsHub: Boolean get() = this is DeviceState
}

/** A device as a condition refers to it; [name] is only for showing it back to the user. */
data class DeviceRef(
    val id: Int,
    val name: String,
)

/** How many of a condition's devices have to be in the state it checks. */
enum class DeviceMatch { ANY, ALL }

/** Whose public holidays a [AppCondition.Holiday] goes by. */
enum class HolidayCalendar {
    /** Portugal's thirteen national holidays. Optional: Carnival Tuesday. */
    PORTUGAL,
}

enum class Comparison { AT_LEAST, AT_MOST }

enum class SunPeriod { DARK, DAYLIGHT }

enum class PlacePresence { AT, AWAY }

/** The kinds of device whose state a condition can check. */
enum class DeviceStateKind {
    /** On/off output: a light, a socket. */
    SWITCH,

    /** Light level, 0-100%. */
    DIMMER,

    /** Blind or shutter, 0 (closed) to 100% open. */
    SHUTTER,

    /** On/off input: a door contact, a motion sensor. */
    SENSOR,

    /** A reading: temperature, a counter. */
    MEASUREMENT,
    ;

    /** Inputs (sensors) and outputs are separate lists on the hub, with their own ids. */
    val isInput: Boolean get() = this == SENSOR || this == MEASUREMENT
}

enum class DeviceStateCheck {
    /** On, open (any amount) or active. */
    ON,

    /** Off, closed or inactive. */
    OFF,

    AT_LEAST,
    AT_MOST,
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
