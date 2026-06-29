package com.faroapp.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Room database for Faro APK.
 *
 * Singleton database holding person_records table.
 * Retention: 72 hours (ephemeral data for critical rescue window).
 * Migration strategy: fallbackToDestructiveMigration (data is ephemeral, recreation is safe).
 *
 * Access: FaroDatabase.getInstance(context).personDao()
 */
@Database(
    entities = [PersonRecord::class],
    version = 1,
    exportSchema = false  // ephemeral data, no schema versioning needed
)
abstract class FaroDatabase : RoomDatabase() {
    abstract fun personDao(): PersonDao

    companion object {
        @Volatile
        private var instance: FaroDatabase? = null

        fun getInstance(context: Context): FaroDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FaroDatabase::class.java,
                    "faro_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
