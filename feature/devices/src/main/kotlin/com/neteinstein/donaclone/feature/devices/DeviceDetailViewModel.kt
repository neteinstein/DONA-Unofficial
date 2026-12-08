package com.neteinstein.donaclone.feature.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neteinstein.donaclone.core.common.DonaResult
import com.neteinstein.donaclone.core.domain.usecase.CheckFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.ConfirmFarFromHouseUseCase
import com.neteinstein.donaclone.core.domain.usecase.EndDeviceMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetDevicesUseCase
import com.neteinstein.donaclone.core.domain.usecase.GetRoomsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveActionConfirmationEnabledUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveDeviceMotionsUseCase
import com.neteinstein.donaclone.core.domain.usecase.ObserveDeviceUpdatesUseCase
import com.neteinstein.donaclone.core.domain.usecase.SendDeviceCommandUseCase
import com.neteinstein.donaclone.core.domain.usecase.SettleShutterMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.StartShutterMotionUseCase
import com.neteinstein.donaclone.core.domain.usecase.StopShutterMotionUseCase
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceCommand
import com.neteinstein.donaclone.core.model.DeviceDisplayItem
import com.neteinstein.donaclone.core.model.DeviceMotion
import com.neteinstein.donaclone.core.model.groupDevices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DeviceDetailUiState(
    val isLoading: Boolean = true,
    val device: Device? = null,
    val displayName: String? = null,
    val secondaryDevices: List<Device> = emptyList(),
    val openAction: Device.Pulse? = null,
    val closeAction: Device.Pulse? = null,
    val roomName: String? = null,
    val errorMessage: String? = null,
    val actionConfirmationEnabled: Boolean = true,
    /** The device on the move because of a tap in this app, here or on the Home tab. */
    val motion: DeviceMotion? = null,
)

class DeviceDetailViewModel(
    private val deviceId: Int,
    private val getDevices: GetDevicesUseCase,
    private val getRooms: GetRoomsUseCase,
    observeDeviceUpdates: ObserveDeviceUpdatesUseCase,
    private val sendCommand: SendDeviceCommandUseCase,
    observeActionConfirmationEnabled: ObserveActionConfirmationEnabledUseCase,
    observeDeviceMotions: ObserveDeviceMotionsUseCase,
    private val startShutterMotion: StartShutterMotionUseCase,
    private val stopShutterMotion: StopShutterMotionUseCase,
    private val endDeviceMotion: EndDeviceMotionUseCase,
    private val settleShutterMotion: SettleShutterMotionUseCase,
    checkFarFromHouse: CheckFarFromHouseUseCase,
    confirmFarFromHouse: ConfirmFarFromHouseUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(DeviceDetailUiState())
    val uiState: StateFlow<DeviceDetailUiState> = _uiState.asStateFlow()

    private val farGate = FarFromHouseGate(checkFarFromHouse, confirmFarFromHouse, viewModelScope)

    /** A tap made far from the house, waiting for the user to confirm it was meant. */
    val farFromHouseTap: StateFlow<FarFromHouseTap?> = farGate.pending

    init {
        refresh()
        viewModelScope.launch {
            observeDeviceUpdates().collect { update ->
                if (update.deviceId == deviceId) {
                    _uiState.update { state -> state.copy(device = state.device?.withUpdate(update)) }
                    settleShutterMotion(update)
                }
            }
        }
        viewModelScope.launch {
            observeDeviceMotions()
                .map { it[deviceId] }
                .distinctUntilChanged()
                .collect { motion -> _uiState.update { it.copy(motion = motion) } }
        }
        viewModelScope.launch {
            observeActionConfirmationEnabled().collect { enabled ->
                _uiState.update { it.copy(actionConfirmationEnabled = enabled) }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val roomsResult = getRooms()
            val rooms = (roomsResult as? DonaResult.Success)?.data.orEmpty()

            when (val result = getDevices()) {
                is DonaResult.Success -> {
                    val displayItem = groupDevices(result.data).firstOrNull { it.primary.id == deviceId }
                    val device = displayItem?.primary
                    val grouped = displayItem as? DeviceDisplayItem.Grouped
                    val roomName = rooms.firstOrNull { it.id == device?.roomId }?.name
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            device = device,
                            displayName = grouped?.displayName,
                            secondaryDevices = grouped?.secondaries.orEmpty(),
                            openAction = grouped?.openAction,
                            closeAction = grouped?.closeAction,
                            roomName = roomName,
                            errorMessage = if (device == null) "Device not found" else null,
                        )
                    }
                }
                is DonaResult.Error -> _uiState.update { it.copy(isLoading = false, errorMessage = result.failure.message) }
            }
        }
    }

    /** Sends the tap held back by [farFromHouseTap]. */
    fun confirmFarFromHouseTap() = farGate.confirm()

    fun dismissFarFromHouseTap() = farGate.dismiss()

    // Every control below goes through farGate, which asks first when the phone is far from the
    // house, except stopping a blind: that only halts a move that was already confirmed.

    fun toggleBinaryOutput(device: Device.BinaryOutput) =
        farGate.run(device.name) { execute(DeviceCommand.SetBinaryOutput(device.id, !device.isOn)) }

    fun firePulse(device: Device.Pulse) = farGate.run(device.name) { execute(DeviceCommand.FirePulse(device.id)) }

    fun openShutter(device: Device.Shutter) =
        farGate.run(device.name) { moveShutter(device, FULLY_OPEN, DeviceCommand.SetShutterOpen(device.id)) }

    fun closeShutter(device: Device.Shutter) =
        farGate.run(device.name) { moveShutter(device, FULLY_CLOSED, DeviceCommand.SetShutterClosed(device.id)) }

    fun setShutterPercentage(
        device: Device.Shutter,
        percentage: Int,
    ) = farGate.run(device.name) { moveShutter(device, percentage, DeviceCommand.SetShutterPercentage(device.id, percentage)) }

    /** Stops a travelling shutter by sending it to where it has most likely got to, the same way
     * a tap on its Home tile does (see `DevicesViewModel.onShutterTap`). */
    fun stopShutter(device: Device.Shutter) {
        val stop = stopShutterMotion(device) ?: return
        setShutterPercentageLocally(stop.percentage)
        execute(DeviceCommand.SetShutterPercentage(device.id, stop.percentage))
    }

    /** Sends [command] and shows [device] travelling to [target] meanwhile, exactly like the Home
     * tab: the position is set to [target] up front and restored if the command fails. */
    private fun moveShutter(
        device: Device.Shutter,
        target: Int,
        command: DeviceCommand,
    ) {
        startShutterMotion(device, target)
        setShutterPercentageLocally(target)
        execute(command) {
            endDeviceMotion(device.id)
            setShutterPercentageLocally(device.percentage)
        }
    }

    private fun setShutterPercentageLocally(percentage: Int) {
        _uiState.update { state ->
            val shutter = state.device as? Device.Shutter ?: return@update state
            state.copy(device = shutter.copy(percentage = percentage))
        }
    }

    fun setDimmerPercentage(
        device: Device.Dimmer,
        percentage: Int,
    ) = farGate.run(device.name) { execute(DeviceCommand.SetDimmerPercentage(device.id, percentage)) }

    private fun execute(
        command: DeviceCommand,
        onError: () -> Unit = {},
    ) {
        viewModelScope.launch {
            when (val result = sendCommand(command)) {
                is DonaResult.Error -> {
                    onError()
                    _uiState.update { it.copy(errorMessage = result.failure.message) }
                }
                is DonaResult.Success -> Unit
            }
        }
    }
}

private const val FULLY_OPEN = 100
private const val FULLY_CLOSED = 0
