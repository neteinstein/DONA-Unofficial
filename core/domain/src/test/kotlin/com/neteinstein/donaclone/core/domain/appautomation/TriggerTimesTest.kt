package com.neteinstein.donaclone.core.domain.appautomation

import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.TimeOfDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class TriggerTimesTest {
    private val lisbon = ZoneId.of("Europe/Lisbon")

    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int = 0,
    ) = ZonedDateTime.of(year, month, day, hour, minute, 0, 0, lisbon)

    private fun next(
        time: TimeOfDay,
        days: Set<DayOfWeek>,
        after: ZonedDateTime,
    ): ZonedDateTime =
        Instant
            .ofEpochMilli(TriggerTimes.nextClockTime(time, days, after.toInstant().toEpochMilli(), lisbon))
            .atZone(lisbon)

    @Test
    fun `later today, or tomorrow once it has passed`() {
        val monday = at(2026, 12, 7, 7)

        assertEquals(at(2026, 12, 7, 7, 30), next(TimeOfDay(7, 30), emptySet(), monday))
        assertEquals(at(2026, 12, 8, 7, 30), next(TimeOfDay(7, 30), emptySet(), monday.withMinute(30)))
    }

    @Test
    fun `skips to the next chosen day`() {
        val fridayEvening = at(2026, 12, 11, 20)
        val weekdays = DayOfWeek.entries.toSet() - setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

        assertEquals(at(2026, 12, 14, 7, 30), next(TimeOfDay(7, 30), weekdays, fridayEvening))
    }

    @Test
    fun `a time in the hour the clocks skip happens an hour later`() {
        // Portugal goes from 01:00 to 02:00 on 29 March 2026.
        val result = next(TimeOfDay(1, 30), emptySet(), at(2026, 3, 29, 0))

        assertEquals(at(2026, 3, 29, 2, 30), result)
    }

    @Test
    fun `only time triggers and sun triggers have a next time`() {
        val home = GeoPoint(38.7223, -9.1393)
        val now = at(2026, 12, 7, 12).toInstant().toEpochMilli()

        assertNull(TriggerTimes.next(AppTrigger.Location(home, 150, LocationTransition.ARRIVE), now, lisbon))
        assertEquals(
            at(2026, 12, 7, 20).toInstant().toEpochMilli(),
            TriggerTimes.next(AppTrigger.Time(TimeOfDay(20, 0)), now, lisbon),
        )
    }
}
