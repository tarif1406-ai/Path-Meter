package com.tarif.pathmeter.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [TripEntity::class, RoutePointEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class PathMeterDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao

    companion object {
        private const val DATABASE_NAME = "path_meter.db"

        @Volatile
        private var instance: PathMeterDatabase? = null

        fun getInstance(context: Context): PathMeterDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PathMeterDatabase::class.java,
                    DATABASE_NAME,
                ).build().also { instance = it }
            }
        }
    }
}
