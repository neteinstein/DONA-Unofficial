package com.neteinstein.donaclone.core.data.appautomation

import com.neteinstein.donaclone.core.database.appautomation.AppAutomationEntity
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppCondition
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.Comparison
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.DeviceMatch
import com.neteinstein.donaclone.core.model.DeviceRef
import com.neteinstein.donaclone.core.model.DeviceStateCheck
import com.neteinstein.donaclone.core.model.DeviceStateKind
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.HolidayCalendar
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.PlacePresence
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.SunPeriod
import com.neteinstein.donaclone.core.model.TimeOfDay
import com.neteinstein.donaclone.core.model.WeatherMeasure
import com.neteinstein.donaclone.core.model.WifiTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.MonthDay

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

    private val everyCondition =
        listOf(
            AppCondition.TimeWindow(TimeOfDay(22, 0), TimeOfDay(6, 30), setOf(DayOfWeek.SATURDAY)),
            AppCondition.TimeWindow(TimeOfDay(0, 0), TimeOfDay(0, 0)),
            AppCondition.Sun(SunPeriod.DARK, 20, GeoPoint(38.7223, -9.1393)),
            AppCondition.Location(GeoPoint(38.7223, -9.1393), 300, PlacePresence.AWAY),
            AppCondition.Wifi("Home Net", connected = false),
            AppCondition.DeviceState(7, "Hall", DeviceStateKind.SWITCH, DeviceStateCheck.OFF),
            AppCondition.DeviceState(5, "Blind", DeviceStateKind.SHUTTER, DeviceStateCheck.AT_LEAST, 40.0),
            AppCondition.DeviceState(2, "Temperature", DeviceStateKind.MEASUREMENT, DeviceStateCheck.AT_MOST, 21.5),
            AppCondition.DeviceState(
                devices = listOf(DeviceRef(5, "Bedroom 1"), DeviceRef(6, "Bedroom 2"), DeviceRef(9, "Bedroom 3")),
                kind = DeviceStateKind.SHUTTER,
                check = DeviceStateCheck.ON,
                match = DeviceMatch.ANY,
            ),
            AppCondition.DeviceState(
                devices = listOf(DeviceRef(1, "Hall"), DeviceRef(2, "Porch")),
                kind = DeviceStateKind.SWITCH,
                check = DeviceStateCheck.OFF,
                match = DeviceMatch.ALL,
            ),
            AppCondition.Holiday(HolidayCalendar.PORTUGAL, isHoliday = false),
            AppCondition.Holiday(
                HolidayCalendar.PORTUGAL,
                isHoliday = true,
                includeOptional = true,
                extraDays = setOf(MonthDay.of(6, 24), MonthDay.of(1, 6)),
            ),
            AppCondition.Weather(WeatherMeasure.CLOUD_COVER, Comparison.AT_LEAST, 70.0, GeoPoint(41.15, -8.61)),
            AppCondition.Weather(WeatherMeasure.TEMPERATURE, Comparison.AT_MOST, -2.5, GeoPoint(41.15, -8.61)),
        )

    @Test
    fun `every trigger, condition and action kind survives a round trip`() {
        val triggers =
            listOf(
                AppTrigger.Location(GeoPoint(38.7223, -9.1393), 150, LocationTransition.LEAVE),
                AppTrigger.Sun(SunEvent.SUNSET, -15, GeoPoint(41.15, -8.61)),
                AppTrigger.Wifi("Home Net", WifiTransition.DISCONNECT),
                AppTrigger.Time(TimeOfDay(7, 30), setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)),
                AppTrigger.Time(TimeOfDay(23, 5)),
            )
        triggers.forEachIndexed { index, trigger ->
            val automation =
                AppAutomation(
                    id = index + 1L,
                    houseName = "Home",
                    name = "Automation $index",
                    enabled = index % 2 == 0,
                    trigger = trigger,
                    conditions = if (index % 2 == 0) everyCondition else emptyList(),
                    actions = everyAction,
                    askFirst = index % 3 == 0,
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
        // A row from before conditions existed.
        assertEquals(emptyList<AppCondition>(), automation.conditions)
        assertEquals(
            listOf(
                AppAction.RunScene(2, "Welcome"),
                AppAction.ControlDevice("Blind", DeviceCommand.SetShutterPercentage(8, 30)),
            ),
            automation.actions,
        )
    }

    @Test
    fun `reads the stored condition and time formats`() {
        val entity =
            AppAutomationEntity(
                id = 3,
                houseName = "Home",
                name = "Morning",
                enabled = true,
                triggerJson = """{"type":"time","minuteOfDay":450,"days":[1,2,3,4,5]}""",
                conditionsJson =
                    """[{"type":"sun","period":"DAYLIGHT","offsetMinutes":0,"latitude":38.7,"longitude":-9.1},""" +
                        """{"type":"device","deviceId":4,"deviceName":"Door","kind":"SENSOR","check":"OFF"}]""",
                actionsJson = "[]",
            )

        val automation = mapper.toDomain(entity)!!

        assertEquals(
            AppTrigger.Time(TimeOfDay(7, 30), DayOfWeek.entries.toSet() - setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)),
            automation.trigger,
        )
        assertEquals(
            listOf(
                AppCondition.Sun(SunPeriod.DAYLIGHT, 0, GeoPoint(38.7, -9.1)),
                AppCondition.DeviceState(4, "Door", DeviceStateKind.SENSOR, DeviceStateCheck.OFF),
            ),
            automation.conditions,
        )
    }

    @Test
    fun `reads the stored several-device, holiday and weather formats`() {
        val entity =
            AppAutomationEntity(
                id = 5,
                houseName = "Home",
                name = "Blinds up",
                enabled = true,
                triggerJson = """{"type":"time","minuteOfDay":540,"days":[1,2,3,4,5]}""",
                conditionsJson =
                    """[{"type":"device","deviceId":5,"deviceName":"Bedroom 1","kind":"SHUTTER","check":"OFF",""" +
                        """"more":[{"id":6,"name":"Bedroom 2"}],"match":"ALL"},""" +
                        """{"type":"holiday","calendar":"PORTUGAL","isHoliday":false,"includeOptional":true,"extraDays":[624]},""" +
                        """{"type":"weather","measure":"SUNLIGHT","comparison":"AT_LEAST","value":150.0,""" +
                        """"latitude":41.15,"longitude":-8.61}]""",
                actionsJson = "[]",
                askFirst = true,
            )

        val automation = mapper.toDomain(entity)!!

        assertEquals(
            listOf(
                AppCondition.DeviceState(
                    devices = listOf(DeviceRef(5, "Bedroom 1"), DeviceRef(6, "Bedroom 2")),
                    kind = DeviceStateKind.SHUTTER,
                    check = DeviceStateCheck.OFF,
                    match = DeviceMatch.ALL,
                ),
                AppCondition.Holiday(
                    HolidayCalendar.PORTUGAL,
                    isHoliday = false,
                    includeOptional = true,
                    extraDays = setOf(MonthDay.of(6, 24)),
                ),
                AppCondition.Weather(WeatherMeasure.SUNLIGHT, Comparison.AT_LEAST, 150.0, GeoPoint(41.15, -8.61)),
            ),
            automation.conditions,
        )
        assertTrue(automation.askFirst)
    }

    @Test
    fun `a row from before asking first existed runs without asking`() {
        val entity =
            AppAutomationEntity(
                id = 2,
                houseName = "Home",
                name = "Old",
                enabled = true,
                triggerJson = """{"type":"wifi","ssid":"Home Net","transition":"CONNECT"}""",
                actionsJson = "[]",
            )

        assertFalse(mapper.toDomain(entity)!!.askFirst)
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
