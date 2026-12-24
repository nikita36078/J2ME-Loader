package ru.playsoftware.j2meloader.data.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.playsoftware.j2meloader.data.db.AppItemDao
import ru.playsoftware.j2meloader.data.db.AppItemEntity
import ru.playsoftware.j2meloader.data.model.JarInspectionReport
import ru.playsoftware.j2meloader.data.model.MidletDescriptor
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

sealed class InstallResult {
    data class Success(val app: AppItemEntity, val descriptor: MidletDescriptor, val report: JarInspectionReport) : InstallResult()
    data class Error(val fileName: String, val message: String) : InstallResult()
}

/**
 * Installs real J2ME .jar / .jad files via SAF URIs, parses META-INF/MANIFEST.MF,
 * converts the JAR for the emulator core, extracts the MIDlet icon, builds an inspection
 * report, and stores the app in Room.
 */
class JarInstaller(
    private val context: Context,
    private val storage: EmulatorStorage,
    private val appItemDao: AppItemDao
) {
    suspend fun installFromUri(
        uri: Uri,
        defaultProfileName: String,
        targetFolderId: Int
    ): InstallResult = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri) ?: "midlet.jar"
        val lower = displayName.lowercase()
        val tempFile = File(context.cacheDir, "import_${System.currentTimeMillis()}_${storage.sanitizeName(displayName)}")
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext InstallResult.Error(displayName, "Unable to open selected file.")
            stream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (tempFile.length() == 0L) {
                return@withContext InstallResult.Error(displayName, "Selected file is empty.")
            }

            if (lower.endsWith(".jad")) {
                installJad(tempFile, displayName, defaultProfileName, targetFolderId)
            } else {
                installJar(tempFile, displayName, defaultProfileName, targetFolderId)
            }
        } catch (e: Exception) {
            InstallResult.Error(displayName, e.message ?: "Failed to parse archive.")
        } finally {
            tempFile.delete()
        }
    }

    private suspend fun installJad(
        jadFile: File,
        displayName: String,
        defaultProfileName: String,
        targetFolderId: Int
    ): InstallResult {
        val content = jadFile.readText(Charsets.UTF_8)
        val descriptor = MidletDescriptor.parse(content, isJad = true)
        val folderKey = storage.sanitizeName("${descriptor.name}_${descriptor.version}")
        val uniqueFolder = ensureUniqueFolder(folderKey)
        val appDir = storage.getAppDir(uniqueFolder).also { it.mkdirs() }
        File(appDir, EmulatorStorage.MANIFEST_COPY).writeText(content, Charsets.UTF_8)

        val report = JarInspectionReport(fileSizeBytes = descriptor.jarSize?.toLongOrNull() ?: jadFile.length())
        writeReport(appDir, report)

        applyDefaultConfig(uniqueFolder, defaultProfileName)

        val entity = AppItemEntity(
            imagePath = null,
            title = descriptor.name,
            author = descriptor.vendor,
            version = descriptor.version,
            path = uniqueFolder,
            folderId = targetFolderId
        )
        val id = appItemDao.insert(entity).toInt()
        return InstallResult.Success(entity.copy(id = id), descriptor, report)
    }

    private suspend fun installJar(
        jarFile: File,
        displayName: String,
        defaultProfileName: String,
        targetFolderId: Int
    ): InstallResult {
        ZipFile(jarFile).use { zip ->
            val manifestEntry = zip.entries().asSequence().firstOrNull {
                it.name.equals("META-INF/MANIFEST.MF", ignoreCase = true)
            } ?: return InstallResult.Error(displayName, "No META-INF/MANIFEST.MF found inside JAR.")

            val manifestText = zip.getInputStream(manifestEntry).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val descriptor = MidletDescriptor.parse(manifestText, isJad = false)

            val folderKey = storage.sanitizeName(descriptor.name.ifBlank { displayName.substringBeforeLast('.') })
            val uniqueFolder = ensureUniqueFolder(folderKey)
            val appDir = storage.getAppDir(uniqueFolder).also { it.mkdirs() }

            // Copy JAR and manifest
            jarFile.copyTo(File(appDir, EmulatorStorage.JAR_COPY), overwrite = true)
            File(appDir, EmulatorStorage.MANIFEST_COPY).writeText(manifestText, Charsets.UTF_8)

            // Convert bytecode for the emulator core (converted.dex + descriptor)
            try {
                MidletConverter.convert(appDir)
            } catch (e: Exception) {
                appDir.deleteRecursively()
                return InstallResult.Error(displayName, e.message ?: "Failed to convert MIDlet.")
            }

            // Inspect entries
            var total = 0
            var classes = 0
            var images = 0
            var audio = 0
            var m3g = 0
            val sampleResources = mutableListOf<String>()

            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                total++
                val n = entry.name.lowercase()
                when {
                    n.endsWith(".class") -> classes++
                    n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".gif") || n.endsWith(".bmp") -> images++
                    n.endsWith(".mid") || n.endsWith(".midi") || n.endsWith(".amr") || n.endsWith(".wav") || n.endsWith(".mp3") || n.endsWith(".mmf") || n.endsWith(".ott") -> audio++
                    n.endsWith(".m3g") || n.endsWith(".mbac") || n.endsWith(".b3m") -> m3g++
                }
                if (sampleResources.size < 25 && !n.endsWith(".class")) {
                    sampleResources.add(entry.name)
                }
            }

            // Extract icon if present
            var savedIconRel: String? = null
            val iconSpec = descriptor.iconPath?.trimStart('/')
            if (!iconSpec.isNullOrBlank()) {
                val iconEntry = zip.entries().asSequence().firstOrNull {
                    it.name.trimStart('/').equals(iconSpec, ignoreCase = true)
                }
                if (iconEntry != null) {
                    val outIcon = File(appDir, EmulatorStorage.ICON_FILE)
                    zip.getInputStream(iconEntry).use { input ->
                        val baos = ByteArrayOutputStream()
                        input.copyTo(baos)
                        if (baos.size() > 0) {
                            outIcon.writeBytes(baos.toByteArray())
                            savedIconRel = "$uniqueFolder/${EmulatorStorage.ICON_FILE}"
                        }
                    }
                }
            }

            val report = JarInspectionReport(
                totalEntries = total,
                classFileCount = classes,
                imageCount = images,
                audioCount = audio,
                m3gCount = m3g,
                fileSizeBytes = jarFile.length(),
                sampleResources = sampleResources
            )
            writeReport(appDir, report)
            applyDefaultConfig(uniqueFolder, defaultProfileName)

            val entity = AppItemEntity(
                imagePath = savedIconRel,
                title = descriptor.name,
                author = descriptor.vendor,
                version = descriptor.version,
                path = uniqueFolder,
                folderId = targetFolderId
            )
            val id = appItemDao.insert(entity).toInt()
            return InstallResult.Success(entity.copy(id = id), descriptor, report)
        }
    }

    fun loadDescriptor(appFolder: String): MidletDescriptor? {
        val file = File(storage.getAppDir(appFolder), EmulatorStorage.MANIFEST_COPY)
        if (!file.exists()) return null
        return try {
            MidletDescriptor.parse(file.readText(Charsets.UTF_8), isJad = false)
        } catch (_: Exception) {
            null
        }
    }

    fun loadInspectionReport(appFolder: String): JarInspectionReport? {
        val file = File(storage.getAppDir(appFolder), EmulatorStorage.REPORT_FILE)
        if (!file.exists()) return null
        return try {
            file.reader().use { storage.gson.fromJson(it, JarInspectionReport::class.java) }
        } catch (_: Exception) {
            null
        }
    }

    private fun writeReport(appDir: File, report: JarInspectionReport) {
        File(appDir, EmulatorStorage.REPORT_FILE).writer().use {
            storage.gson.toJson(report, it)
        }
    }

    private fun applyDefaultConfig(appFolder: String, defaultProfileName: String) {
        if (defaultProfileName.isNotBlank() && storage.listProfiles().contains(defaultProfileName)) {
            storage.copyProfileToApp(defaultProfileName, appFolder)
        } else {
            storage.saveAppConfig(appFolder, storage.createDefaultProfileModel())
        }
    }

    private suspend fun ensureUniqueFolder(base: String): String {
        val clean = base.ifBlank { "midlet" }
        var candidate = clean
        var idx = 1
        while (appItemDao.getByPath(candidate) != null || File(storage.convertedDir, candidate).exists()) {
            candidate = "${clean}_$idx"
            idx++
        }
        return candidate
    }

    private fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
