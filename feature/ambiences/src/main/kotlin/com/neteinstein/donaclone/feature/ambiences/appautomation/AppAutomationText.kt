package com.neteinstein.donaclone.feature.ambiences.appautomation

import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.WifiTransition
import java.util.Locale
import kotlin.math.abs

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
        }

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
