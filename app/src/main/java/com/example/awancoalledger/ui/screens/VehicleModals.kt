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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.awancoalledger.ui.components.IosSwitch
import com.example.awancoalledger.ui.components.PremiumInput
import com.example.awancoalledger.ui.theme.ErrorRed
import com.example.awancoalledger.ui.theme.iOSGreen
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
                        IosSwitch(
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
internal fun LogEntryModal(
        importedRoute: ImportDraft? = null,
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

    val odometer = remember(entry) {
        val initial = when (entry) {
            is FuelEntry -> formatEditableNumber(entry.mileage)
            is MaintenanceEntry -> formatEditableNumber(entry.mileage)
            else -> ""
        }
        TripOdometer(initial, (entry as? FuelEntry)?.trip)
    }
    var receipt by remember(entry) {
        mutableStateOf(FuelReceipt.initial(entry as? FuelEntry, lastFuelPrice))
    }
    var maintenanceCost by remember(entry) {
        mutableStateOf((entry as? MaintenanceEntry)?.cost?.let(::formatEditableNumber).orEmpty())
    }
    val amount = if (mode == 0) receipt.amount else maintenanceCost
    val odometerFocus = remember { FocusRequester() }
    val totalFocus = remember { FocusRequester() }
    val litersFocus = remember { FocusRequester() }
    val compact = LocalConfiguration.current.screenHeightDp < 700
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
    val effectivePrice = parseFlexibleNumber(receipt.price)?.takeIf { it > 0 } ?: lastFuelPrice
    val trip = remember(entry, vehicleType) { TripDraft((entry as? FuelEntry)?.trip, defaultAvoidMotorways = vehicleType == "BIKE") }
    val tripBaseOdometer = remember(entry, previous, currentOdometer) {
        tripOdometerBase(entry as? FuelEntry, previous, currentOdometer)
    }
    LaunchedEffect(importedRoute) {
        if (importedRoute != null) {
            trip.acceptImport(importedRoute, vehicleType)
        }
    }
    val tripActive = mode == 0 && trip.enabled
    val odometerLinkedToTrip = odometer.linked && tripActive && tripBaseOdometer > 0
    val mileage = odometer.display(tripActive, tripBaseOdometer, trip.parsedKm())
    val optionalMileage = mode == 2 && mileage.isBlank()
    val reading = if (optionalMileage) 0.0 else parseFlexibleNumber(mileage)?.takeIf { it >= 0 }
    val cost = parseFlexibleNumber(amount)?.takeIf { it >= 0 }
    val volume = parseFlexibleNumber(receipt.liters)?.takeIf { it > 0 }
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

    var showDatePicker by remember { mutableStateOf(false) }
    val dateFormatter = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden }
        ),
        dragHandle = null,
        containerColor = colors.background
    ) {
        val focus = LocalFocusManager.current
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = if (compact) 8.dp else 14.dp, bottom = if (compact) 6.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        when {
                            entry == null -> "New entry"
                            mode == 0 -> "Edit fuel"
                            else -> "Edit entry"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (plate.isNotBlank()) {
                        Text(plate, style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Surface(
                    onClick = {
                        focus.clearFocus()
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showDatePicker = true
                    },
                    shape = CircleShape, color = colors.surface
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.CalendarToday, "Change date", Modifier.size(16.dp), tint = colors.primary)
                        Text(dateFormatter.format(Date(selectedDate)), style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, "Close",
                        Modifier.background(colors.surface, CircleShape).padding(8.dp).size(19.dp))
                }
            }
            Column(
                Modifier.weight(1f, fill = false)
                    .nestedScroll(BlockSheetDismissScroll)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
            ) {
                if (entry == null) {
                    VehicleSegmentedControl(mode) {
                        focus.clearFocus()
                        mode = it
                        attemptedSave = false
                    }
                }

                if (mode == 0) {
                    FuelReceiptCard(
                        receipt = receipt, onChange = { receipt = it },
                        invalidAmount = attemptedSave && cost == null,
                        invalidLiters = attemptedSave && volume == null,
                        totalFocus = totalFocus, litersFocus = litersFocus,
                        odometerFocus = odometerFocus, compact = compact
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (mode != 0) IosSectionLabel(if (mode == 1) "OIL CHANGE" else "SERVICE DETAILS")
                    Surface(shape = RoundedCornerShape(22.dp), color = colors.surface) {
                        Column(Modifier.fillMaxWidth()) {
                            // Odometer Row
                            val odoSubtext = when {
                                odometerLinkedToTrip -> "Estimated from trip"
                                tripActive && odometer.estimated -> "Estimate · type actual km for efficiency"
                                entry == null && currentOdometer > 0 ->
                                    "Last %,.0f km".format(currentOdometer)
                                else -> null
                            }
                            OdometerInput(
                                focusRequester = odometerFocus,
                                optional = mode == 2,
                                value = mileage,
                                onChange = odometer::enterReading,
                                invalid = attemptedSave && reading == null,
                                subtitle = odoSubtext
                            )
                            val activeTripKm = trip.parsedKm()
                            if (mode == 0 && trip.enabled && tripBaseOdometer > 0 && activeTripKm != null) {
                                val suggestedOdo = tripBaseOdometer + activeTripKm
                                val accent = colors.primary
                                Surface(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        odometer.changeLink(!odometerLinkedToTrip, mileage)
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 10.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    color = accent.copy(alpha = 0.1f)
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Outlined.Link, null, tint = accent, modifier = Modifier.size(18.dp))
                                        Text(
                                            if (odometerLinkedToTrip) "+${formatTripKm(activeTripKm)} km from trip"
                                            else "Use %,.0f km".format(suggestedOdo),
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            if (odometerLinkedToTrip) "Unlink" else "Link trip",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold, color = accent
                                        )
                                    }
                                }
                            }
                            odometerWarning?.let { warning ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = iOSOrange.copy(alpha = 0.12f)
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Outlined.WarningAmber, null, tint = iOSOrange, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(warning, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                                    }
                                }
                            }
                            IosFormDivider()

                            if (mode == 0) {
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            isFullTank = !isFullTank
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IosIconBadge(Icons.Outlined.LocalGasStation, if (isFullTank) iOSGreen else colors.onSurfaceVariant)
                                    Spacer(Modifier.width(12.dp))
                                    Text("Full tank", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                    if (!isFullTank) Text("Partial fill", Modifier.padding(end = 8.dp),
                                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                    IosSwitch(checked = isFullTank, onCheckedChange = { isFullTank = it })
                                }
                            } else {
                                IosNumberRow(
                                    icon = Icons.Outlined.Payments,
                                    iconTint = iOSGreen,
                                    label = "Cost",
                                    placeholder = "0",
                                    unit = "Rs.",
                                    value = amount,
                                    onChange = { maintenanceCost = it },
                                    invalid = attemptedSave && cost == null,
                                    error = "Enter a valid cost"
                                )
                                IosFormDivider()
                                Column(
                                    Modifier.fillMaxWidth().padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (mode == 1) {
                                        Text(
                                            "QUICK PRESETS",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.onSurfaceVariant
                                        )
                                        val oilPresets = listOf("Engine oil + filter", "Gear oil", "Full lube service")
                                        Row(
                                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
                                    } else {
                                        Text(
                                            "CATEGORY",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.onSurfaceVariant
                                        )
                                        Row(
                                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
                                            color = colors.onSurfaceVariant
                                        )
                                        val quickServices = listOf(
                                            "Air filter" to MaintenanceCategory.ENGINE,
                                            "Puncture" to MaintenanceCategory.TIRES,
                                            "Brake check" to MaintenanceCategory.BRAKES,
                                            "Battery check" to MaintenanceCategory.BATTERY,
                                            "Wheel alignment" to MaintenanceCategory.TIRES,
                                            "Token tax" to MaintenanceCategory.PERMIT_TAX
                                        )
                                        Row(
                                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
                                }
                            }
                        }
                    }
                }

                Surface(shape = RoundedCornerShape(22.dp), color = colors.surface) {
                    Column {
                        if (mode == 0) {
                            val options = remember(savedTrips, previous) {
                                savedTrips.ifEmpty {
                                    previous.mapNotNull { it.trip }
                                        .distinctBy { it.routeKey() to it.tripKm }
                                        .map { SavedTripOption(it, emptyList(), 1) }
                                }
                            }
                            TripPlannerSummaryCard(
                                draft = trip,
                                historyEntries = previous,
                                editingId = (entry as? FuelEntry)?.id,
                                attempted = attemptedSave,
                                savedTrips = options,
                                vehicleType = vehicleType,
                                avgKmPerLiter = avgKmPerLiter,
                                fuelPricePerLiter = effectivePrice
                            )
                            IosFormDivider()
                        }
                        IosTextRow(
                            icon = Icons.Outlined.EditNote,
                            iconTint = colors.onSurfaceVariant,
                            placeholder = if (mode == 0) "Add a note" else "Driver, workshop or remark (optional)",
                            value = note,
                            onChange = { note = it }
                        )
                    }
                }
            }
            val saveError = if (attemptedSave) {
                when {
                    mode == 0 && trip.enabled -> trip.saveBlockReason(avgKmPerLiter, effectivePrice)
                    else -> null
                } ?: when {
                    mode == 0 && cost == null -> "Enter the total paid or fill in liters and price per liter."
                    mode == 0 && volume == null -> "Enter the number of liters or a price per liter."
                    reading == null -> "Enter a valid odometer reading."
                    cost == null -> "Enter a valid amount."
                    else -> null
                }
            } else null
            if (saveError != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                ) {
                    Text(
                        saveError,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            Button(
                    onClick = {
                        attemptedSave = true
                        val savedTrip = if (mode == 0 && trip.enabled) {
                            trip.forSave(avgKmPerLiter, effectivePrice, odometer) ?: return@Button
                        } else null
                        val missing = when {
                            mode == 0 && cost == null -> totalFocus
                            mode == 0 && volume == null -> litersFocus
                            reading == null -> odometerFocus
                            else -> null
                        }
                        if (missing != null) {
                            missing.requestFocus()
                            return@Button
                        }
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
                    modifier = Modifier.fillMaxWidth().padding(vertical = if (compact) 8.dp else 12.dp).heightIn(min = 52.dp),
                    shape = RoundedCornerShape(18.dp)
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
internal fun IosSectionLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(start = 14.dp),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
internal fun IosIconBadge(icon: ImageVector, tint: Color) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = tint.copy(alpha = 0.13f),
        modifier = Modifier.size(32.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun IosFormDivider(startIndent: androidx.compose.ui.unit.Dp = 60.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startIndent),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
    )
}

@Composable
internal fun IosNumberRow(
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    label: String,
    placeholder: String = "0",
    unit: String = "",
    value: String,
    onChange: (String) -> Unit,
    invalid: Boolean = false,
    error: String = "",
    subtitle: String? = null,
    prefix: String? = null,
    allowDecimals: Boolean = true,
    maxDecimals: Int? = null,
    maxLength: Int = 14,
    useThousandsGrouping: Boolean = true,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val visualTransform = if (useThousandsGrouping) remember { DecimalThousandsVisualTransformation() }
        else VisualTransformation.None
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                IosIconBadge(icon, iconTint)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (invalid) colors.error else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val caption = if (invalid && error.isNotBlank()) error else subtitle
                if (!caption.isNullOrBlank()) {
                    Text(
                        caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (invalid) colors.error else colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!prefix.isNullOrBlank()) {
                    Text(
                        prefix,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.width(3.dp))
                }
                Box(
                    modifier = Modifier.widthIn(min = 56.dp, max = 140.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurfaceVariant.copy(alpha = 0.5f),
                            textAlign = TextAlign.End
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = { raw ->
                            val clean = sanitizeDecimalInput(raw).take(maxLength).let { s ->
                                if (!allowDecimals) s.substringBefore('.')
                                else if (maxDecimals != null && '.' in s)
                                    s.substringBefore('.') + "." + s.substringAfter('.').take(maxDecimals)
                                else s
                            }
                            if (clean != value) onChange(clean)
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
                        textStyle = TextStyle(
                            color = if (invalid) colors.error else colors.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.End,
                            fontFeatureSettings = "tnum"
                        ),
                        cursorBrush = SolidColor(colors.primary),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        visualTransformation = visualTransform
                    )
                }
                if (unit.isNotBlank()) {
                    Spacer(Modifier.width(5.dp))
                    Text(
                        unit,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurfaceVariant
                    )
                }
                if (trailing != null) {
                    Spacer(Modifier.width(4.dp))
                    trailing()
                }
            }
        }
    }
}

@Composable
internal fun IosTextRow(
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    placeholder: String,
    value: String,
    onChange: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            IosIconBadge(icon, iconTint)
            Spacer(Modifier.width(12.dp))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    placeholder,
                    fontSize = 16.sp,
                    color = colors.onSurfaceVariant
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp).semantics { contentDescription = placeholder },
                textStyle = TextStyle(color = colors.onSurface, fontSize = 16.sp),
                cursorBrush = SolidColor(colors.primary),
                singleLine = true
            )
        }
        if (value.isNotEmpty()) {
            IconButton(onClick = { onChange("") }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Outlined.Close, "Clear", Modifier.size(16.dp), tint = colors.onSurfaceVariant)
            }
        }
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
