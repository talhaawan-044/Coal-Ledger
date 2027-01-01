package com.example.awancoalledger.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange
import com.example.awancoalledger.ui.theme.iOSRed

/**
 * Hero route summary KPI card (total km, driving time, outbound/return split,
 * known motorway/toll pills, Open in Google Maps), styled route alternatives,
 * and estimated expenses with Cost/km & Cost/tonne highlight pills.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RouteSummarySection(
    summary: TripDraft,
    route: OfflineRoute,
    vehicle: String,
    plannerVehicle: String?,
    options: List<RouteEstimate>,
    average: Double,
    price: Double?,
    previewStops: List<PlacePoint>,
    previewTurn: Int?,
    onOpenMap: () -> Unit,
    onSelectOption: (RouteEstimate) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val haptics = LocalHapticFeedback.current
    val sameVehicle = route.vehicleType == plannerVehicle
    val fuel = summary.fuelModel(if (sameVehicle) average else 0.0, price.takeIf { sameVehicle })
    val hasGeometry = route.route.geometry.size > 1
    val durationText = route.route.durationMinutes?.let { "~${formatDuration(it)}" } ?: "—"
    val outboundStops = route.itinerary?.outbound
    val returnStops = route.itinerary?.returning
    val outboundLabel = outboundStops?.let { "${it.first().title} → ${it.last().title}" }
        ?: "${route.start.title} → ${route.end.title}"
    val returnLabel = returnStops?.let { "${it.first().title} → ${it.last().title}" }
        ?: "${route.end.title} → ${route.start.title}"

    RouteSectionHeader("Route Summary")
    Surface(shape = RouteCardShape, color = colors.surface) {
        Column(Modifier.fillMaxWidth()) {
            if (hasGeometry) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))) {
                    TripMapBanner(summary, onOpenMap)
                }
            } else if (previewStops.size >= 2) {
                RouteStopPreviewBanner(
                    stops = previewStops,
                    turn = previewTurn,
                    clippedTopOnly = true,
                    onOpenMap = onOpenMap
                )
            }

            // Hero side-by-side KPIs: Total distance | Driving time
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${formatTripKm(route.totalKm)} km",
                        style = TextStyle(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                            color = colors.onSurface
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = if (route.route.isApproximate) "Manual distance · ${formatTripKm(route.totalKm)} km" else "Total distance",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                VerticalDivider(
                    modifier = Modifier.height(42.dp).padding(horizontal = 12.dp),
                    color = colors.outlineVariant.copy(alpha = 0.7f)
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = durationText,
                        style = TextStyle(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                            color = if (route.route.durationMinutes != null) colors.onSurface else colors.onSurfaceVariant
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = if (route.route.durationMinutes != null) "Driving time" else "Time unavailable",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            IosFormDivider(16.dp)
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LegBreakdownRow(
                    dotColor = iOSGreen,
                    label = outboundLabel,
                    distance = "${formatTripKm(route.route.oneWayKm)} km"
                )
                route.route.returnKm?.let { backKm ->
                    LegBreakdownRow(
                        dotColor = iOSRed,
                        label = returnLabel,
                        distance = "${formatTripKm(backKm)} km"
                    )
                }

                // Only show road-attribute pills when actually known (never guess).
                val showMotorway = route.route.isMotorway != null
                val showTolls = route.route.hasTolls != null
                val showVia = route.route.viaLabel.isNotBlank() && !route.route.isApproximate
                if (showVia || showMotorway || showTolls) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        if (showVia) {
                            SummaryBadge(
                                text = route.route.viaLabel,
                                bg = colors.surfaceVariant.copy(alpha = 0.72f),
                                fg = colors.onSurfaceVariant
                            )
                        }
                        when (route.route.isMotorway) {
                            true -> SummaryBadge(
                                text = "Motorway",
                                bg = iOSOrange.copy(alpha = if (dark) 0.20f else 0.12f),
                                fg = if (dark) Color(0xFFFFB340) else Color(0xFFB25E00)
                            )
                            false -> SummaryBadge(
                                text = "No motorway",
                                bg = colors.surfaceVariant.copy(alpha = 0.72f),
                                fg = colors.onSurfaceVariant
                            )
                            null -> Unit
                        }
                        when (route.route.hasTolls) {
                            true -> SummaryBadge(
                                text = "Toll road",
                                bg = colors.primary.copy(alpha = 0.12f),
                                fg = colors.primary
                            )
                            false -> SummaryBadge(
                                text = "No tolls",
                                bg = colors.surfaceVariant.copy(alpha = 0.72f),
                                fg = colors.onSurfaceVariant
                            )
                            null -> Unit
                        }
                    }
                }
            }

            if (route.totalKm > 0 && !route.route.isApproximate) {
                IosFormDivider(16.dp)
                TextButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val url = summary.mapsUrl(vehicle)
                        runCatching { uriHandler.openUri(url) }.onFailure {
                            Toast.makeText(context, "Could not open Google Maps", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text("Open in Google Maps", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (options.size > 1 && !route.route.isApproximate) {
        RouteAlternativesList(
            options = options,
            selected = route.route,
            roundTrip = route.roundTrip,
            fuel = fuel,
            onSelect = onSelectOption
        )
    }

    // Estimated Expenses + Highlight Pills (Cost/km & Cost/tonne)
    val fuelEstimate = fuel.estimate(route.totalKm, route.roundTrip)
    val transportCosts = summary.transport.snapshot(route.totalKm, route.roundTrip, fuel, summary.fuelInputs.tonnes)
    val tonnes = parseFlexibleNumber(summary.fuelInputs.tonnes)?.takeIf { it.isFinite() && it > 0 }
    val costPerKm = when {
        transportCosts != null && route.totalKm > 0 -> "Rs. %,.1f/km".format(transportCosts.total / route.totalKm) to "Cost/km"
        fuelEstimate?.cost != null && route.totalKm > 0 -> "Rs. %,.1f/km".format(fuelEstimate.cost / route.totalKm) to "Fuel/km"
        else -> null
    }
    val costPerTonne = when {
        transportCosts?.costPerTonne != null -> "Rs. %,.0f/t".format(transportCosts.costPerTonne) to "Cost/tonne"
        fuelEstimate?.cost != null && tonnes != null -> "Rs. %,.0f/t".format(fuelEstimate.cost / tonnes) to "Fuel/tonne"
        else -> null
    }

    RouteSectionHeader("Estimated Expenses")
    if (costPerKm != null || costPerTonne != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            costPerKm?.let { (value, label) ->
                ExpenseHighlightPill(label = label, value = value, modifier = Modifier.weight(1f))
            }
            costPerTonne?.let { (value, label) ->
                ExpenseHighlightPill(label = label, value = value, modifier = Modifier.weight(1f))
            }
        }
    }
    TripFuelSummary(route.totalKm, fuel, route.roundTrip, vehicle, summary.fuelInputs)
    Surface(shape = RouteCardShape, color = colors.surface) {
        OutlinedTextField(
            value = summary.transport.importPrice,
            onValueChange = { summary.transport.importPrice = sanitizeDecimalInput(it).take(10) },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            label = { Text("Fuel price per liter (Rs., optional)") }
        )
    }
    TransportEditor(summary, fuel, route.totalKm)
}

@Composable
private fun LegBreakdownRow(dotColor: Color, label: String, distance: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = distance,
            style = TextStyle(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
                color = MaterialTheme.colorScheme.onSurface
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun SummaryBadge(text: String, bg: Color, fg: Color) {
    Surface(shape = RoutePillShape, color = bg) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExpenseHighlightPill(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = colors.primary.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.20f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.primary,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = value,
                style = TextStyle(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                    color = colors.onSurface
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RouteAlternativesList(
    options: List<RouteEstimate>,
    selected: RouteEstimate,
    roundTrip: Boolean,
    fuel: TripFuelModel,
    onSelect: (RouteEstimate) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val haptics = LocalHapticFeedback.current
    val shortest = options.minOf { it.totalKm(roundTrip) }
    val fastest = options.mapNotNull { it.durationMinutes }.minOrNull()

    RouteSectionHeader("Route Alternatives · ${options.size}")
    Surface(shape = RouteCardShape, color = colors.surface) {
        Column(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, choice ->
                if (index > 0) IosFormDivider(48.dp)
                val isSelected = choice == selected
                val km = choice.totalKm(roundTrip)
                val isShortest = km == shortest
                val isFastest = fastest != null && choice.durationMinutes == fastest
                val fuelSummary = fuel.estimate(km, roundTrip)?.summary()
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(choice)
                    },
                    modifier = Modifier.fillMaxWidth().semantics { this.selected = isSelected },
                    color = if (isSelected) colors.primary.copy(alpha = 0.08f) else Color.Transparent
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Outlined.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isSelected) colors.primary else colors.onSurfaceVariant
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = choice.viaLabel.ifBlank { "Route ${index + 1}" },
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f, fill = false),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isShortest) {
                                    SummaryBadge(
                                        text = "Shortest",
                                        bg = iOSGreen.copy(alpha = if (dark) 0.20f else 0.14f),
                                        fg = if (dark) iOSGreen else Color(0xFF1F7A24)
                                    )
                                }
                                if (isFastest) {
                                    SummaryBadge(
                                        text = "Fastest",
                                        bg = colors.primary.copy(alpha = 0.14f),
                                        fg = colors.primary
                                    )
                                }
                            }
                            val meta = buildList {
                                add("${formatTripKm(km)} km")
                                choice.durationMinutes?.let { add(formatDuration(it)) }
                                fuelSummary?.let { add("Fuel ~$it") }
                            }.joinToString(" · ")
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RouteDuplicateDialog(
    match: DuplicateRouteMatch,
    candidate: OfflineRoute,
    enabled: Boolean,
    onUseExisting: (OfflineRoute) -> Unit,
    onUpdateExisting: (OfflineRoute) -> Unit,
    onSaveAsNew: () -> Unit,
    onDismiss: () -> Unit
) {
    val existing = match.existing ?: return
    val colors = MaterialTheme.colorScheme
    val isExact = match.kind == DuplicateRouteKind.Exact

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.surface
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IosIconBadge(Icons.Outlined.Route, if (isExact) colors.primary else iOSOrange)
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (isExact) "Route Already Saved" else "Similar Route Saved",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isExact) "Exact match found" else "Same stops, different options",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = if (isExact) {
                        "This exact route is already in your Saved Routes."
                    } else {
                        "A saved route already uses these stops with different vehicle, road, or route options."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceVariant.copy(alpha = 0.55f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Saved", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Text(summarizeRouteOption(existing), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        if (!isExact) {
                            IosFormDivider(0.dp)
                            Text("This route", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                            Text(summarizeRouteOption(candidate), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onUseExisting(existing) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoutePillShape
                    ) {
                        Text("Use Existing Route", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { onUpdateExisting(existing) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoutePillShape
                    ) {
                        Text("Update Saved Route", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onSaveAsNew,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoutePillShape,
                        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface)
                    ) {
                        Text("Save as New Route", fontWeight = FontWeight.Medium)
                    }
                    TextButton(
                        onClick = onDismiss,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}
