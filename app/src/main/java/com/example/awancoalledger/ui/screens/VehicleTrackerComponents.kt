package com.example.awancoalledger.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.TwoWheeler
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
        lineColor: Color,
        avgKmPerLiter: Double = 0.0
) {
    val haptics = LocalHapticFeedback.current
    val dateFormatter = remember { SimpleDateFormat("dd MMM", Locale.getDefault()) }
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }

    val values = remember(points) { points.map { it.kmPerLiter } }
    val minEff = values.minOrNull() ?: 0f
    val maxEff = values.maxOrNull() ?: 0f
    val avgRef = remember(avgKmPerLiter, values) {
        if (avgKmPerLiter > 0) avgKmPerLiter.toFloat()
        else if (values.isNotEmpty()) values.average().toFloat() else 0f
    }
    val range = (maxOf(maxEff, avgRef) - minOf(minEff, avgRef)).takeIf { it > 0.05f } ?: 1f
    val paddedMin = (minOf(minEff, avgRef) - range * 0.2f).coerceAtLeast(0f)
    val paddedMax = maxOf(maxEff, avgRef) + range * 0.2f
    val paddedRange = (paddedMax - paddedMin).coerceAtLeast(0.1f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val guideColor = MaterialTheme.colorScheme.outlineVariant
    val bgColor = MaterialTheme.colorScheme.background

    Column(Modifier.fillMaxWidth()) {
        val activePoint = selectedIndex?.let { points.getOrNull(it) }
        Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
        ) {
            if (activePoint != null) {
                Surface(
                        shape = RoundedCornerShape(50),
                        color = lineColor.copy(alpha = 0.12f)
                ) {
                    Text(
                            "${dateFormatter.format(Date(activePoint.date))} · ${"%.1f".format(activePoint.kmPerLiter)} km/L · ${"%,.1f".format(activePoint.liters)} L",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = lineColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                        "%,.0f km".format(activePoint.mileage),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                        "Slide chart to inspect fill-ups",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (points.size >= 2) {
                    Text(
                            "${dateFormatter.format(Date(points.first().date))} – ${dateFormatter.format(Date(points.last().date))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Box(
                Modifier.fillMaxWidth()
                        .height(142.dp)
                        .pointerInput(points) {
                            detectTapGestures { offset ->
                                val padX = 8.dp.toPx()
                                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                                val step = if (points.size > 1) usableW / (points.size - 1) else 1f
                                val idx = (((offset.x - padX) / step) + 0.5f).toInt().coerceIn(0, points.lastIndex)
                                val nextIdx = if (selectedIndex == idx) null else idx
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
                                        val padX = 8.dp.toPx()
                                        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                                        val step = if (points.size > 1) usableW / (points.size - 1) else 1f
                                        val idx = (((change.position.x - padX) / step) + 0.5f).toInt().coerceIn(0, points.lastIndex)
                                        if (idx != selectedIndex) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedIndex = idx
                                        }
                                    }
                            )
                        }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val padX = 8.dp.toPx()
                val topPad = 12.dp.toPx()
                val bottomPad = 10.dp.toPx()
                val drawWidth = (size.width - padX * 2f).coerceAtLeast(1f)
                val drawHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val stepX = if (points.size > 1) drawWidth / (points.size - 1) else 0f

                // Subtle horizontal top/mid/baseline guides
                drawLine(
                        color = guideColor.copy(alpha = 0.45f),
                        start = Offset(padX, topPad),
                        end = Offset(size.width - padX, topPad),
                        strokeWidth = 0.75.dp.toPx()
                )
                drawLine(
                        color = guideColor.copy(alpha = 0.8f),
                        start = Offset(padX, size.height - bottomPad),
                        end = Offset(size.width - padX, size.height - bottomPad),
                        strokeWidth = 1.dp.toPx()
                )

                // Dashed average reference line
                if (avgRef > 0f) {
                    val avgY = topPad + drawHeight * (1f - ((avgRef - paddedMin) / paddedRange))
                    drawLine(
                            color = lineColor.copy(alpha = 0.42f),
                            start = Offset(padX, avgY),
                            end = Offset(size.width - padX, avgY),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                }

                val coords = points.mapIndexed { idx, pt ->
                    val x = padX + idx * stepX
                    val y = topPad + drawHeight * (1f - ((pt.kmPerLiter - paddedMin) / paddedRange))
                    Offset(x, y)
                }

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
                    lineTo(coords.last().x, size.height - bottomPad)
                    lineTo(coords.first().x, size.height - bottomPad)
                    close()
                }
                drawPath(path = fillPath, color = lineColor.copy(alpha = 0.09f))
                drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 2.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Crisp dots (subtle when dense, larger when sparse or selected)
                val showAllDots = coords.size <= 14
                coords.forEachIndexed { idx, pt ->
                    val isSelected = selectedIndex == idx
                    if (isSelected) {
                        drawLine(
                                color = lineColor.copy(alpha = 0.35f),
                                start = Offset(pt.x, topPad),
                                end = Offset(pt.x, size.height - bottomPad),
                                strokeWidth = 1.dp.toPx()
                        )
                        drawCircle(color = surfaceColor, radius = 7.dp.toPx(), center = pt)
                        drawCircle(color = lineColor, radius = 4.5.dp.toPx(), center = pt)
                    } else if (showAllDots) {
                        drawCircle(color = surfaceColor, radius = 3.5.dp.toPx(), center = pt)
                        drawCircle(color = lineColor.copy(alpha = 0.85f), radius = 2.2.dp.toPx(), center = pt)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(Modifier.weight(1f), shape = RoundedCornerShape(12.dp), color = bgColor) {
                Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Low", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("%.1f".format(minEff), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (avgRef > 0f) {
                Surface(Modifier.weight(1f), shape = RoundedCornerShape(12.dp), color = lineColor.copy(alpha = 0.09f)) {
                    Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Avg", style = MaterialTheme.typography.labelSmall, color = lineColor)
                        Text("%.1f".format(avgRef), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = lineColor)
                    }
                }
            }
            Surface(Modifier.weight(1f), shape = RoundedCornerShape(12.dp), color = bgColor) {
                Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("High", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("%.1f".format(maxEff), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}


@Composable
internal fun GaragePeriodPicker(
        selected: TimeFilter,
        onSelect: (TimeFilter) -> Unit,
        contentColor: Color = MaterialTheme.colorScheme.primary
) {
    val haptics = LocalHapticFeedback.current
    val items = listOf(
            Triple(TimeFilter.ONE_MONTH, "1M", "Last month"),
            Triple(TimeFilter.THREE_MONTHS, "3M", "Last 3 months"),
            Triple(TimeFilter.SIX_MONTHS, "6M", "Last 6 months"),
            Triple(TimeFilter.ONE_YEAR, "1Y", "Last year"),
            Triple(TimeFilter.ALL_TIME, "All", "All time")
    )
    val selectedShort = items.firstOrNull { it.first == selected }?.second ?: "1M"
    var expanded by remember { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
            targetValue = if (expanded) 180f else 0f,
            label = "period_chevron_rotation"
    )
    val menuShape = RoundedCornerShape(18.dp)

    Box {
        Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    expanded = true
                },
                shape = RoundedCornerShape(50),
                color = if (expanded) contentColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.background,
                border = BorderStroke(
                        1.dp,
                        if (expanded) contentColor.copy(alpha = 0.4f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )
        ) {
            Row(
                    Modifier.padding(start = 12.dp, end = 7.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                        selectedShort,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                        Icons.Outlined.ExpandMore,
                        "Choose period",
                        Modifier.size(16.dp).rotate(chevronRotation),
                        tint = contentColor
                )
            }
        }
        DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.width(196.dp),
                offset = DpOffset(0.dp, 6.dp),
                shape = menuShape,
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            items.forEachIndexed { idx, (filter, shortLabel, fullLabel) ->
                val isSelected = filter == selected
                DropdownMenuItem(
                        modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                        if (isSelected) contentColor.copy(alpha = 0.10f)
                                        else Color.Transparent
                                ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        leadingIcon = {
                            if (isSelected) {
                                Icon(
                                        Icons.Outlined.Check,
                                        contentDescription = "Selected",
                                        tint = contentColor,
                                        modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Spacer(Modifier.size(16.dp))
                            }
                        },
                        text = {
                            Text(
                                    fullLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) contentColor else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        trailingIcon = {
                            Text(
                                    shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSelected) contentColor else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(filter)
                            expanded = false
                        }
                )
                if (idx < items.lastIndex) {
                    HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }
        }
    }
}

