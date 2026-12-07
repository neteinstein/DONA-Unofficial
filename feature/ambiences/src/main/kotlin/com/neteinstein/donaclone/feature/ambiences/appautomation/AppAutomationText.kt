package com.neteinstein.donaclone.feature.ambiences.appautomation

import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppCondition
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.DeviceStateCheck
import com.neteinstein.donaclone.core.model.DeviceStateKind
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.PlacePresence
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.SunPeriod
import com.neteinstein.donaclone.core.model.WifiTransition
import java.time.DayOfWeek
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

/** Plain-English descriptions of app automations, for the list and the editor. */
internal object AppAutomationText {
    fun trigger(trigger: AppTrigger): String =
        when (trigger) {
            is AppTrigger.Location ->
                when (trigger.transition) {
                    LocationTransition.ARRIVE -> "When I get within ${distance(trigger.radiusMeters)}"
                    LocationTransition.LEAVE -> "When I go beyond ${distance(trigger.radiusMeters)}"
                }
            is AppTrigger.Sun -> sunTime(trigger.event, trigger.offsetMinutes)
            is AppTrigger.Wifi ->
                when (trigger.transition) {
                    WifiTransition.CONNECT -> "When I join “${trigger.ssid}”"
                    WifiTransition.DISCONNECT -> "When I leave “${trigger.ssid}”"
                }
            is AppTrigger.Time ->
                if (trigger.days.isEmpty() || trigger.days.size == DAYS_IN_WEEK) {
                    "At ${trigger.time}, every day"
                } else {
                    "At ${trigger.time} on ${days(trigger.days)}"
                }
        }

    /** The trigger, followed by the conditions (just the one, or how many). */
    fun summary(automation: AppAutomation): String {
        val conditions = automation.conditions
        val trigger = trigger(automation.trigger)
        return when (conditions.size) {
            0 -> trigger
            1 -> "$trigger · if ${shortClause(conditions.single())}"
            else -> "$trigger · if ${conditions.size} conditions hold"
        }
    }

    /** A name for an automation the user didn't name. */
    fun defaultName(trigger: AppTrigger): String =
        when (trigger) {
            is AppTrigger.Location ->
                when (trigger.transition) {
                    LocationTransition.ARRIVE -> "Arriving home"
                    LocationTransition.LEAVE -> "Leaving home"
                }
            is AppTrigger.Sun -> sunTime(trigger.event, trigger.offsetMinutes).replaceFirstChar { it.uppercase() }
            is AppTrigger.Wifi ->
                when (trigger.transition) {
                    WifiTransition.CONNECT -> "Joined ${trigger.ssid}"
                    WifiTransition.DISCONNECT -> "Left ${trigger.ssid}"
                }
            is AppTrigger.Time -> "${days(trigger.days).replaceFirstChar { it.uppercase() }} at ${trigger.time}"
        }

    /**
     * A condition as it reads after "if" or "and": lower-case first, except where it starts
     * with a device's name or with "I'm".
     */
    fun clause(condition: AppCondition): String =
        when (condition) {
            is AppCondition.DeviceState, is AppCondition.Location -> condition(condition)
            else -> condition(condition).replaceFirstChar { it.lowercase() }
        }

    /** Like [clause], but without the sunrise/sunset detail, to fit on a card. */
    private fun shortClause(condition: AppCondition): String =
        when (condition) {
            is AppCondition.Sun ->
                when (condition.period) {
                    SunPeriod.DARK -> "it's dark"
                    SunPeriod.DAYLIGHT -> "it's daylight"
                }
            else -> clause(condition)
        }

    fun condition(condition: AppCondition): String =
        when (condition) {
            is AppCondition.TimeWindow -> {
                val window =
                    if (condition.from == condition.until) "All day" else "Between ${condition.from} and ${condition.until}"
                if (condition.days.isEmpty() || condition.days.size == DAYS_IN_WEEK) window else "$window on ${days(condition.days)}"
            }
            is AppCondition.Sun -> sunPeriod(condition.period, condition.offsetMinutes)
            is AppCondition.Location ->
                when (condition.presence) {
                    PlacePresence.AT -> "I'm within ${distance(condition.radiusMeters)} of home"
                    PlacePresence.AWAY -> "I'm further than ${distance(condition.radiusMeters)} from home"
                }
            is AppCondition.Wifi ->
                if (condition.connected) "The phone is on “${condition.ssid}”" else "The phone isn't on “${condition.ssid}”"
            is AppCondition.DeviceState -> "${condition.deviceName} ${deviceState(condition.kind, condition.check, condition.value)}"
        }

    /** What a device condition checks, after the device's name: "is on", "is at least 40% open". */
    fun deviceState(
        kind: DeviceStateKind,
        check: DeviceStateCheck,
        value: Double?,
    ): String {
        val amount = value?.let(::number) ?: "…"
        return when (kind) {
            DeviceStateKind.SWITCH, DeviceStateKind.DIMMER ->
                when (check) {
                    DeviceStateCheck.ON -> "is on"
                    DeviceStateCheck.OFF -> "is off"
                    DeviceStateCheck.AT_LEAST -> "is at $amount% or more"
                    DeviceStateCheck.AT_MOST -> "is at $amount% or less"
                }
            DeviceStateKind.SHUTTER ->
                when (check) {
                    DeviceStateCheck.ON -> "is open"
                    DeviceStateCheck.OFF -> "is closed"
                    DeviceStateCheck.AT_LEAST -> "is at least $amount% open"
                    DeviceStateCheck.AT_MOST -> "is at most $amount% open"
                }
            DeviceStateKind.SENSOR ->
                when (check) {
                    DeviceStateCheck.ON, DeviceStateCheck.AT_LEAST -> "is active"
                    DeviceStateCheck.OFF, DeviceStateCheck.AT_MOST -> "is not active"
                }
            DeviceStateKind.MEASUREMENT ->
                when (check) {
                    DeviceStateCheck.AT_LEAST, DeviceStateCheck.ON -> "reads $amount or more"
                    DeviceStateCheck.AT_MOST, DeviceStateCheck.OFF -> "reads $amount or less"
                }
        }
    }

    fun sunPeriod(
        period: SunPeriod,
        offsetMinutes: Int,
    ): String {
        val (name, start, end) =
            when (period) {
                SunPeriod.DARK -> Triple("It's dark", "sunset", "sunrise")
                SunPeriod.DAYLIGHT -> Triple("It's daylight", "sunrise", "sunset")
            }
        val gap = duration(abs(offsetMinutes))
        return when {
            offsetMinutes == 0 -> "$name (from $start to $end)"
            offsetMinutes > 0 -> "$name (from $gap after $start to $gap before $end)"
            else -> "$name (from $gap before $start to $gap after $end)"
        }
    }

    /** "every day", "weekdays", "weekends", or the days themselves: "Mon, Wed, Fri". */
    fun days(days: Set<DayOfWeek>): String =
        when {
            days.isEmpty() || days.size == DAYS_IN_WEEK -> "every day"
            days == WEEKDAYS -> "weekdays"
            days == WEEKEND -> "weekends"
            else -> days.sorted().joinToString(", ") { SHORT_DAY_NAMES.getValue(it) }
        }

    /** 21 rather than 21.0, but 21.5 as it is. */
    fun number(value: Double): String =
        if (value == floor(value) && abs(value) < 1e9) value.toLong().toString() else value.toString()

    fun sunTime(
        event: SunEvent,
        offsetMinutes: Int,
    ): String {
        val name = if (event == SunEvent.SUNRISE) "sunrise" else "sunset"
        return when {
            offsetMinutes == 0 -> "At $name"
            offsetMinutes < 0 -> "${duration(abs(offsetMinutes))} before $name"
            else -> "${duration(offsetMinutes)} after $name"
        }
    }

    fun action(action: AppAction): String =
        when (action) {
            is AppAction.RunScene -> "Run scene “${action.ambienceName}”"
            is AppAction.ControlDevice ->
                when (val command = action.command) {
                    is DeviceCommand.SetBinaryOutput -> "${if (command.turnOn) "Turn on" else "Turn off"} ${action.deviceName}"
                    is DeviceCommand.FirePulse -> "Trigger ${action.deviceName}"
                    is DeviceCommand.SetShutterOpen -> "Open ${action.deviceName}"
                    is DeviceCommand.SetShutterClosed -> "Close ${action.deviceName}"
                    is DeviceCommand.SetShutterPercentage -> "Set ${action.deviceName} to ${command.percentage}%"
                    is DeviceCommand.SetDimmerPercentage ->
                        if (command.percentage == 0) "Turn off ${action.deviceName}" else "Set ${action.deviceName} to ${command.percentage}%"
                }
        }

    fun distance(meters: Int): String =
        if (meters < 1_000) {
            "$meters m"
        } else {
            val km = meters / 1_000.0
            if (meters % 1_000 == 0) "${meters / 1_000} km" else "%.1f km".format(Locale.ROOT, km)
        }

    private const val DAYS_IN_WEEK = 7
    private val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    private val WEEKDAYS = DayOfWeek.entries.toSet() - WEEKEND
    private val SHORT_DAY_NAMES =
        mapOf(
            DayOfWeek.MONDAY to "Mon",
            DayOfWeek.TUESDAY to "Tue",
            DayOfWeek.WEDNESDAY to "Wed",
            DayOfWeek.THURSDAY to "Thu",
            DayOfWeek.FRIDAY to "Fri",
            DayOfWeek.SATURDAY to "Sat",
            DayOfWeek.SUNDAY to "Sun",
        )

    fun duration(minutes: Int): String {
        val hours = minutes / 60
        val rest = minutes % 60
        return when {
            hours == 0 -> "$rest min"
            rest == 0 -> "$hours h"
            else -> "$hours h $rest min"
        }
    }
}
