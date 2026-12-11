package com.neteinstein.donaclone.core.data.di

import com.neteinstein.donaclone.core.data.actionconfirmation.ActionConfirmationRepositoryImpl
import com.neteinstein.donaclone.core.data.ambience.AmbienceRepositoryImpl
import com.neteinstein.donaclone.core.data.appautomation.AppAutomationMapper
import com.neteinstein.donaclone.core.data.appautomation.AppAutomationRepositoryImpl
import com.neteinstein.donaclone.core.data.auditlog.AuditLogRepositoryImpl
import com.neteinstein.donaclone.core.data.auth.AuthRepositoryImpl
import com.neteinstein.donaclone.core.data.automationicon.AutomationIconRepositoryImpl
import com.neteinstein.donaclone.core.data.biometric.BiometricRepositoryImpl
import com.neteinstein.donaclone.core.data.connectivity.ConnectivityRepositoryImpl
import com.neteinstein.donaclone.core.data.debug.DebugRepositoryImpl
import com.neteinstein.donaclone.core.data.device.DeviceRepositoryImpl
import com.neteinstein.donaclone.core.data.farfromhouse.FarFromHouseConfirmationRepositoryImpl
import com.neteinstein.donaclone.core.data.house.DiscoveryRepositoryImpl
import com.neteinstein.donaclone.core.data.house.HouseRepositoryImpl
import com.neteinstein.donaclone.core.data.mapper.HouseMapper
import com.neteinstein.donaclone.core.data.motion.DeviceMotionRepositoryImpl
import com.neteinstein.donaclone.core.data.roomsdisplay.RoomsDisplayRepositoryImpl
import com.neteinstein.donaclone.core.data.shutterinversion.ShutterInversionRepositoryImpl
import com.neteinstein.donaclone.core.data.shutterlimits.ShutterLimitsRepositoryImpl
import com.neteinstein.donaclone.core.data.theme.ThemeRepositoryImpl
import com.neteinstein.donaclone.core.data.update.UpdateInstallerImpl
import com.neteinstein.donaclone.core.data.update.UpdateRepositoryImpl
import com.neteinstein.donaclone.core.data.user.RoleRepositoryImpl
import com.neteinstein.donaclone.core.data.user.UserRepositoryImpl
import com.neteinstein.donaclone.core.data.weather.WeatherRepositoryImpl
import com.neteinstein.donaclone.core.domain.repository.ActionConfirmationRepository
import com.neteinstein.donaclone.core.domain.repository.AmbienceRepository
import com.neteinstein.donaclone.core.domain.repository.AppAutomationRepository
import com.neteinstein.donaclone.core.domain.repository.AuditLogRepository
import com.neteinstein.donaclone.core.domain.repository.AuthRepository
import com.neteinstein.donaclone.core.domain.repository.AutomationIconRepository
import com.neteinstein.donaclone.core.domain.repository.BiometricRepository
import com.neteinstein.donaclone.core.domain.repository.ConnectivityRepository
import com.neteinstein.donaclone.core.domain.repository.DebugRepository
import com.neteinstein.donaclone.core.domain.repository.DeviceMotionRepository
import com.neteinstein.donaclone.core.domain.repository.DeviceRepository
import com.neteinstein.donaclone.core.domain.repository.DiscoveryRepository
import com.neteinstein.donaclone.core.domain.repository.FarFromHouseConfirmationRepository
import com.neteinstein.donaclone.core.domain.repository.HouseRepository
import com.neteinstein.donaclone.core.domain.repository.RoleRepository
import com.neteinstein.donaclone.core.domain.repository.RoomsDisplayRepository
import com.neteinstein.donaclone.core.domain.repository.ShutterInversionRepository
import com.neteinstein.donaclone.core.domain.repository.ShutterLimitsRepository
import com.neteinstein.donaclone.core.domain.repository.ThemeRepository
import com.neteinstein.donaclone.core.domain.repository.UpdateInstaller
import com.neteinstein.donaclone.core.domain.repository.UpdateRepository
import com.neteinstein.donaclone.core.domain.repository.UserRepository
import com.neteinstein.donaclone.core.domain.repository.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import org.koin.core.qualifier.named
import org.koin.dsl.module

val dataModule =
    module {
        single { HouseMapper(cipher = get()) }
        single<HouseRepository> { HouseRepositoryImpl(houseDao = get(), sessionPreferences = get(), mapper = get()) }
        single<DiscoveryRepository> { DiscoveryRepositoryImpl(discoveryClient = get()) }
        single(named("applicationScope")) { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
        single<AuthRepository> {
            AuthRepositoryImpl(
                socket = get(),
                api = get(),
                houseRepository = get(),
                applicationScope = get(named("applicationScope")),
            )
        }
        single<DeviceRepository> {
            DeviceRepositoryImpl(api = get(), shutterInversion = get(), shutterLimits = get(), clock = get())
        }
        single<DeviceMotionRepository> { DeviceMotionRepositoryImpl() }
        single<AmbienceRepository> { AmbienceRepositoryImpl(api = get(), shutterInversion = get()) }
        single<AuditLogRepository> { AuditLogRepositoryImpl(api = get()) }
        single<UserRepository> { UserRepositoryImpl(api = get()) }
        single<RoleRepository> { RoleRepositoryImpl(api = get()) }
        single<ThemeRepository> { ThemeRepositoryImpl(themePreferences = get()) }
        single<BiometricRepository> { BiometricRepositoryImpl(biometricPreferences = get()) }
        single<DebugRepository> { DebugRepositoryImpl(debugPreferences = get()) }
        single<ActionConfirmationRepository> {
            ActionConfirmationRepositoryImpl(actionConfirmationPreferences = get())
        }
        single<RoomsDisplayRepository> { RoomsDisplayRepositoryImpl(roomsDisplayPreferences = get()) }
        single<AutomationIconRepository> {
            AutomationIconRepositoryImpl(preferences = get(), houseRepository = get())
        }
        single<ShutterInversionRepository> {
            ShutterInversionRepositoryImpl(preferences = get(), houseRepository = get())
        }
        single<ShutterLimitsRepository> {
            ShutterLimitsRepositoryImpl(preferences = get(), houseRepository = get())
        }
        single<ConnectivityRepository> { ConnectivityRepositoryImpl(observer = get()) }
        single<FarFromHouseConfirmationRepository> { FarFromHouseConfirmationRepositoryImpl() }
        single<UpdateRepository> {
            UpdateRepositoryImpl(
                api = get(),
                context = get(),
                downloadClient = get<OkHttpClient>(named("releases")),
            )
        }
        single<UpdateInstaller> { UpdateInstallerImpl(context = get()) }
        single<WeatherRepository> { WeatherRepositoryImpl(api = get()) }
        single { AppAutomationMapper() }
        single<AppAutomationRepository> { AppAutomationRepositoryImpl(dao = get(), mapper = get()) }
    }
