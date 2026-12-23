package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.TwoWheeler
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.awancoalledger.viewmodel.features.EfficiencyPoint
import com.example.awancoalledger.viewmodel.features.TimeFilter
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatEditableNumber(value: Double): String {
    if (!value.isFinite()) return ""
    return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
}

internal fun formatRoundedNumber(value: Double, scale: Int = 2): String {
    if (!value.isFinite()) return ""
    return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
}

internal fun vehicleTypeIcon(type: String): ImageVector = when (type) {
    "TRUCK" -> Icons.Outlined.LocalShipping
    "BIKE" -> Icons.Outlined.TwoWheeler
    else -> Icons.Outlined.DirectionsCar
}

internal fun periodDisplayName(filter: TimeFilter): String = when (filter) {
    TimeFilter.ONE_MONTH -> "Last month"
    TimeFilter.THREE_MONTHS -> "Last 3 months"
    TimeFilter.SIX_MONTHS -> "Last 6 months"
    TimeFilter.ONE_YEAR -> "Last year"
    TimeFilter.ALL_TIME -> "All time"
}



@Composable
internal fun GarageCost(
        label: String,
        value: Double,
        icon: ImageVector,
        tint: Color,
        modifier: Modifier
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(16.dp), tint = tint)
            Spacer(Modifier.width(5.dp))
            Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
                String.format("Rs. %,.2f", value),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
        )
    }
}


@Composable
internal fun CategoryFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            color =
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surface,
            border =
                    if (selected) null
                    else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Text(
                label,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color =
                        if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface
        )
    }
}


@Composable
fun VehicleSegmentedControl(
        selectedIndex: Int,
        options: List<String> = listOf("Fuel", "Oil Change", "Services"),
        onSelect: (Int) -> Unit
) {
    com.example.awancoalledger.ui.components.LiquidSegmentedControl(
            options = options,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            height = 46.dp
    )
}


@Composable
internal fun InteractiveEfficiencyGraph(
        points: List<EfficiencyPoint>,
        lineColor: Color
) {
    val haptics = LocalHapticFeedback.current
    val dateFormatter = remember { SimpleDateFormat("dd MMM", Locale.getDefault()) }
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }

    val values = remember(points) { points.map { it.kmPerLiter } }
    val minEff = values.minOrNull() ?: 0f
    val maxEff = values.maxOrNull() ?: 0f
    val range = (maxEff - minEff).takeIf { it > 0.05f } ?: 1f
    val paddedMin = (minEff - range * 0.15f).coerceAtLeast(0f)
    val paddedMax = maxEff + range * 0.15f
    val paddedRange = (paddedMax - paddedMin).coerceAtLeast(0.1f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val guideColor = MaterialTheme.colorScheme.outlineVariant

    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp)) {
        val activePoint = selectedIndex?.let { points.getOrNull(it) }
        Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                    text =
                            if (activePoint != null) {
                                "${dateFormatter.format(Date(activePoint.date))} · %.1f km/L · %,.1f L"
                                        .format(activePoint.kmPerLiter, activePoint.liters)
                            } else {
                                "Tap or slide chart to inspect"
                            },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (activePoint != null) FontWeight.SemiBold else FontWeight.Normal,
                    color =
                            if (activePoint != null) lineColor
                            else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (activePoint != null) {
                Text(
                        "%,.0f km".format(activePoint.mileage),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Box(
                Modifier.fillMaxWidth()
                        .height(112.dp)
                        .pointerInput(points) {
                            detectTapGestures { offset ->
                                val step = if (points.size > 1) size.width.toFloat() / (points.size - 1) else 1f
                                val idx = ((offset.x / step) + 0.5f).toInt().coerceIn(0, points.lastIndex)
                                val nextIdx =
                                        if (selectedIndex == idx) null else idx
                                if (nextIdx != selectedIndex) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedIndex = nextIdx
                                }
                            }
                        }
                        .pointerInput(points) {
                            detectHorizontalDragGestures(
                                    onDragEnd = {},
                                    onHorizontalDrag = { change, _ ->
                                        change.consume()
                                        val step = if (points.size > 1) size.width.toFloat() / (points.size - 1) else 1f
                                        val idx = ((change.position.x / step) + 0.5f).toInt().coerceIn(0, points.lastIndex)
                                        if (idx != selectedIndex) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedIndex = idx
                                        }
                                    }
                            )
                        }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height
                val topPad = 8.dp.toPx()
                val bottomPad = 8.dp.toPx()
                val drawHeight = (height - topPad - bottomPad).coerceAtLeast(1f)
                val stepX = if (points.size > 1) width / (points.size - 1) else 0f

                val coords = points.mapIndexed { idx, pt ->
                    val x = idx * stepX
                    val y = topPad + drawHeight * (1f - ((pt.kmPerLiter - paddedMin) / paddedRange))
                    Offset(x, y)
                }

                // Subtle baseline guide
                drawLine(
                        color = guideColor,
                        start = Offset(0f, height - bottomPad),
                        end = Offset(width, height - bottomPad),
                        strokeWidth = 1.dp.toPx()
                )

                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) {
                        val prev = coords[i - 1]
                        val curr = coords[i]
                        val midX = (prev.x + curr.x) / 2f
                        cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(coords.last().x, height - bottomPad)
                    lineTo(coords.first().x, height - bottomPad)
                    close()
                }
                drawPath(path = fillPath, color = lineColor.copy(alpha = 0.08f))
                drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                selectedIndex?.let { idx ->
                    coords.getOrNull(idx)?.let { pt ->
                        drawLine(
                                color = lineColor.copy(alpha = 0.35f),
                                start = Offset(pt.x, topPad),
                                end = Offset(pt.x, height - bottomPad),
                                strokeWidth = 1.dp.toPx()
                        )
                        drawCircle(color = surfaceColor, radius = 6.dp.toPx(), center = pt)
                        drawCircle(color = lineColor, radius = 4.dp.toPx(), center = pt)
                    }
                }
            }
        }

        Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                    "Low %.1f km/L".format(minEff),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                    "High %.1f km/L".format(maxEff),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}


@Composable
internal fun GaragePeriodPicker(
        selected: TimeFilter,
        onSelect: (TimeFilter) -> Unit,
        contentColor: Color = MaterialTheme.colorScheme.primary
) {
    val options =
            mapOf(
                    TimeFilter.ONE_MONTH to "Last month",
                    TimeFilter.THREE_MONTHS to "Last 3 months",
                    TimeFilter.SIX_MONTHS to "Last 6 months",
                    TimeFilter.ONE_YEAR to "Last year",
                    TimeFilter.ALL_TIME to "All time"
            )
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(
                onClick = { expanded = true },
                colors = ButtonDefaults.textButtonColors(contentColor = contentColor)
        ) {
            Text(options.getValue(selected))
            Icon(Icons.Outlined.ExpandMore, "Choose period", Modifier.size(18.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (filter, label) ->
                DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            onSelect(filter)
                            expanded = false
                        }
                )
            }
        }
    }
}

