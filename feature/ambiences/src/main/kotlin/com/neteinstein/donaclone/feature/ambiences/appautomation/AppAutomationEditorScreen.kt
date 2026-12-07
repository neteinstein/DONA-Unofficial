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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.neteinstein.donaclone.core.designsystem.component.LoadingState
import com.neteinstein.donaclone.core.model.AppAction
import com.neteinstein.donaclone.core.model.GeoPoint
import com.neteinstein.donaclone.core.model.LocationTransition
import com.neteinstein.donaclone.core.model.SunEvent
import com.neteinstein.donaclone.core.model.WifiTransition
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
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
                onEnabledChange = viewModel::setEnabled,
                onTriggerKindChange = viewModel::setTriggerKind,
                onLocationTransitionChange = viewModel::setLocationTransition,
                onRadiusChange = viewModel::setRadius,
                onSunEventChange = viewModel::setSunEvent,
                onSunOffsetChange = viewModel::setSunOffset,
                onWifiTransitionChange = viewModel::setWifiTransition,
                onSsidChange = viewModel::setSsid,
                onUseCurrentLocation = { withLocation(viewModel::useCurrentLocation) },
                onUseCurrentWifi = { withLocation(viewModel::useCurrentWifi) },
                onAddAction = viewModel::addAction,
                onRemoveAction = viewModel::removeAction,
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
    val onEnabledChange: (Boolean) -> Unit,
    val onTriggerKindChange: (TriggerKind) -> Unit,
    val onLocationTransitionChange: (LocationTransition) -> Unit,
    val onRadiusChange: (Int) -> Unit,
    val onSunEventChange: (SunEvent) -> Unit,
    val onSunOffsetChange: (Int) -> Unit,
    val onWifiTransitionChange: (WifiTransition) -> Unit,
    val onSsidChange: (String) -> Unit,
    val onUseCurrentLocation: () -> Unit,
    val onUseCurrentWifi: () -> Unit,
    val onAddAction: (AppAction) -> Unit,
    val onRemoveAction: (Int) -> Unit,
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
    if (addingAction) {
        AddAppActionDialog(
            devices = state.devices,
            scenes = state.scenes,
            onAdd = { action ->
                callbacks.onAddAction(action)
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

            SectionTitle("When")
            TriggerKindPicker(selected = state.triggerKind, onSelect = callbacks.onTriggerKindChange)
            when (state.triggerKind) {
                TriggerKind.LOCATION -> LocationTriggerFields(state, callbacks)
                TriggerKind.SUN -> SunTriggerFields(state, callbacks)
                TriggerKind.WIFI -> WifiTriggerFields(state, callbacks)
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

            if (!state.isNew) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Enabled", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = state.enabled, onCheckedChange = callbacks.onEnabledChange)
                }
            }

            PermissionNotes(triggerKind = state.triggerKind, permissions = permissions, callbacks = callbacks)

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
            TriggerKind.LOCATION to "Location",
            TriggerKind.SUN to "Sun",
            TriggerKind.WIFI to "Wi-Fi",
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
    val index = RADIUS_STEPS.indexOfFirst { it >= state.radiusMeters }.takeIf { it >= 0 } ?: RADIUS_STEPS.lastIndex
    Text(
        if (state.locationTransition == LocationTransition.ARRIVE) {
            "Within ${AppAutomationText.distance(state.radiusMeters)} of that place"
        } else {
            "Further than ${AppAutomationText.distance(state.radiusMeters)} from that place"
        },
        style = MaterialTheme.typography.bodyMedium,
    )
    Slider(
        value = index.toFloat(),
        onValueChange = { callbacks.onRadiusChange(RADIUS_STEPS[it.roundToInt()]) },
        valueRange = 0f..RADIUS_STEPS.lastIndex.toFloat(),
        steps = RADIUS_STEPS.size - 2,
    )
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
    state.nextSunEventMillis?.let { next ->
        Text(
            "Next: ${NEXT_TIME_FORMAT.format(Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()))}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.tertiary,
        )
    }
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
private fun PlaceRow(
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

@Composable
private fun PermissionNotes(
    triggerKind: TriggerKind,
    permissions: AppAutomationPermissions,
    callbacks: AppAutomationEditorCallbacks,
) {
    val needsWhereabouts = triggerKind == TriggerKind.LOCATION || triggerKind == TriggerKind.WIFI
    val notes =
        buildList {
            if (needsWhereabouts && !permissions.location) {
                add(
                    PermissionNote(
                        "Location access",
                        if (triggerKind == TriggerKind.WIFI) {
                            "Android only tells apps the Wi-Fi network's name if they have location access."
                        } else {
                            "Needed to notice the phone arriving or leaving."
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
            if (triggerKind == TriggerKind.SUN && !permissions.exactAlarms) {
                add(
                    PermissionNote(
                        "Alarms & reminders",
                        "Lets this run right on time. Without it, Android may run it a few minutes late.",
                        callbacks.onAllowExactAlarms,
                    ),
                )
            }
            if (!permissions.notifications) {
                add(PermissionNote("Notifications", "To let you know when it runs, or couldn't.", callbacks.onAllowNotifications))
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
private val RADIUS_STEPS = listOf(100, 150, 200, 300, 500, 750, 1_000, 1_500, 2_000, 3_000, 5_000)
private const val SUN_OFFSET_STEP = 5
private val NEXT_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")
