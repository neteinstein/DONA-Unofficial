package com.neteinstein.donaclone.feature.ambiences.appautomation

import app.cash.turbine.test
import com.neteinstein.donaclone.core.domain.usecase.ObserveAppAutomationsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveAutomationIconsUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetAppAutomationEnabledUseCase
import com.neteinstein.donaclone.core.domain.usecase.SyncAppAutomationsUseCase
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.WifiTransition
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppAutomationListViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val stored = MutableStateFlow<List<AppAutomation>>(emptyList())
    private val observeAppAutomations = mockk<ObserveAppAutomationsUseCase> { every { this@mockk.invoke() } returns stored }
    private val observeAutomationIcons = mockk<ObserveAutomationIconsUseCase> { every { this@mockk.invoke() } returns flowOf(emptyMap()) }
    private val setAppAutomationEnabled = mockk<SetAppAutomationEnabledUseCase>(relaxed = true)
    private val syncAppAutomations = mockk<SyncAppAutomationsUseCase>(relaxed = true)

    private val joinHome =
        AppAutomation(
            id = 2,
            houseName = "Home",
            name = "Welcome",
            trigger = AppTrigger.Wifi("HomeNet", WifiTransition.CONNECT),
            actions = listOf(AppAction.RunScene(1, "Welcome")),
        )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() = AppAutomationListViewModel(observeAppAutomations, observeAutomationIcons, setAppAutomationEnabled, syncAppAutomations)

    @Test
    fun `lists the open house's app automations as they change`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()

            viewModel.automations.test {
                assertEquals(emptyList<AppAutomation>(), awaitItem())
                stored.value = listOf(joinHome)
                assertEquals(listOf(joinHome), awaitItem())
            }
        }

    @Test
    fun `the switch turns an automation off, and returning to the screen re-syncs`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()

            viewModel.setEnabled(joinHome, enabled = false)
            viewModel.resync()
            dispatcher.scheduler.advanceUntilIdle()

            coVerify { setAppAutomationEnabled(2, false) }
            coVerify { syncAppAutomations() }
        }
}
