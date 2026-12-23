package com.example.awancoalledger.viewmodel.features

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.awancoalledger.data.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Calendar

enum class TimeFilter { ONE_MONTH, THREE_MONTHS, SIX_MONTHS, ONE_YEAR, ALL_TIME }

object MaintenanceCategory {
    const val OIL_CHANGE = "OIL_CHANGE"
    const val TIRES = "TIRES"
    const val ENGINE = "ENGINE"
    const val BRAKES = "BRAKES"
    const val BATTERY = "BATTERY"
    const val ELECTRICAL = "ELECTRICAL"
    const val BODY = "BODY"
    const val PERMIT_TAX = "PERMIT_TAX"
    const val OTHER = "OTHER"

    val serviceOptions: List<Pair<String, String>> = listOf(
        TIRES to "Tires",
        ENGINE to "Engine",
        BRAKES to "Brakes",
        BATTERY to "Battery",
        ELECTRICAL to "Electrical",
        BODY to "Body",
        PERMIT_TAX to "Permit / Tax",
        OTHER to "Other"
    )

    fun label(type: String): String = when (type) {
        OIL_CHANGE -> "Oil change"
        TIRES -> "Tires"
        ENGINE -> "Engine"
        BRAKES -> "Brakes"
        BATTERY -> "Battery"
        ELECTRICAL -> "Electrical"
        BODY -> "Body"
        PERMIT_TAX -> "Permit / Tax"
        else -> "Other"
    }
}

data class EfficiencyPoint(
    val date: Long,
    val mileage: Double,
    val liters: Double,
    val kmPerLiter: Float
)

data class VehicleDocumentAlert(
    val label: String,
    val expiryMillis: Long,
    val daysRemaining: Int
) {
    val isExpired: Boolean get() = daysRemaining < 0
}

private fun startOfLocalDay(millis: Long): Long =
    Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

private fun endOfLocalDay(millis: Long): Long =
    Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

fun Vehicle.documentExpiryAlerts(nowMillis: Long = System.currentTimeMillis()): List<VehicleDocumentAlert> {
    val todayStart = startOfLocalDay(nowMillis)
    val docs = listOf(
        "Token tax" to tokenTaxExpiry,
        "Fitness" to fitnessExpiry,
        "Route permit" to routePermitExpiry,
        "Insurance" to insuranceExpiry
    )
    return docs.mapNotNull { (label, expiry) ->
        if (expiry == null || expiry <= 0L) return@mapNotNull null
        val expiryStart = startOfLocalDay(expiry)
        val days = Math.round((expiryStart - todayStart) / 86_400_000.0).toInt()
        if (days <= 30) VehicleDocumentAlert(label, expiry, days) else null
    }.sortedBy { it.daysRemaining }
}

data class VehicleFleetSummary(
    val vehicle: Vehicle,
    val fuelCost: Double,
    val maintenanceCost: Double,
    val totalCost: Double,
    val liters: Double,
    val distanceKm: Double,
    val costPerKm: Double,
    val avgKmPerLiter: Double,
    val hasOilSchedule: Boolean,
    val kmsRemainingForOilChange: Double
)

@OptIn(ExperimentalCoroutinesApi::class)
class VehicleViewModel(
    private val repository: LedgerRepository,
    private val syncManager: SyncManager,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val allVehicles = repository.getAllVehicles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedVehicleId = MutableStateFlow<Int?>(null)
    val selectedVehicleId: StateFlow<Int?> = _selectedVehicleId.asStateFlow()

    private val _selectedTimeFilter = MutableStateFlow(TimeFilter.ONE_MONTH)
    val selectedTimeFilter: StateFlow<TimeFilter> = _selectedTimeFilter.asStateFlow()

    private val _fleetOverviewMode = MutableStateFlow(false)
    val fleetOverviewMode: StateFlow<Boolean> = _fleetOverviewMode.asStateFlow()

    fun selectVehicle(id: Int?) {
        _selectedVehicleId.value = id
        if (id != null) _fleetOverviewMode.value = false
    }

    fun setFleetOverviewMode(enabled: Boolean) {
        _fleetOverviewMode.value = enabled
    }
    
    fun setTimeFilter(filter: TimeFilter) { _selectedTimeFilter.value = filter }

    private fun getStartTimeForFilter(filter: TimeFilter): Long {
        if (filter == TimeFilter.ALL_TIME) return 0L
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        when (filter) {
            TimeFilter.ONE_MONTH -> cal.add(Calendar.MONTH, -1)
            TimeFilter.THREE_MONTHS -> cal.add(Calendar.MONTH, -3)
            TimeFilter.SIX_MONTHS -> cal.add(Calendar.MONTH, -6)
            TimeFilter.ONE_YEAR -> cal.add(Calendar.YEAR, -1)
            else -> {}
        }
        return cal.timeInMillis
    }

    private fun getPeriodUpperBound(filter: TimeFilter): Long =
        if (filter == TimeFilter.ALL_TIME) Long.MAX_VALUE
        else endOfLocalDay(System.currentTimeMillis())

    fun ensureVehicleSelectedForOilChange(oilChangeId: Int) {
        if (_selectedVehicleId.value != null) return
        viewModelScope.launch {
            if (oilChangeId > 0) {
                val match = repository.getAllMaintenanceEntriesList()
                    .find { it.id == oilChangeId && !it.isDeleted }
                if (match != null) {
                    _selectedVehicleId.value = match.vehicleId
                    return@launch
                }
            }
            val vehicles = repository.getAllVehicles().firstOrNull().orEmpty()
            val fallback = vehicles.find { it.isPrimary } ?: vehicles.firstOrNull()
            if (fallback != null) {
                _selectedVehicleId.value = fallback.id
            }
        }
    }

    val selectedVehicle: StateFlow<Vehicle?> = _selectedVehicleId.flatMapLatest { id ->
        if (id == null) kotlinx.coroutines.flow.flowOf(null) else allVehicles.map { list -> list.find { it.id == id } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allFuelEntries: StateFlow<List<FuelEntry>> = _selectedVehicleId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.getFuelEntriesForVehicle(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allMaintenanceEntries: StateFlow<List<MaintenanceEntry>> = _selectedVehicleId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.getMaintenanceEntriesForVehicle(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestFuelEntry: StateFlow<FuelEntry?> = allFuelEntries.map { entries ->
        entries.maxByOrNull { it.mileage }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val globalOilChangeInterval = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getOilChangeInterval().takeIf { v -> v > 0 }?.toDouble() ?: 3000.0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 3000.0)

    val isCustomOilInterval: StateFlow<Boolean> = selectedVehicle.map { vehicle ->
        vehicle?.oilChangeIntervalKm?.let { it.isFinite() && it > 0.0 } == true
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val oilChangeInterval: StateFlow<Double> = combine(selectedVehicle, globalOilChangeInterval) { vehicle, fallback ->
        vehicle?.oilChangeIntervalKm?.takeIf { it.isFinite() && it > 0.0 } ?: fallback
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 3000.0)

    val lastOilChangeMileage = allMaintenanceEntries.map { entries ->
        entries.filter { it.type == "OIL_CHANGE" && it.mileage > 0 }.maxByOrNull { it.mileage }?.mileage
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val nextOilChangeMileage = kotlinx.coroutines.flow.combine(lastOilChangeMileage, oilChangeInterval) { mileage, interval ->
        if (mileage != null && mileage > 0 && interval > 0) mileage + interval else 0.0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val currentVehicleMileage = selectedVehicle.map { vehicle ->
        vehicle?.currentMileage ?: 0.0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val kmsRemainingForOilChange = kotlinx.coroutines.flow.combine(nextOilChangeMileage, currentVehicleMileage) { next, current ->
        if (next > 0) next - current else 0.0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    private val periodStart = selectedTimeFilter.map(::getStartTimeForFilter)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), getStartTimeForFilter(selectedTimeFilter.value))

    val periodFuelEntries = combine(allFuelEntries, selectedTimeFilter, periodStart) { entries, filter, start ->
        val end = getPeriodUpperBound(filter)
        entries.filter { it.date in start..end }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val periodMaintenanceEntries = combine(allMaintenanceEntries, selectedTimeFilter, periodStart) { entries, filter, start ->
        val end = getPeriodUpperBound(filter)
        entries.filter { it.date in start..end }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val periodFuelLiters: StateFlow<Double> = periodFuelEntries.map { entries ->
        entries.sumOf { it.liters }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val periodAvgFuelPrice: StateFlow<Double> = periodFuelEntries.map { entries ->
        val priced = entries.filter { it.liters > 0 && it.amount > 0 }
        val liters = priced.sumOf { it.liters }
        val amount = priced.sumOf { it.amount }
        if (liters > 0 && amount > 0) amount / liters else 0.0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val periodDistanceKm: StateFlow<Double> = combine(allFuelEntries, periodFuelEntries, periodStart) { all, filtered, start ->
        val sorted = fuelSeriesWithAnchor(all, filtered, start)
        if (sorted.size < 2) return@combine 0.0
        (sorted.last().mileage - sorted.first().mileage).coerceAtLeast(0.0)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val periodCostPerKm: StateFlow<Double> = combine(periodFuelEntries, periodMaintenanceEntries, periodDistanceKm) { fuel, maint, distance ->
        if (distance <= 0) return@combine 0.0
        (fuel.sumOf { it.amount } + maint.sumOf { it.cost }) / distance
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val previousPeriodSpend: StateFlow<Double?> = combine(
        allFuelEntries,
        allMaintenanceEntries,
        selectedTimeFilter,
        periodStart
    ) { fuel, maint, filter, start ->
        if (filter == TimeFilter.ALL_TIME || start <= 0L) return@combine null
        val prevCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        when (filter) {
            TimeFilter.ONE_MONTH -> prevCal.add(Calendar.MONTH, -2)
            TimeFilter.THREE_MONTHS -> prevCal.add(Calendar.MONTH, -6)
            TimeFilter.SIX_MONTHS -> prevCal.add(Calendar.MONTH, -12)
            TimeFilter.ONE_YEAR -> prevCal.add(Calendar.YEAR, -2)
            TimeFilter.ALL_TIME -> return@combine null
        }
        val prevStart = prevCal.timeInMillis
        val prevFuel = fuel.filter { it.date in prevStart until start }.sumOf { it.amount }
        val prevMaint = maint.filter { it.date in prevStart until start }.sumOf { it.cost }
        val total = prevFuel + prevMaint
        if (total > 0) total else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val lastFuelPricePerLiter: StateFlow<Double?> = allFuelEntries.map { entries ->
        entries
            .filter { it.liters > 0 && it.amount > 0 }
            .maxByOrNull { it.date }
            ?.let { it.amount / it.liters }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val fleetAllFuelEntries: StateFlow<List<FuelEntry>> = repository.getAllFuelEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fleetAllMaintenanceEntries: StateFlow<List<MaintenanceEntry>> = repository.getAllMaintenanceEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fleetPeriodFuelEntries: StateFlow<List<FuelEntry>> = combine(
        fleetAllFuelEntries,
        allVehicles,
        selectedTimeFilter,
        periodStart
    ) { entries, vehicles, filter, start ->
        val activeIds = vehicles.map { it.id }.toSet()
        val end = getPeriodUpperBound(filter)
        entries.filter { it.vehicleId in activeIds && it.date in start..end }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fleetPeriodMaintenanceEntries: StateFlow<List<MaintenanceEntry>> = combine(
        fleetAllMaintenanceEntries,
        allVehicles,
        selectedTimeFilter,
        periodStart
    ) { entries, vehicles, filter, start ->
        val activeIds = vehicles.map { it.id }.toSet()
        val end = getPeriodUpperBound(filter)
        entries.filter { it.vehicleId in activeIds && it.date in start..end }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun computeFullTankPoints(sorted: List<FuelEntry>): List<EfficiencyPoint> {
        val points = mutableListOf<EfficiencyPoint>()
        var anchorMileage: Double? = null
        var pendingLiters = 0.0
        for (entry in sorted) {
            if (anchorMileage == null) {
                if (entry.countsAsFullTank()) {
                    anchorMileage = entry.mileage
                    pendingLiters = 0.0
                }
            } else {
                pendingLiters += entry.liters
                if (entry.countsAsFullTank()) {
                    val distance = entry.mileage - anchorMileage
                    if (distance > 0 && pendingLiters > 0) {
                        points.add(
                            EfficiencyPoint(
                                date = entry.date,
                                mileage = entry.mileage,
                                liters = pendingLiters,
                                kmPerLiter = (distance / pendingLiters).toFloat()
                            )
                        )
                    }
                    anchorMileage = entry.mileage
                    pendingLiters = 0.0
                }
            }
        }
        return points
    }

    private fun computeFullTankSegments(sorted: List<FuelEntry>): List<Pair<Double, Double>> {
        val segments = mutableListOf<Pair<Double, Double>>()
        var anchorMileage: Double? = null
        var pendingLiters = 0.0
        for (entry in sorted) {
            if (anchorMileage == null) {
                if (entry.countsAsFullTank()) {
                    anchorMileage = entry.mileage
                    pendingLiters = 0.0
                }
            } else {
                pendingLiters += entry.liters
                if (entry.countsAsFullTank()) {
                    val distance = entry.mileage - anchorMileage
                    if (distance > 0 && pendingLiters > 0) {
                        segments.add(distance to pendingLiters)
                    }
                    anchorMileage = entry.mileage
                    pendingLiters = 0.0
                }
            }
        }
        return segments
    }

    private fun computeAvgKmPerLiter(sorted: List<FuelEntry>): Double {
        val segments = computeFullTankSegments(sorted)
        if (segments.isEmpty()) return 0.0
        val totalDistance = segments.sumOf { it.first }
        val totalLiters = segments.sumOf { it.second }
        return if (totalDistance > 0 && totalLiters > 0) totalDistance / totalLiters else 0.0
    }

    private fun fuelSeriesWithAnchor(
        all: List<FuelEntry>,
        filtered: List<FuelEntry>,
        start: Long
    ): List<FuelEntry> {
        val sortedFiltered = filtered
            .filter { it.mileage > 0 }
            .sortedWith(compareBy({ it.mileage }, { it.date }, { it.id }))
        if (sortedFiltered.isEmpty()) return emptyList()
        if (start <= 0L) return sortedFiltered
        val firstMileage = sortedFiltered.first().mileage
        val prePeriod = all.filter { it.mileage > 0 && it.date < start && it.mileage < firstMileage }
        val anchor = prePeriod
            .filter { it.countsAsFullTank() }
            .maxWithOrNull(compareBy({ it.mileage }, { it.date }, { it.id }))
            ?: prePeriod.maxWithOrNull(compareBy({ it.mileage }, { it.date }, { it.id }))
            ?: return sortedFiltered
        val prePeriodPartials = prePeriod
            .filter { !it.countsAsFullTank() && it.id != anchor.id && it.mileage >= anchor.mileage }
            .sortedWith(compareBy({ it.mileage }, { it.date }, { it.id }))
        return (listOf(anchor) + prePeriodPartials + sortedFiltered)
            .sortedWith(compareBy({ it.mileage }, { it.date }, { it.id }))
    }

    val fuelEfficiencyPoints: StateFlow<List<EfficiencyPoint>> = combine(allFuelEntries, periodFuelEntries, periodStart) { all, filtered, start ->
        val sorted = fuelSeriesWithAnchor(all, filtered, start)
        if (sorted.size < 2) return@combine emptyList<EfficiencyPoint>()
        computeFullTankPoints(sorted)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fuelEfficiencyTrend: StateFlow<List<Float>> = fuelEfficiencyPoints.map { points ->
        points.map { it.kmPerLiter }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fleetSummaries: StateFlow<List<VehicleFleetSummary>> = combine(
        allVehicles,
        fleetAllFuelEntries,
        fleetAllMaintenanceEntries,
        selectedTimeFilter,
        periodStart,
        globalOilChangeInterval
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val vehicles = values[0] as List<Vehicle>
        @Suppress("UNCHECKED_CAST")
        val allFuel = values[1] as List<FuelEntry>
        @Suppress("UNCHECKED_CAST")
        val allMaint = values[2] as List<MaintenanceEntry>
        val filter = values[3] as TimeFilter
        val start = values[4] as Long
        val globalInterval = values[5] as Double
        val end = getPeriodUpperBound(filter)
        val fuelByVehicle = allFuel.groupBy { it.vehicleId }
        val maintByVehicle = allMaint.groupBy { it.vehicleId }
        vehicles.map { v ->
            val vAllFuel = fuelByVehicle[v.id].orEmpty()
            val vPeriodFuel = vAllFuel.filter { it.date in start..end }
            val vAllMaint = maintByVehicle[v.id].orEmpty()
            val vPeriodMaint = vAllMaint.filter { it.date in start..end }

            val fuelCost = vPeriodFuel.sumOf { it.amount }
            val maintCost = vPeriodMaint.sumOf { it.cost }
            val totalCost = fuelCost + maintCost
            val liters = vPeriodFuel.sumOf { it.liters }

            val series = fuelSeriesWithAnchor(vAllFuel, vPeriodFuel, start)
            val distance = if (series.size >= 2) (series.last().mileage - series.first().mileage).coerceAtLeast(0.0) else 0.0
            val avgKmPerL = computeAvgKmPerLiter(series)
            val costPerKm = if (distance > 0) totalCost / distance else 0.0

            val interval = v.oilChangeIntervalKm?.takeIf { it.isFinite() && it > 0.0 } ?: globalInterval
            val lastOil = vAllMaint.filter { it.type == MaintenanceCategory.OIL_CHANGE && it.mileage > 0 }.maxByOrNull { it.mileage }?.mileage
            val hasSchedule = lastOil != null && lastOil > 0 && interval > 0.0
            val remaining = if (hasSchedule) (lastOil + interval) - v.currentMileage else 0.0

            VehicleFleetSummary(
                vehicle = v,
                fuelCost = fuelCost,
                maintenanceCost = maintCost,
                totalCost = totalCost,
                liters = liters,
                distanceKm = distance,
                costPerKm = costPerKm,
                avgKmPerLiter = avgKmPerL,
                hasOilSchedule = hasSchedule,
                kmsRemainingForOilChange = remaining
            )
        }.sortedByDescending { it.totalCost }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private suspend fun clearOtherPrimaryVehicles(excludeId: Int?, now: Long) {
        val allVehiclesList = repository.getAllVehicles().firstOrNull() ?: emptyList()
        allVehiclesList.forEach { v ->
            if (v.id != excludeId && v.isPrimary) {
                val updated = v.copy(isPrimary = false, lastUpdated = now)
                repository.insertVehicle(updated)
                syncManager.uploadVehicle(updated)
            }
        }
    }

    fun addVehicle(
        name: String,
        registration: String,
        type: String,
        initialMileage: Double = 0.0,
        isPrimary: Boolean = false,
        oilChangeIntervalKm: Double? = null,
        tokenTaxExpiry: Long? = null,
        fitnessExpiry: Long? = null,
        routePermitExpiry: Long? = null,
        insuranceExpiry: Long? = null
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (isPrimary) {
                clearOtherPrimaryVehicles(excludeId = null, now = now)
            }
            val v = Vehicle(
                name = name.trim(),
                plateNumber = registration.trim(),
                type = type,
                currentMileage = initialMileage,
                isPrimary = isPrimary,
                lastUpdated = now,
                oilChangeIntervalKm = oilChangeIntervalKm?.takeIf { it.isFinite() && it > 0 },
                tokenTaxExpiry = tokenTaxExpiry?.takeIf { it > 0 },
                fitnessExpiry = fitnessExpiry?.takeIf { it > 0 },
                routePermitExpiry = routePermitExpiry?.takeIf { it > 0 },
                insuranceExpiry = insuranceExpiry?.takeIf { it > 0 }
            )
            val insertedId = repository.insertVehicle(v)
            syncManager.uploadVehicle(v)
            _selectedVehicleId.value = insertedId.toInt()
            _fleetOverviewMode.value = false
        }
    }

    fun updateVehicle(vehicle: Vehicle) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (vehicle.isPrimary) {
                clearOtherPrimaryVehicles(excludeId = vehicle.id, now = now)
            }
            val updated = vehicle.copy(
                name = vehicle.name.trim(),
                plateNumber = vehicle.plateNumber.trim(),
                lastUpdated = now
            )
            repository.insertVehicle(updated)
            syncManager.uploadVehicle(updated)
        }
    }

    fun deleteVehicle(vehicle: Vehicle) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val fuelToDelete = repository.getAllFuelEntriesList()
                .filter { it.vehicleId == vehicle.id && !it.isDeleted }
            fuelToDelete.forEach { entry ->
                val deletedEntry = entry.copy(isDeleted = true, lastUpdated = now)
                repository.insertFuelEntry(deletedEntry)
                syncManager.deleteFuelEntry(deletedEntry)
            }
            val maintToDelete = repository.getAllMaintenanceEntriesList()
                .filter { it.vehicleId == vehicle.id && !it.isDeleted }
            maintToDelete.forEach { entry ->
                val deletedEntry = entry.copy(isDeleted = true, lastUpdated = now)
                repository.insertMaintenanceEntry(deletedEntry)
                syncManager.deleteMaintenanceEntry(deletedEntry)
            }
            val deleted = vehicle.copy(isDeleted = true, lastUpdated = now)
            repository.insertVehicle(deleted)
            syncManager.deleteVehicle(deleted)
            if (_selectedVehicleId.value == vehicle.id) {
                _selectedVehicleId.value = null
            }
        }
    }

    fun setPrimaryVehicle(vehicleId: Int) {
        viewModelScope.launch {
            val allVehiclesList = repository.getAllVehicles().firstOrNull() ?: emptyList()
            allVehiclesList.forEach { v ->
                val isPrimary = v.id == vehicleId
                if (v.isPrimary != isPrimary) {
                    val updated = v.copy(isPrimary = isPrimary, lastUpdated = System.currentTimeMillis())
                    repository.insertVehicle(updated)
                    syncManager.uploadVehicle(updated)
                }
            }
        }
    }

    fun addFuelEntry(
        mileage: Double,
        liters: Double,
        amount: Double,
        date: Long = System.currentTimeMillis(),
        trip: FuelTrip? = null,
        isFullTank: Boolean = true,
        note: String? = null
    ) {
        val vId = _selectedVehicleId.value ?: return
        viewModelScope.launch {
            val vehicle = repository.getVehicleById(vId)?.takeUnless { it.isDeleted } ?: return@launch
            val entry = FuelEntry(
                vehicleId = vId,
                mileage = mileage,
                liters = liters,
                amount = amount,
                date = date,
                trip = trip,
                isFullTank = isFullTank,
                note = note?.trim()?.takeIf { it.isNotEmpty() }
            )
            repository.insertFuelEntry(entry)
            syncManager.uploadFuelEntry(entry)

            if (mileage > vehicle.currentMileage) {
                val updated = vehicle.copy(currentMileage = mileage, lastUpdated = System.currentTimeMillis())
                repository.insertVehicle(updated)
                syncManager.uploadVehicle(updated)
            }
        }
    }

    fun updateFuelEntry(entry: FuelEntry) {
        viewModelScope.launch {
            val previousMileage = repository.getAllFuelEntriesList()
                .find { it.id == entry.id }?.mileage
            val updated = entry.copy(
                note = entry.note?.trim()?.takeIf { it.isNotEmpty() },
                lastUpdated = System.currentTimeMillis()
            )
            repository.insertFuelEntry(updated)
            syncManager.uploadFuelEntry(updated)
            syncVehicleMileageOnUpdate(entry.vehicleId, previousMileage, entry.mileage)
        }
    }

    fun deleteFuelEntry(entry: FuelEntry) {
        viewModelScope.launch {
            val deleted = entry.copy(isDeleted = true, lastUpdated = System.currentTimeMillis())
            repository.insertFuelEntry(deleted)
            syncManager.deleteFuelEntry(deleted)
            val currentMileage = repository.getVehicleById(entry.vehicleId)?.currentMileage
            if (currentMileage != null && entry.mileage >= currentMileage) {
                recalculateVehicleMileage(entry.vehicleId)
            }
        }
    }

    fun addMaintenanceEntry(
        mileage: Double,
        cost: Double,
        description: String,
        isOilChange: Boolean,
        date: Long = System.currentTimeMillis(),
        category: String = MaintenanceCategory.OTHER,
        note: String? = null
    ) {
        val vId = _selectedVehicleId.value ?: return
        viewModelScope.launch {
            val vehicle = repository.getVehicleById(vId)?.takeUnless { it.isDeleted } ?: return@launch
            val entry = MaintenanceEntry(
                vehicleId = vId,
                mileage = mileage,
                cost = cost,
                description = description,
                type = if (isOilChange) MaintenanceCategory.OIL_CHANGE else category,
                date = date,
                note = note?.trim()?.takeIf { it.isNotEmpty() }
            )
            repository.insertMaintenanceEntry(entry)
            syncManager.uploadMaintenanceEntry(entry)

            if (mileage > vehicle.currentMileage) {
                val updated = vehicle.copy(currentMileage = mileage, lastUpdated = System.currentTimeMillis())
                repository.insertVehicle(updated)
                syncManager.uploadVehicle(updated)
            }
        }
    }

    fun updateMaintenanceEntry(entry: MaintenanceEntry) {
        viewModelScope.launch {
            val previousMileage = repository.getAllMaintenanceEntriesList()
                .find { it.id == entry.id }?.mileage
            val updated = entry.copy(
                note = entry.note?.trim()?.takeIf { it.isNotEmpty() },
                lastUpdated = System.currentTimeMillis()
            )
            repository.insertMaintenanceEntry(updated)
            syncManager.uploadMaintenanceEntry(updated)
            syncVehicleMileageOnUpdate(entry.vehicleId, previousMileage, entry.mileage)
        }
    }

    fun deleteMaintenanceEntry(entry: MaintenanceEntry) {
        viewModelScope.launch {
            val deleted = entry.copy(isDeleted = true, lastUpdated = System.currentTimeMillis())
            repository.insertMaintenanceEntry(deleted)
            syncManager.deleteMaintenanceEntry(deleted)
            val currentMileage = repository.getVehicleById(entry.vehicleId)?.currentMileage
            if (currentMileage != null && entry.mileage >= currentMileage) {
                recalculateVehicleMileage(entry.vehicleId)
            }
        }
    }

    private suspend fun syncVehicleMileageOnUpdate(vehicleId: Int, previousMileage: Double?, newMileage: Double) {
        val vehicle = repository.getVehicleById(vehicleId)?.takeUnless { it.isDeleted } ?: return
        if (newMileage > vehicle.currentMileage) {
            val updated = vehicle.copy(currentMileage = newMileage, lastUpdated = System.currentTimeMillis())
            repository.insertVehicle(updated)
            syncManager.uploadVehicle(updated)
        } else if (previousMileage != null && previousMileage >= vehicle.currentMileage && newMileage < previousMileage) {
            recalculateVehicleMileage(vehicleId)
        }
    }

    private suspend fun recalculateVehicleMileage(vehicleId: Int) {
        val fuelEntries = repository.getAllFuelEntriesList().filter { it.vehicleId == vehicleId && !it.isDeleted }
        val maintEntries = repository.getAllMaintenanceEntriesList().filter { it.vehicleId == vehicleId && !it.isDeleted }

        val maxFuel = fuelEntries.maxOfOrNull { it.mileage } ?: 0.0
        val maxMaint = maintEntries.maxOfOrNull { it.mileage } ?: 0.0
        val highestEntryMileage = maxOf(maxFuel, maxMaint)

        repository.getVehicleById(vehicleId)?.takeUnless { it.isDeleted }?.let { vehicle ->
            if (highestEntryMileage > 0 && highestEntryMileage < vehicle.currentMileage) {
                val updated = vehicle.copy(currentMileage = highestEntryMileage, lastUpdated = System.currentTimeMillis())
                repository.insertVehicle(updated)
                syncManager.uploadVehicle(updated)
            }
        }
    }
    val filteredAvgKmPerLiter = combine(allFuelEntries, periodFuelEntries, periodStart) { all, filtered, start ->
        val sorted = fuelSeriesWithAnchor(all, filtered, start)
        computeAvgKmPerLiter(sorted)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)
    
    val recentAvgKmPerLiter = allFuelEntries.map { entries ->
        val withOdometer = entries.filter { it.mileage > 0 }
        val recentFull = withOdometer.filter { it.countsAsFullTank() }.sortedWith(compareByDescending<FuelEntry> { it.mileage }.thenByDescending { it.date }.thenByDescending { it.id })
        if (recentFull.size < 2) return@map 0.0
        val cutoffMileage = recentFull.take(4).last().mileage
        val window = withOdometer.filter { it.mileage >= cutoffMileage }.sortedWith(compareBy({ it.mileage }, { it.date }, { it.id }))
        computeAvgKmPerLiter(window)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)
}
