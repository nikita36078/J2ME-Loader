package ru.playsoftware.j2meloader.data.storage

import android.content.Context
import com.google.gson.GsonBuilder
import ru.playsoftware.j2meloader.data.model.ProfileModel
import ru.playsoftware.j2meloader.data.model.ProfileSummary
import ru.playsoftware.j2meloader.data.model.ShaderInfo
import java.io.File

object ProfilesRepository {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun loadConfig(context: Context, configDir: File): ProfileModel? {
        val file = File(configDir, WorkDirManager.MIDLET_CONFIG_FILE)
        if (!file.isFile) return null
        return runCatching {
            val loaded = gson.fromJson(file.readText(), ProfileModel::class.java) ?: return null
            loaded.dir = configDir
            loaded.isNew = false
            if (loaded.systemProperties.isBlank()) {
                loaded.systemProperties = WorkDirManager.getAssetText(context, "defaults/system.props")
            }
            loaded
        }.getOrNull()
    }

    fun createDefaultConfig(context: Context, configDir: File): ProfileModel {
        return ProfileModel(
            systemProperties = WorkDirManager.getAssetText(context, "defaults/system.props"),
            isNew = true,
            dir = configDir
        )
    }

    fun loadOrDefault(context: Context, configDir: File, defaultProfileName: String?): ProfileModel {
        loadConfig(context, configDir)?.let { return it }
        if (!defaultProfileName.isNullOrBlank()) {
            val profileDir = File(WorkDirManager.getProfilesDir(context), defaultProfileName)
            if (profileDir.isDirectory) {
                copyProfileFiles(profileDir, configDir)
                loadConfig(context, configDir)?.let { return it }
            }
        }
        return createDefaultConfig(context, configDir)
    }

    fun saveConfig(params: ProfileModel): Boolean {
        val dir = params.dir ?: return false
        if (!dir.exists() && !dir.mkdirs()) return false
        val file = File(dir, WorkDirManager.MIDLET_CONFIG_FILE)
        return runCatching {
            file.writeText(gson.toJson(params))
            params.isNew = false
            true
        }.getOrDefault(false)
    }

    fun copyProfileFiles(srcDir: File, dstDir: File) {
        if (!srcDir.isDirectory) return
        if (!dstDir.exists()) dstDir.mkdirs()
        srcDir.listFiles()?.forEach { file ->
            if (file.isFile) {
                file.copyTo(File(dstDir, file.name), overwrite = true)
            }
        }
    }

    fun listProfiles(context: Context, defaultProfile: String?): List<ProfileSummary> {
        val root = WorkDirManager.getProfilesDir(context)
        val dirs = root.listFiles { f -> f.isDirectory } ?: return emptyList()
        return dirs.sortedBy { it.name.lowercase() }.map { dir ->
            val hasCfg = File(dir, WorkDirManager.MIDLET_CONFIG_FILE).isFile
            ProfileSummary(
                name = dir.name,
                dir = dir,
                hasConfig = hasCfg,
                isDefault = dir.name == defaultProfile
            )
        }
    }

    fun renameProfile(context: Context, oldName: String, newName: String): Boolean {
        val trimmed = newName.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
        if (trimmed.isEmpty() || trimmed == oldName) return false
        val root = WorkDirManager.getProfilesDir(context)
        val src = File(root, oldName)
        val dst = File(root, trimmed)
        if (!src.exists() || dst.exists()) return false
        return src.renameTo(dst)
    }

    fun deleteProfile(context: Context, name: String): Boolean {
        val dir = File(WorkDirManager.getProfilesDir(context), name)
        return dir.deleteRecursively()
    }

    fun listShaders(context: Context): List<ShaderInfo> {
        val dir = WorkDirManager.getShadersDir(context)
        val list = mutableListOf<ShaderInfo>()
        val iniFiles = dir.listFiles { f -> f.isFile && f.name.lowercase().endsWith(".ini") }
        iniFiles?.forEach { file ->
            val lines = file.readLines()
            var info: ShaderInfo? = null
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.startsWith("[")) {
                    if (info != null && info.fragment != null && info.vertex != null) {
                        list.add(info)
                    }
                    info = ShaderInfo(
                        name = trimmed.removePrefix("[").removeSuffix("]"),
                        author = "unknown",
                        dir = dir.absolutePath
                    )
                } else if (info != null && trimmed.isNotEmpty()) {
                    runCatching { info.parseSettingLine(trimmed) }
                }
            }
            if (info != null && info.fragment != null && info.vertex != null) {
                list.add(info)
            }
        }
        list.sort()
        list.add(0, ShaderInfo(name = "Identity (Sharp)", author = "Built-in"))
        return list
    }

    fun listSoundbanks(context: Context): List<String> {
        val dir = WorkDirManager.getSoundbanksDir(context)
        return dir.listFiles { f -> f.isFile }
            ?.map { it.name }
            ?.sortedBy { it.lowercase() }
            ?: emptyList()
    }

    fun normalizeSystemProperties(text: String): String {
        val lines = text.split(Regex("[\\r\\n]+"))
        val map = linkedMapOf<String, String>()
        for (line in lines) {
            val colon = line.indexOf(':')
            if (colon != -1) {
                val key = line.substring(0, colon).trim()
                if (key.isNotEmpty()) {
                    map[key] = line.trim()
                }
            }
        }
        return map.entries.sortedBy { it.key.lowercase() }
            .joinToString("\n") { it.value } + if (map.isNotEmpty()) "\n" else ""
    }
}
