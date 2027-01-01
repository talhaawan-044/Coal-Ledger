package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange
import com.example.awancoalledger.ui.theme.iOSRed
import kotlin.math.cos
import kotlin.math.min

@Composable
internal fun TripRoutePicker(draft: TripDraft, vehicleType: String, fuel: TripFuelModel) {
    val haptics = LocalHapticFeedback.current
    val options = draft.availableRoutes
    val shortest = options.minOf { it.totalKm(draft.isRoundTrip) }
    val fastest = options.mapNotNull { it.durationMinutes }.minOrNull()
    val scale = if (draft.isRoundTrip) 2 else 1
    val colors = MaterialTheme.colorScheme
    val profile = when (vehicleType) {
        "TRUCK" -> "Truck"
        "BIKE" -> "Motorcycle"
        else -> "Car"
    }
    var showAllRoutes by remember(options) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (options.size > 1) "$profile route (${draft.selectedRouteIndex + 1}/${options.size})" else "$profile route",
            modifier = Modifier.padding(start = 12.dp, top = 4.dp),
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold
        )
        val displayedIndices = if (showAllRoutes || options.size <= 1) options.indices.toList()
            else listOf(draft.selectedRouteIndex)
        displayedIndices.forEach { index ->
            val route = options[index]
            val chosen = index == draft.selectedRouteIndex
            val km = route.totalKm(draft.isRoundTrip)
            val details = buildList {
                add("${formatTripKm(km)} km")
                route.durationMinutes?.let { add(formatDuration(if (route.returnKm != null) it else it * scale)) }
                if (options.size > 1) {
                    if (km == shortest) add("Shortest")
                    if (fastest != null && route.durationMinutes == fastest) add("Fastest")
                }
            }
            Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    draft.selectRouteOption(index)
                },
                modifier = Modifier.fillMaxWidth().semantics { selected = chosen },
                shape = RoundedCornerShape(16.dp),
                color = if (chosen) colors.primary.copy(alpha = 0.08f) else colors.surface,
                border = BorderStroke(if (chosen) 1.5.dp else 1.dp, if (chosen) colors.primary else colors.outlineVariant)
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (chosen) Icons.Outlined.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked,
                        null, tint = if (chosen) colors.primary else colors.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(route.viaLabel.ifBlank { "Route ${index + 1}" }, fontWeight = FontWeight.SemiBold)
                        Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        fuel.estimate(km, draft.isRoundTrip)?.let {
                            Text("Fuel ~${it.summary()}", color = colors.primary,
                                style = MaterialTheme.typography.labelLarge)
                        }
                        if (route.hasTolls == true) {
                            Text("Toll road · enter tolls under Transport", style = MaterialTheme.typography.labelMedium,
                                color = colors.primary)
                        }
                        val motorwayLabel = when (route.isMotorway) {
                            true -> "Motorway detected"
                            false -> "No motorway detected"
                            null -> "Motorway status unknown · check route"
                        }
                        Text(motorwayLabel, style = MaterialTheme.typography.labelSmall,
                            color = if (route.isMotorway == false) colors.onSurfaceVariant else iOSOrange)
                    }
                }
            }
        }
        if (options.size > 1) {
            TextButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showAllRoutes = !showAllRoutes
                },
                modifier = Modifier.align(Alignment.Start),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    if (showAllRoutes) "Hide other routes" else "Compare ${options.size - 1} other route${if (options.size - 1 == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (draft.avoidMotorways || vehicleType != "CAR") {
            Text("Check access and road restrictions before departure. Motorway detection may miss unmarked roads.",
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

private fun project(routes: List<RouteEstimate>, via: PlacePoint?, size: IntSize): List<List<Offset>> {
    val points = routes.flatMap { it.geometry }
    val south = points.minOf { it.lat }
    val north = points.maxOf { it.lat }
    val west = points.minOf { it.lon }
    val east = points.maxOf { it.lon }
    val longitudeScale = cos(Math.toRadians((north + south) / 2))
    val factor = 0.82 * min(size.width / ((east - west) * longitudeScale).coerceAtLeast(1e-7),
        size.height / (north - south).coerceAtLeast(1e-7))
    fun pixel(lat: Double, lon: Double) = Offset(
        (size.width / 2 + (lon - (east + west) / 2) * longitudeScale * factor).toFloat(),
        (size.height / 2 - (lat - (north + south) / 2) * factor).toFloat()
    )
    return routes.map { route -> route.geometry.map { pixel(it.lat, it.lon) } } +
        listOf(listOfNotNull(via?.let { pixel(it.lat, it.lon) }))
}

internal fun distanceToLine(point: Offset, a: Offset, b: Offset): Float {
    val d = b - a
    val p = point - a
    val fraction = ((p.x * d.x + p.y * d.y) / d.getDistanceSquared().coerceAtLeast(0.01f)).coerceIn(0f, 1f)
    return (p - d * fraction).getDistance()
}

@Composable
internal fun RouteSketch(routes: List<RouteEstimate>, selected: Int, via: PlacePoint?, onSelect: (Int) -> Unit) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val lines = remember(routes, via, size) { project(routes, via, size) }
    val colors = MaterialTheme.colorScheme
    val paths = remember(lines) {
        lines.take(routes.size).map { line -> Path().apply {
            line.forEachIndexed { i, pt -> if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y) }
        } }
    }
    Canvas(Modifier.fillMaxWidth().height(144.dp).clip(RoundedCornerShape(16.dp))
        .background(colors.surfaceVariant.copy(alpha = 0.5f))
        .onSizeChanged { size = it }
        .semantics { contentDescription = "Route overview. Green start, red destination. Choose a route below." }
        .pointerInput(lines) {
            detectTapGestures { tap ->
                var best = 16.dp.toPx()
                var nearest: Int? = null
                for (i in routes.indices) {
                    val line = lines[i]
                    for (j in 1 until line.size) {
                        val d = distanceToLine(tap, line[j - 1], line[j])
                        if (d < best) { best = d; nearest = i }
                    }
                }
                nearest?.let(onSelect)
            }
        }) {
        val width = this.size.width
        val height = this.size.height
        val grid = colors.outlineVariant.copy(alpha = 0.38f)
        for (i in 1..7) drawLine(grid, Offset(width * i / 8, 0f), Offset(width * i / 8, height))
        for (i in 1..3) drawLine(grid, Offset(0f, height * i / 4), Offset(width, height * i / 4))
        for (i in paths.indices.sortedBy { it == selected }) {
            drawPath(paths[i], if (i == selected) colors.primary else colors.outline,
                style = Stroke((if (i == selected) 4.dp else 3.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        fun marker(pt: Offset, color: androidx.compose.ui.graphics.Color) {
            drawCircle(colors.surface, 8.dp.toPx(), pt)
            drawCircle(color, 5.dp.toPx(), pt)
        }
        lines.last().firstOrNull()?.let { marker(it, iOSOrange) }
        marker(lines[selected].first(), iOSGreen)
        marker(lines[selected].last(), iOSRed)
    }
}
