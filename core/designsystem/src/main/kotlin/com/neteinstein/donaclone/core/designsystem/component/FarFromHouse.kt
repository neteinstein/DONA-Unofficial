package com.neteinstein.donaclone.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WrongLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.neteinstein.donaclone.core.model.FarFromHouse

/** "80 m", "1 km", "2.5 km", "12 km": a distance as it's said, not measured. */
fun formatDistance(meters: Int): String {
    if (meters < 1_000) return "$meters m"
    if (meters >= 10_000) return "${(meters + 500) / 1_000} km"
    val tenths = (meters + 50) / 100
    return if (tenths % 10 == 0) "${tenths / 10} km" else "${tenths / 10}.${tenths % 10} km"
}

/**
 * Asks before sending [target] (what was tapped: a device or a scene's name) while the phone is
 * [far] from the house, in case it was a pocket or a slip rather than a choice.
 */
@Composable
fun FarFromHouseDialog(
    target: String,
    far: FarFromHouse,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.WrongLocation, contentDescription = null) },
        title = { Text("You're away from ${far.houseName}") },
        text = {
            Text(
                "You're about ${formatDistance(far.distanceMeters)} from the house. Control “$target” " +
                    "anyway? The app asks in case it was tapped by accident, and won't ask again " +
                    "until you leave the app.",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Send") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** One line saying the phone is [far] from the house, for a confirmation dialog that's asked
 * anyway (running a scene) to warn with, rather than asking a second time. */
@Composable
fun FarFromHouseWarning(far: FarFromHouse) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            Icons.Filled.WrongLocation,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp),
        )
        Text(
            "You're about ${formatDistance(far.distanceMeters)} from ${far.houseName}.",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** [body] with [far]'s warning under it when there is one. */
@Composable
fun WithFarFromHouseWarning(
    far: FarFromHouse?,
    body: @Composable () -> Unit,
) {
    if (far == null) {
        body()
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        body()
        FarFromHouseWarning(far)
    }
}
