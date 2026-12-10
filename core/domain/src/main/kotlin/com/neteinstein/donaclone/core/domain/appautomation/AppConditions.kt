package com.neteinstein.donaclone.core.domain.appautomation

import com.neteinstein.donaclone.core.domain.holiday.PublicHolidays
import com.neteinstein.donaclone.core.domain.sun.SunCalculator
import com.neteinstein.donaclone.core.model.AppCondition
import com.neteinstein.donaclone.core.model.Comparison
import com.neteinstein.donaclone.core.model.CurrentWeather
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceMatch
import com.neteinstein.donaclone.core.model.DeviceRef
import com.neteinstein.donaclone.core.model.DeviceStateCheck
import com.neteinstein.donaclone.core.model.DeviceStateKind
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.PlacePresence
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZonedDateTime
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Whether each kind of [AppCondition] holds, given what the phone (or the hub) says right now.
 * Pure functions: the caller gathers the clock, location, Wi-Fi and device states.
 */
object AppConditions {
    fun timeWindowHolds(
        condition: AppCondition.TimeWindow,
        now: ZonedDateTime,
    ): Boolean {
        val minute = now.hour * 60 + now.minute
        val start = condition.from.minuteOfDay
        val end = condition.until.minuteOfDay
        val onDay = { date: ZonedDateTime -> condition.days.isEmpty() || date.dayOfWeek in condition.days }
        return when {
            start == end -> onDay(now)
            start < end -> minute in start..<end && onDay(now)
            // Wraps past midnight: the late part belongs to today, the early part to yesterday.
            minute >= start -> onDay(now)
            minute < end -> onDay(now.minusDays(1))
            else -> false
        }
    }

    fun sunHolds(
        condition: AppCondition.Sun,
        nowMillis: Long,
    ): Boolean = SunCalculator.isWithin(condition.period, condition.location, condition.offsetMinutes, nowMillis)

    /** False when the phone couldn't tell where it is ([location] null): neither "at" nor
     * "away" can be vouched for. */
    fun locationHolds(
        condition: AppCondition.Location,
        location: GeoPoint?,
    ): Boolean {
        if (location == null) return false
        val inside = distanceMeters(condition.center, location) <= condition.radiusMeters
        return inside == (condition.presence == PlacePresence.AT)
    }

    /** [ssid] is the network the phone is on, or null when it's on none. */
    fun wifiHolds(
        condition: AppCondition.Wifi,
        ssid: String?,
    ): Boolean = (ssid != null && ssid == condition.ssid.trim()) == condition.connected

    /** Whether [date] is one of the condition's holidays (or one of its extra days), or isn't,
     * whichever it asks for. */
    fun holidayHolds(
        condition: AppCondition.Holiday,
        date: LocalDate,
    ): Boolean {
        val dayOff =
            MonthDay.from(date) in condition.extraDays ||
                PublicHolidays.of(condition.calendar, date.year, condition.includeOptional).any { it.date == date }
        return dayOff == condition.isHoliday
    }

    /** False when the service didn't report what the condition looks at. */
    fun weatherHolds(
        condition: AppCondition.Weather,
        weather: CurrentWeather,
    ): Boolean {
        val reading = weather[condition.measure] ?: return false
        return when (condition.comparison) {
            Comparison.AT_LEAST -> reading >= condition.value
            Comparison.AT_MOST -> reading <= condition.value
        }
    }

    /**
     * Whether any one of the condition's devices is in the state it checks, or every one of
     * them, as it asks. A device that's gone, or that the hub says is offline (its state is
     * stale), is never in that state: it can't make "any" true and it makes "all" false.
     */
    fun deviceHolds(
        condition: AppCondition.DeviceState,
        devices: List<Device>,
    ): Boolean =
        when (condition.match) {
            DeviceMatch.ANY -> condition.devices.any { deviceHolds(it, condition, devices) }
            DeviceMatch.ALL -> condition.devices.all { deviceHolds(it, condition, devices) }
        }

    private fun deviceHolds(
        ref: DeviceRef,
        condition: AppCondition.DeviceState,
        devices: List<Device>,
    ): Boolean {
        val device = devices.firstOrNull { it.id == ref.id && kindOf(it) == condition.kind } ?: return false
        if (!device.online) return false
        val level =
            when (device) {
                is Device.BinaryOutput -> if (device.isOn) 100.0 else 0.0
                is Device.BinaryInput -> if (device.isActive) 100.0 else 0.0
                is Device.Dimmer -> device.percentage.toDouble()
                is Device.Shutter -> device.percentage.toDouble()
                is Device.AnalogInput -> device.value
                is Device.Counter -> device.value
                else -> return false
            }
        val threshold = condition.value
        return when (condition.check) {
            DeviceStateCheck.ON -> level > 0
            DeviceStateCheck.OFF -> level <= 0
            DeviceStateCheck.AT_LEAST -> threshold != null && level >= threshold
            DeviceStateCheck.AT_MOST -> threshold != null && level <= threshold
        }
    }

    /** The kind of state [device] has for a condition to check, or null if it has none
     * (a pulse output, a device type the app doesn't know). */
    fun kindOf(device: Device): DeviceStateKind? =
        when (device) {
            is Device.BinaryOutput -> DeviceStateKind.SWITCH
            is Device.Dimmer -> DeviceStateKind.DIMMER
            is Device.Shutter -> DeviceStateKind.SHUTTER
            is Device.BinaryInput -> DeviceStateKind.SENSOR
            is Device.AnalogInput, is Device.Counter -> DeviceStateKind.MEASUREMENT
            else -> null
        }

    /** Great-circle distance (haversine), plenty accurate over the few km a condition covers. */
    fun distanceMeters(
        a: GeoPoint,
        b: GeoPoint,
    ): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    private const val EARTH_RADIUS_METERS = 6_371_000.0
}
