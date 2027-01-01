package com.example.awancoalledger.utils

import com.example.awancoalledger.data.FuelEntry
import com.example.awancoalledger.data.FuelTrip
import com.example.awancoalledger.data.TripCosts
import org.junit.Assert.*
import org.junit.Test

class VehicleReportTest {
    @Test fun roundsDecimalTiesAfterSummingAndSubtracting() {
        val cost = TripCosts(1.15, false, tolls = 0.005, revenue = 1.165)
        assertEquals(1.16, cost.total, 0.0)
        assertEquals(0.01, cost.profit!!, 0.0)
        assertEquals(-0.01, cost.copy(revenue = 1.155).profit!!, 0.0)
        assertNull(cost.copy(revenue = 0.0).margin)
        assertNull(TripCosts.decode(cost.copy(driver = -1.0).encode()))
    }

    @Test fun csvKeepsReceiptSeparateFromTransportAndPadsMissingColumns() {
        val costs = TripCosts(100.0, false, tolls = 25.0, revenue = 200.0)
        val entry = FuelEntry(mileage = 50.0, liters = 2.0, amount = 100.0,
            trip = FuelTrip("A", "B", 20.0, tripCosts = costs))
        val entries = List(1000) { entry } + entry.copy(trip = null)
        val rows = VehicleExportUtils.buildRows(emptyMap(), entries, emptyList()) { it }
        val csv = VehicleExportUtils.buildVehicleCsv("Truck", "Year", rows)
        val lines = csv.lineSequence().drop(1).filter(String::isNotBlank).map { it.split(',') }.toList()
        assertEquals(1003, lines.size)
        assertTrue(lines.all { it.size == 27 })
        assertEquals("125.00", lines[1][21])
        assertEquals("75.00", lines[1][25])
        assertTrue(lines[1001].drop(15).all(String::isEmpty))
        assertEquals("100100.00", lines.last()[7])
    }
}
