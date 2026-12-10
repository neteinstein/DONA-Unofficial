package com.neteinstein.donaclone.feature.ambiences.appautomation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeviceUnknown
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VerticalAlignCenter
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.neteinstein.donaclone.core.model.Ambience
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceCommand
import kotlin.math.roundToInt

/**
 * Picks what to do: a scene to run, or one or more devices of a kind and the one thing to do with
 * them all (close every bedroom's blind), which comes back as an action per device.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddAppActionDialog(
    devices: List<Device>,
    scenes: List<Ambience>,
    roomNames: Map<Int, String>,
    onAdd: (List<AppAction>) -> Unit,
    onDismiss: () -> Unit,
) {
    var showScenes by remember { mutableStateOf(devices.isEmpty()) }
    var selected by remember { mutableStateOf(emptyList<Device>()) }
    var choosingCommand by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), tonalElevation = 6.dp) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val first = selected.firstOrNull()
                if (choosingCommand && first != null) {
                    Text(
                        text = selected.singleOrNull()?.name ?: "${selected.size} devices",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    if (selected.size > 1) {
                        Text(
                            selected.joinToString { it.name },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DeviceCommandPicker(
                        device = first,
                        onPick = { command -> onAdd(selected.map { AppAction.ControlDevice(it.name, command.forDevice(it.id)) }) },
                    )
                    TextButton(onClick = { choosingCommand = false }) { Text("Back") }
                    return@Column
                }
                Text(text = "Add an action", style = MaterialTheme.typography.headlineSmall)

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !showScenes,
                        onClick = { showScenes = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    ) { Text("Devices") }
                    SegmentedButton(
                        selected = showScenes,
                        onClick = { showScenes = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    ) { Text("Scenes") }
                }

                Column(
                    modifier =
                        Modifier
                            .heightIn(max = 400.dp)
                            .verticalScroll(rememberScrollState()),
                ) {
                    if (showScenes) {
                        if (scenes.isEmpty()) Text("This house has no scenes.")
                        scenes.forEach { scene ->
                            PickerRow(
                                title = scene.name,
                                icon = Icons.Filled.PlayCircle,
                                onClick = { onAdd(listOf(AppAction.RunScene(scene.id, scene.name))) },
                            )
                        }
                    } else if (devices.isEmpty()) {
                        Text("This house has no devices the app can control.")
                    } else {
                        Text(
                            "Tick one, or several of the same kind to do the same with them all.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        DeviceCheckList(
                            devices = devices,
                            roomNames = roomNames,
                            isChecked = { it in selected },
                            isEnabled = { first == null || it::class == first::class },
                            icon = ::iconForDevice,
                            onToggle = { device -> selected = if (device in selected) selected - device else selected + device },
                        )
                    }
                }
                if (showScenes) {
                    TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Cancel") }
                } else {
                    // A pulse only does one thing, so there's nothing more to ask.
                    val pulses = first is Device.Pulse
                    DialogButtons(
                        backLabel = "Cancel",
                        onBack = onDismiss,
                        confirmLabel = if (pulses) "Add" else "Next",
                        confirmEnabled = first != null,
                        onConfirm = {
                            if (pulses) {
                                onAdd(selected.map { AppAction.ControlDevice(it.name, DeviceCommand.FirePulse(it.id)) })
                            } else {
                                choosingCommand = true
                            }
                        },
                    )
                }
            }
        }
    }
}

/** The same command, for the device with [id] instead. */
internal fun DeviceCommand.forDevice(id: Int): DeviceCommand =
    when (this) {
        is DeviceCommand.SetBinaryOutput -> copy(deviceId = id)
        is DeviceCommand.FirePulse -> copy(deviceId = id)
        is DeviceCommand.SetShutterOpen -> copy(deviceId = id)
        is DeviceCommand.SetShutterClosed -> copy(deviceId = id)
        is DeviceCommand.SetShutterPercentage -> copy(deviceId = id)
        is DeviceCommand.SetDimmerPercentage -> copy(deviceId = id)
    }

@Composable
internal fun PickerRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    supporting: String? = null,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = supporting?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun DeviceCommandPicker(
    device: Device,
    onPick: (DeviceCommand) -> Unit,
) {
    var percentage by remember { mutableFloatStateOf(50f) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (device) {
            is Device.BinaryOutput ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onPick(DeviceCommand.SetBinaryOutput(device.id, turnOn = true)) }) { Text("Turn on") }
                    OutlinedButton(onClick = { onPick(DeviceCommand.SetBinaryOutput(device.id, turnOn = false)) }) { Text("Turn off") }
                }
            is Device.Shutter -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onPick(DeviceCommand.SetShutterOpen(device.id)) }) { Text("Open") }
                    OutlinedButton(onClick = { onPick(DeviceCommand.SetShutterClosed(device.id)) }) { Text("Close") }
                }
                Text("Or set a position: ${percentage.roundToInt()}% open", style = MaterialTheme.typography.bodyMedium)
                Slider(value = percentage, onValueChange = { percentage = it }, valueRange = 0f..100f, steps = 19)
                OutlinedButton(onClick = { onPick(DeviceCommand.SetShutterPercentage(device.id, percentage.roundToInt())) }) {
                    Text("Set to ${percentage.roundToInt()}%")
                }
            }
            is Device.Dimmer -> {
                Text("Level: ${percentage.roundToInt()}%", style = MaterialTheme.typography.bodyMedium)
                Slider(value = percentage, onValueChange = { percentage = it }, valueRange = 0f..100f, steps = 19)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onPick(DeviceCommand.SetDimmerPercentage(device.id, percentage.roundToInt())) }) {
                        Text("Set to ${percentage.roundToInt()}%")
                    }
                    OutlinedButton(onClick = { onPick(DeviceCommand.SetDimmerPercentage(device.id, 0)) }) { Text("Turn off") }
                }
            }
            is Device.Pulse -> Button(onClick = { onPick(DeviceCommand.FirePulse(device.id)) }) { Text("Trigger") }
            else -> Text("The app can't control this device.")
        }
    }
}

internal fun iconForDevice(device: Device?): ImageVector =
    when (device) {
        is Device.BinaryOutput, is Device.Dimmer -> Icons.Filled.Lightbulb
        is Device.Shutter -> Icons.Filled.VerticalAlignCenter
        is Device.Pulse -> Icons.Filled.TouchApp
        else -> Icons.Filled.DeviceUnknown
    }

internal fun iconForAction(
    action: AppAction,
    devices: List<Device>,
): ImageVector =
    when (action) {
        is AppAction.RunScene -> Icons.Filled.PlayCircle
        is AppAction.ControlDevice -> {
            // The command says what kind of device it is even when the device list hasn't loaded.
            when (val command = action.command) {
                is DeviceCommand.SetBinaryOutput ->
                    devices.firstOrNull { it.id == command.deviceId }?.let(::iconForDevice) ?: Icons.Filled.Lightbulb
                is DeviceCommand.FirePulse -> Icons.Filled.TouchApp
                is DeviceCommand.SetShutterOpen,
                is DeviceCommand.SetShutterClosed,
                is DeviceCommand.SetShutterPercentage,
                -> Icons.Filled.VerticalAlignCenter
                is DeviceCommand.SetDimmerPercentage -> Icons.Filled.Lightbulb
            }
        }
    }
