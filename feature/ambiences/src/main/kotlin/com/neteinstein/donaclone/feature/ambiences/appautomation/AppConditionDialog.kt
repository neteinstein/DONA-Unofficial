package com.neteinstein.donaclone.feature.ambiences.appautomation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.VerticalAlignCenter
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.neteinstein.donaclone.core.domain.appautomation.AppConditions
import com.neteinstein.donaclone.core.model.AppCondition
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceStateCheck
import com.neteinstein.donaclone.core.model.DeviceStateKind
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.PlacePresence
import com.neteinstein.donaclone.core.model.SunPeriod
import com.neteinstein.donaclone.core.model.TimeOfDay
import com.neteinstein.donaclone.core.model.shutterStateLabel
import kotlin.math.roundToInt

/** What a condition form needs from the editor around it. */
internal class ConditionDialogContext(
    /** The automation's one place (the house), shared with its trigger. */
    val place: GeoPoint?,
    val isLocating: Boolean,
    /** Devices with a state a condition can check. */
    val devices: List<Device>,
    val onUseCurrentLocation: () -> Unit,
    /** Looks up the phone's Wi-Fi and hands its name to the callback, if it can tell. */
    val onUseCurrentWifi: ((String) -> Unit) -> Unit,
)

internal enum class ConditionKind(
    val title: String,
    val icon: ImageVector,
) {
    TIME("Time of day", Icons.Filled.Schedule),
    SUN("Dark or daylight", Icons.Filled.WbTwilight),
    LOCATION("Where I am", Icons.Filled.LocationOn),
    WIFI("Wi-Fi network", Icons.Filled.Wifi),
    DEVICE("A device's state", Icons.Filled.Lightbulb),
}

internal fun AppCondition.kind(): ConditionKind =
    when (this) {
        is AppCondition.TimeWindow -> ConditionKind.TIME
        is AppCondition.Sun -> ConditionKind.SUN
        is AppCondition.Location -> ConditionKind.LOCATION
        is AppCondition.Wifi -> ConditionKind.WIFI
        is AppCondition.DeviceState -> ConditionKind.DEVICE
    }

internal fun iconForCondition(condition: AppCondition): ImageVector =
    if (condition is AppCondition.DeviceState) iconForStateKind(condition.kind) else condition.kind().icon

private fun iconForStateKind(kind: DeviceStateKind): ImageVector =
    when (kind) {
        DeviceStateKind.SWITCH, DeviceStateKind.DIMMER -> Icons.Filled.Lightbulb
        DeviceStateKind.SHUTTER -> Icons.Filled.VerticalAlignCenter
        DeviceStateKind.SENSOR -> Icons.Filled.Sensors
        DeviceStateKind.MEASUREMENT -> Icons.Filled.Thermostat
    }

/**
 * Adds a condition (first asking which kind), or changes [initial]. Each kind has its own form;
 * nothing reaches the editor until the form's Add/Save.
 */
@Composable
internal fun AppConditionDialog(
    initial: AppCondition?,
    context: ConditionDialogContext,
    onSave: (AppCondition) -> Unit,
    onDismiss: () -> Unit,
) {
    var kind by remember { mutableStateOf(initial?.kind()) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), tonalElevation = 6.dp) {
            Column(
                modifier =
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val chosen = kind
                Text(chosen?.title ?: "Only run if…", style = MaterialTheme.typography.headlineSmall)
                if (chosen == null) {
                    Column {
                        ConditionKind.entries.forEach { option ->
                            PickerRow(title = option.title, icon = option.icon, onClick = { kind = option })
                        }
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Cancel") }
                    return@Column
                }
                val buttons =
                    FormButtons(
                        backLabel = if (initial == null) "Back" else "Cancel",
                        onBack = if (initial == null) ({ kind = null }) else onDismiss,
                        confirmLabel = if (initial == null) "Add" else "Save",
                        onConfirm = onSave,
                    )
                when (chosen) {
                    ConditionKind.TIME -> TimeWindowForm(initial as? AppCondition.TimeWindow, buttons)
                    ConditionKind.SUN -> SunForm(initial as? AppCondition.Sun, context, buttons)
                    ConditionKind.LOCATION -> LocationForm(initial as? AppCondition.Location, context, buttons)
                    ConditionKind.WIFI -> WifiForm(initial as? AppCondition.Wifi, context, buttons)
                    ConditionKind.DEVICE -> DeviceForm(initial as? AppCondition.DeviceState, context.devices, buttons)
                }
            }
        }
    }
}

private class FormButtons(
    val backLabel: String,
    val onBack: () -> Unit,
    val confirmLabel: String,
    val onConfirm: (AppCondition) -> Unit,
)

/** The form's bottom row; confirming hands over [condition], so it's off while that's null. */
@Composable
private fun FormButtons.Show(condition: AppCondition?) {
    DialogButtons(
        backLabel = backLabel,
        onBack = onBack,
        confirmLabel = confirmLabel,
        confirmEnabled = condition != null,
        onConfirm = { condition?.let(onConfirm) },
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Preview(condition: AppCondition?) {
    condition ?: return
    Text(
        AppAutomationText.condition(condition),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.tertiary,
    )
}

@Composable
private fun TimeWindowForm(
    initial: AppCondition.TimeWindow?,
    buttons: FormButtons,
) {
    var from by remember { mutableStateOf(initial?.from ?: TimeOfDay(22, 0)) }
    var until by remember { mutableStateOf(initial?.until ?: TimeOfDay(7, 0)) }
    var days by remember { mutableStateOf(initial?.days ?: emptySet()) }
    val condition = AppCondition.TimeWindow(from, until, days)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TimeField(label = "From", time = from, onPick = { from = it })
        TimeField(label = "to", time = until, onPick = { until = it })
    }
    DayPicker(days = days, onToggle = { days = AppAutomationEditorViewModel.toggleDay(days, it) })
    Preview(condition)
    if (until < from) Hint("Goes past midnight: the early hours count as part of the day before.")
    buttons.Show(condition)
}

@Composable
private fun SunForm(
    initial: AppCondition.Sun?,
    context: ConditionDialogContext,
    buttons: FormButtons,
) {
    var period by remember { mutableStateOf(initial?.period ?: SunPeriod.DARK) }
    var offset by remember { mutableIntStateOf(initial?.offsetMinutes ?: 0) }
    val place = context.place
    val condition = place?.let { AppCondition.Sun(period, offset, it) }

    Column(modifier = Modifier.selectableGroup()) {
        RadioRow("It's dark", period == SunPeriod.DARK) { period = SunPeriod.DARK }
        RadioRow("It's daylight", period == SunPeriod.DAYLIGHT) { period = SunPeriod.DAYLIGHT }
    }
    Text(AppAutomationText.sunPeriod(period, offset), style = MaterialTheme.typography.bodyMedium)
    Slider(
        value = offset.toFloat(),
        onValueChange = { offset = (it / SUN_OFFSET_STEP).roundToInt() * SUN_OFFSET_STEP },
        valueRange = -MAX_SUN_CONDITION_OFFSET.toFloat()..MAX_SUN_CONDITION_OFFSET.toFloat(),
    )
    Hint("Slide right to start later and end earlier, left for the other way round.")
    PlaceRow(
        place = place,
        isLocating = context.isLocating,
        hint = "Sunrise and sunset depend on where the house is.",
        onUseCurrentLocation = context.onUseCurrentLocation,
    )
    buttons.Show(condition)
}

@Composable
private fun LocationForm(
    initial: AppCondition.Location?,
    context: ConditionDialogContext,
    buttons: FormButtons,
) {
    var presence by remember { mutableStateOf(initial?.presence ?: PlacePresence.AT) }
    var radius by remember { mutableIntStateOf(initial?.radiusMeters ?: AppAutomationEditorUiState.DEFAULT_RADIUS_METERS) }
    val place = context.place
    val condition = place?.let { AppCondition.Location(it, radius, presence) }

    Column(modifier = Modifier.selectableGroup()) {
        RadioRow("I'm at home", presence == PlacePresence.AT) { presence = PlacePresence.AT }
        RadioRow("I'm away from home", presence == PlacePresence.AWAY) { presence = PlacePresence.AWAY }
    }
    Text(
        if (presence == PlacePresence.AT) "Within ${AppAutomationText.distance(radius)}" else "Further than ${AppAutomationText.distance(radius)}",
        style = MaterialTheme.typography.bodyMedium,
    )
    RadiusSlider(meters = radius, onChange = { radius = it })
    PlaceRow(
        place = place,
        isLocating = context.isLocating,
        hint = "Home is the same place for the whole automation.",
        onUseCurrentLocation = context.onUseCurrentLocation,
    )
    Hint("Checked with the phone's location at the moment it's set off.")
    buttons.Show(condition)
}

@Composable
private fun WifiForm(
    initial: AppCondition.Wifi?,
    context: ConditionDialogContext,
    buttons: FormButtons,
) {
    var connected by remember { mutableStateOf(initial?.connected ?: true) }
    var ssid by remember { mutableStateOf(initial?.ssid.orEmpty()) }
    val condition = ssid.trim().takeIf { it.isNotEmpty() }?.let { AppCondition.Wifi(it, connected) }

    Column(modifier = Modifier.selectableGroup()) {
        RadioRow("The phone is on this network", connected) { connected = true }
        RadioRow("The phone isn't on it", !connected) { connected = false }
    }
    OutlinedTextField(
        value = ssid,
        onValueChange = { ssid = it },
        label = { Text("Wi-Fi network name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedButton(onClick = { context.onUseCurrentWifi { ssid = it } }) {
        Icon(Icons.Filled.Wifi, contentDescription = null)
        Text("Use the current Wi-Fi", modifier = Modifier.padding(start = 8.dp))
    }
    buttons.Show(condition)
}

/** The device a condition is about: from the hub's list, or from the condition being edited. */
private data class DeviceTarget(
    val id: Int,
    val name: String,
    val kind: DeviceStateKind,
    val device: Device?,
)

@Composable
private fun DeviceForm(
    initial: AppCondition.DeviceState?,
    devices: List<Device>,
    buttons: FormButtons,
) {
    var target by remember {
        mutableStateOf(
            initial?.let { condition ->
                DeviceTarget(
                    id = condition.deviceId,
                    name = condition.deviceName,
                    kind = condition.kind,
                    device = devices.firstOrNull { it.id == condition.deviceId && AppConditions.kindOf(it) == condition.kind },
                )
            },
        )
    }
    val chosen = target
    if (chosen == null) {
        Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            if (devices.isEmpty()) Text("No devices to check: the house's devices haven't loaded, or none has a state.")
            devices.forEach { device ->
                val kind = AppConditions.kindOf(device) ?: return@forEach
                PickerRow(
                    title = device.name,
                    icon = iconForStateKind(kind),
                    supporting = "Now: ${currentState(device)}",
                    onClick = { target = DeviceTarget(device.id, device.name, kind, device) },
                )
            }
        }
        buttons.Show(null)
        return
    }
    DeviceCheckForm(initial = initial?.takeIf { it.deviceId == chosen.id && it.kind == chosen.kind }, target = chosen, buttons = buttons)
}

@Composable
private fun DeviceCheckForm(
    initial: AppCondition.DeviceState?,
    target: DeviceTarget,
    buttons: FormButtons,
) {
    val kind = target.kind
    val options = checkOptions(kind)
    var check by remember(target) {
        mutableStateOf(initial?.check?.takeIf { it in options.map { (c, _) -> c } } ?: options.first().first)
    }
    var percent by remember(target) { mutableFloatStateOf(initial?.value?.toFloat() ?: DEFAULT_PERCENT) }
    var reading by remember(target) {
        mutableStateOf(initial?.value?.let(AppAutomationText::number) ?: target.device?.let(::readingOf).orEmpty())
    }

    val needsValue = check == DeviceStateCheck.AT_LEAST || check == DeviceStateCheck.AT_MOST
    val value =
        when {
            !needsValue -> null
            kind == DeviceStateKind.MEASUREMENT -> reading.replace(',', '.').toDoubleOrNull()
            else -> percent.roundToInt().toDouble()
        }
    val condition =
        if (needsValue && value == null) null else AppCondition.DeviceState(target.id, target.name, kind, check, value)

    Text(target.name, style = MaterialTheme.typography.titleMedium)
    target.device?.let { Hint("Now: ${currentState(it)}") }
    Column(modifier = Modifier.selectableGroup()) {
        options.forEach { (option, label) -> RadioRow(label, check == option) { check = option } }
    }
    if (needsValue) {
        if (kind == DeviceStateKind.MEASUREMENT) {
            OutlinedTextField(
                value = reading,
                onValueChange = { reading = it },
                label = { Text("Reading") },
                singleLine = true,
                isError = value == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Slider(value = percent, onValueChange = { percent = it }, valueRange = 0f..100f, steps = 19)
        }
    }
    Preview(condition)
    buttons.Show(condition)
}

private fun checkOptions(kind: DeviceStateKind): List<Pair<DeviceStateCheck, String>> =
    when (kind) {
        DeviceStateKind.SWITCH -> listOf(DeviceStateCheck.ON to "Is on", DeviceStateCheck.OFF to "Is off")
        DeviceStateKind.DIMMER ->
            listOf(
                DeviceStateCheck.ON to "Is on",
                DeviceStateCheck.OFF to "Is off",
                DeviceStateCheck.AT_LEAST to "Is at a level or more",
                DeviceStateCheck.AT_MOST to "Is at a level or less",
            )
        DeviceStateKind.SHUTTER ->
            listOf(
                DeviceStateCheck.OFF to "Is closed",
                DeviceStateCheck.ON to "Is open (any amount)",
                DeviceStateCheck.AT_LEAST to "Is open at least…",
                DeviceStateCheck.AT_MOST to "Is open at most…",
            )
        DeviceStateKind.SENSOR -> listOf(DeviceStateCheck.ON to "Is active", DeviceStateCheck.OFF to "Is not active")
        DeviceStateKind.MEASUREMENT ->
            listOf(DeviceStateCheck.AT_LEAST to "Reads at least…", DeviceStateCheck.AT_MOST to "Reads at most…")
    }

private fun currentState(device: Device): String =
    when (device) {
        is Device.BinaryOutput -> if (device.isOn) "on" else "off"
        is Device.Dimmer -> if (device.percentage > 0) "${device.percentage}%" else "off"
        is Device.Shutter -> shutterStateLabel(device.percentage).lowercase()
        is Device.BinaryInput -> if (device.isActive) "active" else "not active"
        is Device.AnalogInput -> AppAutomationText.number(device.value)
        is Device.Counter -> AppAutomationText.number(device.value)
        else -> "unknown"
    }

private fun readingOf(device: Device): String? =
    when (device) {
        is Device.AnalogInput -> AppAutomationText.number(device.value)
        is Device.Counter -> AppAutomationText.number(device.value)
        else -> null
    }

/** Radius choices for a location, finer where it matters (a house and its street). */
@Composable
internal fun RadiusSlider(
    meters: Int,
    onChange: (Int) -> Unit,
) {
    val index = RADIUS_STEPS.indexOfFirst { it >= meters }.takeIf { it >= 0 } ?: RADIUS_STEPS.lastIndex
    Slider(
        value = index.toFloat(),
        onValueChange = { onChange(RADIUS_STEPS[it.roundToInt()]) },
        valueRange = 0f..RADIUS_STEPS.lastIndex.toFloat(),
        steps = RADIUS_STEPS.size - 2,
    )
}

private const val DEFAULT_PERCENT = 50f
private const val MAX_SUN_CONDITION_OFFSET = 120
