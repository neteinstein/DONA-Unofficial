package com.neteinstein.donaclone.core.data.automationicon

import com.neteinstein.donaclone.core.database.prefs.AutomationIconPreferences
import com.neteinstein.donaclone.core.domain.repository.AutomationIconRepository
import com.neteinstein.donaclone.core.domain.repository.HouseRepository
import com.neteinstein.donaclone.core.model.AutomationIcon
import com.neteinstein.donaclone.core.model.AutomationRef
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class AutomationIconRepositoryImpl(
    private val preferences: AutomationIconPreferences,
    private val houseRepository: HouseRepository,
) : AutomationIconRepository {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeIcons(): Flow<Map<AutomationRef, AutomationIcon>> =
        houseRepository.activeHouseName.flatMapLatest { houseName ->
            if (houseName == null) {
                flowOf(emptyMap())
            } else {
                preferences.icons(houseName).map { raw ->
                    raw.entries
                        .mapNotNull { (key, name) ->
                            val ref = refOf(key) ?: return@mapNotNull null
                            val icon = AutomationIcon.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
                            ref to icon
                        }.toMap()
                }
            }
        }

    override suspend fun setIcon(
        ref: AutomationRef,
        icon: AutomationIcon?,
    ) {
        val houseName = houseRepository.activeHouseName.first() ?: return
        preferences.setIcon(houseName, keyOf(ref), icon?.name)
    }

    internal companion object {
        private const val SCENE_PREFIX = "s"
        private const val APP_PREFIX = "a"

        fun keyOf(ref: AutomationRef): String =
            when (ref) {
                is AutomationRef.HubScene -> "$SCENE_PREFIX${ref.ambienceId}"
                is AutomationRef.OnPhone -> "$APP_PREFIX${ref.appAutomationId}"
            }

        fun refOf(key: String): AutomationRef? =
            when {
                key.startsWith(SCENE_PREFIX) -> key.drop(1).toIntOrNull()?.let { AutomationRef.HubScene(it) }
                key.startsWith(APP_PREFIX) -> key.drop(1).toLongOrNull()?.let { AutomationRef.OnPhone(it) }
                else -> null
            }
    }
}
