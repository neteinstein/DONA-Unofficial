package com.neteinstein.donaclone.feature.ambiences.appautomation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.usecase.DeleteAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAmbiencesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentLocationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentSessionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentWifiSsidUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetDevicesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetNextSunEventUseCase
import com.neteinstein.donaclone.core.domain.usecase.RunAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.SaveAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.SyncAppAutomationsUseCase
import com.neteinstein.donaclone.core.model.Ambience
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.MAX_GEOFENCE_RADIUS_METERS
import com.neteinstein.donaclone.core.model.MIN_GEOFENCE_RADIUS_METERS
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.WifiTransition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TriggerKind { LOCATION, SUN, WIFI }

data class AppAutomationEditorUiState(
    val isLoading: Boolean = true,
    val isNew: Boolean = true,
    val name: String = "",
    val enabled: Boolean = true,
    val houseName: String = "",
    val triggerKind: TriggerKind = TriggerKind.LOCATION,
    val locationTransition: LocationTransition = LocationTransition.ARRIVE,
    val radiusMeters: Int = DEFAULT_RADIUS_METERS,
    /** The middle of the circle for a location trigger, and where sunrise/sunset are worked
     * out for a sun trigger: in both cases, normally the house. */
    val place: GeoPoint? = null,
    val sunEvent: SunEvent = SunEvent.SUNSET,
    val sunOffsetMinutes: Int = 0,
    val nextSunEventMillis: Long? = null,
    val wifiTransition: WifiTransition = WifiTransition.CONNECT,
    val ssid: String = "",
    val actions: List<AppAction> = emptyList(),
    /** What an action can be: the hub's controllable devices and its scenes. */
    val devices: List<Device> = emptyList(),
    val scenes: List<Ambience> = emptyList(),
    val pickerError: String? = null,
    val isLocating: Boolean = false,
    val isSaving: Boolean = false,
    val isRunning: Boolean = false,
    /** A one-off note for a snackbar; cleared with [AppAutomationEditorViewModel.messageShown]. */
    val message: String? = null,
    /** Saved or deleted: time to close the editor. */
    val isDone: Boolean = false,
) {
    /** The trigger as it stands, or null while something it needs is missing. */
    val trigger: AppTrigger?
        get() =
            when (triggerKind) {
                TriggerKind.LOCATION -> place?.let { AppTrigger.Location(it, radiusMeters, locationTransition) }
                TriggerKind.SUN -> place?.let { AppTrigger.Sun(sunEvent, sunOffsetMinutes, it) }
                TriggerKind.WIFI -> ssid.trim().takeIf { it.isNotEmpty() }?.let { AppTrigger.Wifi(it, wifiTransition) }
            }

    /** Why it can't be saved yet, or null when it can. */
    val missing: String?
        get() =
            when {
                trigger == null && triggerKind == TriggerKind.WIFI -> "Enter the Wi-Fi network's name"
                trigger == null -> "Set the place: tap “Use my current location”"
                actions.isEmpty() -> "Add at least one action"
                else -> null
            }

    companion object {
        const val DEFAULT_RADIUS_METERS = 150
    }
}

class AppAutomationEditorViewModel(
    private val automationId: Long?,
    private val getAppAutomation: GetAppAutomationUseCase,
    private val saveAppAutomation: SaveAppAutomationUseCase,
    private val deleteAppAutomation: DeleteAppAutomationUseCase,
    private val runAppAutomation: RunAppAutomationUseCase,
    private val syncAppAutomations: SyncAppAutomationsUseCase,
    private val getDevices: GetDevicesUseCase,
    private val getAmbiences: GetAmbiencesUseCase,
    private val getCurrentSession: GetCurrentSessionUseCase,
    private val getCurrentLocation: GetCurrentLocationUseCase,
    private val getCurrentWifiSsid: GetCurrentWifiSsidUseCase,
    private val getNextSunEvent: GetNextSunEventUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AppAutomationEditorUiState())
    val uiState: StateFlow<AppAutomationEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val existing = automationId?.let { getAppAutomation(it) }
            if (existing != null) {
                edit { existing.toUiState(it) }
            } else {
                edit { it.copy(houseName = getCurrentSession()?.houseName.orEmpty()) }
            }
            edit { it.copy(isLoading = false) }
            loadPickerOptions()
        }
    }

    fun setName(name: String) = edit { it.copy(name = name) }

    fun setTriggerKind(kind: TriggerKind) = edit { it.copy(triggerKind = kind) }

    fun setLocationTransition(transition: LocationTransition) = edit { it.copy(locationTransition = transition) }

    fun setRadius(meters: Int) =
        edit { it.copy(radiusMeters = meters.coerceIn(MIN_GEOFENCE_RADIUS_METERS, MAX_GEOFENCE_RADIUS_METERS)) }

    fun setSunEvent(event: SunEvent) = edit { it.copy(sunEvent = event) }

    fun setSunOffset(minutes: Int) = edit { it.copy(sunOffsetMinutes = minutes.coerceIn(-MAX_SUN_OFFSET, MAX_SUN_OFFSET)) }

    fun setWifiTransition(transition: WifiTransition) = edit { it.copy(wifiTransition = transition) }

    fun setSsid(ssid: String) = edit { it.copy(ssid = ssid) }

    fun setEnabled(enabled: Boolean) = edit { it.copy(enabled = enabled) }

    fun addAction(action: AppAction) = edit { it.copy(actions = it.actions + action) }

    fun removeAction(index: Int) = edit { it.copy(actions = it.actions.filterIndexed { i, _ -> i != index }) }

    /** Call once location permission is granted (the screen asks for it first). */
    fun useCurrentLocation() {
        edit { it.copy(isLocating = true) }
        viewModelScope.launch {
            val location = getCurrentLocation()
            edit {
                it.copy(
                    isLocating = false,
                    place = location ?: it.place,
                    message = if (location == null) "Couldn't get your location. Is location turned on?" else null,
                )
            }
        }
    }

    fun useCurrentWifi() {
        val ssid = getCurrentWifiSsid()
        edit {
            if (ssid == null) {
                it.copy(message = "The phone isn't on Wi-Fi, or Android won't tell the app its name without location access")
            } else {
                it.copy(ssid = ssid)
            }
        }
    }

    fun messageShown() = edit { it.copy(message = null) }

    /** A permission may have changed in system settings: let existing automations pick it up. */
    fun onPermissionsChanged() {
        viewModelScope.launch { syncAppAutomations() }
    }

    fun save() {
        val state = _uiState.value
        val automation = state.toAutomation() ?: return edit { it.copy(message = state.missing) }
        edit { it.copy(isSaving = true) }
        viewModelScope.launch {
            when (val result = saveAppAutomation(automation)) {
                is DonaResult.Success -> edit { it.copy(isSaving = false, isDone = true) }
                is DonaResult.Error -> edit { it.copy(isSaving = false, message = result.failure.message ?: "Couldn't save") }
            }
        }
    }

    fun delete() {
        val id = automationId ?: return edit { it.copy(isDone = true) }
        viewModelScope.launch {
            deleteAppAutomation(id)
            edit { it.copy(isDone = true) }
        }
    }

    /** Sends the actions now, as they stand in the editor, without waiting for the trigger. */
    fun runNow() {
        val state = _uiState.value
        val automation = state.toAutomation() ?: return edit { it.copy(message = state.missing) }
        edit { it.copy(isRunning = true) }
        viewModelScope.launch {
            val result = runAppAutomation(automation)
            edit {
                it.copy(
                    isRunning = false,
                    message =
                        when (result) {
                            is DonaResult.Success -> "Done: every action was sent"
                            is DonaResult.Error -> result.failure.message ?: "Something went wrong"
                        },
                )
            }
        }
    }

    fun retryPickerOptions() {
        viewModelScope.launch { loadPickerOptions() }
    }

    private suspend fun loadPickerOptions() {
        val devices = getDevices()
        val scenes = getAmbiences()
        edit {
            it.copy(
                devices = (devices as? DonaResult.Success)?.data.orEmpty().filter(::isControllable),
                scenes = (scenes as? DonaResult.Success)?.data.orEmpty(),
                pickerError =
                    ((devices as? DonaResult.Error) ?: (scenes as? DonaResult.Error))
                        ?.let { error -> error.failure.message ?: "Couldn't load the house's devices and scenes" },
            )
        }
    }

    private fun AppAutomationEditorUiState.toAutomation(): AppAutomation? {
        val trigger = trigger ?: return null
        if (actions.isEmpty()) return null
        return AppAutomation(
            id = automationId ?: 0,
            houseName = houseName,
            name = name.trim().ifEmpty { AppAutomationText.defaultName(trigger) },
            enabled = enabled,
            trigger = trigger,
            actions = actions,
        )
    }

    /** Applies [change], then refreshes what's worked out from the rest of the state. */
    private fun edit(change: (AppAutomationEditorUiState) -> AppAutomationEditorUiState) {
        _uiState.update { state ->
            val changed = change(state)
            val place = changed.place
            changed.copy(
                nextSunEventMillis =
                    if (changed.triggerKind == TriggerKind.SUN && place != null) {
                        getNextSunEvent(changed.sunEvent, place, changed.sunOffsetMinutes)
                    } else {
                        null
                    },
            )
        }
    }

    private fun AppAutomation.toUiState(state: AppAutomationEditorUiState): AppAutomationEditorUiState {
        val base = state.copy(isNew = false, name = name, enabled = enabled, houseName = houseName, actions = actions)
        return when (val trigger = trigger) {
            is AppTrigger.Location ->
                base.copy(
                    triggerKind = TriggerKind.LOCATION,
                    place = trigger.center,
                    radiusMeters = trigger.radiusMeters,
                    locationTransition = trigger.transition,
                )
            is AppTrigger.Sun ->
                base.copy(
                    triggerKind = TriggerKind.SUN,
                    place = trigger.location,
                    sunEvent = trigger.event,
                    sunOffsetMinutes = trigger.offsetMinutes,
                )
            is AppTrigger.Wifi -> base.copy(triggerKind = TriggerKind.WIFI, ssid = trigger.ssid, wifiTransition = trigger.transition)
        }
    }

    companion object {
        const val MAX_SUN_OFFSET = 180

        /** Devices an action can drive: outputs, not sensors. */
        fun isControllable(device: Device): Boolean =
            device is Device.BinaryOutput || device is Device.Pulse || device is Device.Shutter || device is Device.Dimmer
    }
}
