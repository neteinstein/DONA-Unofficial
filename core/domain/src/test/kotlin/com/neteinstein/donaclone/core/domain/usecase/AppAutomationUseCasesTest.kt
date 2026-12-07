package com.neteinstein.donaclone.core.domain.usecase

import app.cash.turbine.test
import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.repository.AppAutomationRepository
import com.neteinstein.donaclone.core.domain.repository.AppAutomationScheduler
import com.neteinstein.donaclone.core.domain.repository.HouseRepository
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.WifiTransition
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppAutomationUseCasesTest {
    private val repository = mockk<AppAutomationRepository>(relaxUnitFun = true)
    private val scheduler = mockk<AppAutomationScheduler>(relaxUnitFun = true)
    private val activeHouse = MutableStateFlow<String?>("Home")
    private val houseRepository = mockk<HouseRepository> { every { activeHouseName } returns activeHouse }

    private val home = GeoPoint(38.72, -9.14)

    private fun automation(
        id: Long,
        trigger: AppTrigger,
        enabled: Boolean = true,
    ) = AppAutomation(
        id = id,
        houseName = "Home",
        name = "Automation $id",
        enabled = enabled,
        trigger = trigger,
        actions = listOf(AppAction.RunScene(ambienceId = 1, ambienceName = "Scene")),
    )

    @Test
    fun `saving files a new automation under the open house and re-syncs the system`() =
        runTest {
            val draft = automation(0, AppTrigger.Location(home, 150, LocationTransition.ARRIVE)).copy(houseName = "")
            val stored = listOf(draft.copy(id = 5, houseName = "Home"))
            coEvery { repository.saveAutomation(any()) } returns 5
            coEvery { repository.getAllAutomations() } returns stored

            val result = SaveAppAutomationUseCase(repository, houseRepository, scheduler)(draft)

            assertEquals(5L, (result as DonaResult.Success).data)
            coVerifyOrder {
                repository.saveAutomation(draft.copy(houseName = "Home"))
                scheduler.sync(stored)
            }
        }

    @Test
    fun `saving with no open house is refused`() =
        runTest {
            activeHouse.value = null
            val draft = automation(0, AppTrigger.Wifi("HomeNet", WifiTransition.CONNECT)).copy(houseName = "")

            val result = SaveAppAutomationUseCase(repository, houseRepository, scheduler)(draft)

            assertTrue((result as DonaResult.Error).failure is DonaFailure.NotAuthenticated)
            coVerify(exactly = 0) { repository.saveAutomation(any()) }
        }

    @Test
    fun `deleting and toggling both re-sync the system`() =
        runTest {
            coEvery { repository.getAllAutomations() } returns emptyList()

            DeleteAppAutomationUseCase(repository, scheduler)(3)
            SetAppAutomationEnabledUseCase(repository, scheduler)(4, enabled = false)

            coVerifyOrder {
                repository.deleteAutomation(3)
                scheduler.sync(emptyList())
                repository.setEnabled(4, false)
                scheduler.sync(emptyList())
            }
        }

    @Test
    fun `observing follows the open house`() =
        runTest {
            val homeList = listOf(automation(1, AppTrigger.Wifi("HomeNet", WifiTransition.CONNECT)))
            every { repository.observeAutomations("Home") } returns flowOf(homeList)
            every { repository.observeAutomations("Beach") } returns flowOf(emptyList())

            ObserveAppAutomationsUseCase(repository, houseRepository)().test {
                assertEquals(homeList, awaitItem())
                activeHouse.value = "Beach"
                assertEquals(emptyList<AppAutomation>(), awaitItem())
                activeHouse.value = null
                assertEquals(emptyList<AppAutomation>(), awaitItem())
            }
        }

    @Test
    fun `a Wi-Fi change sets off disconnects from the old network and connects to the new one`() =
        runTest {
            val joinHome = automation(1, AppTrigger.Wifi("HomeNet", WifiTransition.CONNECT))
            val leaveHome = automation(2, AppTrigger.Wifi("HomeNet", WifiTransition.DISCONNECT))
            val joinOffice = automation(3, AppTrigger.Wifi("Office", WifiTransition.CONNECT))
            val disabled = automation(4, AppTrigger.Wifi("Office", WifiTransition.CONNECT), enabled = false)
            val notWifi = automation(5, AppTrigger.Sun(SunEvent.SUNSET, 0, home))
            coEvery { repository.getAllAutomations() } returns listOf(joinHome, leaveHome, joinOffice, disabled, notWifi)
            val useCase = GetWifiTriggeredAutomationsUseCase(repository)

            assertEquals(listOf(leaveHome, joinOffice), useCase(previousSsid = "HomeNet", currentSsid = "Office"))
            assertEquals(listOf(joinHome), useCase(previousSsid = null, currentSsid = "HomeNet"))
            assertEquals(listOf(leaveHome), useCase(previousSsid = "HomeNet", currentSsid = null))
            assertEquals(emptyList<AppAutomation>(), useCase(previousSsid = "HomeNet", currentSsid = "HomeNet"))
        }

    @Test
    fun `deleting a house takes its app automations with it`() =
        runTest {
            coEvery { houseRepository.deleteHouse("Home") } returns Unit
            coEvery { repository.getAllAutomations() } returns emptyList()

            DeleteHouseUseCase(houseRepository, repository, scheduler)("Home")

            coVerifyOrder {
                houseRepository.deleteHouse("Home")
                repository.deleteAutomationsForHouse("Home")
                scheduler.sync(emptyList())
            }
        }
}
