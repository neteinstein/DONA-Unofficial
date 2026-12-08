package com.neteinstein.donaclone.feature.ambiences.appautomation

import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppCondition
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.DeviceStateCheck
import com.neteinstein.donaclone.core.model.DeviceStateKind
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.PlacePresence
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.SunPeriod
import com.neteinstein.donaclone.core.model.TimeOfDay
import com.neteinstein.donaclone.core.model.WifiTransition
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.WEDNESDAY

class AppAutomationTextTest {
    private val home = GeoPoint(38.72, -9.14)
    private val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

    @Test
    fun triggers() {
        assertEquals("When I get within 150 m", AppAutomationText.trigger(AppTrigger.Location(home, 150, LocationTransition.ARRIVE)))
        assertEquals("When I go beyond 1.5 km", AppAutomationText.trigger(AppTrigger.Location(home, 1_500, LocationTransition.LEAVE)))
        assertEquals("At sunset", AppAutomationText.trigger(AppTrigger.Sun(SunEvent.SUNSET, 0, home)))
        assertEquals("1 h 15 min before sunrise", AppAutomationText.trigger(AppTrigger.Sun(SunEvent.SUNRISE, -75, home)))
        assertEquals("2 h after sunset", AppAutomationText.trigger(AppTrigger.Sun(SunEvent.SUNSET, 120, home)))
        assertEquals("When I leave “HomeNet”", AppAutomationText.trigger(AppTrigger.Wifi("HomeNet", WifiTransition.DISCONNECT)))
        assertEquals("At 07:05, every day", AppAutomationText.trigger(AppTrigger.Time(TimeOfDay(7, 5))))
        assertEquals("At 22:30 on weekends", AppAutomationText.trigger(AppTrigger.Time(TimeOfDay(22, 30), weekend)))
    }

    @Test
    fun conditions() {
        fun text(condition: AppCondition) = AppAutomationText.condition(condition)

        assertEquals("Between 22:00 and 06:00", text(AppCondition.TimeWindow(TimeOfDay(22, 0), TimeOfDay(6, 0))))
        assertEquals("All day on Mon, Wed", text(AppCondition.TimeWindow(TimeOfDay(0, 0), TimeOfDay(0, 0), setOf(MONDAY, WEDNESDAY))))
        assertEquals("It's dark (from sunset to sunrise)", text(AppCondition.Sun(SunPeriod.DARK, 0, home)))
        assertEquals(
            "It's dark (from 30 min after sunset to 30 min before sunrise)",
            text(AppCondition.Sun(SunPeriod.DARK, 30, home)),
        )
        assertEquals(
            "It's daylight (from 1 h before sunrise to 1 h after sunset)",
            text(AppCondition.Sun(SunPeriod.DAYLIGHT, -60, home)),
        )
        assertEquals("I'm within 150 m of home", text(AppCondition.Location(home, 150, PlacePresence.AT)))
        assertEquals("I'm further than 2 km from home", text(AppCondition.Location(home, 2_000, PlacePresence.AWAY)))
        assertEquals("The phone isn't on “HomeNet”", text(AppCondition.Wifi("HomeNet", connected = false)))
        assertEquals("Hall is off", text(AppCondition.DeviceState(1, "Hall", DeviceStateKind.SWITCH, DeviceStateCheck.OFF)))
        assertEquals("Garage door is closed", text(AppCondition.DeviceState(2, "Garage door", DeviceStateKind.SHUTTER, DeviceStateCheck.OFF)))
        assertEquals(
            "Blind is at least 40% open",
            text(AppCondition.DeviceState(3, "Blind", DeviceStateKind.SHUTTER, DeviceStateCheck.AT_LEAST, 40.0)),
        )
        assertEquals("Lamp is at 30% or less", text(AppCondition.DeviceState(4, "Lamp", DeviceStateKind.DIMMER, DeviceStateCheck.AT_MOST, 30.0)))
        assertEquals("Door is active", text(AppCondition.DeviceState(5, "Door", DeviceStateKind.SENSOR, DeviceStateCheck.ON)))
        assertEquals(
            "Temperature reads 21.5 or more",
            text(AppCondition.DeviceState(6, "Temperature", DeviceStateKind.MEASUREMENT, DeviceStateCheck.AT_LEAST, 21.5)),
        )
    }

    @Test
    fun `the list summary adds the conditions to the trigger`() {
        val automation =
            AppAutomation(
                houseName = "Home",
                name = "Lights",
                trigger = AppTrigger.Location(home, 150, LocationTransition.ARRIVE),
                actions = emptyList(),
            )
        val dark = AppCondition.Sun(SunPeriod.DARK, 0, home)

        assertEquals("When I get within 150 m", AppAutomationText.summary(automation))
        assertEquals(
            "When I get within 150 m · if it's dark",
            AppAutomationText.summary(automation.copy(conditions = listOf(dark))),
        )
        assertEquals(
            "When I get within 150 m · if 2 conditions hold",
            AppAutomationText.summary(automation.copy(conditions = listOf(dark, AppCondition.Wifi("HomeNet", true)))),
        )
    }

    @Test
    fun `a condition after if or and keeps device names and I'm capitalised`() {
        assertEquals("between 18:00 and 23:00", AppAutomationText.clause(AppCondition.TimeWindow(TimeOfDay(18, 0), TimeOfDay(23, 0))))
        assertEquals("the phone is on “HomeNet”", AppAutomationText.clause(AppCondition.Wifi("HomeNet", true)))
        assertEquals("I'm within 150 m of home", AppAutomationText.clause(AppCondition.Location(home, 150, PlacePresence.AT)))
        assertEquals(
            "Kitchen light is on",
            AppAutomationText.clause(AppCondition.DeviceState(1, "Kitchen light", DeviceStateKind.SWITCH, DeviceStateCheck.ON)),
        )
    }

    @Test
    fun days() {
        assertEquals("every day", AppAutomationText.days(emptySet()))
        assertEquals("every day", AppAutomationText.days(DayOfWeek.entries.toSet()))
        assertEquals("weekdays", AppAutomationText.days(DayOfWeek.entries.toSet() - weekend))
        assertEquals("Mon, Wed", AppAutomationText.days(setOf(WEDNESDAY, MONDAY)))
    }

    @Test
    fun `default names`() {
        assertEquals("Leaving home", AppAutomationText.defaultName(AppTrigger.Location(home, 150, LocationTransition.LEAVE)))
        assertEquals("30 min after sunset", AppAutomationText.defaultName(AppTrigger.Sun(SunEvent.SUNSET, 30, home)))
        assertEquals("Joined HomeNet", AppAutomationText.defaultName(AppTrigger.Wifi("HomeNet", WifiTransition.CONNECT)))
        assertEquals("Every day at 08:00", AppAutomationText.defaultName(AppTrigger.Time(TimeOfDay(8, 0))))
        assertEquals("Weekends at 10:00", AppAutomationText.defaultName(AppTrigger.Time(TimeOfDay(10, 0), weekend)))
    }

    @Test
    fun actions() {
        assertEquals("Run scene “Evening”", AppAutomationText.action(AppAction.RunScene(1, "Evening")))
        assertEquals("Turn off Porch", AppAutomationText.action(AppAction.ControlDevice("Porch", DeviceCommand.SetBinaryOutput(1, false))))
        assertEquals("Trigger Garage", AppAutomationText.action(AppAction.ControlDevice("Garage", DeviceCommand.FirePulse(2))))
        assertEquals("Set Blind to 40%", AppAutomationText.action(AppAction.ControlDevice("Blind", DeviceCommand.SetShutterPercentage(3, 40))))
        assertEquals("Turn off Lamp", AppAutomationText.action(AppAction.ControlDevice("Lamp", DeviceCommand.SetDimmerPercentage(4, 0))))
        assertEquals("Set Lamp to 60%", AppAutomationText.action(AppAction.ControlDevice("Lamp", DeviceCommand.SetDimmerPercentage(4, 60))))
    }

    @Test
    fun distances() {
        assertEquals("100 m", AppAutomationText.distance(100))
        assertEquals("1 km", AppAutomationText.distance(1_000))
        assertEquals("2.5 km", AppAutomationText.distance(2_500))
    }
}
