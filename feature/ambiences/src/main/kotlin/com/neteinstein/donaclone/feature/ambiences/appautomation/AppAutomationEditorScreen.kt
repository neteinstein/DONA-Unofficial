package com.neteinstein.donaclone.feature.ambiences.appautomation

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.neteinstein.donaclone.core.designsystem.component.LoadingState
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.AppCondition
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.AutomationIcon
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.TimeOfDay
import com.neteinstein.donaclone.core.model.WifiTransition
import com.neteinstein.donaclone.feature.ambiences.AutomationIconRow
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AppAutomationEditorRoute(
    automationId: Long?,
    onDone: () -> Unit,
    viewModel: AppAutomationEditorViewModel =
        koinViewModel(key = "app-automation-${automationId ?: "new"}") { parametersOf(automationId) },
) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(state.isDone) { if (state.isDone) onDone() }

    val context = LocalContext.current
    // Bumped whenever a permission may have changed, to re-read them all.
    var permissionsVersion by remember { mutableIntStateOf(0) }
    val permissions = remember(permissionsVersion) { AppAutomationPermissions.read(context) }
    LifecycleResumeEffect(Unit) {
        permissionsVersion++
        onPauseOrDispose { }
    }

    // What to do once location access is granted, for a button that needed it first.
    var afterLocationGranted by remember { mutableStateOf<(() -> Unit)?>(null) }
    val locationLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            permissionsVersion++
            if (granted.values.any { it }) afterLocationGranted?.invoke()
            afterLocationGranted = null
            viewModel.onPermissionsChanged()
        }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            permissionsVersion++
            viewModel.onPermissionsChanged()
        }
    val requestLocation = {
        locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    val withLocation = { action: () -> Unit ->
        if (permissions.location) {
            action()
        } else {
            afterLocationGranted = action
            requestLocation()
        }
    }

    AppAutomationEditorScreen(
        state = state,
        permissions = permissions,
        callbacks =
            AppAutomationEditorCallbacks(
                onBack = onDone,
                onSave = viewModel::save,
                onDelete = viewModel::delete,
                onRunNow = viewModel::runNow,
                onNameChange = viewModel::setName,
                onIconChange = viewModel::setIcon,
                onEnabledChange = viewModel::setEnabled,
                onTriggerKindChange = viewModel::setTriggerKind,
                onLocationTransitionChange = viewModel::setLocationTransition,
                onRadiusChange = viewModel::setRadius,
                onSunEventChange = viewModel::setSunEvent,
                onSunOffsetChange = viewModel::setSunOffset,
                onWifiTransitionChange = viewModel::setWifiTransition,
                onSsidChange = viewModel::setSsid,
                onTriggerTimeChange = viewModel::setTriggerTime,
                onTriggerDayToggle = viewModel::toggleTriggerDay,
                onUseCurrentLocation = { withLocation(viewModel::useCurrentLocation) },
                onUseCurrentWifi = { withLocation(viewModel::useCurrentWifi) },
                onUseCurrentWifiFor = { use -> withLocation { viewModel.currentWifiSsid()?.let(use) } },
                onAddCondition = viewModel::addCondition,
                onUpdateCondition = viewModel::updateCondition,
                onRemoveCondition = viewModel::removeCondition,
                onAddAction = viewModel::addAction,
                onRemoveAction = viewModel::removeAction,
                onAskFirstChange = viewModel::setAskFirst,
                onLoadWeather = viewModel::loadWeather,
                onRetryPicker = viewModel::retryPickerOptions,
                onMessageShown = viewModel::messageShown,
                onAllowLocation = requestLocation,
                onAllowBackgroundLocation = { permissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) },
                onAllowExactAlarms = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                            )
                        }
                    }
                },
                onAllowNotifications = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            ),
    )
}

/** Everything the editor can ask its ViewModel (or Android) to do. */
data class AppAutomationEditorCallbacks(
    val onBack: () -> Unit,
    val onSave: () -> Unit,
    val onDelete: () -> Unit,
    val onRunNow: () -> Unit,
    val onNameChange: (String) -> Unit,
    val onIconChange: (AutomationIcon?) -> Unit = {},
    val onEnabledChange: (Boolean) -> Unit,
    val onTriggerKindChange: (TriggerKind) -> Unit,
    val onLocationTransitionChange: (LocationTransition) -> Unit,
    val onRadiusChange: (Int) -> Unit,
    val onSunEventChange: (SunEvent) -> Unit,
    val onSunOffsetChange: (Int) -> Unit,
    val onWifiTransitionChange: (WifiTransition) -> Unit,
    val onSsidChange: (String) -> Unit,
    val onTriggerTimeChange: (TimeOfDay) -> Unit,
    val onTriggerDayToggle: (DayOfWeek) -> Unit,
    val onUseCurrentLocation: () -> Unit,
    val onUseCurrentWifi: () -> Unit,
    /** Looks up the current Wi-Fi for a condition, handing its name to the callback. */
    val onUseCurrentWifiFor: ((String) -> Unit) -> Unit,
    val onAddCondition: (AppCondition) -> Unit,
    val onUpdateCondition: (Int, AppCondition) -> Unit,
    val onRemoveCondition: (Int) -> Unit,
    val onAddAction: (AppAction) -> Unit,
    val onRemoveAction: (Int) -> Unit,
    val onAskFirstChange: (Boolean) -> Unit,
    /** Looks up the weather at the automation's place, for a weather condition's form. */
    val onLoadWeather: () -> Unit,
    val onRetryPicker: () -> Unit,
    val onMessageShown: () -> Unit,
    val onAllowLocation: () -> Unit,
    val onAllowBackgroundLocation: () -> Unit,
    val onAllowExactAlarms: () -> Unit,
    val onAllowNotifications: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppAutomationEditorScreen(
    state: AppAutomationEditorUiState,
    permissions: AppAutomationPermissions,
    callbacks: AppAutomationEditorCallbacks,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        callbacks.onMessageShown()
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var addingAction by remember { mutableStateOf(false) }
    // The condition being edited: its index, NEW_CONDITION for a new one, or null for none.
    var editingCondition by remember { mutableStateOf<Int?>(null) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this automation?") },
            text = { Text("“${state.name}” will stop running on this phone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    callbacks.onDelete()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    editingCondition?.let { index ->
        AppConditionDialog(
            initial = state.conditions.getOrNull(index),
            context =
                ConditionDialogContext(
                    place = state.place,
                    isLocating = state.isLocating,
                    devices = state.conditionDevices,
                    roomNames = state.roomNames,
                    weather = state.weather,
                    isLoadingWeather = state.isLoadingWeather,
                    weatherError = state.weatherError,
                    onLoadWeather = callbacks.onLoadWeather,
                    onUseCurrentLocation = callbacks.onUseCurrentLocation,
                    onUseCurrentWifi = callbacks.onUseCurrentWifiFor,
                ),
            onSave = { condition ->
                if (index == NEW_CONDITION) callbacks.onAddCondition(condition) else callbacks.onUpdateCondition(index, condition)
                editingCondition = null
            },
            onDismiss = { editingCondition = null },
        )
    }
    if (addingAction) {
        AddAppActionDialog(
            devices = state.devices,
            scenes = state.scenes,
            roomNames = state.roomNames,
            onAdd = { actions ->
                actions.forEach(callbacks.onAddAction)
                addingAction = false
            },
            onDismiss = { addingAction = false },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "New app automation" else "App automation") },
                navigationIcon = {
                    IconButton(onClick = callbacks.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.isRunning) {
                        CircularProgressIndicator(modifier = Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = callbacks.onRunNow) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Run now")
                        }
                    }
                    if (!state.isNew) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete")
                        }
                    }
                    IconButton(onClick = callbacks.onSave, enabled = !state.isSaving) {
                        Icon(Icons.Filled.Check, contentDescription = "Save")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (state.isLoading) {
            LoadingState(modifier = Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            modifier =
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IntroCard(houseName = state.houseName)

            OutlinedTextField(
                value = state.name,
                onValueChange = callbacks.onNameChange,
                label = { Text("Name") },
                placeholder = { state.trigger?.let { Text(AppAutomationText.defaultName(it)) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            AutomationIconRow(
                icon = state.icon,
                defaultIcon = state.trigger?.let(::iconFor) ?: Icons.Filled.Schedule,
                onIconChange = callbacks.onIconChange,
            )

            SectionTitle("When")
            TriggerKindPicker(selected = state.triggerKind, onSelect = callbacks.onTriggerKindChange)
            when (state.triggerKind) {
                TriggerKind.LOCATION -> LocationTriggerFields(state, callbacks)
                TriggerKind.SUN -> SunTriggerFields(state, callbacks)
                TriggerKind.WIFI -> WifiTriggerFields(state, callbacks)
                TriggerKind.TIME -> TimeTriggerFields(state, callbacks)
            }

            HorizontalDivider()
            SectionTitle("Only if")
            ConditionList(
                conditions = state.conditions,
                onEdit = { editingCondition = it },
                onRemove = callbacks.onRemoveCondition,
            )
            OutlinedButton(onClick = { editingCondition = NEW_CONDITION }) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Add condition")
            }

            HorizontalDivider()
            SectionTitle("Do")
            ActionList(state = state, onRemove = callbacks.onRemoveAction)
            OutlinedButton(onClick = { addingAction = true }, enabled = state.devices.isNotEmpty() || state.scenes.isNotEmpty()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Add action")
            }
            state.pickerError?.let { error ->
                Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = callbacks.onRetryPicker) { Text("Try again") }
            }
            AskFirstRow(askFirst = state.askFirst, onChange = callbacks.onAskFirstChange)

            if (!state.isNew) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Enabled", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = state.enabled, onCheckedChange = callbacks.onEnabledChange)
                }
            }

            PermissionNotes(state = state, permissions = permissions, callbacks = callbacks)

            state.missing?.let { missing ->
                Text(
                    "To save: $missing",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun IntroCard(houseName: String) {
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ),
    ) {
        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.PhoneAndroid, contentDescription = null)
            Text(
                "Runs from this phone, not the hub. When it's set off, the app connects to " +
                    "${houseName.ifBlank { "your house" }} by itself, even when it's closed.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TriggerKindPicker(
    selected: TriggerKind,
    onSelect: (TriggerKind) -> Unit,
) {
    val options =
        listOf(
            TriggerKind.LOCATION to "Place",
            TriggerKind.SUN to "Sun",
            TriggerKind.WIFI to "Wi-Fi",
            TriggerKind.TIME to "Time",
        )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (kind, label) ->
            SegmentedButton(
                selected = kind == selected,
                onClick = { onSelect(kind) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
            ) { Text(label) }
        }
    }
}

@Composable
private fun <T> ChoiceChips(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}

@Composable
private fun LocationTriggerFields(
    state: AppAutomationEditorUiState,
    callbacks: AppAutomationEditorCallbacks,
) {
    ChoiceChips(
        options = listOf(LocationTransition.ARRIVE to "I arrive", LocationTransition.LEAVE to "I leave"),
        selected = state.locationTransition,
        onSelect = callbacks.onLocationTransitionChange,
    )
    PlaceRow(
        place = state.place,
        isLocating = state.isLocating,
        hint = "Set this while you're at home: it's the middle of the circle.",
        onUseCurrentLocation = callbacks.onUseCurrentLocation,
    )
    Text(
        if (state.locationTransition == LocationTransition.ARRIVE) {
            "Within ${AppAutomationText.distance(state.radiusMeters)} of that place"
        } else {
            "Further than ${AppAutomationText.distance(state.radiusMeters)} from that place"
        },
        style = MaterialTheme.typography.bodyMedium,
    )
    RadiusSlider(meters = state.radiusMeters, onChange = callbacks.onRadiusChange)
    Text(
        "Android places the phone to within about 100 m, so a bigger circle fires more reliably.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SunTriggerFields(
    state: AppAutomationEditorUiState,
    callbacks: AppAutomationEditorCallbacks,
) {
    ChoiceChips(
        options = listOf(SunEvent.SUNRISE to "Sunrise", SunEvent.SUNSET to "Sunset"),
        selected = state.sunEvent,
        onSelect = callbacks.onSunEventChange,
    )
    Text(AppAutomationText.sunTime(state.sunEvent, state.sunOffsetMinutes), style = MaterialTheme.typography.bodyMedium)
    Slider(
        value = state.sunOffsetMinutes.toFloat(),
        onValueChange = { callbacks.onSunOffsetChange((it / SUN_OFFSET_STEP).roundToInt() * SUN_OFFSET_STEP) },
        // Snapped in onValueChange rather than with `steps`, which would draw 70-odd tick marks.
        valueRange = -AppAutomationEditorViewModel.MAX_SUN_OFFSET.toFloat()..AppAutomationEditorViewModel.MAX_SUN_OFFSET.toFloat(),
    )
    PlaceRow(
        place = state.place,
        isLocating = state.isLocating,
        hint = "Sunrise and sunset depend on where the house is.",
        onUseCurrentLocation = callbacks.onUseCurrentLocation,
    )
    NextTime(state.nextTriggerMillis)
}

@Composable
private fun TimeTriggerFields(
    state: AppAutomationEditorUiState,
    callbacks: AppAutomationEditorCallbacks,
) {
    TimeField(label = "At", time = state.triggerTime, onPick = callbacks.onTriggerTimeChange)
    DayPicker(days = state.triggerDays, onToggle = callbacks.onTriggerDayToggle)
    Text(
        AppAutomationText.trigger(AppTrigger.Time(state.triggerTime, state.triggerDays)),
        style = MaterialTheme.typography.bodyMedium,
    )
    NextTime(state.nextTriggerMillis)
}

@Composable
private fun NextTime(millis: Long?) {
    millis ?: return
    Text(
        "Next: ${NEXT_TIME_FORMAT.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))}",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.tertiary,
    )
}

@Composable
private fun WifiTriggerFields(
    state: AppAutomationEditorUiState,
    callbacks: AppAutomationEditorCallbacks,
) {
    ChoiceChips(
        options = listOf(WifiTransition.CONNECT to "I join", WifiTransition.DISCONNECT to "I leave"),
        selected = state.wifiTransition,
        onSelect = callbacks.onWifiTransitionChange,
    )
    OutlinedTextField(
        value = state.ssid,
        onValueChange = callbacks.onSsidChange,
        label = { Text("Wi-Fi network name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedButton(onClick = callbacks.onUseCurrentWifi) {
        Icon(Icons.Filled.Wifi, contentDescription = null)
        Spacer(Modifier.size(8.dp))
        Text("Use the current Wi-Fi")
    }
    Text(
        if (state.wifiTransition == WifiTransition.CONNECT) {
            "Runs as soon as the phone joins this network."
        } else {
            "Runs once the phone has been off this network for a couple of minutes. With the app " +
                "closed, Android can take up to 15 minutes to let it notice."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun PlaceRow(
    place: GeoPoint?,
    isLocating: Boolean,
    hint: String,
    onUseCurrentLocation: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text =
                place?.let { "Place: %.5f, %.5f".format(Locale.ROOT, it.latitude, it.longitude) }
                    ?: "Place: not set yet",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = onUseCurrentLocation, enabled = !isLocating) {
            if (isLocating) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Filled.MyLocation, contentDescription = null)
            }
            Spacer(Modifier.size(8.dp))
            Text(if (place == null) "Use my current location" else "Update to my current location")
        }
    }
}

@Composable
private fun ConditionList(
    conditions: List<AppCondition>,
    onEdit: (Int) -> Unit,
    onRemove: (Int) -> Unit,
) {
    Text(
        if (conditions.isEmpty()) {
            "Optional. Add things that must be true for it to run, like “it's dark”, “today isn't a public " +
                "holiday” or “any of the bedroom blinds is open”."
        } else {
            "All of these must be true when it's set off, or it does nothing. Run now (▶) skips them."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (conditions.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        conditions.forEachIndexed { index, condition ->
            Card(onClick = { onEdit(index) }, shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(iconForCondition(condition), contentDescription = null)
                    Spacer(Modifier.size(12.dp))
                    Text(
                        if (index == 0) AppAutomationText.condition(condition) else "and " + AppAutomationText.clause(condition),
                        modifier = Modifier.weight(1f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { onRemove(index) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove")
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionList(
    state: AppAutomationEditorUiState,
    onRemove: (Int) -> Unit,
) {
    if (state.actions.isEmpty()) {
        Text(
            "Nothing yet. Add the scenes to run and the lights, sockets, blinds or doors to control.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.actions.forEachIndexed { index, action ->
            Card(shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(iconForAction(action, state.devices), contentDescription = null)
                    Spacer(Modifier.size(12.dp))
                    Text(
                        "${index + 1}. ${AppAutomationText.action(action)}",
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { onRemove(index) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove")
                    }
                }
            }
        }
    }
}

/** Whether to send the actions straight away or put the question to the user first. */
@Composable
private fun AskFirstRow(
    askFirst: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(value = askFirst, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Ask me first", style = MaterialTheme.typography.bodyLarge)
            Text(
                if (askFirst) {
                    "When it's set off and the conditions hold, this phone gets a notification asking whether to " +
                        "run it. Nothing is sent to the house unless you tap Yes; unanswered, the question goes away " +
                        "after 6 hours."
                } else {
                    "Off: it runs by itself as soon as it's set off and the conditions hold."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = askFirst, onCheckedChange = null)
    }
}

@Composable
private fun PermissionNotes(
    state: AppAutomationEditorUiState,
    permissions: AppAutomationPermissions,
    callbacks: AppAutomationEditorCallbacks,
) {
    val triggerKind = state.triggerKind
    val wifiNeeded = triggerKind == TriggerKind.WIFI || state.conditions.any { it is AppCondition.Wifi }
    val placeNeeded = triggerKind == TriggerKind.LOCATION || state.conditions.any { it is AppCondition.Location }
    val needsWhereabouts = wifiNeeded || placeNeeded
    val notes =
        buildList {
            if (needsWhereabouts && !permissions.location) {
                add(
                    PermissionNote(
                        "Location access",
                        if (placeNeeded) {
                            "Needed to tell where the phone is."
                        } else {
                            "Android only tells apps the Wi-Fi network's name if they have location access."
                        },
                        callbacks.onAllowLocation,
                    ),
                )
            } else if (needsWhereabouts && !permissions.backgroundLocation) {
                add(
                    PermissionNote(
                        "Location “All the time”",
                        "So this works with the app closed. Choose “Allow all the time” on the next screen.",
                        callbacks.onAllowBackgroundLocation,
                    ),
                )
            }
            if ((triggerKind == TriggerKind.SUN || triggerKind == TriggerKind.TIME) && !permissions.exactAlarms) {
                add(
                    PermissionNote(
                        "Alarms & reminders",
                        "Lets this run right on time. Without it, Android may run it a few minutes late.",
                        callbacks.onAllowExactAlarms,
                    ),
                )
            }
            if (!permissions.notifications) {
                add(
                    PermissionNote(
                        "Notifications",
                        if (state.askFirst) {
                            "Needed to ask you: without them there's no question, so this would never run."
                        } else {
                            "To let you know when it runs, or couldn't."
                        },
                        callbacks.onAllowNotifications,
                    ),
                )
            }
        }
    if (notes.isEmpty()) return
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Allow on this phone", style = MaterialTheme.typography.titleSmall)
            notes.forEach { note ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(note.title, style = MaterialTheme.typography.bodyMedium)
                        Text(note.reason, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = note.onAllow) { Text("Allow") }
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

private data class PermissionNote(
    val title: String,
    val reason: String,
    val onAllow: () -> Unit,
)

/** Radius choices, finer where it matters (a house and its street) and coarser beyond. */
internal val RADIUS_STEPS = listOf(100, 150, 200, 300, 500, 750, 1_000, 1_500, 2_000, 3_000, 5_000)
internal const val SUN_OFFSET_STEP = 5
private const val NEW_CONDITION = -1
private val NEXT_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")
