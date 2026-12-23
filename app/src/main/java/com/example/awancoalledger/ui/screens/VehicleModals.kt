package com.example.awancoalledger.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.data.FuelEntry
import com.example.awancoalledger.data.FuelTrip
import com.example.awancoalledger.data.MaintenanceEntry
import com.example.awancoalledger.data.Vehicle
import com.example.awancoalledger.data.countsAsFullTank
import com.example.awancoalledger.ui.components.DeleteConfirmationDialog
import com.example.awancoalledger.ui.components.IOSDatePickerSheet
import com.example.awancoalledger.ui.components.PremiumInput
import com.example.awancoalledger.ui.theme.ErrorRed
import com.example.awancoalledger.ui.theme.iOSOrange
import com.example.awancoalledger.viewmodel.features.MaintenanceCategory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Absorbs leftover vertical scroll/fling from inner scrollable sheet content so
 * scrolling back to the top never accidentally drags a ModalBottomSheet closed.
 * Users can still dismiss intentionally via the drag handle, Close button, tap outside, or Back.
 */
internal val BlockSheetDismissScroll = object : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
    ): Offset = Offset(0f, available.y)

    override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity
    ): Velocity = Velocity(0f, available.y)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddVehicleModal(
        defaultOilInterval: Double = 3000.0,
        onDismiss: () -> Unit,
        onAdd: (String, String, String, Double, Boolean, Double?, Long?, Long?, Long?, Long?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var plate by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("TRUCK") }
    var mileage by remember { mutableStateOf("") }
    var oilIntervalText by remember { mutableStateOf("") }
    var tokenTaxExpiry by remember { mutableStateOf<Long?>(null) }
    var fitnessExpiry by remember { mutableStateOf<Long?>(null) }
    var routePermitExpiry by remember { mutableStateOf<Long?>(null) }
    var insuranceExpiry by remember { mutableStateOf<Long?>(null) }
    var isPrimary by remember { mutableStateOf(false) }
    var attemptedSave by remember { mutableStateOf(false) }
    val parsedMileage =
            if (mileage.isBlank()) 0.0
            else parseFlexibleNumber(mileage)?.takeIf { it >= 0 }
    val parsedOilInterval =
            if (oilIntervalText.isBlank()) null
            else parseFlexibleNumber(oilIntervalText)?.takeIf { it > 0 }
    val invalidOilInterval = oilIntervalText.isNotBlank() && parsedOilInterval == null

    ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            dragHandle = { BottomSheetDefaults.DragHandle() },
            containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
                modifier = Modifier.fillMaxWidth().imePadding().padding(horizontal = 18.dp)
        ) {
            // iOS-style sheet header
            Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                        modifier = Modifier.size(40.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                ) {
                    Icon(
                            imageVector = vehicleTypeIcon(type),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                            "New Vehicle",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                    )
                    Text(
                            "Add a truck, car, or bike to Garage",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                        onClick = onDismiss,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                                Icons.Outlined.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column(
                    modifier =
                            Modifier.weight(1f, fill = false)
                                    .nestedScroll(BlockSheetDismissScroll)
                                    .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Vehicle type segmented control + identity card
                Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                                modifier = Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.background)
                                        .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                    Triple("TRUCK", "Truck", Icons.Outlined.LocalShipping),
                                    Triple("CAR", "Car", Icons.Outlined.DirectionsCar),
                                    Triple("BIKE", "Bike", Icons.Outlined.TwoWheeler)
                            ).forEach { (code, label, icon) ->
                                val selected = type == code
                                Surface(
                                        onClick = { type = code },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(11.dp),
                                        color =
                                                if (selected) MaterialTheme.colorScheme.surface
                                                else androidx.compose.ui.graphics.Color.Transparent,
                                        border =
                                                if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                                else null
                                ) {
                                    Row(
                                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint =
                                                        if (selected) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                                label,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color =
                                                        if (selected) MaterialTheme.colorScheme.onSurface
                                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text("Nickname (e.g. Blue Hino)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                isError = attemptedSave && name.isBlank(),
                                supportingText =
                                        if (attemptedSave && name.isBlank()) ({ Text("Enter a vehicle nickname.") })
                                        else null,
                                modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                                value = plate,
                                onValueChange = { plate = it },
                                label = { Text("Plate number") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                isError = attemptedSave && plate.isBlank(),
                                supportingText =
                                        if (attemptedSave && plate.isBlank()) ({ Text("Enter a plate number.") })
                                        else null,
                                modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Odometer & Service group
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                            "ODOMETER & SERVICE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface
                    ) {
                        Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            EntryNumberField(
                                    label = "Initial odometer (km)",
                                    value = mileage,
                                    onChange = { mileage = it },
                                    invalid = attemptedSave && parsedMileage == null,
                                    error = "Enter a valid odometer reading."
                            )
                            EntryNumberField(
                                    label = "Oil change interval (km, optional)",
                                    value = oilIntervalText,
                                    onChange = { oilIntervalText = it },
                                    invalid = attemptedSave && invalidOilInterval,
                                    error = "Enter a positive number of km."
                            )
                        }
                    }
                    Text(
                            "Leave oil interval blank to use the default (%,.0f km).".format(defaultOilInterval),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }

                // Primary vehicle toggle group
                Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                                    .clickable { isPrimary = !isPrimary }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Box(
                                modifier = Modifier.size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                                if (isPrimary) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                else MaterialTheme.colorScheme.background
                                        ),
                                contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                    imageVector = if (isPrimary) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                                    contentDescription = null,
                                    tint = if (isPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                    "Primary vehicle",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                    "Selected first when opening Garage",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                                checked = isPrimary,
                                onCheckedChange = { isPrimary = it }
                        )
                    }
                }

                // Document reminders group
                DocumentExpirySection(
                        tokenTaxExpiry = tokenTaxExpiry,
                        fitnessExpiry = fitnessExpiry,
                        routePermitExpiry = routePermitExpiry,
                        insuranceExpiry = insuranceExpiry,
                        onTokenTaxChange = { tokenTaxExpiry = it },
                        onFitnessChange = { fitnessExpiry = it },
                        onRoutePermitChange = { routePermitExpiry = it },
                        onInsuranceChange = { insuranceExpiry = it }
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            Button(
                    onClick = {
                        attemptedSave = true
                        val initialOdometer = parsedMileage ?: return@Button
                        if (invalidOilInterval) return@Button
                        if (name.isNotBlank() && plate.isNotBlank()) {
                            onAdd(
                                    name.trim(),
                                    plate.trim(),
                                    type,
                                    initialOdometer,
                                    isPrimary,
                                    parsedOilInterval,
                                    tokenTaxExpiry,
                                    fitnessExpiry,
                                    routePermitExpiry,
                                    insuranceExpiry
                            )
                            onDismiss()
                        }
                    },
                    modifier =
                            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 26.dp).height(54.dp),
                    shape = RoundedCornerShape(50),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    colors =
                            ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                            )
            ) { Text("Add Vehicle", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditVehicleModal(
        vehicle: Vehicle,
        defaultOilInterval: Double = 3000.0,
        onDismiss: () -> Unit,
        onUpdate: (Vehicle) -> Unit,
        onDelete: () -> Unit
) {
    var name by remember(vehicle.id) { mutableStateOf(vehicle.name) }
    var plate by remember(vehicle.id) { mutableStateOf(vehicle.plateNumber) }
    var mileage by remember(vehicle.id) { mutableStateOf(formatEditableNumber(vehicle.currentMileage)) }
    var oilIntervalText by remember(vehicle.id) {
        mutableStateOf(
                vehicle.oilChangeIntervalKm
                        ?.takeIf { it.isFinite() && it > 0 }
                        ?.let(::formatEditableNumber)
                        .orEmpty()
        )
    }
    var tokenTaxExpiry by remember(vehicle.id) { mutableStateOf(vehicle.tokenTaxExpiry) }
    var fitnessExpiry by remember(vehicle.id) { mutableStateOf(vehicle.fitnessExpiry) }
    var routePermitExpiry by remember(vehicle.id) { mutableStateOf(vehicle.routePermitExpiry) }
    var insuranceExpiry by remember(vehicle.id) { mutableStateOf(vehicle.insuranceExpiry) }
    var type by remember(vehicle.id) { mutableStateOf(vehicle.type) }
    var isPrimary by remember(vehicle.id) { mutableStateOf(vehicle.isPrimary) }
    var attemptedSave by remember(vehicle.id) { mutableStateOf(false) }
    var showDeleteConfirm by remember(vehicle.id) { mutableStateOf(false) }
    val parsedMileage = parseFlexibleNumber(mileage)?.takeIf { it >= 0 }
    val parsedOilInterval =
            if (oilIntervalText.isBlank()) null
            else parseFlexibleNumber(oilIntervalText)?.takeIf { it > 0 }
    val invalidOilInterval = oilIntervalText.isNotBlank() && parsedOilInterval == null

    ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            dragHandle = { BottomSheetDefaults.DragHandle() },
            containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
                modifier = Modifier.fillMaxWidth().imePadding().padding(horizontal = 24.dp)
        ) {
            Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Edit Vehicle", fontSize = 28.sp, fontWeight = FontWeight.Black)
                IconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = ErrorRed)
                }
            }
            Spacer(modifier = Modifier.height(20.dp))

            Column(
                    modifier =
                            Modifier.weight(1f, fill = false)
                                    .nestedScroll(BlockSheetDismissScroll)
                                    .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Vehicle Nickname") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        isError = attemptedSave && name.isBlank(),
                        supportingText =
                                if (attemptedSave && name.isBlank()) ({ Text("Enter a vehicle nickname.") })
                                else null,
                        modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                        value = plate,
                        onValueChange = { plate = it },
                        label = { Text("Plate Number") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        isError = attemptedSave && plate.isBlank(),
                        supportingText =
                                if (attemptedSave && plate.isBlank()) ({ Text("Enter a plate number.") })
                                else null,
                        modifier = Modifier.fillMaxWidth()
                )
                EntryNumberField(
                        label = "Current Odometer (km)",
                        value = mileage,
                        onChange = { mileage = it },
                        invalid = attemptedSave && parsedMileage == null,
                        error = "Enter a valid odometer reading."
                )
                EntryNumberField(
                        label = "Oil change interval (km, optional)",
                        value = oilIntervalText,
                        onChange = { oilIntervalText = it },
                        invalid = attemptedSave && invalidOilInterval,
                        error = "Enter a positive number of km.",
                        hint = "Leave blank to use default (%,.0f km).".format(defaultOilInterval)
                )

                Surface(
                        onClick = { isPrimary = !isPrimary },
                        color =
                                if (isPrimary) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        shape = RoundedCornerShape(16.dp),
                        border =
                                if (isPrimary) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                else null
                ) {
                    Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                    ) {
                        Checkbox(
                                checked = isPrimary,
                                onCheckedChange = { isPrimary = it },
                                colors =
                                        CheckboxDefaults.colors(
                                                checkedColor = MaterialTheme.colorScheme.primary
                                        )
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Set as Primary Vehicle", fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                        "VEHICLE TYPE",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TypeButton(
                            "TRUCK",
                            Icons.Outlined.LocalShipping,
                            type == "TRUCK",
                            Modifier.weight(1f)
                    ) { type = "TRUCK" }
                    TypeButton(
                            "CAR",
                            Icons.Outlined.DirectionsCar,
                            type == "CAR",
                            Modifier.weight(1f)
                    ) { type = "CAR" }
                    TypeButton(
                            "BIKE",
                            Icons.Outlined.TwoWheeler,
                            type == "BIKE",
                            Modifier.weight(1f)
                    ) { type = "BIKE" }
                }
                DocumentExpirySection(
                        tokenTaxExpiry = tokenTaxExpiry,
                        fitnessExpiry = fitnessExpiry,
                        routePermitExpiry = routePermitExpiry,
                        insuranceExpiry = insuranceExpiry,
                        onTokenTaxChange = { tokenTaxExpiry = it },
                        onFitnessChange = { fitnessExpiry = it },
                        onRoutePermitChange = { routePermitExpiry = it },
                        onInsuranceChange = { insuranceExpiry = it }
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            Button(
                    onClick = {
                        attemptedSave = true
                        val updatedMileage = parsedMileage ?: return@Button
                        if (invalidOilInterval) return@Button
                        if (name.isNotBlank() && plate.isNotBlank()) {
                            onUpdate(
                                    vehicle.copy(
                                            name = name.trim(),
                                            plateNumber = plate.trim(),
                                            currentMileage = updatedMileage,
                                            type = type,
                                            isPrimary = isPrimary,
                                            oilChangeIntervalKm = parsedOilInterval,
                                            tokenTaxExpiry = tokenTaxExpiry,
                                            fitnessExpiry = fitnessExpiry,
                                            routePermitExpiry = routePermitExpiry,
                                            insuranceExpiry = insuranceExpiry
                                    )
                            )
                            onDismiss()
                        }
                    },
                    modifier =
                            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 28.dp).height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors =
                            ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                            )
            ) { Text("Update Vehicle", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        }
    }

    if (showDeleteConfirm) {
        com.example.awancoalledger.ui.components.DeleteConfirmationDialog(
                title = "Delete Vehicle?",
                message = "This will remove the vehicle and its fuel and service history.",
                onConfirm = {
                    onDelete()
                    showDeleteConfirm = false
                    onDismiss()
                },
                onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
private fun DocumentExpirySection(
        tokenTaxExpiry: Long?,
        fitnessExpiry: Long?,
        routePermitExpiry: Long?,
        insuranceExpiry: Long?,
        onTokenTaxChange: (Long?) -> Unit,
        onFitnessChange: (Long?) -> Unit,
        onRoutePermitChange: (Long?) -> Unit,
        onInsuranceChange: (Long?) -> Unit
) {
    val setCount = listOf(tokenTaxExpiry, fitnessExpiry, routePermitExpiry, insuranceExpiry).count { it != null }
    val hasAnyDate = setCount > 0
    var expanded by remember(tokenTaxExpiry, fitnessExpiry, routePermitExpiry, insuranceExpiry) {
        mutableStateOf(hasAnyDate)
    }
    var activePicker by remember { mutableStateOf<String?>(null) }
    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                    Modifier.fillMaxWidth()
                            .clickable { expanded = !expanded }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                        modifier = Modifier.size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                ) {
                    Icon(
                            Icons.Outlined.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                            "Document reminders",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                    )
                    Text(
                            if (setCount > 0) "$setCount expiry date${if (setCount == 1) "" else "s"} set"
                            else "Optional expiry alerts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (setCount > 0) {
                    Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    ) {
                        Text(
                                "$setCount",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                Icon(
                        if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(),
                    exit = shrinkVertically()
            ) {
                Column(Modifier.fillMaxWidth()) {
                    val items =
                            listOf(
                                    Triple("TOKEN", "Token tax", tokenTaxExpiry),
                                    Triple("FITNESS", "Fitness certificate", fitnessExpiry),
                                    Triple("PERMIT", "Route permit", routePermitExpiry),
                                    Triple("INSURANCE", "Insurance", insuranceExpiry)
                            )
                    items.forEachIndexed { idx, (key, label, value) ->
                        HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        Row(
                                Modifier.fillMaxWidth()
                                        .clickable { activePicker = key }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                    label,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                            )
                            if (value != null) {
                                Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                            dateFormatter.format(Date(value)),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                        onClick = {
                                            when (key) {
                                                "TOKEN" -> onTokenTaxChange(null)
                                                "FITNESS" -> onFitnessChange(null)
                                                "PERMIT" -> onRoutePermitChange(null)
                                                "INSURANCE" -> onInsuranceChange(null)
                                            }
                                        },
                                        modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = "Clear date",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                Text(
                                        "Set date",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(
                                        Icons.Outlined.ChevronRight,
                                        contentDescription = "Set date",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    activePicker?.let { key ->
        val current =
                when (key) {
                    "TOKEN" -> tokenTaxExpiry
                    "FITNESS" -> fitnessExpiry
                    "PERMIT" -> routePermitExpiry
                    else -> insuranceExpiry
                } ?: System.currentTimeMillis()
        com.example.awancoalledger.ui.components.IOSDatePickerSheet(
                initialDate = current,
                onDismiss = { activePicker = null },
                onDateSelected = { picked ->
                    when (key) {
                        "TOKEN" -> onTokenTaxChange(picked)
                        "FITNESS" -> onFitnessChange(picked)
                        "PERMIT" -> onRoutePermitChange(picked)
                        "INSURANCE" -> onInsuranceChange(picked)
                    }
                    activePicker = null
                }
        )
    }
}

@Composable
fun TypeButton(
        label: String,
        icon: ImageVector,
        isSelected: Boolean,
        modifier: Modifier = Modifier,
        onClick: () -> Unit
) {
    Surface(
            onClick = onClick,
            modifier = modifier.height(60.dp),
            color =
                    if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
            shape = RoundedCornerShape(16.dp),
            border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
                modifier = Modifier.padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint =
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
            Text(
                    label,
                    fontSize = 13.sp,
                    maxLines = 1,
                    fontWeight = FontWeight.Bold,
                    color =
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogEntryModal(
        previous: List<FuelEntry>,
        savedTrips: List<SavedTripOption> = emptyList(),
        entry: Any? = null,
        initialTab: Int,
        plate: String,
        vehicleType: String = "TRUCK",
        avgKmPerLiter: Double = 0.0,
        currentOdometer: Double = 0.0,
        lastFuelPrice: Double? = null,
        onDismiss: () -> Unit,
        onAddFuel: (Double, Double, Double, Long, FuelTrip?, Boolean, String?) -> Unit,
        onAddService: (Double, Double, String, Boolean, Long, String, String?) -> Unit,
        onUpdateFuel: (FuelEntry) -> Unit,
        onUpdateService: (MaintenanceEntry) -> Unit
) {
    var mode by remember(entry) {
        mutableIntStateOf(
                when {
                    entry is FuelEntry -> 0
                    entry is MaintenanceEntry && entry.type == "OIL_CHANGE" -> 1
                    entry is MaintenanceEntry -> 2
                    else -> initialTab
                }
        )
    }

    var mileage by remember(entry) {
        mutableStateOf(
                when (entry) {
                    is FuelEntry -> formatEditableNumber(entry.mileage)
                    is MaintenanceEntry -> formatEditableNumber(entry.mileage)
                    else -> ""
                }
        )
    }
    var liters by remember(entry) {
        mutableStateOf(if (entry is FuelEntry) formatEditableNumber(entry.liters) else "")
    }
    var amount by remember(entry) {
        mutableStateOf(
                when (entry) {
                    is FuelEntry -> formatEditableNumber(entry.amount)
                    is MaintenanceEntry -> formatEditableNumber(entry.cost)
                    else -> ""
                }
        )
    }
    var pricePerLiter by remember(entry) {
        mutableStateOf(
                when {
                    entry is FuelEntry && entry.liters > 0 && entry.amount > 0 ->
                            formatRoundedNumber(entry.amount / entry.liters)
                    entry == null && lastFuelPrice != null && lastFuelPrice > 0 ->
                            formatRoundedNumber(lastFuelPrice)
                    else -> ""
                }
        )
    }
    var autoCalcField by remember(entry) { mutableStateOf<String?>(null) }
    var desc by remember(entry) {
        mutableStateOf(if (entry is MaintenanceEntry) entry.description else "")
    }
    var serviceCategory by remember(entry) {
        mutableStateOf(
                if (entry is MaintenanceEntry && entry.type != MaintenanceCategory.OIL_CHANGE)
                        entry.type
                else MaintenanceCategory.OTHER
        )
    }
    var isFullTank by remember(entry) {
        mutableStateOf(if (entry is FuelEntry) entry.countsAsFullTank() else true)
    }
    var note by remember(entry) {
        mutableStateOf(
                when (entry) {
                    is FuelEntry -> entry.note.orEmpty()
                    is MaintenanceEntry -> entry.note.orEmpty()
                    else -> ""
                }
        )
    }
    var selectedDate by remember(entry) {
        mutableLongStateOf(
                if (entry is FuelEntry) entry.date
                else if (entry is MaintenanceEntry) entry.date else System.currentTimeMillis()
        )
    }

    var attemptedSave by remember(entry) { mutableStateOf(false) }
    val optionalMileage = mode == 2 && mileage.isBlank()
    val reading =
            if (optionalMileage) 0.0
            else parseFlexibleNumber(mileage)?.takeIf { it >= 0 }
    val cost = parseFlexibleNumber(amount)?.takeIf { it >= 0 }
    val trip = remember(entry) { TripDraft((entry as? FuelEntry)?.trip, defaultAvoidMotorways = vehicleType == "BIKE") }
    val tripAnchorInfo = remember(entry, previous, currentOdometer) {
        if (entry is FuelEntry) {
            val prevFill = previous
                .filter { it.id != entry.id && it.mileage > 0 && it.mileage < entry.mileage }
                .maxByOrNull { it.mileage }
                ?.mileage
            val savedTripKm = entry.trip?.tripKm?.takeIf { it.isFinite() && it > 0 }
            val derivedBase = savedTripKm
                ?.takeIf { entry.mileage > it }
                ?.let { kotlin.math.round(entry.mileage - it) }
            when {
                prevFill != null && derivedBase != null && kotlin.math.abs(derivedBase - prevFill) <= 2.0 ->
                    prevFill to true
                derivedBase != null && (prevFill == null || derivedBase > prevFill) ->
                    derivedBase to true
                prevFill != null -> prevFill to false
                else -> 0.0 to false
            }
        } else {
            currentOdometer to false
        }
    }
    val tripBaseOdometer = tripAnchorInfo.first
    var odometerLinkedToTrip by remember(entry) { mutableStateOf(tripAnchorInfo.second) }
    val volume = parseFlexibleNumber(liters)?.takeIf { it > 0 }
    val odometerWarning =
            if (entry == null && currentOdometer > 0 && reading != null && !optionalMileage) {
                when {
                    reading < currentOdometer ->
                            "Lower than the last recorded reading (%,.0f km). You can still save if this is an older entry."
                                    .format(currentOdometer)
                    reading - currentOdometer > 5000 ->
                            "That's a jump of %,.0f km since the last reading. Double-check for a typo."
                                    .format(reading - currentOdometer)
                    else -> null
                }
            } else null

    fun onLitersChanged(newValue: String) {
        liters = newValue
        val l = parseFlexibleNumber(newValue)?.takeIf { it > 0 }
        if (l == null) {
            if (newValue.isBlank()) {
                when (autoCalcField) {
                    "cost" -> { amount = ""; autoCalcField = null }
                    "price" -> { pricePerLiter = ""; autoCalcField = null }
                }
            }
            return
        }
        val p = parseFlexibleNumber(pricePerLiter)?.takeIf { it > 0 }
        val c = parseFlexibleNumber(amount)?.takeIf { it > 0 }
        if (p != null && (amount.isBlank() || autoCalcField == "cost")) {
            amount = formatRoundedNumber(l * p)
            autoCalcField = "cost"
        } else if (c != null) {
            pricePerLiter = formatRoundedNumber(c / l)
            autoCalcField = "price"
        }
    }

    fun onCostChanged(newValue: String) {
        amount = newValue
        val c = parseFlexibleNumber(newValue)?.takeIf { it > 0 }
        if (c == null) {
            if (mode == 0 && newValue.isBlank()) {
                when (autoCalcField) {
                    "liters" -> { liters = ""; autoCalcField = null }
                    "price" -> { pricePerLiter = ""; autoCalcField = null }
                }
            }
            return
        }
        val p = parseFlexibleNumber(pricePerLiter)?.takeIf { it > 0 }
        val l = parseFlexibleNumber(liters)?.takeIf { it > 0 }
        if (mode == 0) {
            if (p != null && (liters.isBlank() || autoCalcField == "liters")) {
                liters = formatRoundedNumber(c / p)
                autoCalcField = "liters"
            } else if (l != null) {
                pricePerLiter = formatRoundedNumber(c / l)
                autoCalcField = "price"
            }
        }
    }

    fun onPriceChanged(newValue: String) {
        pricePerLiter = newValue
        val p = parseFlexibleNumber(newValue)?.takeIf { it > 0 }
        if (p == null) {
            if (newValue.isBlank()) {
                when (autoCalcField) {
                    "liters" -> { liters = ""; autoCalcField = null }
                    "cost" -> { amount = ""; autoCalcField = null }
                }
            }
            return
        }
        val l = parseFlexibleNumber(liters)?.takeIf { it > 0 }
        val c = parseFlexibleNumber(amount)?.takeIf { it > 0 }
        if (c != null && (liters.isBlank() || autoCalcField == "liters")) {
            liters = formatRoundedNumber(c / p)
            autoCalcField = "liters"
        } else if (l != null) {
            amount = formatRoundedNumber(l * p)
            autoCalcField = "cost"
        }
    }

    var showDatePicker by remember { mutableStateOf(false) }
    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (entry == null) "New entry" else "Edit entry",
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(plate, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { showDatePicker = true }) {
                    Icon(Icons.Outlined.CalendarToday, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(dateFormatter.format(Date(selectedDate)))
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier.weight(1f, fill = false)
                    .nestedScroll(BlockSheetDismissScroll)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (entry == null) {
                    VehicleSegmentedControl(mode) {
                        mode = it
                        attemptedSave = false
                    }
                }
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EntryNumberField(
                                label = if (mode == 2) "Odometer (km, optional)" else "Odometer (km)",
                                value = mileage,
                                onChange = {
                                    mileage = it
                                    odometerLinkedToTrip = false
                                },
                                invalid = attemptedSave && reading == null,
                                error = "Enter a valid reading.",
                                hint =
                                        if (entry == null && currentOdometer > 0)
                                                "Last recorded: %,.0f km".format(currentOdometer)
                                        else null
                        )
                        odometerWarning?.let { warning ->
                            Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = iOSOrange.copy(alpha = 0.12f)
                            ) {
                                Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                            Icons.Outlined.WarningAmber,
                                            null,
                                            tint = iOSOrange,
                                            modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                            warning,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (mode == 0) {
                                EntryNumberField(
                                        "Liters",
                                        liters,
                                        ::onLitersChanged,
                                        attemptedSave && volume == null,
                                        "Enter positive liters.",
                                        Modifier.weight(1f)
                                )
                            }
                            EntryNumberField(
                                    "Cost (Rs.)",
                                    amount,
                                    ::onCostChanged,
                                    attemptedSave && cost == null,
                                    "Enter a valid cost.",
                                    Modifier.weight(1f)
                            )
                        }
                        if (mode == 0) {
                            EntryNumberField(
                                    label = "Price per liter (Rs./L)",
                                    value = pricePerLiter,
                                    onChange = ::onPriceChanged,
                                    invalid = false,
                                    error = "",
                                    hint =
                                            if (entry == null && lastFuelPrice != null)
                                                    "Type cost or liters to auto-calculate the other."
                                            else "Optional — auto-calculates liters or cost."
                            )
                            Row(
                                    Modifier.fillMaxWidth()
                                            .clickable { isFullTank = !isFullTank }
                                            .padding(top = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Full tank", fontWeight = FontWeight.Medium)
                                    Text(
                                            "Turn off for partial top-ups to keep km/L accurate.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(checked = isFullTank, onCheckedChange = { isFullTank = it })
                            }
                            PremiumInput(
                                    label = "Note (driver / pump, optional)",
                                    value = note,
                                    onValueChange = { note = it }
                            )
                        } else {
                            if (mode == 1) {
                                Text(
                                        "QUICK PRESETS",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val oilPresets = listOf("Engine oil + filter", "Gear oil", "Full lube service")
                                Row(
                                        Modifier.fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    oilPresets.forEach { preset ->
                                        CategoryFilterChip(
                                                label = preset,
                                                selected = desc.equals(preset, ignoreCase = true),
                                                onClick = { desc = preset }
                                        )
                                    }
                                }
                            } else if (mode == 2) {
                                Text(
                                        "CATEGORY",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                        Modifier.fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MaintenanceCategory.serviceOptions.forEach { (code, label) ->
                                        CategoryFilterChip(
                                                label = label,
                                                selected = serviceCategory == code,
                                                onClick = { serviceCategory = code }
                                        )
                                    }
                                }
                                Text(
                                        "QUICK SHORTCUTS",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val quickServices =
                                        listOf(
                                                "Air filter" to MaintenanceCategory.ENGINE,
                                                "Puncture" to MaintenanceCategory.TIRES,
                                                "Brake check" to MaintenanceCategory.BRAKES,
                                                "Battery check" to MaintenanceCategory.BATTERY,
                                                "Wheel alignment" to MaintenanceCategory.TIRES,
                                                "Token tax" to MaintenanceCategory.PERMIT_TAX
                                        )
                                Row(
                                        Modifier.fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    quickServices.forEach { (label, cat) ->
                                        CategoryFilterChip(
                                                label = label,
                                                selected = desc.equals(label, ignoreCase = true),
                                                onClick = {
                                                    desc = label
                                                    serviceCategory = cat
                                                }
                                        )
                                    }
                                }
                            }
                            PremiumInput(label = "What was done?", value = desc, onValueChange = { desc = it })
                            PremiumInput(
                                    label = "Note (driver / workshop, optional)",
                                    value = note,
                                    onValueChange = { note = it }
                            )
                        }
                    }
                }
                if (mode == 0) {
                    val effectivePrice = parseFlexibleNumber(pricePerLiter)?.takeIf { it > 0 } ?: lastFuelPrice
                    val fallbackSaved = if (savedTrips.isNotEmpty()) savedTrips else {
                        previous
                            .mapNotNull { it.trip }
                            .distinctBy {
                                "${it.tripFrom.trim().lowercase(Locale.getDefault())}|${it.tripTo.trim().lowercase(Locale.getDefault())}|${it.tripVia.orEmpty().trim().lowercase(Locale.getDefault())}|${it.tripKm}|${it.isRoundTrip == true}"
                            }
                            .map { SavedTripOption(it, emptyList(), 1) }
                    }
                    TripFields(
                        draft = trip,
                        attempted = attemptedSave,
                        savedTrips = fallbackSaved,
                        vehicleType = vehicleType,
                        avgKmPerLiter = avgKmPerLiter,
                        fuelPricePerLiter = effectivePrice,
                        baseOdometer = tripBaseOdometer,
                        currentEnteredOdometer = reading,
                        odometerLinkedToTrip = odometerLinkedToTrip,
                        onDistanceChanged = { newKm ->
                            if (odometerLinkedToTrip && tripBaseOdometer > 0 && newKm != null && newKm > 0) {
                                mileage = formatRoundedNumber(tripBaseOdometer + newKm, scale = 0)
                            }
                        },
                        onApplyOdometer = { suggested ->
                            odometerLinkedToTrip = true
                            mileage = formatRoundedNumber(suggested, scale = 0)
                        }
                    )
                }
                Spacer(Modifier.height(2.dp))
            }
            Button(
                    onClick = {
                        attemptedSave = true
                        val savedTrip = if (mode == 0 && trip.enabled) trip.value() ?: return@Button else null
                        val m = reading ?: return@Button
                        val a = cost ?: return@Button

                        val cleanNote = note.trim().takeIf { it.isNotEmpty() }
                        if (entry != null) {
                            if (entry is FuelEntry) {
                                onUpdateFuel(
                                        entry.copy(
                                                mileage = m,
                                                trip = savedTrip,
                                                liters = volume ?: return@Button,
                                                amount = a,
                                                date = selectedDate,
                                                isFullTank = isFullTank,
                                                note = cleanNote,
                                                lastUpdated = System.currentTimeMillis()
                                        )
                                )
                            } else if (entry is MaintenanceEntry) {
                                onUpdateService(
                                        entry.copy(
                                                mileage = m,
                                                cost = a,
                                                description = desc,
                                                type =
                                                        if (entry.type == MaintenanceCategory.OIL_CHANGE)
                                                                MaintenanceCategory.OIL_CHANGE
                                                        else serviceCategory,
                                                date = selectedDate,
                                                note = cleanNote,
                                                lastUpdated = System.currentTimeMillis()
                                        )
                                )
                            }
                        } else {
                            when (mode) {
                                0 -> onAddFuel(m, volume ?: return@Button, a, selectedDate, savedTrip, isFullTank, cleanNote)
                                1 ->
                                        onAddService(
                                                m,
                                                a,
                                                desc.ifEmpty { "Oil Change" },
                                                true,
                                                selectedDate,
                                                MaintenanceCategory.OIL_CHANGE,
                                                cleanNote
                                        )
                                2 -> onAddService(m, a, desc, false, selectedDate, serviceCategory, cleanNote)
                            }
                        }
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).height(52.dp),
                    shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                        if (entry != null) "Save changes" else listOf("Save fuel entry", "Save oil change", "Save service")[mode],
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showDatePicker) {
        com.example.awancoalledger.ui.components.IOSDatePickerSheet(
                initialDate = selectedDate,
                onDismiss = { showDatePicker = false },
                onDateSelected = {
                    selectedDate = it
                    showDatePicker = false
                }
        )
    }
}

@Composable
internal fun EntryNumberField(
        label: String,
        value: String,
        onChange: (String) -> Unit,
        invalid: Boolean,
        error: String,
        modifier: Modifier = Modifier,
        hint: String? = null
) {
    val thousandsTransform = remember { DecimalThousandsVisualTransformation() }
    OutlinedTextField(
            value = value,
            onValueChange = { raw ->
                val sanitized = sanitizeDecimalInput(raw)
                if (sanitized != value) onChange(sanitized)
            },
            modifier = modifier.fillMaxWidth(),
            label = { Text(label) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            keyboardOptions =
                    androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = KeyboardType.Decimal
                    ),
            visualTransformation = thousandsTransform,
            isError = invalid,
            supportingText =
                    when {
                        invalid -> ({ Text(error) })
                        hint != null -> ({ Text(hint) })
                        else -> null
                    }
    )
}
