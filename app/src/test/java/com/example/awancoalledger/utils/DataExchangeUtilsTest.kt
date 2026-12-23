package com.example.awancoalledger.utils

import com.example.awancoalledger.data.FuelEntry
import com.example.awancoalledger.data.FuelTrip
import com.example.awancoalledger.data.MaintenanceEntry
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
    fun roundTripsNewV24FieldsCleanly() {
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
                    trip = FuelTrip("Islamabad", "Lahore", 375.0, "M-2 Motorway"),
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
        assertEquals(FuelTrip("Islamabad", "Lahore", 375.0, "M-2 Motorway"), f.trip)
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
}
