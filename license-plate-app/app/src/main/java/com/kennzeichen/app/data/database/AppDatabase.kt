package com.kennzeichen.app.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [KennzeichenEntity::class, PlayerEntity::class, ScannedKennzeichenEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun kennzeichenDao(): KennzeichenDao
    abstract fun playerDao(): PlayerDao
    abstract fun scannedKennzeichenDao(): ScannedKennzeichenDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "kennzeichen-db"
                ).fallbackToDestructiveMigration()
                    // v2: re-seed the kennzeichen catalog from the bundled CSV so that
                    // installs upgraded from an older version pick up newly added codes.
                    .addCallback(object : androidx.room.RoomDatabase.Callback() {
                        override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                            // fresh install: nothing to do, MainActivity seeds from CSV
                        }
                        override fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                            // no-op; re-seeding is handled in MainActivity
                        }
                    })
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}