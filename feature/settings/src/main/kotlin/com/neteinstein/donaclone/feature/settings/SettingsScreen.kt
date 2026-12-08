package com.neteinstein.donaclone.feature.settings

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Blinds
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.neteinstein.donaclone.core.designsystem.component.SectionHeader
import com.neteinstein.donaclone.core.designsystem.component.UpdateSection
import com.neteinstein.donaclone.core.model.ThemeMode
import org.koin.androidx.compose.koinViewModel

private const val AUTHOR_URL = "https://pedrovicente.pt"
private const val DONA_URL = "https://dona.life"

@Composable
fun SettingsRoute(
    onManageHouses: () -> Unit,
    onOpenAuditLog: () -> Unit,
    onManageUsers: () -> Unit,
    onOpenShutterFixer: () -> Unit,
    onLoggedOut: () -> Unit,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    if (uiState.loggedOut) {
        onLoggedOut()
        return
    }

    LaunchedEffect(Unit) {
        viewModel.onScreenEntered()
    }

    SettingsScreen(
        uiState = uiState,
        onManageHouses = onManageHouses,
        onOpenAuditLog = onOpenAuditLog,
        onManageUsers = onManageUsers,
        onOpenShutterFixer = onOpenShutterFixer,
        onLogout = viewModel::logout,
        onThemeModeSelected = viewModel::onThemeModeSelected,
        onUseWallpaperColorsChanged = viewModel::onUseWallpaperColorsChanged,
        onBiometricEnabledChanged = viewModel::onBiometricEnabledChanged,
        onUpdateClicked = viewModel::onUpdateClicked,
        onEnableSideloadingClicked = viewModel::onEnableSideloadingClicked,
        onDebugModeChanged = viewModel::onDebugModeChanged,
        onActionConfirmationEnabledChanged = viewModel::onActionConfirmationEnabledChanged,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onManageHouses: () -> Unit,
    onOpenAuditLog: () -> Unit,
    onManageUsers: () -> Unit,
    onOpenShutterFixer: () -> Unit,
    onLogout: () -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onUseWallpaperColorsChanged: (Boolean) -> Unit,
    onBiometricEnabledChanged: (Boolean) -> Unit,
    onUpdateClicked: () -> Unit = {},
    onEnableSideloadingClicked: () -> Unit = {},
    onDebugModeChanged: (Boolean) -> Unit = {},
    onActionConfirmationEnabledChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val biometricAvailable =
        remember {
            BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            uiState.houseName.ifBlank { "No house selected" },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            "Signed in as ${uiState.userName.ifBlank { "unknown" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onManageHouses) {
                        Icon(Icons.Filled.Home, contentDescription = "Manage houses")
                    }
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Log out")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
        ) {
            SectionHeader("Appearance")
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = uiState.themeMode == mode,
                        onClick = { onThemeModeSelected(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = ThemeMode.entries.size),
                    ) {
                        Text(mode.name.lowercase().replaceFirstChar { it.uppercase() })
                    }
                }
            }
            // Wallpaper-derived color only exists from Android 12.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ListItem(
                    headlineContent = { Text("Wallpaper colors") },
                    supportingContent = { Text("Match your phone's style instead of the app's green") },
                    trailingContent = {
                        Switch(checked = uiState.useWallpaperColors, onCheckedChange = onUseWallpaperColorsChanged)
                    },
                )
            }

            SectionHeader("Safety")
            ListItem(
                headlineContent = { Text("Validate to prevent unintended actions?") },
                supportingContent = { Text("Ask for confirmation before actions that could have unintended consequences, like closing a blind") },
                trailingContent = {
                    Switch(checked = uiState.actionConfirmationEnabled, onCheckedChange = onActionConfirmationEnabledChanged)
                },
            )

            if (biometricAvailable) {
                SectionHeader("Security")
                ListItem(
                    headlineContent = { Text("Unlock with fingerprint") },
                    supportingContent = { Text("Require a fingerprint scan to open the app") },
                    trailingContent = {
                        Switch(checked = uiState.biometricEnabled, onCheckedChange = onBiometricEnabledChanged)
                    },
                )
            }

            SectionHeader("Management")
            ListItem(
                headlineContent = { Text("Manage Users") },
                supportingContent = { Text("Add, edit, or remove hub user accounts") },
                leadingContent = { Icon(Icons.Filled.People, contentDescription = null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onManageUsers),
            )
            ListItem(
                headlineContent = { Text("Shutter Fixer") },
                supportingContent = { Text("Mirror shutters whose open/close and position are wired backwards") },
                leadingContent = { Icon(Icons.Filled.Blinds, contentDescription = null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onOpenShutterFixer),
            )

            SectionHeader("Updates")
            UpdateSection(
                status = uiState.updateStatus,
                onUpdateClicked = onUpdateClicked,
                onEnableSideloadingClicked = onEnableSideloadingClicked,
            )

            SectionHeader("Debug")
            ListItem(
                headlineContent = { Text("Debug mode") },
                supportingContent = { Text("Enable verbose logging for troubleshooting, including on release builds") },
                trailingContent = {
                    Switch(checked = uiState.debugModeEnabled, onCheckedChange = onDebugModeChanged)
                },
            )
            ListItem(
                headlineContent = { Text("Audit Log") },
                supportingContent = { Text("View event/audit log entries, filterable by object and date range") },
                leadingContent = { Icon(Icons.Filled.History, contentDescription = null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onOpenAuditLog),
            )

            MadeByFooter()
        }
    }
}

/** Credits at the very end of Settings. The links open in the browser. */
@Composable
private fun MadeByFooter() {
    val uriHandler = LocalUriHandler.current
    // runCatching: openUri throws when no app on the phone can open a web link.
    val open = { url: String -> runCatching { uriHandler.openUri(url) } }
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "The unofficial app for",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { open(DONA_URL) }) {
            Text("dona.life")
        }
        Text(
            "Made by Pedro Vicente",
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { open(AUTHOR_URL) }) {
            Text("pedrovicente.pt")
        }
    }
}
