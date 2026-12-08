package com.neteinstein.donaclone.feature.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neteinstein.donaclone.core.common.Clock
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.usecase.CheckFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.ConfirmFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.EndDeviceMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetCurrentSessionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetDeviceMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetDevicesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetRoomsUseCase
import com.neteinstein.donaclone.core.domain.usecase.LogoutUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveDeviceMotionsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveDeviceUpdatesUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveRoomOrderUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveRoomsExpandedByDefaultUseCase
import com.neteinstein.donaclone.core.domain.usecase.SendDeviceCommandUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetRoomOrderUseCase
import com.neteinstein.donaclone.core.domain.usecase.SetRoomsExpandedByDefaultUseCase
import com.neteinstein.donaclone.core.domain.usecase.SettleShutterMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.StartDeviceMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.StartShutterMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.StopShutterMotionUseCase
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.DeviceDisplayItem
import com.neteinstein.donaclone.core.model.DeviceMotion
import com.neteinstein.donaclone.core.model.DeviceUpdate
import com.neteinstein.donaclone.core.model.Division
import com.neteinstein.donaclone.core.model.FALLBACK_TRAVEL_MILLIS
import com.neteinstein.donaclone.core.model.MotionDirection
import com.neteinstein.donaclone.core.model.PulseKind
import com.neteinstein.donaclone.core.model.RoomsDisplayTab
import com.neteinstein.donaclone.core.model.actionDirectionOf
import com.neteinstein.donaclone.core.model.groupDevices
import com.neteinstein.donaclone.core.model.isActionlessSensor
import com.neteinstein.donaclone.core.model.isDeviceOpenOrOn
import com.neteinstein.donaclone.core.model.isOrphanedActionSensor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

/** Sentinel standing in for a null [Device.roomId] ("Unassigned") — shared by [DevicesScreen] for
 * rendering and by this file for collapse-state bookkeeping; same-package visibility means no
 * import is needed on either side. */
internal const val UNASSIGNED_ROOM_KEY = Int.MIN_VALUE

data class DevicesUiState(
    val isLoading: Boolean = true,
    val rooms: List<Division> = emptyList(),
    val devices: List<Device> = emptyList(),
    val errorMessage: String? = null,
    val houseName: String = "",
    val userName: String = "",
    val loggedOut: Boolean = false,
    /** Devices whose [Device.Pulse] was just fired — ephemeral, in-memory-only tap feedback for a
     * device kind (locks, sirens, ...) the hub never reports a persisted on/off state for. */
    val recentlyFiredDeviceIds: Set<Int> = emptySet(),
    val collapsedRoomIds: Set<Int> = emptySet(),
    /** Devices physically on the move because of a tap in this app (this tab or a device's
     * detail screen), keyed by the tile's primary device id: a blind travelling, a garage door
     * opening. The hub never reports motion itself, so this is the app's own estimate. See
     * [DeviceMotion]. */
    val motions: Map<Int, DeviceMotion> = emptyMap(),
    /** The user's drag-to-reorder room/category order, as persisted — empty until they've ever
     * dragged one. Room ids the user never placed (new to the hub, or dragged before they existed)
     * fall back to alphabetical order, appended after whatever the user did place — see
     * [roomOrder]. Shared by the Home and Sensors tabs so a room stays in the same relative
     * position on both. */
    val customRoomOrder: List<Int> = emptyList(),
) {
    /** Every room/category currently in use (room ids, plus [UNASSIGNED_ROOM_KEY]), in display
     * order: the user's own [customRoomOrder] first, then anything they haven't placed yet in
     * alphabetical-by-name order. */
    val roomOrder: List<Int>
        get() {
            val presentKeys = groupDevices(devices).map { it.primary.roomId ?: UNASSIGNED_ROOM_KEY }.toSet()
            val roomNames = rooms.associate { it.id to it.name } + (UNASSIGNED_ROOM_KEY to "Unassigned")
            val alphabetical = presentKeys.sortedBy { roomNames[it]?.lowercase() ?: "" }
            val customPresent = customRoomOrder.filter { it in presentKeys }
            return customPresent + alphabetical.filterNot { it in customPresent }
        }

    /** Home tab: every display item with a tap action of its own, grouped by room and ordered per
     * [roomOrder]. Actionless sensors live on the Sensors tab instead — see [sensorDisplayItemsByRoom]. */
    val homeDisplayItemsByRoom: Map<Int, List<DeviceDisplayItem>>
        get() = itemsByRoomInOrder { !it.isActionlessSensor }

    /** Sensors tab: read-only sensors with no action of their own (a door contact, a humidity
     * reading, ...), grouped by room and ordered per [roomOrder]. */
    val sensorDisplayItemsByRoom: Map<Int, List<DeviceDisplayItem>>
        get() = itemsByRoomInOrder { it.isActionlessSensor }

    private fun itemsByRoomInOrder(predicate: (DeviceDisplayItem) -> Boolean): Map<Int, List<DeviceDisplayItem>> {
        val grouped =
            groupDevices(devices)
                .filter(predicate)
                .groupBy { it.primary.roomId ?: UNASSIGNED_ROOM_KEY }
        return roomOrder.mapNotNull { key -> grouped[key]?.let { key to it } }.toMap()
    }

    fun allRoomsCollapsed(itemsByRoom: Map<Int, List<DeviceDisplayItem>>): Boolean {
        val keys = itemsByRoom.keys
        return keys.isNotEmpty() && keys.all { it in collapsedRoomIds }
    }
}

class DevicesViewModel(
    /** Which tab this instance backs — Home and Sensors each get their own instance (see
     * [DevicesModule]), and each persists its own "expanded by default" preference under this key
     * so collapsing every room on one tab doesn't change what the other tab shows next time it's
     * opened fresh. */
    private val tab: RoomsDisplayTab,
    private val getRooms: GetRoomsUseCase,
    private val getDevices: GetDevicesUseCase,
    private val sendCommand: SendDeviceCommandUseCase,
    observeDeviceUpdates: ObserveDeviceUpdatesUseCase,
    getCurrentSession: GetCurrentSessionUseCase,
    private val logout: LogoutUseCase,
    private val observeRoomsExpandedByDefault: ObserveRoomsExpandedByDefaultUseCase,
    private val setRoomsExpandedByDefault: SetRoomsExpandedByDefaultUseCase,
    private val observeRoomOrder: ObserveRoomOrderUseCase,
    private val setRoomOrder: SetRoomOrderUseCase,
    observeDeviceMotions: ObserveDeviceMotionsUseCase,
    private val getDeviceMotion: GetDeviceMotionUseCase,
    private val startDeviceMotion: StartDeviceMotionUseCase,
    private val endDeviceMotion: EndDeviceMotionUseCase,
    private val startShutterMotion: StartShutterMotionUseCase,
    private val stopShutterMotion: StopShutterMotionUseCase,
    private val settleShutterMotion: SettleShutterMotionUseCase,
    private val clock: Clock,
    checkFarFromHouse: CheckFarFromHouseUseCase,
    confirmFarFromHouse: ConfirmFarFromHouseUseCase,
) : ViewModel() {
    private val _uiState =
        MutableStateFlow(
            getCurrentSession()?.let { session ->
                DevicesUiState(houseName = session.houseName, userName = session.userName)
            } ?: DevicesUiState(),
        )
    val uiState: StateFlow<DevicesUiState> = _uiState.asStateFlow()

    private val farGate = FarFromHouseGate(checkFarFromHouse, confirmFarFromHouse, viewModelScope)

    /** A tap made far from the house, waiting for the user to confirm it was meant. */
    val farFromHouseTap: StateFlow<FarFromHouseTap?> = farGate.pending

    private val lastNonZeroDimmerPercentage = mutableMapOf<Int, Int>()
    private var hasSeededCollapseState = false

    /** Which way a shutter was travelling when the user stopped it mid-way, so the next tap sends
     * it back the way it came. Cleared as soon as it moves again. */
    private val stoppedMidway = mutableMapOf<Int, MotionDirection>()

    init {
        refresh()
        viewModelScope.launch {
            observeDeviceUpdates().collect { update ->
                _uiState.update { it.copy(devices = it.devices.map { device -> device.withUpdate(update) }) }
                rememberNonZeroDimmerPercentage(update)
                endMotionIfContactClosed(update)
                settleShutterMotion(update)
            }
        }
        viewModelScope.launch {
            observeDeviceMotions().collect { motions -> _uiState.update { it.copy(motions = motions) } }
        }
        viewModelScope.launch {
            val persistedOrder = observeRoomOrder().first()
            _uiState.update { it.copy(customRoomOrder = persistedOrder) }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            val roomsResult = getRooms()
            val devicesResult = getDevices()

            _uiState.update { state ->
                val failure = (roomsResult as? DonaResult.Error)?.failure ?: (devicesResult as? DonaResult.Error)?.failure
                state.copy(
                    isLoading = false,
                    rooms = (roomsResult as? DonaResult.Success)?.data ?: state.rooms,
                    devices = (devicesResult as? DonaResult.Success)?.data ?: state.devices,
                    errorMessage = failure?.message,
                )
            }
            (devicesResult as? DonaResult.Success)?.data.orEmpty().forEach { device ->
                if (device is Device.Dimmer && device.percentage > 0) {
                    lastNonZeroDimmerPercentage[device.id] = device.percentage
                }
            }

            // Logged from the Sensors tab instance only — the Home tab's own DevicesViewModel
            // would otherwise log the exact same devices a second time every refresh.
            if (tab == RoomsDisplayTab.SENSORS) {
                (devicesResult as? DonaResult.Success)?.data?.let { devices ->
                    groupDevices(devices).filter(::isOrphanedActionSensor).forEach { orphan ->
                        Timber.e(
                            "Sensor '%s' (id=%d, room=%s) is named like an action but has no matching " +
                                "device to attach to on the hub — this is expected to always pair up",
                            orphan.primary.name,
                            orphan.primary.id,
                            orphan.primary.roomId,
                        )
                    }
                }
            }

            if (!hasSeededCollapseState) {
                hasSeededCollapseState = true
                val expandedByDefault = observeRoomsExpandedByDefault(tab).first()
                _uiState.update { state ->
                    val keys = state.roomOrder.toSet()
                    state.copy(collapsedRoomIds = if (expandedByDefault) emptySet() else keys)
                }
            }
        }
    }

    /** Sends the tap held back by [farFromHouseTap]. */
    fun confirmFarFromHouseTap() = farGate.confirm()

    fun dismissFarFromHouseTap() = farGate.dismiss()

    // Every tap below goes through farGate, which asks first when the phone is far from the house.
    // A tap on something still on the move because of an earlier tap here (stopping a blind,
    // turning a garage door around) doesn't: that move was already confirmed, and stopping it
    // shouldn't wait on a question.

    fun toggleBinaryOutput(device: Device.BinaryOutput) =
        farGate.run(device.name) { execute(DeviceCommand.SetBinaryOutput(device.id, !device.isOn)) }

    /** Fires the pulse and briefly marks the tile as "just triggered" — see [DevicesUiState.recentlyFiredDeviceIds].
     * A garage door's or blind's relay instead shows it travelling, see [onMotorTap]. */
    fun firePulse(device: Device.Pulse) {
        val solo = DeviceDisplayItem.Solo(device)
        if (isMotorized(solo)) motorTap(solo) else farGate.run(device.name) { fireAndFlash(device) }
    }

    /** [onMotorTap], asking first unless it's interrupting a move. */
    private fun motorTap(item: DeviceDisplayItem) {
        if (getDeviceMotion(item.primary.id) != null) onMotorTap(item) else farGate.run(item.displayName) { onMotorTap(item) }
    }

    private fun fireAndFlash(device: Device.Pulse) {
        execute(DeviceCommand.FirePulse(device.id))
        _uiState.update { it.copy(recentlyFiredDeviceIds = it.recentlyFiredDeviceIds + device.id) }
        viewModelScope.launch {
            delay(PULSE_FEEDBACK_MILLIS)
            _uiState.update { it.copy(recentlyFiredDeviceIds = it.recentlyFiredDeviceIds - device.id) }
        }
    }

    fun openShutter(device: Device.Shutter) = farGate.run(device.name) { openShutterNow(device) }

    fun closeShutter(device: Device.Shutter) = farGate.run(device.name) { closeShutterNow(device) }

    private fun openShutterNow(device: Device.Shutter) = moveShutter(device, FULLY_OPEN, DeviceCommand.SetShutterOpen(device.id))

    private fun closeShutterNow(device: Device.Shutter) = moveShutter(device, FULLY_CLOSED, DeviceCommand.SetShutterClosed(device.id))

    /**
     * Tap rule for the Home tab's shutter tile. While it's still travelling from an earlier tap,
     * the tap stops it. Otherwise fully closed opens and fully open closes. Right after being
     * stopped mid-way it heads back the way it came, the move -> stop -> reverse cycle of a
     * physical blind remote. Anywhere else, below 50% open it opens fully and at/above 50% it
     * closes fully (the detail screen's explicit Open/Close buttons cover every other case).
     */
    fun onShutterTap(device: Device.Shutter) {
        if (getDeviceMotion(device.id) != null) {
            stopShutter(device)
            return
        }
        farGate.run(device.name) { shutterTap(device) }
    }

    private fun shutterTap(device: Device.Shutter) {
        if (getDeviceMotion(device.id) != null) {
            stopShutter(device)
            return
        }
        val open =
            when {
                device.percentage <= FULLY_CLOSED -> true
                device.percentage >= FULLY_OPEN -> false
                stoppedMidway[device.id] == MotionDirection.OPENING -> false
                stoppedMidway[device.id] == MotionDirection.CLOSING -> true
                else -> device.percentage < 50
            }
        if (open) openShutterNow(device) else closeShutterNow(device)
    }

    fun setShutterPercentage(
        device: Device.Shutter,
        percentage: Int,
    ) = farGate.run(device.name) { moveShutter(device, percentage, DeviceCommand.SetShutterPercentage(device.id, percentage)) }

    /** Sends [command] and shows [device] travelling to [target] meanwhile. The position is
     * updated to [target] up front, so the tile doesn't fall back to the old one if the hub's push
     * for the new position never arrives; a failed command restores it. */
    private fun moveShutter(
        device: Device.Shutter,
        target: Int,
        command: DeviceCommand,
    ) {
        stoppedMidway -= device.id
        startShutterMotion(device, target)
        setShutterPercentageLocally(device.id, target)
        execute(command) {
            endDeviceMotion(device.id)
            setShutterPercentageLocally(device.id, device.percentage)
        }
    }

    /** The hub has no stop action for a shutter (protocol notes §11.2: CLOSE/OPEN/PERCENTAGE
     * only), so stopping one means sending it to where it is right now, estimated from the travel
     * time. UNCONFIRMED that the hub halts on a percentage sent mid-travel, see protocol notes §4. */
    private fun stopShutter(device: Device.Shutter) {
        val stop = stopShutterMotion(device) ?: return
        stoppedMidway[device.id] = stop.direction
        setShutterPercentageLocally(device.id, stop.percentage)
        execute(DeviceCommand.SetShutterPercentage(device.id, stop.percentage))
    }

    private fun setShutterPercentageLocally(
        deviceId: Int,
        percentage: Int,
    ) {
        _uiState.update { state ->
            state.copy(devices = state.devices.map { if (it is Device.Shutter && it.id == deviceId) it.copy(percentage = percentage) else it })
        }
    }

    /**
     * Whether tapping [item] sets a motor going: a garage door, or a blind driven by pulse relays
     * rather than a native shutter (those go through [onShutterTap]). Judged by name, like the
     * tile's icon. A directional name alone isn't enough, since a door striker ("Abrir Porta X")
     * has one too but is done the instant it fires. A relay the hub types as a lock, siren, chime
     * or alarm output never counts, whatever it's called.
     */
    private fun isMotorized(item: DeviceDisplayItem): Boolean {
        if (deviceCategoryOf(item.primary) !in MOTORIZED_CATEGORIES) return false
        val (openRelay, closeRelay) = relaysOf(item)
        val relays = listOfNotNull(openRelay, closeRelay)
        return relays.isNotEmpty() && relays.all { it.kind == PulseKind.UNKNOWN }
    }

    /** [item]'s open and close relays: a grouped item's own action pulses, or a lone pulse filed
     * under whichever direction its name gives (open, when it gives none). */
    private fun relaysOf(item: DeviceDisplayItem): Pair<Device.Pulse?, Device.Pulse?> {
        val primary = item.primary
        return when {
            item is DeviceDisplayItem.Grouped -> item.openAction to item.closeAction
            primary !is Device.Pulse -> null to null
            actionDirectionOf(primary.name) == MotionDirection.CLOSING -> null to primary
            else -> primary to null
        }
    }

    /**
     * Tap rule for a garage door or pulse-driven blind ([isMotorized]). The tile shows it
     * travelling for [FALLBACK_TRAVEL_MILLIS], since these carry no travel time of their own, and
     * a tap meanwhile interrupts it:
     * - With separate open and close relays there's no stop relay, so the tap sends it back the
     *   other way.
     * - With a single relay, pressing it again mid-travel stops it, as on a single-button garage
     *   remote. The direction shown for the next press is only claimed when it's certain: closing
     *   for a close relay, opening when the door's contact says it's shut.
     */
    private fun onMotorTap(item: DeviceDisplayItem) {
        val key = item.primary.id
        val now = clock.nowMillis()
        val motion = getDeviceMotion(key)
        val (openRelay, closeRelay) = relaysOf(item)
        val contactSaysClosed = item.primary !is Device.Pulse && !isDeviceOpenOrOn(item.primary)

        if (openRelay != null && closeRelay != null) {
            val direction =
                when (motion?.direction) {
                    MotionDirection.OPENING -> MotionDirection.CLOSING
                    MotionDirection.CLOSING -> MotionDirection.OPENING
                    else -> if (contactSaysClosed) MotionDirection.OPENING else MotionDirection.CLOSING
                }
            startDeviceMotion(key, motorMotion(direction, now, tapReverses = true))
            fireRelay(if (direction == MotionDirection.OPENING) openRelay else closeRelay, key)
            return
        }

        val relay = openRelay ?: closeRelay ?: return
        if (motion != null) {
            endDeviceMotion(key)
            execute(DeviceCommand.FirePulse(relay.id))
            return
        }
        val direction =
            when {
                relay === closeRelay -> MotionDirection.CLOSING
                contactSaysClosed -> MotionDirection.OPENING
                else -> MotionDirection.UNKNOWN
            }
        startDeviceMotion(key, motorMotion(direction, now, tapReverses = false))
        fireRelay(relay, key)
    }

    private fun motorMotion(
        direction: MotionDirection,
        now: Long,
        tapReverses: Boolean,
    ) = DeviceMotion(
        direction = direction,
        startedAtMillis = now,
        durationMillis = FALLBACK_TRAVEL_MILLIS,
        durationKnown = false,
        tapReverses = tapReverses,
    )

    private fun fireRelay(
        relay: Device.Pulse,
        motionKey: Int,
    ) = execute(DeviceCommand.FirePulse(relay.id)) { endDeviceMotion(motionKey) }

    /** A garage door's contact reporting closed means a closing (or unknown-direction) door got
     * there before its travel window ran out. An opening one can't be judged that way: its contact
     * opens the moment it starts moving, not when it arrives. Only a contact counts. A lone
     * relay's own status push (on as it fires, off after) says nothing about where the door is. */
    private fun endMotionIfContactClosed(update: DeviceUpdate) {
        val motion = getDeviceMotion(update.deviceId) ?: return
        if (motion.direction == MotionDirection.OPENING) return
        val contact = _uiState.value.devices.firstOrNull { it.id == update.deviceId } as? Device.BinaryInput ?: return
        if (!contact.isActive) endDeviceMotion(update.deviceId)
    }

    fun setDimmerPercentage(
        device: Device.Dimmer,
        percentage: Int,
    ) = farGate.run(device.name) { execute(DeviceCommand.SetDimmerPercentage(device.id, percentage)) }

    /** Tap rule for the Home tab's dimmer tile: toggles between off and its last-known-on level. */
    fun onDimmerTap(device: Device.Dimmer) {
        val target = if (device.percentage > 0) 0 else lastNonZeroDimmerPercentage[device.id] ?: 100
        setDimmerPercentage(device, target)
    }

    /** Tap rule for a merged Home tab tile that has its own open/close action devices instead of
     * (or in addition to) a native shutter — a native [Device.Shutter] primary is always
     * authoritative and keeps using [onShutterTap] instead. */
    fun onGroupedTap(item: DeviceDisplayItem.Grouped) {
        val primary = item.primary
        // Local vals, not the item's properties directly — Kotlin can't smart-cast a nullable
        // property to non-null across module boundaries (DeviceDisplayItem lives in core:model).
        val openAction = item.openAction
        val closeAction = item.closeAction
        when {
            primary is Device.Shutter -> onShutterTap(primary)
            isMotorized(item) -> motorTap(item)
            openAction != null && closeAction != null ->
                farGate.run(item.displayName) {
                    if (isDeviceOpenOrOn(primary)) fireAndFlash(closeAction) else fireAndFlash(openAction)
                }
            openAction != null -> farGate.run(item.displayName) { fireAndFlash(openAction) }
            closeAction != null -> farGate.run(item.displayName) { fireAndFlash(closeAction) }
            // No actions at all (e.g. on/off + hidden numeric reading) — caller falls back to the
            // primary device's own default tap behavior.
        }
    }

    fun toggleRoomCollapsed(roomKey: Int) {
        _uiState.update { state ->
            state.copy(
                collapsedRoomIds =
                    if (roomKey in state.collapsedRoomIds) {
                        state.collapsedRoomIds - roomKey
                    } else {
                        state.collapsedRoomIds + roomKey
                    },
            )
        }
    }

    /** Collapses every room shown on this tab if any is currently expanded, otherwise expands
     * every room — a simple binary "expand all / collapse all" toggle for [itemsByRoom] (the
     * calling screen's own [DevicesUiState.homeDisplayItemsByRoom] or
     * [DevicesUiState.sensorDisplayItemsByRoom]). The resulting all-open/all-closed state is
     * persisted as [tab]'s own default for the next time that tab is opened fresh — the other tab
     * keeps its own separately. */
    fun toggleAllRooms(itemsByRoom: Map<Int, List<DeviceDisplayItem>>) {
        val target =
            if (_uiState.value.allRoomsCollapsed(itemsByRoom)) {
                emptySet()
            } else {
                itemsByRoom.keys
            }
        _uiState.update { it.copy(collapsedRoomIds = target) }
        viewModelScope.launch { setRoomsExpandedByDefault(tab, target.isEmpty()) }
    }

    /** Drag-to-reorder for a room/category section header: moves [roomKey] to sit immediately
     * next to [targetRoomKey] in the shared room order, then persists it. Both keys must already
     * be present in [DevicesUiState.roomOrder] (room ids, or [UNASSIGNED_ROOM_KEY]); a stale or
     * unknown key is a no-op. */
    fun onMoveRoom(
        roomKey: Int,
        targetRoomKey: Int,
    ) {
        if (roomKey == targetRoomKey) return
        val currentOrder = _uiState.value.roomOrder
        val fromIndex = currentOrder.indexOf(roomKey)
        val targetIndex = currentOrder.indexOf(targetRoomKey)
        if (fromIndex == -1 || targetIndex == -1) return

        val reordered = currentOrder.toMutableList()
        reordered.removeAt(fromIndex)
        val insertAt = reordered.indexOf(targetRoomKey) + if (fromIndex < targetIndex) 1 else 0
        reordered.add(insertAt, roomKey)

        _uiState.update { it.copy(customRoomOrder = reordered) }
        viewModelScope.launch { setRoomOrder(reordered) }
    }

    fun logout() {
        viewModelScope.launch {
            logout.invoke()
            _uiState.update { it.copy(loggedOut = true) }
        }
    }

    /** Sends [command]; on failure surfaces the error and runs [onError] to undo whatever the
     * caller showed in anticipation of it. */
    private fun execute(
        command: DeviceCommand,
        onError: () -> Unit = {},
    ) {
        viewModelScope.launch {
            when (val result = sendCommand(command)) {
                is DonaResult.Error -> {
                    _uiState.update { it.copy(errorMessage = result.failure.message) }
                    onError()
                }
                is DonaResult.Success -> Unit
            }
        }
    }

    private fun rememberNonZeroDimmerPercentage(update: DeviceUpdate) {
        if (update is DeviceUpdate.Percentage && update.percentage > 0) {
            val device = _uiState.value.devices.firstOrNull { it.id == update.deviceId }
            if (device is Device.Dimmer) {
                lastNonZeroDimmerPercentage[update.deviceId] = update.percentage
            }
        }
    }

    private companion object {
        const val PULSE_FEEDBACK_MILLIS = 1200L
        const val FULLY_CLOSED = 0
        const val FULLY_OPEN = 100

        /** What a pulse relay can drive that keeps moving after the pulse ends. Gates (`portão`)
         * are left out on purpose: a pedestrian gate's relay is often just an electric lock. */
        val MOTORIZED_CATEGORIES = setOf(DeviceCategory.GARAGE_DOOR, DeviceCategory.SHUTTER)
    }
}
