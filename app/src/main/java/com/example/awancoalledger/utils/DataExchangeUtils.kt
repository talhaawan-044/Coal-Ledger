package com.example.awancoalledger.utils

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.awancoalledger.data.*
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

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
    val signatureBase64: String? = null
)

object DataExchangeUtils {
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    fun serializeBackup(data: BackupData): String {
        return gson.toJson(data)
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
            null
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
                    FuelTrip(from, to, t.tripKm, via, t.isRoundTrip)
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

        val safeParties = (raw.parties as List<Party?>?).orEmpty().filterNotNull()
        val partyIds = safeParties.map { it.id }.toSet()
        val safeEntries = (raw.entries as List<LedgerEntry?>?).orEmpty().filterNotNull().filter { it.partyId in partyIds }
        val safePayments = (raw.payments as List<Payment?>?).orEmpty().filterNotNull().filter { it.partyId in partyIds }

        val safeReminderLists = (raw.reminderLists as List<ReminderList?>?).orEmpty().filterNotNull()
        val reminderListIds = safeReminderLists.map { it.id }.toSet()
        val safeReminders = (raw.reminders as List<Reminder?>?).orEmpty().filterNotNull().filter { it.listId in reminderListIds }

        val safeStocks = (raw.stocks as List<Stock?>?).orEmpty().filterNotNull()
        val stockIds = safeStocks.map { it.id }.toSet()
        val safeStockEntries = (raw.stockEntries as List<StockEntry?>?).orEmpty().filterNotNull().filter { it.stockId in stockIds }

        return raw.copy(
            parties = safeParties,
            entries = safeEntries,
            payments = safePayments,
            reminderLists = safeReminderLists,
            reminders = safeReminders,
            stocks = safeStocks,
            stockEntries = safeStockEntries,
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

    /**
     * Ensures only the latest 5 backup files (JSON) are kept in the backup directory.
     */
    fun cleanupBackups(context: Context) {
        try {
            val directory = File(context.filesDir, "backups")
            if (!directory.exists()) return
            
            val files = directory.listFiles { file ->
                file.isFile && file.name.endsWith(".json")
            } ?: return
            
            if (files.size > 5) {
                // Sort by last modified (oldest first)
                files.sortBy { it.lastModified() }
                
                val toDeleteCount = files.size - 5
                for (i in 0 until toDeleteCount) {
                    if (files[i].delete()) {
                        android.util.Log.d("DataExchangeUtils", "Deleted old backup: ${files[i].name}")
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
