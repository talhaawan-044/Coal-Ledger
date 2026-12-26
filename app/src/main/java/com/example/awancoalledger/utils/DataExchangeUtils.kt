package com.example.awancoalledger.utils

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.awancoalledger.data.*
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

data class BackupMetadata(
    val schemaVersion: Int = DataExchangeUtils.CURRENT_BACKUP_SCHEMA_VERSION,
    val appVersion: String? = null,
    val exportedAt: Long? = null,
    val totalRecords: Int? = null,
    val sha256: String? = null,
    val accountUid: String? = null,
    val accountEmail: String? = null,
    val ownerName: String? = null
)

enum class BackupChecksumStatus {
    VERIFIED,
    MISMATCH,
    LEGACY_NONE
}

data class BackupPreview(
    val totalRecords: Int,
    val parties: Int,
    val entries: Int,
    val payments: Int,
    val expenses: Int,
    val reminderLists: Int,
    val reminders: Int,
    val stocks: Int,
    val stockEntries: Int,
    val folders: Int,
    val notes: Int,
    val vehicles: Int,
    val fuelEntries: Int,
    val maintenanceEntries: Int,
    val hasSettings: Boolean,
    val hasImages: Boolean,
    val appVersion: String?,
    val exportedAt: Long?,
    val checksumStatus: BackupChecksumStatus,
    val accountUid: String? = null,
    val accountEmail: String? = null,
    val ownerName: String? = null
)

data class ParsedBackup(
    val data: BackupData,
    val preview: BackupPreview
)

data class BackupData(
    val parties: List<Party>? = emptyList(),
    val entries: List<LedgerEntry>? = emptyList(),
    val payments: List<Payment>? = emptyList(),
    val expenses: List<Expense>? = emptyList(),
    val reminderLists: List<ReminderList>? = emptyList(),
    val reminders: List<Reminder>? = emptyList(),
    val stocks: List<Stock>? = emptyList(),
    val stockEntries: List<StockEntry>? = emptyList(),
    val notes: List<Note>? = emptyList(),
    val folders: List<Folder>? = emptyList(),
    val fuelEntries: List<FuelEntry>? = emptyList(),
    val maintenanceEntries: List<MaintenanceEntry>? = emptyList(),
    val vehicles: List<Vehicle>? = emptyList(),
    val settings: Map<String, String?>? = emptyMap(),
    val logoBase64: String? = null,
    val signatureBase64: String? = null,
    val metadata: BackupMetadata? = null
)

object DataExchangeUtils {
    const val CURRENT_BACKUP_SCHEMA_VERSION = 2

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val canonicalGson: Gson = Gson()

    fun serializeBackup(data: BackupData): String {
        return gson.toJson(data)
    }

    fun computeTotalRecords(data: BackupData): Int =
        data.parties.orEmpty().size +
            data.entries.orEmpty().size +
            data.payments.orEmpty().size +
            data.expenses.orEmpty().size +
            data.reminderLists.orEmpty().size +
            data.reminders.orEmpty().size +
            data.stocks.orEmpty().size +
            data.stockEntries.orEmpty().size +
            data.folders.orEmpty().size +
            data.notes.orEmpty().size +
            data.vehicles.orEmpty().size +
            data.fuelEntries.orEmpty().size +
            data.maintenanceEntries.orEmpty().size

    fun computePayloadChecksum(data: BackupData): String {
        val payloadJson = canonicalGson.toJson(data.copy(metadata = null))
        val digest = MessageDigest.getInstance("SHA-256").digest(payloadJson.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun withMetadata(
        data: BackupData,
        appVersion: String?,
        exportedAt: Long = System.currentTimeMillis(),
        accountUid: String? = null,
        accountEmail: String? = null,
        ownerName: String? = null
    ): BackupData {
        val withoutMeta = data.copy(metadata = null)
        val resolvedOwner = ownerName?.trim()?.takeIf { it.isNotEmpty() }
            ?: data.settings?.get("ownerName")?.trim()?.takeIf { it.isNotEmpty() }
        val metadata = BackupMetadata(
            schemaVersion = CURRENT_BACKUP_SCHEMA_VERSION,
            appVersion = appVersion,
            exportedAt = exportedAt,
            totalRecords = computeTotalRecords(withoutMeta),
            sha256 = computePayloadChecksum(withoutMeta),
            accountUid = accountUid?.trim()?.takeIf { it.isNotEmpty() },
            accountEmail = accountEmail?.trim()?.takeIf { it.isNotEmpty() },
            ownerName = resolvedOwner
        )
        return withoutMeta.copy(metadata = metadata)
    }

    /**
     * Lightweight read of only the optional metadata block without sanitizing the whole file.
     */
    fun peekMetadata(json: String): BackupMetadata? {
        return runCatching {
            val obj = JsonParser.parseString(json.trim()).takeIf { it.isJsonObject }?.asJsonObject
                ?: return null
            val metaObj = obj.get("metadata")?.takeIf { it.isJsonObject } ?: return null
            gson.fromJson(metaObj, BackupMetadata::class.java)
        }.getOrNull()
    }

    fun parseBackupWithPreview(
        json: String,
        fallbackTimestamp: Long? = null
    ): ParsedBackup? {
        return try {
            val trimmed = json.trim()
            if (trimmed.isEmpty()) return null
            val element = JsonParser.parseString(trimmed)
            if (!element.isJsonObject) return null
            val obj = element.asJsonObject
            if (recognizedBackupKeys.none { obj.has(it) }) return null
            val raw = gson.fromJson(obj, BackupData::class.java) ?: return null
            val expectedHash = raw.metadata?.sha256?.takeIf { it.isNotBlank() }
            val checksumStatus = when {
                expectedHash == null -> BackupChecksumStatus.LEGACY_NONE
                computePayloadChecksum(raw).equals(expectedHash, ignoreCase = true) -> BackupChecksumStatus.VERIFIED
                else -> BackupChecksumStatus.MISMATCH
            }
            val sanitized = sanitizeBackup(raw)
            val preview = BackupPreview(
                totalRecords = computeTotalRecords(sanitized),
                parties = sanitized.parties.orEmpty().size,
                entries = sanitized.entries.orEmpty().size,
                payments = sanitized.payments.orEmpty().size,
                expenses = sanitized.expenses.orEmpty().size,
                reminderLists = sanitized.reminderLists.orEmpty().size,
                reminders = sanitized.reminders.orEmpty().size,
                stocks = sanitized.stocks.orEmpty().size,
                stockEntries = sanitized.stockEntries.orEmpty().size,
                folders = sanitized.folders.orEmpty().size,
                notes = sanitized.notes.orEmpty().size,
                vehicles = sanitized.vehicles.orEmpty().size,
                fuelEntries = sanitized.fuelEntries.orEmpty().size,
                maintenanceEntries = sanitized.maintenanceEntries.orEmpty().size,
                hasSettings = sanitized.settings.orEmpty().isNotEmpty(),
                hasImages = !sanitized.logoBase64.isNullOrBlank() || !sanitized.signatureBase64.isNullOrBlank(),
                appVersion = raw.metadata?.appVersion?.takeIf { it.isNotBlank() },
                exportedAt = raw.metadata?.exportedAt?.takeIf { it > 0L } ?: fallbackTimestamp,
                checksumStatus = checksumStatus,
                accountUid = raw.metadata?.accountUid?.takeIf { it.isNotBlank() },
                accountEmail = raw.metadata?.accountEmail?.takeIf { it.isNotBlank() },
                ownerName = raw.metadata?.ownerName?.takeIf { it.isNotBlank() }
                    ?: sanitized.settings?.get("ownerName")?.takeIf { it.isNotBlank() }
            )
            ParsedBackup(sanitized, preview)
        } catch (e: Exception) {
            logWarn("Failed to parse backup with preview", e)
            null
        }
    }

    private val recognizedBackupKeys = setOf(
        "parties", "entries", "payments", "expenses",
        "reminderLists", "reminders", "stocks", "stockEntries",
        "notes", "folders", "fuelEntries", "maintenanceEntries",
        "vehicles", "settings"
    )

    fun deserializeBackup(json: String): BackupData? {
        return try {
            val trimmed = json.trim()
            if (trimmed.isEmpty()) return null
            val element = JsonParser.parseString(trimmed)
            if (!element.isJsonObject) return null
            val obj = element.asJsonObject
            if (recognizedBackupKeys.none { obj.has(it) }) return null
            val parsed = gson.fromJson(obj, BackupData::class.java) ?: return null
            sanitizeBackup(parsed)
        } catch (e: Exception) {
            logWarn("Failed to deserialize backup JSON", e)
            null
        }
    }

    private fun logWarn(message: String, e: Exception) {
        try {
            Log.w("DataExchangeUtils", message, e)
        } catch (_: RuntimeException) {
            // android.util.Log is not mocked in local JVM unit tests.
        }
    }

    /**
     * Guards against Gson bypassing Kotlin non-null defaults when restoring older
     * backup files, and ensures fuel/maintenance entries are never orphaned if an
     * older backup lacks matching vehicle rows.
     */
    @Suppress("UNCHECKED_CAST")
    private fun sanitizeBackup(raw: BackupData): BackupData {
        val safeVehicles = (raw.vehicles as List<Vehicle?>?).orEmpty().filterNotNull().map { v ->
            val syncId = (v.syncId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val name = (v.name as String?)?.takeIf { it.isNotBlank() } ?: "Vehicle"
            val plate = (v.plateNumber as String?).orEmpty()
            val type = (v.type as String?)?.takeIf { it.isNotBlank() } ?: "TRUCK"
            val mileage = if (v.currentMileage.isFinite() && v.currentMileage >= 0.0) v.currentMileage else 0.0
            v.copy(
                name = name,
                plateNumber = plate,
                type = type,
                currentMileage = mileage,
                syncId = syncId,
                oilChangeIntervalKm = v.oilChangeIntervalKm?.takeIf { it.isFinite() && it > 0.0 },
                tokenTaxExpiry = v.tokenTaxExpiry?.takeIf { it > 0L },
                fitnessExpiry = v.fitnessExpiry?.takeIf { it > 0L },
                routePermitExpiry = v.routePermitExpiry?.takeIf { it > 0L },
                insuranceExpiry = v.insuranceExpiry?.takeIf { it > 0L }
            )
        }.toMutableList()

        val safeFuel = (raw.fuelEntries as List<FuelEntry?>?).orEmpty().filterNotNull().map { f ->
            val syncId = (f.syncId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val safeTrip = f.trip?.let { t ->
                val from = (t.tripFrom as String?)?.trim().orEmpty()
                val to = (t.tripTo as String?)?.trim().orEmpty()
                val via = (t.tripVia as String?)?.trim()?.takeIf { it.isNotEmpty() }
                if (from.isNotEmpty() && to.isNotEmpty() && t.tripKm.isFinite() && t.tripKm > 0.0) {
                    t.copy(tripFrom = from, tripTo = to, tripVia = via, tripCosts = t.tripCosts?.takeIf { it.valid() })
                } else null
            }
            val safeNote = (f.note as String?)?.trim()?.takeIf { it.isNotEmpty() }
            f.copy(
                vehicleId = if (f.vehicleId > 0) f.vehicleId else 1,
                mileage = if (f.mileage.isFinite() && f.mileage >= 0.0) f.mileage else 0.0,
                liters = if (f.liters.isFinite() && f.liters >= 0.0) f.liters else 0.0,
                amount = if (f.amount.isFinite() && f.amount >= 0.0) f.amount else 0.0,
                syncId = syncId,
                trip = safeTrip,
                note = safeNote
            )
        }

        val safeMaint = (raw.maintenanceEntries as List<MaintenanceEntry?>?).orEmpty().filterNotNull().map { m ->
            val syncId = (m.syncId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val desc = (m.description as String?).orEmpty()
            val type = (m.type as String?)?.takeIf { it.isNotBlank() } ?: "OIL_CHANGE"
            val safeNote = (m.note as String?)?.trim()?.takeIf { it.isNotEmpty() }
            m.copy(
                vehicleId = if (m.vehicleId > 0) m.vehicleId else 1,
                mileage = if (m.mileage.isFinite() && m.mileage >= 0.0) m.mileage else 0.0,
                cost = if (m.cost.isFinite() && m.cost >= 0.0) m.cost else 0.0,
                description = desc,
                type = type,
                syncId = syncId,
                note = safeNote
            )
        }

        val existingVehicleIds = safeVehicles.map { it.id }.toSet()
        val missingVehicleIds = (
            safeFuel.filter { !it.isDeleted }.map { it.vehicleId } +
                safeMaint.filter { !it.isDeleted }.map { it.vehicleId }
            ).filter { it !in existingVehicleIds }.distinct().sorted()

        val hasPrimary = safeVehicles.any { !it.isDeleted && it.isPrimary }
        missingVehicleIds.forEachIndexed { idx, missingId ->
            val maxMileage = maxOf(
                safeFuel.filter { it.vehicleId == missingId && !it.isDeleted }.maxOfOrNull { it.mileage } ?: 0.0,
                safeMaint.filter { it.vehicleId == missingId && !it.isDeleted }.maxOfOrNull { it.mileage } ?: 0.0
            )
            safeVehicles.add(
                Vehicle(
                    id = missingId,
                    name = if (missingId == 1) "Primary Vehicle" else "Vehicle $missingId",
                    plateNumber = "",
                    type = "TRUCK",
                    currentMileage = maxMileage,
                    isPrimary = !hasPrimary && idx == 0
                )
            )
        }

        val safeParties = (raw.parties as List<Party?>?).orEmpty().filterNotNull().map { p ->
            p.copy(
                name = (p.name as String?).orEmpty(),
                phone = (p.phone as String?).orEmpty(),
                address = (p.address as String?).orEmpty(),
                type = (p.type as PartyType?) ?: PartyType.BUYER,
                syncId = (p.syncId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            )
        }
        val partyIds = safeParties.map { it.id }.toSet()
        val safeEntries = (raw.entries as List<LedgerEntry?>?).orEmpty().filterNotNull()
            .filter { it.partyId in partyIds }
            .map { e ->
                e.copy(
                    weight = e.weight?.takeIf { it.isFinite() },
                    rate = e.rate?.takeIf { it.isFinite() },
                    fare = e.fare?.takeIf { it.isFinite() },
                    advPayment = e.advPayment?.takeIf { it.isFinite() },
                    syncId = (e.syncId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                )
            }
        val safePayments = (raw.payments as List<Payment?>?).orEmpty().filterNotNull()
            .filter { it.partyId in partyIds }
            .map { p ->
                p.copy(
                    amount = if (p.amount.isFinite()) p.amount else 0.0,
                    type = (p.type as PaymentType?) ?: PaymentType.THEY_PAID,
                    syncId = (p.syncId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                )
            }

        val safeExpenses = (raw.expenses as List<Expense?>?).orEmpty().filterNotNull().map { ex ->
            ex.copy(
                amount = if (ex.amount.isFinite()) ex.amount else 0.0,
                category = (ex.category as ExpenseCategory?) ?: ExpenseCategory.OTHERS,
                syncId = (ex.syncId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            )
        }

        val safeReminderLists = (raw.reminderLists as List<ReminderList?>?).orEmpty().filterNotNull().map { rl ->
            rl.copy(
                name = (rl.name as String?).orEmpty(),
                iconName = (rl.iconName as String?).orEmpty(),
                syncId = (rl.syncId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            )
        }
        val reminderListIds = safeReminderLists.map { it.id }.toSet()
        val safeReminders = (raw.reminders as List<Reminder?>?).orEmpty().filterNotNull()
            .filter { it.listId in reminderListIds }
            .map { r ->
                r.copy(
                    title = (r.title as String?).orEmpty(),
                    priority = (r.priority as ReminderPriority?) ?: ReminderPriority.NONE,
                    category = (r.category as ReminderCategory?) ?: ReminderCategory.GENERAL,
                    recurrence = (r.recurrence as ReminderRecurrence?) ?: ReminderRecurrence.NONE,
                    syncId = (r.syncId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                )
            }

        val safeStocks = (raw.stocks as List<Stock?>?).orEmpty().filterNotNull().map { s ->
            s.copy(
                mineName = (s.mineName as String?).orEmpty(),
                totalWeight = if (s.totalWeight.isFinite()) s.totalWeight else 0.0,
                peakWeight = if (s.peakWeight.isFinite()) s.peakWeight else 0.0,
                syncId = (s.syncId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            )
        }
        val stockIds = safeStocks.map { it.id }.toSet()
        val safeStockEntries = (raw.stockEntries as List<StockEntry?>?).orEmpty().filterNotNull()
            .filter { it.stockId in stockIds }
            .map { se ->
                se.copy(
                    weight = if (se.weight.isFinite()) se.weight else 0.0,
                    warehouse = (se.warehouse as String?).orEmpty(),
                    syncId = (se.syncId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                )
            }

        val safeFolders = (raw.folders as List<Folder?>?).orEmpty().filterNotNull().map { fl ->
            fl.copy(
                name = (fl.name as String?).orEmpty(),
                syncId = (fl.syncId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            )
        }
        val folderIds = safeFolders.map { it.id }.toSet()
        val safeNotes = (raw.notes as List<Note?>?).orEmpty().filterNotNull().map { n ->
            val validFolderId = n.folderId?.takeIf { it in folderIds }
            n.copy(
                title = (n.title as String?).orEmpty(),
                content = (n.content as String?).orEmpty(),
                folderId = validFolderId,
                fontSize = n.fontSize?.takeIf { it.isFinite() },
                syncId = (n.syncId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            )
        }

        return raw.copy(
            parties = safeParties,
            entries = safeEntries,
            payments = safePayments,
            expenses = safeExpenses,
            reminderLists = safeReminderLists,
            reminders = safeReminders,
            stocks = safeStocks,
            stockEntries = safeStockEntries,
            folders = safeFolders,
            notes = safeNotes,
            vehicles = safeVehicles,
            fuelEntries = safeFuel,
            maintenanceEntries = safeMaint,
            settings = raw.settings.orEmpty()
        )
    }

    /**
     * Encodes a file to Base64 string for embedding in backup JSON.
     */
    fun fileToBase64(context: Context, fileName: String): String? {
        return try {
            val file = File(context.filesDir, fileName)
            if (file.exists()) {
                val bytes = file.readBytes()
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            } else null
        } catch (e: Exception) {
            logWarn("Failed to encode file to Base64: $fileName", e)
            null
        }
    }

    /**
     * Decodes a Base64 string and saves it as a file in internal storage.
     * Returns the file URI.
     */
    fun base64ToFile(context: Context, base64: String, fileName: String): Uri? {
        return try {
            val bytes = Base64.decode(base64, Base64.NO_WRAP)
            val file = File(context.filesDir, fileName)
            FileOutputStream(file).use { it.write(bytes) }
            Uri.fromFile(file)
        } catch (e: Exception) {
            logWarn("Failed to decode Base64 to file: $fileName", e)
            null
        }
    }

    /**
     * Copies an image from a URI to internal storage to ensure persistent access.
     * Returns the URI of the copied file.
     */
    fun copyImageToInternal(context: Context, uri: Uri, fileName: String): Uri? {
        return try {
            val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
            val file = File(context.filesDir, fileName)
            
            if (inputStream != null) {
                val bitmap = android.graphics.BitmapFactory.decodeStream(inputStream)
                inputStream.close()
                
                if (bitmap != null) {
                    val maxDim = 400
                    val ratio = Math.min(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
                    val scaledBitmap = if (ratio < 1) {
                        android.graphics.Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt(), (bitmap.height * ratio).toInt(), true)
                    } else {
                        bitmap
                    }
                    
                    val outputStream = FileOutputStream(file)
                    scaledBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 60, outputStream)
                    outputStream.flush()
                    outputStream.close()
                    
                    if (scaledBitmap != bitmap) {
                        scaledBitmap.recycle()
                    }
                    bitmap.recycle()
                } else {
                    return null
                }
            } else {
                return null
            }
            Uri.fromFile(file)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun downloadImage(context: Context, urlString: String, fileName: String): Uri? {
        return try {
            val url = java.net.URL(urlString)
            val connection = url.openConnection() as java.net.HttpURLConnection
            connection.doInput = true
            connection.connect()
            val input = connection.inputStream
            val file = File(context.filesDir, fileName)
            val output = FileOutputStream(file)
            input.use { i ->
                output.use { o ->
                    i.copyTo(o)
                }
            }
            Uri.fromFile(file)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    private fun sanitizeFileNamePart(raw: String): String {
        return raw.trim()
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .trim('_')
    }

    private fun formatOrdinalDay(day: Int): String {
        val suffix = if (day in 11..13) {
            "th"
        } else {
            when (day % 10) {
                1 -> "st"
                2 -> "nd"
                3 -> "rd"
                else -> "th"
            }
        }
        return "$day$suffix"
    }

    /**
     * Builds a readable export filename:
     * `<OwnerName>_<AppName>_<Mon>_<DayOrdinal>_<Year>.json`
     * (omits `<OwnerName>_` if no owner name is set).
     */
    fun buildBackupFileName(
        context: Context,
        ownerName: String,
        timestampMillis: Long = System.currentTimeMillis()
    ): String {
        val sanitizedOwner = sanitizeFileNamePart(ownerName)
        val sanitizedAppName = sanitizeFileNamePart(
            context.getString(com.example.awancoalledger.R.string.app_name)
        ).ifEmpty { "Coal_Ledger" }

        val calendar = java.util.Calendar.getInstance().apply {
            timeInMillis = timestampMillis
        }
        val month = java.text.SimpleDateFormat("MMM", java.util.Locale.ENGLISH).format(calendar.time)
        val day = formatOrdinalDay(calendar.get(java.util.Calendar.DAY_OF_MONTH))
        val year = calendar.get(java.util.Calendar.YEAR)

        val prefix = if (sanitizedOwner.isNotEmpty()) "${sanitizedOwner}_" else ""
        return "${prefix}${sanitizedAppName}_${month}_${day}_${year}.json"
    }

    fun savePreRestoreSnapshot(
        context: Context,
        data: BackupData,
        accountUid: String? = null,
        accountEmail: String? = null,
        ownerName: String? = null
    ): Boolean {
        return try {
            val withMeta = withMetadata(
                data = data,
                appVersion = getAppVersionName(context),
                accountUid = accountUid,
                accountEmail = accountEmail,
                ownerName = ownerName
            )
            val json = serializeBackup(withMeta)
            val timestamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault())
                .format(java.util.Date())
            val fileName = "pre_restore_$timestamp.json"
            val treeUriString = SettingsRepository(context).getBackupFolderUri()
            val accountFolder = BackupFolderManager.resolveAccountFolderName(accountEmail, accountUid)
            BackupFolderManager.writeBackup(
                context = context,
                category = BackupCategory.PRE_RESTORE,
                fileName = fileName,
                json = json,
                treeUriString = treeUriString,
                accountFolder = accountFolder
            ).success
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Keeps the latest 5 snapshots in each category (scheduled, manual, pre-restore).
     */
    fun cleanupBackups(context: Context) {
        BackupFolderManager.cleanupInternalBackups(context)
    }

    fun getAppVersionName(context: Context): String? =
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
}
