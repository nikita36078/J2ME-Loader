package ru.playsoftware.j2meloader.ui

import android.app.Application
import android.net.Uri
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
import ru.playsoftware.j2meloader.EmulatorApplication
import ru.playsoftware.j2meloader.data.installer.InstallPreparation
import ru.playsoftware.j2meloader.data.installer.InstallVersionStatus
import ru.playsoftware.j2meloader.data.model.AppItem
import ru.playsoftware.j2meloader.data.model.ProfileSummary
import ru.playsoftware.j2meloader.data.storage.AppSortField
import ru.playsoftware.j2meloader.data.storage.AppThemeMode
import ru.playsoftware.j2meloader.data.storage.BackupManager
import ru.playsoftware.j2meloader.data.storage.GlobalSettings
import ru.playsoftware.j2meloader.data.storage.ProfilesRepository
import ru.playsoftware.j2meloader.data.storage.WorkDirManager
import ru.playsoftware.j2meloader.util.AppHelpers
import java.io.File

sealed interface InstallerUiState {
    data object Idle : InstallerUiState
    data class Preparing(val label: String) : InstallerUiState
    data class ConfirmInstall(val preparation: InstallPreparation) : InstallerUiState
    data class Installing(val title: String) : InstallerUiState
    data class Installed(val app: AppItem, val wasUpdated: Boolean) : InstallerUiState
    data class BatchRunning(val current: Int, val total: Int, val currentName: String) : InstallerUiState
    data class BatchFinished(val total: Int, val succeeded: Int, val failures: List<String>) : InstallerUiState
    data class Error(val message: String) : InstallerUiState
}

sealed interface BackupUiState {
    data object Idle : BackupUiState
    data class Running(val isExport: Boolean, val progress: Int) : BackupUiState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as EmulatorApplication
    private val dao = app.database.appDao()
    private val prefs = app.preferences
    private val installer = app.installer

    val appsRootDir: File get() = WorkDirManager.getAppsDir(app)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val globalSettings: StateFlow<GlobalSettings> = prefs.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        GlobalSettings()
    )

    val filteredApps: StateFlow<List<AppItem>> = combine(
        dao.observeAll(),
        _searchQuery,
        globalSettings
    ) { items, query, settings ->
        val filtered = if (query.isBlank()) {
            items
        } else {
            val q = query.trim().lowercase()
            items.filter {
                it.title.lowercase().contains(q) ||
                    it.author.lowercase().contains(q) ||
                    it.version.lowercase().contains(q)
            }
        }
        val comparator = when (settings.sortField) {
            AppSortField.NAME -> compareBy<AppItem> { it.title.lowercase() }
            AppSortField.AUTHOR -> compareBy<AppItem> { it.author.lowercase() }.thenBy { it.title.lowercase() }
            AppSortField.VERSION -> compareBy<AppItem> { it.version.lowercase() }.thenBy { it.title.lowercase() }
        }
        val sorted = filtered.sortedWith(comparator)
        if (settings.sortDescending) sorted.reversed() else sorted
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _profiles = MutableStateFlow<List<ProfileSummary>>(emptyList())
    val profiles: StateFlow<List<ProfileSummary>> = _profiles.asStateFlow()

    private val _installerState = MutableStateFlow<InstallerUiState>(InstallerUiState.Idle)
    val installerState: StateFlow<InstallerUiState> = _installerState.asStateFlow()

    private val _backupState = MutableStateFlow<BackupUiState>(BackupUiState.Idle)
    val backupState: StateFlow<BackupUiState> = _backupState.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents = _toastEvents.asSharedFlow()

    init {
        refreshProfiles()
        viewModelScope.launch {
            globalSettings.collect {
                refreshProfiles(it.defaultProfile)
            }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleViewMode() = viewModelScope.launch { prefs.toggleAppsViewMode() }

    fun selectSort(field: AppSortField) = viewModelScope.launch { prefs.setSort(field) }

    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch { prefs.setThemeMode(mode) }
    fun setBlackBackground(v: Boolean) = viewModelScope.launch { prefs.setBlackBackground(v) }
    fun setKeepScreenOn(v: Boolean) = viewModelScope.launch { prefs.setKeepScreenOn(v) }
    fun setShowActionBar(v: Boolean) = viewModelScope.launch { prefs.setShowActionBar(v) }
    fun setShowStatusBar(v: Boolean) = viewModelScope.launch { prefs.setShowStatusBar(v) }
    fun setAddCutoutArea(v: Boolean) = viewModelScope.launch { prefs.setAddCutoutArea(v) }
    fun setVibrationEnabled(v: Boolean) = viewModelScope.launch { prefs.setVibrationEnabled(v) }
    fun setRawScreenshotMode(v: Boolean) = viewModelScope.launch { prefs.setRawScreenshotMode(v) }

    fun refreshProfiles(defaultProfile: String? = globalSettings.value.defaultProfile) {
        viewModelScope.launch(Dispatchers.IO) {
            _profiles.value = ProfilesRepository.listProfiles(app, defaultProfile)
        }
    }

    fun setDefaultProfile(name: String) {
        viewModelScope.launch {
            prefs.setDefaultProfile(name)
            refreshProfiles(name)
        }
    }

    fun createProfile(name: String, onCreated: (String) -> Unit) {
        val clean = name.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val dir = WorkDirManager.getProfileDir(app, clean)
            val model = ProfilesRepository.loadOrDefault(app, dir, null)
            ProfilesRepository.saveConfig(model)
            refreshProfiles()
            withContext(Dispatchers.Main) {
                onCreated(clean)
            }
        }
    }

    fun renameProfile(oldName: String, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (ProfilesRepository.renameProfile(app, oldName, newName)) {
                if (globalSettings.value.defaultProfile == oldName) {
                    prefs.setDefaultProfile(newName.trim())
                }
                refreshProfiles()
            } else {
                _toastEvents.tryEmit("Unable to rename profile")
            }
        }
    }

    fun deleteProfile(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            ProfilesRepository.deleteProfile(app, name)
            if (globalSettings.value.defaultProfile == name) {
                prefs.setDefaultProfile(null)
            }
            refreshProfiles()
        }
    }

    fun installUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (uris.size == 1) {
            prepareSingleInstall(uris.first())
        } else {
            runBatchInstall(uris)
        }
    }

    fun prepareSingleInstall(uri: Uri) {
        viewModelScope.launch {
            _installerState.value = InstallerUiState.Preparing(uri.lastPathSegment ?: "Package")
            runCatching {
                installer.prepareFromUri(uri)
            }.onSuccess { prep ->
                _installerState.value = InstallerUiState.ConfirmInstall(prep)
            }.onFailure { err ->
                _installerState.value = InstallerUiState.Error(err.message ?: "Failed to read package")
            }
        }
    }

    fun prepareReinstall(appItem: AppItem) {
        viewModelScope.launch {
            _installerState.value = InstallerUiState.Preparing(appItem.title)
            runCatching {
                installer.prepareReinstall(appItem.id)
            }.onSuccess { prep ->
                _installerState.value = InstallerUiState.ConfirmInstall(prep)
            }.onFailure { err ->
                _installerState.value = InstallerUiState.Error(err.message ?: "Reinstall failed")
            }
        }
    }

    fun attachJarForPendingJad(jarUri: Uri) {
        val current = _installerState.value as? InstallerUiState.ConfirmInstall ?: return
        viewModelScope.launch {
            _installerState.value = InstallerUiState.Preparing(current.preparation.descriptor.name)
            runCatching {
                installer.attachJarToPreparation(current.preparation, jarUri)
            }.onSuccess { prep ->
                _installerState.value = InstallerUiState.ConfirmInstall(prep)
            }.onFailure { err ->
                _installerState.value = InstallerUiState.Error(err.message ?: "Failed to verify JAR")
            }
        }
    }

    fun confirmInstall() {
        val current = _installerState.value as? InstallerUiState.ConfirmInstall ?: return
        val prep = current.preparation
        if (prep.status == InstallVersionStatus.NEED_JAR || prep.status == InstallVersionStatus.UNMATCHED) {
            return
        }
        viewModelScope.launch {
            _installerState.value = InstallerUiState.Installing(prep.descriptor.name)
            runCatching {
                installer.commitInstall(prep)
            }.onSuccess { saved ->
                val wasUpdated = prep.existingApp != null
                _installerState.value = InstallerUiState.Installed(saved, wasUpdated)
            }.onFailure { err ->
                _installerState.value = InstallerUiState.Error(err.message ?: "Installation failed")
            }
        }
    }

    fun dismissInstaller() {
        val current = _installerState.value
        if (current is InstallerUiState.ConfirmInstall) {
            current.preparation.tempFilesToClean.forEach { it.delete() }
        }
        _installerState.value = InstallerUiState.Idle
    }

    private fun runBatchInstall(uris: List<Uri>) {
        viewModelScope.launch {
            var okCount = 0
            val failures = mutableListOf<String>()
            uris.forEachIndexed { idx, uri ->
                val label = uri.lastPathSegment ?: "Package ${idx + 1}"
                _installerState.value = InstallerUiState.BatchRunning(idx + 1, uris.size, label)
                runCatching {
                    val prep = installer.prepareFromUri(uri)
                    if (prep.status == InstallVersionStatus.NEED_JAR) {
                        prep.tempFilesToClean.forEach { it.delete() }
                        throw IllegalStateException("Local JAD requires separate JAR selection")
                    }
                    installer.commitInstall(prep)
                }.onSuccess {
                    okCount++
                }.onFailure { err ->
                    failures.add("$label: ${err.message ?: "Failed"}")
                }
            }
            _installerState.value = InstallerUiState.BatchFinished(uris.size, okCount, failures)
        }
    }

    fun renameApp(appItem: AppItem, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            dao.update(appItem.copy(title = trimmed))
        }
    }

    fun deleteApp(appItem: AppItem) {
        viewModelScope.launch {
            installer.deleteApp(appItem)
            _toastEvents.tryEmit("Removed ${appItem.title}")
        }
    }

    fun createShortcut(appItem: AppItem) {
        val requested = AppHelpers.requestAppShortcut(app, appItem)
        _toastEvents.tryEmit(
            if (requested) "Shortcut pin requested for ${appItem.title}"
            else "Pinned shortcuts are not supported on this launcher"
        )
    }

    fun saveLog() {
        viewModelScope.launch {
            runCatching {
                AppHelpers.writeDiagnosticLog(app)
            }.onSuccess { file ->
                _toastEvents.tryEmit("Diagnostic log saved to ${file.name}")
            }.onFailure {
                _toastEvents.tryEmit("Failed to save diagnostic log")
            }
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            _backupState.value = BackupUiState.Running(isExport = true, progress = 0)
            runCatching {
                BackupManager.exportToZip(app, uri) { pct ->
                    _backupState.value = BackupUiState.Running(isExport = true, progress = pct)
                }
            }.onSuccess {
                _backupState.value = BackupUiState.Idle
                _toastEvents.tryEmit("Backup exported successfully")
            }.onFailure { err ->
                _backupState.value = BackupUiState.Idle
                _toastEvents.tryEmit(err.message ?: "Backup export failed")
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            _backupState.value = BackupUiState.Running(isExport = false, progress = 0)
            runCatching {
                BackupManager.importFromZip(app, uri, dao) { pct ->
                    _backupState.value = BackupUiState.Running(isExport = false, progress = pct)
                }
                refreshProfiles()
            }.onSuccess {
                _backupState.value = BackupUiState.Idle
                _toastEvents.tryEmit("Backup restored successfully")
            }.onFailure { err ->
                _backupState.value = BackupUiState.Idle
                _toastEvents.tryEmit(err.message ?: "Backup import failed")
            }
        }
    }

    suspend fun getAppById(id: Int): AppItem? = withContext(Dispatchers.IO) { dao.getById(id) }
}
