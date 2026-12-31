package com.personal.gamelauncher.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        GameEntity::class,
        GameConfigEntity::class,
        RunSessionLogEntity::class,
        ControlProfileEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun gameConfigDao(): GameConfigDao
    abstract fun sessionLogDao(): SessionLogDao
    abstract fun controlProfileDao(): ControlProfileDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "game_launcher.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
