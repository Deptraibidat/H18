package com.personal.gamelauncher

import android.app.Application
import com.personal.gamelauncher.data.AppDatabase
import com.personal.gamelauncher.data.GameRepository

class GameLauncherApp : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var repository: GameRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        repository = GameRepository(this, database)
    }
}
