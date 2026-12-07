package com.neteinstein.donaclone.core.database.appautomation

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AppAutomationDao {
    @Query("SELECT * FROM app_automations WHERE houseName = :houseName ORDER BY name COLLATE NOCASE ASC")
    fun observeForHouse(houseName: String): Flow<List<AppAutomationEntity>>

    @Query("SELECT * FROM app_automations")
    suspend fun getAll(): List<AppAutomationEntity>

    @Query("SELECT * FROM app_automations WHERE id = :id")
    suspend fun findById(id: Long): AppAutomationEntity?

    /** Returns the row id: the new one on insert. On an update Room returns -1, so callers that
     * pass an existing id should keep using that id. */
    @Upsert
    suspend fun upsert(automation: AppAutomationEntity): Long

    @Query("DELETE FROM app_automations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE app_automations SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(
        id: Long,
        enabled: Boolean,
    )

    /** A saved house going away takes its automations with it (see `DeleteHouseUseCase`). */
    @Query("DELETE FROM app_automations WHERE houseName = :houseName")
    suspend fun deleteForHouse(houseName: String)
}
