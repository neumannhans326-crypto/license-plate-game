package com.kennzeichen.app

import android.app.Application
import com.kennzeichen.app.data.database.AppDatabase

class KennzeichenApplication : Application() {

    private var database: AppDatabase? = null
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getDatabase(this)
    }

    fun getDatabase(): AppDatabase = database!!
}