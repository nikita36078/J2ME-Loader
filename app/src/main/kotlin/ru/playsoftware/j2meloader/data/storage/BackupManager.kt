package ru.playsoftware.j2meloader.data.storage

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.playsoftware.j2meloader.data.db.AppDatabase
import ru.playsoftware.j2meloader.data.db.AppFolderEntity
import ru.playsoftware.j2meloader.data.db.AppItemEntity
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupSnapshot(
    val version: Int = 1,
    val apps: List<AppItemEntity> = emptyList(),
    val folders: List<AppFolderEntity> = emptyList()
)

/**
 * Real ZIP Backup & Restore of Room database records, configs, profiles, and installed JAR assets.
 */
class BackupManager(
    private val context: Context,
    private val storage: EmulatorStorage,
    private val database: AppDatabase
) {
    companion object {
        private const val DB_SNAPSHOT_ENTRY = "database_snapshot.json"
    }

    suspend fun exportToZip(targetUri: Uri, onProgress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        onProgress(5)
        val snapshot = BackupSnapshot(
            version = 1,
            apps = database.appItemDao().getAll(),
            folders = database.appFolderDao().getAll()
        )
        val allFiles = storage.rootDir.walkTopDown().filter { it.isFile }.toList()
        val total = maxOf(1, allFiles.size + 1)

        val outStream = context.contentResolver.openOutputStream(targetUri)
            ?: throw IllegalStateException("Cannot open destination URI for writing.")
        ZipOutputStream(outStream.buffered()).use { zos ->
            // Write Room snapshot JSON
            zos.putNextEntry(ZipEntry(DB_SNAPSHOT_ENTRY))
            zos.write(storage.gson.toJson(snapshot).toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            onProgress(((1f / total) * 100).toInt().coerceIn(5, 99))

            val rootPath = storage.rootDir.absolutePath.trimEnd('/') + "/"
            allFiles.forEachIndexed { index, file ->
                val relName = file.absolutePath.removePrefix(rootPath)
                zos.putNextEntry(ZipEntry("j2me/$relName"))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
                val pct = (((index + 2).toFloat() / total) * 100).toInt().coerceIn(5, 99)
                onProgress(pct)
            }
        }
        onProgress(100)
    }

    suspend fun importFromZip(sourceUri: Uri, onProgress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        onProgress(5)
        val inStream = context.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("Cannot open backup archive.")

        val stagingDir = File(context.cacheDir, "restore_staging_${System.currentTimeMillis()}").also { it.mkdirs() }
        var snapshotJson: String? = null
        try {
            var count = 0
            ZipInputStream(inStream.buffered()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val entryName = entry.name
                    if (entryName == DB_SNAPSHOT_ENTRY) {
                        snapshotJson = zis.bufferedReader(Charsets.UTF_8).readText()
                    } else if (entryName.startsWith("j2me/")) {
                        val rel = entryName.removePrefix("j2me/")
                        val target = File(stagingDir, rel).canonicalFile
                        if (!target.path.startsWith(stagingDir.canonicalPath)) {
                            throw SecurityException("Invalid zip entry path: $entryName")
                        }
                        target.parentFile?.mkdirs()
                        target.outputStream().use { zis.copyTo(it) }
                    }
                    count++
                    onProgress((10 + (count * 2)).coerceAtMost(75))
                    zis.closeEntry()
                }
            }

            val rawSnapshot = snapshotJson
                ?: throw IllegalArgumentException("Backup archive is missing $DB_SNAPSHOT_ENTRY.")
            val snapshot = storage.gson.fromJson(rawSnapshot, BackupSnapshot::class.java)
                ?: throw IllegalArgumentException("Backup database snapshot is corrupted.")

            onProgress(80)
            // Replace internal j2me directory safely
            storage.rootDir.deleteRecursively()
            storage.rootDir.mkdirs()
            stagingDir.copyRecursively(storage.rootDir, overwrite = true)

            onProgress(90)
            // Restore Room tables
            database.appItemDao().deleteAll()
            database.appFolderDao().deleteAll()
            if (snapshot.folders.isNotEmpty()) {
                database.appFolderDao().insertAll(snapshot.folders)
            }
            if (snapshot.apps.isNotEmpty()) {
                database.appItemDao().insertAll(snapshot.apps)
            }
            onProgress(100)
        } finally {
            stagingDir.deleteRecursively()
        }
    }
}
