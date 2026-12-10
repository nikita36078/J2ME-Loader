package ru.playsoftware.j2meloader.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.playsoftware.j2meloader.EmulatorApplication
import ru.playsoftware.j2meloader.data.model.ProfileModel
import ru.playsoftware.j2meloader.data.model.ProfileSummary
import ru.playsoftware.j2meloader.data.model.ShaderInfo
import ru.playsoftware.j2meloader.data.storage.GlobalSettings
import ru.playsoftware.j2meloader.data.storage.ProfilesRepository
import ru.playsoftware.j2meloader.data.storage.WorkDirManager
import java.io.File
import java.io.FileOutputStream

class ConfigViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as EmulatorApplication
    private val prefs = app.preferences

    val globalSettings: StateFlow<GlobalSettings> = prefs.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        GlobalSettings()
    )

    private val _profile = MutableStateFlow<ProfileModel?>(null)
    val profile: StateFlow<ProfileModel?> = _profile.asStateFlow()

    private val _shaders = MutableStateFlow<List<ShaderInfo>>(emptyList())
    val shaders: StateFlow<List<ShaderInfo>> = _shaders.asStateFlow()

    private val _soundbanks = MutableStateFlow<List<String>>(emptyList())
    val soundbanks: StateFlow<List<String>> = _soundbanks.asStateFlow()

    private val _profiles = MutableStateFlow<List<ProfileSummary>>(emptyList())
    val profiles: StateFlow<List<ProfileSummary>> = _profiles.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private var activeDir: File? = null
    private var activeAppPath: String = ""

    fun loadTarget(appPath: String, profileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val targetDir = when {
                profileName.isNotBlank() -> WorkDirManager.getProfileDir(app, profileName)
                appPath.isNotBlank() -> WorkDirManager.getAppConfigDir(app, appPath)
                else -> return@launch
            }
            activeDir = targetDir
            activeAppPath = appPath
            val defaultProfile = prefs.settingsFlow.first().defaultProfile
            val loaded = ProfilesRepository.loadOrDefault(app, targetDir, defaultProfile)
            _profile.value = loaded
            refreshAssets(defaultProfile)
        }
    }

    fun refreshAssets(defaultProfile: String? = globalSettings.value.defaultProfile) {
        viewModelScope.launch(Dispatchers.IO) {
            _shaders.value = ProfilesRepository.listShaders(app)
            _soundbanks.value = ProfilesRepository.listSoundbanks(app)
            _profiles.value = ProfilesRepository.listProfiles(app, defaultProfile)
        }
    }

    fun updateProfile(transform: (ProfileModel) -> ProfileModel) {
        val current = _profile.value ?: return
        val updated = transform(current).apply {
            dir = current.dir ?: activeDir
            isNew = current.isNew
        }
        _profile.value = updated
        viewModelScope.launch(Dispatchers.IO) {
            ProfilesRepository.saveConfig(updated)
        }
    }

    fun saveNow() {
        val current = _profile.value ?: return
        current.dir = current.dir ?: activeDir
        viewModelScope.launch(Dispatchers.IO) {
            ProfilesRepository.saveConfig(current)
        }
    }

    fun resetSettings() {
        val dir = activeDir ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val fresh = ProfilesRepository.createDefaultConfig(app, dir)
            ProfilesRepository.saveConfig(fresh)
            _profile.value = fresh
            _messages.tryEmit("Settings reset to defaults")
        }
    }

    fun resetKeyLayout() {
        val dir = activeDir ?: return
        viewModelScope.launch(Dispatchers.IO) {
            File(dir, WorkDirManager.MIDLET_KEY_LAYOUT_FILE).delete()
            _messages.tryEmit("Virtual keyboard layout reset")
        }
    }

    fun clearAppData() {
        if (activeAppPath.isBlank()) return
        viewModelScope.launch {
            app.installer.clearAppData(activeAppPath)
            _messages.tryEmit("MIDlet RMS save data cleared")
        }
    }

    fun loadFromProfile(summary: ProfileSummary, loadConfig: Boolean, loadLayout: Boolean) {
        val dir = activeDir ?: return
        viewModelScope.launch(Dispatchers.IO) {
            if (loadConfig) {
                val src = File(summary.dir, WorkDirManager.MIDLET_CONFIG_FILE)
                if (src.isFile) {
                    src.copyTo(File(dir, WorkDirManager.MIDLET_CONFIG_FILE), overwrite = true)
                }
            }
            if (loadLayout) {
                val src = File(summary.dir, WorkDirManager.MIDLET_KEY_LAYOUT_FILE)
                if (src.isFile) {
                    src.copyTo(File(dir, WorkDirManager.MIDLET_KEY_LAYOUT_FILE), overwrite = true)
                }
            }
            val reloaded = ProfilesRepository.loadOrDefault(app, dir, null)
            _profile.value = reloaded
            _messages.tryEmit("Loaded profile '${summary.name}'")
        }
    }

    fun saveAsProfile(name: String, saveConfig: Boolean, saveLayout: Boolean) {
        val clean = name.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
        val dir = activeDir ?: return
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val current = _profile.value
            if (current != null) ProfilesRepository.saveConfig(current)
            val dstDir = WorkDirManager.getProfileDir(app, clean)
            if (saveConfig) {
                val src = File(dir, WorkDirManager.MIDLET_CONFIG_FILE)
                if (src.isFile) src.copyTo(File(dstDir, WorkDirManager.MIDLET_CONFIG_FILE), overwrite = true)
            }
            if (saveLayout) {
                val src = File(dir, WorkDirManager.MIDLET_KEY_LAYOUT_FILE)
                if (src.isFile) src.copyTo(File(dstDir, WorkDirManager.MIDLET_KEY_LAYOUT_FILE), overwrite = true)
            }
            refreshAssets()
            _messages.tryEmit("Saved profile '$clean'")
        }
    }

    fun addCustomResolution(preset: String) = viewModelScope.launch { prefs.addCustomResolution(preset) }
    fun updateCustomResolution(oldPreset: String, newPreset: String) =
        viewModelScope.launch { prefs.updateCustomResolution(oldPreset, newPreset) }
    fun deleteCustomResolution(preset: String) =
        viewModelScope.launch { prefs.deleteCustomResolution(preset) }

    fun listConfigFiles(kind: String): List<File> {
        val dir = if (kind == "soundbanks") WorkDirManager.getSoundbanksDir(app)
        else WorkDirManager.getShadersDir(app)
        return dir.listFiles { f -> f.isFile }?.sortedBy { it.name.lowercase() } ?: emptyList()
    }

    suspend fun importConfigFiles(kind: String, uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        val dir = if (kind == "soundbanks") WorkDirManager.getSoundbanksDir(app)
        else WorkDirManager.getShadersDir(app)
        var imported = 0
        for (uri in uris) {
            val name = queryFileName(uri) ?: "imported_${System.currentTimeMillis()}"
            val safeName = name.replace(Regex("[/\\\\:*?\"<>|]"), "_")
            val dest = File(dir, safeName)
            runCatching {
                app.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
                imported++
            }
        }
        refreshAssets()
        imported
    }

    suspend fun deleteConfigFile(file: File): Boolean = withContext(Dispatchers.IO) {
        val deleted = file.delete()
        refreshAssets()
        deleted
    }

    private fun queryFileName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx)
            }
        }
        return uri.lastPathSegment
    }
}
