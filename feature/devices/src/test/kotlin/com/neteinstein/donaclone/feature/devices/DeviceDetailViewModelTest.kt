package com.neteinstein.donaclone.feature.devices

import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.usecase.CheckFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.ConfirmFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.EndDeviceMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetDevicesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetRoomsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveActionConfirmationEnabledUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveDeviceMotionsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveDeviceUpdatesUseCase
import com.neteinstein.donaclone.core.domain.usecase.SendDeviceCommandUseCase
import com.neteinstein.donaclone.core.domain.usecase.SettleShutterMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.StartShutterMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.StopShutterMotionUseCase
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.DeviceUpdate
import com.neteinstein.donaclone.core.model.Division
import com.neteinstein.donaclone.core.model.FarFromHouse
import com.neteinstein.donaclone.core.model.MotionDirection
import com.neteinstein.donaclone.core.testing.FakeDeviceMotionRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceDetailViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    private val getDevices = mockk<GetDevicesUseCase>()
    private val getRooms = mockk<GetRoomsUseCase>()
    private val sendCommand = mockk<SendDeviceCommandUseCase>()
    private val observeDeviceUpdates = mockk<ObserveDeviceUpdatesUseCase>()
    private val observeActionConfirmationEnabled = mockk<ObserveActionConfirmationEnabledUseCase>()
    private val checkFarFromHouse = mockk<CheckFarFromHouseUseCase>()
    private val confirmFarFromHouse = mockk<ConfirmFarFromHouseUseCase>(relaxed = true)
    private val updates = MutableSharedFlow<DeviceUpdate>()
    private val clock = Clock { dispatcher.scheduler.currentTime }
    private val motions = FakeDeviceMotionRepository()

    private val shutter = Device.Shutter(id = 2, name = "Living room blinds", roomId = 10, percentage = 40)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { getDevices() } returns DonaResult.Success(listOf(shutter))
        coEvery { getRooms() } returns DonaResult.Success(listOf(Division(id = 10, name = "Living Room", floor = 0)))
        coEvery { observeDeviceUpdates() } returns updates
        every { observeActionConfirmationEnabled() } returns flowOf(true)
        coEvery { checkFarFromHouse() } returns null
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() =
        DeviceDetailViewModel(
            2,
            getDevices,
            getRooms,
            observeDeviceUpdates,
            sendCommand,
            observeActionConfirmationEnabled,
            ObserveDeviceMotionsUseCase(motions, clock),
            StartShutterMotionUseCase(motions, clock),
            StopShutterMotionUseCase(motions, clock),
            EndDeviceMotionUseCase(motions),
            SettleShutterMotionUseCase(motions, clock),
            checkFarFromHouse,
            confirmFarFromHouse,
        )

    /** A shutter whose hub entry times a full 0-100% travel at 20 s. */
    private val timedShutter = shutter.copy(processDurationSeconds = 20)

    private val DeviceDetailViewModel.shutter: Device.Shutter get() = uiState.value.device as Device.Shutter

    @Test
    fun `opening a shutter shows it travelling until its travel time is up`() =
        runTest(dispatcher) {
            coEvery { getDevices() } returns DonaResult.Success(listOf(timedShutter))
            coEvery { sendCommand(DeviceCommand.SetShutterOpen(2)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.openShutter(viewModel.shutter)
            dispatcher.scheduler.runCurrent()

            val motion = viewModel.uiState.value.motion
            assertEquals(MotionDirection.OPENING, motion?.direction)
            // 40% -> 100% is 60% of a 20 s full travel.
            assertEquals(12_000L, motion?.durationMillis)
            assertEquals(100, viewModel.shutter.percentage)

            dispatcher.scheduler.advanceTimeBy(12_001)
            assertNull(viewModel.uiState.value.motion)
        }

    @Test
    fun `stopping a travelling shutter sends it to where it has got to`() =
        runTest(dispatcher) {
            coEvery { getDevices() } returns DonaResult.Success(listOf(timedShutter))
            coEvery { sendCommand(any()) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.openShutter(viewModel.shutter)
            dispatcher.scheduler.advanceTimeBy(6_000)
            viewModel.stopShutter(viewModel.shutter)
            dispatcher.scheduler.runCurrent()

            // Half of the 12 s trip from 40% to 100%.
            coVerify { sendCommand(DeviceCommand.SetShutterPercentage(2, 70)) }
            assertNull(viewModel.uiState.value.motion)
            assertEquals(70, viewModel.shutter.percentage)
        }

    @Test
    fun `a shutter with no travel time shows travel until the hub reports its position`() =
        runTest(dispatcher) {
            coEvery { sendCommand(DeviceCommand.SetShutterClosed(2)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.closeShutter(viewModel.shutter)
            dispatcher.scheduler.advanceTimeBy(60_000)
            assertEquals(MotionDirection.CLOSING, viewModel.uiState.value.motion?.direction)

            updates.emit(DeviceUpdate.Percentage(deviceId = 2, percentage = 0))
            dispatcher.scheduler.runCurrent()

            assertNull(viewModel.uiState.value.motion)
        }

    @Test
    fun `a failed shutter command drops the travel and restores the position`() =
        runTest(dispatcher) {
            coEvery { getDevices() } returns DonaResult.Success(listOf(timedShutter))
            coEvery { sendCommand(DeviceCommand.SetShutterOpen(2)) } returns DonaResult.Error(DonaFailure.Unreachable("offline"))
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.openShutter(viewModel.shutter)
            dispatcher.scheduler.runCurrent()

            assertNull(viewModel.uiState.value.motion)
            assertEquals(40, viewModel.shutter.percentage)
            assertEquals("offline", viewModel.uiState.value.errorMessage)
        }

    @Test
    fun `a shutter set moving from the Home tab shows as moving here`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            StartShutterMotionUseCase(motions, clock)(shutter, 100)
            dispatcher.scheduler.runCurrent()

            assertEquals(MotionDirection.OPENING, viewModel.uiState.value.motion?.direction)
        }

    @Test
    fun `loads the device by id and its room name`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(shutter, state.device)
            assertEquals("Living Room", state.roomName)
        }

    @Test
    fun `a live update for this device id is reflected`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            updates.emit(DeviceUpdate.Percentage(deviceId = 2, percentage = 80))
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(80, (viewModel.uiState.value.device as Device.Shutter).percentage)
        }

    @Test
    fun `action confirmation preference is reflected in state`() =
        runTest(dispatcher) {
            every { observeActionConfirmationEnabled() } returns flowOf(false)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(false, viewModel.uiState.value.actionConfirmationEnabled)
        }

    @Test
    fun `open and close forward the exact device command`() =
        runTest(dispatcher) {
            coEvery { sendCommand(DeviceCommand.SetShutterOpen(2)) } returns DonaResult.Success(Unit)
            coEvery { sendCommand(DeviceCommand.SetShutterClosed(2)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.openShutter(shutter)
            viewModel.closeShutter(shutter)
            dispatcher.scheduler.advanceUntilIdle()

            coVerify { sendCommand(DeviceCommand.SetShutterOpen(2)) }
            coVerify { sendCommand(DeviceCommand.SetShutterClosed(2)) }
        }

    @Test
    fun `closing a shutter far from the house waits for the user to confirm it`() =
        runTest(dispatcher) {
            val far = FarFromHouse(houseName = "Home", distanceMeters = 3_400)
            coEvery { checkFarFromHouse() } returns far
            coEvery { sendCommand(DeviceCommand.SetShutterClosed(2)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.closeShutter(viewModel.shutter)
            dispatcher.scheduler.runCurrent()

            assertEquals(FarFromHouseTap("Living room blinds", far), viewModel.farFromHouseTap.value)
            assertEquals(40, viewModel.shutter.percentage)
            coVerify(exactly = 0) { sendCommand(any()) }

            viewModel.confirmFarFromHouseTap()
            dispatcher.scheduler.runCurrent()

            assertNull(viewModel.farFromHouseTap.value)
            assertEquals(0, viewModel.shutter.percentage)
            coVerify(exactly = 1) { sendCommand(DeviceCommand.SetShutterClosed(2)) }
            verify(exactly = 1) { confirmFarFromHouse(far) }
        }

    @Test
    fun `cancelling a far tap on the detail screen sends nothing`() =
        runTest(dispatcher) {
            coEvery { checkFarFromHouse() } returns FarFromHouse(houseName = "Home", distanceMeters = 3_400)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.setShutterPercentage(viewModel.shutter, 80)
            viewModel.dismissFarFromHouseTap()
            dispatcher.scheduler.advanceUntilIdle()

            assertNull(viewModel.farFromHouseTap.value)
            coVerify(exactly = 0) { sendCommand(any()) }
            verify(exactly = 0) { confirmFarFromHouse(any()) }
        }
}
