package com.example.awancoalledger.data

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class LedgerMigrationTest {
    @Test fun v250FuelRecordsSurviveRoomUpgrade() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "migration-test-${java.util.UUID.randomUUID()}.db"
        try {
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
                // Table and index definitions checked against the signed v2.5.0 APK.
                instrumentation.context.assets.open("ledger-v25.sql").bufferedReader().useLines { lines ->
                    lines.forEach { db.execSQL(it) }
                }
                db.execSQL("""
                    INSERT INTO fuel_entries
                    (vehicleId, mileage, liters, amount, date, syncId, lastUpdated, isDeleted, tripFrom, tripTo, tripKm)
                    VALUES (1, 1234, 25, 6250, 100, 'old-trip', 101, 0, 'A', 'B', 90),
                           (2, 5000, 10, 2500, 200, 'deleted', 201, 1, NULL, NULL, NULL)
                """.trimIndent())
                db.version = 25
            }
            val room = Room.databaseBuilder(context, LedgerDatabase::class.java, name)
                .addMigrations(LedgerDatabase.MIGRATION_25_26, LedgerDatabase.MIGRATION_26_27,
                    LedgerDatabase.MIGRATION_27_28, LedgerDatabase.MIGRATION_28_29).build()
            try {
                val db = room.openHelper.writableDatabase
                assertEquals(29, db.version)
                db.query("SELECT * FROM fuel_entries ORDER BY id").use { cursor ->
                    assertEquals(2, cursor.count)
                    assertTrue(cursor.moveToFirst())
                    assertTrue(cursor.isNull(cursor.getColumnIndexOrThrow("tripOutboundKm")))
                    assertEquals("old-trip", cursor.getString(cursor.getColumnIndexOrThrow("syncId")))
                    assertEquals(6250.0, cursor.getDouble(cursor.getColumnIndexOrThrow("amount")), 0.0)
                    assertEquals("A", cursor.getString(cursor.getColumnIndexOrThrow("tripFrom")))
                    assertTrue(cursor.isNull(cursor.getColumnIndexOrThrow("tripCosts")))
                    assertTrue(cursor.moveToNext())
                    assertEquals(1, cursor.getInt(cursor.getColumnIndexOrThrow("isDeleted")))
                    assertTrue(cursor.isNull(cursor.getColumnIndexOrThrow("tripOdometerLinked")))
                }
            } finally {
                room.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
