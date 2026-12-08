package com.neteinstein.donaclone.core.data

import com.neteinstein.donaclone.core.data.automationicon.AutomationIconRepositoryImpl
import com.neteinstein.donaclone.core.model.AutomationRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutomationIconKeyTest {
    @Test
    fun `scene and app automation keys round-trip and never collide`() {
        val scene = AutomationRef.HubScene(12)
        val app = AutomationRef.OnPhone(12L)

        assertEquals("s12", AutomationIconRepositoryImpl.keyOf(scene))
        assertEquals("a12", AutomationIconRepositoryImpl.keyOf(app))
        assertEquals(scene, AutomationIconRepositoryImpl.refOf("s12"))
        assertEquals(app, AutomationIconRepositoryImpl.refOf("a12"))
    }

    @Test
    fun `an unreadable key is ignored`() {
        assertNull(AutomationIconRepositoryImpl.refOf("x3"))
        assertNull(AutomationIconRepositoryImpl.refOf("sabc"))
    }
}
