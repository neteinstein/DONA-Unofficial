package com.neteinstein.donaclone.core.database.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.neteinstein.donaclone.core.model.ShutterLimits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ShutterLimitsPreferencesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val preferences by lazy {
        ShutterLimitsPreferences(
            PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("test.preferences_pb") },
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `limits round-trip through their stored form, in id order`() {
        val limits = mapOf(9 to ShutterLimits(openAt = 92), 2 to ShutterLimits(closedAt = 5, openAt = 95))

        assertEquals("2:5:95,9:0:92", encodeShutterLimits(limits))
        assertEquals(limits, decodeShutterLimits(encodeShutterLimits(limits)))
    }

    @Test
    fun `nothing stored, or an entry that doesn't parse, reads as no limits`() {
        assertEquals(emptyMap<Int, ShutterLimits>(), decodeShutterLimits(null))
        assertEquals(mapOf(2 to ShutterLimits(closedAt = 5)), decodeShutterLimits("2:5:100,x:1:2,3:4"))
    }

    @Test
    fun `limits are kept per house, and going back to no limits drops the entry`() =
        runBlocking {
            preferences.setLimits("Home", deviceId = 2, limits = ShutterLimits(closedAt = 5))
            preferences.setLimits("Home", deviceId = 3, limits = ShutterLimits(openAt = 90))

            assertEquals(mapOf(2 to ShutterLimits(closedAt = 5), 3 to ShutterLimits(openAt = 90)), preferences.limits("Home").first())
            assertEquals(emptyMap<Int, ShutterLimits>(), preferences.limits("Beach").first())

            preferences.setLimits("Home", deviceId = 2, limits = ShutterLimits())

            assertEquals(mapOf(3 to ShutterLimits(openAt = 90)), preferences.limits("Home").first())
        }
}
