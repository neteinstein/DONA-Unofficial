package com.neteinstein.donaclone.core.domain.usecase

import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.repository.AmbienceRepository
import com.neteinstein.donaclone.core.domain.repository.AppAutomationRepository
import com.neteinstein.donaclone.core.domain.repository.AppAutomationScheduler
import com.neteinstein.donaclone.core.domain.repository.AuthRepository
import com.neteinstein.donaclone.core.domain.repository.DeviceRepository
import com.neteinstein.donaclone.core.domain.repository.HouseRepository
import com.neteinstein.donaclone.core.domain.repository.PhoneContextRepository
import com.neteinstein.donaclone.core.domain.sun.SunCalculator
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.SessionStatus
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.WifiTransition
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The open house's app automations, following the user when they switch house. */
class ObserveAppAutomationsUseCase(
    private val repository: AppAutomationRepository,
    private val houseRepository: HouseRepository,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<List<AppAutomation>> =
        houseRepository.activeHouseName.flatMapLatest { houseName ->
            if (houseName == null) flowOf(emptyList()) else repository.observeAutomations(houseName)
        }
}

class GetAppAutomationUseCase(
    private val repository: AppAutomationRepository,
) {
    suspend operator fun invoke(id: Long): AppAutomation? = repository.getAutomation(id)
}

/**
 * Stores [AppAutomation] and re-registers what the phone watches for. An automation with no house
 * yet is filed under the open house, the one whose devices the editor offered.
 */
class SaveAppAutomationUseCase(
    private val repository: AppAutomationRepository,
    private val houseRepository: HouseRepository,
    private val scheduler: AppAutomationScheduler,
) {
    suspend operator fun invoke(automation: AppAutomation): DonaResult<Long> {
        val houseName =
            automation.houseName.ifBlank { houseRepository.activeHouseName.first() }
                ?: return DonaResult.Error(DonaFailure.NotAuthenticated("Open a house before adding an automation"))
        val id = repository.saveAutomation(automation.copy(houseName = houseName))
        scheduler.sync(repository.getAllAutomations())
        return DonaResult.Success(id)
    }
}

class DeleteAppAutomationUseCase(
    private val repository: AppAutomationRepository,
    private val scheduler: AppAutomationScheduler,
) {
    suspend operator fun invoke(id: Long) {
        repository.deleteAutomation(id)
        scheduler.sync(repository.getAllAutomations())
    }
}

class SetAppAutomationEnabledUseCase(
    private val repository: AppAutomationRepository,
    private val scheduler: AppAutomationScheduler,
) {
    suspend operator fun invoke(
        id: Long,
        enabled: Boolean,
    ) {
        repository.setEnabled(id, enabled)
        scheduler.sync(repository.getAllAutomations())
    }
}

/** Re-registers every automation with the system: on app start, after a reboot or an update
 * (both of which wipe geofences and alarms), and when a permission they need changes. */
class SyncAppAutomationsUseCase(
    private val repository: AppAutomationRepository,
    private val scheduler: AppAutomationScheduler,
) {
    suspend operator fun invoke() = scheduler.sync(repository.getAllAutomations())
}

/** The enabled Wi-Fi automations that the phone moving from [previousSsid] to [currentSsid]
 * (either null for "no Wi-Fi") sets off: disconnects from the old network, connects to the new. */
class GetWifiTriggeredAutomationsUseCase(
    private val repository: AppAutomationRepository,
) {
    suspend operator fun invoke(
        previousSsid: String?,
        currentSsid: String?,
    ): List<AppAutomation> {
        if (previousSsid == currentSsid) return emptyList()
        return repository.getAllAutomations().filter { automation ->
            val trigger = automation.trigger as? AppTrigger.Wifi ?: return@filter false
            automation.enabled &&
                when (trigger.transition) {
                    WifiTransition.CONNECT -> currentSsid != null && trigger.ssid.trim() == currentSsid
                    WifiTransition.DISCONNECT -> previousSsid != null && trigger.ssid.trim() == previousSsid
                }
        }
    }
}

/**
 * Sends an app automation's actions to its house's hub, the way the app would if the user tapped
 * them, in list order. One failed action doesn't stop the rest; the first failure is reported.
 *
 * Runs in the background, often with the app closed, so it brings its own connection: it uses
 * the app's session when that's already for the right house (reconnecting it if the socket
 * dropped while the app was in the background), and otherwise signs in just for the run and
 * signs out again afterwards. It never takes over a session that's open on a different house.
 *
 * Registered as a single instance, so overlapping triggers (arriving home and joining the home
 * Wi-Fi at once) take turns instead of signing in over each other.
 */
class RunAppAutomationUseCase(
    private val authRepository: AuthRepository,
    private val houseRepository: HouseRepository,
    private val deviceRepository: DeviceRepository,
    private val ambienceRepository: AmbienceRepository,
) {
    private val mutex = Mutex()

    suspend operator fun invoke(automation: AppAutomation): DonaResult<Unit> {
        mutex.withLock {
            val session = authRepository.currentSession
            if (session != null && session.houseName != automation.houseName) {
                return DonaResult.Error(
                    DonaFailure.NotAuthenticated("The app is open on ${session.houseName}, not ${automation.houseName}"),
                )
            }
            var signedInForThisRun = false
            if (session == null || authRepository.sessionState.value != SessionStatus.CONNECTED) {
                val house =
                    houseRepository.getHouse(automation.houseName)
                        ?: return DonaResult.Error(
                            DonaFailure.NotAuthenticated("${automation.houseName} is no longer saved in the app"),
                        )
                val login = authRepository.login(house)
                if (login is DonaResult.Error) return login
                signedInForThisRun = session == null
            }
            try {
                return runActions(automation.actions)
            } finally {
                if (signedInForThisRun) withContext(NonCancellable) { authRepository.logout() }
            }
        }
    }

    private suspend fun runActions(actions: List<AppAction>): DonaResult<Unit> {
        // Sending a command or starting a scene needs the hub's own copy of that object first.
        if (actions.any { it is AppAction.ControlDevice }) {
            (deviceRepository.getOutputDevices() as? DonaResult.Error)?.let { return it }
        }
        if (actions.any { it is AppAction.RunScene }) {
            (ambienceRepository.getAmbiences() as? DonaResult.Error)?.let { return it }
        }
        var firstFailure: DonaFailure? = null
        for (action in actions) {
            val result =
                when (action) {
                    is AppAction.RunScene -> ambienceRepository.triggerAmbience(action.ambienceId, run = true)
                    is AppAction.ControlDevice -> deviceRepository.sendCommand(action.command)
                }
            if (result is DonaResult.Error && firstFailure == null) firstFailure = result.failure
        }
        return firstFailure?.let { DonaResult.Error(it) } ?: DonaResult.Success(Unit)
    }
}

class GetCurrentLocationUseCase(
    private val repository: PhoneContextRepository,
) {
    suspend operator fun invoke(): GeoPoint? = repository.currentLocation()
}

class GetCurrentWifiSsidUseCase(
    private val repository: PhoneContextRepository,
) {
    operator fun invoke(): String? = repository.currentWifiSsid()
}

/** When a sun trigger will next fire, as epoch millis (see [SunCalculator.next]). */
class GetNextSunEventUseCase(
    private val clock: Clock,
) {
    operator fun invoke(
        event: SunEvent,
        location: GeoPoint,
        offsetMinutes: Int,
    ): Long? = SunCalculator.next(event, location, offsetMinutes, afterMillis = clock.nowMillis())
}
