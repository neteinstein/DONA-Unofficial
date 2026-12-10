package com.neteinstein.donaclone.feature.ambiences.appautomation

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.VerticalAlignCenter
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.neteinstein.donaclone.core.domain.appautomation.AppConditions
import com.neteinstein.donaclone.core.domain.holiday.PublicHolidays
import com.neteinstein.donaclone.core.model.AppCondition
import com.neteinstein.donaclone.core.model.Comparison
import com.neteinstein.donaclone.core.model.CurrentWeather
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceMatch
import com.neteinstein.donaclone.core.model.DeviceRef
import com.neteinstein.donaclone.core.model.DeviceStateCheck
import com.neteinstein.donaclone.core.model.DeviceStateKind
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.HolidayCalendar
import com.neteinstein.donaclone.core.model.PlacePresence
import com.neteinstein.donaclone.core.model.SunPeriod
import com.neteinstein.donaclone.core.model.TimeOfDay
import com.neteinstein.donaclone.core.model.WeatherMeasure
import com.neteinstein.donaclone.core.model.shutterStateLabel
import java.time.LocalDate
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** What a condition form needs from the editor around it. */
internal class ConditionDialogContext(
    /** The automation's one place (the house), shared with its trigger. */
    val place: GeoPoint?,
    val isLocating: Boolean,
    /** Devices with a state a condition can check. */
    val devices: List<Device>,
    /** The house's rooms by id, to list the devices under. */
    val roomNames: Map<Int, String>,
    /** The weather at [place] just now, once [onLoadWeather] has fetched it. */
    val weather: CurrentWeather?,
    val isLoadingWeather: Boolean,
    val weatherError: String?,
    val onLoadWeather: () -> Unit,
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
    HOLIDAY("Public holiday", Icons.Filled.Event),
    WEATHER("The weather", Icons.Filled.Cloud),
    WIFI("Wi-Fi network", Icons.Filled.Wifi),
    DEVICE("The state of devices", Icons.Filled.Lightbulb),
}

internal fun AppCondition.kind(): ConditionKind =
    when (this) {
        is AppCondition.TimeWindow -> ConditionKind.TIME
        is AppCondition.Sun -> ConditionKind.SUN
        is AppCondition.Location -> ConditionKind.LOCATION
        is AppCondition.Holiday -> ConditionKind.HOLIDAY
        is AppCondition.Weather -> ConditionKind.WEATHER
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
                    ConditionKind.HOLIDAY -> HolidayForm(initial as? AppCondition.Holiday, buttons)
                    ConditionKind.WEATHER -> WeatherForm(initial as? AppCondition.Weather, context, buttons)
                    ConditionKind.WIFI -> WifiForm(initial as? AppCondition.Wifi, context, buttons)
                    ConditionKind.DEVICE -> DeviceForm(initial as? AppCondition.DeviceState, context, buttons)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HolidayForm(
    initial: AppCondition.Holiday?,
    buttons: FormButtons,
) {
    val calendar = initial?.calendar ?: HolidayCalendar.PORTUGAL
    var isHoliday by remember { mutableStateOf(initial?.isHoliday ?: false) }
    var includeOptional by remember { mutableStateOf(initial?.includeOptional ?: false) }
    var extraDays by remember { mutableStateOf(initial?.extraDays ?: emptySet()) }
    var day by remember { mutableStateOf("") }
    var month by remember { mutableStateOf("") }
    val condition = AppCondition.Holiday(calendar, isHoliday, includeOptional, extraDays)

    Column(modifier = Modifier.selectableGroup()) {
        RadioRow("Today isn't a public holiday", !isHoliday) { isHoliday = false }
        RadioRow("Today is a public holiday", isHoliday) { isHoliday = true }
    }
    Hint(
        "${AppAutomationText.calendar(calendar)}'s national holidays, worked out on the phone, the ones that " +
            "move with Easter included. For working days only, pair it with a Time trigger on Monday to Friday.",
    )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(value = includeOptional, role = Role.Switch, onValueChange = { includeOptional = it }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Count ${AppAutomationText.optionalHoliday(calendar)} too",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        Switch(checked = includeOptional, onCheckedChange = null)
    }

    Text("Days of your own", style = MaterialTheme.typography.titleSmall)
    Hint("For your town's holiday: 13 June in Lisbon, 24 June in Porto. Counted every year.")
    if (extraDays.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            extraDays.sorted().forEach { extra ->
                InputChip(
                    selected = false,
                    onClick = { extraDays = extraDays - extra },
                    label = { Text(AppAutomationText.yearlyDay(extra)) },
                    trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Remove", modifier = Modifier.size(18.dp)) },
                )
            }
        }
    }
    val entered = yearlyDayOf(day, month)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = day,
            onValueChange = { day = it.filter(Char::isDigit).take(2) },
            label = { Text("Day") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = month,
            onValueChange = { month = it.filter(Char::isDigit).take(2) },
            label = { Text("Month") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(
            enabled = entered != null,
            onClick = {
                entered?.let { extraDays = extraDays + it }
                day = ""
                month = ""
            },
        ) { Text("Add") }
    }

    val next = remember(calendar, includeOptional) { PublicHolidays.next(calendar, LocalDate.now(), includeOptional) }
    Hint("Next one: ${next.date.format(HOLIDAY_DATE_FORMAT)}, ${next.name}")
    Preview(condition)
    buttons.Show(condition)
}

/** The day of the year typed as [day] and [month] numbers, or null while they aren't one. */
internal fun yearlyDayOf(
    day: String,
    month: String,
): MonthDay? {
    val dayOfMonth = day.toIntOrNull() ?: return null
    val monthOfYear = month.toIntOrNull() ?: return null
    return runCatching { MonthDay.of(monthOfYear, dayOfMonth) }.getOrNull()
}

/** How a weather measure is set on a slider. */
private class WeatherScale(
    val range: ClosedFloatingPointRange<Float>,
    val step: Float,
    val default: Float,
    val atLeastLabel: String,
    val atMostLabel: String,
)

private fun scaleOf(measure: WeatherMeasure): WeatherScale =
    when (measure) {
        WeatherMeasure.CLOUD_COVER -> WeatherScale(0f..100f, 5f, 70f, "This cloudy or more", "This cloudy or less")
        WeatherMeasure.SUNLIGHT -> WeatherScale(0f..1_000f, 25f, 100f, "This bright or brighter", "This bright or duller")
        WeatherMeasure.TEMPERATURE -> WeatherScale(-10f..45f, 1f, 25f, "This warm or warmer", "This cold or colder")
        // Not set on a slider: it's raining or it isn't.
        WeatherMeasure.RAIN -> WeatherScale(0f..1f, 1f, 0f, "It's raining", "It isn't raining")
        WeatherMeasure.WIND -> WeatherScale(0f..100f, 5f, 30f, "This windy or more", "This windy or less")
    }

private val WEATHER_MEASURES =
    listOf(
        WeatherMeasure.CLOUD_COVER to "Cloud",
        WeatherMeasure.SUNLIGHT to "Sunlight",
        WeatherMeasure.TEMPERATURE to "Temperature",
        WeatherMeasure.RAIN to "Rain",
        WeatherMeasure.WIND to "Wind",
    )

@Composable
private fun WeatherForm(
    initial: AppCondition.Weather?,
    context: ConditionDialogContext,
    buttons: FormButtons,
) {
    var measure by remember { mutableStateOf(initial?.measure ?: WeatherMeasure.CLOUD_COVER) }
    var atLeast by remember { mutableStateOf(initial?.comparison != Comparison.AT_MOST) }
    val scale = scaleOf(measure)
    var level by remember(measure) {
        mutableFloatStateOf(initial?.takeIf { it.measure == measure }?.value?.toFloat() ?: scale.default)
    }
    val place = context.place
    LaunchedEffect(place) { if (place != null) context.onLoadWeather() }

    val value =
        when {
            measure != WeatherMeasure.RAIN -> level.toDouble()
            atLeast -> AppAutomationText.RAINING_MILLIMETERS
            else -> 0.0
        }
    val comparison = if (atLeast) Comparison.AT_LEAST else Comparison.AT_MOST
    val condition = place?.let { AppCondition.Weather(measure, comparison, value, it) }

    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WEATHER_MEASURES.forEach { (option, label) ->
            FilterChip(selected = option == measure, onClick = { measure = option }, label = { Text(label) })
        }
    }
    Column(modifier = Modifier.selectableGroup()) {
        RadioRow(scale.atLeastLabel, atLeast) { atLeast = true }
        RadioRow(scale.atMostLabel, !atLeast) { atLeast = false }
    }
    if (measure != WeatherMeasure.RAIN) {
        Slider(
            value = level,
            // Snapped here rather than with `steps`, which would draw a tick mark for each one.
            onValueChange = { level = (it / scale.step).roundToInt() * scale.step },
            valueRange = scale.range,
        )
    }
    Text(
        AppAutomationText.weather(measure, comparison, value),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.tertiary,
    )
    if (measure == WeatherMeasure.SUNLIGHT) {
        Hint("Nothing at night, under 100 on a dull day or around dawn and dusk, 500 or more in full sun.")
    }
    WeatherNow(measure, context)
    PlaceRow(
        place = place,
        isLocating = context.isLocating,
        hint = "The weather is looked up for where the house is.",
        onUseCurrentLocation = context.onUseCurrentLocation,
    )
    Hint(
        "From Open-Meteo's forecast for the house's area, checked over the internet each time the automation " +
            "is set off. None of the house's own sensors are involved.",
    )
    buttons.Show(condition)
}

/** What [measure] reads at the house just now, to set the threshold against. */
@Composable
private fun WeatherNow(
    measure: WeatherMeasure,
    context: ConditionDialogContext,
) {
    val error = context.weatherError
    val reading = context.weather?.get(measure)
    when {
        context.place == null -> Unit
        context.isLoadingWeather -> Hint("Checking the weather at the house…")
        error != null ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    error,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = context.onLoadWeather) { Text("Try again") }
            }
        reading != null -> Hint("At the house now: ${AppAutomationText.weatherReading(measure, reading)}")
        context.weather != null -> Hint("The forecast doesn't give this for the house's area, so the condition would never hold.")
    }
}

/** A device a condition is about: from the hub's list, or from the condition being edited. */
private data class DeviceTarget(
    val id: Int,
    val name: String,
    val kind: DeviceStateKind,
    val device: Device?,
)

@Composable
private fun DeviceForm(
    initial: AppCondition.DeviceState?,
    context: ConditionDialogContext,
    buttons: FormButtons,
) {
    val devices = context.devices
    var targets by remember {
        mutableStateOf(
            initial?.let { condition ->
                condition.devices.map { ref ->
                    DeviceTarget(
                        id = ref.id,
                        name = ref.name,
                        kind = condition.kind,
                        device = devices.firstOrNull { it.id == ref.id && AppConditions.kindOf(it) == condition.kind },
                    )
                }
            }.orEmpty(),
        )
    }
    var picking by remember { mutableStateOf(initial == null) }
    val kind = targets.firstOrNull()?.kind
    if (picking || kind == null) {
        Hint("Tick one, or several of the same kind: every bedroom's blind, say.")
        Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            if (devices.isEmpty()) Text("No devices to check: the house's devices haven't loaded, or none has a state.")
            DeviceCheckList(
                devices = devices,
                roomNames = context.roomNames,
                isChecked = { device -> targets.any { it.id == device.id && it.kind == AppConditions.kindOf(device) } },
                isEnabled = { device -> kind == null || AppConditions.kindOf(device) == kind },
                icon = { device -> AppConditions.kindOf(device)?.let(::iconForStateKind) ?: Icons.Filled.Lightbulb },
                supporting = { device -> "Now: ${currentState(device)}" },
                onToggle = { device ->
                    val deviceKind = AppConditions.kindOf(device)
                    if (deviceKind != null) {
                        val ticked = targets.filter { it.id == device.id && it.kind == deviceKind }
                        targets =
                            if (ticked.isEmpty()) targets + DeviceTarget(device.id, device.name, deviceKind, device) else targets - ticked.toSet()
                    }
                },
            )
        }
        // Kept from the condition being edited, though the hub's list no longer (or doesn't yet) has them.
        val unlisted = targets.filter { it.device == null }
        if (unlisted.isNotEmpty()) Hint("Also still included, though not in the list above: ${unlisted.joinToString { it.name }}")
        DialogButtons(
            backLabel = buttons.backLabel,
            onBack = buttons.onBack,
            confirmLabel = "Next",
            confirmEnabled = targets.isNotEmpty(),
            onConfirm = { picking = false },
        )
        return
    }
    DeviceCheckForm(
        initial = initial?.takeIf { it.kind == kind },
        targets = targets,
        kind = kind,
        onChangeDevices = { picking = true },
        buttons = buttons,
    )
}

@Composable
private fun DeviceCheckForm(
    initial: AppCondition.DeviceState?,
    targets: List<DeviceTarget>,
    kind: DeviceStateKind,
    onChangeDevices: () -> Unit,
    buttons: FormButtons,
) {
    val options = checkOptions(kind)
    var check by remember(kind) {
        mutableStateOf(initial?.check?.takeIf { it in options.map { (c, _) -> c } } ?: options.first().first)
    }
    var match by remember { mutableStateOf(initial?.match ?: DeviceMatch.ANY) }
    var percent by remember(kind) { mutableFloatStateOf(initial?.value?.toFloat() ?: DEFAULT_PERCENT) }
    var reading by remember(kind) {
        mutableStateOf(initial?.value?.let(AppAutomationText::number) ?: targets.firstNotNullOfOrNull { it.device?.let(::readingOf) }.orEmpty())
    }

    val needsValue = check == DeviceStateCheck.AT_LEAST || check == DeviceStateCheck.AT_MOST
    val value =
        when {
            !needsValue -> null
            kind == DeviceStateKind.MEASUREMENT -> reading.replace(',', '.').toDoubleOrNull()
            else -> percent.roundToInt().toDouble()
        }
    val condition =
        if (needsValue && value == null) {
            null
        } else {
            AppCondition.DeviceState(targets.map { DeviceRef(it.id, it.name) }, kind, check, value, match)
        }

    val single = targets.singleOrNull()
    Text(single?.name ?: "${targets.size} ${AppAutomationText.deviceNoun(kind)}", style = MaterialTheme.typography.titleMedium)
    val now =
        if (single != null) {
            single.device?.let { "Now: ${currentState(it)}" }
        } else {
            targets.joinToString { target -> target.device?.let { "${target.name} (${currentState(it)})" } ?: target.name }
        }
    now?.let { Hint(it) }
    TextButton(onClick = onChangeDevices) { Text(if (single != null) "Add more, or change it" else "Change which") }
    Column(modifier = Modifier.selectableGroup()) {
        options.forEach { (option, label) -> RadioRow(label, check == option) { check = option } }
    }
    if (single == null) {
        Column(modifier = Modifier.selectableGroup()) {
            RadioRow("Any one of them is enough", match == DeviceMatch.ANY) { match = DeviceMatch.ANY }
            RadioRow("Every one of them has to be", match == DeviceMatch.ALL) { match = DeviceMatch.ALL }
        }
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
private val HOLIDAY_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private const val MAX_SUN_CONDITION_OFFSET = 120
