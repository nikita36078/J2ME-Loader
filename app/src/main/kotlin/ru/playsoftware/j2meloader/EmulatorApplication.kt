package ru.playsoftware.j2meloader

import android.app.Application
import ru.playsoftware.j2meloader.data.db.AppDatabase
import ru.playsoftware.j2meloader.data.installer.MidletInstaller
import ru.playsoftware.j2meloader.data.storage.PreferencesRepository
import ru.playsoftware.j2meloader.data.storage.WorkDirManager

class EmulatorApplication : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var preferences: PreferencesRepository
        private set
    lateinit var installer: MidletInstaller
        private set

    override fun onCreate() {
        super.onCreate()
        WorkDirManager.getWorkDir(this)
        database = AppDatabase.getInstance(this)
        preferences = PreferencesRepository(this)
        installer = MidletInstaller(this, database.appDao())
    }
}
