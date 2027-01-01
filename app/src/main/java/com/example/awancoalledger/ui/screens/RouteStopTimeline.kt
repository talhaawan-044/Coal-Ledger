package com.example.awancoalledger.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.ui.components.IosSwitch
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange
import com.example.awancoalledger.ui.theme.iOSRed
import kotlinx.coroutines.delay

/**
 * Visual vertical journey timeline for imported stops:
 * ● Start, ◆ Intermediate / Turnaround, ○ Return / Destination.
 * Only exact matches (favorites or exact DB hits) auto-fill silently.
 */
@Composable
internal fun RouteStopTimeline(
    draft: ImportDraft,
    favorites: List<PlacePoint>,
    enabled: Boolean,
    change: (ImportDraft) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val stops = draft.stops
    val coordinates = stops.map { it.coordinates }
    var ranked by remember(coordinates) { mutableStateOf(emptyList<List<StopNameSuggestion>>()) }
    val latest by rememberUpdatedState(draft)
    val update by rememberUpdatedState(change)

    LaunchedEffect(coordinates, favorites) {
        delay(200)
        val result = suggestRankedStops(context, stops, favorites)
        ranked = result
        val current = latest
        if (current.stops.map { it.coordinates } == coordinates) {
            val labeled = current.stops.mapIndexed { i, stop ->
                // Never silently auto-fill approximate nearby POIs (> 0 m).
                val exact = result.getOrNull(i)?.firstOrNull {
                    it.source == StopSuggestionSource.Favorite || it.source == StopSuggestionSource.ExactDb
                }
                if (stop.name.isBlank() && exact != null) {
                    ImportStop.from(exact.place).copy(coordinates = stop.coordinates)
                } else {
                    stop
                }
            }
            if (labeled != current.stops) update(current.copy(stops = labeled))
        }
    }

    fun replace(i: Int, stop: ImportStop) =
        change(draft.edit(stops.toMutableList().apply { set(i, stop) }))

    fun move(i: Int, to: Int) =
        change(draft.edit(stops.toMutableList().apply { add(to, removeAt(i)) }))

    Surface(shape = RouteCardShape, color = colors.surface) {
        Column(Modifier.fillMaxWidth()) {
            stops.forEachIndexed { i, stop ->
                if (i > 0) IosFormDivider(52.dp)
                var editing by remember(draft.id, i) { mutableStateOf(stop.point() == null) }
                val role = when (i) {
                    0 -> "Start"
                    draft.turn -> "Turnaround"
                    stops.lastIndex -> if (draft.turn != null) "Return" else "Destination"
                    else -> "Stop ${i + 1}"
                }
                val isFirst = i == 0
                val isLast = i == stops.lastIndex
                val isTurn = i == draft.turn
                val stopSuggestions = ranked.getOrNull(i).orEmpty()
                val nearestUnconfirmed = stopSuggestions.firstOrNull { it.source == StopSuggestionSource.Nearby }
                val amberText = if (dark) Color(0xFFFFB340) else Color(0xFFB25E00)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(start = 12.dp, end = 6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    TimelineGutter(
                        isFirst = isFirst,
                        isLast = isLast,
                        isTurn = isTurn,
                        connectorColor = colors.outlineVariant,
                        surfaceColor = colors.surface,
                        modifier = Modifier.width(28.dp).fillMaxHeight()
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = role,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isTurn -> amberText
                                    isFirst -> if (dark) iOSGreen else Color(0xFF1F7A24)
                                    isLast -> iOSRed
                                    else -> colors.onSurfaceVariant
                                }
                            )
                            if (stop.hint.startsWith("Nearby") || (stop.name.isBlank() && nearestUnconfirmed != null)) {
                                Surface(
                                    shape = RoutePillShape,
                                    color = iOSOrange.copy(alpha = if (dark) 0.18f else 0.12f)
                                ) {
                                    Text(
                                        text = "verify",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = amberText
                                    )
                                }
                            }
                        }

                        if (!editing) {
                            Text(
                                text = stop.name.ifBlank { "Unnamed stop" },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp,
                                color = if (stop.name.isBlank()) colors.onSurfaceVariant else colors.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            when {
                                stop.hint.isNotBlank() -> {
                                    val isNearby = stop.hint.startsWith("Nearby")
                                    Text(
                                        text = if (isNearby) "${stop.hint} · verify" else stop.hint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isNearby) amberText else colors.onSurfaceVariant
                                    )
                                }
                                stop.name.isBlank() && nearestUnconfirmed != null -> {
                                    Text(
                                        text = "Nearest: ${nearestUnconfirmed.place.title} (${nearestUnconfirmed.badge})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = amberText
                                    )
                                }
                            }
                            if (stop.coordinates.isNotBlank()) {
                                Text(
                                    text = stop.coordinates,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        } else {
                            OutlinedTextField(
                                value = stop.coordinates,
                                onValueChange = {
                                    replace(
                                        i,
                                        stop.copy(
                                            coordinates = it.take(80),
                                            hint = "",
                                            name = if (stop.hint.isBlank()) stop.name else ""
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = enabled,
                                isError = stop.point() == null,
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                label = { Text("Latitude, longitude") }
                            )
                            RouteStopNamePicker(
                                currentName = stop.name,
                                suggestions = stopSuggestions,
                                enabled = enabled,
                                onPick = { candidate ->
                                    replace(i, stop.copy(name = candidate.place.title, hint = candidate.place.subtitle))
                                },
                                onCustomNameChange = { custom ->
                                    replace(i, stop.copy(name = custom, hint = ""))
                                }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (i > 0) {
                                    TimelineIconAction(
                                        icon = Icons.Outlined.ArrowUpward,
                                        contentDescription = "Move up",
                                        enabled = enabled,
                                        onClick = { move(i, i - 1) }
                                    )
                                }
                                if (i < stops.lastIndex) {
                                    TimelineIconAction(
                                        icon = Icons.Outlined.ArrowDownward,
                                        contentDescription = "Move down",
                                        enabled = enabled,
                                        onClick = { move(i, i + 1) }
                                    )
                                }
                                if (draft.turn != null && stops.size > 3 && i in 1 until stops.lastIndex && i != draft.turn) {
                                    TimelineIconAction(
                                        icon = Icons.Outlined.SyncAlt,
                                        contentDescription = "Make turnaround",
                                        tint = amberText,
                                        enabled = enabled,
                                        onClick = { change(draft.copy(turn = i, estimate = null)) }
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                if (stops.size > 2) {
                                    TimelineIconAction(
                                        icon = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Remove",
                                        tint = colors.error,
                                        enabled = enabled,
                                        onClick = {
                                            change(draft.edit(stops.toMutableList().apply { removeAt(i) }))
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!editing && stop.coordinates.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    clipboard.setText(AnnotatedString(stop.coordinates))
                                    Toast.makeText(context, "Coordinates copied", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    contentDescription = "Copy coordinates",
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { editing = !editing },
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier.size(34.dp),
                                shape = CircleShape,
                                color = if (editing) colors.primary.copy(alpha = 0.14f)
                                else colors.surfaceVariant.copy(alpha = 0.72f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (editing) Icons.Outlined.Check else Icons.Outlined.Edit,
                                        contentDescription = if (editing) "Done" else "Edit",
                                        tint = if (editing) colors.primary else colors.onSurface,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            IosFormDivider(16.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val canAdd = enabled && stops.size < MAX_IMPORT_STOPS
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .clickable(enabled = canAdd) {
                            change(draft.edit(stops.toMutableList().apply { add(stops.lastIndex, ImportStop("")) }))
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = null,
                        tint = if (canAdd) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        "Add stop",
                        fontWeight = FontWeight.SemiBold,
                        color = if (canAdd) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                    Text(
                        "${stops.size}/$MAX_IMPORT_STOPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(26.dp)
                        .padding(0.dp)
                ) {
                    Canvas(Modifier.fillMaxHeight().width(1.dp)) {
                        drawLine(colors.outlineVariant.copy(alpha = 0.6f), Offset.Zero, Offset(0f, size.height))
                    }
                }
                Row(
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .clickable(enabled = enabled && stops.size >= 2) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            change(draft.reversedJourney())
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Outlined.SwapVert,
                        contentDescription = null,
                        tint = if (enabled && stops.size >= 2) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        "Reverse",
                        fontWeight = FontWeight.SemiBold,
                        color = if (enabled && stops.size >= 2) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                }
            }

            IosFormDivider(16.dp)
            val canToggleRound = enabled && (draft.turn != null || stops.size < MAX_IMPORT_STOPS && stops.first().point() != null)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(enabled = canToggleRound) {
                        val round = draft.turn == null
                        change(draft.edit(if (round) stops + stops.first() else stops.dropLast(1)))
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IosIconBadge(Icons.Outlined.Sync, colors.primary)
                Spacer(Modifier.width(12.dp))
                Text("Round trip", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                IosSwitch(
                    checked = draft.turn != null,
                    onCheckedChange = { round ->
                        change(draft.edit(if (round) stops + stops.first() else stops.dropLast(1)))
                    },
                    enabled = canToggleRound
                )
            }
        }
    }

    val turnIndex = draft.turn
    if (turnIndex != null && stops.size > 3 && turnIndex in 1 until stops.lastIndex) {
        val outboundText = stops.take(turnIndex + 1).joinToString(" → ") { it.name.ifBlank { it.coordinates } }
        val returnText = stops.drop(turnIndex).joinToString(" → ") { it.name.ifBlank { it.coordinates } }
        RouteStatusBanner(
            text = "Outbound: $outboundText\nReturn: $returnText\nTap Edit on an intermediate stop to change turnaround.",
            tone = RouteStatusTone.Warning
        )
    }
}

@Composable
private fun TimelineGutter(
    isFirst: Boolean,
    isLast: Boolean,
    isTurn: Boolean,
    connectorColor: Color,
    surfaceColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier) {
        val cx = size.width / 2f
        val markerY = 24.dp.toPx()
        val lineStroke = 2.dp.toPx()
        if (!isFirst) {
            drawLine(connectorColor, Offset(cx, 0f), Offset(cx, markerY), strokeWidth = lineStroke)
        }
        if (!isLast) {
            drawLine(connectorColor, Offset(cx, markerY), Offset(cx, size.height), strokeWidth = lineStroke)
        }
        when {
            isFirst -> {
                drawCircle(surfaceColor, 8.dp.toPx(), Offset(cx, markerY))
                drawCircle(iOSGreen, 6.dp.toPx(), Offset(cx, markerY))
            }
            isLast -> {
                drawCircle(surfaceColor, 8.dp.toPx(), Offset(cx, markerY))
                drawCircle(iOSRed, 6.dp.toPx(), Offset(cx, markerY), style = Stroke(2.5.dp.toPx()))
            }
            else -> {
                val r = if (isTurn) 7.5.dp.toPx() else 5.5.dp.toPx()
                val diamond = Path().apply {
                    moveTo(cx, markerY - r)
                    lineTo(cx + r, markerY)
                    lineTo(cx, markerY + r)
                    lineTo(cx - r, markerY)
                    close()
                }
                drawPath(diamond, surfaceColor, style = Stroke(4.dp.toPx()))
                drawPath(diamond, iOSOrange)
            }
        }
    }
}

@Composable
private fun TimelineIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(34.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (enabled) tint else tint.copy(alpha = 0.38f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
