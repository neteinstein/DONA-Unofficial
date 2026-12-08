package com.neteinstein.donaclone.core.data.farfromhouse

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FarFromHouseConfirmationRepositoryImplTest {
    private val repository = FarFromHouseConfirmationRepositoryImpl()

    @Test
    fun `nothing is confirmed to start with`() {
        assertFalse(repository.isConfirmed("Home"))
    }

    @Test
    fun `a confirmation holds for that house only, until cleared`() {
        repository.confirm("Home")

        assertTrue(repository.isConfirmed("Home"))
        assertFalse(repository.isConfirmed("Beach house"))

        repository.clear()

        assertFalse(repository.isConfirmed("Home"))
    }
}
