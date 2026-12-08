package com.neteinstein.donaclone.core.domain.usecase

import com.neteinstein.donaclone.core.domain.repository.AuthRepository
import com.neteinstein.donaclone.core.domain.repository.FarFromHouseConfirmationRepository
import com.neteinstein.donaclone.core.domain.repository.HouseRepository
import com.neteinstein.donaclone.core.domain.repository.PhoneContextRepository
import com.neteinstein.donaclone.core.model.AuthSession
import com.neteinstein.donaclone.core.model.FarFromHouse
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.House
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class CheckFarFromHouseUseCaseTest {
    private val authRepository = mockk<AuthRepository>()
    private val houseRepository = mockk<HouseRepository>()
    private val phoneContextRepository = mockk<PhoneContextRepository>()
    private val confirmations = InMemoryConfirmations()
    private val useCase = CheckFarFromHouseUseCase(authRepository, houseRepository, phoneContextRepository, confirmations)

    private val home = GeoPoint(38.7223, -9.1393)
    private val acrossTown = GeoPoint(38.7369, -9.1427) // about 1.6 km from home

    @Before
    fun setUp() {
        every { authRepository.currentSession } returns AuthSession(token = "t", userId = 1, userName = "alice", houseName = "Home")
        coEvery { houseRepository.getHouse("Home") } returns House(name = "Home", location = home)
    }

    @Test
    fun `across town is far, with the distance rounded to the metre`() =
        runTest {
            coEvery { phoneContextRepository.recentLocation() } returns acrossTown

            val far = useCase()

            assertEquals("Home", far?.houseName)
            assertEquals(1_650.0, far?.distanceMeters?.toDouble() ?: 0.0, 50.0)
        }

    @Test
    fun `in the street outside isn't far`() =
        runTest {
            coEvery { phoneContextRepository.recentLocation() } returns GeoPoint(38.7230, -9.1393) // about 78 m

            assertNull(useCase())
        }

    @Test
    fun `a house with no location saved is never far`() =
        runTest {
            coEvery { houseRepository.getHouse("Home") } returns House(name = "Home")

            assertNull(useCase())
            coVerify(exactly = 0) { phoneContextRepository.recentLocation() }
        }

    @Test
    fun `without the phone's location it can't tell, so it isn't far`() =
        runTest {
            coEvery { phoneContextRepository.recentLocation() } returns null

            assertNull(useCase())
        }

    @Test
    fun `signed out, there's no house to be far from`() =
        runTest {
            every { authRepository.currentSession } returns null

            assertNull(useCase())
        }

    @Test
    fun `failing to read the house counts as not knowing, so it isn't far`() =
        runTest {
            coEvery { houseRepository.getHouse("Home") } throws IllegalStateException("Keystore unavailable")

            assertNull(useCase())
        }

    @Test
    fun `once the user says yes, the house isn't asked about again, without even looking up where the phone is`() =
        runTest {
            coEvery { phoneContextRepository.recentLocation() } returns acrossTown
            val far = useCase()!!

            ConfirmFarFromHouseUseCase(confirmations)(far)

            assertNull(useCase())
            coVerify(exactly = 1) { phoneContextRepository.recentLocation() }
        }

    @Test
    fun `saying yes for one house doesn't cover another`() =
        runTest {
            coEvery { phoneContextRepository.recentLocation() } returns acrossTown
            ConfirmFarFromHouseUseCase(confirmations)(FarFromHouse(houseName = "Beach house", distanceMeters = 5_000))

            assertEquals("Home", useCase()?.houseName)
        }

    @Test
    fun `leaving the app forgets the yes, so the next far tap asks again`() =
        runTest {
            coEvery { phoneContextRepository.recentLocation() } returns acrossTown
            ConfirmFarFromHouseUseCase(confirmations)(useCase()!!)

            ForgetFarFromHouseConfirmationUseCase(confirmations)()

            assertEquals("Home", useCase()?.houseName)
        }

    /** Stands in for the app's one, which only remembers the last house said yes to. */
    private class InMemoryConfirmations : FarFromHouseConfirmationRepository {
        private var confirmed: String? = null

        override fun isConfirmed(houseName: String) = confirmed == houseName

        override fun confirm(houseName: String) {
            confirmed = houseName
        }

        override fun clear() {
            confirmed = null
        }
    }
}
