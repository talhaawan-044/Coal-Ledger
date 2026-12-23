package com.example.awancoalledger.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.awancoalledger.data.FuelEntry
import com.example.awancoalledger.data.MaintenanceEntry
import com.example.awancoalledger.data.Vehicle
import com.example.awancoalledger.data.countsAsFullTank
import com.example.awancoalledger.ui.components.DeleteConfirmationDialog
import com.example.awancoalledger.ui.components.EmptyStateCard
import com.example.awancoalledger.ui.components.ScreenHeader
import com.example.awancoalledger.ui.components.SwipeableItem
import com.example.awancoalledger.ui.theme.*
import com.example.awancoalledger.utils.VehicleExportUtils
import com.example.awancoalledger.viewmodel.features.MaintenanceCategory
import com.example.awancoalledger.viewmodel.features.TimeFilter
import com.example.awancoalledger.viewmodel.features.VehicleViewModel
import com.example.awancoalledger.viewmodel.features.documentExpiryAlerts
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun VehicleTrackerScreen(
    viewModel: VehicleViewModel,
    onNavigateBack: () -> Unit,
    onOpenOilCycleDetail: (Int) -> Unit = {},
    openOilLogRequested: Boolean = false,
    onOilLogRequestHandled: () -> Unit = {}
) {

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val vehicles by viewModel.allVehicles.collectAsState()
    val selectedVehicleId by viewModel.selectedVehicleId.collectAsState()
    val fleetOverviewMode by viewModel.fleetOverviewMode.collectAsState()
    val fleetSummaries by viewModel.fleetSummaries.collectAsState()
    val fleetAllFuel by viewModel.fleetAllFuelEntries.collectAsState()
    val fleetPeriodFuel by viewModel.fleetPeriodFuelEntries.collectAsState()
    val fleetPeriodMaint by viewModel.fleetPeriodMaintenanceEntries.collectAsState()
    val globalOilInterval by viewModel.globalOilChangeInterval.collectAsState()
    val isCustomOilInterval by viewModel.isCustomOilInterval.collectAsState()

    val fuelEntries by viewModel.periodFuelEntries.collectAsState()
    val maintenanceEntries by viewModel.periodMaintenanceEntries.collectAsState()
    val allFuelEntries by viewModel.allFuelEntries.collectAsState()
    val allMaintenanceEntries by viewModel.allMaintenanceEntries.collectAsState()
    val monthFormatter = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    val fuelCost = remember(fuelEntries) { fuelEntries.sumOf { it.amount } }
    val maintenanceCost = remember(maintenanceEntries) { maintenanceEntries.sumOf { it.cost } }
    val avgKmPerLiter by viewModel.filteredAvgKmPerLiter.collectAsState()
    val recentAvgKmPerLiter by viewModel.recentAvgKmPerLiter.collectAsState()
    val periodFuelLiters by viewModel.periodFuelLiters.collectAsState()
    val periodAvgFuelPrice by viewModel.periodAvgFuelPrice.collectAsState()
    val periodDistanceKm by viewModel.periodDistanceKm.collectAsState()
    val periodCostPerKm by viewModel.periodCostPerKm.collectAsState()
    val previousPeriodSpend by viewModel.previousPeriodSpend.collectAsState()
    val lastFuelPrice by viewModel.lastFuelPricePerLiter.collectAsState()
    val selectedTimeFilter by viewModel.selectedTimeFilter.collectAsState()
    val oilInterval by viewModel.oilChangeInterval.collectAsState()
    val nextOilChange by viewModel.nextOilChangeMileage.collectAsState()
    val kmsRemaining by viewModel.kmsRemainingForOilChange.collectAsState()

    val efficiencyPoints by viewModel.fuelEfficiencyPoints.collectAsState()

    var initialEntryTab by remember { mutableIntStateOf(0) }
    var showLogModal by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Any?>(null) }
    var logToEdit by remember { mutableStateOf<Any?>(null) }
    var logToDelete by remember { mutableStateOf<Any?>(null) }
    var showAddVehicle by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Fuel, 1: Oil Change, 2: Services
    var selectedServiceCategory by remember(selectedVehicleId) { mutableStateOf<String?>(null) }
    var searchQuery by remember(selectedVehicleId, selectedTab) { mutableStateOf("") }
    var showExportMenu by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val vehicle = vehicles.find { it.id == selectedVehicleId }
    var editingVehicle by remember { mutableStateOf<Vehicle?>(null) }
    var efficiencyOpen by remember(selectedVehicleId) { mutableStateOf(false) }
    val logAction = listOf("Log fuel", "Log oil change", "Log service")[selectedTab]

    fun openEntry(tab: Int) {
        initialEntryTab = tab
        logToEdit = null
        showLogModal = true
    }

    LaunchedEffect(vehicles, selectedVehicleId) {
        if (vehicle == null && vehicles.isNotEmpty()) {
            viewModel.selectVehicle((vehicles.find { it.isPrimary } ?: vehicles.first()).id)
        }
    }

    LaunchedEffect(openOilLogRequested) {
        if (openOilLogRequested) {
            openEntry(1)
            onOilLogRequestHandled()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // --- iOS Premium Header ---
            Box(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                com.example.awancoalledger.ui.components.ScreenHeader(
                        title = "Garage",
                        onBack = { onNavigateBack() },
                        actions = {
                            if (vehicles.isNotEmpty()) {
                                val exportFuel =
                                        if (fleetOverviewMode) fleetPeriodFuel else fuelEntries
                                val exportMaint =
                                        if (fleetOverviewMode) fleetPeriodMaint else maintenanceEntries
                                val hasExportData = exportFuel.isNotEmpty() || exportMaint.isNotEmpty()
                                Box {
                                    IconButton(
                                            enabled = hasExportData,
                                            onClick = { showExportMenu = true }
                                    ) {
                                        Icon(
                                                imageVector = Icons.Outlined.Share,
                                                contentDescription = "Export report",
                                                modifier = Modifier.size(22.dp),
                                                tint =
                                                        if (hasExportData) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                                        )
                                    }
                                    DropdownMenu(
                                            expanded = showExportMenu,
                                            onDismissRequest = { showExportMenu = false },
                                            shape = RoundedCornerShape(16.dp),
                                            containerColor = MaterialTheme.colorScheme.surface
                                    ) {
                                        DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(
                                                            Icons.Outlined.PictureAsPdf,
                                                            null,
                                                            tint = MaterialTheme.colorScheme.primary
                                                    )
                                                },
                                                text = { Text("Export PDF report") },
                                                onClick = {
                                                    showExportMenu = false
                                                    val activeVehicles = vehicles.associateBy { it.id }
                                                    val rows =
                                                            VehicleExportUtils.buildRows(
                                                                    vehiclesById = activeVehicles,
                                                                    fuelEntries = exportFuel,
                                                                    maintenanceEntries = exportMaint,
                                                                    categoryLabel = MaintenanceCategory::label
                                                            )
                                                    val reportLabel =
                                                            if (fleetOverviewMode) "Fleet"
                                                            else vehicle?.name ?: "Vehicle"
                                                    VehicleExportUtils.shareVehiclePdf(
                                                            context = context,
                                                            reportLabel = reportLabel,
                                                            periodLabel = periodDisplayName(selectedTimeFilter),
                                                            rows = rows
                                                    )
                                                }
                                        )
                                        DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(
                                                            Icons.Outlined.TableChart,
                                                            null,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                },
                                                text = { Text("Export CSV spreadsheet") },
                                                onClick = {
                                                    showExportMenu = false
                                                    val activeVehicles = vehicles.associateBy { it.id }
                                                    val rows =
                                                            VehicleExportUtils.buildRows(
                                                                    vehiclesById = activeVehicles,
                                                                    fuelEntries = exportFuel,
                                                                    maintenanceEntries = exportMaint,
                                                                    categoryLabel = MaintenanceCategory::label
                                                            )
                                                    val reportLabel =
                                                            if (fleetOverviewMode) "Fleet"
                                                            else vehicle?.name ?: "Vehicle"
                                                    VehicleExportUtils.shareVehicleCsv(
                                                            context = context,
                                                            reportLabel = reportLabel,
                                                            periodLabel = periodDisplayName(selectedTimeFilter),
                                                            rows = rows
                                                    )
                                                }
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { showAddVehicle = true }) {
                                Icon(
                                        imageVector = Icons.Outlined.AddCircle,
                                        contentDescription = "Add vehicle",
                                        modifier = Modifier.size(28.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                )
            }

            LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                if (vehicles.isEmpty()) {
                    item {
                        EmptyStateCard(
                                icon = Icons.Outlined.DirectionsCar,
                                title = "Add your first vehicle",
                                description =
                                        "Track fuel, oil changes and service costs in one place.",
                                actionText = "Add vehicle",
                                onAction = { showAddVehicle = true }
                        )
                    }
                } else if (fleetOverviewMode && vehicles.size >= 2) {
                    item(key = "fleet_overview") {
                        FleetOverviewContent(
                                summaries = fleetSummaries,
                                selectedTimeFilter = selectedTimeFilter,
                                onSelectFilter = viewModel::setTimeFilter,
                                onSelectVehicle = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.selectVehicle(it)
                                }
                        )
                    }
                } else if (vehicle != null) {
                    item {
                        Column(
                                Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GarageVehicleCard(
                                    vehicle = vehicle,
                                    vehicles = vehicles,
                                    action = logAction,
                                    nextOilMileage = nextOilChange,
                                    kmsRemaining = kmsRemaining,
                                    oilInterval = oilInterval,
                                    isCustomOilInterval = isCustomOilInterval,
                                    onSelect = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectVehicle(it)
                                    },
                                    onFleetOverview = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setFleetOverviewMode(true)
                                    },
                                    onEdit = { editingVehicle = vehicle },
                                    onLog = { openEntry(selectedTab) },
                                    onOpenCurrentCycle = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenOilCycleDetail(CURRENT_OIL_CYCLE_ID)
                                    }
                            )
                            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                                val totalCost = fuelCost + maintenanceCost
                                val periodDelta = previousPeriodSpend?.takeIf { it > 0 && totalCost > 0 }?.let { prev ->
                                    ((totalCost - prev) / prev) * 100.0
                                }
                                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Total spent", style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("Rs. %,.2f".format(totalCost),
                                                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                                periodDelta?.let { pct ->
                                                    Spacer(Modifier.width(8.dp))
                                                    val isUp = pct > 0.5
                                                    val isDown = pct < -0.5
                                                    val tint = when {
                                                        isUp -> iOSOrange
                                                        isDown -> iOSGreen
                                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                    Surface(
                                                            shape = RoundedCornerShape(50),
                                                            color = tint.copy(alpha = 0.14f)
                                                    ) {
                                                        Row(
                                                                Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            if (isUp || isDown) {
                                                                Icon(
                                                                        if (isUp) Icons.AutoMirrored.Outlined.TrendingUp
                                                                        else Icons.AutoMirrored.Outlined.TrendingDown,
                                                                        null,
                                                                        tint = tint,
                                                                        modifier = Modifier.size(12.dp)
                                                                )
                                                                Spacer(Modifier.width(3.dp))
                                                            }
                                                            Text(
                                                                    if (!isUp && !isDown) "Flat"
                                                                    else "%.0f%%".format(kotlin.math.abs(pct)),
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = tint
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        GaragePeriodPicker(selectedTimeFilter, viewModel::setTimeFilter)
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        GarageCost(
                                                "Fuel",
                                                fuelCost,
                                                Icons.Outlined.LocalGasStation,
                                                iOSBlue,
                                                Modifier.weight(1f)
                                        )
                                        GarageCost(
                                                "Maintenance",
                                                maintenanceCost,
                                                Icons.Outlined.Build,
                                                iOSOrange,
                                                Modifier.weight(1f)
                                        )
                                    }
                                    if (totalCost > 0) {
                                        val fuelShare = (fuelCost / totalCost).toFloat().coerceIn(0f, 1f)
                                        Spacer(Modifier.height(10.dp))
                                        Row(
                                                Modifier.fillMaxWidth()
                                                        .height(6.dp)
                                                        .clip(RoundedCornerShape(50))
                                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        ) {
                                            if (fuelShare > 0f) {
                                                Box(
                                                        Modifier.weight(fuelShare)
                                                                .fillMaxHeight()
                                                                .background(iOSBlue)
                                                )
                                            }
                                            if (fuelShare < 1f) {
                                                Box(
                                                        Modifier.weight(1f - fuelShare)
                                                                .fillMaxHeight()
                                                                .background(iOSOrange)
                                                )
                                            }
                                        }
                                    }
                                    val metricItems = buildList {
                                        if (periodFuelLiters > 0) add("Liters" to "%,.1f L".format(periodFuelLiters))
                                        if (periodAvgFuelPrice > 0) add("Avg price" to "Rs. %,.1f/L".format(periodAvgFuelPrice))
                                        if (periodDistanceKm > 0) add("Distance" to "%,.0f km".format(periodDistanceKm))
                                        if (periodCostPerKm > 0) add("Cost/km" to "Rs. %,.1f".format(periodCostPerKm))
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                    Row(
                                            Modifier.fillMaxWidth()
                                                    .clickable {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        efficiencyOpen = !efficiencyOpen
                                                    }
                                                    .heightIn(min = 48.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                                Icons.AutoMirrored.Outlined.TrendingUp,
                                                null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                                "Efficiency & stats",
                                                Modifier.weight(1f),
                                                fontWeight = FontWeight.Medium
                                        )
                                        val compactSummary = buildList {
                                            if (avgKmPerLiter > 0) add("%.1f km/L".format(avgKmPerLiter))
                                            else if (periodCostPerKm > 0) add("Rs. %,.1f/km".format(periodCostPerKm))
                                        }.firstOrNull()
                                        if (compactSummary != null) {
                                            Text(compactSummary, fontWeight = FontWeight.SemiBold)
                                            Spacer(Modifier.width(4.dp))
                                        }
                                        Icon(
                                                if (efficiencyOpen) Icons.Outlined.ExpandLess
                                                else Icons.Outlined.ExpandMore,
                                                if (efficiencyOpen) "Collapse" else "Expand",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (efficiencyOpen) {
                                        if (avgKmPerLiter > 0 || recentAvgKmPerLiter > 0) {
                                            Row(
                                                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (avgKmPerLiter > 0) {
                                                    Surface(
                                                            modifier = Modifier.weight(1f),
                                                            shape = RoundedCornerShape(12.dp),
                                                            color = MaterialTheme.colorScheme.background
                                                    ) {
                                                        Column(Modifier.padding(10.dp)) {
                                                            Text(
                                                                    "Period average",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                            Text(
                                                                    "%.1f km/L".format(avgKmPerLiter),
                                                                    style = MaterialTheme.typography.titleSmall,
                                                                    fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }
                                                }
                                                if (recentAvgKmPerLiter > 0) {
                                                    Surface(
                                                            modifier = Modifier.weight(1f),
                                                            shape = RoundedCornerShape(12.dp),
                                                            color = MaterialTheme.colorScheme.background
                                                    ) {
                                                        Column(Modifier.padding(10.dp)) {
                                                            Text(
                                                                    "Recent (last 4)",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                            Text(
                                                                    "%.1f km/L".format(recentAvgKmPerLiter),
                                                                    style = MaterialTheme.typography.titleSmall,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = MaterialTheme.colorScheme.primary
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            Text(
                                                    when {
                                                        fuelEntries.isEmpty() ->
                                                                "Log two fill-ups to calculate km/L."
                                                        fuelEntries.size == 1 ->
                                                                "Add another fill-up with a higher odometer reading to calculate km/L."
                                                        else ->
                                                                "Need fill-ups with different odometer readings to calculate km/L."
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(bottom = 8.dp)
                                            )
                                        }
                                        if (metricItems.isNotEmpty()) {
                                            Column(
                                                    modifier = Modifier.padding(bottom = 8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                metricItems.chunked(2).forEach { rowItems ->
                                                    Row(
                                                            Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        rowItems.forEach { (label, value) ->
                                                            Surface(
                                                                    modifier = Modifier.weight(1f),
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
                                                                            fontWeight = FontWeight.SemiBold,
                                                                            maxLines = 1
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        if (rowItems.size == 1) {
                                                            Spacer(Modifier.weight(1f))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (efficiencyPoints.size >= 2) {
                                            InteractiveEfficiencyGraph(
                                                    points = efficiencyPoints,
                                                    lineColor = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                            VehicleSegmentedControl(selectedTab) {
                                if (it != selectedTab) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                selectedTab = it
                            }
                            if (selectedTab == 2) {
                                val presentCategories =
                                        maintenanceEntries
                                                .filter { it.type != MaintenanceCategory.OIL_CHANGE }
                                                .map { MaintenanceCategory.label(it.type) }
                                                .distinct()
                                if (presentCategories.size > 1 || selectedServiceCategory != null) {
                                    Row(
                                            Modifier.fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CategoryFilterChip(
                                                label = "All",
                                                selected = selectedServiceCategory == null,
                                                onClick = { selectedServiceCategory = null }
                                        )
                                        presentCategories.forEach { catLabel ->
                                            CategoryFilterChip(
                                                    label = catLabel,
                                                    selected = selectedServiceCategory == catLabel,
                                                    onClick = {
                                                        selectedServiceCategory =
                                                                if (selectedServiceCategory == catLabel) null
                                                                else catLabel
                                                    }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val tabEntries =
                            when (selectedTab) {
                                0 -> fuelEntries.map { it to "FUEL" }
                                1 ->
                                        maintenanceEntries
                                                .filter { it.type == MaintenanceCategory.OIL_CHANGE }
                                                .map { it to "MAINTENANCE" }
                                2 ->
                                        maintenanceEntries
                                                .filter {
                                                    it.type != MaintenanceCategory.OIL_CHANGE &&
                                                            (selectedServiceCategory == null ||
                                                                    MaintenanceCategory.label(it.type) == selectedServiceCategory)
                                                }
                                                .map { it to "MAINTENANCE" }
                                else ->
                                        (fuelEntries.map { it to "FUEL" } +
                                                maintenanceEntries.map { it to "MAINTENANCE" })
                            }.sortedWith(
                                compareByDescending<Pair<Any, String>> { (entry, _) ->
                                    if (entry is FuelEntry) entry.date else (entry as MaintenanceEntry).date
                                }.thenByDescending { (entry, _) ->
                                    if (entry is FuelEntry) entry.mileage else (entry as MaintenanceEntry).mileage
                                }.thenByDescending { (entry, _) ->
                                    if (entry is FuelEntry) entry.id else (entry as MaintenanceEntry).id
                                }
                            )

                    if (tabEntries.isNotEmpty() || searchQuery.isNotBlank()) {
                        item(key = "log_search_bar") {
                            OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    modifier =
                                            Modifier.fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                    placeholder = {
                                        Text(
                                                when (selectedTab) {
                                                    0 -> "Search city, note, amount, or liters"
                                                    1 -> "Search oil change, note, or amount"
                                                    else -> "Search repair, category, note, or amount"
                                                },
                                                style = MaterialTheme.typography.bodyMedium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                                Icons.Outlined.Search,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                Icon(
                                                        Icons.Outlined.Close,
                                                        contentDescription = "Clear search",
                                                        modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    colors =
                                            OutlinedTextFieldDefaults.colors(
                                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                            )
                            )
                        }
                    }

                    val normalizedQuery = searchQuery.trim().lowercase(Locale.getDefault())
                    if (selectedTab == 1 && normalizedQuery.isEmpty()) {
                        val hasSchedule = nextOilChange > 0 && oilInterval > 0
                        val isOverdue = hasSchedule && kmsRemaining < 0
                        item(key = "current_oil_cycle_entry") {
                            val liveCycle =
                                    remember(
                                            vehicle.currentMileage,
                                            allFuelEntries,
                                            allMaintenanceEntries
                                    ) {
                                        computeCurrentOilCycle(
                                                currentMileage = vehicle.currentMileage,
                                                allFuelEntries = allFuelEntries,
                                                allMaintenanceEntries = allMaintenanceEntries
                                        )
                                    }
                            Box(
                                    modifier =
                                            Modifier.padding(
                                                    start = 16.dp,
                                                    end = 16.dp,
                                                    top = 4.dp,
                                                    bottom = 8.dp
                                            )
                                                    .clip(RoundedCornerShape(16.dp))
                            ) {
                                CurrentOilCycleLogItem(
                                        currentMileage = vehicle.currentMileage,
                                        nextOilMileage = if (hasSchedule) nextOilChange else 0.0,
                                        kmsRemaining = kmsRemaining,
                                        cycleCost = liveCycle.totalCycleCost,
                                        isOverdue = isOverdue,
                                        onClick = {
                                            haptics.performHapticFeedback(
                                                    HapticFeedbackType.TextHandleMove
                                            )
                                            onOpenOilCycleDetail(CURRENT_OIL_CYCLE_ID)
                                        }
                                )
                            }
                        }
                    }

                    val filteredEntries =
                            if (normalizedQuery.isEmpty()) tabEntries
                            else {
                                tabEntries.filter { (entry, _) ->
                                    if (entry is FuelEntry) {
                                        val hay =
                                                listOfNotNull(
                                                        entry.trip?.tripFrom,
                                                        entry.trip?.tripTo,
                                                        entry.trip?.tripVia,
                                                        entry.note,
                                                        formatEditableNumber(entry.amount),
                                                        formatEditableNumber(entry.liters),
                                                        formatEditableNumber(entry.mileage),
                                                        monthFormatter.format(Date(entry.date)),
                                                        if (!entry.countsAsFullTank()) "partial" else null
                                                ).joinToString(" ").lowercase(Locale.getDefault())
                                        hay.contains(normalizedQuery)
                                    } else {
                                        val m = entry as MaintenanceEntry
                                        val hay =
                                                listOfNotNull(
                                                        m.description,
                                                        MaintenanceCategory.label(m.type),
                                                        m.note,
                                                        formatEditableNumber(m.cost),
                                                        formatEditableNumber(m.mileage),
                                                        monthFormatter.format(Date(m.date))
                                                ).joinToString(" ").lowercase(Locale.getDefault())
                                        hay.contains(normalizedQuery)
                                    }
                                }
                            }

                    if (filteredEntries.isEmpty() && normalizedQuery.isNotEmpty()) {
                        item(key = "search_empty") {
                            EmptyStateCard(
                                    icon = Icons.Outlined.SearchOff,
                                    title = "No matching entries",
                                    description = "Nothing matched \"${searchQuery.trim()}\" in this tab.",
                                    actionText = "Clear search",
                                    onAction = { searchQuery = "" }
                            )
                        }
                    } else if (filteredEntries.isEmpty()) {
                        item {
                            val hasHistory =
                                    when (selectedTab) {
                                        0 -> allFuelEntries.isNotEmpty()
                                        1 -> allMaintenanceEntries.any { it.type == "OIL_CHANGE" }
                                        else -> allMaintenanceEntries.any { it.type != "OIL_CHANGE" }
                                    }
                            EmptyStateCard(
                                    icon = Icons.Outlined.History,
                                    title =
                                            "No ${listOf("fill-ups", "oil changes", "services")[selectedTab]} " +
                                                    when (selectedTimeFilter) {
                                                        TimeFilter.ONE_MONTH -> "in the last month"
                                                        TimeFilter.THREE_MONTHS ->
                                                                "in the last 3 months"
                                                        TimeFilter.SIX_MONTHS ->
                                                                "in the last 6 months"
                                                        TimeFilter.ONE_YEAR -> "in the last year"
                                                        TimeFilter.ALL_TIME -> "recorded"
                                                    },
                                    description =
                                            if (hasHistory)
                                                    "Choose All time to see earlier entries for ${vehicle.plateNumber}."
                                            else
                                                    "Add the first entry of this type for ${vehicle.plateNumber}.",
                                    actionText = logAction,
                                    onAction = { openEntry(selectedTab) }
                            )
                        }
                    } else {
                        // Group by Month Year
                        val grouped =
                                filteredEntries.groupBy { pair ->
                                    val date =
                                            if (pair.first is FuelEntry)
                                                    (pair.first as FuelEntry).date
                                            else (pair.first as MaintenanceEntry).date
                                    monthFormatter.format(Date(date))
                                }

                        grouped.forEach { (month, entries) ->
                            val monthTotal = entries.sumOf { (entry, _) ->
                                if (entry is FuelEntry) entry.amount
                                else (entry as MaintenanceEntry).cost
                            }
                            stickyHeader(key = "header_$month") {
                                Row(
                                        modifier =
                                                Modifier.fillMaxWidth()
                                                        .background(
                                                                MaterialTheme.colorScheme.background
                                                                        .copy(alpha = 0.92f)
                                                        )
                                                        .padding(
                                                                horizontal = 16.dp,
                                                                vertical = 8.dp
                                                        ),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                            month.uppercase(),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Black,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            letterSpacing = 1.sp
                                    )
                                    Text(
                                            "Rs. %,.0f".format(monthTotal),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            items(
                                    items = entries,
                                    key = { (entry, type) ->
                                        val syncId =
                                                if (entry is FuelEntry) entry.syncId
                                                else (entry as MaintenanceEntry).syncId
                                        "${type}_$syncId"
                                    }
                            ) { (entry, _) ->
                                SwipeableItem(
                                        onDelete = { logToDelete = entry },
                                        onEdit = {
                                            logToEdit = entry
                                            showLogModal = true
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        backgroundColor = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                ) {
                                    VehicleLogItem(entry) { preview = entry }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
        }

        // --- Modals ---

        preview?.let { item ->
            val previousMileage =
                    if (item is FuelEntry) {
                        allFuelEntries
                                .filter { it.mileage < item.mileage }
                                .maxByOrNull { it.mileage }
                                ?.mileage
                    } else null
            EntryPreview(
                    entry = item,
                    plate = vehicle?.plateNumber.orEmpty(),
                    vehicleName = vehicle?.name.orEmpty(),
                    oilInterval = oilInterval,
                    previousMileage = previousMileage,
                    allFuelEntries = allFuelEntries,
                    allMaintenanceEntries = allMaintenanceEntries,
                    onOpenOilDetail = onOpenOilCycleDetail,
                    onDismiss = { preview = null }
            ) {
                preview = null
                logToEdit = item
                showLogModal = true
            }
        }

        if (showLogModal) {
            val vehicleNamesById = remember(vehicles) { vehicles.associate { it.id to it.name } }
            val fleetSavedTrips = remember(fleetAllFuel, vehicleNamesById) {
                fleetAllFuel
                    .filter { it.trip != null }
                    .sortedByDescending { it.date }
                    .groupBy { entry ->
                        val t = requireNotNull(entry.trip)
                        "${t.tripFrom.trim().lowercase(Locale.getDefault())}|${t.tripTo.trim().lowercase(Locale.getDefault())}|${t.tripVia.orEmpty().trim().lowercase(Locale.getDefault())}|${kotlin.math.round(t.tripKm)}|${t.isRoundTrip == true}"
                    }
                    .values
                    .map { group ->
                        val latestTrip = requireNotNull(group.first().trip)
                        val names = group.mapNotNull { vehicleNamesById[it.vehicleId] }.distinct()
                        SavedTripOption(
                            trip = latestTrip,
                            vehicleNames = names,
                            usageCount = group.size
                        )
                    }
            }
            LogEntryModal(
                    previous = allFuelEntries,
                    savedTrips = fleetSavedTrips,
                    entry = logToEdit,
                    initialTab = initialEntryTab,
                    plate = vehicle?.plateNumber.orEmpty(),
                    vehicleType = vehicle?.type ?: "TRUCK",
                    avgKmPerLiter = if (recentAvgKmPerLiter > 0) recentAvgKmPerLiter else avgKmPerLiter,
                    currentOdometer = vehicle?.currentMileage ?: 0.0,
                    lastFuelPrice = lastFuelPrice,
                    onDismiss = {
                        showLogModal = false
                        logToEdit = null
                    },
                    onAddFuel = { mileage, liters, cost, date, trip, isFullTank, note ->
                        selectedTab = 0
                        viewModel.addFuelEntry(mileage, liters, cost, date, trip, isFullTank, note)
                    },
                    onAddService = { m, c, d, i, dt, category, note ->
                        selectedTab = if (i) 1 else 2
                        viewModel.addMaintenanceEntry(m, c, d, i, dt, category, note)
                    },
                    onUpdateFuel = { viewModel.updateFuelEntry(it) },
                    onUpdateService = { viewModel.updateMaintenanceEntry(it) }
            )
        }

        logToDelete?.let { entry ->
            val title = if (entry is FuelEntry) "Delete Fuel Entry" else "Delete Service Log"
            val message =
                    if (entry is FuelEntry) "Remove this fuel purchase of ${entry.liters}L?"
                    else "Remove this service log?"

            com.example.awancoalledger.ui.components.DeleteConfirmationDialog(
                    title = title,
                    message = message,
                    onConfirm = {
                        if (entry is FuelEntry) viewModel.deleteFuelEntry(entry)
                        else if (entry is MaintenanceEntry) viewModel.deleteMaintenanceEntry(entry)
                        logToDelete = null
                    },
                    onDismiss = { logToDelete = null }
            )
        }

        editingVehicle?.let { edited ->
            EditVehicleModal(
                    vehicle = edited,
                    defaultOilInterval = globalOilInterval,
                    onDismiss = { editingVehicle = null },
                    onUpdate = viewModel::updateVehicle,
                    onDelete = { viewModel.deleteVehicle(edited) }
            )
        }

        if (showAddVehicle) {
            AddVehicleModal(
                    defaultOilInterval = globalOilInterval,
                    onDismiss = { showAddVehicle = false },
                    onAdd = { n, p, t, m, pr, oilKm, tokenTax, fitness, permit, insurance ->
                        viewModel.addVehicle(
                                n,
                                p,
                                t,
                                m,
                                pr,
                                oilKm,
                                tokenTax,
                                fitness,
                                permit,
                                insurance
                        )
                    }
            )
        }
    }
}

@Composable
private fun GarageVehicleCard(
        vehicle: Vehicle,
        vehicles: List<Vehicle>,
        action: String,
        nextOilMileage: Double,
        kmsRemaining: Double,
        oilInterval: Double,
        isCustomOilInterval: Boolean,
        onSelect: (Int) -> Unit,
        onFleetOverview: () -> Unit,
        onEdit: () -> Unit,
        onLog: () -> Unit,
        onOpenCurrentCycle: () -> Unit
) {
    var picking by remember { mutableStateOf(false) }
    val muted = Color(0xFFCBD9EB)
    Column(
            Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF152A43))
                    .border(
                            BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            RoundedCornerShape(24.dp)
                    )
                    .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f)) {
                val pickerWidth = maxWidth
                val shape = RoundedCornerShape(18.dp)
                Surface(
                        onClick = { picking = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = shape,
                        color = Color.White.copy(alpha = 0.09f),
                        border =
                                BorderStroke(
                                        1.dp,
                                        Color.White.copy(alpha = if (picking) 0.65f else 0.24f)
                                )
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                                Modifier.size(40.dp)
                                        .background(
                                                Color.White.copy(alpha = 0.14f),
                                                RoundedCornerShape(12.dp)
                                        ),
                                contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                    vehicleTypeIcon(vehicle.type),
                                    null,
                                    tint = Color.White
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                    if (vehicle.isPrimary) "Primary vehicle" else "Switch vehicle",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = muted
                            )
                            Text(
                                    vehicle.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                            )
                            Text(
                                    vehicle.plateNumber,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = muted
                            )
                        }
                        Icon(
                                if (picking) Icons.Outlined.ExpandLess
                                else Icons.Outlined.ExpandMore,
                                null,
                                tint = muted
                        )
                    }
                }
                DropdownMenu(
                        expanded = picking,
                        onDismissRequest = { picking = false },
                        modifier = Modifier.width(pickerWidth).heightIn(max = 360.dp),
                        offset = androidx.compose.ui.unit.DpOffset(0.dp, 4.dp),
                        shape = shape,
                        containerColor = MaterialTheme.colorScheme.surface,
                        shadowElevation = 8.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    if (vehicles.size >= 2) {
                        DropdownMenuItem(
                                modifier =
                                        Modifier.padding(horizontal = 6.dp)
                                                .clip(RoundedCornerShape(12.dp)),
                                leadingIcon = {
                                    Icon(
                                            Icons.Outlined.GridView,
                                            null,
                                            tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                text = {
                                    Column(Modifier.padding(vertical = 4.dp)) {
                                        Text(
                                                "All vehicles",
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                                "Compare fleet spend & reminders",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    onFleetOverview()
                                    picking = false
                                }
                        )
                        HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                    vehicles.forEach { option ->
                        val selected = option.id == vehicle.id
                        val tint =
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                        DropdownMenuItem(
                                modifier =
                                        Modifier.padding(horizontal = 6.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                        if (selected) tint.copy(alpha = 0.12f)
                                                        else Color.Transparent
                                                ),
                                leadingIcon = {
                                    Icon(
                                            vehicleTypeIcon(option.type),
                                            null,
                                            tint = tint
                                    )
                                },
                                text = {
                                    Column(Modifier.padding(vertical = 4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(option.name, fontWeight = FontWeight.SemiBold)
                                            if (option.isPrimary) {
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                        "Primary",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Text(
                                                option.plateNumber,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                trailingIcon =
                                        if (selected)
                                                ({
                                                    Icon(
                                                            Icons.Outlined.Check,
                                                            "Selected vehicle",
                                                            tint = tint
                                                    )
                                                })
                                        else null,
                                onClick = {
                                    onSelect(option.id)
                                    picking = false
                                }
                        )
                    }
                }
            }
            IconButton(onClick = onEdit) {
                Icon(
                        Icons.Outlined.Edit,
                        "Edit vehicle",
                        tint = muted,
                        modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Odometer", color = muted, style = MaterialTheme.typography.labelMedium)
                Text(
                        String.format("%,.0f km", vehicle.currentMileage),
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                )
            }
            Button(
                    onClick = onLog,
                    colors =
                            ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF163550)
                            ),
                    contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Icon(Icons.Outlined.Add, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(action)
            }
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
        Spacer(Modifier.height(10.dp))

        val hasOilSchedule = nextOilMileage > 0 && oilInterval > 0
        val oilAccent =
                when {
                    !hasOilSchedule -> muted
                    kmsRemaining < 0 -> Color(0xFFFF6961)
                    kmsRemaining == 0.0 -> iOSOrange
                    kmsRemaining < 500 -> iOSOrange
                    else -> iOSGreen
                }
        val oilHeadline =
                when {
                    !hasOilSchedule -> "No oil change recorded"
                    kmsRemaining < 0 -> String.format("Oil change overdue by %,.0f km", -kmsRemaining)
                    kmsRemaining == 0.0 -> "Oil change due now"
                    else -> String.format("%,.0f km until oil change", kmsRemaining)
                }
        Column(
                Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenCurrentCycle)
                        .padding(vertical = 4.dp)
        ) {
            Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                        Icons.Outlined.OilBarrel,
                        contentDescription = null,
                        tint = oilAccent,
                        modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                            oilHeadline,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                    )
                    val oilCaption =
                            if (hasOilSchedule) {
                                val intervalTag = if (isCustomOilInterval) "custom" else "default"
                                String.format(
                                        "Due at %,.0f km · every %,.0f km (%s)",
                                        nextOilMileage,
                                        oilInterval,
                                        intervalTag
                                )
                            } else {
                                "Tap to view current cycle or log oil change"
                            }
                    Text(
                            oilCaption,
                            style = MaterialTheme.typography.labelSmall,
                            color = muted
                    )
                }
                Icon(
                        Icons.Outlined.ChevronRight,
                        contentDescription = "View current oil cycle",
                        tint = muted,
                        modifier = Modifier.size(18.dp)
                )
            }
            if (hasOilSchedule) {
                val remainingFraction = (kmsRemaining / oilInterval).coerceIn(0.0, 1.0).toFloat()
                Spacer(Modifier.height(8.dp))
                Box(
                        Modifier.fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.14f))
                ) {
                    if (remainingFraction > 0f) {
                        Box(
                                Modifier.fillMaxWidth(remainingFraction)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(oilAccent)
                        )
                    }
                }
            }
        }
        val docAlerts = remember(vehicle) { vehicle.documentExpiryAlerts() }
        if (docAlerts.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                    Modifier.fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .clickable(onClick = onEdit),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                docAlerts.forEach { alert ->
                    val pillColor = if (alert.isExpired) Color(0xFFFF6961) else iOSOrange
                    val timing =
                            when {
                                alert.isExpired -> "expired ${-alert.daysRemaining}d ago"
                                alert.daysRemaining == 0 -> "due today"
                                else -> "in ${alert.daysRemaining}d"
                            }
                    Surface(
                            shape = RoundedCornerShape(50),
                            color = pillColor.copy(alpha = 0.2f)
                    ) {
                        Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                    Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = pillColor,
                                    modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                    "${alert.label} $timing",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
