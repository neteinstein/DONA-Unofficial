package com.neteinstein.donaclone.core.automation.wifi

import com.neteinstein.donaclone.core.automation.wifi.WifiTransitionRules.DISCONNECT_GRACE_MILLIS
import org.junit.Assert.assertEquals
import org.junit.Test

class WifiTransitionRulesTest {
    private val onHome = WifiState(observed = true, confirmedSsid = "HomeNet")

    @Test
    fun `the very first reading only sets the starting point`() {
        val (state, decision) = WifiTransitionRules.decide(WifiState(), "HomeNet", nowMillis = 0)

        assertEquals(onHome, state)
        assertEquals(WifiDecision.NoChange, decision)
    }

    @Test
    fun `joining a network counts at once`() {
        val (state, decision) = WifiTransitionRules.decide(WifiState(observed = true), "HomeNet", nowMillis = 0)

        assertEquals(onHome, state)
        assertEquals(WifiDecision.Changed(previousSsid = null, currentSsid = "HomeNet"), decision)
    }

    @Test
    fun `hopping straight to another network counts as leaving one and joining the other`() {
        val (_, decision) = WifiTransitionRules.decide(onHome, "Office", nowMillis = 0)

        assertEquals(WifiDecision.Changed(previousSsid = "HomeNet", currentSsid = "Office"), decision)
    }

    @Test
    fun `dropping off waits for the grace period before it counts`() {
        val (waiting, first) = WifiTransitionRules.decide(onHome, null, nowMillis = 1_000)
        assertEquals(WifiDecision.ConfirmLater, first)
        assertEquals(1_000L, waiting.disconnectedSinceMillis)
        assertEquals("HomeNet", waiting.confirmedSsid)

        val (stillWaiting, early) = WifiTransitionRules.decide(waiting, null, nowMillis = 1_000 + DISCONNECT_GRACE_MILLIS - 1)
        assertEquals(WifiDecision.NoChange, early)
        assertEquals(waiting, stillWaiting)

        val (settled, confirmed) = WifiTransitionRules.decide(waiting, null, nowMillis = 1_000 + DISCONNECT_GRACE_MILLIS)
        assertEquals(WifiDecision.Changed(previousSsid = "HomeNet", currentSsid = null), confirmed)
        assertEquals(WifiState(observed = true, confirmedSsid = null), settled)
    }

    @Test
    fun `coming back within the grace period is no change at all`() {
        val (waiting, _) = WifiTransitionRules.decide(onHome, null, nowMillis = 0)

        val (state, decision) = WifiTransitionRules.decide(waiting, "HomeNet", nowMillis = 30_000)

        assertEquals(WifiDecision.NoChange, decision)
        assertEquals(onHome, state)
    }
}
