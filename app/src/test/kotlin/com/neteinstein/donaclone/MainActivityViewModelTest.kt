package com.neteinstein.donaclone

import com.neteinstein.donaclone.core.domain.usecase.ForgetFarFromHouseConfirmationUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveBiometricEnabledUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveConnectivityUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveDpuUnreachableUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveSessionStateUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveThemeModeUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveUseWallpaperColorsUseCase
import com.neteinstein.donaclone.core.domain.usecase.RetryConnectionUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetAppForegroundUseCase
import com.neteinstein.donaclone.core.model.SessionStatus
import com.neteinstein.donaclone.core.model.ThemeMode
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainActivityViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val observeThemeMode = mockk<ObserveThemeModeUseCase>()
    private val observeBiometricEnabled = mockk<ObserveBiometricEnabledUseCase>()
    private val observeConnectivity = mockk<ObserveConnectivityUseCase>()
    private val observeDpuUnreachable = mockk<ObserveDpuUnreachableUseCase>()
    private val observeSessionState = mockk<ObserveSessionStateUseCase>()
    private val retryConnection = mockk<RetryConnectionUseCase>()
    private val setAppForeground = mockk<SetAppForegroundUseCase>(relaxed = true)
    private val observeUseWallpaperColors = mockk<ObserveUseWallpaperColorsUseCase>()
    private val forgetFarFromHouseConfirmation = mockk<ForgetFarFromHouseConfirmationUseCase>(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { observeThemeMode() } returns flowOf(ThemeMode.SYSTEM)
        every { observeBiometricEnabled() } returns flowOf(false)
        every { observeConnectivity() } returns MutableStateFlow(true)
        every { observeDpuUnreachable() } returns MutableStateFlow(false)
        every { observeSessionState() } returns MutableStateFlow(SessionStatus.CONNECTED)
        every { observeUseWallpaperColors() } returns flowOf(false)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() =
        MainActivityViewModel(
            observeThemeMode,
            observeBiometricEnabled,
            observeConnectivity,
            observeDpuUnreachable,
            observeSessionState,
            retryConnection,
            setAppForeground,
            observeUseWallpaperColors,
            forgetFarFromHouseConfirmation,
        )

    @Test
    fun `leaving the app forgets a far-from-house yes`() {
        val viewModel = createViewModel()

        viewModel.onAppBackgrounded()

        verify(exactly = 1) { forgetFarFromHouseConfirmation() }
        verify { setAppForeground(false) }
    }

    @Test
    fun `a rotation isn't leaving the app, so the yes is kept`() {
        val viewModel = createViewModel()

        viewModel.onAppBackgrounded(changingConfigurations = true)
        viewModel.onAppForegrounded()

        verify(exactly = 0) { forgetFarFromHouseConfirmation() }
        verify { setAppForeground(false) }
        verify { setAppForeground(true) }
    }
}
