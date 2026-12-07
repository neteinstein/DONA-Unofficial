package com.neteinstein.donaclone.core.automation.di

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.neteinstein.donaclone.core.automation.AppAutomationSchedulerImpl
import com.neteinstein.donaclone.core.automation.AppAutomationsStarter
import com.neteinstein.donaclone.core.automation.PhoneContextRepositoryImpl
import com.neteinstein.donaclone.core.automation.alarm.TriggerAlarmScheduler
import com.neteinstein.donaclone.core.automation.geofence.GeofenceRegistrar
import com.neteinstein.donaclone.core.automation.run.AppAutomationNotifications
import com.neteinstein.donaclone.core.automation.wifi.WifiReader
import com.neteinstein.donaclone.core.automation.wifi.WifiStateTracker
import com.neteinstein.donaclone.core.automation.wifi.WifiWatcher
import com.neteinstein.donaclone.core.domain.repository.AppAutomationScheduler
import com.neteinstein.donaclone.core.domain.repository.PhoneContextRepository
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

/** Bookkeeping for the background triggers (last Wi-Fi seen, last sync), not user settings. */
private val Context.appAutomationStateStore by preferencesDataStore(name = "app_automation_state")

val automationModule =
    module {
        single { AppAutomationNotifications(androidContext()) }
        single { GeofenceRegistrar(androidContext()) }
        single { TriggerAlarmScheduler(context = androidContext(), clock = get()) }
        single { WifiReader(androidContext()) }
        single {
            WifiStateTracker(
                context = androidContext(),
                reader = get(),
                getWifiTriggeredAutomations = get(),
                clock = get(),
                store = androidContext().appAutomationStateStore,
            )
        }
        single { WifiWatcher(context = androidContext(), tracker = get(), scope = get(named("applicationScope"))) }
        single {
            AppAutomationSchedulerImpl(
                context = androidContext(),
                geofences = get(),
                alarms = get(),
                wifiWatcher = get(),
                store = androidContext().appAutomationStateStore,
            )
        } bind AppAutomationScheduler::class
        single<PhoneContextRepository> { PhoneContextRepositoryImpl(context = androidContext(), wifiReader = get()) }
        single {
            AppAutomationsStarter(
                scope = get(named("applicationScope")),
                notifications = get(),
                syncAppAutomations = get(),
                wifiWatcher = get(),
                wifiTracker = get(),
            )
        }
    }
