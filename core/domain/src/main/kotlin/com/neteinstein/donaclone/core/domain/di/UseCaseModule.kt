package com.neteinstein.donaclone.core.domain.di

import com.neteinstein.donaclone.core.domain.usecase.AbortLoginUseCase
import com.neteinstein.donaclone.core.domain.usecase.CanInstallUpdatesUseCase
import com.neteinstein.donaclone.core.domain.usecase.CheckFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.CheckForUpdateUseCase
import com.neteinstein.donaclone.core.domain.usecase.ClearDownloadedUpdateUseCase
import com.neteinstein.donaclone.core.domain.usecase.ConfirmFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.CreateUserUseCase
import com.neteinstein.donaclone.core.domain.usecase.DeleteAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.DeleteAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.DeleteHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.DeleteUserUseCase
import com.neteinstein.donaclone.core.domain.usecase.DiscoverHousesUseCase
import com.neteinstein.donaclone.core.domain.usecase.DownloadUpdateUseCase
import com.neteinstein.donaclone.core.domain.usecase.EndDeviceMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.EstimateAmbienceRunTimeUseCase
import com.neteinstein.donaclone.core.domain.usecase.ForgetFarFromHouseConfirmationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetActiveHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAmbiencesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAuditLogUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAutomationDetailUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentLocationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentSessionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentWeatherUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentWifiSsidUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetDeviceMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetDevicesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetNextTriggerTimeUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetRolesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetRoomsUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetUsersUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetWifiTriggeredAutomationsUseCase
import com.neteinstein.donaclone.core.domain.usecase.InstallUpdateUseCase
import com.neteinstein.donaclone.core.domain.usecase.LoginUseCase
import com.neteinstein.donaclone.core.domain.usecase.LogoutUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveActionConfirmationEnabledUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveAmbienceUpdatesUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveAppAutomationsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveAutomationIconsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveBiometricEnabledUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveConnectivityUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveDebugModeUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveDeviceMotionsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveDeviceUpdatesUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveDpuUnreachableUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveHousesUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveInvertedShuttersUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveRoomOrderUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveRoomsExpandedByDefaultUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveSessionStateUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveThemeModeUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveUseWallpaperColorsUseCase
import com.neteinstein.donaclone.core.domain.usecase.OpenInstallPermissionSettingsUseCase
import com.neteinstein.donaclone.core.domain.usecase.RetryConnectionUseCase
import com.neteinstein.donaclone.core.domain.usecase.RunAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.SaveAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.SaveAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.SaveHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.SendDeviceCommandUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetActionConfirmationEnabledUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetActiveHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetAppAutomationEnabledUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetAppForegroundUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetAutomationIconUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetBiometricEnabledUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetDebugModeUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetRoomOrderUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetRoomsExpandedByDefaultUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetShutterInvertedUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetThemeModeUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetUseWallpaperColorsUseCase
import com.neteinstein.donaclone.core.domain.usecase.SettleShutterMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.StartDeviceMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.StartShutterMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.StopShutterMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.SyncAppAutomationsUseCase
import com.neteinstein.donaclone.core.domain.usecase.TriggerAmbienceUseCase
import com.neteinstein.donaclone.core.domain.usecase.UpdateUserUseCase
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val useCaseModule =
    module {
        factoryOf(::ObserveHousesUseCase)
        factoryOf(::SaveHouseUseCase)
        factoryOf(::DeleteHouseUseCase)
        factoryOf(::GetActiveHouseUseCase)
        factoryOf(::SetActiveHouseUseCase)
        factoryOf(::DiscoverHousesUseCase)
        factoryOf(::CheckFarFromHouseUseCase)
        factoryOf(::ConfirmFarFromHouseUseCase)
        factoryOf(::ForgetFarFromHouseConfirmationUseCase)

        factoryOf(::LoginUseCase)
        factoryOf(::LogoutUseCase)
        factoryOf(::AbortLoginUseCase)
        factoryOf(::ObserveSessionStateUseCase)
        factoryOf(::GetCurrentSessionUseCase)
        factoryOf(::RetryConnectionUseCase)
        factoryOf(::ObserveDpuUnreachableUseCase)
        factoryOf(::SetAppForegroundUseCase)

        factoryOf(::GetRoomsUseCase)
        factoryOf(::GetDevicesUseCase)
        factoryOf(::SendDeviceCommandUseCase)
        factoryOf(::ObserveDeviceUpdatesUseCase)
        factoryOf(::ObserveDeviceMotionsUseCase)
        factoryOf(::GetDeviceMotionUseCase)
        factoryOf(::StartDeviceMotionUseCase)
        factoryOf(::EndDeviceMotionUseCase)
        factoryOf(::StartShutterMotionUseCase)
        factoryOf(::StopShutterMotionUseCase)
        factoryOf(::SettleShutterMotionUseCase)

        factoryOf(::GetAmbiencesUseCase)
        factoryOf(::GetAutomationDetailUseCase)
        factoryOf(::TriggerAmbienceUseCase)
        factoryOf(::ObserveAmbienceUpdatesUseCase)
        factoryOf(::EstimateAmbienceRunTimeUseCase)
        factoryOf(::SaveAutomationUseCase)
        factoryOf(::DeleteAutomationUseCase)

        factoryOf(::ObserveAppAutomationsUseCase)
        factoryOf(::GetAppAutomationUseCase)
        factoryOf(::SaveAppAutomationUseCase)
        factoryOf(::DeleteAppAutomationUseCase)
        factoryOf(::SetAppAutomationEnabledUseCase)
        factoryOf(::SyncAppAutomationsUseCase)
        factoryOf(::GetWifiTriggeredAutomationsUseCase)
        factoryOf(::GetCurrentLocationUseCase)
        factoryOf(::GetCurrentWifiSsidUseCase)
        factoryOf(::GetCurrentWeatherUseCase)
        factoryOf(::GetNextTriggerTimeUseCase)
        // One instance, so its lock really does make overlapping background runs take turns.
        singleOf(::RunAppAutomationUseCase)

        factoryOf(::GetAuditLogUseCase)
        factoryOf(::GetUsersUseCase)
        factoryOf(::CreateUserUseCase)
        factoryOf(::UpdateUserUseCase)
        factoryOf(::DeleteUserUseCase)
        factoryOf(::GetRolesUseCase)

        factoryOf(::ObserveThemeModeUseCase)
        factoryOf(::SetThemeModeUseCase)
        factoryOf(::ObserveUseWallpaperColorsUseCase)
        factoryOf(::SetUseWallpaperColorsUseCase)
        factoryOf(::ObserveBiometricEnabledUseCase)
        factoryOf(::SetBiometricEnabledUseCase)
        factoryOf(::ObserveConnectivityUseCase)
        factoryOf(::ObserveRoomsExpandedByDefaultUseCase)
        factoryOf(::SetRoomsExpandedByDefaultUseCase)
        factoryOf(::ObserveRoomOrderUseCase)
        factoryOf(::SetRoomOrderUseCase)
        factoryOf(::ObserveDebugModeUseCase)
        factoryOf(::SetDebugModeUseCase)
        factoryOf(::ObserveActionConfirmationEnabledUseCase)
        factoryOf(::SetActionConfirmationEnabledUseCase)
        factoryOf(::ObserveInvertedShuttersUseCase)
        factoryOf(::ObserveAutomationIconsUseCase)
        factoryOf(::SetAutomationIconUseCase)
        factoryOf(::SetShutterInvertedUseCase)

        factoryOf(::CheckForUpdateUseCase)
        factoryOf(::DownloadUpdateUseCase)
        factoryOf(::ClearDownloadedUpdateUseCase)
        factoryOf(::CanInstallUpdatesUseCase)
        factoryOf(::InstallUpdateUseCase)
        factoryOf(::OpenInstallPermissionSettingsUseCase)
    }
