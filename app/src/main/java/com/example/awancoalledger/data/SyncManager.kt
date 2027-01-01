package com.example.awancoalledger.data

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlin.ExperimentalStdlibApi

import android.content.Context
import com.example.awancoalledger.utils.DataExchangeUtils
import com.example.awancoalledger.ui.screens.SAVED_PLACES_COLLECTION
import com.example.awancoalledger.ui.screens.SAVED_ROUTES_COLLECTION
import com.example.awancoalledger.ui.screens.enqueueTripLibrarySync
import com.example.awancoalledger.ui.screens.applyRemotePlaceToLibrary
import com.example.awancoalledger.ui.screens.applyRemoteRouteToLibrary
import com.example.awancoalledger.ui.screens.removeRemotePlaceFromLibrary
import com.example.awancoalledger.ui.screens.removeRemoteRouteFromLibrary
import com.example.awancoalledger.ui.screens.savedPlaceSyncId
import com.example.awancoalledger.ui.screens.savedRouteSyncId
import com.example.awancoalledger.ui.screens.tripLibraryStore
import androidx.room.withTransaction

@OptIn(ExperimentalStdlibApi::class)
class SyncManager(
    private val context: Context,
    private val firestore: FirebaseFirestore,
    private val repository: LedgerRepository,
    private val database: LedgerDatabase,
    private val firebaseManager: FirebaseManager,
    private val settingsRepository: SettingsRepository
) {
    private val dao = database.ledgerDao()
    private val scope = CoroutineScope(Dispatchers.IO)
    private val listeners = mutableListOf<com.google.firebase.firestore.ListenerRegistration>()
    private val syncMutex = kotlinx.coroutines.sync.Mutex()
    private val pendingFuelEntries = mutableMapOf<String, MutableMap<String, Map<String, Any>>>()
    private val pendingMaintenanceEntries = mutableMapOf<String, MutableMap<String, Map<String, Any>>>()
    private val pendingNotes = mutableMapOf<String, MutableMap<String, Map<String, Any>>>()
    private val pendingReminders = mutableMapOf<String, MutableMap<String, Map<String, Any>>>()
    private val confirmedMissingFolders = mutableSetOf<String>()
    @Volatile private var activeSyncGeneration: Long = 0L

    private val _syncErrors = kotlinx.coroutines.flow.MutableSharedFlow<String>(replay = 1, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)
    val syncErrors: kotlinx.coroutines.flow.SharedFlow<String> = _syncErrors

    private fun reportSyncError(entityType: String) {
        _syncErrors.tryEmit("Data validation error in $entityType. Sync skipped.")
    }

    private fun isInvalidDouble(value: Double?, entityType: String): Boolean {
        val invalid = value == null || value.isNaN() || value.isInfinite()
        if (invalid) reportSyncError(entityType)
        return invalid
    }

    private fun Map<String, Any>.longOrZero(key: String): Long =
        (this[key] as? Number)?.toLong() ?: 0L

    private fun Map<String, Any>.doubleOrZero(key: String): Double =
        (this[key] as? Number)?.toDouble() ?: 0.0

    // ── Explicit parent-first cloud pull (read-only on Firestore) ─────────────

    suspend fun pullAllFromCloud(): Result<Unit> {
        val userId = firebaseManager.getUserId()
            ?: return Result.failure(IllegalStateException("Not signed in"))

        return try {
            // 1. Fetch parent collections first so foreign keys resolve deterministically
            val parentCollections = listOf(
                "parties", "stocks", "folders", "reminder_lists", "vehicles"
            )
            for (name in parentCollections) {
                val snapshot = firestore.collection("users").document(userId)
                    .collection(name).get().await()
                syncMutex.withLock {
                    database.withTransaction {
                        snapshot.documents.forEach { doc ->
                            val data = doc.data ?: return@forEach
                            val syncId = (data["syncId"] as? String)?.takeIf { it.isNotBlank() } ?: doc.id
                            val lastUpdated = data.longOrZero("lastUpdated")
                            when (name) {
                                "parties" -> upsertPartyFromFirestore(syncId, data, lastUpdated)
                                "stocks" -> upsertStockFromFirestore(syncId, data, lastUpdated)
                                "folders" -> upsertFolderFromFirestore(syncId, data, lastUpdated)
                                "reminder_lists" -> upsertReminderListFromFirestore(syncId, data, lastUpdated)
                                "vehicles" -> upsertVehicleFromFirestore(syncId, data, lastUpdated)
                            }
                        }
                    }
                }
            }

            // 2. Fetch child & standalone collections after all parents exist locally
            val childCollections = listOf(
                "ledger_entries", "payments", "expenses", "stock_entries",
                "notes", "reminders", "fuel_entries", "maintenance_entries", "settings"
            )
            for (name in childCollections) {
                val snapshot = firestore.collection("users").document(userId)
                    .collection(name).get().await()
                syncMutex.withLock {
                    database.withTransaction {
                        snapshot.documents.forEach { doc ->
                            val data = doc.data ?: return@forEach
                            val syncId = (data["syncId"] as? String)?.takeIf { it.isNotBlank() } ?: doc.id
                            val lastUpdated = data.longOrZero("lastUpdated")
                            when (name) {
                                "ledger_entries" -> {
                                    val partySyncId = data["partySyncId"] as? String ?: return@forEach
                                    val party = dao.getPartyBySyncId(partySyncId) ?: return@forEach
                                    upsertLedgerEntryFromFirestore(syncId, party.id, data, lastUpdated)
                                }
                                "payments" -> {
                                    val partySyncId = data["partySyncId"] as? String ?: return@forEach
                                    val party = dao.getPartyBySyncId(partySyncId) ?: return@forEach
                                    upsertPaymentFromFirestore(syncId, party.id, data, lastUpdated)
                                }
                                "expenses" -> upsertExpenseFromFirestore(syncId, data, lastUpdated)
                                "stock_entries" -> {
                                    val stockSyncId = data["stockSyncId"] as? String ?: return@forEach
                                    val stock = dao.getStockBySyncId(stockSyncId) ?: return@forEach
                                    upsertStockEntryFromFirestore(syncId, stock.id, data, lastUpdated)
                                }
                                "notes" -> {
                                    val folderSyncId = (data["folderSyncId"] as? String)?.takeIf { it.isNotBlank() }
                                    val folderId = folderSyncId?.let { dao.getFolderBySyncId(it)?.id }
                                    upsertNoteFromFirestore(syncId, folderId, data, lastUpdated)
                                }
                                "reminders" -> {
                                    val listSyncId = data["listSyncId"] as? String ?: return@forEach
                                    val list = dao.getReminderListBySyncId(listSyncId) ?: return@forEach
                                    upsertReminderFromFirestore(syncId, list.id, data, lastUpdated)
                                }
                                "fuel_entries" -> {
                                    val vehicleSyncId = data["vehicleSyncId"] as? String ?: ""
                                    val vehicleId = if (vehicleSyncId.isBlank()) {
                                        resolveLegacyVehicleId()
                                    } else {
                                        dao.getVehicleBySyncId(vehicleSyncId)?.id
                                    } ?: return@forEach
                                    val local = dao.getFuelEntryBySyncId(syncId)
                                    if (local == null || lastUpdated > local.lastUpdated) {
                                        upsertFuelEntryFromFirestore(syncId, vehicleId, data, local?.id ?: 0, lastUpdated)
                                    }
                                }
                                "maintenance_entries" -> {
                                    val vehicleSyncId = data["vehicleSyncId"] as? String ?: ""
                                    val vehicleId = if (vehicleSyncId.isBlank()) {
                                        resolveLegacyVehicleId()
                                    } else {
                                        dao.getVehicleBySyncId(vehicleSyncId)?.id
                                    } ?: return@forEach
                                    val local = dao.getMaintenanceEntryBySyncId(syncId)
                                    if (local == null || lastUpdated > local.lastUpdated) {
                                        upsertMaintenanceEntryFromFirestore(syncId, vehicleId, data, local?.id ?: 0, lastUpdated)
                                    }
                                }
                                "settings" -> applySettingsFromFirestore(data)
                            }
                        }
                    }
                }
            }

            // 3. Pull account-scoped saved places & offline routes into TripLibraryStore
            val libraryStore = tripLibraryStore(context, userId)
            for (collection in listOf(SAVED_PLACES_COLLECTION, SAVED_ROUTES_COLLECTION)) {
                val snapshot = firestore.collection("users").document(userId)
                    .collection(collection).get().await()
                syncMutex.withLock {
                    snapshot.documents.forEach { doc ->
                        val data = doc.data ?: return@forEach
                        val syncId = (data["syncId"] as? String)?.takeIf { it.isNotBlank() } ?: doc.id
                        val lastUpdated = data.longOrZero("lastUpdated")
                        libraryStore.applyRemote { lib ->
                            if (collection == SAVED_PLACES_COLLECTION) {
                                applyRemotePlaceToLibrary(lib, syncId, data, lastUpdated)
                            } else {
                                applyRemoteRouteToLibrary(lib, syncId, data, lastUpdated)
                            }
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("SyncManager", "pullAllFromCloud failed", e)
            Result.failure(e)
        }
    }

    // ── Real-time Firestore listeners (download direction) ─────────────────────

    fun startSync() {
        stopSync() // Clear existing listeners to prevent duplicates
        val userId = firebaseManager.getUserId() ?: return
        val generation = activeSyncGeneration

        // --- 1. Parties ---
        listenToCollection(userId, "parties") { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    val data = change.document.data
                    val type = change.type
                    val syncId = data["syncId"] as? String ?: return@forEach

                    if (type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                        dao.getPartyBySyncId(syncId)?.let { dao.hardDeleteParty(it) }
                        return@forEach
                    }

                    upsertPartyFromFirestore(syncId, data, data.longOrZero("lastUpdated"))
                }
            }
        }

        // --- 2. Ledger Entries ---
        listenToCollection(
            userId = userId,
            collectionName = "ledger_entries",
            beforeTransaction = { changes -> prefetchMissingParties(userId, generation, changes) }
        ) { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    val data = change.document.data
                    val type = change.type
                    val syncId = data["syncId"] as? String ?: return@forEach

                    if (type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                        dao.getEntryBySyncId(syncId)?.let { dao.hardDeleteEntry(it) }
                        return@forEach
                    }

                    val partySyncId = data["partySyncId"] as? String ?: return@forEach
                    val party = dao.getPartyBySyncId(partySyncId)
                    if (party == null) {
                        Log.w("SyncManager", "Skipping entry $syncId: Party $partySyncId not found")
                        return@forEach
                    }
                    upsertLedgerEntryFromFirestore(syncId, party.id, data, data.longOrZero("lastUpdated"))
                }
            }
        }

        listenToCollection(
            userId = userId,
            collectionName = "payments",
            beforeTransaction = { changes -> prefetchMissingParties(userId, generation, changes) }
        ) { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    val data = change.document.data
                    val type = change.type
                    val syncId = data["syncId"] as? String ?: return@forEach

                    if (type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                        dao.getPaymentBySyncId(syncId)?.let { dao.hardDeletePayment(it) }
                        return@forEach
                    }

                    val partySyncId = data["partySyncId"] as? String ?: return@forEach
                    val party = dao.getPartyBySyncId(partySyncId)
                    if (party == null) {
                        Log.w("SyncManager", "Skipping payment $syncId: Party $partySyncId not found")
                        return@forEach
                    }
                    upsertPaymentFromFirestore(syncId, party.id, data, data.longOrZero("lastUpdated"))
                }
            }
        }

        listenToCollection(userId, "expenses") { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    val data = change.document.data
                    val type = change.type
                    val syncId = data["syncId"] as? String ?: return@forEach

                    if (type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                        dao.getExpenseBySyncId(syncId)?.let { dao.hardDeleteExpense(it) }
                        return@forEach
                    }

                    upsertExpenseFromFirestore(syncId, data, data.longOrZero("lastUpdated"))
                }
            }
        }

        listenToCollection(userId, "stocks") { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    val data = change.document.data
                    val type = change.type
                    val syncId = data["syncId"] as? String ?: return@forEach

                    if (type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                        dao.getStockBySyncId(syncId)?.let { dao.hardDeleteStock(it) }
                        return@forEach
                    }

                    upsertStockFromFirestore(syncId, data, data.longOrZero("lastUpdated"))
                }
            }
        }

        listenToCollection(
            userId = userId,
            collectionName = "stock_entries",
            beforeTransaction = { changes -> prefetchMissingStocks(userId, generation, changes) }
        ) { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    val data = change.document.data
                    val type = change.type
                    val syncId = data["syncId"] as? String ?: return@forEach

                    if (type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                        dao.getStockEntryBySyncId(syncId)?.let { dao.hardDeleteStockEntry(it) }
                        return@forEach
                    }

                    val stockSyncId = data["stockSyncId"] as? String ?: return@forEach
                    val stock = dao.getStockBySyncId(stockSyncId)
                    if (stock == null) {
                        Log.w("SyncManager", "Skipping stock_entry $syncId: Stock $stockSyncId not found")
                        return@forEach
                    }
                    upsertStockEntryFromFirestore(syncId, stock.id, data, data.longOrZero("lastUpdated"))
                }
            }
        }

        listenToCollection(userId, "folders") { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    val data = change.document.data
                    val type = change.type
                    val syncId = data["syncId"] as? String ?: return@forEach

                    if (type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                        dao.getFolderBySyncId(syncId)?.let { dao.hardDeleteFolder(it) }
                        pendingNotes.remove(syncId)
                        confirmedMissingFolders.remove(syncId)
                        return@forEach
                    }

                    val resolvedFolderId = upsertFolderFromFirestore(syncId, data, data.longOrZero("lastUpdated"))
                    if (resolvedFolderId != null) {
                        confirmedMissingFolders.remove(syncId)
                        flushPendingNotesForFolder(syncId, resolvedFolderId)
                    }
                }
            }
        }

        listenToCollection(
            userId = userId,
            collectionName = "notes",
            beforeTransaction = { changes -> prefetchMissingFolders(userId, generation, changes) }
        ) { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    val data = change.document.data
                    val type = change.type
                    val syncId = data["syncId"] as? String ?: return@forEach

                    if (type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                        dao.getNoteBySyncId(syncId)?.let { dao.hardDeleteNote(it) }
                        removePendingEntry(pendingNotes, syncId)
                        return@forEach
                    }

                    val lastUpdated = data.longOrZero("lastUpdated")
                    val folderSyncId = (data["folderSyncId"] as? String)?.takeIf { it.isNotBlank() }
                    val folderId = if (folderSyncId == null) {
                        null
                    } else {
                        val existing = dao.getFolderBySyncId(folderSyncId)
                        if (existing != null) {
                            existing.id
                        } else if (folderSyncId in confirmedMissingFolders) {
                            null
                        } else {
                            Log.w("SyncManager", "Deferring note $syncId until folder $folderSyncId is available")
                            pendingNotes.getOrPut(folderSyncId) { mutableMapOf() }[syncId] = data
                            return@forEach
                        }
                    }
                    upsertNoteFromFirestore(syncId, folderId, data, lastUpdated)
                }
            }
        }

        listenToCollection(userId, "reminder_lists") { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    val data = change.document.data
                    val type = change.type
                    val syncId = data["syncId"] as? String ?: return@forEach

                    if (type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                        dao.getReminderListBySyncId(syncId)?.let { dao.hardDeleteReminderList(it) }
                        pendingReminders.remove(syncId)
                        return@forEach
                    }

                    val resolvedListId = upsertReminderListFromFirestore(syncId, data, data.longOrZero("lastUpdated"))
                    if (resolvedListId != null) {
                        flushPendingRemindersForList(syncId, resolvedListId)
                    }
                }
            }
        }

        listenToCollection(
            userId = userId,
            collectionName = "reminders",
            beforeTransaction = { changes -> prefetchMissingReminderLists(userId, generation, changes) }
        ) { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    val data = change.document.data
                    val type = change.type
                    val syncId = data["syncId"] as? String ?: return@forEach

                    if (type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                        dao.getReminderBySyncId(syncId)?.let { dao.hardDeleteReminder(it) }
                        removePendingEntry(pendingReminders, syncId)
                        return@forEach
                    }

                    val listSyncId = data["listSyncId"] as? String ?: return@forEach
                    val list = dao.getReminderListBySyncId(listSyncId)
                    if (list == null) {
                        Log.w("SyncManager", "Deferring reminder $syncId until reminder_list $listSyncId is available")
                        pendingReminders.getOrPut(listSyncId) { mutableMapOf() }[syncId] = data
                        return@forEach
                    }
                    upsertReminderFromFirestore(syncId, list.id, data, data.longOrZero("lastUpdated"))
                }
            }
        }

        listenToCollection(userId, "settings") { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    if (change.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) return@forEach
                    applySettingsFromFirestore(change.document.data)
                }
            }
        }

        for (collection in listOf(SAVED_PLACES_COLLECTION, SAVED_ROUTES_COLLECTION)) {
            val listener = firestore.collection("users").document(userId).collection(collection)
                .addSnapshotListener { snapshot, e ->
                    if (e != null) {
                        Log.w("SyncManager", "Listen failed for $collection", e)
                        return@addSnapshotListener
                    }
                    val changes = snapshot?.documentChanges ?: return@addSnapshotListener
                    scope.launch {
                        syncMutex.withLock {
                            if (generation != activeSyncGeneration) return@withLock
                            val store = tripLibraryStore(context, userId)
                            changes.forEach { change ->
                                val data = change.document.data
                                val syncId = (data["syncId"] as? String)?.takeIf { it.isNotBlank() } ?: change.document.id
                                if (change.type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                                    store.applyRemote { lib ->
                                        if (collection == SAVED_PLACES_COLLECTION) removeRemotePlaceFromLibrary(lib, syncId)
                                        else removeRemoteRouteFromLibrary(lib, syncId)
                                    }
                                    return@forEach
                                }
                                val lastUpdated = data.longOrZero("lastUpdated")
                                store.applyRemote { lib ->
                                    if (collection == SAVED_PLACES_COLLECTION) {
                                        applyRemotePlaceToLibrary(lib, syncId, data, lastUpdated)
                                    } else {
                                        applyRemoteRouteToLibrary(lib, syncId, data, lastUpdated)
                                    }
                                }
                            }
                        }
                    }
                }
            listeners.add(listener)
        }

        listenToCollection(userId, "vehicles") { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    val data = change.document.data
                    val type = change.type
                    val syncId = data["syncId"] as? String ?: return@forEach

                    if (type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                        dao.getVehicleBySyncId(syncId)?.let { dao.hardDeleteVehicle(it) }
                        pendingFuelEntries.remove(syncId)
                        pendingMaintenanceEntries.remove(syncId)
                        return@forEach
                    }

                    val resolvedVehicleId = upsertVehicleFromFirestore(syncId, data, data.longOrZero("lastUpdated"))
                    if (resolvedVehicleId != null) {
                        flushPendingEntriesForVehicle(syncId, resolvedVehicleId)
                    }
                }
            }
        }

        listenToCollection(
            userId = userId,
            collectionName = "fuel_entries",
            beforeTransaction = { changes -> prefetchMissingVehicles(userId, generation, changes) }
        ) { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    val data = change.document.data
                    val type = change.type
                    val syncId = data["syncId"] as? String ?: return@forEach

                    if (type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                        dao.getFuelEntryBySyncId(syncId)?.let { dao.hardDeleteFuelEntry(it) }
                        removePendingEntry(pendingFuelEntries, syncId)
                        return@forEach
                    }

                    val lastUpdated = data.longOrZero("lastUpdated")
                    val local = dao.getFuelEntryBySyncId(syncId)
                    if (local == null || lastUpdated > local.lastUpdated) {
                        val vehicleSyncId = data["vehicleSyncId"] as? String ?: ""
                        val vehicleId = if (vehicleSyncId.isBlank()) {
                            resolveLegacyVehicleId()
                        } else {
                            dao.getVehicleBySyncId(vehicleSyncId)?.id
                        }
                        if (vehicleId == null) {
                            Log.w("SyncManager", "Deferring fuel_entry $syncId until vehicle $vehicleSyncId is available")
                            pendingFuelEntries.getOrPut(vehicleSyncId) { mutableMapOf() }[syncId] = data
                            return@forEach
                        }
                        upsertFuelEntryFromFirestore(syncId, vehicleId, data, local?.id ?: 0, lastUpdated)
                    }
                }
            }
        }

        listenToCollection(
            userId = userId,
            collectionName = "maintenance_entries",
            beforeTransaction = { changes -> prefetchMissingVehicles(userId, generation, changes) }
        ) { changes ->
            syncMutex.withLock {
                if (generation != activeSyncGeneration) return@withLock
                changes.forEach { change ->
                    val data = change.document.data
                    val type = change.type
                    val syncId = data["syncId"] as? String ?: return@forEach

                    if (type == com.google.firebase.firestore.DocumentChange.Type.REMOVED) {
                        dao.getMaintenanceEntryBySyncId(syncId)?.let { dao.hardDeleteMaintenanceEntry(it) }
                        removePendingEntry(pendingMaintenanceEntries, syncId)
                        return@forEach
                    }

                    val lastUpdated = data.longOrZero("lastUpdated")
                    val local = dao.getMaintenanceEntryBySyncId(syncId)
                    if (local == null || lastUpdated > local.lastUpdated) {
                        val vehicleSyncId = data["vehicleSyncId"] as? String ?: ""
                        val vehicleId = if (vehicleSyncId.isBlank()) {
                            resolveLegacyVehicleId()
                        } else {
                            dao.getVehicleBySyncId(vehicleSyncId)?.id
                        }
                        if (vehicleId == null) {
                            Log.w("SyncManager", "Deferring maintenance_entry $syncId until vehicle $vehicleSyncId is available")
                            pendingMaintenanceEntries.getOrPut(vehicleSyncId) { mutableMapOf() }[syncId] = data
                            return@forEach
                        }
                        upsertMaintenanceEntryFromFirestore(syncId, vehicleId, data, local?.id ?: 0, lastUpdated)
                    }
                }
            }
        }
    }

    // ── Shared Firestore -> Room upsert helpers ──────────────────────────────

    private suspend fun upsertPartyFromFirestore(syncId: String, data: Map<String, Any>, lastUpdated: Long): Int? {
        val local = dao.getPartyBySyncId(syncId)
        if (local == null || lastUpdated > local.lastUpdated) {
            val party = partyFromFirestore(syncId, data, local?.id ?: 0, lastUpdated)
            dao.upsertParty(party)
            return local?.id ?: dao.getPartyBySyncId(syncId)?.id
        }
        return local.id
    }

    private fun partyFromFirestore(syncId: String, data: Map<String, Any>, localId: Int, lastUpdated: Long): Party =
        Party(
            id = localId,
            name = data["name"] as? String ?: "",
            phone = data["phone"] as? String ?: "",
            address = data["address"] as? String ?: "",
            type = runCatching { PartyType.valueOf(data["type"] as? String ?: "BUYER") }.getOrDefault(PartyType.BUYER),
            syncId = syncId,
            lastUpdated = lastUpdated,
            isDeleted = data["isDeleted"] as? Boolean ?: false
        )

    private suspend fun upsertLedgerEntryFromFirestore(syncId: String, partyId: Int, data: Map<String, Any>, lastUpdated: Long) {
        val local = dao.getEntryBySyncId(syncId)
        if (local != null && lastUpdated <= local.lastUpdated) return
        val weight = data.doubleOrZero("weight")
        val rate = data.doubleOrZero("rate")
        val fare = data.doubleOrZero("fare")
        val advPayment = data.doubleOrZero("advPayment")
        if (isInvalidDouble(weight, "Ledger Entry") || isInvalidDouble(rate, "Ledger Entry") || isInvalidDouble(fare, "Ledger Entry") || isInvalidDouble(advPayment, "Ledger Entry")) {
            Log.w("SyncManager", "Skipping corrupted entry: $syncId")
            return
        }
        dao.insertEntry(LedgerEntry(
            id = local?.id ?: 0,
            partyId = partyId,
            date = data.longOrZero("date"),
            truckNumber = data["truckNumber"] as? String,
            mine = data["mine"] as? String,
            warehouse = data["warehouse"] as? String,
            weight = weight,
            rate = rate,
            fare = fare,
            advPayment = advPayment,
            syncId = syncId,
            lastUpdated = lastUpdated,
            isDeleted = data["isDeleted"] as? Boolean ?: false
        ))
    }

    private suspend fun upsertPaymentFromFirestore(syncId: String, partyId: Int, data: Map<String, Any>, lastUpdated: Long) {
        val local = dao.getPaymentBySyncId(syncId)
        if (local != null && lastUpdated <= local.lastUpdated) return
        val amount = data.doubleOrZero("amount")
        if (isInvalidDouble(amount, "Payment")) {
            Log.w("SyncManager", "Skipping corrupted payment: $syncId")
            return
        }
        dao.insertPayment(Payment(
            id = local?.id ?: 0,
            partyId = partyId,
            date = data.longOrZero("date"),
            amount = amount,
            type = runCatching { PaymentType.valueOf(data["type"] as? String ?: "THEY_PAID") }.getOrDefault(PaymentType.THEY_PAID),
            note = data["note"] as? String,
            syncId = syncId,
            lastUpdated = lastUpdated,
            isDeleted = data["isDeleted"] as? Boolean ?: false
        ))
    }

    private suspend fun upsertExpenseFromFirestore(syncId: String, data: Map<String, Any>, lastUpdated: Long) {
        val local = dao.getExpenseBySyncId(syncId)
        if (local != null && lastUpdated <= local.lastUpdated) return
        val amount = data.doubleOrZero("amount")
        if (isInvalidDouble(amount, "Expense")) return
        dao.insertExpense(Expense(
            id = local?.id ?: 0,
            amount = amount,
            category = runCatching { ExpenseCategory.valueOf(data["category"] as? String ?: "OTHERS") }.getOrDefault(ExpenseCategory.OTHERS),
            date = data.longOrZero("date"),
            note = data["note"] as? String,
            syncId = syncId,
            lastUpdated = lastUpdated,
            isDeleted = data["isDeleted"] as? Boolean ?: false
        ))
    }

    private suspend fun upsertStockFromFirestore(syncId: String, data: Map<String, Any>, lastUpdated: Long): Int? {
        val local = dao.getStockBySyncId(syncId)
        if (local == null || lastUpdated > local.lastUpdated) {
            val stock = stockFromFirestore(syncId, data, local?.id ?: 0, lastUpdated) ?: return local?.id
            val insertedId = dao.insertStock(stock)
            return local?.id ?: insertedId.toInt()
        }
        return local.id
    }

    private fun stockFromFirestore(syncId: String, data: Map<String, Any>, localId: Int, lastUpdated: Long): Stock? {
        val tw = data.doubleOrZero("totalWeight")
        val pw = data.doubleOrZero("peakWeight")
        if (isInvalidDouble(tw, "Stock") || isInvalidDouble(pw, "Stock")) return null
        return Stock(
            id = localId,
            mineName = data["mineName"] as? String ?: "",
            totalWeight = tw,
            peakWeight = pw,
            lastWarehouse = data["lastWarehouse"] as? String,
            updatedAt = data.longOrZero("updatedAt"),
            syncId = syncId,
            lastUpdated = lastUpdated,
            isDeleted = data["isDeleted"] as? Boolean ?: false
        )
    }

    private suspend fun upsertStockEntryFromFirestore(syncId: String, stockId: Int, data: Map<String, Any>, lastUpdated: Long) {
        val local = dao.getStockEntryBySyncId(syncId)
        if (local != null && lastUpdated <= local.lastUpdated) return
        val w = data.doubleOrZero("weight")
        if (isInvalidDouble(w, "Stock Entry")) return
        dao.insertStockEntry(StockEntry(
            id = local?.id ?: 0,
            stockId = stockId,
            weight = w,
            warehouse = data["warehouse"] as? String ?: "",
            date = data.longOrZero("date"),
            note = data["note"] as? String,
            syncId = syncId,
            lastUpdated = lastUpdated,
            isDeleted = data["isDeleted"] as? Boolean ?: false
        ))
    }

    private suspend fun upsertFolderFromFirestore(syncId: String, data: Map<String, Any>, lastUpdated: Long): Int? {
        val local = dao.getFolderBySyncId(syncId)
        if (local == null || lastUpdated > local.lastUpdated) {
            val insertedId = dao.insertFolder(Folder(
                id = local?.id ?: 0,
                name = data["name"] as? String ?: "",
                dateCreated = data.longOrZero("dateCreated"),
                syncId = syncId,
                lastUpdated = lastUpdated,
                isDeleted = data["isDeleted"] as? Boolean ?: false
            ))
            return local?.id ?: insertedId.toInt()
        }
        return local.id
    }

    private suspend fun upsertNoteFromFirestore(syncId: String, folderId: Int?, data: Map<String, Any>, lastUpdated: Long) {
        val local = dao.getNoteBySyncId(syncId)
        if (local != null && lastUpdated <= local.lastUpdated) return
        dao.insertNote(Note(
            id = local?.id ?: 0,
            title = data["title"] as? String ?: "",
            content = data["content"] as? String ?: "",
            date = data.longOrZero("date"),
            isPinned = data["isPinned"] as? Boolean ?: false,
            folderId = folderId,
            color = (data["color"] as? Number)?.toInt()?.takeIf { it != -1 },
            textColor = (data["textColor"] as? Number)?.toInt()?.takeIf { it != -1 },
            isLocked = data["isLocked"] as? Boolean ?: false,
            fontSize = (data["fontSize"] as? Number)?.toFloat()?.takeIf { it != -1f && it.isFinite() },
            bgImageId = (data["bgImageId"] as? Number)?.toInt()?.takeIf { it != -1 },
            syncId = syncId,
            lastUpdated = lastUpdated,
            isDeleted = data["isDeleted"] as? Boolean ?: false
        ))
    }

    private suspend fun upsertReminderListFromFirestore(syncId: String, data: Map<String, Any>, lastUpdated: Long): Int? {
        val local = dao.getReminderListBySyncId(syncId)
        if (local == null || lastUpdated > local.lastUpdated) {
            val insertedId = dao.insertReminderList(ReminderList(
                id = local?.id ?: 0,
                name = data["name"] as? String ?: "",
                color = (data["color"] as? Number)?.toInt() ?: 0,
                iconName = data["iconName"] as? String ?: "",
                order = (data["order"] as? Number)?.toInt() ?: 0,
                isDefault = data["isDefault"] as? Boolean ?: false,
                syncId = syncId,
                lastUpdated = lastUpdated,
                isDeleted = data["isDeleted"] as? Boolean ?: false
            ))
            return local?.id ?: insertedId.toInt()
        }
        return local.id
    }

    private suspend fun upsertReminderFromFirestore(syncId: String, listId: Int, data: Map<String, Any>, lastUpdated: Long) {
        val local = dao.getReminderBySyncId(syncId)
        if (local != null && lastUpdated <= local.lastUpdated) return
        dao.insertReminder(Reminder(
            id = local?.id ?: 0,
            title = data["title"] as? String ?: "",
            note = data["note"] as? String,
            url = data["url"] as? String,
            listId = listId,
            dueDate = (data["dueDate"] as? Number)?.toLong(),
            isCompleted = data["isCompleted"] as? Boolean ?: false,
            isFlagged = data["isFlagged"] as? Boolean ?: false,
            priority = runCatching { ReminderPriority.valueOf(data["priority"] as? String ?: "NONE") }.getOrDefault(ReminderPriority.NONE),
            category = runCatching { ReminderCategory.valueOf(data["category"] as? String ?: "GENERAL") }.getOrDefault(ReminderCategory.GENERAL),
            syncId = syncId,
            lastUpdated = lastUpdated,
            isDeleted = data["isDeleted"] as? Boolean ?: false
        ))
    }

    private fun applySettingsFromFirestore(data: Map<String, Any>) {
        (data["bizName"] as? String)?.let { if (it != settingsRepository.getBusinessName()) settingsRepository.setBusinessName(it) }
        (data["ownerName"] as? String)?.let { if (it != settingsRepository.getOwnerName()) settingsRepository.setOwnerName(it) }
        (data["bizPhone"] as? String)?.let { if (it != settingsRepository.getBusinessPhone()) settingsRepository.setBusinessPhone(it) }
        (data["bizAddress"] as? String)?.let { if (it != settingsRepository.getBusinessAddress()) settingsRepository.setBusinessAddress(it) }
        (data["darkMode"] as? Boolean)?.let { if (it != settingsRepository.isDarkMode()) settingsRepository.setDarkMode(it) }
        (data["appLock"] as? Boolean)?.let { if (it != settingsRepository.isAppLockEnabled()) settingsRepository.setAppLockEnabled(it) }
        (data["biometrics"] as? Boolean)?.let { if (it != settingsRepository.isBiometricsEnabled()) settingsRepository.setBiometricsEnabled(it) }
        (data["appPin"] as? String)?.let { if (it != settingsRepository.getAppPin()) settingsRepository.setAppPin(it) }
        (data["logoBase64"] as? String)?.let { b64 ->
            if (b64.isNotBlank()) {
                val restoredUri = DataExchangeUtils.base64ToFile(context, b64, "company_logo.png")
                restoredUri?.let { settingsRepository.setCompanyLogoUri(it.toString() + "?ts=${System.currentTimeMillis()}") }
            } else {
                settingsRepository.setCompanyLogoUri(null)
            }
        }
        (data["signatureBase64"] as? String)?.let { b64 ->
            if (b64.isNotBlank()) {
                val restoredUri = DataExchangeUtils.base64ToFile(context, b64, "signature.png")
                restoredUri?.let { settingsRepository.setSignatureUri(it.toString() + "?ts=${System.currentTimeMillis()}") }
            } else {
                settingsRepository.setSignatureUri(null)
            }
        }
        (data["oilChangeInterval"] as? Number)?.toInt()?.let {
            if (it != settingsRepository.getOilChangeInterval()) settingsRepository.setOilChangeInterval(it)
        }
    }

    private suspend fun upsertVehicleFromFirestore(syncId: String, data: Map<String, Any>, lastUpdated: Long): Int? {
        val local = dao.getVehicleBySyncId(syncId)
        if (local == null || lastUpdated > local.lastUpdated) {
            val vehicle = vehicleFromFirestore(syncId, data, local?.id ?: 0) ?: return local?.id
            val insertedId = dao.insertVehicle(vehicle)
            return local?.id ?: insertedId.toInt()
        }
        return local.id
    }

    private suspend fun resolveLegacyVehicleId(): Int {
        val activeVehicles = dao.getAllVehiclesList()
        val chosen = activeVehicles.firstOrNull { it.isPrimary } ?: activeVehicles.firstOrNull()
        if (chosen != null) return chosen.id
        val insertedId = dao.insertVehicle(
            Vehicle(
                name = "Primary Vehicle",
                plateNumber = "",
                type = "TRUCK",
                currentMileage = 0.0,
                isPrimary = true
            )
        )
        return insertedId.toInt()
    }

    private suspend fun upsertFuelEntryFromFirestore(
        syncId: String,
        vehicleId: Int,
        data: Map<String, Any>,
        localId: Int,
        lastUpdated: Long
    ) {
        val mileage = data.doubleOrZero("mileage")
        val liters = data.doubleOrZero("liters")
        val amount = data.doubleOrZero("amount")
        if (isInvalidDouble(mileage, "Fuel Entry") || isInvalidDouble(liters, "Fuel Entry") || isInvalidDouble(amount, "Fuel Entry")) return
        val from = data["tripFrom"] as? String
        val to = data["tripTo"] as? String
        val km = (data["tripKm"] as? Number)?.toDouble()
        val via = (data["tripVia"] as? String)?.takeIf { it.isNotBlank() }
        val isRoundTrip = data["isRoundTrip"] as? Boolean
        dao.insertFuelEntry(FuelEntry(
            trip = if (!from.isNullOrBlank() && !to.isNullOrBlank() && km != null && km.isFinite() && km > 0)
                FuelTrip(
                    from, to, km, via, isRoundTrip,
                    tripSource = data["tripSource"] as? String,
                    tripRoadLabel = data["tripRoadLabel"] as? String,
                    tripMotorway = data["tripMotorway"] as? Boolean,
                    tripAvoidMotorways = data["tripAvoidMotorways"] as? Boolean,
                    tripCosts = TripCosts.decode(data["tripCosts"] as? String),
                    tripOutboundKm = (data["tripOutboundKm"] as? Number)?.toDouble()?.takeIf { isRoundTrip == true && it > 0 && it < km },
                    tripOdometerLinked = data["tripOdometerLinked"] as? Boolean,
                    tripOdometerEstimated = data["tripOdometerEstimated"] as? Boolean
                ) else null,
            id = localId,
            vehicleId = vehicleId,
            mileage = mileage, liters = liters, amount = amount,
            date = data.longOrZero("date"), syncId = syncId, lastUpdated = lastUpdated, isDeleted = data["isDeleted"] as? Boolean ?: false,
            isFullTank = data["isFullTank"] as? Boolean,
            note = (data["note"] as? String)?.takeIf { it.isNotBlank() }
        ))
    }

    private suspend fun upsertMaintenanceEntryFromFirestore(
        syncId: String,
        vehicleId: Int,
        data: Map<String, Any>,
        localId: Int,
        lastUpdated: Long
    ) {
        val mileage = data.doubleOrZero("mileage")
        val cost = data.doubleOrZero("cost")
        if (isInvalidDouble(mileage, "Maintenance") || isInvalidDouble(cost, "Maintenance")) return
        dao.insertMaintenanceEntry(MaintenanceEntry(
            id = localId,
            vehicleId = vehicleId,
            mileage = mileage, cost = cost, description = data["description"] as? String ?: "",
            type = data["type"] as? String ?: "OIL_CHANGE", date = data.longOrZero("date"),
            syncId = syncId, lastUpdated = lastUpdated, isDeleted = data["isDeleted"] as? Boolean ?: false,
            note = (data["note"] as? String)?.takeIf { it.isNotBlank() }
        ))
    }

    private suspend fun flushPendingEntriesForVehicle(vehicleSyncId: String, vehicleId: Int) {
        pendingFuelEntries.remove(vehicleSyncId)?.forEach { (entrySyncId, data) ->
            val lastUpdated = data.longOrZero("lastUpdated")
            val local = dao.getFuelEntryBySyncId(entrySyncId)
            if (local == null || lastUpdated > local.lastUpdated) {
                upsertFuelEntryFromFirestore(entrySyncId, vehicleId, data, local?.id ?: 0, lastUpdated)
            }
        }
        pendingMaintenanceEntries.remove(vehicleSyncId)?.forEach { (entrySyncId, data) ->
            val lastUpdated = data.longOrZero("lastUpdated")
            val local = dao.getMaintenanceEntryBySyncId(entrySyncId)
            if (local == null || lastUpdated > local.lastUpdated) {
                upsertMaintenanceEntryFromFirestore(entrySyncId, vehicleId, data, local?.id ?: 0, lastUpdated)
            }
        }
    }

    private suspend fun flushPendingNotesForFolder(folderSyncId: String, folderId: Int?) {
        pendingNotes.remove(folderSyncId)?.forEach { (noteSyncId, data) ->
            upsertNoteFromFirestore(noteSyncId, folderId, data, data.longOrZero("lastUpdated"))
        }
    }

    private suspend fun flushPendingRemindersForList(listSyncId: String, listId: Int) {
        pendingReminders.remove(listSyncId)?.forEach { (reminderSyncId, data) ->
            upsertReminderFromFirestore(reminderSyncId, listId, data, data.longOrZero("lastUpdated"))
        }
    }

    private fun removePendingEntry(
        pendingMap: MutableMap<String, MutableMap<String, Map<String, Any>>>,
        entrySyncId: String
    ) {
        val iterator = pendingMap.iterator()
        while (iterator.hasNext()) {
            val map = iterator.next().value
            map.remove(entrySyncId)
            if (map.isEmpty()) iterator.remove()
        }
    }

    private fun vehicleFromFirestore(syncId: String, data: Map<String, Any>, localId: Int): Vehicle? {
        val mileage = data.doubleOrZero("currentMileage")
        if (isInvalidDouble(mileage, "Vehicle")) return null
        val customOilInterval = (data["oilChangeIntervalKm"] as? Number)?.toDouble()
            ?.takeIf { it.isFinite() && it > 0 }
        return Vehicle(
            id = localId,
            name = data["name"] as? String ?: "",
            plateNumber = data["plateNumber"] as? String ?: "",
            type = data["type"] as? String ?: "TRUCK",
            currentMileage = mileage,
            isPrimary = data["isPrimary"] as? Boolean ?: false,
            syncId = syncId,
            lastUpdated = data.longOrZero("lastUpdated"),
            isDeleted = data["isDeleted"] as? Boolean ?: false,
            oilChangeIntervalKm = customOilInterval,
            tokenTaxExpiry = (data["tokenTaxExpiry"] as? Number)?.toLong()?.takeIf { it > 0 },
            fitnessExpiry = (data["fitnessExpiry"] as? Number)?.toLong()?.takeIf { it > 0 },
            routePermitExpiry = (data["routePermitExpiry"] as? Number)?.toLong()?.takeIf { it > 0 },
            insuranceExpiry = (data["insuranceExpiry"] as? Number)?.toLong()?.takeIf { it > 0 }
        )
    }

    // ── Missing-parent prefetch helpers (always run outside DB transactions) ──

    private suspend fun prefetchMissingParties(
        userId: String,
        generation: Long,
        changes: List<com.google.firebase.firestore.DocumentChange>
    ) {
        if (generation != activeSyncGeneration) return
        val missingSyncIds = changes
            .filter { it.type != com.google.firebase.firestore.DocumentChange.Type.REMOVED }
            .mapNotNull { (it.document.data["partySyncId"] as? String)?.takeIf { id -> id.isNotBlank() } }
            .distinct()
            .filter { dao.getPartyBySyncId(it) == null }
        if (missingSyncIds.isEmpty()) return

        val fetched = mutableListOf<Pair<String, Map<String, Any>>>()
        for (partySyncId in missingSyncIds) {
            if (generation != activeSyncGeneration) return
            try {
                val doc = firestore.collection("users").document(userId)
                    .collection("parties").document(partySyncId).get().await()
                val pData = doc.takeIf { it.exists() }?.data ?: continue
                fetched.add(partySyncId to pData)
            } catch (e: Exception) {
                Log.w("SyncManager", "Failed to prefetch missing party $partySyncId", e)
            }
        }
        if (fetched.isEmpty() || generation != activeSyncGeneration) return

        syncMutex.withLock {
            if (generation != activeSyncGeneration) return@withLock
            database.withTransaction {
                fetched.forEach { (partySyncId, pData) ->
                    if (dao.getPartyBySyncId(partySyncId) == null) {
                        dao.upsertParty(partyFromFirestore(partySyncId, pData, localId = 0, lastUpdated = pData.longOrZero("lastUpdated")))
                    }
                }
            }
        }
    }

    private suspend fun prefetchMissingStocks(
        userId: String,
        generation: Long,
        changes: List<com.google.firebase.firestore.DocumentChange>
    ) {
        if (generation != activeSyncGeneration) return
        val missingSyncIds = changes
            .filter { it.type != com.google.firebase.firestore.DocumentChange.Type.REMOVED }
            .mapNotNull { (it.document.data["stockSyncId"] as? String)?.takeIf { id -> id.isNotBlank() } }
            .distinct()
            .filter { dao.getStockBySyncId(it) == null }
        if (missingSyncIds.isEmpty()) return

        val fetched = mutableListOf<Pair<String, Map<String, Any>>>()
        for (stockSyncId in missingSyncIds) {
            if (generation != activeSyncGeneration) return
            try {
                val doc = firestore.collection("users").document(userId)
                    .collection("stocks").document(stockSyncId).get().await()
                val sData = doc.takeIf { it.exists() }?.data ?: continue
                fetched.add(stockSyncId to sData)
            } catch (e: Exception) {
                Log.w("SyncManager", "Failed to prefetch missing stock $stockSyncId", e)
            }
        }
        if (fetched.isEmpty() || generation != activeSyncGeneration) return

        syncMutex.withLock {
            if (generation != activeSyncGeneration) return@withLock
            database.withTransaction {
                fetched.forEach { (stockSyncId, sData) ->
                    if (dao.getStockBySyncId(stockSyncId) == null) {
                        val stock = stockFromFirestore(stockSyncId, sData, localId = 0, lastUpdated = sData.longOrZero("lastUpdated")) ?: return@forEach
                        dao.insertStock(stock)
                    }
                }
            }
        }
    }

    private suspend fun prefetchMissingFolders(
        userId: String,
        generation: Long,
        changes: List<com.google.firebase.firestore.DocumentChange>
    ) {
        if (generation != activeSyncGeneration) return
        val missingSyncIds = changes
            .filter { it.type != com.google.firebase.firestore.DocumentChange.Type.REMOVED }
            .mapNotNull { (it.document.data["folderSyncId"] as? String)?.takeIf { id -> id.isNotBlank() } }
            .distinct()
            .filter { dao.getFolderBySyncId(it) == null && it !in confirmedMissingFolders }
        if (missingSyncIds.isEmpty()) return

        val fetched = mutableListOf<Pair<String, Map<String, Any>>>()
        val absent = mutableListOf<String>()
        for (folderSyncId in missingSyncIds) {
            if (generation != activeSyncGeneration) return
            try {
                val doc = firestore.collection("users").document(userId)
                    .collection("folders").document(folderSyncId).get().await()
                if (doc.exists()) {
                    doc.data?.let { fetched.add(folderSyncId to it) }
                } else {
                    absent.add(folderSyncId)
                }
            } catch (e: Exception) {
                Log.w("SyncManager", "Failed to prefetch missing folder $folderSyncId (will retry when listener delivers it)", e)
            }
        }
        if ((fetched.isEmpty() && absent.isEmpty()) || generation != activeSyncGeneration) return

        syncMutex.withLock {
            if (generation != activeSyncGeneration) return@withLock
            database.withTransaction {
                absent.forEach { folderSyncId ->
                    confirmedMissingFolders.add(folderSyncId)
                    flushPendingNotesForFolder(folderSyncId, null)
                }
                fetched.forEach { (folderSyncId, fData) ->
                    confirmedMissingFolders.remove(folderSyncId)
                    val existing = dao.getFolderBySyncId(folderSyncId)
                    val folderId = existing?.id ?: upsertFolderFromFirestore(folderSyncId, fData, fData.longOrZero("lastUpdated"))
                    if (folderId != null) {
                        flushPendingNotesForFolder(folderSyncId, folderId)
                    }
                }
            }
        }
    }

    private suspend fun prefetchMissingReminderLists(
        userId: String,
        generation: Long,
        changes: List<com.google.firebase.firestore.DocumentChange>
    ) {
        if (generation != activeSyncGeneration) return
        val missingSyncIds = changes
            .filter { it.type != com.google.firebase.firestore.DocumentChange.Type.REMOVED }
            .mapNotNull { (it.document.data["listSyncId"] as? String)?.takeIf { id -> id.isNotBlank() } }
            .distinct()
            .filter { dao.getReminderListBySyncId(it) == null }
        if (missingSyncIds.isEmpty()) return

        val fetched = mutableListOf<Pair<String, Map<String, Any>>>()
        for (listSyncId in missingSyncIds) {
            if (generation != activeSyncGeneration) return
            try {
                val doc = firestore.collection("users").document(userId)
                    .collection("reminder_lists").document(listSyncId).get().await()
                val lData = doc.takeIf { it.exists() }?.data ?: continue
                fetched.add(listSyncId to lData)
            } catch (e: Exception) {
                Log.w("SyncManager", "Failed to prefetch missing reminder_list $listSyncId (will retry when listener delivers it)", e)
            }
        }
        if (fetched.isEmpty() || generation != activeSyncGeneration) return

        syncMutex.withLock {
            if (generation != activeSyncGeneration) return@withLock
            database.withTransaction {
                fetched.forEach { (listSyncId, lData) ->
                    val existing = dao.getReminderListBySyncId(listSyncId)
                    val listId = existing?.id ?: upsertReminderListFromFirestore(listSyncId, lData, lData.longOrZero("lastUpdated"))
                    if (listId != null) {
                        flushPendingRemindersForList(listSyncId, listId)
                    }
                }
            }
        }
    }

    private suspend fun prefetchMissingVehicles(
        userId: String,
        generation: Long,
        changes: List<com.google.firebase.firestore.DocumentChange>
    ) {
        if (generation != activeSyncGeneration) return
        val missingSyncIds = changes
            .filter { it.type != com.google.firebase.firestore.DocumentChange.Type.REMOVED }
            .mapNotNull { (it.document.data["vehicleSyncId"] as? String)?.takeIf { id -> id.isNotBlank() } }
            .distinct()
            .filter { dao.getVehicleBySyncId(it) == null }

        if (missingSyncIds.isEmpty()) return

        // Network fetches run OUTSIDE database.withTransaction and syncMutex
        val fetchedVehicles = mutableListOf<Pair<String, Map<String, Any>>>()
        for (vehicleSyncId in missingSyncIds) {
            if (generation != activeSyncGeneration) return
            try {
                val vehicleDoc = firestore.collection("users").document(userId)
                    .collection("vehicles").document(vehicleSyncId).get().await()
                val vData = vehicleDoc.takeIf { it.exists() }?.data ?: continue
                fetchedVehicles.add(vehicleSyncId to vData)
            } catch (e: Exception) {
                Log.w("SyncManager", "Failed to prefetch missing vehicle $vehicleSyncId (will retry when listener delivers it)", e)
            }
        }

        if (fetchedVehicles.isEmpty() || generation != activeSyncGeneration) return

        syncMutex.withLock {
            if (generation != activeSyncGeneration) return@withLock
            database.withTransaction {
                fetchedVehicles.forEach { (vehicleSyncId, vData) ->
                    val existing = dao.getVehicleBySyncId(vehicleSyncId)
                    if (existing == null) {
                        val vehicle = vehicleFromFirestore(vehicleSyncId, vData, localId = 0) ?: return@forEach
                        val insertedId = dao.insertVehicle(vehicle).toInt()
                        flushPendingEntriesForVehicle(vehicleSyncId, insertedId)
                    } else {
                        flushPendingEntriesForVehicle(vehicleSyncId, existing.id)
                    }
                }
            }
        }
    }

    fun stopSync() {
        activeSyncGeneration++
        listeners.forEach { it.remove() }
        listeners.clear()
        scope.launch {
            syncMutex.withLock {
                pendingFuelEntries.clear()
                pendingMaintenanceEntries.clear()
                pendingNotes.clear()
                pendingReminders.clear()
                confirmedMissingFolders.clear()
            }
        }
    }


    private fun listenToCollection(
        userId: String,
        collectionName: String,
        beforeTransaction: (suspend (List<com.google.firebase.firestore.DocumentChange>) -> Unit)? = null,
        onUpdate: suspend (List<com.google.firebase.firestore.DocumentChange>) -> Unit
    ) {
        val generation = activeSyncGeneration
        val listener = firestore.collection("users").document(userId).collection(collectionName)
            .addSnapshotListener { snapshot, e ->
                if (e != null) {
                    Log.w("SyncManager", "Listen failed for $collectionName", e)
                    return@addSnapshotListener
                }
                snapshot?.documentChanges?.let { changes ->
                    scope.launch {
                        if (generation != activeSyncGeneration) return@launch
                        beforeTransaction?.invoke(changes)
                        if (generation != activeSyncGeneration) return@launch
                        database.withTransaction {
                            onUpdate(changes)
                        }
                    }
                }
            }
        listeners.add(listener)
    }

    // ── Full upload (used by forceSync / pull-to-refresh) ─────────────────────

    suspend fun uploadAll() {
        val userId = firebaseManager.getUserId() ?: return

        val allParties = dao.getAllPartiesList()
        allParties.forEach { uploadPartyInternal(userId, it) }

        val allEntries = dao.getAllEntriesList()
        allEntries.forEach { entry ->
            val party = allParties.find { it.id == entry.partyId } ?: return@forEach
            uploadEntryInternal(userId, entry, party)
        }

        val allPayments = dao.getAllPaymentsList()
        allPayments.forEach { payment ->
            val party = allParties.find { it.id == payment.partyId } ?: return@forEach
            uploadPaymentInternal(userId, payment, party)
        }

        val allExpenses = dao.getAllExpensesList()
        allExpenses.forEach { uploadExpenseInternal(userId, it) }

        val allStocks = dao.getAllStocksList()
        allStocks.forEach { stock ->
            uploadEntity(userId, "stocks", stock.syncId, mapOf<String, Any>("schemaVersion" to 1, "isDeleted" to stock.isDeleted, 
                "mineName" to stock.mineName, "totalWeight" to stock.totalWeight,
                "peakWeight" to stock.peakWeight, "lastWarehouse" to (stock.lastWarehouse ?: ""),
                "updatedAt" to stock.updatedAt, "syncId" to stock.syncId, "lastUpdated" to stock.lastUpdated
            ))
        }

        val allFolders = dao.getAllFoldersList()
        allFolders.forEach { uploadFolderInternal(userId, it) }

        val allNotes = dao.getAllNotesList()
        allNotes.forEach { note ->
            val folderSyncId = if (note.folderId != null) allFolders.find { it.id == note.folderId }?.syncId else null
            uploadNoteInternal(userId, note, folderSyncId)
        }

        val allLists = dao.getAllReminderListsList()
        allLists.forEach { list ->
            uploadEntity(userId, "reminder_lists", list.syncId, mapOf<String, Any>("schemaVersion" to 1, "isDeleted" to list.isDeleted, 
                "name" to list.name, "color" to list.color, "iconName" to list.iconName,
                "order" to list.order, "isDefault" to list.isDefault,
                "syncId" to list.syncId, "lastUpdated" to list.lastUpdated
            ))
        }

        val allReminders = dao.getAllRemindersList()
        allReminders.forEach { reminder ->
            val listSyncId = allLists.find { it.id == reminder.listId }?.syncId ?: return@forEach
            uploadReminderInternal(userId, reminder, listSyncId)
        }

        try {
            val allVehicles = dao.getAllVehiclesList()
            allVehicles.forEach { uploadVehicleInternal(userId, it) }

            val allFuel = dao.getAllFuelEntriesList()
            allFuel.forEach { uploadFuelEntryInternal(userId, it) }
            
            val allMaintenance = dao.getAllMaintenanceEntriesList()
            allMaintenance.forEach { uploadMaintenanceEntryInternal(userId, it) }

            uploadSettingsInternal(userId)

            val tripLibrary = tripLibraryStore(context, userId).access()
            val placeIds = tripLibrary.places.map(::savedPlaceSyncId) + tripLibrary.deletedPlaces.orEmpty().keys
            placeIds.distinct().forEach { enqueueTripLibrarySync(context, userId, SAVED_PLACES_COLLECTION, it) }
            val routeIds = tripLibrary.routes.map(::savedRouteSyncId) + tripLibrary.deletedRoutes.orEmpty().keys
            routeIds.distinct().forEach { enqueueTripLibrarySync(context, userId, SAVED_ROUTES_COLLECTION, it) }
            
            val details = StringBuilder().apply {
                append("Items Synced to Cloud:\n\n")
                append("• Parties: ${allParties.size}\n")
                append("• Ledger Entries: ${allEntries.size}\n")
                append("• Payments: ${allPayments.size}\n")
                append("• Expenses: ${allExpenses.size}\n")
                append("• Stocks: ${allStocks.size}\n")
                append("• Folders: ${allFolders.size}\n")
                append("• Notes: ${allNotes.size}\n")
                append("• Reminder Lists: ${allLists.size}\n")
                append("• Reminders: ${allReminders.size}\n")
                append("• Vehicles: ${allVehicles.size}\n")
                append("• Fuel Entries: ${allFuel.size}\n")
                append("• Maintenance: ${allMaintenance.size}\n")
                append("• Saved Places: ${tripLibrary.places.size}\n")
                append("• Saved Routes: ${tripLibrary.routes.size}")
            }.toString()
            
            repository.logNotification("Sync Completed", "Data synced with cloud successfully", NotificationType.SYNC, details)
        } catch (e: Exception) {
            repository.logNotification("Sync Failed", "Failed to sync data: ${e.message}", NotificationType.ERROR)
            throw e
        }
    }

    // ── Single-entity upload helpers (called right after local Room insert) ────

    suspend fun uploadParty(party: Party) {
        val userId = firebaseManager.getUserId() ?: return
        uploadPartyInternal(userId, party)
    }

    suspend fun uploadEntry(entry: LedgerEntry) {
        val userId = firebaseManager.getUserId() ?: return
        val party = dao.getPartyById(entry.partyId) ?: return
        uploadEntryInternal(userId, entry, party)
    }

    suspend fun uploadPayment(payment: Payment) {
        val userId = firebaseManager.getUserId() ?: return
        val party = dao.getPartyById(payment.partyId) ?: return
        uploadPaymentInternal(userId, payment, party)
    }

    suspend fun uploadExpense(expense: Expense) {
        val userId = firebaseManager.getUserId() ?: return
        uploadExpenseInternal(userId, expense)
    }

    suspend fun uploadNote(note: Note) {
        val userId = firebaseManager.getUserId() ?: return
        val folderSyncId = if (note.folderId != null) dao.getAllFoldersList().find { it.id == note.folderId }?.syncId else null
        uploadNoteInternal(userId, note, folderSyncId)
    }

    suspend fun uploadFolder(folder: Folder) {
        val userId = firebaseManager.getUserId() ?: return
        uploadFolderInternal(userId, folder)
    }

    suspend fun uploadReminderList(list: ReminderList) {
        val userId = firebaseManager.getUserId() ?: return
        uploadEntity(userId, "reminder_lists", list.syncId, mapOf<String, Any>("schemaVersion" to 1, "isDeleted" to list.isDeleted, 
            "name" to list.name, "color" to list.color, "iconName" to list.iconName,
            "order" to list.order, "isDefault" to list.isDefault,
            "syncId" to list.syncId, "lastUpdated" to list.lastUpdated
        ))
    }

    suspend fun uploadStock(stock: Stock) {
        val userId = firebaseManager.getUserId() ?: return
        uploadEntity(userId, "stocks", stock.syncId, mapOf<String, Any>("schemaVersion" to 1, "isDeleted" to stock.isDeleted, 
            "mineName" to stock.mineName, "totalWeight" to stock.totalWeight,
            "peakWeight" to stock.peakWeight, "lastWarehouse" to (stock.lastWarehouse ?: ""),
            "updatedAt" to stock.updatedAt, "syncId" to stock.syncId, "lastUpdated" to stock.lastUpdated
        ))
    }

    suspend fun uploadStockEntry(entry: StockEntry) {
        val userId = firebaseManager.getUserId() ?: return
        val stock = dao.getStockById(entry.stockId) ?: return
        uploadEntity(userId, "stock_entries", entry.syncId, mapOf<String, Any>("schemaVersion" to 1, "isDeleted" to entry.isDeleted, 
            "stockSyncId" to stock.syncId, "weight" to entry.weight,
            "warehouse" to entry.warehouse, "date" to entry.date,
            "note" to (entry.note ?: ""), "syncId" to entry.syncId, "lastUpdated" to entry.lastUpdated
        ))
    }

    suspend fun uploadReminder(reminder: Reminder) {
        val userId = firebaseManager.getUserId() ?: return
        val listSyncId = dao.getAllReminderListsList().find { it.id == reminder.listId }?.syncId ?: return
        uploadReminderInternal(userId, reminder, listSyncId)
    }

    suspend fun uploadFuelEntry(entry: FuelEntry) {
        val userId = firebaseManager.getUserId() ?: return
        uploadFuelEntryInternal(userId, entry)
    }

    suspend fun uploadMaintenanceEntry(entry: MaintenanceEntry) {
        val userId = firebaseManager.getUserId() ?: return
        uploadMaintenanceEntryInternal(userId, entry)
    }

    suspend fun uploadVehicle(vehicle: Vehicle) {
        val userId = firebaseManager.getUserId() ?: return
        uploadVehicleInternal(userId, vehicle)
    }

    suspend fun uploadSettings() {
        val userId = firebaseManager.getUserId() ?: return
        uploadSettingsInternal(userId)
    }

    // ── Private upload internals ───────────────────────────────────────────────

    private suspend fun uploadSettingsInternal(userId: String) {
        val logoUri = settingsRepository.getCompanyLogoUri()
        val signatureUri = settingsRepository.getSignatureUri()
        
        val data = mutableMapOf<String, Any>(
            "bizName" to settingsRepository.getBusinessName(),
            "ownerName" to settingsRepository.getOwnerName(),
            "bizPhone" to settingsRepository.getBusinessPhone(),
            "bizAddress" to settingsRepository.getBusinessAddress(),
            "darkMode" to settingsRepository.isDarkMode(),
            "appLock" to settingsRepository.isAppLockEnabled(),
            "biometrics" to settingsRepository.isBiometricsEnabled(),
            "appPin" to settingsRepository.getAppPin(),
            "oilChangeInterval" to settingsRepository.getOilChangeInterval(),
            "lastUpdated" to System.currentTimeMillis()
        )

        // Only include logoUri if it's a remote URL or explicitly cleared (null)
        // If it's a local file path, we omit it so that Firestore merge() preserves the existing cloud URL
        if (logoUri == null) {
            data["logoUri"] = ""
        } else if (logoUri.startsWith("http")) {
            data["logoUri"] = logoUri
        }

        if (signatureUri == null) {
            data["signatureUri"] = ""
        } else if (signatureUri.startsWith("http")) {
            data["signatureUri"] = signatureUri
        }

        uploadEntity(userId, "settings", "business_profile", data)
    }

    private suspend fun uploadPartyInternal(userId: String, party: Party) {
        uploadEntity(userId, "parties", party.syncId, mapOf<String, Any>("schemaVersion" to 1, "isDeleted" to party.isDeleted, 
            "name" to party.name, "phone" to party.phone, "address" to party.address,
            "type" to party.type.name, "syncId" to party.syncId, "lastUpdated" to party.lastUpdated
        ))
    }

    private suspend fun uploadEntryInternal(userId: String, entry: LedgerEntry, party: Party) {
        val weight = entry.weight ?: 0.0
        val rate = entry.rate ?: 0.0
        val fare = entry.fare ?: 0.0
        val advPayment = entry.advPayment ?: 0.0
        if (isInvalidDouble(weight, "Ledger Entry") || isInvalidDouble(rate, "Ledger Entry") || isInvalidDouble(fare, "Ledger Entry") || isInvalidDouble(advPayment, "Ledger Entry")) {
            Log.e("SyncManager", "Refusing to upload corrupted entry: ${entry.syncId}")
            return
        }
        uploadEntity(userId, "ledger_entries", entry.syncId, mapOf<String, Any>("schemaVersion" to 1, "isDeleted" to entry.isDeleted, 
            "partySyncId" to party.syncId, "date" to entry.date,
            "truckNumber" to (entry.truckNumber ?: ""), "mine" to (entry.mine ?: ""),
            "warehouse" to (entry.warehouse ?: ""), "weight" to weight, "rate" to rate,
            "fare" to fare, "advPayment" to advPayment,
            "syncId" to entry.syncId, "lastUpdated" to entry.lastUpdated
        ))
    }

    private suspend fun uploadPaymentInternal(userId: String, payment: Payment, party: Party) {
        if (isInvalidDouble(payment.amount, "Payment")) {
            Log.e("SyncManager", "Refusing to upload corrupted payment: ${payment.syncId}")
            return
        }
        uploadEntity(userId, "payments", payment.syncId, mapOf<String, Any>("schemaVersion" to 1, "isDeleted" to payment.isDeleted, 
            "partySyncId" to party.syncId, "date" to payment.date, "amount" to payment.amount,
            "type" to payment.type.name, "note" to (payment.note ?: ""),
            "syncId" to payment.syncId, "lastUpdated" to payment.lastUpdated
        ))
    }

    private suspend fun uploadExpenseInternal(userId: String, expense: Expense) {
        if (isInvalidDouble(expense.amount, "Expense")) return
        uploadEntity(userId, "expenses", expense.syncId, mapOf<String, Any>("schemaVersion" to 1, "isDeleted" to expense.isDeleted, 
            "amount" to expense.amount, "category" to expense.category.name,
            "date" to expense.date, "note" to (expense.note ?: ""),
            "syncId" to expense.syncId, "lastUpdated" to expense.lastUpdated
        ))
    }

    private suspend fun uploadNoteInternal(userId: String, note: Note, folderSyncId: String?) {
        uploadEntity(userId, "notes", note.syncId, mapOf<String, Any>("schemaVersion" to 1, "isDeleted" to note.isDeleted, 
            "title" to note.title, "content" to note.content, "date" to note.date,
            "isPinned" to note.isPinned, "folderSyncId" to (folderSyncId ?: ""),
            "color" to (note.color ?: -1), "textColor" to (note.textColor ?: -1),
            "isLocked" to note.isLocked, "fontSize" to (note.fontSize ?: -1f),
            "bgImageId" to (note.bgImageId ?: -1),
            "syncId" to note.syncId, "lastUpdated" to note.lastUpdated
        ))
    }

    private suspend fun uploadFolderInternal(userId: String, folder: Folder) {
        uploadEntity(userId, "folders", folder.syncId, mapOf<String, Any>("schemaVersion" to 1, "isDeleted" to folder.isDeleted, 
            "name" to folder.name, "dateCreated" to folder.dateCreated,
            "syncId" to folder.syncId, "lastUpdated" to folder.lastUpdated
        ))
    }

    private suspend fun uploadReminderInternal(userId: String, reminder: Reminder, listSyncId: String) {
        uploadEntity(userId, "reminders", reminder.syncId, mapOf<String, Any>("schemaVersion" to 1, "isDeleted" to reminder.isDeleted, 
            "title" to reminder.title, "note" to (reminder.note ?: ""),
            "url" to (reminder.url ?: ""), "listSyncId" to listSyncId,
            "dueDate" to (reminder.dueDate ?: 0L), "isCompleted" to reminder.isCompleted,
            "isFlagged" to reminder.isFlagged, "priority" to reminder.priority.name,
            "category" to reminder.category.name,
            "syncId" to reminder.syncId, "lastUpdated" to reminder.lastUpdated
        ))
    }

    private suspend fun uploadFuelEntryInternal(userId: String, entry: FuelEntry) {
        if (isInvalidDouble(entry.mileage, "Fuel Entry") || isInvalidDouble(entry.liters, "Fuel Entry") || isInvalidDouble(entry.amount, "Fuel Entry")) return
        val vehicleSyncId = dao.getVehicleById(entry.vehicleId)?.syncId ?: ""
        val data = mutableMapOf<String, Any>(
            "schemaVersion" to 1, "isDeleted" to entry.isDeleted,
            "vehicleSyncId" to vehicleSyncId,
            "mileage" to entry.mileage, "liters" to entry.liters, "amount" to entry.amount,
            "tripFrom" to entry.trip?.tripFrom.orEmpty(), "tripTo" to entry.trip?.tripTo.orEmpty(),
            "tripKm" to (entry.trip?.tripKm ?: 0.0),
            "tripVia" to entry.trip?.tripVia.orEmpty(),
            "isFullTank" to entry.countsAsFullTank(),
            "date" to entry.date, "syncId" to entry.syncId, "lastUpdated" to entry.lastUpdated
        )
        entry.note?.trim()?.takeIf { it.isNotEmpty() }?.let { data["note"] = it }
        uploadEntity(userId, "fuel_entries", entry.syncId, data)
    }

    private suspend fun uploadMaintenanceEntryInternal(userId: String, entry: MaintenanceEntry) {
        if (isInvalidDouble(entry.mileage, "Maintenance") || isInvalidDouble(entry.cost, "Maintenance")) return
        val vehicleSyncId = dao.getVehicleById(entry.vehicleId)?.syncId ?: ""
        val data = mutableMapOf<String, Any>(
            "schemaVersion" to 1, "isDeleted" to entry.isDeleted,
            "vehicleSyncId" to vehicleSyncId,
            "mileage" to entry.mileage, "cost" to entry.cost, "description" to entry.description,
            "type" to entry.type, "date" to entry.date, "syncId" to entry.syncId, "lastUpdated" to entry.lastUpdated
        )
        entry.note?.trim()?.takeIf { it.isNotEmpty() }?.let { data["note"] = it }
        uploadEntity(userId, "maintenance_entries", entry.syncId, data)
    }

    private suspend fun uploadVehicleInternal(userId: String, vehicle: Vehicle) {
        val data = mutableMapOf<String, Any>(
            "schemaVersion" to 1, "isDeleted" to vehicle.isDeleted,
            "name" to vehicle.name, "plateNumber" to vehicle.plateNumber,
            "type" to vehicle.type, "currentMileage" to vehicle.currentMileage,
            "isPrimary" to vehicle.isPrimary,
            "syncId" to vehicle.syncId, "lastUpdated" to vehicle.lastUpdated
        )
        vehicle.oilChangeIntervalKm?.takeIf { it.isFinite() && it > 0 }?.let {
            data["oilChangeIntervalKm"] = it
        }
        vehicle.tokenTaxExpiry?.takeIf { it > 0 }?.let { data["tokenTaxExpiry"] = it }
        vehicle.fitnessExpiry?.takeIf { it > 0 }?.let { data["fitnessExpiry"] = it }
        vehicle.routePermitExpiry?.takeIf { it > 0 }?.let { data["routePermitExpiry"] = it }
        vehicle.insuranceExpiry?.takeIf { it > 0 }?.let { data["insuranceExpiry"] = it }
        uploadEntity(userId, "vehicles", vehicle.syncId, data)
    }

    private suspend fun uploadEntity(userId: String, collection: String, syncId: String, data: Map<String, Any>) {
        enqueueSyncWorker(userId, collection, syncId)
    }

    // ── Deletion Helpers ──────────────────────────────────────────────────────

    suspend fun deleteParty(party: Party) = deleteEntity("parties", party.syncId)
    suspend fun deleteEntry(entry: LedgerEntry) = deleteEntity("ledger_entries", entry.syncId)
    suspend fun deletePayment(payment: Payment) = deleteEntity("payments", payment.syncId)
    suspend fun deleteExpense(expense: Expense) = deleteEntity("expenses", expense.syncId)
    suspend fun deleteNote(note: Note) = deleteEntity("notes", note.syncId)
    suspend fun deleteFolder(folder: Folder) = deleteEntity("folders", folder.syncId)
    suspend fun deleteReminderList(list: ReminderList) = deleteEntity("reminder_lists", list.syncId)
    suspend fun deleteReminder(reminder: Reminder) = deleteEntity("reminders", reminder.syncId)
    suspend fun deleteFuelEntry(entry: FuelEntry) = deleteEntity("fuel_entries", entry.syncId)
    suspend fun deleteMaintenanceEntry(entry: MaintenanceEntry) = deleteEntity("maintenance_entries", entry.syncId)
    suspend fun deleteVehicle(vehicle: Vehicle) = deleteEntity("vehicles", vehicle.syncId)
    suspend fun deleteStock(stock: Stock) = deleteEntity("stocks", stock.syncId)
    suspend fun deleteStockEntry(entry: StockEntry) = deleteEntity("stock_entries", entry.syncId)

    private suspend fun deleteEntity(collection: String, syncId: String) {
        val userId = firebaseManager.getUserId() ?: return
        enqueueSyncWorker(userId, collection, syncId)
    }

    private fun enqueueSyncWorker(userId: String, collection: String, syncId: String) {
        if (firebaseManager.getUserId() != userId) return
        val workManager = androidx.work.WorkManager.getInstance(context)
        val workData = androidx.work.workDataOf("owner" to userId, "collection" to collection, "syncId" to syncId)
        val constraints = androidx.work.Constraints.Builder()
            .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
            .build()
        val request = androidx.work.OneTimeWorkRequestBuilder<com.example.awancoalledger.workers.SyncWorker>()
            .setConstraints(constraints)
            .setInputData(workData)
            .build()
        workManager.enqueueUniqueWork("sync_${userId}_${collection}_${syncId}", androidx.work.ExistingWorkPolicy.REPLACE, request)
    }
}
