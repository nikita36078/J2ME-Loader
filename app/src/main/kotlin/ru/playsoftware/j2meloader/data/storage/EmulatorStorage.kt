package ru.playsoftware.j2meloader.data.storage

import android.content.Context
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import ru.playsoftware.j2meloader.config.Config
import ru.playsoftware.j2meloader.data.model.ProfileModel
import ru.playsoftware.j2meloader.util.FileUtils
import java.io.File

/**
 * Manages the emulator work directory shared with the J2ME core (see [Config]),
 * config.json serialization, and profile templates.
 */
class EmulatorStorage(private val context: Context) {

    val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    /** Same work directory the emulator core reads: converted/, configs/, data/, templates/ */
    val rootDir: File get() = File(Config.getEmulatorDir()).also { it.mkdirs() }
    val convertedDir: File get() = File(rootDir, "converted").also { it.mkdirs() }
    val configsDir: File get() = File(rootDir, "configs").also { it.mkdirs() }
    val dataDir: File get() = File(rootDir, "data").also { it.mkdirs() }
    val profilesDir: File get() = File(rootDir, "templates").also { it.mkdirs() }
    val screenshotsDir: File get() = File(rootDir, "screenshots").also { it.mkdirs() }

    companion object {
        const val CONFIG_FILE = "config.json"
        const val MANIFEST_COPY = "MANIFEST.MF"
        const val JAR_COPY = "res.jar"
        const val ICON_FILE = "icon.png"
        const val REPORT_FILE = "inspection.json"
        private const val LEGACY_ROOT = "mokia_nostalgia"
    }

    /**
     * Prepares the work directory for the core and moves data of builds that kept
     * the library in the app-private "mokia_nostalgia" folder.
     */
    fun prepareWorkDir() {
        val root = rootDir
        FileUtils.initWorkDir(root)
        val legacy = File(context.filesDir, LEGACY_ROOT)
        if (!legacy.isDirectory) return
        try {
            legacy.listFiles()?.forEach { child ->
                val target = File(root, child.name)
                if (!target.exists()) child.copyRecursively(target)
            }
            legacy.deleteRecursively()
        } catch (_: Exception) {
            // Keep the legacy folder; the next start retries
        }
    }

    fun getDefaultSystemProperties(): String {
        return try {
            context.assets.open("defaults/system.props").bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            "microedition.configuration: CLDC-1.1\nmicroedition.profiles: MIDP-2.0\nmicroedition.encoding: ISO-8859-1\n"
        }
    }

    fun createDefaultProfileModel(): ProfileModel {
        return ProfileModel(systemProperties = getDefaultSystemProperties())
    }

    fun getAppDir(relativeFolder: String): File = File(convertedDir, relativeFolder)

    fun getAppConfigDir(relativeFolder: String): File = File(configsDir, relativeFolder).also { it.mkdirs() }

    fun getAppDataDir(relativeFolder: String): File = File(dataDir, relativeFolder).also { it.mkdirs() }

    fun getAppIconFile(imagePath: String?): File? {
        if (imagePath.isNullOrBlank()) return null
        val f = File(convertedDir, imagePath)
        return f.takeIf { it.exists() && it.isFile }
    }

    fun loadAppConfig(relativeFolder: String): ProfileModel {
        val file = File(getAppConfigDir(relativeFolder), CONFIG_FILE)
        return loadConfigFile(file)
    }

    fun saveAppConfig(relativeFolder: String, model: ProfileModel): Boolean {
        val file = File(getAppConfigDir(relativeFolder), CONFIG_FILE)
        return saveConfigFile(file, model)
    }

    fun loadProfileConfig(profileName: String): ProfileModel {
        val file = File(File(profilesDir, profileName), CONFIG_FILE)
        return loadConfigFile(file)
    }

    fun saveProfileConfig(profileName: String, model: ProfileModel): Boolean {
        val dir = File(profilesDir, sanitizeName(profileName)).also { it.mkdirs() }
        return saveConfigFile(File(dir, CONFIG_FILE), model)
    }

    fun listProfiles(): List<String> {
        val children = profilesDir.listFiles { f -> f.isDirectory } ?: return emptyList()
        return children.map { it.name }.sortedBy { it.lowercase() }
    }

    fun renameProfile(oldName: String, newName: String): Boolean {
        val safeNew = sanitizeName(newName)
        if (safeNew.isBlank()) return false
        val src = File(profilesDir, oldName)
        val dst = File(profilesDir, safeNew)
        if (!src.exists() || dst.exists()) return false
        return src.renameTo(dst)
    }

    fun deleteProfile(name: String): Boolean {
        val dir = File(profilesDir, name)
        return if (dir.exists()) dir.deleteRecursively() else false
    }

    fun copyProfileToApp(profileName: String, appFolder: String): Boolean {
        val model = loadProfileConfig(profileName)
        return saveAppConfig(appFolder, model)
    }

    fun deleteAppFiles(relativeFolder: String) {
        File(convertedDir, relativeFolder).deleteRecursively()
        File(configsDir, relativeFolder).deleteRecursively()
        File(dataDir, relativeFolder).deleteRecursively()
    }

    fun loadConfigFile(file: File): ProfileModel {
        if (file.exists()) {
            try {
                file.reader().use { reader ->
                    val parsed = gson.fromJson(reader, ProfileModel::class.java)
                    if (parsed != null) {
                        if (parsed.systemProperties.isBlank()) {
                            parsed.systemProperties = getDefaultSystemProperties()
                        }
                        return parsed
                    }
                }
            } catch (_: Exception) {
                // Fall back to default
            }
        }
        return createDefaultProfileModel()
    }

    fun saveConfigFile(file: File, model: ProfileModel): Boolean {
        return try {
            file.parentFile?.mkdirs()
            file.writer().use { writer ->
                gson.toJson(model, writer)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun readLicensesHtml(): String {
        return try {
            context.assets.open("licenses.html").bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            "Licensed under Apache License 2.0."
        }
    }

    fun sanitizeName(input: String): String {
        return input.trim()
            .replace(Regex("[/\\\\:*?\"<>|]"), "_")
            .take(64)
    }
}
