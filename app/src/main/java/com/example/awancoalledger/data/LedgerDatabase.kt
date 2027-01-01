package com.example.awancoalledger.data

import android.content.Context
import androidx.room.*

@Database(entities = [Party::class, LedgerEntry::class, Payment::class, Expense::class, Reminder::class, ReminderList::class, Stock::class, StockEntry::class, Note::class, Folder::class, FuelEntry::class, MaintenanceEntry::class, Vehicle::class, AppNotification::class], version = 29, exportSchema = false)
@TypeConverters(Converters::class)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        @Volatile
        private var INSTANCE: LedgerDatabase? = null

        val MIGRATION_15_16 = object : androidx.room.migration.Migration(15, 16) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE notes ADD COLUMN fontSize REAL")
            }
        }

        val MIGRATION_16_17 = object : androidx.room.migration.Migration(16, 17) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE notes ADD COLUMN bgImageId INTEGER")
            }
        }

        val MIGRATION_17_18 = object : androidx.room.migration.Migration(17, 18) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                val tables = listOf("parties", "ledger_entries", "payments", "expenses", "reminder_lists", "reminders", "stocks", "stock_entries", "notes", "folders", "vehicles", "fuel_entries", "maintenance_entries")
                tables.forEach { table ->
                    database.execSQL("ALTER TABLE $table ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        val MIGRATION_18_19 = object : androidx.room.migration.Migration(18, 19) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_notifications` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `type` TEXT NOT NULL,
                        `isRead` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_19_20 = object : androidx.room.migration.Migration(19, 20) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE app_notifications ADD COLUMN details TEXT")
            }
        }

        val MIGRATION_20_21 = object : androidx.room.migration.Migration(20, 21) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE fuel_entries ADD COLUMN tripFrom TEXT")
                database.execSQL("ALTER TABLE fuel_entries ADD COLUMN tripTo TEXT")
                database.execSQL("ALTER TABLE fuel_entries ADD COLUMN tripKm REAL")
            }
        }

        val MIGRATION_21_22 = object : androidx.room.migration.Migration(21, 22) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE vehicles ADD COLUMN oilChangeIntervalKm REAL")
                database.execSQL("ALTER TABLE fuel_entries ADD COLUMN isFullTank INTEGER")
            }
        }

        val MIGRATION_22_23 = object : androidx.room.migration.Migration(22, 23) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE vehicles ADD COLUMN tokenTaxExpiry INTEGER")
                database.execSQL("ALTER TABLE vehicles ADD COLUMN fitnessExpiry INTEGER")
                database.execSQL("ALTER TABLE vehicles ADD COLUMN routePermitExpiry INTEGER")
                database.execSQL("ALTER TABLE vehicles ADD COLUMN insuranceExpiry INTEGER")
                database.execSQL("ALTER TABLE fuel_entries ADD COLUMN note TEXT")
                database.execSQL("ALTER TABLE maintenance_entries ADD COLUMN note TEXT")
            }
        }

        val MIGRATION_23_24 = object : androidx.room.migration.Migration(23, 24) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE fuel_entries ADD COLUMN tripVia TEXT")
            }
        }

        val MIGRATION_24_25 = object : androidx.room.migration.Migration(24, 25) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE fuel_entries ADD COLUMN isRoundTrip INTEGER")
            }
        }

        val MIGRATION_25_26 = object : androidx.room.migration.Migration(25, 26) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fuel_entries ADD COLUMN tripSource TEXT")
                db.execSQL("ALTER TABLE fuel_entries ADD COLUMN tripRoadLabel TEXT")
                db.execSQL("ALTER TABLE fuel_entries ADD COLUMN tripMotorway INTEGER")
                db.execSQL("ALTER TABLE fuel_entries ADD COLUMN tripAvoidMotorways INTEGER")
                db.execSQL("ALTER TABLE fuel_entries ADD COLUMN tripOdometerEstimated INTEGER")
            }
        }

        val MIGRATION_26_27 = object : androidx.room.migration.Migration(26, 27) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fuel_entries ADD COLUMN tripCosts TEXT")
            }
        }

        val MIGRATION_27_28 = object : androidx.room.migration.Migration(27, 28) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fuel_entries ADD COLUMN tripOdometerLinked INTEGER")
            }
        }

        val MIGRATION_28_29 = object : androidx.room.migration.Migration(28, 29) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fuel_entries ADD COLUMN tripOutboundKm REAL")
            }
        }

        fun getDatabase(context: Context): LedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    LedgerDatabase::class.java,
                    "ledger_database"
                )
                .addMigrations(MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28, MIGRATION_28_29)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
