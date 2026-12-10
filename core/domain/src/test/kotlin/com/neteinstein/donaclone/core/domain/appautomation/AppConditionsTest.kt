package com.neteinstein.donaclone.core.domain.appautomation

import com.neteinstein.donaclone.core.model.AppCondition
import com.neteinstein.donaclone.core.model.Comparison
import com.neteinstein.donaclone.core.model.CurrentWeather
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceMatch
import com.neteinstein.donaclone.core.model.DeviceRef
import com.neteinstein.donaclone.core.model.DeviceStateCheck
import com.neteinstein.donaclone.core.model.DeviceStateKind
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.HolidayCalendar
import com.neteinstein.donaclone.core.model.PlacePresence
import com.neteinstein.donaclone.core.model.SunPeriod
import com.neteinstein.donaclone.core.model.TimeOfDay
import com.neteinstein.donaclone.core.model.WeatherMeasure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneId
import java.time.ZonedDateTime

class AppConditionsTest {
    private val lisbon = ZoneId.of("Europe/Lisbon")
    private val home = GeoPoint(38.7223, -9.1393)

    /** 7 December 2026 is a Monday; sunrise in Lisbon is about 07:41 and sunset about 17:15. */
    private fun monday(
        hour: Int,
        minute: Int = 0,
    ) = ZonedDateTime.of(2026, 12, 7, hour, minute, 0, 0, lisbon)

    @Test
    fun `a daytime window holds inside it, on its days only`() {
        val office = AppCondition.TimeWindow(TimeOfDay(9, 0), TimeOfDay(18, 0), setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY))

        assertTrue(AppConditions.timeWindowHolds(office, monday(9)))
        assertTrue(AppConditions.timeWindowHolds(office, monday(17, 59)))
        assertFalse(AppConditions.timeWindowHolds(office, monday(18)))
        assertFalse(AppConditions.timeWindowHolds(office, monday(8, 59)))
        assertFalse(AppConditions.timeWindowHolds(office, monday(10).plusDays(2)))
    }

    @Test
    fun `a window past midnight belongs to the day it starts`() {
        val fridayNight = AppCondition.TimeWindow(TimeOfDay(22, 0), TimeOfDay(6, 0), setOf(DayOfWeek.FRIDAY))
        val friday = monday(23).plusDays(4)

        assertTrue(AppConditions.timeWindowHolds(fridayNight, friday))
        assertTrue(AppConditions.timeWindowHolds(fridayNight, friday.plusHours(5)))
        assertFalse(AppConditions.timeWindowHolds(fridayNight, friday.plusHours(7)))
        // Early Friday morning is Thursday night's.
        assertFalse(AppConditions.timeWindowHolds(fridayNight, friday.withHour(2)))
    }

    @Test
    fun `the same start and end is the whole day`() {
        val allMonday = AppCondition.TimeWindow(TimeOfDay(0, 0), TimeOfDay(0, 0), setOf(DayOfWeek.MONDAY))

        assertTrue(AppConditions.timeWindowHolds(allMonday, monday(3)))
        assertFalse(AppConditions.timeWindowHolds(allMonday, monday(3).plusDays(1)))
    }

    @Test
    fun `dark and daylight follow the sun, narrowed or widened by the offset`() {
        fun dark(
            at: ZonedDateTime,
            offset: Int = 0,
        ) = AppConditions.sunHolds(AppCondition.Sun(SunPeriod.DARK, offset, home), at.toInstant().toEpochMilli())

        fun light(at: ZonedDateTime) = AppConditions.sunHolds(AppCondition.Sun(SunPeriod.DAYLIGHT, 0, home), at.toInstant().toEpochMilli())

        assertTrue(dark(monday(21)))
        assertTrue(dark(monday(6)))
        assertFalse(dark(monday(12)))
        assertTrue(light(monday(12)))
        assertFalse(light(monday(21)))

        // 75 minutes after sunset: not dark yet if it has to be 90 minutes past, dark if 60 is enough.
        assertFalse(dark(monday(18, 30), offset = 90))
        assertTrue(dark(monday(18, 30), offset = 60))
        assertTrue(dark(monday(16, 50), offset = -30))
        assertFalse(dark(monday(16, 30), offset = -30))
    }

    @Test
    fun `at home and away go by the distance, and an unknown location satisfies neither`() {
        val atHome = AppCondition.Location(home, 150, PlacePresence.AT)
        val away = AppCondition.Location(home, 150, PlacePresence.AWAY)
        val nextDoor = GeoPoint(38.7230, -9.1393) // about 78 m north
        val acrossTown = GeoPoint(38.7369, -9.1427) // about 1.6 km

        assertTrue(AppConditions.locationHolds(atHome, nextDoor))
        assertFalse(AppConditions.locationHolds(away, nextDoor))
        assertTrue(AppConditions.locationHolds(away, acrossTown))
        assertFalse(AppConditions.locationHolds(atHome, null))
        assertFalse(AppConditions.locationHolds(away, null))
        assertEquals(78.0, AppConditions.distanceMeters(home, nextDoor), 2.0)
    }

    @Test
    fun `wifi on and off a network`() {
        val onHome = AppCondition.Wifi("HomeNet", connected = true)
        val offHome = AppCondition.Wifi("HomeNet", connected = false)

        assertTrue(AppConditions.wifiHolds(onHome, "HomeNet"))
        assertFalse(AppConditions.wifiHolds(onHome, "Office"))
        assertFalse(AppConditions.wifiHolds(onHome, null))
        assertTrue(AppConditions.wifiHolds(offHome, null))
        assertTrue(AppConditions.wifiHolds(offHome, "Office"))
    }

    @Test
    fun `device states, thresholds included`() {
        val devices =
            listOf(
                Device.Dimmer(id = 1, name = "Lounge", percentage = 40),
                Device.Shutter(id = 2, name = "Blind", percentage = 0),
                Device.AnalogInput(id = 1, name = "Temperature", value = 21.5),
                Device.BinaryOutput(id = 3, name = "Porch", isOn = true, online = false),
            )

        fun holds(
            id: Int,
            kind: DeviceStateKind,
            check: DeviceStateCheck,
            value: Double? = null,
        ) = AppConditions.deviceHolds(AppCondition.DeviceState(id, "x", kind, check, value), devices)

        assertTrue(holds(1, DeviceStateKind.DIMMER, DeviceStateCheck.ON))
        assertTrue(holds(1, DeviceStateKind.DIMMER, DeviceStateCheck.AT_LEAST, 40.0))
        assertFalse(holds(1, DeviceStateKind.DIMMER, DeviceStateCheck.AT_LEAST, 41.0))
        assertTrue(holds(2, DeviceStateKind.SHUTTER, DeviceStateCheck.OFF))
        assertFalse(holds(2, DeviceStateKind.SHUTTER, DeviceStateCheck.ON))
        // Same id as the dimmer, but the input list's: the kind tells them apart.
        assertTrue(holds(1, DeviceStateKind.MEASUREMENT, DeviceStateCheck.AT_MOST, 22.0))
        assertFalse(holds(1, DeviceStateKind.MEASUREMENT, DeviceStateCheck.AT_LEAST, 22.0))
        // Offline: its state can't be trusted. Gone: nothing to check.
        assertFalse(holds(3, DeviceStateKind.SWITCH, DeviceStateCheck.ON))
        assertFalse(holds(99, DeviceStateKind.SWITCH, DeviceStateCheck.OFF))
    }

    @Test
    fun `a holiday condition goes by the national calendar, Carnival and the user's own days`() {
        val workingDay = AppCondition.Holiday(HolidayCalendar.PORTUGAL, isHoliday = false)
        val dayOff = AppCondition.Holiday(HolidayCalendar.PORTUGAL, isHoliday = true)
        val monday = LocalDate.of(2026, 12, 7)
        val immaculateConception = LocalDate.of(2026, 12, 8)
        val goodFriday = LocalDate.of(2026, 4, 3)

        assertTrue(AppConditions.holidayHolds(workingDay, monday))
        assertFalse(AppConditions.holidayHolds(dayOff, monday))
        assertFalse(AppConditions.holidayHolds(workingDay, immaculateConception))
        assertTrue(AppConditions.holidayHolds(dayOff, immaculateConception))
        assertFalse(AppConditions.holidayHolds(workingDay, goodFriday))

        // Carnival Tuesday and a town's own day only count when the condition says so.
        val carnival = LocalDate.of(2026, 2, 17)
        val saoJoao = LocalDate.of(2026, 6, 24)
        assertTrue(AppConditions.holidayHolds(workingDay, carnival))
        assertFalse(AppConditions.holidayHolds(workingDay.copy(includeOptional = true), carnival))
        assertTrue(AppConditions.holidayHolds(workingDay, saoJoao))
        assertFalse(AppConditions.holidayHolds(workingDay.copy(extraDays = setOf(MonthDay.of(6, 24))), saoJoao))
        assertFalse(AppConditions.holidayHolds(workingDay.copy(extraDays = setOf(MonthDay.of(6, 24))), saoJoao.plusYears(1)))
    }

    @Test
    fun `several devices, any of them or every one`() {
        val blinds = listOf(DeviceRef(1, "Bedroom 1"), DeviceRef(2, "Bedroom 2"), DeviceRef(3, "Bedroom 3"))
        val anyOpen = AppCondition.DeviceState(blinds, DeviceStateKind.SHUTTER, DeviceStateCheck.ON, match = DeviceMatch.ANY)
        val allOpen = anyOpen.copy(match = DeviceMatch.ALL)
        val allClosed = AppCondition.DeviceState(blinds, DeviceStateKind.SHUTTER, DeviceStateCheck.OFF, match = DeviceMatch.ALL)

        fun shutters(vararg percentages: Int) = percentages.mapIndexed { index, open -> Device.Shutter(id = index + 1, name = "B", percentage = open) }

        val oneOpen = shutters(0, 35, 0)
        assertTrue(AppConditions.deviceHolds(anyOpen, oneOpen))
        assertFalse(AppConditions.deviceHolds(allOpen, oneOpen))
        assertFalse(AppConditions.deviceHolds(allClosed, oneOpen))

        val noneOpen = shutters(0, 0, 0)
        assertFalse(AppConditions.deviceHolds(anyOpen, noneOpen))
        assertTrue(AppConditions.deviceHolds(allClosed, noneOpen))

        assertTrue(AppConditions.deviceHolds(allOpen, shutters(100, 35, 5)))
    }

    @Test
    fun `an offline or missing device can't make any true, and makes all false`() {
        val blinds = listOf(DeviceRef(1, "Bedroom 1"), DeviceRef(2, "Bedroom 2"))
        val anyOpen = AppCondition.DeviceState(blinds, DeviceStateKind.SHUTTER, DeviceStateCheck.ON, match = DeviceMatch.ANY)
        val allClosed = AppCondition.DeviceState(blinds, DeviceStateKind.SHUTTER, DeviceStateCheck.OFF, match = DeviceMatch.ALL)
        val closed = Device.Shutter(id = 1, name = "B", percentage = 0)
        val openButOffline = Device.Shutter(id = 2, name = "B", percentage = 80, online = false)

        assertFalse(AppConditions.deviceHolds(anyOpen, listOf(closed, openButOffline)))
        assertFalse(AppConditions.deviceHolds(allClosed, listOf(closed, openButOffline)))
        assertFalse(AppConditions.deviceHolds(allClosed, listOf(closed)))
    }

    @Test
    fun `weather, at least and at most, and a reading the service didn't give`() {
        val weather = CurrentWeather(mapOf(WeatherMeasure.CLOUD_COVER to 80.0, WeatherMeasure.RAIN to 0.0))
        val cloudy = AppCondition.Weather(WeatherMeasure.CLOUD_COVER, Comparison.AT_LEAST, 70.0, home)
        val raining = AppCondition.Weather(WeatherMeasure.RAIN, Comparison.AT_LEAST, 0.1, home)
        val dry = AppCondition.Weather(WeatherMeasure.RAIN, Comparison.AT_MOST, 0.0, home)

        assertTrue(AppConditions.weatherHolds(cloudy, weather))
        assertTrue(AppConditions.weatherHolds(cloudy.copy(value = 80.0), weather))
        assertFalse(AppConditions.weatherHolds(cloudy.copy(comparison = Comparison.AT_MOST), weather))
        assertFalse(AppConditions.weatherHolds(raining, weather))
        assertTrue(AppConditions.weatherHolds(dry, weather))
        assertFalse(AppConditions.weatherHolds(AppCondition.Weather(WeatherMeasure.SUNLIGHT, Comparison.AT_MOST, 100.0, home), weather))
    }
}
