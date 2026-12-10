package com.neteinstein.donaclone.feature.ambiences.appautomation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.neteinstein.donaclone.core.model.Device

/**
 * The house's devices as a tick list, each under the room it's in, for choosing several at once
 * (every bedroom's blind, say). [isEnabled] greys out the ones that can't join what's ticked so
 * far.
 */
@Composable
internal fun DeviceCheckList(
    devices: List<Device>,
    roomNames: Map<Int, String>,
    isChecked: (Device) -> Boolean,
    isEnabled: (Device) -> Boolean,
    icon: (Device) -> ImageVector,
    onToggle: (Device) -> Unit,
    supporting: (Device) -> String? = { null },
) {
    Column {
        devicesByRoom(devices, roomNames).forEach { (room, inRoom) ->
            if (room != null) {
                Text(
                    room,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp),
                )
            }
            inRoom.forEach { device ->
                val checked = isChecked(device)
                val enabled = isEnabled(device)
                ListItem(
                    headlineContent = { Text(device.name) },
                    supportingContent = supporting(device)?.let { { Text(it) } },
                    leadingContent = { Icon(icon(device), contentDescription = null) },
                    trailingContent = { Checkbox(checked = checked, onCheckedChange = null, enabled = enabled) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier =
                        Modifier
                            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle(device) })
                            .alpha(if (enabled) 1f else DISABLED_ALPHA),
                )
            }
        }
    }
}

/**
 * [devices] under their rooms' names, the rooms in alphabetical order and, last, under "Other",
 * the devices in no room the app knows of. When that's all of them (the hub has no rooms, or
 * they didn't load), they come back as one group with no name, to be listed without headings.
 */
internal fun devicesByRoom(
    devices: List<Device>,
    roomNames: Map<Int, String>,
): List<Pair<String?, List<Device>>> {
    val byRoom = devices.groupBy { device -> device.roomId?.let(roomNames::get) }
    val named =
        byRoom.entries
            .mapNotNull { (room, inRoom) -> room?.let { it to inRoom } }
            .sortedBy { (room, _) -> room.lowercase() }
    if (named.isEmpty()) return listOf(null to devices)
    val elsewhere = byRoom[null]
    return named + if (elsewhere == null) emptyList() else listOf(OTHER_ROOM to elsewhere)
}

internal const val OTHER_ROOM = "Other"
private const val DISABLED_ALPHA = 0.4f
