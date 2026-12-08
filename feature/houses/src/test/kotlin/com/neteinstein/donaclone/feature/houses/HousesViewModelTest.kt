package com.neteinstein.donaclone.feature.houses

import app.cash.turbine.test
import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.usecase.CanInstallUpdatesUseCase
import com.neteinstein.donaclone.core.domain.usecase.CheckForUpdateUseCase
import com.neteinstein.donaclone.core.domain.usecase.DeleteHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.DiscoverHousesUseCase
import com.neteinstein.donaclone.core.domain.usecase.DownloadUpdateUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentLocationUseCase
import com.neteinstein.donaclone.core.domain.usecase.InstallUpdateUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveHousesUseCase
import com.neteinstein.donaclone.core.domain.usecase.OpenInstallPermissionSettingsUseCase
import com.neteinstein.donaclone.core.domain.usecase.SaveHouseUseCase
import com.neteinstein.donaclone.core.model.AppUpdate
import com.neteinstein.donaclone.core.model.DiscoveredHouse
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.House
import com.neteinstein.donaclone.core.model.HubType
import com.neteinstein.donaclone.core.model.UpdateAvailability
import com.neteinstein.donaclone.core.model.UpdateStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HousesViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    private val observeHouses = mockk<ObserveHousesUseCase>()
    private val saveHouse = mockk<SaveHouseUseCase>(relaxUnitFun = true)
    private val deleteHouse = mockk<DeleteHouseUseCase>(relaxUnitFun = true)
    private val discoverHouses = mockk<DiscoverHousesUseCase>()
    private val checkForUpdate = mockk<CheckForUpdateUseCase>()
    private val downloadUpdate = mockk<DownloadUpdateUseCase>()
    private val canInstallUpdates = mockk<CanInstallUpdatesUseCase>()
    private val installUpdate = mockk<InstallUpdateUseCase>()
    private val openInstallPermissionSettings = mockk<OpenInstallPermissionSettingsUseCase>()
    private val getCurrentLocation = mockk<GetCurrentLocationUseCase>()

    private val here = GeoPoint(38.7223, -9.1393)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { observeHouses() } returns flowOf(emptyList())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() =
        HousesViewModel(
            observeHouses,
            saveHouse,
            deleteHouse,
            discoverHouses,
            checkForUpdate,
            downloadUpdate,
            canInstallUpdates,
            installUpdate,
            openInstallPermissionSettings,
            getCurrentLocation,
        )

    @Test
    fun `applying a discovered house fills in the local IP`() =
        runTest(dispatcher) {
            coEvery { discoverHouses() } returns flowOf()
            val discovered =
                DiscoveredHouse(
                    mac = "AA:BB",
                    ip = "192.168.1.77",
                    gateway = null,
                    subnetMask = null,
                    dhcp = true,
                    hubType = HubType.DPU,
                    serialNumber = "SN1",
                    hardwareVersion = "1.0",
                    firmwareVersion = "1.4",
                )
            val viewModel = createViewModel()

            viewModel.startAddingHouse()
            viewModel.applyDiscoveredHouse(discovered)

            viewModel.uiState.test {
                val state = expectMostRecentItem()
                val editing = state.mode as HousesMode.Editing
                assertEquals("192.168.1.77", editing.draft.localIp)
            }
        }

    @Test
    fun `saving a draft persists it and returns to the list`() =
        runTest(dispatcher) {
            coEvery { discoverHouses() } returns flowOf()
            val viewModel = createViewModel()

            viewModel.startAddingHouse()
            viewModel.updateDraft { it.copy(name = "My Home", localIp = "10.0.0.5", location = here) }
            viewModel.saveDraft()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.test {
                val state = expectMostRecentItem()
                assertEquals(HousesMode.List, state.mode)
            }
            coVerify { saveHouse(House(name = "My Home", localIp = "10.0.0.5", location = here)) }
        }

    @Test
    fun `saving a new house without its location asks where it is first`() =
        runTest(dispatcher) {
            coEvery { discoverHouses() } returns flowOf()
            val viewModel = createViewModel()

            viewModel.startAddingHouse()
            viewModel.updateDraft { it.copy(name = "My Home") }
            viewModel.saveDraft()
            dispatcher.scheduler.advanceUntilIdle()

            assertTrue(viewModel.uiState.value.askingForLocation)
            assertTrue(viewModel.uiState.value.mode is HousesMode.Editing)
            coVerify(exactly = 0) { saveHouse(any()) }
        }

    @Test
    fun `skipping the location saves the house without one`() =
        runTest(dispatcher) {
            coEvery { discoverHouses() } returns flowOf()
            val viewModel = createViewModel()
            viewModel.startAddingHouse()
            viewModel.updateDraft { it.copy(name = "My Home") }
            viewModel.saveDraft()

            viewModel.skipLocation()
            dispatcher.scheduler.advanceUntilIdle()

            assertFalse(viewModel.uiState.value.askingForLocation)
            assertEquals(HousesMode.List, viewModel.uiState.value.mode)
            coVerify { saveHouse(House(name = "My Home")) }
        }

    @Test
    fun `using the current location from the prompt sets it and saves the house`() =
        runTest(dispatcher) {
            coEvery { discoverHouses() } returns flowOf()
            coEvery { getCurrentLocation() } returns here
            val viewModel = createViewModel()
            viewModel.startAddingHouse()
            viewModel.updateDraft { it.copy(name = "My Home") }
            viewModel.saveDraft()

            viewModel.useCurrentLocation(thenSave = true)
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(HousesMode.List, viewModel.uiState.value.mode)
            coVerify { saveHouse(House(name = "My Home", location = here)) }
        }

    @Test
    fun `no fix keeps the editor open with a message, and the next save doesn't ask again`() =
        runTest(dispatcher) {
            coEvery { discoverHouses() } returns flowOf()
            coEvery { getCurrentLocation() } returns null
            val viewModel = createViewModel()
            viewModel.startAddingHouse()
            viewModel.updateDraft { it.copy(name = "My Home") }

            viewModel.useCurrentLocation(thenSave = true)
            dispatcher.scheduler.advanceUntilIdle()

            assertTrue(viewModel.uiState.value.mode is HousesMode.Editing)
            assertNotNull(viewModel.uiState.value.locationMessage)
            coVerify(exactly = 0) { saveHouse(any()) }

            viewModel.saveDraft()
            dispatcher.scheduler.advanceUntilIdle()
            coVerify { saveHouse(House(name = "My Home")) }
        }

    @Test
    fun `denying location access explains why and stops asking`() =
        runTest(dispatcher) {
            coEvery { discoverHouses() } returns flowOf()
            val viewModel = createViewModel()
            viewModel.startAddingHouse()
            viewModel.updateDraft { it.copy(name = "My Home") }
            viewModel.saveDraft()

            viewModel.onLocationPermissionDenied()

            assertFalse(viewModel.uiState.value.askingForLocation)
            assertNotNull(viewModel.uiState.value.locationMessage)
            viewModel.saveDraft()
            dispatcher.scheduler.advanceUntilIdle()
            coVerify { saveHouse(House(name = "My Home")) }
        }

    @Test
    fun `editing an existing house without a location saves it without asking`() =
        runTest(dispatcher) {
            val house = House(name = "Home", localIp = "10.0.0.1")
            val viewModel = createViewModel()

            viewModel.startEditingHouse(house)
            viewModel.saveDraft()
            dispatcher.scheduler.advanceUntilIdle()

            assertFalse(viewModel.uiState.value.askingForLocation)
            coVerify { saveHouse(house) }
        }

    @Test
    fun `clearing the location removes it from the draft`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            viewModel.startEditingHouse(House(name = "Home", location = here))

            viewModel.clearLocation()

            assertEquals(null, (viewModel.uiState.value.mode as HousesMode.Editing).draft.location)
        }

    @Test
    fun `editHouseNamed opens the editor for the matching house`() =
        runTest(dispatcher) {
            val house = House(name = "Home", localIp = "10.0.0.1", username = "alice")
            coEvery { observeHouses() } returns flowOf(listOf(house))
            val viewModel = createViewModel()

            viewModel.editHouseNamed("Home")
            dispatcher.scheduler.advanceUntilIdle()

            val editing = viewModel.uiState.value.mode as HousesMode.Editing
            assertEquals(house, editing.original)
            assertEquals(house, editing.draft)
        }

    @Test
    fun `editHouseNamed only opens the editor once, so cancelling isn't undone`() =
        runTest(dispatcher) {
            coEvery { observeHouses() } returns flowOf(listOf(House(name = "Home")))
            val viewModel = createViewModel()

            viewModel.editHouseNamed("Home")
            dispatcher.scheduler.advanceUntilIdle()
            viewModel.cancelEditing()
            viewModel.editHouseNamed("Home")
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(HousesMode.List, viewModel.uiState.value.mode)
        }

    @Test
    fun `editHouseNamed does nothing for an unknown house`() =
        runTest(dispatcher) {
            coEvery { observeHouses() } returns flowOf(listOf(House(name = "Home")))
            val viewModel = createViewModel()

            viewModel.editHouseNamed("Cabin")
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(HousesMode.List, viewModel.uiState.value.mode)
        }

    @Test
    fun `delete forwards to the use case`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            val house = House(name = "Home", localIp = "10.0.0.1")

            viewModel.delete(house)
            dispatcher.scheduler.advanceUntilIdle()

            coVerify { deleteHouse("Home") }
        }

    @Test
    fun `entering the screen surfaces an available update`() =
        runTest(dispatcher) {
            val update = AppUpdate(versionName = "0.2.0.5", versionCode = 5, apkDownloadUrl = "https://example.com/app.apk")
            coEvery { checkForUpdate() } returns DonaResult.Success(UpdateAvailability.Available(update))
            val viewModel = createViewModel()

            viewModel.onScreenEntered()
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(UpdateStatus.UpdateAvailable(update), viewModel.uiState.value.updateStatus)
        }

    @Test
    fun `tapping update surfaces a failure message when the check itself fails`() =
        runTest(dispatcher) {
            coEvery { checkForUpdate() } returns DonaResult.Error(DonaFailure.Unknown("boom"))
            val viewModel = createViewModel()

            viewModel.onUpdateClicked()
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(UpdateStatus.Failed("boom"), viewModel.uiState.value.updateStatus)
        }
}
