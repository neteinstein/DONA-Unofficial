package com.neteinstein.donaclone.feature.ambiences.appautomation

import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.usecase.DeleteAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAmbiencesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentLocationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentSessionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentWifiSsidUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetDevicesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetNextSunEventUseCase
import com.neteinstein.donaclone.core.domain.usecase.RunAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.SaveAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.SyncAppAutomationsUseCase
import com.neteinstein.donaclone.core.model.Ambience
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.AuthSession
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.WifiTransition
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppAutomationEditorViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val getAppAutomation = mockk<GetAppAutomationUseCase>()
    private val saveAppAutomation = mockk<SaveAppAutomationUseCase>()
    private val deleteAppAutomation = mockk<DeleteAppAutomationUseCase>(relaxed = true)
    private val runAppAutomation = mockk<RunAppAutomationUseCase>()
    private val syncAppAutomations = mockk<SyncAppAutomationsUseCase>(relaxed = true)
    private val getDevices = mockk<GetDevicesUseCase>()
    private val getAmbiences = mockk<GetAmbiencesUseCase>()
    private val getCurrentSession = mockk<GetCurrentSessionUseCase>()
    private val getCurrentLocation = mockk<GetCurrentLocationUseCase>()
    private val getCurrentWifiSsid = mockk<GetCurrentWifiSsidUseCase>()
    private val getNextSunEvent = mockk<GetNextSunEventUseCase>()

    private val home = GeoPoint(38.7223, -9.1393)
    private val hallLight = Device.BinaryOutput(id = 7, name = "Hall light", isOn = false)
    private val doorSensor = Device.BinaryInput(id = 8, name = "Door", isActive = false)
    private val evening = Ambience(id = 3, name = "Evening", isPlaying = false, enabled = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { getCurrentSession() } returns AuthSession(token = "t", userId = 1, userName = "alice", houseName = "Home")
        coEvery { getDevices() } returns DonaResult.Success(listOf(hallLight, doorSensor))
        coEvery { getAmbiences() } returns DonaResult.Success(listOf(evening))
        coEvery { getCurrentLocation() } returns home
        every { getNextSunEvent(any(), any(), any()) } returns 1_000L
        coEvery { saveAppAutomation(any()) } returns DonaResult.Success(1L)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(id: Long? = null) =
        AppAutomationEditorViewModel(
            automationId = id,
            getAppAutomation = getAppAutomation,
            saveAppAutomation = saveAppAutomation,
            deleteAppAutomation = deleteAppAutomation,
            runAppAutomation = runAppAutomation,
            syncAppAutomations = syncAppAutomations,
            getDevices = getDevices,
            getAmbiences = getAmbiences,
            getCurrentSession = getCurrentSession,
            getCurrentLocation = getCurrentLocation,
            getCurrentWifiSsid = getCurrentWifiSsid,
            getNextSunEvent = getNextSunEvent,
        )

    @Test
    fun `a new automation is for the open house and offers only devices it can control`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isLoading)
            assertTrue(state.isNew)
            assertEquals("Home", state.houseName)
            assertEquals(listOf(hallLight), state.devices)
            assertEquals(listOf(evening), state.scenes)
        }

    @Test
    fun `arriving home, built from the current location, saves with a default name`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.useCurrentLocation()
            dispatcher.scheduler.advanceUntilIdle()
            viewModel.setRadius(200)
            viewModel.addAction(AppAction.ControlDevice("Hall light", DeviceCommand.SetBinaryOutput(7, turnOn = true)))
            viewModel.save()
            dispatcher.scheduler.advanceUntilIdle()

            coVerify {
                saveAppAutomation(
                    AppAutomation(
                        id = 0,
                        houseName = "Home",
                        name = "Arriving home",
                        trigger = AppTrigger.Location(home, 200, LocationTransition.ARRIVE),
                        actions = listOf(AppAction.ControlDevice("Hall light", DeviceCommand.SetBinaryOutput(7, turnOn = true))),
                    ),
                )
            }
            assertTrue(viewModel.uiState.value.isDone)
        }

    @Test
    fun `saving without a place says what's missing and saves nothing`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.addAction(AppAction.RunScene(3, "Evening"))
            viewModel.save()
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals("Set the place: tap “Use my current location”", viewModel.uiState.value.message)
            coVerify(exactly = 0) { saveAppAutomation(any()) }
        }

    @Test
    fun `no location fix keeps the old place and says why`() =
        runTest(dispatcher) {
            coEvery { getCurrentLocation() } returns null
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.useCurrentLocation()
            dispatcher.scheduler.advanceUntilIdle()

            assertNull(viewModel.uiState.value.place)
            assertEquals("Couldn't get your location. Is location turned on?", viewModel.uiState.value.message)
            assertFalse(viewModel.uiState.value.isLocating)
        }

    @Test
    fun `an existing Wi-Fi automation loads into the editor and saves under its own id`() =
        runTest(dispatcher) {
            val existing =
                AppAutomation(
                    id = 4,
                    houseName = "Home",
                    name = "Bye",
                    enabled = false,
                    trigger = AppTrigger.Wifi("HomeNet", WifiTransition.DISCONNECT),
                    actions = listOf(AppAction.RunScene(3, "Evening")),
                )
            coEvery { getAppAutomation(4) } returns existing
            val viewModel = createViewModel(id = 4)
            dispatcher.scheduler.advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isNew)
            assertEquals(TriggerKind.WIFI, state.triggerKind)
            assertEquals("HomeNet", state.ssid)
            assertEquals(WifiTransition.DISCONNECT, state.wifiTransition)

            viewModel.save()
            dispatcher.scheduler.advanceUntilIdle()
            coVerify { saveAppAutomation(existing) }
        }

    @Test
    fun `a sun trigger shows when it next fires`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.setTriggerKind(TriggerKind.SUN)
            assertNull(viewModel.uiState.value.nextSunEventMillis)

            viewModel.useCurrentLocation()
            dispatcher.scheduler.advanceUntilIdle()
            viewModel.setSunEvent(SunEvent.SUNRISE)
            viewModel.setSunOffset(-15)

            assertEquals(1_000L, viewModel.uiState.value.nextSunEventMillis)
            verify { getNextSunEvent(SunEvent.SUNRISE, home, -15) }
        }

    @Test
    fun `use the current Wi-Fi fills in its name`() =
        runTest(dispatcher) {
            every { getCurrentWifiSsid() } returns "HomeNet"
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.setTriggerKind(TriggerKind.WIFI)
            viewModel.useCurrentWifi()

            assertEquals("HomeNet", viewModel.uiState.value.ssid)
        }

    @Test
    fun `run now sends the actions as they stand and reports back`() =
        runTest(dispatcher) {
            coEvery { runAppAutomation(any()) } returns DonaResult.Error(DonaFailure.Unreachable("Can't reach the hub"))
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.setTriggerKind(TriggerKind.WIFI)
            viewModel.setSsid("HomeNet")
            viewModel.addAction(AppAction.RunScene(3, "Evening"))
            viewModel.runNow()
            dispatcher.scheduler.advanceUntilIdle()

            coVerify { runAppAutomation(match { it.trigger == AppTrigger.Wifi("HomeNet", WifiTransition.CONNECT) }) }
            assertEquals("Can't reach the hub", viewModel.uiState.value.message)
            assertFalse(viewModel.uiState.value.isRunning)
        }

    @Test
    fun `removing an action and deleting the automation`() =
        runTest(dispatcher) {
            coEvery { getAppAutomation(9) } returns null
            val viewModel = createViewModel(id = 9)
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.addAction(AppAction.RunScene(1, "A"))
            viewModel.addAction(AppAction.RunScene(2, "B"))
            viewModel.removeAction(0)
            assertEquals(listOf(AppAction.RunScene(2, "B")), viewModel.uiState.value.actions)

            viewModel.delete()
            dispatcher.scheduler.advanceUntilIdle()
            coVerify { deleteAppAutomation(9) }
            assertTrue(viewModel.uiState.value.isDone)
        }
}
