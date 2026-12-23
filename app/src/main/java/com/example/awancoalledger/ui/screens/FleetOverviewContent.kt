package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.ui.theme.*
import com.example.awancoalledger.viewmodel.features.TimeFilter
import com.example.awancoalledger.viewmodel.features.VehicleFleetSummary
import com.example.awancoalledger.viewmodel.features.documentExpiryAlerts


@Composable
internal fun FleetOverviewContent(
        summaries: List<VehicleFleetSummary>,
        selectedTimeFilter: TimeFilter,
        onSelectFilter: (TimeFilter) -> Unit,
        onSelectVehicle: (Int) -> Unit
) {
    val totalFuel = summaries.sumOf { it.fuelCost }
    val totalMaint = summaries.sumOf { it.maintenanceCost }
    val totalSpend = totalFuel + totalMaint
    val totalLiters = summaries.sumOf { it.liters }
    val totalDistance = summaries.sumOf { it.distanceKm }
    val overdueCount = summaries.count { it.hasOilSchedule && it.kmsRemainingForOilChange < 0 }
    val dueSoonCount =
            summaries.count {
                it.hasOilSchedule && it.kmsRemainingForOilChange >= 0 && it.kmsRemainingForOilChange < 500
            }
    val docExpiringVehicles =
            summaries.count { it.vehicle.documentExpiryAlerts().isNotEmpty() }

    Column(
            Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
                Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF152A43))
                        .border(
                                BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                RoundedCornerShape(24.dp)
                        )
                        .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                        Modifier.size(40.dp)
                                .background(
                                        Color.White.copy(alpha = 0.14f),
                                        RoundedCornerShape(12.dp)
                                ),
                        contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.GridView, null, tint = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                            "Fleet overview",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                    )
                    Text(
                            "${summaries.size} vehicles",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCBD9EB)
                    )
                }
                GaragePeriodPicker(
                        selected = selectedTimeFilter,
                        onSelect = onSelectFilter,
                        contentColor = Color.White
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                    "Total fleet spend",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFCBD9EB)
            )
            Text(
                    "Rs. %,.2f".format(totalSpend),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
            )
            if (overdueCount > 0 || dueSoonCount > 0 || docExpiringVehicles > 0) {
                Spacer(Modifier.height(10.dp))
                Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (overdueCount > 0) {
                        Surface(
                                shape = RoundedCornerShape(50),
                                color = iOSRed.copy(alpha = 0.25f)
                        ) {
                            Text(
                                    "$overdueCount oil overdue",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (dueSoonCount > 0) {
                        Surface(
                                shape = RoundedCornerShape(50),
                                color = iOSOrange.copy(alpha = 0.28f)
                        ) {
                            Text(
                                    "$dueSoonCount due soon",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (docExpiringVehicles > 0) {
                        Surface(
                                shape = RoundedCornerShape(50),
                                color = iOSOrange.copy(alpha = 0.28f)
                        ) {
                            Text(
                                    "$docExpiringVehicles doc expiring",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                        "Breakdown",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 10.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GarageCost("Fuel", totalFuel, Icons.Outlined.LocalGasStation, iOSBlue, Modifier.weight(1f))
                    GarageCost("Maintenance", totalMaint, Icons.Outlined.Build, iOSOrange, Modifier.weight(1f))
                }
                if (totalSpend > 0) {
                    val fuelShare = (totalFuel / totalSpend).toFloat().coerceIn(0f, 1f)
                    Spacer(Modifier.height(10.dp))
                    Row(
                            Modifier.fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        if (fuelShare > 0f) {
                            Box(Modifier.weight(fuelShare).fillMaxHeight().background(iOSBlue))
                        }
                        if (fuelShare < 1f) {
                            Box(Modifier.weight(1f - fuelShare).fillMaxHeight().background(iOSOrange))
                        }
                    }
                }
                if (totalLiters > 0 || totalDistance > 0) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (totalLiters > 0) {
                            Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.background
                            ) {
                                Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(
                                            "Total liters",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                            "%,.1f L".format(totalLiters),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        if (totalDistance > 0) {
                            Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.background
                            ) {
                                Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(
                                            "Total distance",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                            "%,.0f km".format(totalDistance),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Text(
                "VEHICLES",
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
        )

        summaries.forEach { summary ->
            val v = summary.vehicle
            val oilStatus =
                    when {
                        !summary.hasOilSchedule -> null
                        summary.kmsRemainingForOilChange < 0 -> "Oil overdue" to iOSRed
                        summary.kmsRemainingForOilChange == 0.0 -> "Oil due now" to iOSOrange
                        summary.kmsRemainingForOilChange < 500 -> "Oil due soon" to iOSOrange
                        else -> "Oil OK" to iOSGreen
                    }
            Surface(
                    onClick = { onSelectVehicle(v.id) },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                                Modifier.size(40.dp)
                                        .background(
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                                RoundedCornerShape(12.dp)
                                        ),
                                contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                    vehicleTypeIcon(v.type),
                                    null,
                                    tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(v.name, fontWeight = FontWeight.SemiBold)
                                if (v.isPrimary) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                            "Primary",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                    "${v.plateNumber} · ${"%,.0f".format(v.currentMileage)} km",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Rs. %,.0f".format(summary.totalCost), fontWeight = FontWeight.Bold)
                            oilStatus?.let { (label, tint) ->
                                Text(
                                        label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tint,
                                        fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    if (summary.avgKmPerLiter > 0 || summary.costPerKm > 0 || summary.liters > 0) {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(8.dp))
                        Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (summary.avgKmPerLiter > 0) {
                                Text(
                                        "%.1f km/L".format(summary.avgKmPerLiter),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (summary.costPerKm > 0) {
                                Text(
                                        "Rs. %,.1f/km".format(summary.costPerKm),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (summary.liters > 0) {
                                Text(
                                        "%,.1f L".format(summary.liters),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
