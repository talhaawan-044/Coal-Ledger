package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.awancoalledger.data.FuelEntry
import com.example.awancoalledger.data.MaintenanceEntry
import com.example.awancoalledger.data.countsAsFullTank
import com.example.awancoalledger.ui.theme.iOSGreen
import com.example.awancoalledger.ui.theme.iOSOrange
import com.example.awancoalledger.ui.theme.iOSRed
import com.example.awancoalledger.viewmodel.features.MaintenanceCategory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class LogDetails(entry: Any, dateFormatter: SimpleDateFormat, numberFormatter: java.text.NumberFormat) {
    val fuel = entry as? FuelEntry
    val service = entry as? MaintenanceEntry
    val title = when {
        fuel != null -> "Fuel refill"
        service?.type == MaintenanceCategory.OIL_CHANGE -> "Oil change"
        service != null -> MaintenanceCategory.label(service.type)
        else -> "Service"
    }
    val date = dateFormatter.format(Date(fuel?.date ?: requireNotNull(service).date))
    val cost = "Rs. %,.2f".format(fuel?.amount ?: requireNotNull(service).cost)
    val mileage = numberFormatter.format(fuel?.mileage ?: requireNotNull(service).mileage) + " km"
}

@Composable
private fun rememberLogDetails(entry: Any): LogDetails {
    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val numberFormatter = remember { java.text.NumberFormat.getNumberInstance() }
    return remember(entry, dateFormatter, numberFormatter) {
        LogDetails(entry, dateFormatter, numberFormatter)
    }
}

@Composable
internal fun CurrentOilCycleLogItem(
    currentMileage: Double,
    nextOilMileage: Double,
    kmsRemaining: Double,
    cycleCost: Double,
    isOverdue: Boolean,
    onClick: () -> Unit
) {
    val hasSchedule = nextOilMileage > 0
    val isDueNow = hasSchedule && kmsRemaining == 0.0
    val bgColor = when {
        isOverdue -> iOSRed
        isDueNow -> iOSOrange
        else -> iOSGreen
    }
    val fgColor = if (isOverdue || isDueNow) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(0xFF08240D)
    //val subColor = fgColor.copy(alpha = 0.82f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(42.dp).background(fgColor.copy(alpha = 0.14f), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.OilBarrel, contentDescription = null, tint = androidx.compose.ui.graphics.Color(0xFFFFFFFF))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Current oil cycle",
                fontWeight = FontWeight.Bold,
                color = androidx.compose.ui.graphics.Color(0xFFFFFFFF)
            )
            val subtitle = when {
                hasSchedule && kmsRemaining < 0 -> "Overdue by %,.0f km · due %,.0f km".format(-kmsRemaining, nextOilMileage)
                hasSchedule && kmsRemaining == 0.0 -> "Due now · %,.0f km".format(nextOilMileage)
                hasSchedule -> "%,.0f km left · due %,.0f km".format(kmsRemaining, nextOilMileage)
                else -> "In progress · tap to view trips"
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = androidx.compose.ui.graphics.Color(0xFFFFFFFF)
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                if (cycleCost > 0) "Rs. %,.0f".format(cycleCost) else "—",
                fontWeight = FontWeight.Bold,
                color = androidx.compose.ui.graphics.Color(0xFFFFFFFF)
            )
            Text(
                "%,.0f km".format(currentMileage),
                style = MaterialTheme.typography.bodySmall,
                color = androidx.compose.ui.graphics.Color(0xFFFFFFFF)
            )
        }
        Icon(Icons.Outlined.ChevronRight, "Open current oil cycle", tint = fgColor)
    }
}

@Composable
internal fun VehicleLogItem(entry: Any, onClick: () -> Unit) {
    val log = rememberLogDetails(entry)
    val colors = MaterialTheme.colorScheme
    val accent = if (log.fuel != null) colors.primary else iOSOrange
    Column(Modifier.fillMaxWidth().background(colors.surface).clickable(onClick = onClick).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(accent.copy(alpha = 0.12f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center) {
                Icon(if (log.fuel != null) Icons.Outlined.LocalGasStation else Icons.Outlined.Handyman, null, tint = accent)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        log.fuel?.let { "${it.liters} L" }
                            ?: log.service?.description?.takeIf { it.isNotBlank() }
                            ?: log.title,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (log.fuel != null && !log.fuel.countsAsFullTank()) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = iOSOrange.copy(alpha = 0.14f)
                        ) {
                            Text(
                                "Partial",
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = iOSOrange,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                val subtitle = when {
                    log.service != null && log.service.type != MaintenanceCategory.OIL_CHANGE && log.service.description.isNotBlank() ->
                        "${log.title} · ${log.date}"
                    else -> log.date
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                val entryNote = log.fuel?.note ?: log.service?.note
                if (!entryNote.isNullOrBlank()) {
                    Text(
                        entryNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(log.cost, fontWeight = FontWeight.Bold)
                Text(log.mileage, style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
            }
            Icon(Icons.Outlined.ChevronRight, "Preview", tint = colors.onSurfaceVariant)
        }
        log.fuel?.trip?.let { trip ->
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = colors.outlineVariant)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("${trip.tripFrom} → ${trip.tripTo}", style = MaterialTheme.typography.bodyMedium)
                    trip.tripVia?.takeIf { it.isNotBlank() }?.let { via ->
                        Text("via $via", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
                Text("${trip.tripKm} km", color = colors.primary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EntryPreview(
    entry: Any,
    plate: String,
    vehicleName: String = "",
    oilInterval: Double = 0.0,
    previousMileage: Double? = null,
    allFuelEntries: List<FuelEntry> = emptyList(),
    allMaintenanceEntries: List<MaintenanceEntry> = emptyList(),
    onOpenOilDetail: ((Int) -> Unit)? = null,
    onDismiss: () -> Unit,
    onEdit: () -> Unit
) {
    val log = rememberLogDetails(entry)
    val odoMileageStats = remember(log.fuel, allFuelEntries, previousMileage) {
        val fuel = log.fuel ?: return@remember null
        val prevPosOdo = previousMileage?.takeIf { it > 0 && fuel.mileage > it }
            ?: allFuelEntries
                .filter { it.id != fuel.id && it.mileage > 0 && it.mileage < fuel.mileage }
                .maxByOrNull { it.mileage }
                ?.mileage
        val odoDelta = prevPosOdo?.let { fuel.mileage - it }

        // Accurate full-tank mileage (combines any partial fills since the previous full tank)
        val fullTankStats: Triple<Double, Double, Double>? = if (fuel.countsAsFullTank() && fuel.mileage > 0) {
            val prevFull = allFuelEntries
                .filter { it.id != fuel.id && it.countsAsFullTank() && it.mileage > 0 && it.mileage <= fuel.mileage && (it.mileage < fuel.mileage || it.date <= fuel.date) }
                .maxWithOrNull(compareBy({ it.mileage }, { it.date }, { it.id }))
            if (prevFull != null) {
                val dist = fuel.mileage - prevFull.mileage
                val partials = allFuelEntries.filter {
                    it.id != fuel.id && it.id != prevFull.id && !it.countsAsFullTank() &&
                        it.mileage >= prevFull.mileage && it.mileage <= fuel.mileage &&
                        (it.mileage > prevFull.mileage || it.date >= prevFull.date) &&
                        (it.mileage < fuel.mileage || it.date <= fuel.date)
                }
                val totalLiters = partials.sumOf { it.liters } + fuel.liters
                val totalAmount = partials.sumOf { it.amount } + fuel.amount
                if (dist > 0 && totalLiters > 0) Triple(dist / totalLiters, dist, totalAmount) else null
            } else null
        } else null

        Pair(odoDelta, fullTankStats)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxWidth()
                .nestedScroll(BlockSheetDismissScroll)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (log.fuel != null) Icons.Outlined.LocalGasStation else Icons.Outlined.Handyman,
                    null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(log.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(plate, style = MaterialTheme.typography.bodyMedium)
                }
                Text(log.date, style = MaterialTheme.typography.labelLarge)
            }
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(log.cost, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                    log.fuel?.let { fuel ->
                        PreviewRow("Fuel", "${fuel.liters} L")
                        PreviewRow("Fill type", if (fuel.countsAsFullTank()) "Full tank" else "Partial fill")
                        if (fuel.liters > 0 && fuel.amount > 0) {
                            PreviewRow("Per liter", "Rs. %,.2f".format(fuel.amount / fuel.liters))
                        }
                        val fullTankStats = odoMileageStats?.second
                        if (fullTankStats != null && fullTankStats.first > 0) {
                            PreviewRow("Mileage", "%.1f km/L".format(fullTankStats.first))
                            if (fullTankStats.third > 0 && fullTankStats.second > 0) {
                                PreviewRow("Cost per km", "Rs. %,.2f/km".format(fullTankStats.third / fullTankStats.second))
                            }
                        }
                    }
                    log.service?.let { service ->
                        if (service.type != MaintenanceCategory.OIL_CHANGE) {
                            PreviewRow("Category", MaintenanceCategory.label(service.type))
                        }
                    }
                    PreviewRow("Odometer", log.mileage)
                    log.service?.description?.takeIf { it.isNotBlank() }?.let { PreviewRow("Details", it) }
                    (log.fuel?.note ?: log.service?.note)?.takeIf { it.isNotBlank() }?.let {
                        PreviewRow("Note", it)
                    }
                }
            }
            log.fuel?.trip?.let { trip ->
                val fuel = log.fuel
                val odoDelta = odoMileageStats?.first
                val tripKmPerLiter = if (fuel.countsAsFullTank() && trip.tripKm > 0 && fuel.liters > 0) trip.tripKm / fuel.liters else null
                val tripCostPerKm = if (fuel.countsAsFullTank() && trip.tripKm > 0 && fuel.amount > 0) fuel.amount / trip.tripKm else null
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PreviewRow("From", trip.tripFrom)
                        PreviewRow("To", trip.tripTo)
                        trip.tripVia?.takeIf { it.isNotBlank() }?.let { PreviewRow("Via", it) }
                        if (trip.isRoundTrip == true) {
                            PreviewRow("Trip type", "Round trip (×2)")
                        }
                        HorizontalDivider()
                        PreviewRow("Trip distance", "%,.1f km".format(trip.tripKm))
                        val source = when (trip.tripSource) {
                            "ROAD" -> "Road estimate"
                            "APPROXIMATE" -> "Rough estimate"
                            "MANUAL" -> "Manually entered"
                            "COPIED" -> "Past trip"
                            else -> null
                        }
                        if (source != null) PreviewRow("Distance source", source)
                        if (trip.tripSource == "ROAD" || trip.tripMotorway != null) {
                            PreviewRow("Motorway", when (trip.tripMotorway) {
                                true -> "Detected"
                                false -> "None detected"
                                null -> "Unknown"
                            })
                        }
                        if (trip.tripOdometerEstimated == true) PreviewRow("Odometer", "Calculated from trip")
                        trip.tripCosts?.let { costs ->
                            HorizontalDivider()
                            PreviewRow(if (costs.estimatedFuel) "Estimated fuel" else "Trip fuel", rupees(costs.fuel))
                            PreviewRow("Tolls", costs.tolls?.let(::rupees) ?: "Not entered")
                            PreviewRow("Driver allowance", rupees(costs.driver))
                            PreviewRow("Loading / unloading", rupees(costs.handling))
                            PreviewRow("Other fees", rupees(costs.other))
                            PreviewRow("Total transport", rupees(costs.total))
                            PreviewRow("Transport per km", rupees(costs.total / trip.tripKm))
                            costs.tonnes?.let { PreviewRow("Delivered", "${formatEditableNumber(it)} t") }
                            costs.costPerTonne?.let { PreviewRow("Per tonne", rupees(it)) }
                            costs.revenue?.let { PreviewRow("Freight revenue", rupees(it)) }
                            costs.profit?.let { PreviewRow("Profit / loss", rupees(it)) }
                            costs.margin?.let { PreviewRow("Margin", "%.1f%%".format(it)) }
                            HorizontalDivider()
                        }
                        if (tripKmPerLiter != null) {
                            PreviewRow("Trip mileage", "%.1f km/L".format(tripKmPerLiter))
                        }
                        if (tripCostPerKm != null) {
                            PreviewRow("Trip cost/km", "Rs. %,.2f/km".format(tripCostPerKm))
                        }
                        odoDelta?.let { delta ->
                            val diff = delta - trip.tripKm
                            PreviewRow("Odometer delta", "%,.0f km".format(delta))
                            val diffLabel = when {
                                kotlin.math.abs(diff) < 1.0 -> "Matches trip estimate"
                                diff > 0 -> "+%,.1f km over estimate".format(diff)
                                else -> "%,.1f km under estimate".format(kotlin.math.abs(diff))
                            }
                            PreviewRow("Difference", diffLabel)
                        }
                    }
                }
            }
            if (log.service?.type == MaintenanceCategory.OIL_CHANGE) {
                OilCycleSummaryCard(
                    oilChange = log.service,
                    vehicleName = vehicleName,
                    plate = plate,
                    oilInterval = oilInterval,
                    allFuelEntries = allFuelEntries,
                    allMaintenanceEntries = allMaintenanceEntries,
                    onOpenDetail = onOpenOilDetail?.let { open ->
                        {
                            onDismiss()
                            open(log.service.id)
                        }
                    }
                )
            }
            Button(onClick = onEdit, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Edit")
            }
        }
    }
}

@Composable
private fun PreviewRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(0.4f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.6f), fontWeight = FontWeight.Medium)
    }
}
