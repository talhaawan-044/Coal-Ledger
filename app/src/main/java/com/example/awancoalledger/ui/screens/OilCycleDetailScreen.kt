package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.data.MaintenanceEntry
import com.example.awancoalledger.data.countsAsFullTank
import com.example.awancoalledger.ui.components.ScreenHeader
import com.example.awancoalledger.ui.theme.iOSBlue
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange
import com.example.awancoalledger.ui.theme.iOSPurple
import com.example.awancoalledger.viewmodel.features.MaintenanceCategory
import com.example.awancoalledger.viewmodel.features.VehicleViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private data class RouteEdgeLayout(
    val index: Int,
    val group: CycleRouteGroup,
    val start: Offset,
    val end: Offset,
    val control: Offset,
    val midPoint: Offset,
    val color: Color,
    val isMotorway: Boolean
)

private fun quadBezier(p0: Offset, p1: Offset, p2: Offset, t: Float): Offset {
    val u = 1f - t
    return Offset(
        x = u * u * p0.x + 2f * u * t * p1.x + t * t * p2.x,
        y = u * u * p0.y + 2f * u * t * p1.y + t * t * p2.y
    )
}

@Composable
fun OilCycleDetailScreen(
    viewModel: VehicleViewModel,
    oilChangeId: Int,
    onNavigateBack: () -> Unit,
    onLogOilChange: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    val vehicle by viewModel.selectedVehicle.collectAsState()
    val oilInterval by viewModel.oilChangeInterval.collectAsState()
    val kmsRemaining by viewModel.kmsRemainingForOilChange.collectAsState()
    val allFuelEntries by viewModel.allFuelEntries.collectAsState()
    val allMaintenanceEntries by viewModel.allMaintenanceEntries.collectAsState()

    LaunchedEffect(oilChangeId, vehicle) {
        if (vehicle == null) {
            viewModel.ensureVehicleSelectedForOilChange(oilChangeId)
        }
    }

    val isCurrentCycle = oilChangeId == CURRENT_OIL_CYCLE_ID
    val oilChange = remember(allMaintenanceEntries, oilChangeId, isCurrentCycle) {
        if (isCurrentCycle) null
        else allMaintenanceEntries.find { it.id == oilChangeId && it.type == MaintenanceCategory.OIL_CHANGE }
    }

    val cycle = remember(isCurrentCycle, oilChange, vehicle?.currentMileage, allFuelEntries, allMaintenanceEntries) {
        when {
            isCurrentCycle -> computeCurrentOilCycle(
                currentMileage = vehicle?.currentMileage ?: 0.0,
                allFuelEntries = allFuelEntries,
                allMaintenanceEntries = allMaintenanceEntries
            )
            oilChange != null -> computeOilCycle(oilChange, allFuelEntries, allMaintenanceEntries)
            else -> null
        }
    }
    val previousCycle = remember(cycle?.prevOil, allFuelEntries, allMaintenanceEntries) {
        cycle?.prevOil?.let { computeOilCycle(it, allFuelEntries, allMaintenanceEntries) }
    }

    var selectedEdgeIndex by remember(oilChangeId) { mutableStateOf<Int?>(null) }
    var selectedCityKey by remember(oilChangeId) { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().statusBarsPadding()) {
                ScreenHeader(
                    title = if (isCurrentCycle) "Current oil cycle" else "Oil cycle",
                    onBack = onNavigateBack,
                    actions = {
                        if (cycle != null && (isCurrentCycle || oilChange != null)) {
                            IconButton(
                                onClick = {
                                    shareOilCycleText(
                                        context = context,
                                        oilChange = oilChange,
                                        vehicleName = vehicle?.name.orEmpty(),
                                        plate = vehicle?.plateNumber.orEmpty(),
                                        cycle = cycle
                                    )
                                }
                            ) {
                                Icon(
                                    Icons.Outlined.Share,
                                    contentDescription = "Share summary",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                )
            }

            if (cycle == null || (!isCurrentCycle && oilChange == null)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Oil change entry not found.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Top hero card with oil change details (or live in-progress status)
                    item(key = "hero") {
                        OilDetailHeroCard(
                            oilChange = oilChange,
                            currentMileage = vehicle?.currentMileage ?: 0.0,
                            kmsRemaining = kmsRemaining,
                            vehicleName = vehicle?.name.orEmpty(),
                            plate = vehicle?.plateNumber.orEmpty(),
                            oilInterval = oilInterval,
                            cycle = cycle,
                            dateFormatter = dateFormatter,
                            onLogOilChange = if (isCurrentCycle) onLogOilChange else null
                        )
                    }

                    // 2. Key cycle stats + cost breakdown
                    item(key = "stats") {
                        OilCycleStatsCard(cycle = cycle, previousCycle = previousCycle)
                    }

                    // 3. Interactive connected city route map
                    if (cycle.groupedTrips.isNotEmpty()) {
                        item(key = "route_map") {
                            CityRouteNetworkCard(
                                cycle = cycle,
                                selectedEdgeIndex = selectedEdgeIndex,
                                selectedCityKey = selectedCityKey,
                                onSelectEdge = { idx ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedCityKey = null
                                    selectedEdgeIndex = if (selectedEdgeIndex == idx) null else idx
                                },
                                onSelectCity = { cityKey ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedEdgeIndex = null
                                    selectedCityKey = if (selectedCityKey == cityKey) null else cityKey
                                }
                            )
                        }

                        // 4. Details panel for tapped route line OR tapped city OR prompt
                        item(key = "selection_detail") {
                            val selectedGroup = selectedEdgeIndex?.let { cycle.groupedTrips.getOrNull(it) }
                            when {
                                selectedGroup != null -> {
                                    SelectedRouteDetailCard(
                                        group = selectedGroup,
                                        dateFormatter = dateFormatter,
                                        onClear = { selectedEdgeIndex = null }
                                    )
                                }
                                selectedCityKey != null -> {
                                    val matching = cycle.groupedTrips.filter { g ->
                                        g.trip.tripFrom.trim().equals(selectedCityKey, ignoreCase = true) ||
                                            g.trip.tripTo.trim().equals(selectedCityKey, ignoreCase = true)
                                    }
                                    val cityDisplay = cycle.citiesWithCounts
                                        .firstOrNull { it.first.equals(selectedCityKey, ignoreCase = true) }
                                        ?.first ?: selectedCityKey.orEmpty()
                                    SelectedCityTripsCard(
                                        city = cityDisplay,
                                        groups = matching,
                                        dateFormatter = dateFormatter,
                                        onClear = { selectedCityKey = null },
                                        onSelectGroup = { target ->
                                            val idx = cycle.groupedTrips.indexOf(target)
                                            if (idx >= 0) {
                                                selectedCityKey = null
                                                selectedEdgeIndex = idx
                                            }
                                        }
                                    )
                                }
                                else -> {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Outlined.TouchApp,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                "Tap any route line or city dot above to inspect its dates, fuel usage, and mileage.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item(key = "no_trips") {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Route,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        "No route map yet",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Log fuel entries with Trip details during this oil cycle to see cities connected on this map.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // 5. Services logged during this oil cycle
                    val serviceEvents = cycle.timelineEvents.filterIsInstance<CycleTimelineEvent.ServiceEvent>()
                    if (serviceEvents.isNotEmpty()) {
                        item(key = "services") {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        "SERVICES IN THIS CYCLE (${serviceEvents.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    serviceEvents.forEach { ev ->
                                        val s = ev.entry
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                Modifier.size(34.dp)
                                                    .background(iOSPurple.copy(alpha = 0.12f), RoundedCornerShape(10.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Build,
                                                    contentDescription = null,
                                                    tint = iOSPurple,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    s.description.ifBlank { MaintenanceCategory.label(s.type) },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    "${dateFormatter.format(Date(s.date))} · ${MaintenanceCategory.label(s.type)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                "Rs. %,.0f".format(s.cost),
                                                fontWeight = FontWeight.SemiBold,
                                                color = iOSPurple
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OilDetailHeroCard(
    oilChange: MaintenanceEntry?,
    currentMileage: Double,
    kmsRemaining: Double,
    vehicleName: String,
    plate: String,
    oilInterval: Double,
    cycle: ComputedOilCycle,
    dateFormatter: SimpleDateFormat,
    onLogOilChange: (() -> Unit)? = null
) {
    val isLive = oilChange == null
    val muted = Color(0xFFCBD9EB)
    val hasPrevOil = cycle.prevOil != null && cycle.prevOil.mileage > 0
    val liveAccent = when {
        !hasPrevOil || oilInterval <= 0 -> iOSBlue
        kmsRemaining < 0 -> Color(0xFFFF6961)
        kmsRemaining == 0.0 -> iOSOrange
        kmsRemaining < 500 -> iOSOrange
        else -> iOSGreen
    }
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF152A43))
            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)), RoundedCornerShape(24.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp)
                    .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.OilBarrel,
                    contentDescription = null,
                    tint = if (isLive) liveAccent else iOSOrange
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (isLive) "Current oil cycle"
                    else oilChange?.description?.ifBlank { "Oil Change" } ?: "Oil Change",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    if (isLive) {
                        listOfNotNull(
                            vehicleName.takeIf { it.isNotBlank() },
                            plate.takeIf { it.isNotBlank() },
                            if (cycle.prevOil != null) "since ${dateFormatter.format(Date(cycle.prevOil.date))}"
                            else "since first entry"
                        ).joinToString(" · ")
                    } else {
                        listOfNotNull(
                            vehicleName.takeIf { it.isNotBlank() },
                            plate.takeIf { it.isNotBlank() },
                            oilChange?.date?.let { dateFormatter.format(Date(it)) }
                        ).joinToString(" · ")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = muted
                )
            }
            if (isLive) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = liveAccent.copy(alpha = 0.2f)
                ) {
                    Text(
                        if (!hasPrevOil) "Tracking"
                        else if (kmsRemaining <= 0) "Due"
                        else "In progress",
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (isLive) "Current odometer" else "Oil change odometer",
                    style = MaterialTheme.typography.labelSmall,
                    color = muted
                )
                Text(
                    "%,.0f km".format(if (isLive) currentMileage else (oilChange?.mileage ?: 0.0)),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                val rangeNote = buildList {
                    if (cycle.prevOil != null && cycle.prevOil.mileage > 0) {
                        add("from %,.0f km".format(cycle.prevOil.mileage))
                    }
                    cycle.durationDays?.let { add("$it days") }
                    cycle.kmPerDay?.let { add("~%,.0f km/day".format(it)) }
                }.joinToString(" · ")
                if (rangeNote.isNotEmpty()) {
                    Text(rangeNote, style = MaterialTheme.typography.labelSmall, color = muted)
                }
            }
            if (!isLive && (oilChange?.cost ?: 0.0) > 0) {
                Column(horizontalAlignment = Alignment.End) {
                    Text("Oil cost", style = MaterialTheme.typography.labelSmall, color = muted)
                    Text(
                        "Rs. %,.0f".format(oilChange?.cost ?: 0.0),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        if (isLive && hasPrevOil && oilInterval > 0) {
            val driven = cycle.distanceKm ?: 0.0
            val overdue = kmsRemaining < 0
            val barColor = liveAccent
            val fraction = (driven / oilInterval).coerceIn(0.0, 1.0).toFloat()
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        when {
                            overdue -> "Overdue by %,.0f km".format(-kmsRemaining)
                            kmsRemaining == 0.0 -> "Oil change due now"
                            else -> "%,.0f km left until oil change".format(kmsRemaining)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        "%,.0f / %,.0f km".format(driven, oilInterval),
                        style = MaterialTheme.typography.labelSmall,
                        color = muted
                    )
                }
                Box(
                    Modifier.fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    if (fraction > 0f) {
                        Box(
                            Modifier.fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(barColor)
                        )
                    }
                }
            }
        } else if (!isLive && cycle.distanceKm != null && oilInterval > 0) {
            val delta = cycle.distanceKm - oilInterval
            val over = delta > 0
            val barColor = if (over) iOSOrange else iOSGreen
            val fraction = (cycle.distanceKm / oilInterval).coerceIn(0.0, 1.0).toFloat()
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        if (over) "+%,.0f km past %,.0f km target".format(delta, oilInterval)
                        else "Within %,.0f km target".format(oilInterval),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        "%,.0f km driven".format(cycle.distanceKm),
                        style = MaterialTheme.typography.labelSmall,
                        color = muted
                    )
                }
                Box(
                    Modifier.fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Box(
                        Modifier.fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(barColor)
                    )
                }
            }
        }

        if (isLive && onLogOilChange != null) {
            Button(
                onClick = onLogOilChange,
                modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color(0xFF163550)
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Log oil change",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun OilCycleStatsCard(
    cycle: ComputedOilCycle,
    previousCycle: ComputedOilCycle?
) {
    val kmLDelta = if (cycle.avgKmPerLiter != null && previousCycle?.avgKmPerLiter != null && previousCycle.avgKmPerLiter > 0) {
        cycle.avgKmPerLiter - previousCycle.avgKmPerLiter
    } else null
    val costKmDelta = if (cycle.costPerKm != null && previousCycle?.costPerKm != null && previousCycle.costPerKm > 0) {
        cycle.costPerKm - previousCycle.costPerKm
    } else null

    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CycleStatTile(
                    "Fuel used",
                    if (cycle.totalLiters > 0) "%,.1f L".format(cycle.totalLiters) else "—",
                    null,
                    null,
                    Modifier.weight(1f)
                )
                CycleStatTile(
                    "Avg mileage",
                    cycle.avgKmPerLiter?.let { "%.1f km/L".format(it) } ?: "—",
                    kmLDelta?.takeIf { abs(it) >= 0.1 }?.let { if (it > 0) "+%.1f vs prev".format(it) else "%.1f vs prev".format(it) },
                    if ((kmLDelta ?: 0.0) >= 0) iOSGreen else iOSOrange,
                    Modifier.weight(1f)
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CycleStatTile(
                    "Total cycle cost",
                    if (cycle.totalCycleCost > 0) "Rs. %,.0f".format(cycle.totalCycleCost) else "—",
                    null,
                    null,
                    Modifier.weight(1f)
                )
                CycleStatTile(
                    "True cost/km",
                    cycle.costPerKm?.let { "Rs. %,.1f".format(it) } ?: "—",
                    costKmDelta?.takeIf { abs(it) >= 0.2 }?.let { if (it > 0) "+%.1f vs prev".format(it) else "%.1f vs prev".format(it) },
                    if ((costKmDelta ?: 0.0) <= 0) iOSGreen else iOSOrange,
                    Modifier.weight(1f)
                )
            }
            if (cycle.totalCycleCost > 0) {
                val fuelShare = (cycle.totalFuelCost / cycle.totalCycleCost).toFloat().coerceIn(0f, 1f)
                val serviceShare = (cycle.servicesCost / cycle.totalCycleCost).toFloat().coerceIn(0f, 1f)
                val oilShare = (cycle.oilCost / cycle.totalCycleCost).toFloat().coerceIn(0f, 1f)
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

@Composable
private fun CityRouteNetworkCard(
    cycle: ComputedOilCycle,
    selectedEdgeIndex: Int?,
    selectedCityKey: String?,
    onSelectEdge: (Int) -> Unit,
    onSelectCity: (String) -> Unit
) {
    val cities = cycle.citiesWithCounts.map { it.first }
    val cityIndexMap = remember(cities) {
        cities.mapIndexed { idx, name -> name.lowercase(Locale.getDefault()) to idx }.toMap()
    }
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary
    val canvasHeightDp = when {
        cities.size <= 2 -> 185.dp
        cities.size <= 4 -> 270.dp
        else -> 320.dp
    }

    Surface(shape = RoundedCornerShape(20.dp), color = surfaceColor) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Route network",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${cities.size} cities · ${cycle.groupedTrips.size} route${if (cycle.groupedTrips.size == 1) "" else "s"} · %,.0f km logged"
                            .format(cycle.loggedTripKm),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selectedEdgeIndex != null || selectedCityKey != null) {
                    TextButton(
                        onClick = {
                            if (selectedEdgeIndex != null) onSelectEdge(selectedEdgeIndex)
                            else if (selectedCityKey != null) onSelectCity(selectedCityKey)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Reset", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Legend row
            val hasRoundTrip = remember(cycle.groupedTrips) {
                cycle.groupedTrips.any { it.trip.isRoundTrip == true }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SplitLegend("Motorway trips", "${cycle.motorwayKm.roundToInt()} km", iOSOrange)
                SplitLegend("Other / unknown", "${cycle.nonMotorwayKm.roundToInt()} km", iOSGreen)
                if (hasRoundTrip) {
                    Text(
                        "⇄ Two-way",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Interactive graph canvas with clickable curved lines & city nodes
            BoxWithConstraints(
                Modifier.fillMaxWidth()
                    .height(canvasHeightDp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.background)
            ) {
                val density = LocalDensity.current
                val widthPx = constraints.maxWidth.toFloat()
                val heightPx = constraints.maxHeight.toFloat()
                val padX = with(density) { 54.dp.toPx() }
                val padY = with(density) { 42.dp.toPx() }
                val curveStepPx = with(density) { 46.dp.toPx() }

                val nodePositions = remember(cities, widthPx, heightPx) {
                    val cx = widthPx / 2f
                    val cy = heightPx / 2f
                    val rx = ((widthPx - padX * 2f) / 2f).coerceAtLeast(40f)
                    val ry = ((heightPx - padY * 2f) / 2f).coerceAtLeast(30f)
                    when (cities.size) {
                        0 -> emptyList()
                        1 -> listOf(Offset(cx, cy))
                        2 -> listOf(Offset(padX, cy), Offset(widthPx - padX, cy))
                        else -> cities.indices.map { i ->
                            val angle = -PI / 2.0 + (2.0 * PI * i) / cities.size
                            Offset(
                                x = cx + (rx * cos(angle)).toFloat(),
                                y = cy + (ry * sin(angle)).toFloat()
                            )
                        }
                    }
                }

                // Group edges between same unordered city pair so multiple routes curve cleanly apart
                val edgeLayouts = remember(cycle.groupedTrips, nodePositions, cityIndexMap, curveStepPx) {
                    val pairCounts = mutableMapOf<String, MutableList<Int>>()
                    cycle.groupedTrips.forEachIndexed { idx, group ->
                        val a = cityIndexMap[group.trip.tripFrom.trim().lowercase(Locale.getDefault())] ?: 0
                        val b = cityIndexMap[group.trip.tripTo.trim().lowercase(Locale.getDefault())] ?: 0
                        val key = if (a <= b) "$a-$b" else "$b-$a"
                        pairCounts.getOrPut(key) { mutableListOf() }.add(idx)
                    }
                    cycle.groupedTrips.mapIndexed { idx, group ->
                        val a = cityIndexMap[group.trip.tripFrom.trim().lowercase(Locale.getDefault())] ?: 0
                        val b = cityIndexMap[group.trip.tripTo.trim().lowercase(Locale.getDefault())] ?: 0
                        val start = nodePositions.getOrElse(a) { Offset.Zero }
                        val end = nodePositions.getOrElse(b) { Offset.Zero }
                        val key = if (a <= b) "$a-$b" else "$b-$a"
                        val siblings = pairCounts[key].orEmpty()
                        val sibPos = siblings.indexOf(idx)
                        val sibCount = siblings.size

                        val mid = Offset((start.x + end.x) / 2f, (start.y + end.y) / 2f)
                        val dx = end.x - start.x
                        val dy = end.y - start.y
                        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                        val nx = -dy / len
                        val ny = dx / len
                        // Guarantee consistent normal direction regardless of A->B vs B->A
                        val dirSign = if (a <= b) 1f else -1f
                        val offsetFactor = if (sibCount == 1) 0f else (sibPos - (sibCount - 1) / 2f) * curveStepPx
                        val control = if (a == b) {
                            Offset(start.x, start.y - 36f)
                        } else {
                            Offset(mid.x + nx * dirSign * offsetFactor, mid.y + ny * dirSign * offsetFactor)
                        }
                        val curveMid = if (a == b) {
                            Offset(start.x, start.y - 28f)
                        } else {
                            quadBezier(start, control, end, 0.5f)
                        }
                        val mw = isMotorwayTrip(group.trip)
                        val edgeColor = when {
                            mw -> iOSOrange
                            !group.trip.tripVia.isNullOrBlank() -> iOSGreen
                            else -> iOSBlue
                        }
                        RouteEdgeLayout(idx, group, start, end, control, curveMid, edgeColor, mw)
                    }
                }

                // Draw curved lines & handle pinpoint taps on lines or nodes
                Canvas(
                    Modifier.fillMaxSize()
                        .pointerInput(edgeLayouts, nodePositions) {
                            detectTapGestures { tap ->
                                // First check city nodes
                                val hitNodeIdx = nodePositions.indexOfFirst {
                                    hypot((tap.x - it.x).toDouble(), (tap.y - it.y).toDouble()) <= 34.dp.toPx()
                                }
                                if (hitNodeIdx >= 0) {
                                    onSelectCity(cities[hitNodeIdx].lowercase(Locale.getDefault()))
                                    return@detectTapGestures
                                }
                                // Then check distance to sampled curve points on each route line
                                var bestIdx: Int? = null
                                var bestDist = 30.dp.toPx().toDouble()
                                edgeLayouts.forEach { edge ->
                                    for (s in 0..16) {
                                        val pt = quadBezier(edge.start, edge.control, edge.end, s / 16f)
                                        val d = hypot((tap.x - pt.x).toDouble(), (tap.y - pt.y).toDouble())
                                        if (d < bestDist) {
                                            bestDist = d
                                            bestIdx = edge.index
                                        }
                                    }
                                }
                                bestIdx?.let(onSelectEdge)
                            }
                        }
                ) {
                    edgeLayouts.forEach { edge ->
                        val isSelectedEdge = selectedEdgeIndex == edge.index
                        val touchesSelectedCity = selectedCityKey != null && (
                            edge.group.trip.tripFrom.trim().equals(selectedCityKey, ignoreCase = true) ||
                                edge.group.trip.tripTo.trim().equals(selectedCityKey, ignoreCase = true)
                            )
                        val active = when {
                            selectedEdgeIndex != null -> isSelectedEdge
                            selectedCityKey != null -> touchesSelectedCity
                            else -> true
                        }
                        val baseWidth = (2.5f + (edge.group.count - 1).coerceAtMost(3) * 1.1f).dp.toPx()
                        val strokeWidth = if (isSelectedEdge) baseWidth + 2.dp.toPx() else baseWidth
                        val alpha = if (active) 0.92f else 0.18f

                        val path = Path().apply {
                            moveTo(edge.start.x, edge.start.y)
                            quadraticTo(edge.control.x, edge.control.y, edge.end.x, edge.end.y)
                        }
                        drawPath(
                            path = path,
                            color = edge.color.copy(alpha = alpha),
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )

                        // Direction arrowheads: double-ended for round trips, single-ended for one-way
                        val isSameCity = edge.start == edge.end
                        if (!isSameCity) {
                            val arrowLen = 8.dp.toPx()
                            val arrowHalfWidth = 4.5.dp.toPx()
                            val arrowColor = edge.color.copy(alpha = alpha)

                            fun drawChevron(t: Float, pointForward: Boolean) {
                                val tip = quadBezier(edge.start, edge.control, edge.end, t)
                                val refT = if (pointForward) (t - 0.05f).coerceIn(0f, 1f) else (t + 0.05f).coerceIn(0f, 1f)
                                val ref = quadBezier(edge.start, edge.control, edge.end, refT)
                                val vx = tip.x - ref.x
                                val vy = tip.y - ref.y
                                val vLen = hypot(vx.toDouble(), vy.toDouble()).toFloat()
                                if (vLen < 0.5f) return
                                val ux = vx / vLen
                                val uy = vy / vLen
                                val px = -uy
                                val py = ux
                                val baseX = tip.x - ux * arrowLen
                                val baseY = tip.y - uy * arrowLen
                                val arrowPath = Path().apply {
                                    moveTo(baseX + px * arrowHalfWidth, baseY + py * arrowHalfWidth)
                                    lineTo(tip.x, tip.y)
                                    lineTo(baseX - px * arrowHalfWidth, baseY - py * arrowHalfWidth)
                                }
                                drawPath(
                                    path = arrowPath,
                                    color = arrowColor,
                                    style = Stroke(width = (strokeWidth * 0.78f).coerceAtLeast(2.dp.toPx()), cap = StrokeCap.Round)
                                )
                            }

                            drawChevron(t = 0.86f, pointForward = true)
                            if (edge.group.trip.isRoundTrip == true) {
                                drawChevron(t = 0.14f, pointForward = false)
                            }
                        }
                    }

                    nodePositions.forEachIndexed { idx, pos ->
                        val cityKey = cities[idx].lowercase(Locale.getDefault())
                        val isSelectedCity = selectedCityKey == cityKey
                        val connectedToEdge = selectedEdgeIndex?.let { sel ->
                            val g = cycle.groupedTrips.getOrNull(sel) ?: return@let false
                            g.trip.tripFrom.trim().equals(cityKey, ignoreCase = true) ||
                                g.trip.tripTo.trim().equals(cityKey, ignoreCase = true)
                        } ?: true
                        val nodeActive = when {
                            selectedCityKey != null -> isSelectedCity
                            selectedEdgeIndex != null -> connectedToEdge
                            else -> true
                        }
                        val nodeAlpha = if (nodeActive) 1f else 0.35f
                        drawCircle(
                            color = surfaceColor,
                            radius = (if (isSelectedCity) 12.dp else 9.dp).toPx(),
                            center = pos
                        )
                        drawCircle(
                            color = primary.copy(alpha = nodeAlpha),
                            radius = (if (isSelectedCity) 8.5.dp else 6.dp).toPx(),
                            center = pos
                        )
                    }
                }

                // Tappable distance pills placed on each route midpoint
                edgeLayouts.forEach { edge ->
                    val isSelectedEdge = selectedEdgeIndex == edge.index
                    val touchesSelectedCity = selectedCityKey != null && (
                        edge.group.trip.tripFrom.trim().equals(selectedCityKey, ignoreCase = true) ||
                            edge.group.trip.tripTo.trim().equals(selectedCityKey, ignoreCase = true)
                        )
                    val active = when {
                        selectedEdgeIndex != null -> isSelectedEdge
                        selectedCityKey != null -> touchesSelectedCity
                        else -> true
                    }
                    val rtPrefix = if (edge.group.trip.isRoundTrip == true) "⇄ " else ""
                    val kmText = if (edge.group.count > 1) {
                        "$rtPrefix%,.0f km · %d×".format(edge.group.trip.tripKm, edge.group.count)
                    } else {
                        "$rtPrefix%,.0f km".format(edge.group.trip.tripKm)
                    }
                    Box(
                        Modifier.offset {
                            IntOffset(
                                x = (edge.midPoint.x - 42.dp.toPx()).roundToInt(),
                                y = (edge.midPoint.y - 12.dp.toPx()).roundToInt()
                            )
                        }.widthIn(min = 84.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            onClick = { onSelectEdge(edge.index) },
                            shape = RoundedCornerShape(50),
                            color = if (isSelectedEdge) edge.color else surfaceColor,
                            border = BorderStroke(
                                1.dp,
                                if (active) edge.color.copy(alpha = 0.7f) else edge.color.copy(alpha = 0.2f)
                            )
                        ) {
                            Text(
                                kmText,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelectedEdge) Color.White else edge.color.copy(alpha = if (active) 1f else 0.35f),
                                maxLines = 1
                            )
                        }
                    }
                }

                // Crisp city labels positioned just outside each node
                val cy = heightPx / 2f
                nodePositions.forEachIndexed { idx, pos ->
                    val label = cities[idx]
                    val yOffsetPx = with(density) { (if (pos.y < cy - 10f) -32.dp else 16.dp).toPx() }
                    Box(
                        Modifier.offset {
                            IntOffset(
                                x = (pos.x - 48.dp.toPx()).roundToInt().coerceIn(4, (widthPx - 96.dp.toPx()).roundToInt().coerceAtLeast(4)),
                                y = (pos.y + yOffsetPx).roundToInt().coerceIn(4, (heightPx - 22.dp.toPx()).roundToInt().coerceAtLeast(4))
                            )
                        }.width(96.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            fontSize = 11.sp,
                            fontWeight = if (selectedCityKey == label.lowercase(Locale.getDefault())) FontWeight.Bold else FontWeight.SemiBold,
                            color = onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedRouteDetailCard(
    group: CycleRouteGroup,
    dateFormatter: SimpleDateFormat,
    onClear: () -> Unit
) {
    val mw = isMotorwayTrip(group.trip)
    val badgeColor = when {
        mw -> iOSOrange
        !group.trip.tripVia.isNullOrBlank() -> iOSGreen
        else -> iOSBlue
    }
    val fullTankEntries = group.entries.filter { it.countsAsFullTank() }
    val fullTankKm = fullTankEntries.sumOf { it.trip?.tripKm ?: 0.0 }
    val fullTankLiters = fullTankEntries.sumOf { it.liters }
    val fullTankCost = fullTankEntries.sumOf { it.amount }
    val avgKmL = if (fullTankLiters > 0 && fullTankKm > 0) fullTankKm / fullTankLiters else null
    val avgCostKm = if (fullTankCost > 0 && fullTankKm > 0) fullTankCost / fullTankKm else null

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val isRoundTrip = group.trip.isRoundTrip == true
                val arrow = if (isRoundTrip) "⇄" else "→"
                Column(Modifier.weight(1f)) {
                    Text(
                        "${group.trip.tripFrom} $arrow ${group.trip.tripTo}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (isRoundTrip) {
                        Text(
                            "Two-way: ${group.trip.tripFrom} → ${group.trip.tripTo} → ${group.trip.tripFrom}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isRoundTrip || !group.trip.tripVia.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isRoundTrip) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        "Round trip",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            group.trip.tripVia?.takeIf { it.isNotBlank() }?.let { via ->
                                Surface(shape = RoundedCornerShape(50), color = badgeColor.copy(alpha = 0.14f)) {
                                    Text(
                                        "via $via",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = badgeColor
                                    )
                                }
                            }
                        }
                    }
                }
                IconButton(onClick = onClear) {
                    Icon(Icons.Outlined.Close, "Close route detail", Modifier.size(18.dp))
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CycleStatTile("Trips", "${group.count}× (%,.1f km)".format(group.totalKm), null, null, Modifier.weight(1f))
                CycleStatTile("Fuel used", if (group.totalLiters > 0) "%,.1f L".format(group.totalLiters) else "—", null, null, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CycleStatTile("Avg mileage", avgKmL?.let { "%.1f km/L".format(it) } ?: "—", null, null, Modifier.weight(1f))
                CycleStatTile("Cost/km", avgCostKm?.let { "Rs. %,.1f".format(it) } ?: "—", null, null, Modifier.weight(1f))
            }

            HorizontalDivider()
            Text(
                "INDIVIDUAL TRIPS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            group.entries.forEach { entry ->
                val tripKm = entry.trip?.tripKm ?: 0.0
                val tripKmL = if (entry.countsAsFullTank() && tripKm > 0 && entry.liters > 0) "%.1f km/L".format(tripKm / entry.liters) else null
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            dateFormatter.format(Date(entry.date)),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        val meta = buildList {
                            add("%,.1f L".format(entry.liters))
                            if (entry.amount > 0) add("Rs. %,.0f".format(entry.amount))
                            if (entry.mileage > 0) add("%,.0f km odo".format(entry.mileage))
                        }.joinToString(" · ")
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        entry.note?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("%,.1f km".format(tripKm), fontWeight = FontWeight.SemiBold, color = badgeColor)
                        tripKmL?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedCityTripsCard(
    city: String,
    groups: List<CycleRouteGroup>,
    dateFormatter: SimpleDateFormat,
    onClear: () -> Unit,
    onSelectGroup: (CycleRouteGroup) -> Unit
) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Place, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Routes touching $city (${groups.size})",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onClear) {
                    Icon(Icons.Outlined.Close, "Clear city", Modifier.size(18.dp))
                }
            }
            groups.forEach { group ->
                val latestDate = group.entries.firstOrNull()?.date?.let { dateFormatter.format(Date(it)) }.orEmpty()
                Surface(
                    onClick = { onSelectGroup(group) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${group.trip.tripFrom} → ${group.trip.tripTo}", fontWeight = FontWeight.SemiBold)
                            val sub = buildList {
                                group.trip.tripVia?.takeIf { it.isNotBlank() }?.let { add("via $it") }
                                if (latestDate.isNotBlank()) add(latestDate)
                                if (group.count > 1) add("${group.count}×")
                            }.joinToString(" · ")
                            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("%,.1f km".format(group.trip.tripKm), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
