package com.neteinstein.donaclone.core.database.appautomation

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.neteinstein.donaclone.core.database.DonaDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppAutomationDaoTest {
    private lateinit var database: DonaDatabase
    private lateinit var dao: AppAutomationDao

    @Before
    fun createDatabase() {
        database =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), DonaDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        dao = database.appAutomationDao()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    private fun row(
        name: String,
        houseName: String = "Home",
    ) = AppAutomationEntity(
        houseName = houseName,
        name = name,
        enabled = true,
        triggerJson = "{}",
        actionsJson = "[]",
    )

    @Test
    fun `insert assigns ids and lists a house's automations by name`() =
        runBlocking {
            val first = dao.upsert(row("Sunset"))
            val second = dao.upsert(row("arrive"))
            dao.upsert(row("Elsewhere", houseName = "Beach"))

            val names = dao.observeForHouse("Home").first().map { it.name }

            assertEquals(listOf("arrive", "Sunset"), names)
            assertEquals(first + 1, second)
        }

    @Test
    fun `upsert with an existing id replaces that row`() =
        runBlocking {
            val id = dao.upsert(row("Old"))

            dao.upsert(row("New").copy(id = id))

            assertEquals("New", dao.findById(id)?.name)
            assertEquals(1, dao.getAll().size)
        }

    @Test
    fun `setEnabled, delete and deleteForHouse`() =
        runBlocking {
            val id = dao.upsert(row("A"))
            dao.upsert(row("B", houseName = "Beach"))

            dao.setEnabled(id, false)
            assertEquals(false, dao.findById(id)?.enabled)

            dao.deleteForHouse("Beach")
            assertEquals(listOf("A"), dao.getAll().map { it.name })

            dao.deleteById(id)
            assertNull(dao.findById(id))
        }
}
