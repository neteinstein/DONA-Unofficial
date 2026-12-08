package com.neteinstein.donaclone.feature.ambiences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.neteinstein.donaclone.core.designsystem.component.EmptyState
import com.neteinstein.donaclone.core.designsystem.component.ErrorState
import com.neteinstein.donaclone.core.designsystem.component.LoadingState
import com.neteinstein.donaclone.core.designsystem.component.SceneCard
import com.neteinstein.donaclone.core.designsystem.component.WithFarFromHouseWarning
import com.neteinstein.donaclone.core.model.Ambience
import com.neteinstein.donaclone.core.model.AppAutomation
import com.neteinstein.donaclone.core.model.AutomationIcon
import com.neteinstein.donaclone.core.model.AutomationRef
import com.neteinstein.donaclone.feature.ambiences.appautomation.AppAutomationCard
import com.neteinstein.donaclone.feature.ambiences.appautomation.AppAutomationListViewModel
import org.koin.androidx.compose.koinViewModel

@Composable
fun AmbiencesRoute(
    onCreateAutomation: () -> Unit,
    onOpenAutomationDetail: (Int) -> Unit,
    onCreateAppAutomation: () -> Unit,
    onOpenAppAutomation: (Long) -> Unit,
    viewModel: AmbiencesViewModel = koinViewModel(),
    appAutomationsViewModel: AppAutomationListViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val appAutomations by appAutomationsViewModel.automations.collectAsState()
    val icons by appAutomationsViewModel.icons.collectAsState()
    // Back from system settings, a permission an app automation needs may have changed.
    LifecycleResumeEffect(Unit) {
        appAutomationsViewModel.resync()
        onPauseOrDispose { }
    }

    AmbiencesScreen(
        uiState = uiState,
        onRefresh = viewModel::refresh,
        onToggle = viewModel::toggle,
        onRequestToggle = viewModel::requestToggle,
        onConfirmToggle = viewModel::confirmToggle,
        onDismissToggle = viewModel::dismissToggle,
        onCreateAutomation = onCreateAutomation,
        onOpenAutomationDetail = onOpenAutomationDetail,
        appAutomations = appAutomations,
        icons = icons,
        onCreateAppAutomation = onCreateAppAutomation,
        onOpenAppAutomation = onOpenAppAutomation,
        onAppAutomationEnabledChange = appAutomationsViewModel::setEnabled,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmbiencesScreen(
    uiState: AmbiencesUiState,
    onRefresh: () -> Unit,
    onToggle: (Ambience) -> Unit,
    onCreateAutomation: () -> Unit,
    onOpenAutomationDetail: (Int) -> Unit,
    onRequestToggle: (Ambience) -> Unit = onToggle,
    onConfirmToggle: () -> Unit = {},
    onDismissToggle: () -> Unit = {},
    appAutomations: List<AppAutomation> = emptyList(),
    icons: Map<AutomationRef, AutomationIcon> = emptyMap(),
    onCreateAppAutomation: () -> Unit = {},
    onOpenAppAutomation: (Long) -> Unit = {},
    onAppAutomationEnabledChange: (AppAutomation, Boolean) -> Unit = { _, _ -> },
) {
    var choosingKind by remember { mutableStateOf(false) }
    if (choosingKind) {
        NewAutomationChooser(
            onHubAutomation = {
                choosingKind = false
                onCreateAutomation()
            },
            onAppAutomation = {
                choosingKind = false
                onCreateAppAutomation()
            },
            onDismiss = { choosingKind = false },
        )
    }

    uiState.pendingToggle?.let { pending ->
        val ambience = pending.ambience
        val stopping = uiState.isRunning(ambience)
        AlertDialog(
            onDismissRequest = onDismissToggle,
            confirmButton = { TextButton(onClick = onConfirmToggle) { Text(if (stopping) "Stop" else "Run") } },
            dismissButton = { TextButton(onClick = onDismissToggle) { Text("Cancel") } },
            title = { Text(if (stopping) "Stop this scenario?" else "Run this scenario?") },
            text = {
                WithFarFromHouseWarning(pending.far) {
                    Text("\"${ambience.name}\" will ${if (stopping) "stop" else "run"} on the hub now.")
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Automations") },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { choosingKind = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Create automation")
            }
        },
    ) { padding ->
        val hasAppAutomations = appAutomations.isNotEmpty()
        when {
            uiState.isLoading && uiState.ambiences.isEmpty() && !hasAppAutomations ->
                LoadingState(modifier = Modifier.padding(padding))
            uiState.errorMessage != null && uiState.ambiences.isEmpty() && !hasAppAutomations ->
                ErrorState(message = uiState.errorMessage, onRetry = onRefresh, modifier = Modifier.padding(padding))
            uiState.ambiences.isEmpty() && !hasAppAutomations ->
                EmptyState(
                    message = "No automations yet. Tap + to add one.",
                    icon = Icons.Filled.PlayCircle,
                    modifier = Modifier.padding(padding),
                )
            else ->
                LazyVerticalGrid(
                    columns = GridCells.Fixed(1),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier =
                        Modifier
                            .padding(padding)
                            .fillMaxSize(),
                ) {
                    // App automations first, in their own colour (see AppAutomationCard).
                    if (hasAppAutomations) {
                        item(key = "header-phone") { SectionHeader("On this phone") }
                        items(appAutomations, key = { "app-${it.id}" }) { automation ->
                            AppAutomationCard(
                                automation = automation,
                                icon = icons[AutomationRef.OnPhone(automation.id)],
                                onClick = { onOpenAppAutomation(automation.id) },
                                onEnabledChange = { enabled -> onAppAutomationEnabledChange(automation, enabled) },
                            )
                        }
                        item(key = "header-hub") { SectionHeader("On the hub") }
                        if (uiState.ambiences.isEmpty()) {
                            item(key = "hub-status") {
                                HubStatus(
                                    isLoading = uiState.isLoading,
                                    errorMessage = uiState.errorMessage,
                                    onRetry = onRefresh,
                                )
                            }
                        }
                    }
                    items(uiState.ambiences, key = { it.id }) { ambience ->
                        val run = uiState.runs[ambience.id]
                        SceneCard(
                            name = ambience.name,
                            icon = icons[AutomationRef.HubScene(ambience.id)]?.imageVector() ?: Icons.Filled.PlayCircle,
                            isPlaying = uiState.isRunning(ambience),
                            // Aborting a run just started here is immediate, since the run itself
                            // was already confirmed. Stopping one started elsewhere (a
                            // long-running schedule, say) still asks first.
                            onClick = { if (run != null) onToggle(ambience) else onRequestToggle(ambience) },
                            onLongClick = { onOpenAutomationDetail(ambience.id) },
                            runStartedAtMillis = run?.startedAtMillis,
                            runDurationMillis = run?.estimatedMillis,
                        )
                    }
                }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, top = 4.dp),
    )
}

/** The hub's part of the list while it's empty because it's loading or failed, with app
 * automations still shown above it. */
@Composable
private fun HubStatus(
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
        Text(
            text =
                when {
                    isLoading -> "Loading the hub's scenarios\u2026"
                    errorMessage != null -> errorMessage
                    else -> "No scenarios on this hub yet."
                },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        if (!isLoading && errorMessage != null) TextButton(onClick = onRetry) { Text("Retry") }
    }
}

/** What the + button offers: an automation stored and run by the hub, or one run by this phone. */
@Composable
private fun NewAutomationChooser(
    onHubAutomation: () -> Unit,
    onAppAutomation: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New automation") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ChooserOption(
                    title = "Automation",
                    description = "Runs on your DONA hub: schedules, sensors and scenes.",
                    icon = Icons.Filled.Hub,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onHubAutomation,
                )
                ChooserOption(
                    title = "App based automation",
                    description = "Runs from this phone: arriving or leaving home, sunrise and sunset, your Wi-Fi.",
                    icon = Icons.Filled.PhoneAndroid,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = onAppAutomation,
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ChooserOption(
    title: String,
    description: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null)
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
