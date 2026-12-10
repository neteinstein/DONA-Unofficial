package com.neteinstein.donaclone.feature.ambiences.appautomation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.appautomation.AppConditions
import com.neteinstein.donaclone.core.domain.usecase.DeleteAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAmbiencesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentLocationUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentSessionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentWeatherUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentWifiSsidUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetDevicesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetNextTriggerTimeUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetRoomsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveAutomationIconsUseCase
import com.neteinstein.donaclone.core.domain.usecase.RunAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.SaveAppAutomationUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetAutomationIconUseCase
import com.neteinstein.donaclone.core.domain.usecase.SyncAppAutomationsUseCase
import com.neteinstein.donaclone.core.model.Ambience
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AppCondition
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.AutomationIcon
import com.neteinstein.donaclone.core.model.AutomationRef
import com.neteinstein.donaclone.core.model.CurrentWeather
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.MAX_GEOFENCE_RADIUS_METERS
import com.neteinstein.donaclone.core.model.MIN_GEOFENCE_RADIUS_METERS
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.TimeOfDay
import com.neteinstein.donaclone.core.model.WifiTransition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek

enum class TriggerKind { LOCATION, SUN, WIFI, TIME }

data class AppAutomationEditorUiState(
    val isLoading: Boolean = true,
    val isNew: Boolean = true,
    val name: String = "",
    /** The icon the user picked for the Automations list; null shows the trigger's own icon. */
    val icon: AutomationIcon? = null,
    val enabled: Boolean = true,
    val houseName: String = "",
    val triggerKind: TriggerKind = TriggerKind.LOCATION,
    val locationTransition: LocationTransition = LocationTransition.ARRIVE,
    val radiusMeters: Int = DEFAULT_RADIUS_METERS,
    /** The house: the middle of the circle for a location trigger or condition, and where
     * sunrise/sunset are worked out. One place for the whole automation, shared by them all. */
    val place: GeoPoint? = null,
    val sunEvent: SunEvent = SunEvent.SUNSET,
    val sunOffsetMinutes: Int = 0,
    val wifiTransition: WifiTransition = WifiTransition.CONNECT,
    val ssid: String = "",
    val triggerTime: TimeOfDay = DEFAULT_TRIGGER_TIME,
    /** Empty means every day. */
    val triggerDays: Set<DayOfWeek> = emptySet(),
    /** When a sun or clock-time trigger next goes off. */
    val nextTriggerMillis: Long? = null,
    /** All must hold when the trigger fires. */
    val conditions: List<AppCondition> = emptyList(),
    val actions: List<AppAction> = emptyList(),
    /** Ask on the phone before sending the actions, rather than sending them straight away. */
    val askFirst: Boolean = false,
    /** What an action can be: the hub's controllable devices and its scenes. */
    val devices: List<Device> = emptyList(),
    val scenes: List<Ambience> = emptyList(),
    /** What a condition can check: every device with a state, sensors included. */
    val conditionDevices: List<Device> = emptyList(),
    /** The house's rooms by id, to list devices under the room they're in. */
    val roomNames: Map<Int, String> = emptyMap(),
    val pickerError: String? = null,
    /** The weather at [place] just now, to set a weather condition's threshold against. */
    val weather: CurrentWeather? = null,
    val isLoadingWeather: Boolean = false,
    val weatherError: String? = null,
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
                TriggerKind.TIME -> AppTrigger.Time(triggerTime, triggerDays)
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
        val DEFAULT_TRIGGER_TIME = TimeOfDay(8, 0)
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
    private val getRooms: GetRoomsUseCase,
    private val getAmbiences: GetAmbiencesUseCase,
    private val getCurrentSession: GetCurrentSessionUseCase,
    private val getCurrentLocation: GetCurrentLocationUseCase,
    private val getCurrentWifiSsid: GetCurrentWifiSsidUseCase,
    private val getCurrentWeather: GetCurrentWeatherUseCase,
    private val getNextTriggerTime: GetNextTriggerTimeUseCase,
    private val observeAutomationIcons: ObserveAutomationIconsUseCase,
    private val setAutomationIcon: SetAutomationIconUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AppAutomationEditorUiState())
    val uiState: StateFlow<AppAutomationEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val existing = automationId?.let { getAppAutomation(it) }
            if (existing != null) {
                val icon = observeAutomationIcons().first()[AutomationRef.OnPhone(existing.id)]
                edit { existing.toUiState(it).copy(icon = icon) }
            } else {
                edit { it.copy(houseName = getCurrentSession()?.houseName.orEmpty()) }
            }
            edit { it.copy(isLoading = false) }
            loadPickerOptions()
        }
    }

    fun setName(name: String) = edit { it.copy(name = name) }

    fun setIcon(icon: AutomationIcon?) = edit { it.copy(icon = icon) }

    fun setTriggerKind(kind: TriggerKind) = edit { it.copy(triggerKind = kind) }

    fun setLocationTransition(transition: LocationTransition) = edit { it.copy(locationTransition = transition) }

    fun setRadius(meters: Int) =
        edit { it.copy(radiusMeters = meters.coerceIn(MIN_GEOFENCE_RADIUS_METERS, MAX_GEOFENCE_RADIUS_METERS)) }

    fun setSunEvent(event: SunEvent) = edit { it.copy(sunEvent = event) }

    fun setSunOffset(minutes: Int) = edit { it.copy(sunOffsetMinutes = minutes.coerceIn(-MAX_SUN_OFFSET, MAX_SUN_OFFSET)) }

    fun setWifiTransition(transition: WifiTransition) = edit { it.copy(wifiTransition = transition) }

    fun setSsid(ssid: String) = edit { it.copy(ssid = ssid) }

    fun setTriggerTime(time: TimeOfDay) = edit { it.copy(triggerTime = time) }

    fun toggleTriggerDay(day: DayOfWeek) = edit { it.copy(triggerDays = toggleDay(it.triggerDays, day)) }

    fun addCondition(condition: AppCondition) = edit { it.copy(conditions = it.conditions + condition) }

    fun updateCondition(
        index: Int,
        condition: AppCondition,
    ) = edit { state -> state.copy(conditions = state.conditions.mapIndexed { i, old -> if (i == index) condition else old }) }

    fun removeCondition(index: Int) = edit { it.copy(conditions = it.conditions.filterIndexed { i, _ -> i != index }) }

    fun setEnabled(enabled: Boolean) = edit { it.copy(enabled = enabled) }

    fun setAskFirst(askFirst: Boolean) = edit { it.copy(askFirst = askFirst) }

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
                    // The automation has one place: conditions about it move along with it.
                    conditions = if (location == null) it.conditions else it.conditions.map { condition -> condition.at(location) },
                    message = if (location == null) "Couldn't get your location. Is location turned on?" else null,
                )
            }
            // What was shown was the weather somewhere else.
            if (location != null && _uiState.value.weather != null) loadWeather()
        }
    }

    /** Looks up the weather at the automation's place, for the weather condition's form. */
    fun loadWeather() {
        val place = _uiState.value.place ?: return
        if (_uiState.value.isLoadingWeather) return
        edit { it.copy(isLoadingWeather = true, weatherError = null) }
        viewModelScope.launch {
            val result = getCurrentWeather(place)
            edit {
                when (result) {
                    is DonaResult.Success -> it.copy(isLoadingWeather = false, weather = result.data)
                    is DonaResult.Error ->
                        it.copy(isLoadingWeather = false, weatherError = result.failure.message ?: "Couldn't get the weather")
                }
            }
        }
    }

    fun useCurrentWifi() {
        currentWifiSsid()?.let { ssid -> edit { it.copy(ssid = ssid) } }
    }

    /** The Wi-Fi the phone is on, or null (saying why) when it can't tell. */
    fun currentWifiSsid(): String? {
        val ssid = getCurrentWifiSsid()
        if (ssid == null) {
            edit { it.copy(message = "The phone isn't on Wi-Fi, or Android won't tell the app its name without location access") }
        }
        return ssid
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
                is DonaResult.Success -> {
                    setAutomationIcon(AutomationRef.OnPhone(result.data), state.icon)
                    edit { it.copy(isSaving = false, isDone = true) }
                }
                is DonaResult.Error -> edit { it.copy(isSaving = false, message = result.failure.message ?: "Couldn't save") }
            }
        }
    }

    fun delete() {
        val id = automationId ?: return edit { it.copy(isDone = true) }
        viewModelScope.launch {
            deleteAppAutomation(id)
            setAutomationIcon(AutomationRef.OnPhone(id), null)
            edit { it.copy(isDone = true) }
        }
    }

    /** Sends the actions now, as they stand in the editor, without waiting for the trigger,
     * without checking the conditions and without asking first. */
    fun runNow() {
        val state = _uiState.value
        val automation = state.toAutomation() ?: return edit { it.copy(message = state.missing) }
        edit { it.copy(isRunning = true) }
        viewModelScope.launch {
            val result = runAppAutomation(automation, requestedByUser = true)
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
        // Only for grouping the device lists: without them, the devices are simply not grouped.
        val rooms = (getRooms() as? DonaResult.Success)?.data.orEmpty()
        edit {
            val allDevices = (devices as? DonaResult.Success)?.data.orEmpty()
            it.copy(
                devices = allDevices.filter(::isControllable),
                conditionDevices = allDevices.filter { device -> AppConditions.kindOf(device) != null },
                roomNames = rooms.associate { room -> room.id to room.name },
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
            conditions = conditions,
            actions = actions,
            askFirst = askFirst,
        )
    }

    /** Applies [change], then refreshes what's worked out from the rest of the state. */
    private fun edit(change: (AppAutomationEditorUiState) -> AppAutomationEditorUiState) {
        _uiState.update { state ->
            val changed = change(state)
            val trigger = changed.trigger
            changed.copy(
                nextTriggerMillis =
                    if (trigger is AppTrigger.Sun || trigger is AppTrigger.Time) getNextTriggerTime(trigger) else null,
            )
        }
    }

    private fun AppAutomation.toUiState(state: AppAutomationEditorUiState): AppAutomationEditorUiState {
        val base =
            state.copy(
                isNew = false,
                name = name,
                enabled = enabled,
                houseName = houseName,
                conditions = conditions,
                actions = actions,
                askFirst = askFirst,
                place = conditions.firstNotNullOfOrNull { it.place },
            )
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
            is AppTrigger.Time -> base.copy(triggerKind = TriggerKind.TIME, triggerTime = trigger.time, triggerDays = trigger.days)
        }
    }

    companion object {
        const val MAX_SUN_OFFSET = 180

        /** Turns [day] on or off in [days] (where empty means every day). The last day left
         * can't be turned off; all seven turned on is stored as "every day". */
        fun toggleDay(
            days: Set<DayOfWeek>,
            day: DayOfWeek,
        ): Set<DayOfWeek> {
            val current = days.ifEmpty { DayOfWeek.entries.toSet() }
            val toggled = if (day in current) current - day else current + day
            return when (toggled.size) {
                0 -> days
                DayOfWeek.entries.size -> emptySet()
                else -> toggled
            }
        }

        /** Devices an action can drive: outputs, not sensors. */
        fun isControllable(device: Device): Boolean =
            device is Device.BinaryOutput || device is Device.Pulse || device is Device.Shutter || device is Device.Dimmer
    }
}

/** The place a condition is about, if it's about one. */
internal val AppCondition.place: GeoPoint?
    get() =
        when (this) {
            is AppCondition.Sun -> location
            is AppCondition.Location -> center
            is AppCondition.Weather -> location
            else -> null
        }

/** This condition about [place] instead, if it's about a place at all. */
internal fun AppCondition.at(place: GeoPoint): AppCondition =
    when (this) {
        is AppCondition.Sun -> copy(location = place)
        is AppCondition.Location -> copy(center = place)
        is AppCondition.Weather -> copy(location = place)
        else -> this
    }
