package com.neteinstein.donaclone.feature.devices

import app.cash.turbine.test
import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.usecase.CheckFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.ConfirmFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.EndDeviceMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentSessionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetDeviceMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetDevicesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetRoomsUseCase
import com.neteinstein.donaclone.core.domain.usecase.LogoutUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveDeviceMotionsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveDeviceUpdatesUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveRoomOrderUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveRoomsExpandedByDefaultUseCase
import com.neteinstein.donaclone.core.domain.usecase.SendDeviceCommandUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetRoomOrderUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetRoomsExpandedByDefaultUseCase
import com.neteinstein.donaclone.core.domain.usecase.SettleShutterMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.StartDeviceMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.StartShutterMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.StopShutterMotionUseCase
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.DeviceDisplayItem
import com.neteinstein.donaclone.core.model.DeviceUpdate
import com.neteinstein.donaclone.core.model.Division
import com.neteinstein.donaclone.core.model.FALLBACK_TRAVEL_MILLIS
import com.neteinstein.donaclone.core.model.FarFromHouse
import com.neteinstein.donaclone.core.model.MotionDirection
import com.neteinstein.donaclone.core.model.PulseKind
import com.neteinstein.donaclone.core.model.RoomsDisplayTab
import com.neteinstein.donaclone.core.model.UNREPORTED_TRAVEL_TIMEOUT_MILLIS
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DevicesViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    private val getRooms = mockk<GetRoomsUseCase>()
    private val getDevices = mockk<GetDevicesUseCase>()
    private val sendCommand = mockk<SendDeviceCommandUseCase>()
    private val observeDeviceUpdates = mockk<ObserveDeviceUpdatesUseCase>()
    private val getCurrentSession = mockk<GetCurrentSessionUseCase>()
    private val logout = mockk<LogoutUseCase>()
    private val observeRoomsExpandedByDefault = mockk<ObserveRoomsExpandedByDefaultUseCase>()
    private val setRoomsExpandedByDefault = mockk<SetRoomsExpandedByDefaultUseCase>()
    private val observeRoomOrder = mockk<ObserveRoomOrderUseCase>()
    private val setRoomOrder = mockk<SetRoomOrderUseCase>()
    private val checkFarFromHouse = mockk<CheckFarFromHouseUseCase>()
    private val confirmFarFromHouse = mockk<ConfirmFarFromHouseUseCase>(relaxed = true)
    private val updates = MutableSharedFlow<DeviceUpdate>()

    /** Wall clock pinned to the test scheduler's virtual time, so travel estimates line up with
     * `advanceTimeBy`. */
    private val clock = Clock { dispatcher.scheduler.currentTime }

    /** The real motion use cases over an in-memory store, shared like the app's singleton. */
    private val motions = FakeDeviceMotionRepository()

    private val light = Device.BinaryOutput(id = 1, name = "Kitchen light", isOn = false)
    private val shutter = Device.Shutter(id = 2, name = "Living room blinds", percentage = 40)
    private val lock = Device.Pulse(id = 3, name = "Front door lock", kind = PulseKind.LOCK)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { getRooms() } returns DonaResult.Success(emptyList())
        coEvery { getDevices() } returns DonaResult.Success(listOf(light, shutter, lock))
        coEvery { observeDeviceUpdates() } returns updates
        every { getCurrentSession() } returns null
        every { observeRoomsExpandedByDefault(any()) } returns flowOf(true)
        coEvery { setRoomsExpandedByDefault(any(), any()) } returns Unit
        every { observeRoomOrder() } returns flowOf(emptyList())
        coEvery { setRoomOrder(any()) } returns Unit
        coEvery { checkFarFromHouse() } returns null
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(tab: RoomsDisplayTab = RoomsDisplayTab.HOME) =
        DevicesViewModel(
            tab,
            getRooms,
            getDevices,
            sendCommand,
            observeDeviceUpdates,
            getCurrentSession,
            logout,
            observeRoomsExpandedByDefault,
            setRoomsExpandedByDefault,
            observeRoomOrder,
            setRoomOrder,
            ObserveDeviceMotionsUseCase(motions, clock),
            GetDeviceMotionUseCase(motions, clock),
            StartDeviceMotionUseCase(motions),
            EndDeviceMotionUseCase(motions),
            StartShutterMotionUseCase(motions, clock),
            StopShutterMotionUseCase(motions, clock),
            SettleShutterMotionUseCase(motions, clock),
            clock,
            checkFarFromHouse,
            confirmFarFromHouse,
        )

    /** A shutter whose hub entry times a full 0-100% travel at 20 s. */
    private val timedShutter = Device.Shutter(id = 2, name = "Living room blinds", percentage = 40, processDurationSeconds = 20)

    private val garageContact = Device.BinaryInput(id = 10, name = "Portão Garagem", isActive = false)
    private val garageOpener = Device.Pulse(id = 11, name = "Abrir Portão Garagem", kind = PulseKind.UNKNOWN)
    private val garageCloser = Device.Pulse(id = 12, name = "Fechar Portão Garagem", kind = PulseKind.UNKNOWN)

    private fun DevicesViewModel.homeItem(primaryId: Int): DeviceDisplayItem =
        uiState.value.homeDisplayItemsByRoom.values
            .flatten()
            .first { it.primary.id == primaryId }

    private fun DevicesViewModel.shutter(id: Int): Device.Shutter = uiState.value.devices.first { it.id == id } as Device.Shutter

    @Test
    fun `a live update flips the cached device state`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.uiState.test {
                val loaded = expectMostRecentItem()
                assertEquals(false, (loaded.devices.first { it.id == 1 } as Device.BinaryOutput).isOn)

                updates.emit(DeviceUpdate.BinaryStatus(deviceId = 1, isOn = true))

                val updated = awaitItem()
                assertEquals(true, (updated.devices.first { it.id == 1 } as Device.BinaryOutput).isOn)
            }
        }

    @Test
    fun `toggling a binary output sends the opposite of its current state`() =
        runTest(dispatcher) {
            coEvery { sendCommand(DeviceCommand.SetBinaryOutput(1, true)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.toggleBinaryOutput(light)
            dispatcher.scheduler.advanceUntilIdle()

            coVerify { sendCommand(DeviceCommand.SetBinaryOutput(1, true)) }
        }

    @Test
    fun `tapping a shutter below 50 percent open opens it fully`() =
        runTest(dispatcher) {
            coEvery { sendCommand(DeviceCommand.SetShutterOpen(2)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onShutterTap(shutter)
            dispatcher.scheduler.advanceUntilIdle()

            coVerify { sendCommand(DeviceCommand.SetShutterOpen(2)) }
        }

    @Test
    fun `tapping a shutter at or above 50 percent open closes it fully`() =
        runTest(dispatcher) {
            val halfOpenOrMore = shutter.copy(percentage = 75)
            coEvery { sendCommand(DeviceCommand.SetShutterClosed(2)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onShutterTap(halfOpenOrMore)
            dispatcher.scheduler.advanceUntilIdle()

            coVerify { sendCommand(DeviceCommand.SetShutterClosed(2)) }
        }

    @Test
    fun `firing a pulse marks it recently-fired then clears the mark`() =
        runTest(dispatcher) {
            coEvery { sendCommand(DeviceCommand.FirePulse(3)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.firePulse(lock)
            dispatcher.scheduler.runCurrent()
            assertTrue(3 in viewModel.uiState.value.recentlyFiredDeviceIds)

            dispatcher.scheduler.advanceUntilIdle()
            assertTrue(3 !in viewModel.uiState.value.recentlyFiredDeviceIds)
        }

    @Test
    fun `an actionless sensor shows on the Sensors tab, not the Home tab`() =
        runTest(dispatcher) {
            val sensor = Device.BinaryInput(id = 4, name = "Sensor Fumo", isActive = false)
            coEvery { getDevices() } returns DonaResult.Success(listOf(light, sensor))
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.homeDisplayItemsByRoom.values.flatten().none { it.primary.id == 4 })
            assertTrue(state.sensorDisplayItemsByRoom.values.flatten().any { it.primary.id == 4 })
            assertTrue(state.homeDisplayItemsByRoom.values.flatten().any { it.primary.id == 1 })
        }

    @Test
    fun `rooms default to alphabetical order until the user reorders them`() =
        runTest(dispatcher) {
            val kitchen = Device.BinaryOutput(id = 5, name = "Kitchen plug", roomId = 20, isOn = false)
            val attic = Device.BinaryOutput(id = 6, name = "Attic plug", roomId = 10, isOn = false)
            coEvery { getRooms() } returns
                DonaResult.Success(listOf(Division(id = 20, name = "Kitchen", floor = null), Division(id = 10, name = "Attic", floor = null)))
            coEvery { getDevices() } returns DonaResult.Success(listOf(kitchen, attic))
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(listOf(10, 20), viewModel.uiState.value.roomOrder)
        }

    @Test
    fun `collapsing all rooms persists the expanded-by-default flag under this instance's own tab`() =
        runTest(dispatcher) {
            val kitchen = Device.BinaryOutput(id = 5, name = "Kitchen plug", roomId = 20, isOn = false)
            coEvery { getDevices() } returns DonaResult.Success(listOf(kitchen))
            val viewModel = createViewModel(RoomsDisplayTab.SENSORS)
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.toggleAllRooms(viewModel.uiState.value.homeDisplayItemsByRoom)
            dispatcher.scheduler.advanceUntilIdle()

            coVerify { setRoomsExpandedByDefault(RoomsDisplayTab.SENSORS, false) }
        }

    @Test
    fun `dragging a room persists the custom order`() =
        runTest(dispatcher) {
            val kitchen = Device.BinaryOutput(id = 5, name = "Kitchen plug", roomId = 20, isOn = false)
            val attic = Device.BinaryOutput(id = 6, name = "Attic plug", roomId = 10, isOn = false)
            coEvery { getRooms() } returns
                DonaResult.Success(listOf(Division(id = 20, name = "Kitchen", floor = null), Division(id = 10, name = "Attic", floor = null)))
            coEvery { getDevices() } returns DonaResult.Success(listOf(kitchen, attic))
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onMoveRoom(roomKey = 20, targetRoomKey = 10)
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(listOf(20, 10), viewModel.uiState.value.roomOrder)
            coVerify { setRoomOrder(listOf(20, 10)) }
        }

    @Test
    fun `a tapped shutter shows it travelling for its share of processDuration`() =
        runTest(dispatcher) {
            coEvery { getDevices() } returns DonaResult.Success(listOf(timedShutter))
            coEvery { sendCommand(DeviceCommand.SetShutterOpen(2)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onShutterTap(viewModel.shutter(2))
            dispatcher.scheduler.runCurrent()

            val motion = viewModel.uiState.value.motions.getValue(2)
            assertEquals(MotionDirection.OPENING, motion.direction)
            // 40% -> 100% is 60% of a 20 s full travel.
            assertEquals(12_000L, motion.durationMillis)
            assertEquals(100, viewModel.shutter(2).percentage)

            dispatcher.scheduler.advanceTimeBy(12_001)
            assertTrue(viewModel.uiState.value.motions.isEmpty())
        }

    @Test
    fun `a blind that arrives long before its processDuration says stops showing travel, and its next move goes at the real speed`() =
        runTest(dispatcher) {
            // The hub claims 100 s for a full travel; the blind really takes 20.
            val slowOnPaper = timedShutter.copy(percentage = 100, processDurationSeconds = 100)
            coEvery { getDevices() } returns DonaResult.Success(listOf(slowOnPaper))
            coEvery { sendCommand(any()) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onShutterTap(viewModel.shutter(2))
            dispatcher.scheduler.advanceTimeBy(20_000)
            updates.emit(DeviceUpdate.Percentage(deviceId = 2, percentage = 0))
            dispatcher.scheduler.runCurrent()

            assertTrue(viewModel.uiState.value.motions.isEmpty())
            assertEquals(0, viewModel.shutter(2).percentage)

            viewModel.onShutterTap(viewModel.shutter(2))
            dispatcher.scheduler.runCurrent()

            assertEquals(20_000L, viewModel.uiState.value.motions.getValue(2).durationMillis)
        }

    @Test
    fun `a shutter with no travel time keeps showing travel until the hub reports its position`() =
        runTest(dispatcher) {
            coEvery { sendCommand(DeviceCommand.SetShutterOpen(2)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onShutterTap(viewModel.shutter(2))
            dispatcher.scheduler.advanceTimeBy(FALLBACK_TRAVEL_MILLIS * 2)

            val motion = viewModel.uiState.value.motions.getValue(2)
            assertTrue(motion.awaitsPositionReport)
            assertFalse(motion.tracksPosition)

            updates.emit(DeviceUpdate.Percentage(deviceId = 2, percentage = 100))
            dispatcher.scheduler.runCurrent()

            assertTrue(viewModel.uiState.value.motions.isEmpty())
            assertEquals(100, viewModel.shutter(2).percentage)
        }

    @Test
    fun `a shutter with no travel time stops showing travel if the hub never reports`() =
        runTest(dispatcher) {
            coEvery { sendCommand(DeviceCommand.SetShutterOpen(2)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onShutterTap(viewModel.shutter(2))
            dispatcher.scheduler.advanceTimeBy(UNREPORTED_TRAVEL_TIMEOUT_MILLIS + 1)

            assertTrue(viewModel.uiState.value.motions.isEmpty())
            assertEquals(100, viewModel.shutter(2).percentage)
        }

    @Test
    fun `a blind set moving elsewhere in the app shows as moving here`() =
        runTest(dispatcher) {
            coEvery { getDevices() } returns DonaResult.Success(listOf(timedShutter))
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            StartShutterMotionUseCase(motions, clock)(timedShutter, 0)
            dispatcher.scheduler.runCurrent()

            assertEquals(MotionDirection.CLOSING, viewModel.uiState.value.motions.getValue(2).direction)
        }

    @Test
    fun `tapping a travelling shutter stops it where it has got to`() =
        runTest(dispatcher) {
            coEvery { getDevices() } returns DonaResult.Success(listOf(timedShutter))
            coEvery { sendCommand(any()) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onShutterTap(viewModel.shutter(2))
            dispatcher.scheduler.advanceTimeBy(6_000)
            viewModel.onShutterTap(viewModel.shutter(2))
            dispatcher.scheduler.runCurrent()

            // Half of the 12 s trip from 40% to 100%.
            coVerify { sendCommand(DeviceCommand.SetShutterPercentage(2, 70)) }
            assertTrue(viewModel.uiState.value.motions.isEmpty())
            assertEquals(70, viewModel.shutter(2).percentage)
        }

    @Test
    fun `after being stopped mid-way the next tap sends a shutter back the way it came`() =
        runTest(dispatcher) {
            coEvery { getDevices() } returns DonaResult.Success(listOf(timedShutter.copy(percentage = 10)))
            coEvery { sendCommand(any()) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onShutterTap(viewModel.shutter(2)) // opens: 10% -> 100% over 18 s
            dispatcher.scheduler.advanceTimeBy(6_000)
            viewModel.onShutterTap(viewModel.shutter(2)) // stops at 40%
            dispatcher.scheduler.runCurrent()
            viewModel.onShutterTap(viewModel.shutter(2))
            dispatcher.scheduler.runCurrent()

            // Below 50% the plain rule would open it again; having stopped it opening, it closes.
            coVerify { sendCommand(DeviceCommand.SetShutterPercentage(2, 40)) }
            coVerify { sendCommand(DeviceCommand.SetShutterClosed(2)) }
            assertEquals(MotionDirection.CLOSING, viewModel.uiState.value.motions.getValue(2).direction)
        }

    @Test
    fun `a failed shutter command drops the travel and restores the position`() =
        runTest(dispatcher) {
            coEvery { getDevices() } returns DonaResult.Success(listOf(timedShutter))
            coEvery { sendCommand(DeviceCommand.SetShutterOpen(2)) } returns DonaResult.Error(DonaFailure.Unreachable("offline"))
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onShutterTap(viewModel.shutter(2))
            dispatcher.scheduler.runCurrent()

            assertTrue(viewModel.uiState.value.motions.isEmpty())
            assertEquals(40, viewModel.shutter(2).percentage)
            assertEquals("offline", viewModel.uiState.value.errorMessage)
        }

    @Test
    fun `a single-relay garage door shows it opening, and a second press stops it`() =
        runTest(dispatcher) {
            coEvery { getDevices() } returns DonaResult.Success(listOf(garageContact, garageOpener))
            coEvery { sendCommand(DeviceCommand.FirePulse(11)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onGroupedTap(viewModel.homeItem(10) as DeviceDisplayItem.Grouped)
            dispatcher.scheduler.runCurrent()

            val motion = viewModel.uiState.value.motions.getValue(10)
            assertEquals(MotionDirection.OPENING, motion.direction)
            assertFalse(motion.tapReverses)
            assertFalse(motion.durationKnown)

            viewModel.onGroupedTap(viewModel.homeItem(10) as DeviceDisplayItem.Grouped)
            dispatcher.scheduler.runCurrent()

            coVerify(exactly = 2) { sendCommand(DeviceCommand.FirePulse(11)) }
            assertTrue(viewModel.uiState.value.motions.isEmpty())
        }

    @Test
    fun `a garage door with open and close relays reverses when tapped mid-travel`() =
        runTest(dispatcher) {
            coEvery { getDevices() } returns DonaResult.Success(listOf(garageContact, garageOpener, garageCloser))
            coEvery { sendCommand(any()) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onGroupedTap(viewModel.homeItem(10) as DeviceDisplayItem.Grouped)
            dispatcher.scheduler.advanceTimeBy(5_000)
            viewModel.onGroupedTap(viewModel.homeItem(10) as DeviceDisplayItem.Grouped)
            dispatcher.scheduler.runCurrent()

            coVerify { sendCommand(DeviceCommand.FirePulse(11)) }
            coVerify { sendCommand(DeviceCommand.FirePulse(12)) }
            val motion = viewModel.uiState.value.motions.getValue(10)
            assertEquals(MotionDirection.CLOSING, motion.direction)
            assertTrue(motion.tapReverses)
        }

    @Test
    fun `a closing garage door stops showing travel once its contact reports closed`() =
        runTest(dispatcher) {
            coEvery { getDevices() } returns DonaResult.Success(listOf(garageContact.copy(isActive = true), garageOpener, garageCloser))
            coEvery { sendCommand(any()) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onGroupedTap(viewModel.homeItem(10) as DeviceDisplayItem.Grouped)
            dispatcher.scheduler.runCurrent()
            assertEquals(MotionDirection.CLOSING, viewModel.uiState.value.motions.getValue(10).direction)

            updates.emit(DeviceUpdate.BinaryStatus(deviceId = 10, isOn = false))
            dispatcher.scheduler.runCurrent()

            assertTrue(viewModel.uiState.value.motions.isEmpty())
        }

    @Test
    fun `a door striker named like an action still just flashes`() =
        runTest(dispatcher) {
            val contact = Device.BinaryInput(id = 20, name = "Porta Entrada", isActive = false)
            val striker = Device.Pulse(id = 21, name = "Abrir Porta Entrada", kind = PulseKind.UNKNOWN)
            coEvery { getDevices() } returns DonaResult.Success(listOf(contact, striker))
            coEvery { sendCommand(DeviceCommand.FirePulse(21)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onGroupedTap(viewModel.homeItem(20) as DeviceDisplayItem.Grouped)
            dispatcher.scheduler.runCurrent()

            assertTrue(viewModel.uiState.value.motions.isEmpty())
            assertTrue(21 in viewModel.uiState.value.recentlyFiredDeviceIds)
        }

    @Test
    fun `a lone garage relay with no contact shows travel in no particular direction`() =
        runTest(dispatcher) {
            val relay = Device.Pulse(id = 30, name = "Garagem", kind = PulseKind.UNKNOWN)
            coEvery { getDevices() } returns DonaResult.Success(listOf(relay))
            coEvery { sendCommand(DeviceCommand.FirePulse(30)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.firePulse(relay)
            dispatcher.scheduler.runCurrent()

            assertEquals(MotionDirection.UNKNOWN, viewModel.uiState.value.motions.getValue(30).direction)
            assertTrue(30 !in viewModel.uiState.value.recentlyFiredDeviceIds)
        }

    private val farAway = FarFromHouse(houseName = "Home", distanceMeters = 12_000)

    @Test
    fun `a tap far from the house waits for the user to confirm it`() =
        runTest(dispatcher) {
            coEvery { checkFarFromHouse() } returns farAway
            coEvery { sendCommand(DeviceCommand.SetBinaryOutput(1, true)) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.toggleBinaryOutput(light)
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(FarFromHouseTap("Kitchen light", farAway), viewModel.farFromHouseTap.value)
            coVerify(exactly = 0) { sendCommand(any()) }

            viewModel.confirmFarFromHouseTap()
            dispatcher.scheduler.advanceUntilIdle()

            assertNull(viewModel.farFromHouseTap.value)
            coVerify(exactly = 1) { sendCommand(DeviceCommand.SetBinaryOutput(1, true)) }
            // ...and the yes holds for the rest of the time the app is open.
            verify(exactly = 1) { confirmFarFromHouse(farAway) }
        }

    @Test
    fun `cancelling a tap made far from the house sends nothing`() =
        runTest(dispatcher) {
            coEvery { checkFarFromHouse() } returns farAway
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onShutterTap(shutter)
            viewModel.dismissFarFromHouseTap()
            dispatcher.scheduler.advanceUntilIdle()

            assertNull(viewModel.farFromHouseTap.value)
            assertTrue(viewModel.uiState.value.motions.isEmpty())
            assertEquals(40, viewModel.shutter(2).percentage)
            coVerify(exactly = 0) { sendCommand(any()) }
            verify(exactly = 0) { confirmFarFromHouse(any()) }
        }

    @Test
    fun `while one far tap waits, another isn't asked about or sent`() =
        runTest(dispatcher) {
            coEvery { checkFarFromHouse() } returns farAway
            coEvery { sendCommand(any()) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.toggleBinaryOutput(light)
            viewModel.firePulse(lock)
            viewModel.confirmFarFromHouseTap()
            dispatcher.scheduler.advanceUntilIdle()

            coVerify(exactly = 1) { sendCommand(any()) }
            coVerify { sendCommand(DeviceCommand.SetBinaryOutput(1, true)) }
        }

    @Test
    fun `a grouped tile far from the house is asked about by its display name, once`() =
        runTest(dispatcher) {
            coEvery { getDevices() } returns DonaResult.Success(listOf(garageContact, garageOpener))
            coEvery { checkFarFromHouse() } returns farAway
            coEvery { sendCommand(any()) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()
            val garage = viewModel.homeItem(10) as DeviceDisplayItem.Grouped

            viewModel.onGroupedTap(garage)
            dispatcher.scheduler.runCurrent()

            assertEquals(garage.displayName, viewModel.farFromHouseTap.value?.target)
            viewModel.confirmFarFromHouseTap()
            dispatcher.scheduler.runCurrent()

            assertNull(viewModel.farFromHouseTap.value)
            coVerify(exactly = 1) { sendCommand(DeviceCommand.FirePulse(11)) }
            assertEquals(MotionDirection.OPENING, viewModel.uiState.value.motions.getValue(10).direction)
        }

    @Test
    fun `stopping a travelling shutter far from the house doesn't ask again`() =
        runTest(dispatcher) {
            coEvery { getDevices() } returns DonaResult.Success(listOf(timedShutter))
            coEvery { checkFarFromHouse() } returns farAway
            coEvery { sendCommand(any()) } returns DonaResult.Success(Unit)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.onShutterTap(viewModel.shutter(2))
            viewModel.confirmFarFromHouseTap()
            dispatcher.scheduler.advanceTimeBy(6_000)
            viewModel.onShutterTap(viewModel.shutter(2))
            dispatcher.scheduler.runCurrent()

            assertNull(viewModel.farFromHouseTap.value)
            coVerify { sendCommand(DeviceCommand.SetShutterPercentage(2, 70)) }
        }
}
