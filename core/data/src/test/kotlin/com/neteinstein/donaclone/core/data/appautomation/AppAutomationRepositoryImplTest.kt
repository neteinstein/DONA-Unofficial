package com.neteinstein.donaclone.core.data.appautomation

import com.neteinstein.donaclone.core.database.appautomation.AppAutomationDao
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.WifiTransition
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AppAutomationRepositoryImplTest {
    private val dao = mockk<AppAutomationDao>(relaxUnitFun = true)
    private val mapper = AppAutomationMapper()
    private val repository = AppAutomationRepositoryImpl(dao, mapper)

    private val automation =
        AppAutomation(
            houseName = "Home",
            name = "Join",
            trigger = AppTrigger.Wifi("HomeNet", WifiTransition.CONNECT),
            actions = listOf(AppAction.RunScene(1, "Welcome")),
        )

    @Test
    fun `a new automation gets the id the database assigned`() =
        runTest {
            coEvery { dao.upsert(any()) } returns 12

            assertEquals(12L, repository.saveAutomation(automation))
        }

    @Test
    fun `an existing automation keeps its id, whatever the upsert reports`() =
        runTest {
            coEvery { dao.upsert(any()) } returns -1

            assertEquals(7L, repository.saveAutomation(automation.copy(id = 7)))
            coVerify { dao.upsert(mapper.toEntity(automation.copy(id = 7))) }
        }

    @Test
    fun `unreadable rows are left out of the list`() =
        runTest {
            val good = mapper.toEntity(automation.copy(id = 1))
            val bad = good.copy(id = 2, triggerJson = "not json")
            coEvery { dao.getAll() } returns listOf(good, bad)

            assertEquals(listOf(automation.copy(id = 1)), repository.getAllAutomations())
        }
}
