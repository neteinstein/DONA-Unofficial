package com.neteinstein.donaclone.core.domain.sun

import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.SunEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.abs

class SunCalculatorTest {
    private val lisbon = GeoPoint(latitude = 38.7223, longitude = -9.1393)
    private val tromso = GeoPoint(latitude = 69.6492, longitude = 18.9553)

    private fun utc(text: String): Long = LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun assertNear(
        expected: Long,
        actual: Long?,
        toleranceMinutes: Int = 3,
    ) {
        assertNotNull(actual)
        val diffMinutes = abs(expected - actual!!) / 60_000.0
        assertTrue(
            "expected ${Instant.ofEpochMilli(expected)} but was ${Instant.ofEpochMilli(actual)}",
            diffMinutes <= toleranceMinutes,
        )
    }

    // Reference times from published almanac tables for Lisbon (UTC; Lisbon is UTC+1 in summer).

    @Test
    fun `summer solstice sunrise in Lisbon`() {
        val next = SunCalculator.next(SunEvent.SUNRISE, lisbon, offsetMinutes = 0, afterMillis = utc("2024-06-21T00:00:00"))
        assertNear(utc("2024-06-21T05:12:00"), next)
    }

    @Test
    fun `summer solstice sunset in Lisbon`() {
        val next = SunCalculator.next(SunEvent.SUNSET, lisbon, offsetMinutes = 0, afterMillis = utc("2024-06-21T12:00:00"))
        assertNear(utc("2024-06-21T20:05:00"), next)
    }

    @Test
    fun `winter solstice sunrise and sunset in Lisbon`() {
        val after = utc("2024-12-21T00:00:00")
        assertNear(utc("2024-12-21T07:51:00"), SunCalculator.next(SunEvent.SUNRISE, lisbon, 0, after))
        assertNear(utc("2024-12-21T17:18:00"), SunCalculator.next(SunEvent.SUNSET, lisbon, 0, after))
    }

    @Test
    fun `an event already past today rolls over to tomorrow`() {
        val next = SunCalculator.next(SunEvent.SUNRISE, lisbon, offsetMinutes = 0, afterMillis = utc("2024-06-21T09:00:00"))
        assertNear(utc("2024-06-22T05:12:00"), next)
    }

    @Test
    fun `the offset shifts the time and decides which day is next`() {
        // Sunset is ~20:05; 30 minutes before is ~19:35, which is still ahead at 19:00.
        val before = SunCalculator.next(SunEvent.SUNSET, lisbon, offsetMinutes = -30, afterMillis = utc("2024-06-21T19:00:00"))
        assertNear(utc("2024-06-21T19:35:00"), before)

        // ...but 30 minutes after sunset is behind us by 21:00 today, so it's tomorrow's.
        val after = SunCalculator.next(SunEvent.SUNSET, lisbon, offsetMinutes = 30, afterMillis = utc("2024-06-21T21:00:00"))
        assertNear(utc("2024-06-22T20:35:00"), after)
    }

    @Test
    fun `no sunrise during the polar night, so the next one is weeks away`() {
        val solstice = utc("2024-12-21T00:00:00")
        val dayIndex = solstice / 86_400_000L
        assertNull(SunCalculator.eventOn(dayIndex, SunEvent.SUNRISE, tromso))

        val next = SunCalculator.next(SunEvent.SUNRISE, tromso, offsetMinutes = 0, afterMillis = solstice)
        assertNotNull(next)
        val daysAway = (next!! - solstice) / 86_400_000L
        assertTrue("polar night ends mid-January, was $daysAway days away", daysAway in 20L..30L)
    }

    @Test
    fun `sunrise always comes before sunset on the same day`() {
        val day = utc("2024-03-20T00:00:00") / 86_400_000L
        val rise = SunCalculator.eventOn(day, SunEvent.SUNRISE, lisbon)!!
        val set = SunCalculator.eventOn(day, SunEvent.SUNSET, lisbon)!!
        assertTrue(rise < set)
        // Around the equinox, day and night are close to 12 hours each.
        assertEquals(12.1, (set - rise) / 3_600_000.0, 0.2)
    }
}
