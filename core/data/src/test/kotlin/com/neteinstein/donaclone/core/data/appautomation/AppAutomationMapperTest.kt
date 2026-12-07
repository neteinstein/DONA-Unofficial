package com.neteinstein.donaclone.core.data.appautomation

import com.neteinstein.donaclone.core.database.appautomation.AppAutomationEntity
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.WifiTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppAutomationMapperTest {
    private val mapper = AppAutomationMapper()

    private val everyAction =
        listOf(
            AppAction.RunScene(ambienceId = 4, ambienceName = "Evening"),
            AppAction.ControlDevice("Hall", DeviceCommand.SetBinaryOutput(1, turnOn = true)),
            AppAction.ControlDevice("Porch", DeviceCommand.SetBinaryOutput(2, turnOn = false)),
            AppAction.ControlDevice("Garage", DeviceCommand.FirePulse(3)),
            AppAction.ControlDevice("Blind", DeviceCommand.SetShutterOpen(5)),
            AppAction.ControlDevice("Blind", DeviceCommand.SetShutterClosed(5)),
            AppAction.ControlDevice("Blind", DeviceCommand.SetShutterPercentage(5, 40)),
            AppAction.ControlDevice("Lamp", DeviceCommand.SetDimmerPercentage(6, 70)),
        )

    @Test
    fun `every trigger kind and action kind survives a round trip`() {
        val triggers =
            listOf(
                AppTrigger.Location(GeoPoint(38.7223, -9.1393), 150, LocationTransition.LEAVE),
                AppTrigger.Sun(SunEvent.SUNSET, -15, GeoPoint(41.15, -8.61)),
                AppTrigger.Wifi("Home Net", WifiTransition.DISCONNECT),
            )
        triggers.forEachIndexed { index, trigger ->
            val automation =
                AppAutomation(
                    id = index + 1L,
                    houseName = "Home",
                    name = "Automation $index",
                    enabled = index % 2 == 0,
                    trigger = trigger,
                    actions = everyAction,
                )

            assertEquals(automation, mapper.toDomain(mapper.toEntity(automation)))
        }
    }

    @Test
    fun `reads the stored JSON format`() {
        val entity =
            AppAutomationEntity(
                id = 9,
                houseName = "Home",
                name = "Arrive",
                enabled = true,
                triggerJson = """{"type":"location","latitude":38.7,"longitude":-9.1,"radiusMeters":200,"transition":"ARRIVE"}""",
                actionsJson =
                    """[{"type":"scene","ambienceId":2,"ambienceName":"Welcome"},""" +
                        """{"type":"device","deviceId":8,"deviceName":"Blind","command":"position","value":30}]""",
            )

        val automation = mapper.toDomain(entity)!!

        assertEquals(AppTrigger.Location(GeoPoint(38.7, -9.1), 200, LocationTransition.ARRIVE), automation.trigger)
        assertEquals(
            listOf(
                AppAction.RunScene(2, "Welcome"),
                AppAction.ControlDevice("Blind", DeviceCommand.SetShutterPercentage(8, 30)),
            ),
            automation.actions,
        )
    }

    @Test
    fun `a row from a newer version it can't read is skipped, not thrown`() {
        val entity =
            AppAutomationEntity(
                id = 1,
                houseName = "Home",
                name = "Future",
                enabled = true,
                triggerJson = """{"type":"bluetooth","device":"Car"}""",
                actionsJson = "[]",
            )

        assertNull(mapper.toDomain(entity))
    }
}
