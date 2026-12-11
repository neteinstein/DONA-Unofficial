package com.neteinstein.donaclone.core.data.shutterlimits

import com.neteinstein.donaclone.core.database.prefs.ShutterLimitsPreferences
import com.neteinstein.donaclone.core.domain.repository.HouseRepository
import com.neteinstein.donaclone.core.domain.repository.ShutterLimitsRepository
import com.neteinstein.donaclone.core.model.ShutterLimits
import kotlinx.coroutines.flow.first

class ShutterLimitsRepositoryImpl(
    private val preferences: ShutterLimitsPreferences,
    private val houseRepository: HouseRepository,
) : ShutterLimitsRepository {
    override suspend fun limits(): Map<Int, ShutterLimits> {
        val houseName = houseRepository.activeHouseName.first() ?: return emptyMap()
        return preferences.limits(houseName).first()
    }

    override suspend fun setLimits(
        deviceId: Int,
        limits: ShutterLimits,
    ) {
        val houseName = houseRepository.activeHouseName.first() ?: return
        preferences.setLimits(houseName, deviceId, limits)
    }
}
