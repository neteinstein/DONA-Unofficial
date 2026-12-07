package com.neteinstein.donaclone.core.common

import java.time.ZoneId

/**
 * Testable indirection over the wall clock, for the same reason as [DispatcherProvider]: a
 * ViewModel that estimates how far along something is (a blind mid-travel, a scenario mid-run)
 * needs "now", and a unit test needs to control it alongside a `TestDispatcher`'s virtual time.
 *
 * Wall-clock (epoch) millis rather than a monotonic source, because Compose UI reads the same
 * clock to animate progress from a ViewModel-stamped start time.
 */
fun interface Clock {
    fun nowMillis(): Long

    /** The phone's time zone, for anything set by the clock on the wall ("at 07:30"). */
    fun zone(): ZoneId = ZoneId.systemDefault()
}

class DefaultClock : Clock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
