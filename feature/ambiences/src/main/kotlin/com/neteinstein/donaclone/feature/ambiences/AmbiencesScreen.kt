package com.neteinstein.donaclone.feature.ambiences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.neteinstein.donaclone.core.designsystem.component.EmptyState
import com.neteinstein.donaclone.core.designsystem.component.ErrorState
import com.neteinstein.donaclone.core.designsystem.component.LoadingState
import com.neteinstein.donaclone.core.designsystem.component.SceneCard
import com.neteinstein.donaclone.core.model.Ambience
import org.koin.androidx.compose.koinViewModel

@Composable
fun AmbiencesRoute(
    onCreateAutomation: () -> Unit,
    onOpenAutomationDetail: (Int) -> Unit,
    viewModel: AmbiencesViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    AmbiencesScreen(
        uiState = uiState,
        onRefresh = viewModel::refresh,
        onToggle = viewModel::toggle,
        onCreateAutomation = onCreateAutomation,
        onOpenAutomationDetail = onOpenAutomationDetail,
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
) {
    var pendingToggle by remember { mutableStateOf<Ambience?>(null) }
    pendingToggle?.let { ambience ->
        val stopping = uiState.isRunning(ambience)
        AlertDialog(
            onDismissRequest = { pendingToggle = null },
            confirmButton = {
                TextButton(onClick = {
                    onToggle(ambience)
                    pendingToggle = null
                }) { Text(if (stopping) "Stop" else "Run") }
            },
            dismissButton = { TextButton(onClick = { pendingToggle = null }) { Text("Cancel") } },
            title = { Text(if (stopping) "Stop this scenario?" else "Run this scenario?") },
            text = { Text("\"${ambience.name}\" will ${if (stopping) "stop" else "run"} on the hub now.") },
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
            FloatingActionButton(onClick = onCreateAutomation) {
                Icon(Icons.Filled.Add, contentDescription = "Create automation")
            }
        },
    ) { padding ->
        when {
            uiState.isLoading && uiState.ambiences.isEmpty() -> LoadingState(modifier = Modifier.padding(padding))
            uiState.errorMessage != null && uiState.ambiences.isEmpty() ->
                ErrorState(message = uiState.errorMessage, onRetry = onRefresh, modifier = Modifier.padding(padding))
            uiState.ambiences.isEmpty() ->
                EmptyState(
                    message = "No scenarios configured on this hub yet.",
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
                    items(uiState.ambiences, key = { it.id }) { ambience ->
                        val run = uiState.runs[ambience.id]
                        SceneCard(
                            name = ambience.name,
                            icon = Icons.Filled.PlayCircle,
                            isPlaying = uiState.isRunning(ambience),
                            // Aborting a run just started here is immediate, since the run itself
                            // was already confirmed. Stopping one started elsewhere (a
                            // long-running schedule, say) still asks first.
                            onClick = { if (run != null) onToggle(ambience) else pendingToggle = ambience },
                            onLongClick = { onOpenAutomationDetail(ambience.id) },
                            runStartedAtMillis = run?.startedAtMillis,
                            runDurationMillis = run?.estimatedMillis,
                        )
                    }
                }
        }
    }
}
