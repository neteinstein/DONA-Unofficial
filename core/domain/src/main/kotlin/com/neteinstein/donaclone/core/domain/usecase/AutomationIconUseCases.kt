package com.neteinstein.donaclone.core.domain.usecase

import com.neteinstein.donaclone.core.domain.repository.AutomationIconRepository
import com.neteinstein.donaclone.core.model.AutomationIcon
import com.neteinstein.donaclone.core.model.AutomationRef
import kotlinx.coroutines.flow.Flow

class ObserveAutomationIconsUseCase(
    private val repository: AutomationIconRepository,
) {
    operator fun invoke(): Flow<Map<AutomationRef, AutomationIcon>> = repository.observeIcons()
}

class SetAutomationIconUseCase(
    private val repository: AutomationIconRepository,
) {
    suspend operator fun invoke(
        ref: AutomationRef,
        icon: AutomationIcon?,
    ) = repository.setIcon(ref, icon)
}
