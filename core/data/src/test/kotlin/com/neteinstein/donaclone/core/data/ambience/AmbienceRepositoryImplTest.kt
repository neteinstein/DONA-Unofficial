package com.neteinstein.donaclone.core.data.ambience

import com.neteinstein.donaclone.core.domain.repository.ShutterInversionRepository
import com.neteinstein.donaclone.core.network.api.AmbienceSnapshot
import com.neteinstein.donaclone.core.network.api.DomotalkApi
import com.neteinstein.donaclone.core.network.dto.AmbienceDto
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class AmbienceRepositoryImplTest {
    private val api = mockk<DomotalkApi>()
    private val shutterInversion =
        mockk<ShutterInversionRepository>().also {
            every { it.observeInvertedShutterIds() } returns MutableStateFlow(emptySet())
        }
    private val repository = AmbienceRepositoryImpl(api, shutterInversion)

    private fun snapshot(isPlaying: Boolean): AmbienceSnapshot {
        val raw = Json.parseToJsonElement("""{"id":5,"name":"Movie night","isPlaying":$isPlaying,"enabled":true}""").jsonObject
        return AmbienceSnapshot(AmbienceDto(id = 5, name = "Movie night", isPlaying = isPlaying), raw)
    }

    @Test
    fun `a pushed ambience change maps to the domain model and refreshes the raw cache`() =
        runTest {
            val pushed = snapshot(isPlaying = true)
            every { api.observeAmbienceUpdates() } returns flowOf(pushed)
            coEvery { api.sendAmbienceAction(any(), any()) } just Runs

            val updates = repository.observeAmbienceUpdates().toList()
            repository.triggerAmbience(5, run = false)

            assertEquals(listOf(true), updates.map { it.isPlaying })
            // Never read, only pushed: a stop can still be built, and from the pushed object.
            coVerify { api.sendAmbienceAction(pushed.raw, false) }
        }
}
