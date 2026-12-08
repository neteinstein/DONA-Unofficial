package com.neteinstein.donaclone.feature.ambiences

import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.usecase.CheckFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.ConfirmFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.EstimateAmbienceRunTimeUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAmbiencesUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveAmbienceUpdatesUseCase
import com.neteinstein.donaclone.core.domain.usecase.TriggerAmbienceUseCase
import com.neteinstein.donaclone.core.model.Ambience
import com.neteinstein.donaclone.core.model.FarFromHouse
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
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
class AmbiencesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val getAmbiences = mockk<GetAmbiencesUseCase>()
    private val triggerAmbience = mockk<TriggerAmbienceUseCase>()
    private val estimateRunTime = mockk<EstimateAmbienceRunTimeUseCase>()
    private val observeAmbienceUpdates = mockk<ObserveAmbienceUpdatesUseCase>()
    private val checkFarFromHouse = mockk<CheckFarFromHouseUseCase>()
    private val confirmFarFromHouse = mockk<ConfirmFarFromHouseUseCase>(relaxed = true)
    private val pushes = MutableSharedFlow<Ambience>()

    /** Pinned to the scheduler's virtual time, so run timing lines up with `advanceTimeBy`. */
    private val clock = Clock { dispatcher.scheduler.currentTime }

    private val movieNight = Ambience(id = 1, name = "Movie night", isPlaying = false, enabled = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { getAmbiences() } returns DonaResult.Success(listOf(movieNight))
        coEvery { triggerAmbience(any(), any()) } returns DonaResult.Success(Unit)
        coEvery { estimateRunTime(any()) } returns DonaResult.Success(0L)
        every { observeAmbienceUpdates() } returns pushes
        coEvery { checkFarFromHouse() } returns null
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() =
        AmbiencesViewModel(getAmbiences, triggerAmbience, estimateRunTime, observeAmbienceUpdates, clock, checkFarFromHouse, confirmFarFromHouse)

    private fun AmbiencesViewModel.isRunning(id: Int): Boolean = uiState.value.run { isRunning(ambiences.first { it.id == id }) }

    @Test
    fun `running a scenario shows it running before the hub answers`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.toggle(movieNight)

            assertTrue(viewModel.isRunning(1))
            assertEquals(true, viewModel.uiState.value.ambiences.first().isPlaying)
            assertEquals(dispatcher.scheduler.currentTime, viewModel.uiState.value.runs.getValue(1).startedAtMillis)
        }

    @Test
    fun `a failed run rolls back the optimistic update`() =
        runTest(dispatcher) {
            coEvery { triggerAmbience(any(), any()) } returns DonaResult.Error(DonaFailure.Unreachable("offline"))
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.toggle(movieNight)
            dispatcher.scheduler.runCurrent()

            assertFalse(viewModel.isRunning(1))
            assertEquals("offline", viewModel.uiState.value.errorMessage)
        }

    @Test
    fun `a run picks up its expected length from the scenario's action chain`() =
        runTest(dispatcher) {
            coEvery { estimateRunTime(1) } returns DonaResult.Success(90_000L)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.toggle(movieNight)
            dispatcher.scheduler.runCurrent()

            coVerify { triggerAmbience(movieNight, false) }
            assertEquals(90_000L, viewModel.uiState.value.runs.getValue(1).estimatedMillis)
        }

    @Test
    fun `a run stays on screen until its estimate is up, then ends once the hub says it's done`() =
        runTest(dispatcher) {
            coEvery { estimateRunTime(1) } returns DonaResult.Success(10_000L)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.toggle(movieNight)
            dispatcher.scheduler.advanceTimeBy(9_000)
            assertTrue(viewModel.isRunning(1))
            coVerify(exactly = 1) { getAmbiences() } // just the initial load so far

            dispatcher.scheduler.advanceTimeBy(1_001)

            assertFalse(viewModel.isRunning(1))
            coVerify(exactly = 2) { getAmbiences() }
        }

    @Test
    fun `the hub still playing past the estimate keeps the run going`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()
            coEvery { getAmbiences() } returns DonaResult.Success(listOf(movieNight.copy(isPlaying = true)))

            viewModel.toggle(movieNight)
            dispatcher.scheduler.advanceTimeBy(5_000)

            assertTrue(viewModel.isRunning(1))
            assertTrue(1 in viewModel.uiState.value.runs)
        }

    @Test
    fun `tapping a run started here stops it`() =
        runTest(dispatcher) {
            coEvery { estimateRunTime(1) } returns DonaResult.Success(60_000L)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.toggle(movieNight)
            dispatcher.scheduler.runCurrent()
            viewModel.toggle(viewModel.uiState.value.ambiences.first())
            dispatcher.scheduler.runCurrent()

            coVerify { triggerAmbience(match { it.id == 1 }, true) }
            assertFalse(viewModel.isRunning(1))
            assertTrue(viewModel.uiState.value.runs.isEmpty())
        }

    @Test
    fun `the hub pushing that a run is over ends it, once it has been on screen a moment`() =
        runTest(dispatcher) {
            coEvery { estimateRunTime(1) } returns DonaResult.Success(60_000L)
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.toggle(movieNight)
            dispatcher.scheduler.runCurrent()
            pushes.emit(movieNight.copy(isPlaying = false))
            dispatcher.scheduler.runCurrent()
            assertTrue("an instant report back shouldn't make the tap vanish", viewModel.isRunning(1))

            dispatcher.scheduler.advanceTimeBy(2_000)
            pushes.emit(movieNight.copy(isPlaying = false))
            dispatcher.scheduler.runCurrent()

            assertFalse(viewModel.isRunning(1))
        }

    @Test
    fun `a scenario the hub reports playing shows running without a run of its own`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            pushes.emit(movieNight.copy(isPlaying = true))
            dispatcher.scheduler.runCurrent()

            assertTrue(viewModel.isRunning(1))
            assertTrue(viewModel.uiState.value.runs.isEmpty())
        }

    @Test
    fun `tapping a scenario asks first, and runs it once confirmed`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.requestToggle(movieNight)
            dispatcher.scheduler.runCurrent()

            assertEquals(PendingToggle(movieNight, far = null), viewModel.uiState.value.pendingToggle)
            assertFalse(viewModel.isRunning(1))

            viewModel.confirmToggle()
            dispatcher.scheduler.runCurrent()

            assertNull(viewModel.uiState.value.pendingToggle)
            coVerify { triggerAmbience(movieNight, false) }
            // Near the house there was nothing to say yes to.
            verify(exactly = 0) { confirmFarFromHouse(any()) }
        }

    @Test
    fun `far from the house, the same question warns how far`() =
        runTest(dispatcher) {
            val far = FarFromHouse(houseName = "Home", distanceMeters = 25_000)
            coEvery { checkFarFromHouse() } returns far
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.requestToggle(movieNight)
            dispatcher.scheduler.runCurrent()

            assertEquals(far, viewModel.uiState.value.pendingToggle?.far)

            viewModel.confirmToggle()
            dispatcher.scheduler.runCurrent()

            coVerify { triggerAmbience(movieNight, false) }
            verify(exactly = 1) { confirmFarFromHouse(far) }
        }

    @Test
    fun `cancelling the question runs nothing`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            dispatcher.scheduler.advanceUntilIdle()

            viewModel.requestToggle(movieNight)
            viewModel.dismissToggle()
            viewModel.confirmToggle()
            dispatcher.scheduler.advanceUntilIdle()

            assertNull(viewModel.uiState.value.pendingToggle)
            coVerify(exactly = 0) { triggerAmbience(any(), any()) }
            verify(exactly = 0) { confirmFarFromHouse(any()) }
        }
}
