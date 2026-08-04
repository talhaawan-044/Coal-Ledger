package com.example.awancoalledger.viewmodel.features

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.awancoalledger.data.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.absoluteValue

enum class TimeFilter { ONE_MONTH, THREE_MONTHS, SIX_MONTHS, ONE_YEAR, ALL_TIME }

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

    fun selectVehicle(id: Int?) { _selectedVehicleId.value = id }
    
    fun setTimeFilter(filter: TimeFilter) { _selectedTimeFilter.value = filter }

    private fun getStartTimeForFilter(filter: TimeFilter): Long {
        if (filter == TimeFilter.ALL_TIME) return 0L
        val cal = Calendar.getInstance()
        when (filter) {
            TimeFilter.ONE_MONTH -> cal.add(Calendar.MONTH, -1)
            TimeFilter.THREE_MONTHS -> cal.add(Calendar.MONTH, -3)
            TimeFilter.SIX_MONTHS -> cal.add(Calendar.MONTH, -6)
            TimeFilter.ONE_YEAR -> cal.add(Calendar.YEAR, -1)
            else -> {}
        }
        return cal.timeInMillis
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

    val oilChangeInterval = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getOilChangeInterval().toDouble() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 3000.0)

    val lastOilChangeMileage = allMaintenanceEntries.map { entries ->
        entries.filter { it.type == "OIL_CHANGE" }.firstOrNull()?.mileage ?: 0.0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val nextOilChangeMileage = kotlinx.coroutines.flow.combine(lastOilChangeMileage, oilChangeInterval) { mileage, interval ->
        if (mileage > 0) mileage + interval else 0.0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val currentVehicleMileage = selectedVehicle.map { vehicle ->
        vehicle?.currentMileage ?: 0.0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val kmsRemainingForOilChange = kotlinx.coroutines.flow.combine(nextOilChangeMileage, currentVehicleMileage) { next, current ->
        if (next > 0) next - current else 0.0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val fuelEfficiencyTrend: StateFlow<List<Float>> = kotlinx.coroutines.flow.combine(allFuelEntries, _selectedTimeFilter) { entries, filter ->
        val startTime = getStartTimeForFilter(filter)
        val filtered = entries.filter { it.date >= startTime }
        if (filtered.size < 2) return@combine emptyList<Float>()
        
        val sorted = filtered.sortedBy { it.mileage }
        val floats = mutableListOf<Float>()
        for (i in 0 until sorted.size - 1) {
            val previous = sorted[i]
            val current = sorted[i+1]
            val totalKm = (current.mileage - previous.mileage).absoluteValue
            val totalLiters = current.liters
            val eff = if (totalLiters > 0) totalKm / totalLiters else 0.0
            floats.add(eff.toFloat())
        }
        floats
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredFuelCost: StateFlow<Double> = kotlinx.coroutines.flow.combine(allFuelEntries, _selectedTimeFilter) { entries, filter ->
        val startTime = getStartTimeForFilter(filter)
        entries.filter { it.date >= startTime }.sumOf { it.amount }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val filteredMaintenanceCost: StateFlow<Double> = kotlinx.coroutines.flow.combine(allMaintenanceEntries, _selectedTimeFilter) { entries, filter ->
        val startTime = getStartTimeForFilter(filter)
        entries.filter { it.date >= startTime }.sumOf { it.cost }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)
    
    private val _vehicleAlert = MutableStateFlow<String?>(null)
    val vehicleAlert: StateFlow<String?> = _vehicleAlert.asStateFlow()
    fun dismissVehicleAlert() { _vehicleAlert.value = null }

    fun addVehicle(name: String, registration: String, type: String, initialMileage: Double = 0.0, isPrimary: Boolean = false) {
        viewModelScope.launch {
            val v = Vehicle(name = name, plateNumber = registration, type = type, currentMileage = initialMileage, isPrimary = isPrimary)
            repository.insertVehicle(v)
            syncManager.uploadVehicle(v)
        }
    }

    fun updateVehicle(vehicle: Vehicle) {
        viewModelScope.launch {
            val updated = vehicle.copy(lastUpdated = System.currentTimeMillis())
            repository.insertVehicle(updated)
            syncManager.uploadVehicle(updated)
        }
    }

    fun deleteVehicle(vehicle: Vehicle) {
        viewModelScope.launch {
            val deleted = vehicle.copy(isDeleted = true, lastUpdated = System.currentTimeMillis())
            repository.insertVehicle(deleted)
            syncManager.uploadVehicle(deleted)
            syncManager.deleteVehicle(deleted)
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

    fun addFuelEntry(mileage: Double, liters: Double, amount: Double, date: Long = System.currentTimeMillis()) {
        val vId = _selectedVehicleId.value ?: return
        viewModelScope.launch {
            val entry = FuelEntry(vehicleId = vId, mileage = mileage, liters = liters, amount = amount, date = date)
            repository.insertFuelEntry(entry)
            syncManager.uploadFuelEntry(entry)

            selectedVehicle.value?.let { v ->
                if (mileage > v.currentMileage) {
                    val updated = v.copy(currentMileage = mileage, lastUpdated = System.currentTimeMillis())
                    repository.insertVehicle(updated)
                    syncManager.uploadVehicle(updated)
                }
            }
        }
    }

    fun updateFuelEntry(entry: FuelEntry) {
        viewModelScope.launch {
            val updated = entry.copy(lastUpdated = System.currentTimeMillis())
            repository.insertFuelEntry(updated)
            syncManager.uploadFuelEntry(updated)

            selectedVehicle.value?.let { v ->
                if (entry.mileage > v.currentMileage) {
                    val upd = v.copy(currentMileage = entry.mileage, lastUpdated = System.currentTimeMillis())
                    repository.insertVehicle(upd)
                    syncManager.uploadVehicle(upd)
                }
            }
        }
    }

    fun deleteFuelEntry(entry: FuelEntry) {
        viewModelScope.launch {
            val deleted = entry.copy(isDeleted = true, lastUpdated = System.currentTimeMillis())
            repository.insertFuelEntry(deleted)
            syncManager.uploadFuelEntry(deleted)
            syncManager.deleteFuelEntry(deleted)
            recalculateVehicleMileage(entry.vehicleId)
        }
    }

    fun addMaintenanceEntry(mileage: Double, cost: Double, description: String, isOilChange: Boolean, date: Long = System.currentTimeMillis()) {
        val vId = _selectedVehicleId.value ?: return
        viewModelScope.launch {
            val entry = MaintenanceEntry(
                vehicleId = vId,
                mileage = mileage,
                cost = cost,
                description = description,
                type = if (isOilChange) "OIL_CHANGE" else "OTHER",
                date = date
            )
            repository.insertMaintenanceEntry(entry)
            syncManager.uploadMaintenanceEntry(entry)

            selectedVehicle.value?.let { v ->
                if (mileage > v.currentMileage) {
                    val updated = v.copy(currentMileage = mileage, lastUpdated = System.currentTimeMillis())
                    repository.insertVehicle(updated)
                    syncManager.uploadVehicle(updated)
                }
            }
        }
    }

    fun updateMaintenanceEntry(entry: MaintenanceEntry) {
        viewModelScope.launch {
            val updated = entry.copy(lastUpdated = System.currentTimeMillis())
            repository.insertMaintenanceEntry(updated)
            syncManager.uploadMaintenanceEntry(updated)

            selectedVehicle.value?.let { v ->
                if (entry.mileage > v.currentMileage) {
                    val upd = v.copy(currentMileage = entry.mileage, lastUpdated = System.currentTimeMillis())
                    repository.insertVehicle(upd)
                    syncManager.uploadVehicle(upd)
                }
            }
        }
    }

    fun deleteMaintenanceEntry(entry: MaintenanceEntry) {
        viewModelScope.launch {
            val deleted = entry.copy(isDeleted = true, lastUpdated = System.currentTimeMillis())
            repository.insertMaintenanceEntry(deleted)
            syncManager.uploadMaintenanceEntry(deleted)
            syncManager.deleteMaintenanceEntry(deleted)
            recalculateVehicleMileage(entry.vehicleId)
        }
    }

    private suspend fun recalculateVehicleMileage(vehicleId: Int) {
        val fuelEntries = repository.getAllFuelEntriesList().filter { it.vehicleId == vehicleId && !it.isDeleted }
        val maintEntries = repository.getAllMaintenanceEntriesList().filter { it.vehicleId == vehicleId && !it.isDeleted }

        val maxFuel = fuelEntries.maxOfOrNull { it.mileage } ?: 0.0
        val maxMaint = maintEntries.maxOfOrNull { it.mileage } ?: 0.0
        val highestEntryMileage = maxOf(maxFuel, maxMaint)

        repository.getVehicleById(vehicleId)?.let { vehicle ->
            if (highestEntryMileage > 0 && highestEntryMileage < vehicle.currentMileage) {
                val updated = vehicle.copy(currentMileage = highestEntryMileage, lastUpdated = System.currentTimeMillis())
                repository.insertVehicle(updated)
                syncManager.uploadVehicle(updated)
            }
        }
    }
    val filteredAvgKmPerLiter = kotlinx.coroutines.flow.combine(allFuelEntries, _selectedTimeFilter) { entries, filter ->
        val startTime = getStartTimeForFilter(filter)
        val filtered = entries.filter { it.date >= startTime }
        if (filtered.size < 2) return@combine 0.0
        val sorted = filtered.sortedBy { it.mileage }
        val totalDistance = sorted.last().mileage - sorted.first().mileage
        val totalLiters = sorted.drop(1).sumOf { it.liters }
        if (totalLiters > 0) totalDistance / totalLiters else 0.0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)
    
    val recentAvgKmPerLiter = allFuelEntries.map { entries ->
        if (entries.size < 2) return@map 0.0
        val recent = entries.sortedByDescending { it.mileage }.take(4).sortedBy { it.mileage }
        if (recent.size < 2) return@map 0.0
        val totalDistance = recent.last().mileage - recent.first().mileage
        val totalLiters = recent.drop(1).sumOf { it.liters }
        if (totalLiters > 0) totalDistance / totalLiters else 0.0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)
}
