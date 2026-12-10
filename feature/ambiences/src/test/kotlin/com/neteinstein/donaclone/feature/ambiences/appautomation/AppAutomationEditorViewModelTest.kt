package com.neteinstein.donaclone.feature.ambiences.appautomation

import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.usecase.DeleteAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAmbiencesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentLocationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentSessionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentWeatherUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentWifiSsidUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetDevicesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetNextTriggerTimeUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetRoomsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveAutomationIconsUseCase
import com.neteinstein.donaclone.core.domain.usecase.RunAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.SaveAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetAutomationIconUseCase
import com.neteinstein.donaclone.core.domain.usecase.SyncAppAutomationsUseCase
import com.neteinstein.donaclone.core.model.Ambience
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppCondition
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.AuthSession
import com.neteinstein.donaclone.core.model.AutomationIcon
import com.neteinstein.donaclone.core.model.AutomationRef
import com.neteinstein.donaclone.core.model.Comparison
import com.neteinstein.donaclone.core.model.CurrentWeather
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.DeviceStateCheck
import com.neteinstein.donaclone.core.model.DeviceStateKind
import com.neteinstein.donaclone.core.model.Division
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.HolidayCalendar
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.PlacePresence
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.SunPeriod
import com.neteinstein.donaclone.core.model.TimeOfDay
import com.neteinstein.donaclone.core.model.WeatherMeasure
import com.neteinstein.donaclone.core.model.WifiTransition
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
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
import java.time.DayOfWeek

@OptIn(ExperimentalCoroutinesApi::class)
class AppAutomationEditorViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val getAppAutomation = mockk<GetAppAutomationUseCase>()
    private val saveAppAutomation = mockk<SaveAppAutomationUseCase>()
    private val deleteAppAutomation = mockk<DeleteAppAutomationUseCase>(relaxed = true)
    private val runAppAutomation = mockk<RunAppAutomationUseCase>()
    private val syncAppAutomations = mockk<SyncAppAutomationsUseCase>(relaxed = true)
    private val getDevices = mockk<GetDevicesUseCase>()
    private val getRooms = mockk<GetRoomsUseCase>()
    private val getAmbiences = mockk<GetAmbiencesUseCase>()
    private val getCurrentSession = mockk<GetCurrentSessionUseCase>()
    private val getCurrentLocation = mockk<GetCurrentLocationUseCase>()
    private val getCurrentWifiSsid = mockk<GetCurrentWifiSsidUseCase>()
    private val getCurrentWeather = mockk<GetCurrentWeatherUseCase>()
    private val getNextTriggerTime = mockk<GetNextTriggerTimeUseCase>()
    private val observeAutomationIcons = mockk<ObserveAutomationIconsUseCase>()
    private val setAutomationIcon = mockk<SetAutomationIconUseCase>(relaxed = true)

    private val home = GeoPoint(38.7223, -9.1393)
    private val hallLight = Device.BinaryOutput(id = 7, name = "Hall light", isOn = false)
    private val doorSensor = Device.BinaryInput(id = 8, name = "Door", isActive = false)
    private val evening = Ambience(id = 3, name = "Evening", isPlaying = false, enabled = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { getCurrentSession() } returns AuthSession(token = "t", userId = 1, userName = "alice", houseName = "Home")
        coEvery { getDevices() } returns DonaResult.Success(listOf(hallLight, doorSensor))
        coEvery { getRooms() } returns DonaResult.Success(listOf(Division(id = 2, name = "Hall", floor = 0)))
        coEvery { getAmbiences() } returns DonaResult.Success(listOf(evening))
        coEvery { getCurrentLocation() } returns home
        every { getNextTriggerTime(any()) } returns 1_000L
        coEvery { saveAppAutomation(any()) } returns DonaResult.Success(1L)
        every { observeAutomationIcons() } returns flowOf(emptyMap())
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
            getRooms = getRooms,
            getAmbiences = getAmbiences,
            getCurrentSession = getCurrentSession,
            getCurrentLocation = getCurrentLocation,
            getCurrentWifiSsid = getCurrentWifiSsid,
            getCurrentWeather = getCurrentWeather,
            getNextTriggerTime = getNextTriggerTime,
            observeAutomationIcons = observeAutomationIcons,
            setAutomationIcon = setAutomationIcon,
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
            // A condition can check a sensor, though an action can't drive one.
            assertEquals(listOf(hallLight, doorSensor), state.conditionDevices)
            assertEquals(mapOf(2 to "Hall"), state.roomNames)
            assertFalse(state.askFirst)
        }

    @Test
    fun `the device lists still load when the rooms don't`() =
        runTest(dispatcher) {
            coEvery { getRooms() } returns DonaResult.Error(DonaFailure.Unreachable("offline"))
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(listOf(hallLight), state.devices)
            assertEquals(emptyMap<Int, String>(), state.roomNames)
            assertNull(state.pickerError)
        }

    @Test
    fun `asking first, on working days only, is saved with the automation and loads back`() =
        runTest(dispatcher) {
            val notAHoliday = AppCondition.Holiday(HolidayCalendar.PORTUGAL, isHoliday = false)
            val weekdays = DayOfWeek.entries.toSet() - setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
            val blindsUp = AppAction.ControlDevice("Bedroom blind", DeviceCommand.SetShutterOpen(5))
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.setTriggerKind(TriggerKind.TIME)
            viewModel.setTriggerTime(TimeOfDay(9, 0))
            listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY).forEach(viewModel::toggleTriggerDay)
            viewModel.addCondition(notAHoliday)
            viewModel.addAction(blindsUp)
            viewModel.setAskFirst(true)
            viewModel.save()
            dispatcher.scheduler.advanceUntilIdle()

            val saved =
                AppAutomation(
                    id = 0,
                    houseName = "Home",
                    name = "Weekdays at 09:00",
                    trigger = AppTrigger.Time(TimeOfDay(9, 0), weekdays),
                    conditions = listOf(notAHoliday),
                    actions = listOf(blindsUp),
                    askFirst = true,
                )
            coVerify { saveAppAutomation(saved) }

            coEvery { getAppAutomation(6) } returns saved.copy(id = 6)
            val reopened = createViewModel(id = 6)
            dispatcher.scheduler.advanceUntilIdle()

            assertTrue(reopened.uiState.value.askFirst)
            assertEquals(listOf(notAHoliday), reopened.uiState.value.conditions)
        }

    @Test
    fun `the weather at the house is looked up for the automation's place`() =
        runTest(dispatcher) {
            val weather = CurrentWeather(mapOf(WeatherMeasure.CLOUD_COVER to 62.0))
            coEvery { getCurrentWeather(home) } returns DonaResult.Success(weather)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            // No place yet, so nowhere to look the weather up for.
            viewModel.loadWeather()
            dispatcher.scheduler.advanceUntilIdle()
            assertNull(viewModel.uiState.value.weather)
            coVerify(exactly = 0) { getCurrentWeather(any()) }

            viewModel.useCurrentLocation()
            dispatcher.scheduler.advanceUntilIdle()
            viewModel.loadWeather()
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(weather, viewModel.uiState.value.weather)
            assertFalse(viewModel.uiState.value.isLoadingWeather)
            assertNull(viewModel.uiState.value.weatherError)
        }

    @Test
    fun `not getting the weather says so, and moving the place moves a weather condition with it`() =
        runTest(dispatcher) {
            coEvery { getCurrentWeather(any()) } returns DonaResult.Error(DonaFailure.Unreachable("Couldn't get the weather"))
            val elsewhere = GeoPoint(41.15, -8.61)
            val overcast = AppCondition.Weather(WeatherMeasure.CLOUD_COVER, Comparison.AT_LEAST, 70.0, elsewhere)
            coEvery { getAppAutomation(8) } returns
                AppAutomation(
                    id = 8,
                    houseName = "Home",
                    name = "Gloomy",
                    trigger = AppTrigger.Time(TimeOfDay(16, 0)),
                    conditions = listOf(overcast),
                    actions = listOf(AppAction.RunScene(3, "Evening")),
                )
            val viewModel = createViewModel(id = 8)
            dispatcher.scheduler.advanceUntilIdle()

            // The condition's place is the automation's place.
            assertEquals(elsewhere, viewModel.uiState.value.place)
            viewModel.loadWeather()
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals("Couldn't get the weather", viewModel.uiState.value.weatherError)
            assertNull(viewModel.uiState.value.weather)

            viewModel.useCurrentLocation()
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(listOf(overcast.copy(location = home)), viewModel.uiState.value.conditions)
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
    fun `the picked icon is stored under the saved automation's id`() =
        runTest(dispatcher) {
            coEvery { saveAppAutomation(any()) } returns DonaResult.Success(5L)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.useCurrentLocation()
            dispatcher.scheduler.advanceUntilIdle()
            viewModel.setIcon(AutomationIcon.GARAGE)
            viewModel.addAction(AppAction.ControlDevice("Hall light", DeviceCommand.SetBinaryOutput(7, turnOn = true)))
            viewModel.save()
            dispatcher.scheduler.advanceUntilIdle()

            coVerify { setAutomationIcon(AutomationRef.OnPhone(5L), AutomationIcon.GARAGE) }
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
            assertNull(viewModel.uiState.value.nextTriggerMillis)

            viewModel.useCurrentLocation()
            dispatcher.scheduler.advanceUntilIdle()
            viewModel.setSunEvent(SunEvent.SUNRISE)
            viewModel.setSunOffset(-15)

            assertEquals(1_000L, viewModel.uiState.value.nextTriggerMillis)
            verify { getNextTriggerTime(AppTrigger.Sun(SunEvent.SUNRISE, -15, home)) }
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
            coEvery { runAppAutomation(any(), any()) } returns DonaResult.Error(DonaFailure.Unreachable("Can't reach the hub"))
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.setTriggerKind(TriggerKind.WIFI)
            viewModel.setSsid("HomeNet")
            viewModel.addAction(AppAction.RunScene(3, "Evening"))
            viewModel.runNow()
            dispatcher.scheduler.advanceUntilIdle()

            // Without checking the conditions or asking first: it's a test of the actions.
            coVerify {
                runAppAutomation(match { it.trigger == AppTrigger.Wifi("HomeNet", WifiTransition.CONNECT) }, requestedByUser = true)
            }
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

    @Test
    fun `a clock-time trigger with conditions saves with them, and shows when it next fires`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()
            val lightOff = AppCondition.DeviceState(7, "Hall light", DeviceStateKind.SWITCH, DeviceStateCheck.OFF)
            val evenings = AppCondition.TimeWindow(TimeOfDay(18, 0), TimeOfDay(23, 0))

            viewModel.setTriggerKind(TriggerKind.TIME)
            viewModel.setTriggerTime(TimeOfDay(7, 30))
            viewModel.toggleTriggerDay(DayOfWeek.SUNDAY)
            viewModel.addCondition(lightOff)
            viewModel.addCondition(AppCondition.Wifi("HomeNet", connected = true))
            viewModel.updateCondition(1, evenings)
            viewModel.addAction(AppAction.RunScene(3, "Evening"))
            viewModel.save()
            dispatcher.scheduler.advanceUntilIdle()

            val trigger = AppTrigger.Time(TimeOfDay(7, 30), DayOfWeek.entries.toSet() - DayOfWeek.SUNDAY)
            assertEquals(1_000L, viewModel.uiState.value.nextTriggerMillis)
            verify { getNextTriggerTime(trigger) }
            coVerify {
                saveAppAutomation(
                    match {
                        it.trigger == trigger && it.conditions == listOf(lightOff, evenings) && it.name == "Mon, Tue, Wed, Thu, Fri, Sat at 07:30"
                    },
                )
            }
        }

    @Test
    fun `conditions about the house move with it, and an existing one loads its place`() =
        runTest(dispatcher) {
            val elsewhere = GeoPoint(41.15, -8.61)
            val dark = AppCondition.Sun(SunPeriod.DARK, 0, elsewhere)
            val atHome = AppCondition.Location(elsewhere, 150, PlacePresence.AT)
            coEvery { getAppAutomation(4) } returns
                AppAutomation(
                    id = 4,
                    houseName = "Home",
                    name = "Night",
                    trigger = AppTrigger.Wifi("HomeNet", WifiTransition.CONNECT),
                    conditions = listOf(dark, atHome),
                    actions = listOf(AppAction.RunScene(3, "Evening")),
                )
            val viewModel = createViewModel(id = 4)
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(elsewhere, viewModel.uiState.value.place)

            viewModel.useCurrentLocation()
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(listOf(dark.copy(location = home), atHome.copy(center = home)), viewModel.uiState.value.conditions)
            viewModel.removeCondition(0)
            assertEquals(listOf(atHome.copy(center = home)), viewModel.uiState.value.conditions)
        }

    @Test
    fun `days toggle, with all seven meaning every day and the last one staying on`() {
        val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

        assertEquals(DayOfWeek.entries.toSet() - DayOfWeek.MONDAY, AppAutomationEditorViewModel.toggleDay(emptySet(), DayOfWeek.MONDAY))
        assertEquals(setOf(DayOfWeek.SUNDAY), AppAutomationEditorViewModel.toggleDay(weekend, DayOfWeek.SATURDAY))
        assertEquals(setOf(DayOfWeek.SUNDAY), AppAutomationEditorViewModel.toggleDay(setOf(DayOfWeek.SUNDAY), DayOfWeek.SUNDAY))
        assertEquals(emptySet<DayOfWeek>(), AppAutomationEditorViewModel.toggleDay(DayOfWeek.entries.toSet() - DayOfWeek.FRIDAY, DayOfWeek.FRIDAY))
    }

    @Test
    fun `the Wi-Fi for a condition is handed back, or the reason it can't be`() =
        runTest(dispatcher) {
            every { getCurrentWifiSsid() } returnsMany listOf("HomeNet", null)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals("HomeNet", viewModel.currentWifiSsid())
            assertNull(viewModel.currentWifiSsid())
            assertTrue(viewModel.uiState.value.message!!.contains("isn't on Wi-Fi"))
            assertEquals("", viewModel.uiState.value.ssid)
        }
}
