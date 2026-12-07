package com.neteinstein.donaclone.core.data.appautomation

import com.neteinstein.donaclone.core.database.appautomation.AppAutomationDao
import com.neteinstein.donaclone.core.domain.repository.AppAutomationRepository
import com.neteinstein.donaclone.core.model.AppAutomation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AppAutomationRepositoryImpl(
    private val dao: AppAutomationDao,
    private val mapper: AppAutomationMapper,
) : AppAutomationRepository {
    override fun observeAutomations(houseName: String): Flow<List<AppAutomation>> =
        dao.observeForHouse(houseName).map { rows -> rows.mapNotNull(mapper::toDomain) }

    override suspend fun getAllAutomations(): List<AppAutomation> = dao.getAll().mapNotNull(mapper::toDomain)

    override suspend fun getAutomation(id: Long): AppAutomation? = dao.findById(id)?.let(mapper::toDomain)

    override suspend fun saveAutomation(automation: AppAutomation): Long {
        val rowId = dao.upsert(mapper.toEntity(automation))
        // An upsert that updated an existing row reports -1 rather than the row's id.
        return if (automation.id == 0L) rowId else automation.id
    }

    override suspend fun deleteAutomation(id: Long) = dao.deleteById(id)

    override suspend fun deleteAutomationsForHouse(houseName: String) = dao.deleteForHouse(houseName)

    override suspend fun setEnabled(
        id: Long,
        enabled: Boolean,
    ) = dao.setEnabled(id, enabled)
}
