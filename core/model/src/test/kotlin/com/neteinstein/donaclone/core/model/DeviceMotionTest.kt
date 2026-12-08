package com.neteinstein.donaclone.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceMotionTest {
    private val blind = Device.Shutter(id = 1, name = "Blind", percentage = 20, processDurationSeconds = 30)

    @Test
    fun `a shutter's travel takes its distance's share of the full-travel time`() {
        val motion = shutterMotion(blind, toPercentage = 100, nowMillis = 1_000)

        assertEquals(MotionDirection.OPENING, motion.direction)
        assertEquals(24_000L, motion.durationMillis) // 80% of 30 s
        assertTrue(motion.durationKnown)
        assertEquals(25_000L, motion.endsAtMillis)
    }

    @Test
    fun `closing reads as closing`() {
        assertEquals(MotionDirection.CLOSING, shutterMotion(blind, toPercentage = 0, nowMillis = 0).direction)
    }

    @Test
    fun `a shutter with no processDuration falls back to a guessed travel time`() {
        val motion = shutterMotion(blind.copy(processDurationSeconds = null), toPercentage = 70, nowMillis = 0)

        assertFalse(motion.durationKnown)
        assertFalse(motion.tracksPosition)
        assertEquals(FALLBACK_TRAVEL_MILLIS / 2, motion.durationMillis)
    }

    @Test
    fun `a shutter with no processDuration keeps moving until the hub reports, within a timeout`() {
        val motion = shutterMotion(blind.copy(processDurationSeconds = null), toPercentage = 100, nowMillis = 0)

        assertTrue(motion.awaitsPositionReport)
        assertTrue(motion.isActiveAt(FALLBACK_TRAVEL_MILLIS + 1))
        assertFalse(motion.isActiveAt(UNREPORTED_TRAVEL_TIMEOUT_MILLIS))
    }

    @Test
    fun `a reported position settles a motion awaiting it unless it's the starting one`() {
        val motion = shutterMotion(blind.copy(processDurationSeconds = null), toPercentage = 100, nowMillis = 0)

        assertTrue(motion.isSettledBy(100, atMillis = 10_000))
        assertTrue(motion.isSettledBy(65, atMillis = 10_000))
        assertFalse(motion.isSettledBy(20, atMillis = 10_000))
    }

    @Test
    fun `a timed shutter tracks its position, and the hub's report still ends it before its estimate`() {
        val motion = shutterMotion(blind, toPercentage = 100, nowMillis = 0)

        assertTrue(motion.tracksPosition)
        assertFalse(motion.awaitsPositionReport)
        assertTrue(motion.isSettledBy(100, atMillis = 10_000))
        assertFalse(motion.isSettledBy(20, atMillis = 10_000))
    }

    @Test
    fun `the target reported sooner than a blind could get there is the hub echoing the command`() {
        val motion = shutterMotion(blind, toPercentage = 100, nowMillis = 0)

        assertFalse(motion.isSettledBy(100, atMillis = 200))
        // Somewhere else, even at once, is a stop (a wall switch, an obstacle).
        assertTrue(motion.isSettledBy(40, atMillis = 200))
    }

    @Test
    fun `a motion without positions isn't settled by a reported position`() {
        val garage = DeviceMotion(direction = MotionDirection.OPENING, startedAtMillis = 0, durationMillis = 1_000, durationKnown = false)

        assertFalse(garage.isSettledBy(100, atMillis = 10_000))
    }

    @Test
    fun `a processDuration no real blind could have counts as unknown`() {
        // Read as seconds, 2,000 would be over half an hour for one full travel.
        val motion = shutterMotion(blind.copy(processDurationSeconds = 2_000), toPercentage = 100, nowMillis = 0)

        assertFalse(motion.durationKnown)
        assertTrue(motion.awaitsPositionReport)
        assertEquals(FALLBACK_TRAVEL_MILLIS * 80 / 100, motion.durationMillis)
    }

    @Test
    fun `a travel time measured on an earlier move wins over processDuration`() {
        val motion = shutterMotion(blind, toPercentage = 100, nowMillis = 0, learnedFullTravelMillis = 15_000)

        assertTrue(motion.durationKnown)
        assertEquals(12_000L, motion.durationMillis) // 80% of 15 s, not of the hub's 30 s
    }

    @Test
    fun `an implausible measured travel time is ignored`() {
        val motion = shutterMotion(blind, toPercentage = 100, nowMillis = 0, learnedFullTravelMillis = 500)

        assertEquals(24_000L, motion.durationMillis) // back to 80% of the hub's 30 s
    }

    @Test
    fun `arriving times a full travel from the distance covered`() {
        val motion = shutterMotion(blind, toPercentage = 100, nowMillis = 1_000)

        // 20% -> 100% in 16 s is 20 s for 0 -> 100%.
        assertEquals(20_000L, motion.measuredFullTravelMillisAt(17_000))
    }

    @Test
    fun `a short hop or an implausible time teaches nothing`() {
        assertNull(shutterMotion(blind, toPercentage = 30, nowMillis = 0).measuredFullTravelMillisAt(3_000))
        // Arriving the moment it was sent: the hub echoing the target, not the blind arriving.
        assertNull(shutterMotion(blind, toPercentage = 100, nowMillis = 0).measuredFullTravelMillisAt(200))
        assertNull(shutterMotion(blind, toPercentage = 100, nowMillis = 0).measuredFullTravelMillisAt(600_000))
    }

    @Test
    fun `a zero processDuration counts as unknown rather than instant`() {
        assertFalse(shutterMotion(blind.copy(processDurationSeconds = 0), toPercentage = 100, nowMillis = 0).durationKnown)
    }

    @Test
    fun `position is interpolated along the way and held at either end`() {
        val motion = shutterMotion(blind, toPercentage = 100, nowMillis = 0)

        assertEquals(20, motion.estimatedPercentageAt(-5_000))
        assertEquals(60, motion.estimatedPercentageAt(12_000))
        assertEquals(100, motion.estimatedPercentageAt(60_000))
    }

    @Test
    fun `a motion is active until its travel time is up`() {
        val motion = shutterMotion(blind, toPercentage = 100, nowMillis = 0)

        assertTrue(motion.isActiveAt(23_999))
        assertFalse(motion.isActiveAt(24_000))
    }

    @Test
    fun `a motion without positions has no position estimate`() {
        val garage =
            DeviceMotion(
                direction = MotionDirection.OPENING,
                startedAtMillis = 0,
                durationMillis = FALLBACK_TRAVEL_MILLIS,
                durationKnown = false,
            )

        assertNull(garage.estimatedPercentageAt(5_000))
    }
}
