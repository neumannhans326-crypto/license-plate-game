package com.kennzeichen.app.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [KennzeichenEntity::class, PlayerEntity::class, ScannedKennzeichenEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun kennzeichenDao(): KennzeichenDao
    abstract fun playerDao(): PlayerDao
    abstract fun scannedKennzeichenDao(): ScannedKennzeichenDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * v1.0.0/v1.0.1 used schema version 1, v1.0.2 raised it to 2 without changing
         * any table. This no-op migration keeps players, scores and scanned plates;
         * without it Room would drop all tables. The catalog is re-seeded in MainActivity.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "kennzeichen-db"
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}