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
        assertEquals(FALLBACK_TRAVEL_MILLIS / 2, motion.durationMillis)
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
