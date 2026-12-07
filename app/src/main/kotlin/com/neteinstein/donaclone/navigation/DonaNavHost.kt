package com.neteinstein.donaclone.navigation

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentSessionUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveSessionStateUseCase
import com.neteinstein.donaclone.core.model.SessionStatus
import com.neteinstein.donaclone.feature.ambiences.AutomationEditorRoute
import com.neteinstein.donaclone.feature.ambiences.appautomation.AppAutomationEditorRoute
import com.neteinstein.donaclone.feature.devices.DeviceDetailRoute
import com.neteinstein.donaclone.feature.houses.HousesRoute
import com.neteinstein.donaclone.feature.login.LoginRoute
import com.neteinstein.donaclone.feature.settings.AuditLogRoute
import com.neteinstein.donaclone.feature.settings.ManageUsersRoute
import com.neteinstein.donaclone.feature.settings.ShutterFixerRoute
import org.koin.compose.koinInject

object DonaDestinations {
    const val LOGIN = "login"
    const val HOUSES_EDIT_ARG = "editHouseName"
    const val HOUSES = "houses?$HOUSES_EDIT_ARG={$HOUSES_EDIT_ARG}"
    const val MAIN = "main"
    const val DEVICE_DETAIL_ARG = "deviceId"
    const val DEVICE_DETAIL = "device_detail/{$DEVICE_DETAIL_ARG}"
    const val AUTOMATION_EDITOR = "automation_editor"
    const val AUTOMATION_DETAIL_ARG = "ambienceId"
    const val AUTOMATION_DETAIL = "automation_detail/{$AUTOMATION_DETAIL_ARG}"
    const val APP_AUTOMATION_ARG = "appAutomationId"
    const val APP_AUTOMATION_EDITOR = "app_automation_editor?$APP_AUTOMATION_ARG={$APP_AUTOMATION_ARG}"
    const val AUDIT_LOG = "audit_log"
    const val MANAGE_USERS = "manage_users"
    const val SHUTTER_FIXER = "shutter_fixer"

    /** The Houses screen, optionally opening straight into [houseName]'s editor. */
    fun housesRoute(houseName: String? = null) =
        if (houseName == null) "houses" else "houses?$HOUSES_EDIT_ARG=${Uri.encode(houseName)}"

    fun deviceDetailRoute(deviceId: Int) = "device_detail/$deviceId"

    fun automationDetailRoute(ambienceId: Int) = "automation_detail/$ambienceId"

    /** The app-automation editor: a new one with no [id], otherwise that one. */
    fun appAutomationEditorRoute(id: Long? = null) =
        if (id == null) "app_automation_editor" else "app_automation_editor?$APP_AUTOMATION_ARG=$id"
}

@Composable
fun DonaNavHost(navController: NavHostController = rememberNavController()) {
    // Reacts to a session drop that wasn't triggered by an explicit, user-initiated logout (see
    // AuthRepositoryImpl's reconnect-with-retry loop) by returning to Login. Explicit logouts
    // keep working through each screen's own onLoggedOut callback below; this observer is guarded
    // so it never double-navigates on top of that.
    val observeSessionState: ObserveSessionStateUseCase = koinInject()
    val sessionState by observeSessionState().collectAsState()
    val backStackEntry by navController.currentBackStackEntryAsState()

    LaunchedEffect(sessionState, backStackEntry) {
        val onAuthenticatedRoute =
            backStackEntry?.destination?.route?.let { route ->
                route == DonaDestinations.MAIN || route == DonaDestinations.DEVICE_DETAIL ||
                    route == DonaDestinations.AUTOMATION_EDITOR || route == DonaDestinations.AUTOMATION_DETAIL ||
                    route == DonaDestinations.APP_AUTOMATION_EDITOR ||
                    route == DonaDestinations.AUDIT_LOG || route == DonaDestinations.MANAGE_USERS ||
                    route == DonaDestinations.SHUTTER_FIXER
            } == true
        if (sessionState == SessionStatus.DISCONNECTED && onAuthenticatedRoute) {
            navigateToLogin(navController)
        }
    }

    // A biometric unlock (see BiometricLockRoute) performs a full login before this composable
    // ever mounts, so starting fresh at LOGIN here would waste that and force a redundant manual
    // tap — start at MAIN whenever a session is already live.
    val getCurrentSession: GetCurrentSessionUseCase = koinInject()
    val startDestination = if (getCurrentSession() != null) DonaDestinations.MAIN else DonaDestinations.LOGIN

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { fadeIn(tween(250)) + slideInHorizontally(tween(250)) { it / 8 } },
        exitTransition = { fadeOut(tween(200)) },
        popEnterTransition = { fadeIn(tween(250)) },
        popExitTransition = { fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { it / 8 } },
    ) {
        composable(DonaDestinations.LOGIN) {
            LoginRoute(
                onLoggedIn = {
                    navController.navigate(DonaDestinations.MAIN) {
                        popUpTo(DonaDestinations.LOGIN) { inclusive = true }
                    }
                },
                onManageHouses = { navController.navigate(DonaDestinations.housesRoute()) },
                // The login screen's username/password fields are read-only — tapping one opens
                // that house's editor, where the credentials actually live.
                onEditHouse = { house -> navController.navigate(DonaDestinations.housesRoute(house.name)) },
            )
        }

        composable(
            DonaDestinations.HOUSES,
            arguments =
                listOf(
                    navArgument(DonaDestinations.HOUSES_EDIT_ARG) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
        ) { backStack ->
            HousesRoute(
                onDone = { navController.popBackStack() },
                editHouseName = backStack.arguments?.getString(DonaDestinations.HOUSES_EDIT_ARG),
            )
        }

        composable(DonaDestinations.MAIN) {
            MainScreen(
                onOpenDeviceDetail = { deviceId ->
                    navController.navigate(DonaDestinations.deviceDetailRoute(deviceId))
                },
                onOpenHouses = { navController.navigate(DonaDestinations.housesRoute()) },
                onOpenAuditLog = { navController.navigate(DonaDestinations.AUDIT_LOG) },
                onOpenManageUsers = { navController.navigate(DonaDestinations.MANAGE_USERS) },
                onOpenShutterFixer = { navController.navigate(DonaDestinations.SHUTTER_FIXER) },
                onLoggedOut = { navigateToLogin(navController) },
                onCreateAutomation = { navController.navigate(DonaDestinations.AUTOMATION_EDITOR) },
                onOpenAutomationDetail = { ambienceId ->
                    navController.navigate(DonaDestinations.automationDetailRoute(ambienceId))
                },
                onCreateAppAutomation = { navController.navigate(DonaDestinations.appAutomationEditorRoute()) },
                onOpenAppAutomation = { id -> navController.navigate(DonaDestinations.appAutomationEditorRoute(id)) },
            )
        }

        composable(DonaDestinations.AUDIT_LOG) {
            AuditLogRoute(onBack = { navController.popBackStack() })
        }

        composable(DonaDestinations.MANAGE_USERS) {
            ManageUsersRoute(onBack = { navController.popBackStack() })
        }

        composable(DonaDestinations.SHUTTER_FIXER) {
            ShutterFixerRoute(onBack = { navController.popBackStack() })
        }

        composable(
            DonaDestinations.DEVICE_DETAIL,
            arguments = listOf(navArgument(DonaDestinations.DEVICE_DETAIL_ARG) { type = NavType.IntType }),
        ) { backStack ->
            val deviceId = backStack.arguments?.getInt(DonaDestinations.DEVICE_DETAIL_ARG) ?: return@composable
            DeviceDetailRoute(deviceId = deviceId, onBack = { navController.popBackStack() })
        }

        composable(DonaDestinations.AUTOMATION_EDITOR) {
            AutomationEditorRoute(onDone = { navController.popBackStack() })
        }

        composable(
            DonaDestinations.AUTOMATION_DETAIL,
            arguments = listOf(navArgument(DonaDestinations.AUTOMATION_DETAIL_ARG) { type = NavType.IntType }),
        ) { backStack ->
            val ambienceId = backStack.arguments?.getInt(DonaDestinations.AUTOMATION_DETAIL_ARG) ?: return@composable
            AutomationEditorRoute(ambienceId = ambienceId, onDone = { navController.popBackStack() })
        }

        composable(
            DonaDestinations.APP_AUTOMATION_EDITOR,
            arguments =
                listOf(
                    navArgument(DonaDestinations.APP_AUTOMATION_ARG) {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                ),
        ) { backStack ->
            val id = backStack.arguments?.getLong(DonaDestinations.APP_AUTOMATION_ARG)?.takeIf { it > 0 }
            AppAutomationEditorRoute(automationId = id, onDone = { navController.popBackStack() })
        }
    }
}

private fun navigateToLogin(navController: NavHostController) {
    navController.navigate(DonaDestinations.LOGIN) {
        popUpTo(DonaDestinations.MAIN) { inclusive = true }
    }
}
