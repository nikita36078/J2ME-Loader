package ru.playsoftware.j2meloader

import android.app.Application
import ru.playsoftware.j2meloader.data.db.AppDatabase
import ru.playsoftware.j2meloader.data.storage.BackupManager
import ru.playsoftware.j2meloader.data.storage.EmulatorStorage
import ru.playsoftware.j2meloader.data.storage.JarInstaller
import ru.playsoftware.j2meloader.data.storage.PreferencesRepository

class J2meLoaderApp : Application() {
    lateinit var storage: EmulatorStorage
        private set
    lateinit var database: AppDatabase
        private set
    lateinit var preferences: PreferencesRepository
        private set
    lateinit var installer: JarInstaller
        private set
    lateinit var backupManager: BackupManager
        private set

    override fun onCreate() {
        super.onCreate()
        storage = EmulatorStorage(this)
        database = AppDatabase.getInstance(this)
        preferences = PreferencesRepository(this)
        installer = JarInstaller(this, storage, database.appItemDao())
        backupManager = BackupManager(this, storage, database)
    }
}
