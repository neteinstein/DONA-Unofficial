package com.neteinstein.donaclone.core.domain.usecase

import app.cash.turbine.test
import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.domain.repository.DeviceMotionRepository
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceMotion
import com.neteinstein.donaclone.core.model.DeviceUpdate
import com.neteinstein.donaclone.core.model.MotionDirection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceMotionUseCasesTest {
    private class InMemoryMotions : DeviceMotionRepository {
        val motions = MutableStateFlow<Map<Int, DeviceMotion>>(emptyMap())

        override fun observeMotions(): StateFlow<Map<Int, DeviceMotion>> = motions

        override fun start(
            key: Int,
            motion: DeviceMotion,
        ) {
            motions.value += (key to motion)
        }

        override fun end(key: Int) {
            motions.value -= key
        }

        val fullTravelMillis = mutableMapOf<Int, Long>()

        override fun learnedFullTravelMillis(key: Int): Long? = fullTravelMillis[key]

        override fun learnFullTravel(
            key: Int,
            millis: Long,
        ) {
            fullTravelMillis[key] = millis
        }
    }

    private val repository = InMemoryMotions()

    private fun TestScope.clock() = Clock { currentTime }

    /** Full travel 0 -> 100% in 20 s. */
    private val timedBlind = Device.Shutter(id = 1, name = "Blind", percentage = 0, processDurationSeconds = 20)
    private val untimedBlind = Device.Shutter(id = 2, name = "Blind", percentage = 0)

    @Test
    fun `each motion drops out of the observed map when it runs out`() =
        runTest {
            val start = StartShutterMotionUseCase(repository, clock())
            start(timedBlind, 50) // 10 s
            start(timedBlind.copy(id = 3), 100) // 20 s

            ObserveDeviceMotionsUseCase(repository, clock())().test {
                assertEquals(setOf(1, 3), awaitItem().keys)
                advanceTimeBy(10_001)
                assertEquals(setOf(3), awaitItem().keys)
                advanceTimeBy(10_000)
                assertTrue(awaitItem().isEmpty())
            }
        }

    @Test
    fun `a trip to where the shutter already is shows nothing`() =
        runTest {
            StartShutterMotionUseCase(repository, clock())(timedBlind, 0)

            assertNull(GetDeviceMotionUseCase(repository, clock())(1))
        }

    @Test
    fun `stopping estimates the position along the way and ends the motion`() =
        runTest {
            StartShutterMotionUseCase(repository, clock())(timedBlind, 100)
            advanceTimeBy(5_000)

            val stop = StopShutterMotionUseCase(repository, clock())(timedBlind)

            assertEquals(ShutterStop(percentage = 25, direction = MotionDirection.OPENING), stop)
            assertTrue(repository.motions.value.isEmpty())
        }

    @Test
    fun `stopping a shutter that isn't moving does nothing`() =
        runTest {
            assertNull(StopShutterMotionUseCase(repository, clock())(timedBlind))
        }

    @Test
    fun `the hub reporting where a shutter stopped ends its motion, timed or not`() =
        runTest {
            val start = StartShutterMotionUseCase(repository, clock())
            start(untimedBlind, 100)
            start(timedBlind, 100)
            val settle = SettleShutterMotionUseCase(repository, clock())

            settle(DeviceUpdate.Percentage(deviceId = 2, percentage = 0)) // still where it started
            settle(DeviceUpdate.Percentage(deviceId = 1, percentage = 0))
            settle(DeviceUpdate.Percentage(deviceId = 2, percentage = 100)) // at once: the hub echoing the command
            assertEquals(setOf(1, 2), repository.motions.value.keys)

            advanceTimeBy(10_000)
            settle(DeviceUpdate.Percentage(deviceId = 2, percentage = 100))
            settle(DeviceUpdate.Percentage(deviceId = 1, percentage = 60)) // stopped short, by a wall switch say
            assertTrue(repository.motions.value.isEmpty())
        }

    @Test
    fun `arriving teaches the shutter's real speed, which times its next move`() =
        runTest {
            val start = StartShutterMotionUseCase(repository, clock())
            start(timedBlind, 100) // the hub says 20 s
            advanceTimeBy(8_000)

            SettleShutterMotionUseCase(repository, clock())(DeviceUpdate.Percentage(deviceId = 1, percentage = 100))
            assertEquals(8_000L, repository.learnedFullTravelMillis(1))

            start(timedBlind.copy(percentage = 100), 50)
            assertEquals(4_000L, repository.motions.value.getValue(1).durationMillis)
        }

    @Test
    fun `stopping short of the target teaches nothing about the speed`() =
        runTest {
            StartShutterMotionUseCase(repository, clock())(timedBlind, 100)
            advanceTimeBy(8_000)

            SettleShutterMotionUseCase(repository, clock())(DeviceUpdate.Percentage(deviceId = 1, percentage = 60))

            assertNull(repository.learnedFullTravelMillis(1))
        }

    @Test
    fun `a report after the estimate ran out still ends the motion and teaches the longer time`() =
        runTest {
            StartShutterMotionUseCase(repository, clock())(timedBlind, 100) // estimated 20 s
            advanceTimeBy(30_000)

            SettleShutterMotionUseCase(repository, clock())(DeviceUpdate.Percentage(deviceId = 1, percentage = 100))

            assertTrue(repository.motions.value.isEmpty())
            assertEquals(30_000L, repository.learnedFullTravelMillis(1))
        }
}
