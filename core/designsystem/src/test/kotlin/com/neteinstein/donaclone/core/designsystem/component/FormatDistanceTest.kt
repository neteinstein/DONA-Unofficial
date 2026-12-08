package com.neteinstein.donaclone.core.designsystem.component

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatDistanceTest {
    @Test
    fun `under a kilometre is in metres`() {
        assertEquals("80 m", formatDistance(80))
        assertEquals("999 m", formatDistance(999))
    }

    @Test
    fun `a few kilometres keep one decimal, dropped when it's zero`() {
        assertEquals("1 km", formatDistance(1_000))
        assertEquals("1.6 km", formatDistance(1_620))
        assertEquals("2 km", formatDistance(1_960))
        assertEquals("10 km", formatDistance(9_960))
    }

    @Test
    fun `ten kilometres and more are whole kilometres`() {
        assertEquals("12 km", formatDistance(12_400))
        assertEquals("13 km", formatDistance(12_500))
    }
}
