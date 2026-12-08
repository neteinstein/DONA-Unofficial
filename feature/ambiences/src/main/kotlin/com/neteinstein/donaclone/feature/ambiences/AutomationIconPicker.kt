package com.neteinstein.donaclone.feature.ambiences

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Blinds
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.Fence
import androidx.compose.material.icons.filled.Garage
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.neteinstein.donaclone.core.model.AutomationIcon

/** The picture drawn for an [AutomationIcon]. */
fun AutomationIcon.imageVector(): ImageVector =
    when (this) {
        AutomationIcon.LIGHT -> Icons.Filled.Lightbulb
        AutomationIcon.BLINDS -> Icons.Filled.Blinds
        AutomationIcon.PLUG -> Icons.Filled.Power
        AutomationIcon.DOOR -> Icons.Filled.DoorFront
        AutomationIcon.GARAGE -> Icons.Filled.Garage
        AutomationIcon.GATE -> Icons.Filled.Fence
        AutomationIcon.WATER -> Icons.Filled.WaterDrop
        AutomationIcon.HEATING -> Icons.Filled.Thermostat
        AutomationIcon.MORNING -> Icons.Filled.WbSunny
        AutomationIcon.NIGHT -> Icons.Filled.Bedtime
        AutomationIcon.HOME -> Icons.Filled.Home
        AutomationIcon.AWAY -> Icons.AutoMirrored.Filled.DirectionsWalk
        AutomationIcon.MOVIE -> Icons.Filled.Movie
        AutomationIcon.ALARM -> Icons.Filled.NotificationsActive
    }

/** A short name for an [AutomationIcon], read out by accessibility services. */
fun AutomationIcon.label(): String =
    when (this) {
        AutomationIcon.LIGHT -> "Lights"
        AutomationIcon.BLINDS -> "Blinds"
        AutomationIcon.PLUG -> "Plug"
        AutomationIcon.DOOR -> "Door"
        AutomationIcon.GARAGE -> "Garage"
        AutomationIcon.GATE -> "Gate"
        AutomationIcon.WATER -> "Water"
        AutomationIcon.HEATING -> "Heating"
        AutomationIcon.MORNING -> "Morning"
        AutomationIcon.NIGHT -> "Night"
        AutomationIcon.HOME -> "Home"
        AutomationIcon.AWAY -> "Away"
        AutomationIcon.MOVIE -> "Movie"
        AutomationIcon.ALARM -> "Alarm"
    }

/**
 * An editor row showing the automation's [icon] (or [defaultIcon] while none is picked); a tap
 * opens a grid to choose another, or to go back to the default.
 */
@Composable
fun AutomationIconRow(
    icon: AutomationIcon?,
    defaultIcon: ImageVector,
    onIconChange: (AutomationIcon?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var picking by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text("Icon") },
        supportingContent = { Text(icon?.label() ?: "Default") },
        leadingContent = {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon?.imageVector() ?: defaultIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        },
        trailingContent = { TextButton(onClick = { picking = true }) { Text("Change") } },
        modifier = modifier.clickable { picking = true },
    )
    if (picking) {
        AutomationIconPickerDialog(
            selected = icon,
            onPick = {
                picking = false
                onIconChange(it)
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun AutomationIconPickerDialog(
    selected: AutomationIcon?,
    onPick: (AutomationIcon?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose an icon") },
        text = {
            // A plain grid of Rows: AlertDialog measures its content's intrinsic size, which a
            // lazy grid can't report.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AutomationIcon.entries.chunked(GRID_COLUMNS).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { option ->
                            IconChoice(
                                option = option,
                                isSelected = option == selected,
                                onClick = { onPick(option) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(GRID_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        dismissButton = {
            if (selected != null) TextButton(onClick = { onPick(null) }) { Text("Use default") }
        },
    )
}

@Composable
private fun IconChoice(
    option: AutomationIcon,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val colors = MaterialTheme.colorScheme
    Box(
        modifier =
            modifier
                .aspectRatio(1f)
                .background(if (isSelected) colors.primaryContainer else colors.surfaceContainerHigh, shape)
                .then(if (isSelected) Modifier.border(2.dp, colors.primary, shape) else Modifier)
                .clickable(role = Role.RadioButton, onClick = onClick)
                .semantics {
                    contentDescription = option.label()
                    selected = isSelected
                }.padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = option.imageVector(),
            contentDescription = null,
            tint = if (isSelected) colors.onPrimaryContainer else colors.primary,
        )
    }
}

private const val GRID_COLUMNS = 4
