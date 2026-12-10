package ru.playsoftware.j2meloader.data.storage

import android.content.Context
import java.io.File

object WorkDirManager {
    const val MIDLET_CONFIG_FILE = "config.json"
    const val MIDLET_KEY_LAYOUT_FILE = "VirtualKeyboardLayout"
    const val MIDLET_RES_FILE = "res.jar"
    const val MIDLET_ICON_FILE = "icon.png"
    const val MIDLET_MANIFEST_FILE = "manifest.conf"

    fun getWorkDir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "J2ME-Loader").also { initWorkDir(it) }
    }

    fun getAppsDir(context: Context): File = File(getWorkDir(context), "converted").also { it.mkdirs() }
    fun getConfigsDir(context: Context): File = File(getWorkDir(context), "configs").also { it.mkdirs() }
    fun getDataDir(context: Context): File = File(getWorkDir(context), "data").also { it.mkdirs() }
    fun getProfilesDir(context: Context): File = File(getWorkDir(context), "templates").also { it.mkdirs() }
    fun getShadersDir(context: Context): File = File(getWorkDir(context), "shaders").also { it.mkdirs() }
    fun getSoundbanksDir(context: Context): File = File(getWorkDir(context), "soundbanks").also { it.mkdirs() }
    fun getFsInternalDir(context: Context): File = File(getWorkDir(context), "fs/c").also { it.mkdirs() }
    fun getFsExternalDir(context: Context): File = File(getWorkDir(context), "fs/e").also { it.mkdirs() }

    fun getAppConfigDir(context: Context, appPath: String): File =
        File(getConfigsDir(context), appPath).also { it.mkdirs() }

    fun getAppDataDir(context: Context, appPath: String): File =
        File(getDataDir(context), appPath).also { it.mkdirs() }

    fun getProfileDir(context: Context, profileName: String): File =
        File(getProfilesDir(context), profileName).also { it.mkdirs() }

    fun initWorkDir(dir: File): Boolean {
        if (!dir.exists() && !dir.mkdirs()) return false
        listOf(
            "converted",
            "configs",
            "data",
            "templates",
            "shaders",
            "soundbanks",
            "fs/c",
            "fs/e/Pictures",
            "fs/e/Music"
        ).forEach { sub ->
            File(dir, sub).mkdirs()
        }
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) {
            runCatching { nomedia.createNewFile() }
        }
        return true
    }

    fun getAssetText(context: Context, assetPath: String): String {
        return runCatching {
            context.assets.open(assetPath).bufferedReader().use { it.readText() }
        }.getOrDefault("")
    }
}
