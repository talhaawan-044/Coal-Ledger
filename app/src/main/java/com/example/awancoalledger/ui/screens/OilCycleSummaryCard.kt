package com.example.awancoalledger.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.awancoalledger.data.FuelEntry
import com.example.awancoalledger.data.FuelTrip
import com.example.awancoalledger.data.MaintenanceEntry
import com.example.awancoalledger.data.countsAsFullTank
import com.example.awancoalledger.ui.theme.iOSBlue
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange
import com.example.awancoalledger.ui.theme.iOSPurple
import com.example.awancoalledger.viewmodel.features.MaintenanceCategory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

internal const val CURRENT_OIL_CYCLE_ID = -1

internal data class CycleRouteGroup(
    val trip: FuelTrip,
    val entries: List<FuelEntry>,
    val count: Int,
    val totalKm: Double,
    val totalLiters: Double,
    val totalCost: Double
)

internal sealed class CycleTimelineEvent(val date: Long) {
    data class TripEvent(val entry: FuelEntry, val trip: FuelTrip) : CycleTimelineEvent(entry.date)
    data class ServiceEvent(val entry: MaintenanceEntry) : CycleTimelineEvent(entry.date)
}

internal data class ComputedOilCycle(
    val prevOil: MaintenanceEntry?,
    val distanceKm: Double?,
    val durationDays: Int?,
    val kmPerDay: Double?,
    val totalLiters: Double,
    val totalFuelCost: Double,
    val servicesCost: Double,
    val oilCost: Double,
    val totalCycleCost: Double,
    val avgKmPerLiter: Double?,
    val costPerKm: Double?,
    val loggedTripKm: Double,
    val motorwayKm: Double,
    val nonMotorwayKm: Double,
    val citiesWithCounts: List<Pair<String, Int>>,
    val groupedTrips: List<CycleRouteGroup>,
    val longestTrip: FuelTrip?,
    val timelineEvents: List<CycleTimelineEvent>,
    val serviceCount: Int
)

internal fun isMotorwayTrip(trip: FuelTrip): Boolean {
    trip.tripMotorway?.let { return it }
    if (trip.tripSource != null) return false
    val via = trip.tripVia.orEmpty().substringAfterLast('·').trim()
    return !via.startsWith("Rough ", ignoreCase = true) &&
        (isMotorwayCode(via) || via.equals("Motorway", ignoreCase = true))
}

private fun buildComputedOilCycle(
    prevOil: MaintenanceEntry?,
    distance: Double?,
    durationDays: Int?,
    oilCost: Double,
    fuelInCycle: List<FuelEntry>,
    servicesInCycle: List<MaintenanceEntry>
): ComputedOilCycle {
    val kmPerDay = if (distance != null && distance > 0 && durationDays != null && durationDays > 0) {
        distance / durationDays
    } else null

    val totalLiters = fuelInCycle.sumOf { it.liters }
    val totalFuelCost = fuelInCycle.sumOf { it.amount }
    val servicesCost = servicesInCycle.sumOf { it.cost }
    val totalCycleCost = totalFuelCost + servicesCost + oilCost

    val avgKmPerLiter = if (distance != null && distance > 0 && totalLiters > 0) {
        distance / totalLiters
    } else null

    val costPerKm = if (distance != null && distance > 0 && totalCycleCost > 0) {
        totalCycleCost / distance
    } else null

    val fuelWithTrips = fuelInCycle.filter { it.trip != null }.sortedByDescending { it.date }
    val allTrips = fuelWithTrips.mapNotNull { it.trip }

    val loggedTripKm = allTrips.sumOf { it.tripKm }
    val motorwayKm = allTrips.filter(::isMotorwayTrip).sumOf { it.tripKm }
    val nonMotorwayKm = (loggedTripKm - motorwayKm).coerceAtLeast(0.0)

    val citiesWithCounts = allTrips
        .flatMap { trip ->
            listOf(trip.tripFrom.trim(), trip.tripTo.trim())
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase(Locale.getDefault()) }
        }
        .groupBy { it.lowercase(Locale.getDefault()) }
        .values
        .map { group -> group.first() to group.size }
        .sortedByDescending { it.second }

    val groupedTrips = fuelWithTrips
        .groupBy { f ->
            val t = requireNotNull(f.trip)
            "${t.tripFrom.trim().lowercase(Locale.getDefault())}|${t.tripTo.trim().lowercase(Locale.getDefault())}|${t.tripVia.orEmpty().trim().lowercase(Locale.getDefault())}|${kotlin.math.round(t.tripKm)}|${t.isRoundTrip == true}"
        }
        .values
        .map { groupEntries ->
            val firstTrip = requireNotNull(groupEntries.first().trip)
            CycleRouteGroup(
                trip = firstTrip,
                entries = groupEntries.sortedByDescending { it.date },
                count = groupEntries.size,
                totalKm = groupEntries.sumOf { it.trip?.tripKm ?: 0.0 },
                totalLiters = groupEntries.sumOf { it.liters },
                totalCost = groupEntries.sumOf { it.amount }
            )
        }
        .sortedWith(compareByDescending<CycleRouteGroup> { it.count }.thenByDescending { it.totalKm })

    val longestTrip = allTrips.maxByOrNull { it.tripKm }

    val timelineEvents = buildList {
        fuelWithTrips.forEach { f -> f.trip?.let { add(CycleTimelineEvent.TripEvent(f, it)) } }
        servicesInCycle.forEach { s -> add(CycleTimelineEvent.ServiceEvent(s)) }
    }.sortedByDescending { it.date }

    return ComputedOilCycle(
        prevOil = prevOil,
        distanceKm = distance,
        durationDays = durationDays,
        kmPerDay = kmPerDay,
        totalLiters = totalLiters,
        totalFuelCost = totalFuelCost,
        servicesCost = servicesCost,
        oilCost = oilCost,
        totalCycleCost = totalCycleCost,
        avgKmPerLiter = avgKmPerLiter,
        costPerKm = costPerKm,
        loggedTripKm = loggedTripKm,
        motorwayKm = motorwayKm,
        nonMotorwayKm = nonMotorwayKm,
        citiesWithCounts = citiesWithCounts,
        groupedTrips = groupedTrips,
        longestTrip = longestTrip,
        timelineEvents = timelineEvents,
        serviceCount = servicesInCycle.size
    )
}

internal fun computeOilCycle(
    oilChange: MaintenanceEntry,
    allFuelEntries: List<FuelEntry>,
    allMaintenanceEntries: List<MaintenanceEntry>
): ComputedOilCycle {
    val prevOil = allMaintenanceEntries
        .filter {
            it.id != oilChange.id &&
                it.type == MaintenanceCategory.OIL_CHANGE &&
                (if (oilChange.mileage > 0) it.mileage > 0 && it.mileage < oilChange.mileage else it.date < oilChange.date)
        }
        .maxByOrNull { if (oilChange.mileage > 0) it.mileage else it.date.toDouble() }

    val fuelInCycle = allFuelEntries.filter { f ->
        if (oilChange.mileage > 0 && f.mileage > 0) {
            f.mileage <= oilChange.mileage && (prevOil == null || prevOil.mileage <= 0 || f.mileage > prevOil.mileage)
        } else {
            f.date <= oilChange.date && (prevOil == null || f.date > prevOil.date)
        }
    }

    val servicesInCycle = allMaintenanceEntries.filter { m ->
        m.id != oilChange.id &&
            m.type != MaintenanceCategory.OIL_CHANGE &&
            if (oilChange.mileage > 0 && m.mileage > 0) {
                m.mileage <= oilChange.mileage && (prevOil == null || prevOil.mileage <= 0 || m.mileage > prevOil.mileage)
            } else {
                m.date <= oilChange.date && (prevOil == null || m.date > prevOil.date)
            }
    }

    val distance = if (prevOil != null && oilChange.mileage > 0 && prevOil.mileage > 0 && oilChange.mileage > prevOil.mileage) {
        oilChange.mileage - prevOil.mileage
    } else null

    val durationDays = if (prevOil != null && oilChange.date > prevOil.date) {
        ((oilChange.date - prevOil.date) / 86_400_000L).toInt().coerceAtLeast(1)
    } else null

    return buildComputedOilCycle(
        prevOil = prevOil,
        distance = distance,
        durationDays = durationDays,
        oilCost = oilChange.cost,
        fuelInCycle = fuelInCycle,
        servicesInCycle = servicesInCycle
    )
}

internal fun computeCurrentOilCycle(
    currentMileage: Double,
    allFuelEntries: List<FuelEntry>,
    allMaintenanceEntries: List<MaintenanceEntry>,
    nowMillis: Long = System.currentTimeMillis()
): ComputedOilCycle {
    val oilChanges = allMaintenanceEntries.filter { it.type == MaintenanceCategory.OIL_CHANGE }
    val withMileage = oilChanges.filter { it.mileage > 0 }
    val prevOil = if (withMileage.isNotEmpty()) {
        withMileage.maxWithOrNull(compareBy<MaintenanceEntry> { it.mileage }.thenBy { it.date })
    } else {
        oilChanges.maxByOrNull { it.date }
    }

    val fuelInCycle = if (prevOil != null) {
        allFuelEntries.filter { f ->
            if (prevOil.mileage > 0 && f.mileage > 0) f.mileage > prevOil.mileage
            else f.date > prevOil.date
        }
    } else {
        allFuelEntries
    }

    val servicesInCycle = if (prevOil != null) {
        allMaintenanceEntries.filter { m ->
            m.id != prevOil.id &&
                m.type != MaintenanceCategory.OIL_CHANGE &&
                if (prevOil.mileage > 0 && m.mileage > 0) m.mileage > prevOil.mileage
                else m.date > prevOil.date
        }
    } else {
        allMaintenanceEntries.filter { it.type != MaintenanceCategory.OIL_CHANGE }
    }

    val endMileage = maxOf(
        currentMileage,
        fuelInCycle.maxOfOrNull { it.mileage } ?: 0.0,
        servicesInCycle.maxOfOrNull { it.mileage } ?: 0.0
    )
    val distance = if (prevOil != null && prevOil.mileage > 0) {
        (endMileage - prevOil.mileage).coerceAtLeast(0.0)
    } else null

    val durationDays = if (prevOil != null && nowMillis >= prevOil.date) {
        ((nowMillis - prevOil.date) / 86_400_000L).toInt().coerceAtLeast(1)
    } else null

    return buildComputedOilCycle(
        prevOil = prevOil,
        distance = distance,
        durationDays = durationDays,
        oilCost = 0.0,
        fuelInCycle = fuelInCycle,
        servicesInCycle = servicesInCycle
    )
}

internal fun shareOilCycleText(
    context: android.content.Context,
    oilChange: MaintenanceEntry?,
    vehicleName: String,
    plate: String,
    cycle: ComputedOilCycle
) {
    val label = if (vehicleName.isNotBlank()) "$vehicleName ($plate)" else plate
    val sb = StringBuilder()
    if (oilChange != null) {
        sb.appendLine("Oil Cycle Report — $label")
        if (cycle.prevOil != null && cycle.prevOil.mileage > 0 && oilChange.mileage > 0) {
            sb.appendLine("Range: %,.0f → %,.0f km".format(cycle.prevOil.mileage, oilChange.mileage))
        }
    } else {
        sb.appendLine("Current Oil Cycle (In Progress) — $label")
        if (cycle.prevOil != null && cycle.prevOil.mileage > 0) {
            sb.appendLine("Started at: %,.0f km".format(cycle.prevOil.mileage))
        }
    }
    cycle.distanceKm?.let { sb.appendLine("Distance: %,.0f km".format(it)) }
    cycle.durationDays?.let { d ->
        val pace = cycle.kmPerDay?.let { " (~%,.0f km/day)".format(it) }.orEmpty()
        sb.appendLine("Duration: $d days$pace")
    }
    if (cycle.totalLiters > 0) sb.appendLine("Fuel used: %,.1f L".format(cycle.totalLiters))
    cycle.avgKmPerLiter?.let { sb.appendLine("Avg mileage: %.1f km/L".format(it)) }
    if (cycle.totalCycleCost > 0) sb.appendLine("Total cycle cost: Rs. %,.0f".format(cycle.totalCycleCost))
    cycle.costPerKm?.let { sb.appendLine("Cost/km: Rs. %,.2f/km".format(it)) }
    if (cycle.citiesWithCounts.isNotEmpty()) {
        sb.appendLine("Cities: " + cycle.citiesWithCounts.joinToString(", ") { "${it.first} (${it.second})" })
    }
    if (cycle.groupedTrips.isNotEmpty()) {
        sb.appendLine("Trips:")
        cycle.groupedTrips.forEach { g ->
            val via = g.trip.tripVia?.takeIf { it.isNotBlank() }?.let { " via $it" }.orEmpty()
            val cnt = if (g.count > 1) " (${g.count}×)" else ""
            val arrow = if (g.trip.isRoundTrip == true) "⇄" else "→"
            val rtTag = if (g.trip.isRoundTrip == true) " (round trip)" else ""
            sb.appendLine("• ${g.trip.tripFrom} $arrow ${g.trip.tripTo}$via — ${"%,.1f".format(g.trip.tripKm)} km$rtTag$cnt")
        }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Oil Cycle Report — $label")
        putExtra(Intent.EXTRA_TEXT, sb.toString().trim())
    }
    context.startActivity(Intent.createChooser(intent, "Share Oil Cycle Report"))
}

@Composable
internal fun OilCycleSummaryCard(
    oilChange: MaintenanceEntry,
    vehicleName: String,
    plate: String,
    oilInterval: Double,
    allFuelEntries: List<FuelEntry>,
    allMaintenanceEntries: List<MaintenanceEntry>,
    onOpenDetail: (() -> Unit)? = null
) {
    val dateFormatter = remember { SimpleDateFormat("dd MMM", Locale.getDefault()) }
    var showTimeline by remember(oilChange.id) { mutableStateOf(false) }

    val cycle = remember(oilChange, allFuelEntries, allMaintenanceEntries) {
        computeOilCycle(oilChange, allFuelEntries, allMaintenanceEntries)
    }
    val previousCycle = remember(cycle.prevOil, allFuelEntries, allMaintenanceEntries) {
        cycle.prevOil?.let { computeOilCycle(it, allFuelEntries, allMaintenanceEntries) }
    }

    if (cycle.distanceKm == null && cycle.totalLiters <= 0 && cycle.groupedTrips.isEmpty() && cycle.serviceCount == 0) {
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Cycle overview & target comparison card
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text(
                        "Oil cycle report",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val subtitleParts = buildList {
                        if (cycle.prevOil != null && cycle.prevOil.mileage > 0 && oilChange.mileage > 0) {
                            add("%,.0f → %,.0f km".format(cycle.prevOil.mileage, oilChange.mileage))
                        }
                        cycle.durationDays?.let { add("$it days") }
                        cycle.kmPerDay?.let { add("~%,.0f km/day".format(it)) }
                    }
                    if (subtitleParts.isNotEmpty()) {
                        Text(
                            subtitleParts.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (onOpenDetail != null) {
                    Button(
                        onClick = onOpenDetail,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF152A43),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Outlined.Hub, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open full detail", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.Outlined.ChevronRight, null, modifier = Modifier.size(18.dp))
                    }
                }

                // Target interval status bar
                if (cycle.distanceKm != null && oilInterval > 0) {
                    val delta = cycle.distanceKm - oilInterval
                    val overTarget = delta > 0
                    val statusTint = if (overTarget) iOSOrange else iOSGreen
                    val statusText = if (overTarget) {
                        "+%,.0f km past %,.0f km target".format(delta, oilInterval)
                    } else {
                        "Within %,.0f km target (%,.0f km)".format(oilInterval, cycle.distanceKm)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = statusTint.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    statusText,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = statusTint
                                )
                            }
                        }
                        val fraction = (cycle.distanceKm / oilInterval).coerceIn(0.0, 1.0).toFloat()
                        Box(
                            Modifier.fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                Modifier.fillMaxWidth(fraction)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(50))
                                    .background(statusTint)
                            )
                        }
                    }
                }

                HorizontalDivider()

                // Key stats grid (2x2) with comparison deltas vs previous oil cycle
                val kmLDelta = if (cycle.avgKmPerLiter != null && previousCycle?.avgKmPerLiter != null && previousCycle.avgKmPerLiter > 0) {
                    cycle.avgKmPerLiter - previousCycle.avgKmPerLiter
                } else null
                val costKmDelta = if (cycle.costPerKm != null && previousCycle?.costPerKm != null && previousCycle.costPerKm > 0) {
                    cycle.costPerKm - previousCycle.costPerKm
                } else null

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    cycle.distanceKm?.let {
                        CycleStatTile("Distance", "%,.0f km".format(it), null, null, Modifier.weight(1f))
                    }
                    cycle.avgKmPerLiter?.let {
                        val deltaText = kmLDelta?.takeIf { d -> abs(d) >= 0.1 }?.let { d ->
                            if (d > 0) "+%.1f vs prev".format(d) else "%.1f vs prev".format(d)
                        }
                        val deltaColor = if ((kmLDelta ?: 0.0) >= 0) iOSGreen else iOSOrange
                        CycleStatTile("Avg mileage", "%.1f km/L".format(it), deltaText, deltaColor, Modifier.weight(1f))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (cycle.totalCycleCost > 0) {
                        CycleStatTile("Total cycle cost", "Rs. %,.0f".format(cycle.totalCycleCost), null, null, Modifier.weight(1f))
                    }
                    cycle.costPerKm?.let {
                        val deltaText = costKmDelta?.takeIf { d -> abs(d) >= 0.2 }?.let { d ->
                            if (d > 0) "+%.1f vs prev".format(d) else "%.1f vs prev".format(d)
                        }
                        val deltaColor = if ((costKmDelta ?: 0.0) <= 0) iOSGreen else iOSOrange
                        CycleStatTile("True cost/km", "Rs. %,.1f".format(it), deltaText, deltaColor, Modifier.weight(1f))
                    }
                }

                // Stacked cost split bar: Fuel / Services / Oil
                if (cycle.totalCycleCost > 0) {
                    val fuelShare = (cycle.totalFuelCost / cycle.totalCycleCost).toFloat().coerceIn(0f, 1f)
                    val serviceShare = (cycle.servicesCost / cycle.totalCycleCost).toFloat().coerceIn(0f, 1f)
                    val oilShare = (cycle.oilCost / cycle.totalCycleCost).toFloat().coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier.fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            if (fuelShare > 0f) Box(Modifier.weight(fuelShare).fillMaxHeight().background(iOSBlue))
                            if (serviceShare > 0f) Box(Modifier.weight(serviceShare).fillMaxHeight().background(iOSPurple))
                            if (oilShare > 0f) Box(Modifier.weight(oilShare).fillMaxHeight().background(iOSOrange))
                        }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (cycle.totalFuelCost > 0) SplitLegend("Fuel", "Rs. %,.0f".format(cycle.totalFuelCost), iOSBlue)
                            if (cycle.servicesCost > 0) SplitLegend("Services (${cycle.serviceCount})", "Rs. %,.0f".format(cycle.servicesCost), iOSPurple)
                            if (cycle.oilCost > 0) SplitLegend("Oil", "Rs. %,.0f".format(cycle.oilCost), iOSOrange)
                        }
                    }
                }
            }
        }

        // 2. Motorway vs non-motorway & route highlights card
        if (cycle.loggedTripKm > 0 || cycle.citiesWithCounts.isNotEmpty() || cycle.timelineEvents.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (cycle.loggedTripKm > 0) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "ROUTE BREAKDOWN",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val coverageText = cycle.distanceKm?.takeIf { it > 0 }?.let { dist ->
                                    "%,.0f / %,.0f km logged".format(cycle.loggedTripKm, dist)
                                } ?: "%,.0f km logged".format(cycle.loggedTripKm)
                                Text(
                                    coverageText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (cycle.motorwayKm > 0 || cycle.nonMotorwayKm > 0) {
                                val mwShare = (cycle.motorwayKm / cycle.loggedTripKm).toFloat().coerceIn(0f, 1f)
                                Row(
                                    Modifier.fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    if (mwShare > 0f) Box(Modifier.weight(mwShare).fillMaxHeight().background(iOSOrange))
                                    if (mwShare < 1f) Box(Modifier.weight(1f - mwShare).fillMaxHeight().background(iOSGreen))
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    SplitLegend("Motorway trips", "%,.0f km".format(cycle.motorwayKm), iOSOrange)
                                    SplitLegend("Other / unknown", "%,.0f km".format(cycle.nonMotorwayKm), iOSGreen)
                                }
                            }
                            cycle.longestTrip?.let { longest ->
                                val arrow = if (longest.isRoundTrip == true) "⇄" else "→"
                                val rtTag = if (longest.isRoundTrip == true) " · round trip" else ""
                                Text(
                                    "Longest trip: ${longest.tripFrom} $arrow ${longest.tripTo} (${"%,.1f".format(longest.tripKm)} km$rtTag)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Cities visited ranked by frequency
                    if (cycle.citiesWithCounts.isNotEmpty()) {
                        if (cycle.loggedTripKm > 0) HorizontalDivider()
                        Text(
                            "CITIES VISITED (${cycle.citiesWithCounts.size})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            cycle.citiesWithCounts.forEach { (city, count) ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                ) {
                                    Text(
                                        if (count > 1) "$city · $count" else city,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Trips & Services: Grouped vs Timeline toggle
                    if (cycle.timelineEvents.isNotEmpty()) {
                        HorizontalDivider()
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                if (showTimeline) "CYCLE TIMELINE" else "TOP ROUTES",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            CategoryFilterChip(
                                label = "Grouped",
                                selected = !showTimeline,
                                onClick = { showTimeline = false }
                            )
                            CategoryFilterChip(
                                label = "Timeline",
                                selected = showTimeline,
                                onClick = { showTimeline = true }
                            )
                        }

                        if (!showTimeline) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                cycle.groupedTrips.forEach { group ->
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                            val arrow = if (group.trip.isRoundTrip == true) "⇄" else "→"
                                            Text(
                                                "${group.trip.tripFrom} $arrow ${group.trip.tripTo}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            group.trip.tripVia?.takeIf { it.isNotBlank() }?.let { via ->
                                                Text(
                                                    "via $via",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                "%,.1f km".format(group.totalKm),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isMotorwayTrip(group.trip)) iOSOrange else iOSGreen
                                            )
                                            if (group.count > 1) {
                                                Text(
                                                    "${group.count}× trips",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                cycle.timelineEvents.forEach { event ->
                                    when (event) {
                                        is CycleTimelineEvent.TripEvent -> {
                                            val trip = event.trip
                                            val kmL = if (event.entry.countsAsFullTank() && trip.tripKm > 0 && event.entry.liters > 0) {
                                                "%.1f km/L".format(trip.tripKm / event.entry.liters)
                                            } else null
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Route,
                                                    contentDescription = null,
                                                    tint = if (isMotorwayTrip(trip)) iOSOrange else iOSGreen,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                                    val arrow = if (trip.isRoundTrip == true) "⇄" else "→"
                                                    Text(
                                                        "${trip.tripFrom} $arrow ${trip.tripTo}",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    val meta = buildList {
                                                        add(dateFormatter.format(Date(event.date)))
                                                        trip.tripVia?.takeIf { it.isNotBlank() }?.let { add("via $it") }
                                                    }.joinToString(" · ")
                                                    Text(
                                                        meta,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Column(horizontalAlignment = Alignment.End) {
                                                    Text(
                                                        "%,.1f km".format(trip.tripKm),
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    kmL?.let {
                                                        Text(
                                                            it,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        is CycleTimelineEvent.ServiceEvent -> {
                                            val s = event.entry
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Build,
                                                    contentDescription = null,
                                                    tint = iOSPurple,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                                    Text(
                                                        s.description.ifBlank { MaintenanceCategory.label(s.type) },
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        "${dateFormatter.format(Date(event.date))} · ${MaintenanceCategory.label(s.type)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Text(
                                                    "Rs. %,.0f".format(s.cost),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = iOSPurple
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            "No trips with routes were logged during this oil cycle.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CycleStatTile(
    label: String,
    value: String,
    delta: String?,
    deltaColor: Color?,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            if (delta != null && deltaColor != null) {
                Text(
                    delta,
                    style = MaterialTheme.typography.labelSmall,
                    color = deltaColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun SplitLegend(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(8.dp)
                .clip(RoundedCornerShape(50))
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            "$label: $value",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
