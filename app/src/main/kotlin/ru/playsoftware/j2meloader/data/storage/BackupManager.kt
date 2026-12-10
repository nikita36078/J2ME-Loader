package ru.playsoftware.j2meloader.data.storage

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.playsoftware.j2meloader.BuildConfig
import ru.playsoftware.j2meloader.data.db.AppDao
import ru.playsoftware.j2meloader.data.installer.Descriptor
import ru.playsoftware.j2meloader.data.model.AppItem
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

object BackupManager {
    private const val MANIFEST_ENTRY = "backup.json"
    private const val FORMAT = "j2me-loader-backup"
    private const val FORMAT_VERSION = 1
    private const val BUFFER_SIZE = 8192
    private val gson = Gson()

    private val skippedRootFiles = setOf(
        "J2ME-apps.db",
        "J2ME-apps.db-journal",
        "J2ME-apps.db-shm",
        "J2ME-apps.db-wal",
        "j2me_apps.db",
        ".nomedia"
    )

    private data class BackupManifest(
        @SerializedName("format") val format: String = FORMAT,
        @SerializedName("version") val version: Int = FORMAT_VERSION,
        @SerializedName("created") val created: Long = System.currentTimeMillis(),
        @SerializedName("app_version") val appVersion: String = BuildConfig.VERSION_NAME
    )

    private data class BackupFile(val file: File, val relativePath: String)

    suspend fun exportToZip(
        context: Context,
        uri: Uri,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        val workDir = WorkDirManager.getWorkDir(context)
        val files = mutableListOf<BackupFile>()
        collectFiles(workDir, "", files)
        files.sortBy { it.relativePath }
        val totalBytes = files.sumOf { it.file.length() }
        onProgress(0)

        val tmpZip = File.createTempFile("backup-export-", ".zip", context.cacheDir)
        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tmpZip), BUFFER_SIZE)).use { zos ->
                zos.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                zos.write(gson.toJson(BackupManifest()).toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()

                val buffer = ByteArray(BUFFER_SIZE)
                var written = 0L
                var lastPct = 0
                for (item in files) {
                    zos.putNextEntry(ZipEntry(item.relativePath))
                    BufferedInputStream(FileInputStream(item.file), BUFFER_SIZE).use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            zos.write(buffer, 0, read)
                            written += read
                        }
                    }
                    zos.closeEntry()
                    if (totalBytes > 0) {
                        val pct = ((written * 100) / totalBytes).toInt().coerceIn(0, 99)
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                }
            }

            val outStream = context.contentResolver.openOutputStream(uri, "wt")
                ?: throw IOException("Unable to open backup destination")
            outStream.use { out ->
                BufferedInputStream(FileInputStream(tmpZip), BUFFER_SIZE).use { input ->
                    input.copyTo(out, BUFFER_SIZE)
                }
            }
            onProgress(100)
        } finally {
            tmpZip.delete()
        }
    }

    suspend fun importFromZip(
        context: Context,
        uri: Uri,
        appDao: AppDao,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        val tmpZip = File(context.cacheDir, "backup-import.zip")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Unable to read backup archive")
            input.use { src ->
                FileOutputStream(tmpZip).use { dst -> src.copyTo(dst, BUFFER_SIZE) }
            }

            val workDir = WorkDirManager.getWorkDir(context)
            val rootPrefix = workDir.canonicalPath + File.separator

            ZipFile(tmpZip).use { zip ->
                val manifestEntry = zip.getEntry(MANIFEST_ENTRY)
                    ?: throw IOException("Not a valid J2ME-Loader backup archive")
                val manifest = InputStreamReader(zip.getInputStream(manifestEntry), StandardCharsets.UTF_8)
                    .use { gson.fromJson(it, BackupManifest::class.java) }
                if (manifest == null || manifest.format != FORMAT || manifest.version !in 1..FORMAT_VERSION) {
                    throw IOException("Unsupported backup manifest")
                }

                val total = zip.size().coerceAtLeast(1)
                var index = 0
                var lastPct = -1
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    index++
                    val name = entry.name.replace('\\', '/').removePrefix("./")
                    if (entry.isDirectory || name == MANIFEST_ENTRY || isSkipped(name)) continue
                    if (!isSafePath(name)) throw IOException("Invalid archive entry path: $name")

                    val target = File(workDir, name)
                    if (!target.canonicalPath.startsWith(rootPrefix)) {
                        throw IOException("Unsafe archive entry path: $name")
                    }
                    target.parentFile?.mkdirs()
                    BufferedInputStream(zip.getInputStream(entry), BUFFER_SIZE).use { zin ->
                        BufferedOutputStream(FileOutputStream(target), BUFFER_SIZE).use { fout ->
                            zin.copyTo(fout, BUFFER_SIZE)
                        }
                    }
                    if (entry.time > 0) target.setLastModified(entry.time)
                    val pct = ((index * 100) / total).coerceIn(0, 99)
                    if (pct != lastPct) {
                        lastPct = pct
                        onProgress(pct)
                    }
                }
            }

            rescanConvertedApps(context, appDao)
            onProgress(100)
        } finally {
            tmpZip.delete()
        }
    }

    private suspend fun rescanConvertedApps(context: Context, appDao: AppDao) {
        val appsDir = WorkDirManager.getAppsDir(context)
        val dirs = appsDir.listFiles { f -> f.isDirectory && !f.name.startsWith(".") } ?: return
        for (dir in dirs) {
            val manifestFile = File(dir, WorkDirManager.MIDLET_MANIFEST_FILE)
            if (!manifestFile.isFile) continue
            val desc = runCatching { Descriptor.fromFile(manifestFile, false) }.getOrNull() ?: continue
            val existing = appDao.getByNameAndVendor(desc.name, desc.vendor)
            if (existing == null) {
                val iconExists = File(dir, WorkDirManager.MIDLET_ICON_FILE).isFile
                appDao.insert(
                    AppItem(
                        path = dir.name,
                        title = desc.name,
                        author = desc.vendor,
                        version = desc.version,
                        imagePath = if (iconExists) "${dir.name}/${WorkDirManager.MIDLET_ICON_FILE}" else null
                    )
                )
            }
        }
    }

    private fun collectFiles(root: File, rel: String, out: MutableList<BackupFile>) {
        val dir = if (rel.isEmpty()) root else File(root, rel)
        dir.listFiles()?.forEach { file ->
            val path = if (rel.isEmpty()) file.name else "$rel/${file.name}"
            if (isSkipped(path)) return@forEach
            if (file.isDirectory) collectFiles(root, path, out)
            else if (file.isFile) out.add(BackupFile(file, path))
        }
    }

    private fun isSkipped(path: String): Boolean {
        if (path == "converted/.tmp" || path.startsWith("converted/.tmp/")) return true
        return '/' !in path && path in skippedRootFiles
    }

    private fun isSafePath(path: String): Boolean {
        if (path.isEmpty() || path.startsWith("/")) return false
        return path.split('/').none { it.isEmpty() || it == "." || it == ".." }
    }
}
