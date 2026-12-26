package com.example.awancoalledger.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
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
    var insightsOpen by remember { mutableStateOf(false) }
    var efficiencyOpen by remember(selectedVehicleId) { mutableStateOf(true) }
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
                    if (fleetPeriodFuel.any { it.trip?.tripCosts != null }) {
                        item(key = "fleet_transport") {
                            Box(Modifier.padding(horizontal = 16.dp)) { TransportReport(fleetPeriodFuel) }
                        }
                    }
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
                                    onOpenCurrentCycle = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenOilCycleDetail(CURRENT_OIL_CYCLE_ID)
                                    }
                            )

                            // ── Primary Log Action Button (anchored above Insights) ──────────
                            Button(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        openEntry(selectedTab)
                                    },
                                    modifier = Modifier.fillMaxWidth().height(52.dp),
                                    shape = RoundedCornerShape(30),
                                    colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp)
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                        logAction,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                )
                            }

                            // ── Collapsible Insights Section (default collapsed) ─────────────
                            val totalCost = fuelCost + maintenanceCost
                            val tripCount = remember(fuelEntries) {
                                fuelEntries.count { !it.isDeleted && it.trip?.tripCosts != null }
                            }
                            val periodShort = when (selectedTimeFilter) {
                                TimeFilter.ONE_MONTH -> "1M"
                                TimeFilter.THREE_MONTHS -> "3M"
                                TimeFilter.SIX_MONTHS -> "6M"
                                TimeFilter.ONE_YEAR -> "1Y"
                                TimeFilter.ALL_TIME -> "All"
                            }
                            val insightsSummary = remember(periodShort, avgKmPerLiter, tripCount) {
                                buildList {
                                    add(periodShort)
                                    if (avgKmPerLiter > 0) add("%.1f km/L".format(avgKmPerLiter))
                                    if (tripCount > 0) add(if (tripCount == 1) "1 trip" else "$tripCount trips")
                                }.joinToString(" · ")
                            }
                            Surface(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        insightsOpen = !insightsOpen
                                    },
                                    shape = RoundedCornerShape(22.dp),
                                    color = MaterialTheme.colorScheme.surface
                            ) {
                                Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                            Modifier.size(34.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                            contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                                Icons.Outlined.BarChart,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                                "Insights",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                                insightsSummary,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!insightsOpen) {
                                        Text(
                                                "Rs. %,.0f".format(totalCost),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.background,
                                            modifier = Modifier.size(30.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                    if (insightsOpen) Icons.Outlined.ExpandLess
                                                    else Icons.Outlined.ExpandMore,
                                                    contentDescription = if (insightsOpen) "Collapse insights" else "Expand insights",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(
                                    visible = insightsOpen,
                                    enter = expandVertically(),
                                    exit = shrinkVertically()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // ── Spend Summary Card ─────────────────────────────────────────────
                            Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = MaterialTheme.colorScheme.surface
                            ) {
                                val periodDelta = previousPeriodSpend?.takeIf { it > 0 && totalCost > 0 }?.let { prev ->
                                    ((totalCost - prev) / prev) * 100.0
                                }
                                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                                "TOTAL SPENT",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.9.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                        )
                                        GaragePeriodPicker(selectedTimeFilter, viewModel::setTimeFilter)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.Bottom) {
                                            Text(
                                                    "Rs.",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(bottom = 4.dp, end = 4.dp)
                                            )
                                            Text(
                                                    "%,.0f".format(totalCost),
                                                    fontSize = 31.sp,
                                                    lineHeight = 34.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    letterSpacing = (-0.5).sp
                                            )
                                        }
                                        periodDelta?.let { pct ->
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
                                                        Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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
                                                            fontWeight = FontWeight.Bold,
                                                            color = tint
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Split bar (Apple Storage inspired)
                                    val fuelShare = if (totalCost > 0) (fuelCost / totalCost).toFloat().coerceIn(0f, 1f) else 0f
                                    val fuelPct = (fuelShare * 100f).toInt()
                                    val maintPct = if (totalCost > 0) 100 - fuelPct else 0
                                    Spacer(Modifier.height(14.dp))
                                    Row(
                                            Modifier.fillMaxWidth()
                                                    .height(10.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(MaterialTheme.colorScheme.background),
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        if (totalCost > 0) {
                                            if (fuelShare > 0f) {
                                                Box(
                                                        Modifier.weight(fuelShare)
                                                                .fillMaxHeight()
                                                                .clip(RoundedCornerShape(0))
                                                                .background(iOSBlue)
                                                )
                                            }
                                            if (fuelShare < 1f) {
                                                Box(
                                                        Modifier.weight(1f - fuelShare)
                                                                .fillMaxHeight()
                                                                .clip(RoundedCornerShape(0))
                                                                .background(iOSOrange)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(Modifier.size(8.dp).clip(CircleShape).background(iOSBlue))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                        if (totalCost > 0) "Fuel · $fuelPct%" else "Fuel",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                    "Rs. %,.0f".format(fuelCost),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(Modifier.size(8.dp).clip(CircleShape).background(iOSOrange))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                        if (totalCost > 0) "Maintenance · $maintPct%" else "Maintenance",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                    "Rs. %,.0f".format(maintenanceCost),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    val metricItems = buildList {
                                        if (periodFuelLiters > 0) add("Liters" to "%,.1f L".format(periodFuelLiters))
                                        if (periodAvgFuelPrice > 0) add("Avg/L" to "Rs. %,.0f".format(periodAvgFuelPrice))
                                        if (periodDistanceKm > 0) add("Distance" to "%,.0f km".format(periodDistanceKm))
                                        if (periodCostPerKm > 0) add("Cost/km" to "Rs. %,.1f".format(periodCostPerKm))
                                    }
                                    if (metricItems.isNotEmpty()) {
                                        Spacer(Modifier.height(14.dp))
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                                        Spacer(Modifier.height(12.dp))
                                        Row(Modifier.fillMaxWidth()) {
                                            metricItems.forEach { (label, value) ->
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                            label,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                            value,
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            TransportReport(fuelEntries)

                            // ── Fuel Efficiency & Chart Card ──────────────────────────────────
                            Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = MaterialTheme.colorScheme.surface
                            ) {
                                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                                    Row(
                                            Modifier.fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        efficiencyOpen = !efficiencyOpen
                                                    },
                                            verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                    "FUEL EFFICIENCY",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.9.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Row(
                                                    verticalAlignment = Alignment.Bottom,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (avgKmPerLiter > 0) {
                                                    Row(verticalAlignment = Alignment.Bottom) {
                                                        Text(
                                                                "%.1f".format(avgKmPerLiter),
                                                                fontSize = 26.sp,
                                                                lineHeight = 28.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                letterSpacing = (-0.5).sp
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(
                                                                "km/L",
                                                                style = MaterialTheme.typography.labelLarge,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.padding(bottom = 3.dp)
                                                        )
                                                    }
                                                } else {
                                                    Text(
                                                            "Not enough data",
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (recentAvgKmPerLiter > 0) {
                                                    Surface(
                                                            shape = RoundedCornerShape(50),
                                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                                            modifier = Modifier.padding(bottom = 2.dp)
                                                    ) {
                                                        Text(
                                                                "Last 4: %.1f".format(recentAvgKmPerLiter),
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.background,
                                                modifier = Modifier.size(32.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                        if (efficiencyOpen) Icons.Outlined.ExpandLess
                                                        else Icons.Outlined.ExpandMore,
                                                        if (efficiencyOpen) "Collapse" else "Expand",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }

                                    AnimatedVisibility(
                                            visible = efficiencyOpen,
                                            enter = expandVertically(),
                                            exit = shrinkVertically()
                                    ) {
                                        Column(Modifier.padding(top = 14.dp)) {
                                            if (efficiencyPoints.size >= 2) {
                                                InteractiveEfficiencyGraph(
                                                        points = efficiencyPoints,
                                                        lineColor = MaterialTheme.colorScheme.primary,
                                                        avgKmPerLiter = avgKmPerLiter
                                                )
                                            } else {
                                                Text(
                                                        when {
                                                            fuelEntries.isEmpty() ->
                                                                    "Log two full-tank fill-ups to plot km/L."
                                                            fuelEntries.size == 1 ->
                                                                    "Add another full-tank fill-up with a higher odometer reading to plot km/L."
                                                            else ->
                                                                    "Need at least two full-tank fill-ups with different odometer readings to plot the trend."
                                                        },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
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
        nextOilMileage: Double,
        kmsRemaining: Double,
        oilInterval: Double,
        isCustomOilInterval: Boolean,
        onSelect: (Int) -> Unit,
        onFleetOverview: () -> Unit,
        onEdit: () -> Unit,
        onOpenCurrentCycle: () -> Unit
) {
    var picking by remember { mutableStateOf(false) }
    val muted = Color(0xFFB8C7DB)
    Column(
            Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color(0xFF131E2C))
                    .border(
                            BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            RoundedCornerShape(26.dp)
                    )
                    .padding(18.dp)
    ) {
        // Top row: compact vehicle switcher pill + circular edit button
        Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BoxWithConstraints(Modifier.weight(1f)) {
                val pickerWidth = maxWidth.coerceAtLeast(240.dp)
                val shape = RoundedCornerShape(18.dp)
                Surface(
                        onClick = { picking = true },
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.09f),
                        border =
                                BorderStroke(
                                        1.dp,
                                        Color.White.copy(alpha = if (picking) 0.55f else 0.16f)
                                )
                ) {
                    Row(
                            Modifier.padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                                Modifier.size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                    vehicleTypeIcon(vehicle.type),
                                    null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                                vehicle.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                        )
                        if (vehicle.plateNumber.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                    "· ${vehicle.plateNumber}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Icon(
                                if (picking) Icons.Outlined.ExpandLess
                                else Icons.Outlined.ExpandMore,
                                null,
                                tint = muted,
                                modifier = Modifier.size(18.dp)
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
            Surface(
                    onClick = onEdit,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.09f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                            Icons.Outlined.Edit,
                            "Edit vehicle",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        // Hero Odometer centerpiece
        Column(Modifier.fillMaxWidth()) {
            Text(
                    "ODOMETER",
                    color = muted,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                        String.format("%,.0f", vehicle.currentMileage),
                        color = Color.White,
                        fontSize = 36.sp,
                        lineHeight = 38.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.8).sp,
                        maxLines = 1
                )
                Spacer(Modifier.width(6.dp))
                Text(
                        "km",
                        color = muted,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(18.dp))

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
                    kmsRemaining < 0 -> String.format("Overdue by %,.0f km", -kmsRemaining)
                    kmsRemaining == 0.0 -> "Oil change due now"
                    else -> String.format("%,.0f km until oil change", kmsRemaining)
                }
        val remainingFraction =
                if (hasOilSchedule) (kmsRemaining / oilInterval).coerceIn(0.0, 1.0).toFloat() else 0f
        val remainingPct = (remainingFraction * 100f).toInt()
        Surface(
                onClick = onOpenCurrentCycle,
                shape = RoundedCornerShape(18.dp),
                color = Color.White.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
        ) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                            Modifier.size(30.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(oilAccent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                    ) {
                        Icon(
                                Icons.Outlined.OilBarrel,
                                contentDescription = null,
                                tint = oilAccent,
                                modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                                oilHeadline,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                        )
                        val oilCaption =
                                if (hasOilSchedule) {
                                    val intervalTag = if (isCustomOilInterval) "custom" else "default"
                                    String.format(
                                            "Due %,.0f km · %,.0f km %s cycle",
                                            nextOilMileage,
                                            oilInterval,
                                            intervalTag
                                    )
                                } else {
                                    "Tap to view cycle or log oil change"
                                }
                        Text(
                                oilCaption,
                                style = MaterialTheme.typography.labelSmall,
                                color = muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (hasOilSchedule) {
                        Surface(
                                shape = RoundedCornerShape(50),
                                color = oilAccent.copy(alpha = 0.18f)
                        ) {
                            Text(
                                    "$remainingPct%",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = oilAccent
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = "View current oil cycle",
                            tint = muted,
                            modifier = Modifier.size(18.dp)
                    )
                }
                if (hasOilSchedule) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                            Modifier.fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.12f))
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
