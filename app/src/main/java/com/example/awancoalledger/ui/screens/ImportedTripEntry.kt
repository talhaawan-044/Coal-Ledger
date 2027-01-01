package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.TwoWheeler
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.awancoalledger.viewmodel.LedgerViewModelFactory
import com.example.awancoalledger.viewmodel.features.VehicleViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportedTripEntry(route: ImportDraft, factory: LedgerViewModelFactory, onClose: () -> Unit) {
    val vm: VehicleViewModel = viewModel(key = "importVehicle", factory = factory)
    val vehicles by vm.allVehicles.collectAsState()
    val matching = vehicles.filter { it.type == route.vehicle }
    var chosen by remember { mutableStateOf<Int?>(null) }
    val vehicle = matching.firstOrNull { it.id == chosen }
    if (vehicle == null) {
        val haptics = LocalHapticFeedback.current
        val colors = MaterialTheme.colorScheme
        val vehicleLabel = route.vehicle.lowercase(Locale.US).replaceFirstChar { it.uppercase() }
        val vehicleIcon = when (route.vehicle) {
            "TRUCK" -> Icons.Outlined.LocalShipping
            "BIKE" -> Icons.Outlined.TwoWheeler
            else -> Icons.Outlined.DirectionsCar
        }
        val routePreview = remember(route.stops, route.estimate) {
            val path = route.stops.joinToString(" → ") { it.name.ifBlank { it.coordinates } }
            val km = route.route()?.totalKm?.let { "${formatTripKm(it)} km" }
            listOfNotNull(path.takeIf { it.isNotBlank() }, km).joinToString(" · ")
        }

        ModalBottomSheet(
            onDismissRequest = onClose,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IosIconBadge(vehicleIcon, colors.primary)
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Choose a $vehicleLabel",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = routePreview.ifBlank { "Select the vehicle for this imported trip" },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (matching.isEmpty()) {
                    Surface(shape = RouteCardShape, color = colors.surface) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IosIconBadge(vehicleIcon, colors.onSurfaceVariant)
                            Text(
                                text = "No ${vehicleLabel.lowercase(Locale.US)} vehicles yet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Add a ${vehicleLabel.lowercase(Locale.US)} in the Vehicles tab first. Your draft is safely stored under Import Route.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                            Spacer(Modifier.size(2.dp))
                            Button(
                                onClick = onClose,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                                shape = RoutePillShape
                            ) {
                                Text("Got it", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                } else {
                    Surface(shape = RouteCardShape, color = colors.surface) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            matching.forEachIndexed { index, item ->
                                if (index > 0) IosFormDivider(60.dp)
                                val odometer = if (item.currentMileage > 0) {
                                    "Odometer %,.0f km".format(item.currentMileage)
                                } else {
                                    "Odometer not set"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 64.dp)
                                        .clickable(role = Role.Button) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            vm.selectVehicle(item.id)
                                            chosen = item.id
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    IosIconBadge(vehicleIcon, colors.primary)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.plateNumber} · $odometer",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }
    val previous by vm.allFuelEntries.collectAsState()
    val average by vm.recentAvgKmPerLiter.collectAsState()
    val price by vm.lastFuelPricePerLiter.collectAsState()
    LogEntryModal(
        previous = previous.filter { it.vehicleId == vehicle.id },
        initialTab = 0,
        plate = vehicle.plateNumber,
        vehicleType = vehicle.type,
        currentOdometer = vehicle.currentMileage,
        avgKmPerLiter = average,
        lastFuelPrice = price,
        importedRoute = route,
        onDismiss = onClose,
        onAddFuel = vm::addFuelEntry,
        onAddService = vm::addMaintenanceEntry,
        onUpdateFuel = vm::updateFuelEntry,
        onUpdateService = vm::updateMaintenanceEntry
    )
}
