package ru.playsoftware.j2meloader.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.preference.PreferenceManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.playsoftware.j2meloader.J2meLoaderApp
import ru.playsoftware.j2meloader.data.db.AppFolderEntity
import ru.playsoftware.j2meloader.data.db.AppItemEntity
import ru.playsoftware.j2meloader.data.model.JarInspectionReport
import ru.playsoftware.j2meloader.data.model.MidletDescriptor
import ru.playsoftware.j2meloader.data.model.ProfileModel
import ru.playsoftware.j2meloader.data.storage.AppPreferences
import ru.playsoftware.j2meloader.data.storage.EmulatorStorage
import ru.playsoftware.j2meloader.data.storage.MidletConverter
import ru.playsoftware.j2meloader.util.Constants
import java.io.File
import ru.playsoftware.j2meloader.data.storage.InstallResult
import ru.playsoftware.j2meloader.data.storage.SortField

data class LibraryUiState(
    val apps: List<AppItemEntity> = emptyList(),
    val allApps: List<AppItemEntity> = emptyList(),
    val folders: List<AppFolderEntity> = emptyList(),
    val currentFolderId: Int = 0,
    val searchQuery: String = "",
    val selectedAppIds: Set<Int> = emptySet(),
    val isInstalling: Boolean = false
)

/** Request to start the emulator core (MicroActivity) for an installed MIDlet */
data class LaunchRequest(val name: String, val appPath: String)

data class BackupUiState(
    val isWorking: Boolean = false,
    val progress: Int = 0,
    val statusMessage: String? = null,
    val isError: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as J2meLoaderApp
    val storage = app.storage
    private val appDao = app.database.appItemDao()
    private val folderDao = app.database.appFolderDao()
    private val prefsRepo = app.preferences
    private val installer = app.installer
    private val backupManager = app.backupManager

    val preferences: StateFlow<AppPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    private val _currentFolderId = MutableStateFlow(0)
    private val _searchQuery = MutableStateFlow("")
    private val _selectedAppIds = MutableStateFlow<Set<Int>>(emptySet())
    private val _isInstalling = MutableStateFlow(false)

    private val _profiles = MutableStateFlow<List<String>>(emptyList())
    val profiles: StateFlow<List<String>> = _profiles.asStateFlow()

    private val _backupState = MutableStateFlow(BackupUiState())
    val backupState: StateFlow<BackupUiState> = _backupState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private val _launchRequests = MutableSharedFlow<LaunchRequest>(extraBufferCapacity = 1)
    val launchRequests = _launchRequests.asSharedFlow()
    private val _isLaunching = MutableStateFlow(false)

    private val _installSummary = MutableStateFlow<List<InstallResult>?>(null)
    val installSummary: StateFlow<List<InstallResult>?> = _installSummary.asStateFlow()

    val libraryState: StateFlow<LibraryUiState> = combine(
        appDao.observeAll(),
        folderDao.observeAll(),
        _currentFolderId,
        _searchQuery,
        combine(_selectedAppIds, _isInstalling, preferences) { sel, inst, pref -> Triple(sel, inst, pref) }
    ) { allApps, allFolders, folderId, query, (selectedIds, isInstalling, pref) ->
        val validFolderId = if (folderId == 0 || allFolders.any { it.id == folderId }) folderId else 0
        val trimmed = query.trim().lowercase()
        val filtered = allApps.filter { item ->
            val inScope = if (trimmed.isNotEmpty()) true else item.folderId == validFolderId
            val matchesQuery = trimmed.isEmpty() ||
                item.title.lowercase().contains(trimmed) ||
                item.author.lowercase().contains(trimmed)
            inScope && matchesQuery
        }
        val sorted = when (pref.sortField) {
            SortField.TITLE -> if (pref.sortAscending) filtered.sortedBy { it.title.lowercase() } else filtered.sortedByDescending { it.title.lowercase() }
            SortField.AUTHOR -> if (pref.sortAscending) filtered.sortedBy { it.author.lowercase() } else filtered.sortedByDescending { it.author.lowercase() }
            SortField.RECENT -> if (pref.sortAscending) filtered.sortedBy { it.id } else filtered.sortedByDescending { it.id }
        }
        LibraryUiState(
            apps = sorted,
            allApps = allApps,
            folders = allFolders,
            currentFolderId = validFolderId,
            searchQuery = query,
            selectedAppIds = selectedIds.filter { id -> allApps.any { it.id == id } }.toSet(),
            isInstalling = isInstalling
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    init {
        refreshProfiles()
    }

    fun refreshProfiles() {
        viewModelScope.launch(Dispatchers.IO) {
            _profiles.value = storage.listProfiles()
        }
    }

    fun openFolder(folderId: Int) {
        _currentFolderId.value = folderId
        _selectedAppIds.value = emptySet()
        _searchQuery.value = ""
    }

    fun updateSearch(query: String) {
        _searchQuery.value = query
    }

    fun toggleSelection(appId: Int) {
        val current = _selectedAppIds.value
        _selectedAppIds.value = if (current.contains(appId)) current - appId else current + appId
    }

    fun selectAllVisible() {
        _selectedAppIds.value = libraryState.value.apps.map { it.id }.toSet()
    }

    fun clearSelection() {
        _selectedAppIds.value = emptySet()
    }

    fun installUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isInstalling.value = true
            val defaultProfile = preferences.value.defaultProfile
            val targetFolder = _currentFolderId.value
            val results = uris.map { uri ->
                installer.installFromUri(uri, defaultProfile, targetFolder)
            }
            _isInstalling.value = false
            _installSummary.value = results
            val ok = results.count { it is InstallResult.Success }
            val fail = results.size - ok
            if (fail == 0) {
                _messages.tryEmit(if (ok == 1) "Installed 1 MIDlet" else "Installed $ok MIDlets")
            } else {
                _messages.tryEmit("Installed $ok, failed $fail")
            }
        }
    }

    fun dismissInstallSummary() {
        _installSummary.value = null
    }

    fun createFolder(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _messages.tryEmit("Folder name cannot be empty")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val exists = folderDao.getAll().any { it.name.equals(trimmed, ignoreCase = true) }
            if (exists) {
                _messages.tryEmit("Folder \"$trimmed\" already exists")
                return@launch
            }
            folderDao.insert(AppFolderEntity(name = trimmed))
            _messages.tryEmit("Folder created")
        }
    }

    fun renameFolder(folderId: Int, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val exists = folderDao.getAll().any { it.id != folderId && it.name.equals(trimmed, ignoreCase = true) }
            if (exists) {
                _messages.tryEmit("Folder name already exists")
                return@launch
            }
            folderDao.rename(folderId, trimmed)
        }
    }

    fun deleteFolder(folder: AppFolderEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            appDao.detachFromFolder(folder.id)
            folderDao.delete(folder)
            if (_currentFolderId.value == folder.id) {
                _currentFolderId.value = 0
            }
            _messages.tryEmit("Folder removed; apps moved to Root")
        }
    }

    fun renameApp(appId: Int, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            appDao.rename(appId, trimmed)
        }
    }

    fun moveApps(appIds: Collection<Int>, targetFolderId: Int) {
        if (appIds.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            appDao.moveToFolder(appIds.toList(), targetFolderId)
            _selectedAppIds.value = emptySet()
            _messages.tryEmit("Moved ${appIds.size} item(s)")
        }
    }

    fun deleteApps(items: List<AppItemEntity>) {
        if (items.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            appDao.delete(items)
            items.forEach { storage.deleteAppFiles(it.path) }
            _selectedAppIds.value = emptySet()
            _messages.tryEmit("Deleted ${items.size} item(s)")
        }
    }

    suspend fun getAppById(id: Int): AppItemEntity? = withContext(Dispatchers.IO) {
        appDao.getById(id)
    }

    fun loadAppConfig(appFolder: String): ProfileModel = storage.loadAppConfig(appFolder)

    fun saveAppConfig(appFolder: String, model: ProfileModel) {
        viewModelScope.launch(Dispatchers.IO) {
            storage.saveAppConfig(appFolder, model)
            _messages.tryEmit("Configuration saved")
        }
    }

    /**
     * Prepares an installed MIDlet for the emulator core and asks the UI to start it:
     * saves [pendingConfig] if given, converts the JAR when the app was installed before
     * the core was available, and mirrors the emulator settings the core reads.
     */
    fun launchApp(app: AppItemEntity, pendingConfig: ProfileModel? = null) {
        if (_isLaunching.value) return
        _isLaunching.value = true
        viewModelScope.launch {
            val appDir = storage.getAppDir(app.path)
            val error = withContext(Dispatchers.IO) {
                try {
                    if (pendingConfig != null) {
                        storage.saveAppConfig(app.path, pendingConfig)
                    }
                    if (!MidletConverter.isConverted(appDir)) {
                        MidletConverter.convert(appDir)
                    }
                    val config = File(storage.getAppConfigDir(app.path), EmulatorStorage.CONFIG_FILE)
                    if (!config.exists()) {
                        storage.saveAppConfig(app.path, storage.createDefaultProfileModel())
                    }
                    syncEmulatorPreferences(preferences.value)
                    null
                } catch (e: Exception) {
                    e.message ?: e.toString()
                }
            }
            _isLaunching.value = false
            if (error == null) {
                _launchRequests.tryEmit(LaunchRequest(app.title, appDir.absolutePath))
            } else {
                _messages.tryEmit(error)
            }
        }
    }

    /** The core (MicroActivity) reads these switches from the default SharedPreferences */
    private fun syncEmulatorPreferences(prefs: AppPreferences) {
        PreferenceManager.getDefaultSharedPreferences(getApplication<Application>()).edit()
            .putBoolean(Constants.PREF_KEEP_SCREEN, prefs.keepScreenOn)
            .putBoolean(Constants.PREF_VIBRATION, prefs.vibration)
            .putBoolean(Constants.PREF_STATUSBAR, prefs.showStatusBar)
            .putBoolean(Constants.PREF_ADD_CUTOUT_AREA, prefs.addCutoutArea)
            .putBoolean(Constants.PREF_KEYPHONE, prefs.keyphoneMode)
            .putBoolean(Constants.PREF_TOOLBAR, prefs.showToolbarInRunner)
            .putBoolean(Constants.PREF_SCREENSHOT_SWITCH, prefs.screenshotShortcut)
            .putBoolean(Constants.PREF_BLACK_BACKGROUND, prefs.blackBackground)
            .commit()
    }

    fun loadProfileConfig(profileName: String): ProfileModel = storage.loadProfileConfig(profileName)

    fun saveProfileConfig(profileName: String, model: ProfileModel) {
        viewModelScope.launch(Dispatchers.IO) {
            storage.saveProfileConfig(profileName, model)
            _profiles.value = storage.listProfiles()
            _messages.tryEmit("Profile \"$profileName\" saved")
        }
    }

    fun renameProfile(oldName: String, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val safe = storage.sanitizeName(newName)
            if (storage.renameProfile(oldName, safe)) {
                if (preferences.value.defaultProfile == oldName) {
                    prefsRepo.setDefaultProfile(safe)
                }
                _profiles.value = storage.listProfiles()
                _messages.tryEmit("Profile renamed")
            } else {
                _messages.tryEmit("Could not rename profile")
            }
        }
    }

    fun deleteProfile(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (storage.deleteProfile(name)) {
                if (preferences.value.defaultProfile == name) {
                    prefsRepo.setDefaultProfile("")
                }
                _profiles.value = storage.listProfiles()
                _messages.tryEmit("Profile deleted")
            }
        }
    }

    fun setDefaultProfile(name: String) {
        viewModelScope.launch {
            prefsRepo.setDefaultProfile(name)
            _messages.tryEmit(if (name.isBlank()) "Default profile cleared" else "\"$name\" set as default")
        }
    }

    fun loadDescriptor(appFolder: String): MidletDescriptor? = installer.loadDescriptor(appFolder)

    fun loadInspectionReport(appFolder: String): JarInspectionReport? = installer.loadInspectionReport(appFolder)

    fun toggleViewMode() {
        viewModelScope.launch {
            prefsRepo.setGridView(!preferences.value.gridView)
        }
    }

    fun setSort(field: SortField) {
        viewModelScope.launch {
            val current = preferences.value
            val asc = if (current.sortField == field) !current.sortAscending else true
            prefsRepo.setSort(field, asc)
        }
    }

    fun setShellColor(color: ru.playsoftware.j2meloader.data.storage.ShellColor) {
        viewModelScope.launch { prefsRepo.setShellColor(color) }
    }

    fun setCrtMode(mode: ru.playsoftware.j2meloader.data.storage.CrtMode) {
        viewModelScope.launch { prefsRepo.setCrtMode(mode) }
    }

    fun setUiLanguage(language: ru.playsoftware.j2meloader.data.storage.UiLanguage) {
        viewModelScope.launch { prefsRepo.setUiLanguage(language) }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setBooleanPref(key: String, value: Boolean) {
        viewModelScope.launch { prefsRepo.setBoolean(key, value) }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            _backupState.value = BackupUiState(isWorking = true, progress = 0, statusMessage = "Exporting library & settings…")
            try {
                backupManager.exportToZip(uri) { pct ->
                    _backupState.value = _backupState.value.copy(progress = pct)
                }
                _backupState.value = BackupUiState(isWorking = false, progress = 100, statusMessage = "Backup exported successfully.")
                _messages.tryEmit("Backup exported")
            } catch (e: Exception) {
                _backupState.value = BackupUiState(isWorking = false, progress = 0, statusMessage = e.message ?: "Export failed.", isError = true)
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            _backupState.value = BackupUiState(isWorking = true, progress = 0, statusMessage = "Restoring backup archive…")
            try {
                backupManager.importFromZip(uri) { pct ->
                    _backupState.value = _backupState.value.copy(progress = pct)
                }
                refreshProfiles()
                _backupState.value = BackupUiState(isWorking = false, progress = 100, statusMessage = "Backup restored successfully.")
                _messages.tryEmit("Backup restored")
            } catch (e: Exception) {
                _backupState.value = BackupUiState(isWorking = false, progress = 0, statusMessage = e.message ?: "Restore failed.", isError = true)
            }
        }
    }

    fun clearBackupStatus() {
        _backupState.value = BackupUiState()
    }
}
