package com.neteinstein.donaclone.core.domain.usecase

import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.common.DonaFailure
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.appautomation.AppConditions
import com.neteinstein.donaclone.core.domain.appautomation.TriggerTimes
import com.neteinstein.donaclone.core.domain.repository.AmbienceRepository
import com.neteinstein.donaclone.core.domain.repository.AppAutomationRepository
import com.neteinstein.donaclone.core.domain.repository.AppAutomationScheduler
import com.neteinstein.donaclone.core.domain.repository.AuthRepository
import com.neteinstein.donaclone.core.domain.repository.DeviceRepository
import com.neteinstein.donaclone.core.domain.repository.HouseRepository
import com.neteinstein.donaclone.core.domain.repository.PhoneContextRepository
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppCondition
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.SessionStatus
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
import java.time.Instant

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

/** How a run went, when it didn't fail. */
sealed interface AppAutomationOutcome {
    /** Every action was sent. */
    data object Ran : AppAutomationOutcome

    /** [unmet] didn't hold, so nothing was sent. */
    data class Skipped(
        val unmet: AppCondition,
    ) : AppAutomationOutcome
}

/**
 * Sends an app automation's actions to its house's hub, the way the app would if the user tapped
 * them, in list order. One failed action doesn't stop the rest; the first failure is reported.
 *
 * First, unless told not to, it checks the automation's conditions: the phone's own ones (the
 * time, the sun, where the phone is, its Wi-Fi) before connecting to anything, so a run that's
 * going to be skipped doesn't sign in for nothing, and then the device states, from the hub.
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
    private val phoneContextRepository: PhoneContextRepository,
    private val clock: Clock,
) {
    private val mutex = Mutex()

    /** [checkConditions] false sends the actions whatever the conditions say ("run now"). */
    suspend operator fun invoke(
        automation: AppAutomation,
        checkConditions: Boolean = true,
    ): DonaResult<AppAutomationOutcome> {
        mutex.withLock {
            val conditions = if (checkConditions) automation.conditions else emptyList()
            firstUnmetOnPhone(conditions.filterNot { it.needsHub })?.let { return DonaResult.Success(AppAutomationOutcome.Skipped(it)) }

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
                val deviceConditions = conditions.filterIsInstance<AppCondition.DeviceState>()
                if (deviceConditions.isNotEmpty()) {
                    val devices =
                        when (val states = deviceStates(deviceConditions)) {
                            is DonaResult.Error -> return states
                            is DonaResult.Success -> states.data
                        }
                    deviceConditions
                        .firstOrNull { !AppConditions.deviceHolds(it, devices) }
                        ?.let { return DonaResult.Success(AppAutomationOutcome.Skipped(it)) }
                }
                return when (val sent = runActions(automation.actions)) {
                    is DonaResult.Error -> sent
                    is DonaResult.Success -> DonaResult.Success(AppAutomationOutcome.Ran)
                }
            } finally {
                if (signedInForThisRun) withContext(NonCancellable) { authRepository.logout() }
            }
        }
    }

    /** The first of [conditions] (none needing the hub) that doesn't hold right now. The
     * location is only looked up if a condition needs it: it can take a few seconds. */
    private suspend fun firstUnmetOnPhone(conditions: List<AppCondition>): AppCondition? {
        val nowMillis = clock.nowMillis()
        val now = Instant.ofEpochMilli(nowMillis).atZone(clock.zone())
        var location: GeoPoint? = null
        var locationLookedUp = false
        // The slow one last, so a quick "no" doesn't wait for a location fix.
        for (condition in conditions.sortedBy { it is AppCondition.Location }) {
            val holds =
                when (condition) {
                    is AppCondition.TimeWindow -> AppConditions.timeWindowHolds(condition, now)
                    is AppCondition.Sun -> AppConditions.sunHolds(condition, nowMillis)
                    is AppCondition.Wifi -> AppConditions.wifiHolds(condition, phoneContextRepository.currentWifiSsid())
                    is AppCondition.Location -> {
                        if (!locationLookedUp) {
                            location = phoneContextRepository.currentLocation()
                            locationLookedUp = true
                        }
                        AppConditions.locationHolds(condition, location)
                    }
                    is AppCondition.DeviceState -> true
                }
            if (!holds) return condition
        }
        return null
    }

    /** The current state of the devices [conditions] look at: outputs, plus inputs if needed. */
    private suspend fun deviceStates(conditions: List<AppCondition.DeviceState>): DonaResult<List<Device>> {
        val outputs =
            if (conditions.any { !it.kind.isInput }) {
                when (val result = deviceRepository.getOutputDevices()) {
                    is DonaResult.Error -> return result
                    is DonaResult.Success -> result.data
                }
            } else {
                emptyList()
            }
        val inputs =
            if (conditions.any { it.kind.isInput }) {
                when (val result = deviceRepository.getInputDevices()) {
                    is DonaResult.Error -> return result
                    is DonaResult.Success -> result.data
                }
            } else {
                emptyList()
            }
        return DonaResult.Success(outputs + inputs)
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

/** When a sunrise/sunset or clock-time trigger will next fire, as epoch millis; null for
 * other triggers (see [TriggerTimes.next]). */
class GetNextTriggerTimeUseCase(
    private val clock: Clock,
) {
    operator fun invoke(trigger: AppTrigger): Long? = TriggerTimes.next(trigger, afterMillis = clock.nowMillis(), zone = clock.zone())
}
