package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.data.FuelEntry
import com.example.awancoalledger.data.FuelTrip
import com.example.awancoalledger.data.TripCosts
import java.math.BigDecimal
import com.example.awancoalledger.data.countsAsFullTank
import com.example.awancoalledger.ui.components.IosSwitch
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange
import com.example.awancoalledger.ui.theme.iOSRed
import kotlin.math.abs

internal fun rupees(value: Double) = "Rs. %,.2f".format(value)
private fun Double?.editable() = this?.let(::formatEditableNumber).orEmpty()
private fun String.amount() = parseFlexibleNumber(this)?.takeIf { it >= 0 }

internal class TransportInputs(private val saved: TripCosts?) {
    var enabled by mutableStateOf(saved != null)
    var tolls by mutableStateOf(saved?.tolls.editable())
    var driver by mutableStateOf(saved?.driver.editable())
    var handling by mutableStateOf(saved?.handling.editable())
    var other by mutableStateOf(saved?.other.editable())
    var revenue by mutableStateOf(saved?.revenue.editable())
    var actualFuel by mutableStateOf(saved?.takeUnless { it.estimatedFuel }?.fuel.editable())
    var keepPrice by mutableStateOf(saved?.pricePerLiter != null)

    var importPrice by mutableStateOf("")
    fun price(current: Double?) = parseFlexibleNumber(importPrice)?.takeIf { it > 0 }
        ?: if (enabled && keepPrice) saved?.pricePerLiter else current

    fun snapshot(km: Double, round: Boolean, model: TripFuelModel, tonnes: String): TripCosts? {
        if (!enabled) return null
        if (listOf(tolls, driver, handling, other, revenue, actualFuel).any { it.isNotBlank() && it.amount() == null }) return null
        val weight = tonnes.amount()?.takeIf { it > 0 }
        if (tonnes.isNotBlank() && weight == null) return null
        val estimate = model.estimate(km, round)
        val fuel = actualFuel.amount() ?: estimate?.cost ?: return null
        return TripCosts(
            fuel = TripCosts.money(fuel), estimatedFuel = actualFuel.isBlank(),
            tolls = tolls.amount(), driver = driver.amount() ?: 0.0,
            handling = handling.amount() ?: 0.0, other = other.amount() ?: 0.0,
            revenue = revenue.amount(), tonnes = weight,
            outboundKmL = model.outboundKmL.takeIf { it > 0 },
            returnKmL = model.returnKmL.takeIf { round && it > 0 },
            pricePerLiter = model.price?.takeIf { it > 0 }
        ).takeIf { it.valid() }
    }
}

internal data class RouteKey(val from: String, val to: String, val via: String, val round: Boolean)

internal fun FuelTrip.routeKey() = RouteKey(tripFrom.trim().lowercase(), tripTo.trim().lowercase(),
    tripVia.orEmpty().trim().lowercase(), isRoundTrip == true)

internal data class RouteHistory(
    val count: Int, val averageKm: Double?, val measured: Int, val kmL: Double?, val typicalToll: Double?
)

// A single fill's litres describe a trip only when it spans consecutive measured
// full tanks and the odometer delta also agrees with the trip distance.
internal fun routeHistory(
    entries: List<FuelEntry>,
    trip: FuelTrip,
    editingId: Int?,
    vehicleId: Int? = null
): RouteHistory? {
    val key = trip.routeKey()
    val editing = editingId?.let { id -> entries.find { it.id == id } }
    val targetVehicleId = vehicleId ?: editing?.vehicleId
    val sorted = entries.filter {
        !it.isDeleted && it.mileage > 0 &&
            (targetVehicleId == null || it.vehicleId == targetVehicleId) &&
            (editing == null || it.date <= editing.date)
    }
        .sortedWith(compareBy({ it.mileage }, { it.date }, { it.id }))
    val matches = sorted.filter { it.id != editingId && it.trip?.routeKey() == key }
    if (matches.isEmpty()) return null
    val distances = mutableListOf<Double>()
    val tolls = matches.mapNotNull { it.trip?.tripCosts?.tolls }.sorted()
    var liters = 0.0
    for ((previous, current) in sorted.zipWithNext()) {
        val saved = current.trip ?: continue
        if (current.id == editingId || previous.id == editingId || current.vehicleId != previous.vehicleId ||
            saved.routeKey() != key || saved.tripSource == "APPROXIMATE" ||
            saved.tripOdometerEstimated == true || previous.trip?.tripOdometerEstimated == true ||
            !previous.countsAsFullTank() || !current.countsAsFullTank() || current.liters <= 0) continue
        val delta = current.mileage - previous.mileage
        if (delta <= 0 || abs(delta - saved.tripKm) > maxOf(1.0, saved.tripKm * 0.05)) continue
        distances.add(delta)
        liters += current.liters
    }
    val median = if (tolls.isEmpty()) null else (tolls[tolls.size / 2] + tolls[(tolls.size - 1) / 2]) / 2
    return RouteHistory(matches.size, distances.takeIf { it.isNotEmpty() }?.average(), distances.size,
        if (liters > 0) distances.sum() / liters else null, median)
}

@Composable
internal fun RouteHistoryCard(history: RouteHistory, draft: TripDraft) {
    val inputs = draft.fuelInputs
    val costs = draft.transport
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("This vehicle · ${history.count} previous " + if (history.count == 1) "trip" else "trips", style = MaterialTheme.typography.labelLarge)
            if (history.kmL != null) {
                Text("%.1f km/L · %,.1f km average · %d measured".format(history.kmL, history.averageKm, history.measured),
                    style = MaterialTheme.typography.bodySmall)
            } else Text("No comparable full-tank readings yet.", style = MaterialTheme.typography.bodySmall)
            history.typicalToll?.let { Text("Median tolls · ${rupees(it)}", style = MaterialTheme.typography.bodySmall) }
            if (history.kmL != null || history.typicalToll != null) {
                Row {
                    history.kmL?.let { rate ->
                        TextButton({
                            inputs.outward = formatRoundedNumber(rate, 3)
                            inputs.returning = ""
                            inputs.expanded = true
                        }) { Text("Use route km/L") }
                    }
                    history.typicalToll?.let { toll ->
                        TextButton({
                            costs.enabled = true
                            costs.tolls = formatRoundedNumber(toll)
                        }) { Text("Use tolls") }
                    }
                }
            }
        }
    }
}

@Composable
private fun CostLine(label: String, value: String, emphasis: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (emphasis) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
internal fun TransportEditor(draft: TripDraft, model: TripFuelModel, km: Double) {
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val input = draft.transport
    val costs = input.snapshot(km, draft.isRoundTrip, model, draft.fuelInputs.tonnes)
    Surface(shape = RoundedCornerShape(22.dp), color = colors.surface) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth()
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        input.enabled = !input.enabled
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IosIconBadge(Icons.Outlined.AccountBalanceWallet, colors.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Transport & profit", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Separate from the fuel receipt",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                IosSwitch(input.enabled, { input.enabled = it })
            }
            if (input.enabled) {
                if (draft.availableRoutes.getOrNull(draft.selectedRouteIndex)?.hasTolls == true && input.tolls.isBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = colors.primary.copy(alpha = 0.08f)
                    ) {
                        Text(
                            "Toll road detected — enter tolls below if paid.",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            color = colors.primary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                IosFormDivider(startIndent = 16.dp)
                IosNumberRow(
                    icon = Icons.Outlined.LocalGasStation,
                    iconTint = colors.primary,
                    label = "Trip fuel",
                    placeholder = "Auto estimate",
                    prefix = "Rs.",
                    value = input.actualFuel,
                    onChange = { input.actualFuel = it },
                    invalid = input.actualFuel.isNotBlank() && input.actualFuel.amount() == null,
                    maxDecimals = 2,
                    maxLength = 13
                )
                if (input.keepPrice) {
                    TextButton(
                        onClick = { input.keepPrice = false },
                        modifier = Modifier.padding(start = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) { Text("Use current fuel price instead", style = MaterialTheme.typography.labelMedium) }
                }
                IosFormDivider()
                IosNumberRow(
                    icon = Icons.Outlined.Toll,
                    iconTint = iOSOrange,
                    label = "Tolls",
                    placeholder = "0",
                    prefix = "Rs.",
                    value = input.tolls,
                    onChange = { input.tolls = it },
                    invalid = input.tolls.isNotBlank() && input.tolls.amount() == null,
                    maxDecimals = 2,
                    maxLength = 13
                )
                IosFormDivider()
                IosNumberRow(
                    icon = Icons.Outlined.PersonOutline,
                    iconTint = colors.primary,
                    label = "Driver",
                    placeholder = "0",
                    prefix = "Rs.",
                    value = input.driver,
                    onChange = { input.driver = it },
                    invalid = input.driver.isNotBlank() && input.driver.amount() == null,
                    maxDecimals = 2,
                    maxLength = 13
                )
                IosFormDivider()
                IosNumberRow(
                    icon = Icons.Outlined.Inventory2,
                    iconTint = colors.onSurfaceVariant,
                    label = "Loading / unload",
                    placeholder = "0",
                    prefix = "Rs.",
                    value = input.handling,
                    onChange = { input.handling = it },
                    invalid = input.handling.isNotBlank() && input.handling.amount() == null,
                    maxDecimals = 2,
                    maxLength = 13
                )
                IosFormDivider()
                IosNumberRow(
                    icon = Icons.Outlined.MoreHoriz,
                    iconTint = colors.onSurfaceVariant,
                    label = "Other fees",
                    placeholder = "0",
                    prefix = "Rs.",
                    value = input.other,
                    onChange = { input.other = it },
                    invalid = input.other.isNotBlank() && input.other.amount() == null,
                    maxDecimals = 2,
                    maxLength = 13
                )
                IosFormDivider()
                IosNumberRow(
                    icon = Icons.Outlined.TrendingUp,
                    iconTint = iOSGreen,
                    label = "Freight revenue",
                    placeholder = "Optional",
                    prefix = "Rs.",
                    value = input.revenue,
                    onChange = { input.revenue = it },
                    invalid = input.revenue.isNotBlank() && input.revenue.amount() == null,
                    maxDecimals = 2,
                    maxLength = 13
                )
                IosFormDivider(startIndent = 16.dp)
                if (costs == null) {
                    Text(
                        "Enter trip fuel or set the price and km/L. Check the amounts and delivered tonnes.",
                        modifier = Modifier.padding(16.dp),
                        color = colors.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CostLine(if (costs.estimatedFuel) "Estimated fuel" else "Trip fuel", rupees(costs.fuel))
                        CostLine("Total transport", rupees(costs.total), true)
                        costs.profit?.let {
                            val profitColor = if (it < 0) iOSRed else iOSGreen
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (it < 0) "Trip loss" else "Trip profit",
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = profitColor
                                )
                                Text(
                                    rupees(abs(it)),
                                    style = TextStyle(
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = profitColor,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MetricPill("Rs. %,.1f/km".format(costs.total / km))
                            costs.costPerTonne?.let { MetricPill("Rs. %,.0f/t".format(it)) }
                            costs.margin?.let { MetricPill("%.1f%% margin".format(it)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricPill(text: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.background
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

internal data class ProfitSummary(
    val count: Int, val cost: Double, val pricedTrips: Int, val revenue: Double, val profit: Double?,
    val estimated: Int
)

internal fun summarizeCosts(costs: List<TripCosts>): ProfitSummary {
    val priced = costs.filter { it.revenue != null }
    return ProfitSummary(
        count = costs.size,
        cost = costs.sumOf { BigDecimal.valueOf(it.total) }.toDouble(),
        pricedTrips = priced.size,
        revenue = priced.sumOf { BigDecimal.valueOf(it.revenue ?: 0.0) }.toDouble(),
        profit = if (priced.isEmpty()) null else priced.sumOf { BigDecimal.valueOf(it.profit ?: 0.0) }.toDouble(),
        estimated = costs.count { it.estimatedFuel }
    )
}

@Composable
internal fun TransportReport(entries: List<FuelEntry>) {
    val trips = remember(entries) { entries.filterNot { it.isDeleted }.mapNotNull { it.trip }.filter { it.tripCosts != null } }
    if (trips.isEmpty()) return
    val summary = remember(trips) { summarizeCosts(trips.mapNotNull { it.tripCosts }) }
    var expanded by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    expanded = !expanded
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Transport · ${summary.count} trips", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, "Show route breakdown")
            }
            CostLine("Transport cost", rupees(summary.cost))
            if (summary.profit != null) {
                CostLine("Freight revenue", rupees(summary.revenue))
                CostLine("Profit · ${summary.pricedTrips} priced", rupees(summary.profit), true)
            }
            Text("Profit includes only trips with revenue. ${summary.estimated} trips use estimated fuel.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (expanded) {
                val groups = remember(trips) { trips.groupBy { it.routeKey() }.values.sortedByDescending { it.size } }
                for (group in groups) {
                    val first = group.first()
                    val totals = summarizeCosts(group.mapNotNull { it.tripCosts })
                    HorizontalDivider()
                    val arrow = if (first.isRoundTrip == true) "⇄" else "→"
                    Text("${first.tripFrom} $arrow ${first.tripTo}" + (first.tripVia?.let { " · $it" } ?: ""),
                        fontWeight = FontWeight.Medium)
                    CostLine("Cost · ${totals.count} trips", rupees(totals.cost))
                    totals.profit?.let { CostLine("Profit · ${totals.pricedTrips} priced", rupees(it), true) }
                }
            }
        }
    }
}
