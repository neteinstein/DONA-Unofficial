package com.neteinstein.donaclone.core.domain.usecase

import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.repository.AmbienceRepository
import com.neteinstein.donaclone.core.domain.repository.AuthRepository
import com.neteinstein.donaclone.core.domain.repository.DeviceRepository
import com.neteinstein.donaclone.core.domain.repository.HouseRepository
import com.neteinstein.donaclone.core.domain.repository.PhoneContextRepository
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppCondition
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.AuthSession
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.DeviceStateCheck
import com.neteinstein.donaclone.core.model.DeviceStateKind
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.House
import com.neteinstein.donaclone.core.model.PlacePresence
import com.neteinstein.donaclone.core.model.SessionStatus
import com.neteinstein.donaclone.core.model.SunPeriod
import com.neteinstein.donaclone.core.model.TimeOfDay
import com.neteinstein.donaclone.core.model.WifiTransition
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class RunAppAutomationUseCaseTest {
    private val sessionState = MutableStateFlow(SessionStatus.DISCONNECTED)
    private val authRepository =
        mockk<AuthRepository>(relaxUnitFun = true) {
            every { this@mockk.sessionState } returns this@RunAppAutomationUseCaseTest.sessionState
            every { currentSession } returns null
        }
    private val houseRepository = mockk<HouseRepository>()
    private val deviceRepository = mockk<DeviceRepository>()
    private val ambienceRepository = mockk<AmbienceRepository>()
    private val phoneContextRepository = mockk<PhoneContextRepository>()

    /** Monday 7 December 2026, 21:30 in Lisbon: after dark. */
    private val clock =
        object : Clock {
            override fun nowMillis() = ZonedDateTime.of(2026, 12, 7, 21, 30, 0, 0, LISBON).toInstant().toEpochMilli()

            override fun zone(): ZoneId = LISBON
        }
    private val useCase =
        RunAppAutomationUseCase(authRepository, houseRepository, deviceRepository, ambienceRepository, phoneContextRepository, clock)

    private val house = House(name = "Home", localIp = "192.168.1.50", username = "alice", password = "secret")
    private val session = AuthSession(token = "t", userId = 1, userName = "alice", houseName = "Home")
    private val lightsOn = DeviceCommand.SetBinaryOutput(deviceId = 7, turnOn = true)

    private val automation =
        AppAutomation(
            id = 1,
            houseName = "Home",
            name = "Welcome home",
            trigger = AppTrigger.Wifi(ssid = "HomeNet", transition = WifiTransition.CONNECT),
            actions =
                listOf(
                    AppAction.ControlDevice(deviceName = "Hall light", command = lightsOn),
                    AppAction.RunScene(ambienceId = 3, ambienceName = "Evening"),
                ),
        )

    private val home = GeoPoint(38.7223, -9.1393)
    private val hallLightOff = AppCondition.DeviceState(7, "Hall light", DeviceStateKind.SWITCH, DeviceStateCheck.OFF)
    private val doorClosed = AppCondition.DeviceState(8, "Front door", DeviceStateKind.SENSOR, DeviceStateCheck.OFF)

    private fun signsIn() {
        coEvery { houseRepository.getHouse("Home") } returns house
        coEvery { authRepository.login(house) } returns DonaResult.Success(session)
    }

    private fun hubAcceptsEverything() {
        coEvery { deviceRepository.getOutputDevices() } returns DonaResult.Success(emptyList())
        coEvery { ambienceRepository.getAmbiences() } returns DonaResult.Success(emptyList())
        coEvery { deviceRepository.sendCommand(any()) } returns DonaResult.Success(Unit)
        coEvery { ambienceRepository.triggerAmbience(any(), any()) } returns DonaResult.Success(Unit)
    }

    @Test
    fun `with no session it signs in, runs the actions in order, then signs out`() =
        runTest {
            hubAcceptsEverything()
            coEvery { houseRepository.getHouse("Home") } returns house
            coEvery { authRepository.login(house) } returns DonaResult.Success(session)

            val result = useCase(automation)

            assertEquals(AppAutomationOutcome.Ran, (result as DonaResult.Success).data)
            coVerifyOrder {
                authRepository.login(house)
                deviceRepository.sendCommand(lightsOn)
                ambienceRepository.triggerAmbience(3, run = true)
                authRepository.logout()
            }
        }

    @Test
    fun `reuses a live session for the same house and leaves it open`() =
        runTest {
            hubAcceptsEverything()
            every { authRepository.currentSession } returns session
            sessionState.value = SessionStatus.CONNECTED

            val result = useCase(automation)

            assertTrue(result is DonaResult.Success)
            coVerify(exactly = 0) { authRepository.login(any()) }
            coVerify(exactly = 0) { authRepository.logout() }
            coVerify { deviceRepository.sendCommand(lightsOn) }
        }

    @Test
    fun `reconnects a dropped session for the same house without signing out after`() =
        runTest {
            hubAcceptsEverything()
            every { authRepository.currentSession } returns session
            coEvery { houseRepository.getHouse("Home") } returns house
            coEvery { authRepository.login(house) } returns DonaResult.Success(session)

            useCase(automation)

            coVerify { authRepository.login(house) }
            coVerify(exactly = 0) { authRepository.logout() }
        }

    @Test
    fun `never takes over a session open on another house`() =
        runTest {
            every { authRepository.currentSession } returns session.copy(houseName = "Beach")
            sessionState.value = SessionStatus.CONNECTED

            val result = useCase(automation)

            assertTrue(result is DonaResult.Error)
            coVerify(exactly = 0) { authRepository.login(any()) }
            coVerify(exactly = 0) { deviceRepository.sendCommand(any()) }
        }

    @Test
    fun `a failed sign-in is reported and nothing is sent`() =
        runTest {
            coEvery { houseRepository.getHouse("Home") } returns house
            coEvery { authRepository.login(house) } returns DonaResult.Error(DonaFailure.Unreachable("offline"))

            val result = useCase(automation)

            assertEquals(DonaFailure.Unreachable("offline"), (result as DonaResult.Error).failure)
            coVerify(exactly = 0) { deviceRepository.sendCommand(any()) }
            coVerify(exactly = 0) { authRepository.logout() }
        }

    @Test
    fun `one failed action doesn't stop the rest, and still signs out`() =
        runTest {
            hubAcceptsEverything()
            coEvery { houseRepository.getHouse("Home") } returns house
            coEvery { authRepository.login(house) } returns DonaResult.Success(session)
            val rejected = DonaFailure.RequestRejected(code = 403, message = "no")
            coEvery { deviceRepository.sendCommand(lightsOn) } returns DonaResult.Error(rejected)

            val result = useCase(automation)

            assertEquals(rejected, (result as DonaResult.Error).failure)
            coVerify { ambienceRepository.triggerAmbience(3, run = true) }
            coVerify { authRepository.logout() }
        }

    @Test
    fun `a house that is no longer saved is reported`() =
        runTest {
            coEvery { houseRepository.getHouse("Home") } returns null

            val result = useCase(automation)

            assertTrue((result as DonaResult.Error).failure is DonaFailure.NotAuthenticated)
        }

    @Test
    fun `a condition the phone can check that doesn't hold skips the run without signing in`() =
        runTest {
            val morning = AppCondition.TimeWindow(TimeOfDay(6, 0), TimeOfDay(9, 0))

            val result = useCase(automation.copy(conditions = listOf(morning)))

            assertEquals(AppAutomationOutcome.Skipped(morning), (result as DonaResult.Success).data)
            coVerify(exactly = 0) { authRepository.login(any()) }
            coVerify(exactly = 0) { deviceRepository.sendCommand(any()) }
        }

    @Test
    fun `when every condition holds, it runs, looking the location up only once`() =
        runTest {
            hubAcceptsEverything()
            signsIn()
            coEvery { phoneContextRepository.currentLocation() } returns GeoPoint(38.7224, -9.1394)
            every { phoneContextRepository.currentWifiSsid() } returns "HomeNet"
            coEvery { deviceRepository.getOutputDevices() } returns
                DonaResult.Success(listOf(Device.BinaryOutput(id = 7, name = "Hall light", isOn = false)))
            coEvery { deviceRepository.getInputDevices() } returns
                DonaResult.Success(listOf(Device.BinaryInput(id = 8, name = "Front door", isActive = false)))
            val conditions =
                listOf(
                    AppCondition.Sun(SunPeriod.DARK, offsetMinutes = 0, location = home),
                    AppCondition.Location(home, radiusMeters = 150, presence = PlacePresence.AT),
                    AppCondition.Location(home, radiusMeters = 1_000, presence = PlacePresence.AT),
                    AppCondition.Wifi("HomeNet", connected = true),
                    AppCondition.TimeWindow(TimeOfDay(18, 0), TimeOfDay(23, 0), setOf(DayOfWeek.MONDAY)),
                    hallLightOff,
                    doorClosed,
                )

            val result = useCase(automation.copy(conditions = conditions))

            assertEquals(AppAutomationOutcome.Ran, (result as DonaResult.Success).data)
            coVerify(exactly = 1) { phoneContextRepository.currentLocation() }
            coVerify { deviceRepository.sendCommand(lightsOn) }
        }

    @Test
    fun `a device in the wrong state skips the actions, and still signs out`() =
        runTest {
            hubAcceptsEverything()
            signsIn()
            coEvery { deviceRepository.getOutputDevices() } returns
                DonaResult.Success(listOf(Device.BinaryOutput(id = 7, name = "Hall light", isOn = true)))

            val result = useCase(automation.copy(conditions = listOf(hallLightOff)))

            assertEquals(AppAutomationOutcome.Skipped(hallLightOff), (result as DonaResult.Success).data)
            coVerify(exactly = 0) { deviceRepository.sendCommand(any()) }
            coVerify(exactly = 0) { deviceRepository.getInputDevices() }
            coVerify { authRepository.logout() }
        }

    @Test
    fun `not being able to read the devices is a failure, so the run is retried`() =
        runTest {
            signsIn()
            coEvery { deviceRepository.getInputDevices() } returns DonaResult.Error(DonaFailure.Unreachable("offline"))

            val result = useCase(automation.copy(conditions = listOf(doorClosed)))

            assertEquals(DonaFailure.Unreachable("offline"), (result as DonaResult.Error).failure)
            coVerify(exactly = 0) { deviceRepository.sendCommand(any()) }
        }

    @Test
    fun `run now ignores the conditions`() =
        runTest {
            hubAcceptsEverything()
            signsIn()
            val away = AppCondition.Location(home, radiusMeters = 150, presence = PlacePresence.AWAY)

            val result = useCase(automation.copy(conditions = listOf(away, hallLightOff)), checkConditions = false)

            assertEquals(AppAutomationOutcome.Ran, (result as DonaResult.Success).data)
            coVerify(exactly = 0) { phoneContextRepository.currentLocation() }
            coVerify { deviceRepository.sendCommand(lightsOn) }
        }

    private companion object {
        val LISBON: ZoneId = ZoneId.of("Europe/Lisbon")
    }
}
