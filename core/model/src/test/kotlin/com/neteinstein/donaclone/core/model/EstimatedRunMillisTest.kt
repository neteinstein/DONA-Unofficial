package com.neteinstein.donaclone.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class EstimatedRunMillisTest {
    private fun action(
        delayFromLast: Long = 0,
        withLast: Boolean = false,
        duration: Long? = null,
    ) = ActionDraft(
        type = AutomationActionType.BINARY_OUT,
        device = 1,
        deviceType = DpuDeviceCode.BINARY_OUT.wireValue,
        action = 1,
        delayFromLast = delayFromLast,
        withLast = withLast,
        duration = duration,
    )

    @Test
    fun `a chain with no delays runs instantly`() {
        assertEquals(0L, estimatedRunMillis(listOf(action(), action(), action())))
        assertEquals(0L, estimatedRunMillis(emptyList()))
    }

    @Test
    fun `sequential delays add up`() {
        assertEquals(15_000L, estimatedRunMillis(listOf(action(), action(delayFromLast = 5_000), action(delayFromLast = 10_000))))
    }

    @Test
    fun `an action with the previous one is timed from that one's start, not its end`() {
        // A turns on for a minute; B fires 2 s after A starts, so the run ends when A does.
        val run = listOf(action(duration = 60_000), action(delayFromLast = 2_000, withLast = true))

        assertEquals(60_000L, estimatedRunMillis(run))
    }

    @Test
    fun `an action after the previous one waits for its duration to elapse`() {
        val run = listOf(action(duration = 60_000), action(delayFromLast = 2_000))

        assertEquals(62_000L, estimatedRunMillis(run))
    }

    @Test
    fun `negative values from a malformed entry don't shorten the run`() {
        assertEquals(5_000L, estimatedRunMillis(listOf(action(delayFromLast = 5_000), action(delayFromLast = -3_000, duration = -1))))
    }
}
