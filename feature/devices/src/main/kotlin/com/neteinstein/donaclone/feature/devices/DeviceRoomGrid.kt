package com.neteinstein.donaclone.feature.devices

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.neteinstein.donaclone.core.designsystem.component.DeviceGridTile
import com.neteinstein.donaclone.core.designsystem.component.DeviceTileVisualState
import com.neteinstein.donaclone.core.designsystem.component.SensorCard
import com.neteinstein.donaclone.core.model.Device
import com.neteinstein.donaclone.core.model.DeviceDisplayItem
import com.neteinstein.donaclone.core.model.DeviceMotion
import com.neteinstein.donaclone.core.model.Division
import kotlin.math.abs

/**
 * The room-sectioned device grid shared by the Home tab ([DevicesScreen]) and the Sensors tab
 * (`SensorsScreen`): a collapsible, drag-to-reorder list of room sections, each a 2-column grid of
 * [DeviceGridTile]s. [itemsByRoom] must already be in the desired display order (its iteration
 * order drives both rendering and drag-and-drop) — see [com.neteinstein.donaclone.feature.devices.DevicesUiState.roomOrder].
 *
 * The interactive callbacks ([onToggleBinaryOutput], [onFirePulse], etc.) are only ever invoked
 * for a [DeviceDisplayItem] whose primary device is of the matching type — a read-only-sensor
 * caller (the Sensors tab) can safely pass no-ops for all of them, since [DeviceCell] never
 * dispatches through them for a device kind that doesn't apply.
 */
@Composable
internal fun DeviceRoomGrid(
    itemsByRoom: Map<Int, List<DeviceDisplayItem>>,
    roomsById: Map<Int, Division>,
    collapsedRoomIds: Set<Int>,
    recentlyFiredDeviceIds: Set<Int>,
    motions: Map<Int, DeviceMotion>,
    onOpenDeviceDetail: (Int) -> Unit,
    onToggleBinaryOutput: (Device.BinaryOutput) -> Unit,
    onFirePulse: (Device.Pulse) -> Unit,
    onShutterTap: (Device.Shutter) -> Unit,
    onDimmerTap: (Device.Dimmer) -> Unit,
    onGroupedTap: (DeviceDisplayItem.Grouped) -> Unit,
    onToggleRoomCollapsed: (Int) -> Unit,
    onToggleAllRooms: () -> Unit,
    onMoveRoom: (roomKey: Int, targetRoomKey: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Root-coordinate vertical center of each on-screen header, refreshed on every layout pass —
    // the drag math below compares the dragged header's live position against these. Room content
    // never reflows mid-drag (that's what used to make dragging feel like it "jumped" items) — we
    // only show where the drop would land, and commit the actual reorder once on drag end.
    val headerCenters = remember { mutableStateMapOf<Int, Float>() }
    var draggingRoomKey by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dropTargetKey by remember { mutableStateOf<Int?>(null) }
    var dropBeforeTarget by remember { mutableStateOf(true) }

    fun onHeaderDragStart(roomKey: Int) {
        draggingRoomKey = roomKey
        dragOffsetY = 0f
        dropTargetKey = null
    }

    fun onHeaderDragBy(delta: Float) {
        dragOffsetY += delta
        val draggedKey = draggingRoomKey ?: return
        val baseCenter = headerCenters[draggedKey] ?: return
        val currentCenter = baseCenter + dragOffsetY
        val nearestOther =
            headerCenters.entries
                .filter { it.key != draggedKey }
                .minByOrNull { abs(it.value - currentCenter) }
        // A neighbor only becomes the drop target once the dragged header's center has crossed
        // the midpoint between its original slot and that neighbor's — i.e. exactly the point
        // this highlights for the user.
        dropTargetKey =
            nearestOther?.takeIf { abs(it.value - currentCenter) < abs(dragOffsetY) }?.key
        if (dropTargetKey != null) {
            dropBeforeTarget = currentCenter < nearestOther!!.value
        }
    }

    fun onHeaderDragEnd() {
        val draggedKey = draggingRoomKey
        val targetKey = dropTargetKey
        if (draggedKey != null && targetKey != null) {
            onMoveRoom(draggedKey, targetKey)
        }
        draggingRoomKey = null
        dragOffsetY = 0f
        dropTargetKey = null
    }

    val allCollapsed = itemsByRoom.keys.isNotEmpty() && itemsByRoom.keys.all { it in collapsedRoomIds }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onToggleAllRooms) {
                Icon(
                    imageVector = if (allCollapsed) Icons.Filled.UnfoldMore else Icons.Filled.UnfoldLess,
                    contentDescription = null,
                )
                Spacer(Modifier.width(4.dp))
                Text(if (allCollapsed) "Expand all" else "Collapse all")
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
        ) {
            itemsByRoom.forEach { (roomKey, itemsInRoom) ->
                val isCollapsed = roomKey in collapsedRoomIds
                item(span = { GridItemSpan(maxLineSpan) }, key = "header-$roomKey") {
                    RoomSectionHeader(
                        title = roomsById[roomKey]?.name ?: "Unassigned",
                        deviceCount = itemsInRoom.size,
                        collapsed = isCollapsed,
                        isDragging = draggingRoomKey == roomKey,
                        dragOffsetY = if (draggingRoomKey == roomKey) dragOffsetY else 0f,
                        dragActive = draggingRoomKey != null,
                        showDropIndicatorAbove = dropTargetKey == roomKey && dropBeforeTarget,
                        showDropIndicatorBelow = dropTargetKey == roomKey && !dropBeforeTarget,
                        onToggle = { onToggleRoomCollapsed(roomKey) },
                        onPositioned = { centerY -> headerCenters[roomKey] = centerY },
                        onDragStart = { onHeaderDragStart(roomKey) },
                        onDragBy = ::onHeaderDragBy,
                        onDragEnd = ::onHeaderDragEnd,
                    )
                }
                if (!isCollapsed) {
                    items(itemsInRoom, key = { it.primary.id }) { displayItem ->
                        DeviceCell(
                            item = displayItem,
                            recentlyFired = displayItem.primary.id in recentlyFiredDeviceIds,
                            motion = motions[displayItem.primary.id],
                            onOpenDeviceDetail = onOpenDeviceDetail,
                            onToggleBinaryOutput = onToggleBinaryOutput,
                            onFirePulse = onFirePulse,
                            onShutterTap = onShutterTap,
                            onDimmerTap = onDimmerTap,
                            onGroupedTap = onGroupedTap,
                        )
                    }
                }
            }
        }
    }
}

/** A full-width tap target so collapsing a room is easy to hit: the room's name, a muted device
 * count, and a chevron at the end showing whether it's open. The [Icons.Filled.DragHandle] is the only part that starts a reorder drag (long-press then
 * drag), so it never fights the header's own tap-to-collapse gesture.
 *
 * While a drag is in progress ([dragActive]), every header reserves a thin strip above and below
 * itself for a [DropIndicator] — reserved on all of them up front so the reserved space doesn't
 * itself shift layout (and therefore [headerCenters][DeviceRoomGrid]) mid-drag. Only the header
 * currently under the dragged one lights its strip up, showing exactly where the drop would land.
 */
@Composable
private fun RoomSectionHeader(
    title: String,
    deviceCount: Int,
    collapsed: Boolean,
    isDragging: Boolean,
    dragOffsetY: Float,
    dragActive: Boolean,
    showDropIndicatorAbove: Boolean,
    showDropIndicatorBelow: Boolean,
    onToggle: () -> Unit,
    onPositioned: (centerY: Float) -> Unit,
    onDragStart: () -> Unit,
    onDragBy: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val chevronRotation by animateFloatAsState(targetValue = if (collapsed) -90f else 0f, label = "room-chevron")

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coordinates ->
                    val topY = coordinates.positionInRoot().y
                    onPositioned(topY + coordinates.size.height / 2f)
                }
                .graphicsLayer {
                    translationY = dragOffsetY
                    shadowElevation = if (isDragging) 8f else 0f
                }
                .zIndex(if (isDragging) 1f else 0f),
    ) {
        if (dragActive) DropIndicator(visible = showDropIndicatorAbove)
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(if (isDragging) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                    .clickable(onClick = onToggle)
                    .padding(start = 4.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = if (deviceCount == 1) "1 device" else "$deviceCount devices",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Icon(
                imageVector = Icons.Filled.DragHandle,
                contentDescription = "Reorder $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .padding(start = 8.dp)
                        .size(20.dp)
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { onDragStart() },
                                onDragEnd = { onDragEnd() },
                                onDragCancel = { onDragEnd() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    onDragBy(dragAmount.y)
                                },
                            )
                        },
            )
            Icon(
                imageVector = Icons.Filled.ExpandMore,
                contentDescription = if (collapsed) "Expand $title" else "Collapse $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp).rotate(chevronRotation),
            )
        }
        if (dragActive) DropIndicator(visible = showDropIndicatorBelow)
    }
}

/** The highlighted line shown between two room titles marking where a dragged room would drop. */
@Composable
private fun DropIndicator(visible: Boolean) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .height(3.dp)
                .clip(MaterialTheme.shapes.small)
                .background(if (visible) MaterialTheme.colorScheme.primary else Color.Transparent),
    )
}

@Composable
private fun DeviceCell(
    item: DeviceDisplayItem,
    recentlyFired: Boolean,
    motion: DeviceMotion?,
    onOpenDeviceDetail: (Int) -> Unit,
    onToggleBinaryOutput: (Device.BinaryOutput) -> Unit,
    onFirePulse: (Device.Pulse) -> Unit,
    onShutterTap: (Device.Shutter) -> Unit,
    onDimmerTap: (Device.Dimmer) -> Unit,
    onGroupedTap: (DeviceDisplayItem.Grouped) -> Unit,
) {
    val device = item.primary
    val visualState: DeviceTileVisualState =
        when (device) {
            is Device.BinaryOutput -> DeviceTileVisualState.Toggle(device.isOn)
            is Device.Pulse -> DeviceTileVisualState.Toggle(recentlyFired)
            is Device.Shutter -> DeviceTileVisualState.FillLevel(device.percentage)
            // Lights only ever show On/Off on the Home tab — Google Home style, no separate
            // brightness readout cluttering the tile; the exact level lives in the detail screen.
            is Device.Dimmer -> DeviceTileVisualState.FillLevel(device.percentage, showPercentageLabel = false)
            else -> DeviceTileVisualState.ReadOnly(stateLabelFor(device))
        }

    val hasGroupedActions = item is DeviceDisplayItem.Grouped && (item.openAction != null || item.closeAction != null)
    val onClick: () -> Unit =
        if (item is DeviceDisplayItem.Grouped && device !is Device.Shutter && hasGroupedActions) {
            { onGroupedTap(item) }
        } else {
            when (device) {
                is Device.BinaryOutput -> {
                    { onToggleBinaryOutput(device) }
                }
                is Device.Pulse -> {
                    { onFirePulse(device) }
                }
                is Device.Shutter -> {
                    { onShutterTap(device) }
                }
                is Device.Dimmer -> {
                    { onDimmerTap(device) }
                }
                else -> {
                    {}
                }
            }
        }

    // A plain sensor (nothing to run on tap) gets a reading card instead of a switch-like pill.
    if (visualState is DeviceTileVisualState.ReadOnly && !hasGroupedActions) {
        SensorCard(
            name = item.displayName,
            icon = iconFor(device),
            value = visualState.subtitle,
            online = device.online,
            onClick = { onOpenDeviceDetail(device.id) },
        )
        return
    }

    DeviceGridTile(
        name = item.displayName,
        icon = iconFor(device),
        online = device.online,
        visualState = visualState,
        onClick = onClick,
        onLongClick = { onOpenDeviceDetail(device.id) },
        motion = motion,
        lit = isLitLamp(device),
    )
}

/** A light or dimmer that's currently giving light, so its tile shows the bulb lit. */
private fun isLitLamp(device: Device): Boolean =
    when (deviceCategoryOf(device)) {
        DeviceCategory.LIGHT, DeviceCategory.DIMMER ->
            when (device) {
                is Device.BinaryOutput -> device.isOn
                is Device.Dimmer -> device.percentage > 0
                else -> false
            }
        else -> false
    }
