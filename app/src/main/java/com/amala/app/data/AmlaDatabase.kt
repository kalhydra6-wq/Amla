package com.amala.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [SoundEvent::class, GearItem::class], version = 2, exportSchema = false)
abstract class AmlaDatabase : RoomDatabase() {
    abstract fun soundEventDao(): SoundEventDao
    abstract fun gearDao(): GearDao

    companion object {
        @Volatile
        private var instance: AmlaDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS gear_items (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "typeKey TEXT NOT NULL, " +
                        "deviceId TEXT, " +
                        "deviceTypeName TEXT, " +
                        "photoPath TEXT, " +
                        "purchaseDateMillis INTEGER, " +
                        "notes TEXT NOT NULL, " +
                        "linkedPreset TEXT NOT NULL, " +
                        "createdAt INTEGER NOT NULL)",
                )
            }
        }

        fun get(context: Context): AmlaDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AmlaDatabase::class.java,
                "amla.db",
            )
                .addMigrations(MIGRATION_1_2)
                .build().also { instance = it }
        }
    }
}
