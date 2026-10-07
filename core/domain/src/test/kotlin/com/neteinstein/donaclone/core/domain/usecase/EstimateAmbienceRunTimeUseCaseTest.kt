package com.neteinstein.donaclone.core.domain.usecase

import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.repository.AmbienceRepository
import com.neteinstein.donaclone.core.model.ActionDraft
import com.neteinstein.donaclone.core.model.AutomationActionType
import com.neteinstein.donaclone.core.model.AutomationDetail
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EstimateAmbienceRunTimeUseCaseTest {
    private val repository = mockk<AmbienceRepository>()
    private val useCase = EstimateAmbienceRunTimeUseCase(repository)

    private fun action(delayFromLast: Long) =
        ActionDraft(type = AutomationActionType.PULSE, device = 1, deviceType = 61, action = 0, delayFromLast = delayFromLast)

    @Test
    fun `the estimate comes from the scenario's action chain timing`() =
        runTest {
            coEvery { repository.getAutomationDetail(7) } returns
                DonaResult.Success(AutomationDetail(actions = listOf(action(0), action(120_000))))

            assertEquals(DonaResult.Success(120_000L), useCase(7))
        }

    @Test
    fun `a chain that can't be read gives no estimate`() =
        runTest {
            coEvery { repository.getAutomationDetail(7) } returns DonaResult.Error(DonaFailure.Unreachable("offline"))

            assertTrue(useCase(7) is DonaResult.Error)
        }
}
