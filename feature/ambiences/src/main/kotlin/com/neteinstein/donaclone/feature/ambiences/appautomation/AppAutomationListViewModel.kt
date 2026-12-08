package com.neteinstein.donaclone.feature.ambiences.appautomation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neteinstein.donaclone.core.domain.usecase.ObserveAppAutomationsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveAutomationIconsUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetAppAutomationEnabledUseCase
import com.neteinstein.donaclone.core.domain.usecase.SyncAppAutomationsUseCase
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AutomationIcon
import com.neteinstein.donaclone.core.model.AutomationRef
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The open house's app automations, for the top of the Automations tab, and every automation's picked icon. */
class AppAutomationListViewModel(
    observeAppAutomations: ObserveAppAutomationsUseCase,
    observeAutomationIcons: ObserveAutomationIconsUseCase,
    private val setAppAutomationEnabled: SetAppAutomationEnabledUseCase,
    private val syncAppAutomations: SyncAppAutomationsUseCase,
) : ViewModel() {
    val automations: StateFlow<List<AppAutomation>> =
        observeAppAutomations().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The icon picked for each automation, hub scenes included, for the whole Automations tab. */
    val icons: StateFlow<Map<AutomationRef, AutomationIcon>> =
        observeAutomationIcons().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun setEnabled(
        automation: AppAutomation,
        enabled: Boolean,
    ) {
        viewModelScope.launch { setAppAutomationEnabled(automation.id, enabled) }
    }

    /** On returning to the screen: the user may have just granted (or taken away) a permission
     * in system settings, which decides what can be registered. A no-op when nothing changed. */
    fun resync() {
        viewModelScope.launch { syncAppAutomations() }
    }
}
