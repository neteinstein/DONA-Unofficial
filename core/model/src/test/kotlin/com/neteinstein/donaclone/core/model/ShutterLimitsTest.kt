package com.neteinstein.donaclone.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ShutterLimitsTest {
    @Test
    fun `a shutter without limits is shown as reported`() {
        val limits = ShutterLimits()

        assertEquals(0, limits.shownPercentage(0))
        assertEquals(5, limits.shownPercentage(5))
        assertEquals(100, limits.shownPercentage(100))
    }

    @Test
    fun `a position at or past a limit is shown as that end, and anything between as reported`() {
        val limits = ShutterLimits(closedAt = 5, openAt = 95)

        assertEquals(0, limits.shownPercentage(5))
        assertEquals(0, limits.shownPercentage(3))
        assertEquals(6, limits.shownPercentage(6))
        assertEquals(94, limits.shownPercentage(94))
        assertEquals(100, limits.shownPercentage(95))
    }

    @Test
    fun `a full close that stops short teaches the closed limit`() {
        assertEquals(ShutterLimits(closedAt = 5), ShutterLimits().learnedFrom(sentTo = 0, reportedPercentage = 5))
    }

    @Test
    fun `a full open that stops short teaches the open limit`() {
        assertEquals(ShutterLimits(openAt = 92), ShutterLimits().learnedFrom(sentTo = 100, reportedPercentage = 92))
    }

    @Test
    fun `the latest stop wins, so one that reaches the end clears the limit`() {
        val learned = ShutterLimits(closedAt = 12).learnedFrom(sentTo = 0, reportedPercentage = 4)

        assertEquals(ShutterLimits(closedAt = 4), learned)
        assertEquals(ShutterLimits(), learned.learnedFrom(sentTo = 0, reportedPercentage = 0))
    }

    @Test
    fun `a stop far from the end, or a trip part-way, teaches nothing`() {
        val limits = ShutterLimits(closedAt = 5, openAt = 95)

        assertEquals(limits, limits.learnedFrom(sentTo = 0, reportedPercentage = MAX_SHUTTER_LIMIT_INSET + 1))
        assertEquals(limits, limits.learnedFrom(sentTo = 100, reportedPercentage = 100 - MAX_SHUTTER_LIMIT_INSET - 1))
        assertEquals(limits, limits.learnedFrom(sentTo = 40, reportedPercentage = 10))
    }
}
