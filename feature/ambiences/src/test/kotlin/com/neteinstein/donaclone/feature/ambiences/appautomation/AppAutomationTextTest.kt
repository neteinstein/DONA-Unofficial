package com.neteinstein.donaclone.feature.ambiences.appautomation

import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.WifiTransition
import org.junit.Assert.assertEquals
import org.junit.Test

class AppAutomationTextTest {
    private val home = GeoPoint(38.72, -9.14)

    @Test
    fun triggers() {
        assertEquals("When I get within 150 m", AppAutomationText.trigger(AppTrigger.Location(home, 150, LocationTransition.ARRIVE)))
        assertEquals("When I go beyond 1.5 km", AppAutomationText.trigger(AppTrigger.Location(home, 1_500, LocationTransition.LEAVE)))
        assertEquals("At sunset", AppAutomationText.trigger(AppTrigger.Sun(SunEvent.SUNSET, 0, home)))
        assertEquals("1 h 15 min before sunrise", AppAutomationText.trigger(AppTrigger.Sun(SunEvent.SUNRISE, -75, home)))
        assertEquals("2 h after sunset", AppAutomationText.trigger(AppTrigger.Sun(SunEvent.SUNSET, 120, home)))
        assertEquals("When I leave “HomeNet”", AppAutomationText.trigger(AppTrigger.Wifi("HomeNet", WifiTransition.DISCONNECT)))
    }

    @Test
    fun `default names`() {
        assertEquals("Leaving home", AppAutomationText.defaultName(AppTrigger.Location(home, 150, LocationTransition.LEAVE)))
        assertEquals("30 min after sunset", AppAutomationText.defaultName(AppTrigger.Sun(SunEvent.SUNSET, 30, home)))
        assertEquals("Joined HomeNet", AppAutomationText.defaultName(AppTrigger.Wifi("HomeNet", WifiTransition.CONNECT)))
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
