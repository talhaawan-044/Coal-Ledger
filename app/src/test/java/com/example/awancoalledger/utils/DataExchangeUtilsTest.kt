package com.example.awancoalledger.utils

import com.example.awancoalledger.data.ExpenseCategory
import com.example.awancoalledger.data.FuelEntry
import com.example.awancoalledger.data.FuelTrip
import com.example.awancoalledger.data.MaintenanceEntry
import com.example.awancoalledger.data.PartyType
import com.example.awancoalledger.data.PaymentType
import com.example.awancoalledger.data.ReminderCategory
import com.example.awancoalledger.data.ReminderPriority
import com.example.awancoalledger.data.ReminderRecurrence
import com.example.awancoalledger.data.Vehicle
import com.example.awancoalledger.data.countsAsFullTank
import com.example.awancoalledger.viewmodel.features.documentExpiryAlerts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DataExchangeUtilsTest {

    @Test
    fun rejectsEmptyAndInvalidJson() {
        assertNull(DataExchangeUtils.deserializeBackup(""))
        assertNull(DataExchangeUtils.deserializeBackup("   "))
        assertNull(DataExchangeUtils.deserializeBackup("{}"))
        assertNull(DataExchangeUtils.deserializeBackup("[]"))
        assertNull(DataExchangeUtils.deserializeBackup("not json"))
        assertNull(DataExchangeUtils.deserializeBackup("""{"unrelated": 123}"""))
    }

    @Test
    fun restoresLegacyV20BackupWithoutNewFieldsOrSettings() {
        val legacyJson = """
            {
              "vehicles": [
                {
                  "id": 1,
                  "name": "Hino Truck",
                  "plateNumber": "LEA-1234",
                  "type": "TRUCK",
                  "currentMileage": 45000.0,
                  "isPrimary": true,
                  "syncId": "veh-1",
                  "lastUpdated": 1700000000000,
                  "isDeleted": false
                }
              ],
              "fuelEntries": [
                {
                  "id": 10,
                  "vehicleId": 1,
                  "mileage": 45000.0,
                  "liters": 80.5,
                  "amount": 21000.0,
                  "date": 1700000000000,
                  "syncId": "fuel-1",
                  "lastUpdated": 1700000000000,
                  "isDeleted": false
                }
              ],
              "maintenanceEntries": [
                {
                  "id": 20,
                  "vehicleId": 1,
                  "mileage": 44000.0,
                  "cost": 12000.0,
                  "description": "Engine oil changed",
                  "type": "OIL_CHANGE",
                  "date": 1699900000000,
                  "syncId": "maint-1",
                  "lastUpdated": 1699900000000,
                  "isDeleted": false
                }
              ]
            }
        """.trimIndent()

        val restored = DataExchangeUtils.deserializeBackup(legacyJson)
        assertNotNull(restored)
        restored!!

        assertEquals(emptyMap<String, String?>(), restored.settings)
        assertEquals(1, restored.vehicles!!.size)
        val v = restored.vehicles.first()
        assertEquals("Hino Truck", v.name)
        assertNull(v.oilChangeIntervalKm)
        assertNull(v.tokenTaxExpiry)
        assertNull(v.fitnessExpiry)
        assertNull(v.routePermitExpiry)
        assertNull(v.insuranceExpiry)

        val f = restored.fuelEntries!!.first()
        assertNull(f.trip)
        assertNull(f.isFullTank)
        assertTrue(f.countsAsFullTank())
        assertNull(f.note)

        val m = restored.maintenanceEntries!!.first()
        assertNull(m.note)
    }

    @Test
    fun synthesizesFallbackVehicleForOrphanedEntries() {
        val orphanJson = """
            {
              "vehicles": [],
              "fuelEntries": [
                {
                  "id": 1,
                  "vehicleId": 1,
                  "mileage": 12500.0,
                  "liters": 50.0,
                  "amount": 14000.0,
                  "date": 1700000000000,
                  "syncId": "fuel-orphan"
                }
              ],
              "maintenanceEntries": [
                {
                  "id": 2,
                  "vehicleId": 3,
                  "mileage": 9800.0,
                  "cost": 5000.0,
                  "description": "Brake pads",
                  "type": "BRAKES",
                  "date": 1700000000000,
                  "syncId": "maint-orphan"
                }
              ]
            }
        """.trimIndent()

        val restored = DataExchangeUtils.deserializeBackup(orphanJson)!!
        assertEquals(2, restored.vehicles!!.size)

        val v1 = restored.vehicles.first { it.id == 1 }
        assertEquals("Primary Vehicle", v1.name)
        assertEquals(12500.0, v1.currentMileage, 0.001)
        assertTrue(v1.isPrimary)

        val v3 = restored.vehicles.first { it.id == 3 }
        assertEquals("Vehicle 3", v3.name)
        assertEquals(9800.0, v3.currentMileage, 0.001)
        assertFalse(v3.isPrimary)
    }

    @Test
    fun sanitizesNullSyncIdsMalformedTripsAndInvalidNumbers() {
        val dirtyJson = """
            {
              "vehicles": [
                null,
                {
                  "id": 2,
                  "name": "",
                  "plateNumber": null,
                  "type": "",
                  "currentMileage": -50.0,
                  "oilChangeIntervalKm": 0.0,
                  "tokenTaxExpiry": -100,
                  "fitnessExpiry": 0,
                  "syncId": ""
                }
              ],
              "fuelEntries": [
                null,
                {
                  "id": 5,
                  "vehicleId": 2,
                  "mileage": 1000.0,
                  "liters": 20.0,
                  "amount": 5000.0,
                  "note": "   ",
                  "trip": {
                    "tripFrom": "Lahore",
                    "tripTo": "",
                    "tripKm": 350.0,
                    "tripVia": "M-2"
                  }
                }
              ],
              "maintenanceEntries": [
                null,
                {
                  "id": 6,
                  "vehicleId": 2,
                  "mileage": 1200.0,
                  "cost": 3000.0,
                  "description": null,
                  "type": "",
                  "note": "   "
                }
              ]
            }
        """.trimIndent()

        val restored = DataExchangeUtils.deserializeBackup(dirtyJson)!!
        assertEquals(1, restored.vehicles!!.size)
        val v = restored.vehicles.first()
        assertEquals("Vehicle", v.name)
        assertEquals("", v.plateNumber)
        assertEquals("TRUCK", v.type)
        assertEquals(0.0, v.currentMileage, 0.001)
        assertNull(v.oilChangeIntervalKm)
        assertNull(v.tokenTaxExpiry)
        assertNull(v.fitnessExpiry)
        assertTrue(v.syncId.isNotBlank())

        assertEquals(1, restored.fuelEntries!!.size)
        val f = restored.fuelEntries.first()
        assertNull(f.trip)
        assertNull(f.note)
        assertTrue(f.syncId.isNotBlank())

        assertEquals(1, restored.maintenanceEntries!!.size)
        val m = restored.maintenanceEntries.first()
        assertEquals("", m.description)
        assertEquals("OIL_CHANGE", m.type)
        assertNull(m.note)
        assertTrue(m.syncId.isNotBlank())
    }

    @Test
    fun roundTripsNewV28FieldsCleanly() {
        val trip = FuelTrip("Islamabad", "Lahore", 375.0, "M-2 Motorway", isRoundTrip = true,
            tripSource = "ROAD", tripRoadLabel = "M-2 Motorway", tripMotorway = true,
            tripAvoidMotorways = false, tripOdometerEstimated = true, tripOdometerLinked = false,
            tripCosts = com.example.awancoalledger.data.TripCosts(1500.0, false, tolls = 200.0, revenue = 1800.0))
        val backup = BackupData(
            vehicles = listOf(
                Vehicle(
                    id = 1,
                    name = "Mazda",
                    plateNumber = "ICT-786",
                    type = "TRUCK",
                    currentMileage = 60200.0,
                    isPrimary = true,
                    syncId = "veh-rt",
                    oilChangeIntervalKm = 5000.0,
                    tokenTaxExpiry = 1800000000000L,
                    fitnessExpiry = 1805000000000L,
                    routePermitExpiry = 1810000000000L,
                    insuranceExpiry = 1815000000000L
                )
            ),
            fuelEntries = listOf(
                FuelEntry(
                    id = 1,
                    vehicleId = 1,
                    mileage = 60200.0,
                    liters = 42.5,
                    amount = 11500.0,
                    syncId = "fuel-rt",
                    trip = trip,
                    isFullTank = false,
                    note = "Highway top-up"
                )
            ),
            maintenanceEntries = listOf(
                MaintenanceEntry(
                    id = 1,
                    vehicleId = 1,
                    mileage = 60000.0,
                    cost = 18000.0,
                    description = "Tire rotation",
                    type = "TIRES",
                    syncId = "maint-rt",
                    note = "Front tires swapped"
                )
            ),
            settings = mapOf("ownerName" to "Awan")
        )

        val json = DataExchangeUtils.serializeBackup(backup)
        val restored = DataExchangeUtils.deserializeBackup(json)!!

        val v = restored.vehicles!!.first()
        assertEquals(5000.0, v.oilChangeIntervalKm!!, 0.001)
        assertEquals(1800000000000L, v.tokenTaxExpiry)
        assertEquals(1805000000000L, v.fitnessExpiry)
        assertEquals(1810000000000L, v.routePermitExpiry)
        assertEquals(1815000000000L, v.insuranceExpiry)

        val f = restored.fuelEntries!!.first()
        assertEquals(trip, f.trip)
        assertEquals(true, f.trip?.isRoundTrip)
        assertEquals(false, f.isFullTank)
        assertFalse(f.countsAsFullTank())
        assertEquals("Highway top-up", f.note)

        val m = restored.maintenanceEntries!!.first()
        assertEquals("Front tires swapped", m.note)
        assertEquals("Awan", restored.settings?.get("ownerName"))
    }

    @Test
    fun documentExpiryAlertsHandlesNullExpiredSoonAndFuture() {
        val now = 1_700_000_000_000L
        val day = 86_400_000L
        val vehicle = Vehicle(
            name = "Test",
            plateNumber = "ABC-1",
            tokenTaxExpiry = now - (5 * day),   // expired
            fitnessExpiry = now + (10 * day),   // due soon
            routePermitExpiry = now + (90 * day), // far future -> excluded
            insuranceExpiry = null              // unset -> excluded
        )

        val alerts = vehicle.documentExpiryAlerts(now)
        assertEquals(2, alerts.size)
        assertEquals("Token tax", alerts[0].label)
        assertTrue(alerts[0].isExpired)
        assertEquals("Fitness", alerts[1].label)
        assertFalse(alerts[1].isExpired)
    }

    @Test
    fun splitSavedViaRestoresStopAndHighwayLabel() {
        val both = com.example.awancoalledger.ui.screens.splitSavedVia("Kallar Kahar · M-2 Motorway")
        assertEquals("Kallar Kahar", both.first)
        assertEquals("M-2 Motorway", both.second)

        val highwayOnly = com.example.awancoalledger.ui.screens.splitSavedVia("M-2 Motorway")
        assertEquals("", highwayOnly.first)
        assertEquals("M-2 Motorway", highwayOnly.second)

        val gtRoadOnly = com.example.awancoalledger.ui.screens.splitSavedVia("GT Road (N-5)")
        assertEquals("", gtRoadOnly.first)
        assertEquals("GT Road (N-5)", gtRoadOnly.second)

        val stopOnly = com.example.awancoalledger.ui.screens.splitSavedVia("Kallar Kahar")
        assertEquals("Kallar Kahar", stopOnly.first)
        assertEquals("", stopOnly.second)

        val multiStopsWithHighway = com.example.awancoalledger.ui.screens.splitSavedVia("Chakwal · Kallar Kahar · M-2 Motorway")
        assertEquals("Chakwal · Kallar Kahar", multiStopsWithHighway.first)
        assertEquals("M-2 Motorway", multiStopsWithHighway.second)

        val empty = com.example.awancoalledger.ui.screens.splitSavedVia(null)
        assertEquals("", empty.first)
        assertEquals("", empty.second)
    }

    @Test
    fun roundTripFieldDefaultsSafelyWhenMissingInLegacyJson() {
        val json = """
            {
              "fuelEntries": [
                {
                  "id": 1,
                  "vehicleId": 1,
                  "mileage": 150160.0,
                  "liters": 40.0,
                  "amount": 10000.0,
                  "syncId": "fuel-legacy-trip",
                  "trip": {
                    "tripFrom": "Munara",
                    "tripTo": "Islamabad",
                    "tripKm": 160.1,
                    "tripVia": "Kallar Kahar · M-2 Motorway"
                  }
                }
              ]
            }
        """.trimIndent()
        val restored = DataExchangeUtils.deserializeBackup(json)!!
        val trip = restored.fuelEntries!!.first().trip!!
        assertEquals("Munara", trip.tripFrom)
        assertEquals("Islamabad", trip.tripTo)
        assertEquals(160.1, trip.tripKm, 0.001)
        assertEquals("Kallar Kahar · M-2 Motorway", trip.tripVia)
        assertNull(trip.isRoundTrip)
    }

    @Test
    fun parseFlexibleNumberHandlesThousandsAndDecimalCommas() {
        assertEquals(1250.0, com.example.awancoalledger.ui.screens.parseFlexibleNumber("1,250")!!, 0.001)
        assertEquals(1250.5, com.example.awancoalledger.ui.screens.parseFlexibleNumber("1,250.50")!!, 0.001)
        assertEquals(1250.5, com.example.awancoalledger.ui.screens.parseFlexibleNumber("1.250,50")!!, 0.001)
        assertEquals(12.5, com.example.awancoalledger.ui.screens.parseFlexibleNumber("12,5")!!, 0.001)
        assertEquals(1234567.0, com.example.awancoalledger.ui.screens.parseFlexibleNumber("1,234,567")!!, 0.001)
        assertEquals(160.1, com.example.awancoalledger.ui.screens.parseFlexibleNumber("160.1")!!, 0.001)
        assertNull(com.example.awancoalledger.ui.screens.parseFlexibleNumber(""))
        assertNull(com.example.awancoalledger.ui.screens.parseFlexibleNumber("NaN"))
        assertNull(com.example.awancoalledger.ui.screens.parseFlexibleNumber("Infinity"))
    }

    @Test
    fun splitSavedViaKeepsCustomStopsContainingHighwayWords() {
        val serviceArea = com.example.awancoalledger.ui.screens.splitSavedVia("M-2 Service Area")
        assertEquals("M-2 Service Area", serviceArea.first)
        assertEquals("", serviceArea.second)

        val hotel = com.example.awancoalledger.ui.screens.splitSavedVia("Highway Hotel")
        assertEquals("Highway Hotel", hotel.first)
        assertEquals("", hotel.second)

        val combined = com.example.awancoalledger.ui.screens.splitSavedVia("Kallar Kahar · M-2 Motorway")
        assertEquals("Kallar Kahar", combined.first)
        assertEquals("M-2 Motorway", combined.second)
    }

    @Test
    fun isMotorwayCodeDetectsCodeAfterViaCity() {
        assertTrue(com.example.awancoalledger.ui.screens.isMotorwayCode("M-2 Motorway"))
        assertTrue(com.example.awancoalledger.ui.screens.isMotorwayCode("Kallar Kahar · M-2"))
        assertFalse(com.example.awancoalledger.ui.screens.isMotorwayCode("GT Road (N-5)"))
    }

    @Test
    fun documentExpiryAlertsUsesLocalCalendarDays() {
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 23, 15, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val now = cal.timeInMillis

        val yesterdayLate = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 22, 23, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val tomorrowMorning = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 24, 8, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val vehicle = Vehicle(
            name = "Test",
            plateNumber = "ABC-1",
            tokenTaxExpiry = yesterdayLate,
            fitnessExpiry = tomorrowMorning,
            routePermitExpiry = now
        )
        val alerts = vehicle.documentExpiryAlerts(now)
        assertEquals(3, alerts.size)
        assertEquals("Token tax", alerts[0].label)
        assertEquals(-1, alerts[0].daysRemaining)
        assertTrue(alerts[0].isExpired)
        assertEquals("Route permit", alerts[1].label)
        assertEquals(0, alerts[1].daysRemaining)
        assertFalse(alerts[1].isExpired)
        assertEquals("Fitness", alerts[2].label)
        assertEquals(1, alerts[2].daysRemaining)
    }

    @Test
    fun csvEscapeNeutralizesFormulaInjectionAndQuotesSpecialChars() {
        assertEquals("'=SUM(A1:A2)", VehicleExportUtils.csvEscape("=SUM(A1:A2)"))
        assertEquals("'+500 tip", VehicleExportUtils.csvEscape("+500 tip"))
        assertEquals("'-200 discount", VehicleExportUtils.csvEscape("-200 discount"))
        assertEquals("'@cmd", VehicleExportUtils.csvEscape("@cmd"))
        assertEquals("\"hello, world\"", VehicleExportUtils.csvEscape("hello, world"))
        assertEquals("\"a\"\"b\"", VehicleExportUtils.csvEscape("a\"b"))
        assertEquals("normal note", VehicleExportUtils.csvEscape("normal note"))
    }

    @Test
    fun sanitizeDecimalInputBlocksLettersAndNormalizesPastedNumbers() {
        assertEquals("", com.example.awancoalledger.ui.screens.sanitizeDecimalInput("abcXYZ!@#"))
        assertEquals("120000", com.example.awancoalledger.ui.screens.sanitizeDecimalInput("Rs. 120,000"))
        assertEquals("1500.75", com.example.awancoalledger.ui.screens.sanitizeDecimalInput("Rs. 1,500.75"))
        assertEquals("1250.50", com.example.awancoalledger.ui.screens.sanitizeDecimalInput("1,250.50 km"))
        assertEquals("1250.50", com.example.awancoalledger.ui.screens.sanitizeDecimalInput("1.250,50"))
        assertEquals("12.5", com.example.awancoalledger.ui.screens.sanitizeDecimalInput("12,5"))
        assertEquals("12.53", com.example.awancoalledger.ui.screens.sanitizeDecimalInput("12..5.3"))
        assertEquals("500", com.example.awancoalledger.ui.screens.sanitizeDecimalInput("-500"))
    }

    @Test
    fun decimalThousandsVisualTransformationFormatsAndMapsOffsets() {
        val transform = com.example.awancoalledger.ui.screens.DecimalThousandsVisualTransformation()

        val intResult = transform.filter(androidx.compose.ui.text.AnnotatedString("120000"))
        assertEquals("120,000", intResult.text.text)
        assertEquals(0, intResult.offsetMapping.originalToTransformed(0))
        assertEquals(2, intResult.offsetMapping.originalToTransformed(2))
        assertEquals(4, intResult.offsetMapping.originalToTransformed(3))
        assertEquals(7, intResult.offsetMapping.originalToTransformed(6))
        assertEquals(0, intResult.offsetMapping.transformedToOriginal(0))
        assertEquals(3, intResult.offsetMapping.transformedToOriginal(3))
        assertEquals(3, intResult.offsetMapping.transformedToOriginal(4))
        assertEquals(6, intResult.offsetMapping.transformedToOriginal(7))

        val decResult = transform.filter(androidx.compose.ui.text.AnnotatedString("1250.50"))
        assertEquals("1,250.50", decResult.text.text)
        assertEquals(8, decResult.offsetMapping.originalToTransformed(7))
        assertEquals(7, decResult.offsetMapping.transformedToOriginal(8))

        val trailingDot = transform.filter(androidx.compose.ui.text.AnnotatedString("1000."))
        assertEquals("1,000.", trailingDot.text.text)
    }

    @Test
    fun dropsOrphanedForeignKeyChildrenDuringRestore() {
        val json = """
            {
              "parties": [
                { "id": 1, "name": "Buyer A", "phone": "", "address": "", "type": "BUYER", "syncId": "p1", "lastUpdated": 1, "isDeleted": false }
              ],
              "entries": [
                { "id": 1, "partyId": 1, "date": 1, "syncId": "e1", "lastUpdated": 1, "isDeleted": false },
                { "id": 2, "partyId": 99, "date": 1, "syncId": "e2", "lastUpdated": 1, "isDeleted": false }
              ],
              "payments": [
                { "id": 1, "partyId": 1, "date": 1, "amount": 100.0, "type": "THEY_PAID", "syncId": "pay1", "lastUpdated": 1, "isDeleted": false },
                { "id": 2, "partyId": 99, "date": 1, "amount": 50.0, "type": "THEY_PAID", "syncId": "pay2", "lastUpdated": 1, "isDeleted": false }
              ],
              "reminderLists": [
                { "id": 1, "name": "Work", "color": 0, "iconName": "", "order": 0, "isDefault": true, "syncId": "rl1", "lastUpdated": 1, "isDeleted": false }
              ],
              "reminders": [
                { "id": 1, "listId": 1, "title": "Valid", "syncId": "r1", "lastUpdated": 1, "isDeleted": false },
                { "id": 2, "listId": 99, "title": "Orphan", "syncId": "r2", "lastUpdated": 1, "isDeleted": false }
              ],
              "stocks": [],
              "stockEntries": [
                { "id": 1, "stockId": 1, "weight": 0.5, "warehouse": "Initial Stock", "date": 1, "note": "", "syncId": "se1", "lastUpdated": 1, "isDeleted": false }
              ]
            }
        """.trimIndent()

        val restored = DataExchangeUtils.deserializeBackup(json)!!
        assertEquals(1, restored.entries!!.size)
        assertEquals(1, restored.payments!!.size)
        assertEquals(1, restored.reminders!!.size)
        assertEquals(0, restored.stockEntries!!.size)
    }

    @Test
    fun sanitizesLegacyMissingFieldsAcrossAllTables() {
        val json = """
            {
              "parties": [
                { "id": 1 }
              ],
              "entries": [
                { "id": 1, "partyId": 1, "date": 100 }
              ],
              "payments": [
                { "id": 1, "partyId": 1, "date": 100, "amount": 500.0 }
              ],
              "expenses": [
                { "id": 1, "date": 100, "amount": 250.0 }
              ],
              "reminderLists": [
                { "id": 1 }
              ],
              "reminders": [
                { "id": 1, "listId": 1 }
              ],
              "stocks": [
                { "id": 1 }
              ],
              "stockEntries": [
                { "id": 1, "stockId": 1, "weight": 2.5 }
              ],
              "folders": [
                { "id": 1 }
              ],
              "notes": [
                { "id": 1, "folderId": 1 },
                { "id": 2, "folderId": 999 }
              ]
            }
        """.trimIndent()

        val restored = DataExchangeUtils.deserializeBackup(json)!!
        assertEquals(1, restored.parties!!.size)
        assertTrue(restored.parties!![0].syncId.isNotBlank())
        assertEquals(PartyType.BUYER, restored.parties!![0].type)
        assertEquals(PaymentType.THEY_PAID, restored.payments!![0].type)
        assertTrue(restored.payments!![0].syncId.isNotBlank())
        assertEquals(ExpenseCategory.OTHERS, restored.expenses!![0].category)
        assertTrue(restored.expenses!![0].syncId.isNotBlank())
        assertEquals(ReminderPriority.NONE, restored.reminders!![0].priority)
        assertEquals(ReminderCategory.GENERAL, restored.reminders!![0].category)
        assertEquals(ReminderRecurrence.NONE, restored.reminders!![0].recurrence)
        assertTrue(restored.reminderLists!![0].syncId.isNotBlank())
        assertTrue(restored.stocks!![0].syncId.isNotBlank())
        assertTrue(restored.stockEntries!![0].syncId.isNotBlank())
        assertTrue(restored.folders!![0].syncId.isNotBlank())
        assertEquals(1, restored.notes!![0].folderId)
        assertEquals(null, restored.notes!![1].folderId)
        assertTrue(restored.notes!![0].syncId.isNotBlank())
    }

    @Test
    fun parsesMetadataChecksumVerifiedAndMismatch() {
        val raw = BackupData(
            parties = listOf(
                com.example.awancoalledger.data.Party(
                    id = 1,
                    name = "Test Buyer",
                    phone = "",
                    address = "",
                    type = PartyType.BUYER,
                    syncId = "p1",
                    lastUpdated = 100L
                )
            ),
            vehicles = listOf(
                Vehicle(
                    id = 1,
                    name = "Truck 1",
                    plateNumber = "ABC-123",
                    currentMileage = 1000.0,
                    syncId = "v1",
                    lastUpdated = 100L
                )
            ),
            settings = mapOf("ownerName" to "Ali")
        )
        val withMeta = DataExchangeUtils.withMetadata(raw, appVersion = "2.4.5", exportedAt = 123456789L)
        val json = DataExchangeUtils.serializeBackup(withMeta)

        val verified = DataExchangeUtils.parseBackupWithPreview(json)!!
        assertEquals(BackupChecksumStatus.VERIFIED, verified.preview.checksumStatus)
        assertEquals("2.4.5", verified.preview.appVersion)
        assertEquals(123456789L, verified.preview.exportedAt)
        assertEquals(1, verified.preview.parties)
        assertEquals(1, verified.preview.vehicles)
        assertEquals(2, verified.preview.totalRecords)
        assertTrue(verified.preview.hasSettings)
        assertFalse(verified.preview.hasImages)

        val tampered = json.replace("Test Buyer", "Modified Buyer")
        val mismatch = DataExchangeUtils.parseBackupWithPreview(tampered)!!
        assertEquals(BackupChecksumStatus.MISMATCH, mismatch.preview.checksumStatus)

        val legacy = DataExchangeUtils.parseBackupWithPreview("""{"parties":[]}""", fallbackTimestamp = 555L)!!
        assertEquals(BackupChecksumStatus.LEGACY_NONE, legacy.preview.checksumStatus)
        assertEquals(555L, legacy.preview.exportedAt)
    }

    @Test
    fun retainsLatestFiveBackupsPerCategory() {
        val entries = (1..7).map { i -> "backup_$i.json" to i.toLong() * 1000L }
        val toDelete = BackupFolderManager.selectOldestToDelete(entries, maxKeep = 5)
        assertEquals(listOf("backup_1.json", "backup_2.json"), toDelete)

        val exactFive = entries.takeLast(5)
        assertTrue(BackupFolderManager.selectOldestToDelete(exactFive, maxKeep = 5).isEmpty())
    }

    @Test
    fun buildsDistinctAccountScopedFolderNamesAndMetadata() {
        assertEquals("local", BackupFolderManager.resolveAccountFolderName(null, null))
        assertEquals("local", BackupFolderManager.resolveAccountFolderName("a@b.com", ""))
        val folderA = BackupFolderManager.resolveAccountFolderName("Hamza.Shaukat@gmail.com", "abc123XYZ")
        val folderB = BackupFolderManager.resolveAccountFolderName("Hamza.Shaukat@gmail.com", "zzz999XYZ")
        assertTrue(folderA.startsWith("hamza-shaukat_"))
        assertTrue(folderA != folderB)

        val raw = BackupData(parties = emptyList())
        val withMeta = DataExchangeUtils.withMetadata(
            data = raw,
            appVersion = "2.4.5",
            exportedAt = 1000L,
            accountUid = "uid_123",
            accountEmail = "user@example.com",
            ownerName = "Ali"
        )
        val json = DataExchangeUtils.serializeBackup(withMeta)
        val peeked = DataExchangeUtils.peekMetadata(json)!!
        assertEquals("uid_123", peeked.accountUid)
        assertEquals("user@example.com", peeked.accountEmail)
        assertEquals("Ali", peeked.ownerName)
        val verified = DataExchangeUtils.parseBackupWithPreview(json)!!
        assertEquals(BackupChecksumStatus.VERIFIED, verified.preview.checksumStatus)
        assertEquals("uid_123", verified.preview.accountUid)
        assertEquals("user@example.com", verified.preview.accountEmail)
        assertEquals("Ali", verified.preview.ownerName)
    }
}
