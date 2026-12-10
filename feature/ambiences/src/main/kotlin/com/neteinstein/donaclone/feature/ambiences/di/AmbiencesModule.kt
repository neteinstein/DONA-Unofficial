package com.neteinstein.donaclone.feature.ambiences.di

import com.neteinstein.donaclone.feature.ambiences.AmbiencesViewModel
import com.neteinstein.donaclone.feature.ambiences.AutomationEditorViewModel
import com.neteinstein.donaclone.feature.ambiences.appautomation.AppAutomationEditorViewModel
import com.neteinstein.donaclone.feature.ambiences.appautomation.AppAutomationListViewModel
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.androidx.viewmodel.dsl.viewModelOf
import org.koin.dsl.module

val ambiencesModule =
    module {
        viewModelOf(::AmbiencesViewModel)
        viewModel { (ambienceId: Int?) -> AutomationEditorViewModel(ambienceId, get(), get(), get(), get(), get(), get(), get(), get()) }
        viewModelOf(::AppAutomationListViewModel)
        viewModel { (automationId: Long?) ->
            AppAutomationEditorViewModel(
                automationId = automationId,
                getAppAutomation = get(),
                saveAppAutomation = get(),
                deleteAppAutomation = get(),
                runAppAutomation = get(),
                syncAppAutomations = get(),
                getDevices = get(),
                getRooms = get(),
                getAmbiences = get(),
                getCurrentSession = get(),
                getCurrentLocation = get(),
                getCurrentWifiSsid = get(),
                getCurrentWeather = get(),
                getNextTriggerTime = get(),
                observeAutomationIcons = get(),
                setAutomationIcon = get(),
            )
        }
    }
