package ru.playsoftware.j2meloader.data.installer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.playsoftware.j2meloader.data.db.AppDao
import ru.playsoftware.j2meloader.data.model.AppItem
import ru.playsoftware.j2meloader.data.storage.WorkDirManager
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.jar.JarFile
import java.util.zip.ZipFile

enum class InstallVersionStatus {
    NEW,
    NEWER,
    EQUAL,
    OLDER,
    UNMATCHED,
    NEED_JAR
}

data class InstallPreparation(
    val descriptor: Descriptor,
    val status: InstallVersionStatus,
    val existingApp: AppItem?,
    val targetDirName: String,
    val targetDir: File,
    val jarFile: File?,
    val sourceUri: Uri?,
    val tempFilesToClean: List<File> = emptyList()
)

class MidletInstaller(
    private val context: Context,
    private val appDao: AppDao
) {
    private val cacheDir: File
        get() = File(context.cacheDir, "installer").apply { mkdirs() }

    suspend fun prepareFromUri(uri: Uri): InstallPreparation = withContext(Dispatchers.IO) {
        val scheme = uri.scheme.orEmpty()
        var jadUrlSource: Uri? = null
        val pickedFile: File
        val cleanup = mutableListOf<File>()

        if (scheme == "http" || scheme == "https") {
            pickedFile = File(cacheDir, "remote_${System.currentTimeMillis()}.jad")
            downloadToFile(uri.toString(), pickedFile)
            jadUrlSource = uri
            cleanup.add(pickedFile)
        } else {
            val displayName = queryDisplayName(uri) ?: "package.jar"
            pickedFile = File(cacheDir, "${System.currentTimeMillis()}_$displayName")
            copyUriToFile(uri, pickedFile)
            cleanup.add(pickedFile)
        }

        val lowerName = pickedFile.name.lowercase()
        var srcJar: File? = null
        val newDesc: Descriptor

        when {
            lowerName.endsWith(".jad") -> {
                newDesc = Descriptor.fromFile(pickedFile, isJad = true)
                val jarUrl = newDesc.jarUrl ?: throw DescriptorException("Missing MIDlet-Jar-URL")
                val jarUri = Uri.parse(jarUrl)
                if (jarUri.scheme == null && jadUrlSource == null) {
                    return@withContext createPreparation(
                        descriptor = newDesc,
                        jarFile = null,
                        forceStatus = InstallVersionStatus.NEED_JAR,
                        sourceUri = uri,
                        cleanup = cleanup
                    )
                }
            }
            lowerName.endsWith(".kjx") -> {
                val (jadFile, jarFile) = parseKjx(pickedFile)
                cleanup.add(jadFile)
                cleanup.add(jarFile)
                srcJar = jarFile
                newDesc = Descriptor.fromFile(jadFile, isJad = true)
            }
            else -> {
                srcJar = pickedFile
                newDesc = loadManifestFromJar(pickedFile)
            }
        }

        createPreparation(
            descriptor = newDesc,
            jarFile = srcJar,
            forceStatus = null,
            sourceUri = jadUrlSource ?: uri,
            cleanup = cleanup
        )
    }

    suspend fun prepareReinstall(appId: Int): InstallPreparation = withContext(Dispatchers.IO) {
        val existing = appDao.getById(appId)
            ?: throw IOException("Application not found")
        val appsDir = WorkDirManager.getAppsDir(context)
        val appDir = existing.getAppDir(appsDir)
        val resJar = File(appDir, WorkDirManager.MIDLET_RES_FILE)
        val manifestFile = File(appDir, WorkDirManager.MIDLET_MANIFEST_FILE)
        val desc = if (manifestFile.isFile) {
            Descriptor.fromFile(manifestFile, false)
        } else {
            loadManifestFromJar(resJar)
        }
        InstallPreparation(
            descriptor = desc,
            status = InstallVersionStatus.EQUAL,
            existingApp = existing,
            targetDirName = existing.path,
            targetDir = appDir,
            jarFile = resJar,
            sourceUri = null
        )
    }

    suspend fun attachJarToPreparation(
        preparation: InstallPreparation,
        jarUri: Uri
    ): InstallPreparation = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(jarUri) ?: "attached.jar"
        val jarFile = File(cacheDir, "${System.currentTimeMillis()}_$displayName")
        copyUriToFile(jarUri, jarFile)
        val manifest = loadManifestFromJar(jarFile)
        val cleanup = preparation.tempFilesToClean + jarFile
        if (!manifest.matchesIdentity(preparation.descriptor)) {
            return@withContext preparation.copy(
                jarFile = jarFile,
                status = InstallVersionStatus.UNMATCHED,
                tempFilesToClean = cleanup
            )
        }
        manifest.merge(preparation.descriptor)
        createPreparation(
            descriptor = manifest,
            jarFile = jarFile,
            forceStatus = null,
            sourceUri = preparation.sourceUri,
            cleanup = cleanup
        )
    }

    suspend fun commitInstall(preparation: InstallPreparation): AppItem = withContext(Dispatchers.IO) {
        var jarFile = preparation.jarFile
        var finalDesc = preparation.descriptor

        if (jarFile == null && preparation.sourceUri != null) {
            val resolvedUrl = resolveRemoteJarUrl(preparation.sourceUri, finalDesc.jarUrl.orEmpty())
            val downloaded = File(cacheDir, "remote_${System.currentTimeMillis()}.jar")
            downloadToFile(resolvedUrl, downloaded)
            val manifest = loadManifestFromJar(downloaded)
            if (!manifest.matchesIdentity(finalDesc)) {
                downloaded.delete()
                throw DescriptorException("Downloaded JAR does not match JAD descriptor")
            }
            manifest.merge(finalDesc)
            finalDesc = manifest
            jarFile = downloaded
        }

        if (jarFile == null || !jarFile.isFile) {
            throw IOException("JAR package file is missing")
        }

        val appsDir = WorkDirManager.getAppsDir(context)
        val tmpDir = File(appsDir, ".tmp_${System.currentTimeMillis()}")
        tmpDir.mkdirs()

        try {
            val resJar = File(tmpDir, WorkDirManager.MIDLET_RES_FILE)
            if (jarFile.canonicalPath != resJar.canonicalPath) {
                jarFile.copyTo(resJar, overwrite = true)
            }
            val iconRel = finalDesc.getIconPath()
            val iconOut = File(tmpDir, WorkDirManager.MIDLET_ICON_FILE)
            val hasIcon = if (iconRel != null) {
                extractZipEntry(resJar, iconRel, iconOut)
            } else {
                false
            }
            finalDesc.writeTo(File(tmpDir, WorkDirManager.MIDLET_MANIFEST_FILE))

            val targetDir = preparation.targetDir
            if (targetDir.exists()) {
                targetDir.deleteRecursively()
            }
            if (!tmpDir.renameTo(targetDir)) {
                tmpDir.copyRecursively(targetDir, overwrite = true)
                tmpDir.deleteRecursively()
            }

            val existing = preparation.existingApp
            val iconDbPath = if (hasIcon) "${preparation.targetDirName}/${WorkDirManager.MIDLET_ICON_FILE}" else null
            val item = if (existing != null) {
                if (existing.path != preparation.targetDirName) {
                    migrateAppFolders(existing.path, preparation.targetDirName)
                }
                existing.copy(
                    path = preparation.targetDirName,
                    author = finalDesc.vendor,
                    version = finalDesc.version,
                    imagePath = iconDbPath
                )
            } else {
                AppItem(
                    path = preparation.targetDirName,
                    title = finalDesc.name,
                    author = finalDesc.vendor,
                    version = finalDesc.version,
                    imagePath = iconDbPath
                )
            }

            val rowId = appDao.insert(item)
            val savedItem = if (item.id == 0) item.copy(id = rowId.toInt()) else item
            savedItem
        } finally {
            tmpDir.deleteRecursively()
            preparation.tempFilesToClean.forEach { it.delete() }
        }
    }

    suspend fun deleteApp(appItem: AppItem) = withContext(Dispatchers.IO) {
        val appsDir = WorkDirManager.getAppsDir(context)
        val dataDir = WorkDirManager.getDataDir(context)
        val configsDir = WorkDirManager.getConfigsDir(context)
        File(appsDir, appItem.path).deleteRecursively()
        File(dataDir, appItem.path).deleteRecursively()
        File(configsDir, appItem.path).deleteRecursively()
        appDao.delete(appItem)
    }

    suspend fun clearAppData(appPath: String) = withContext(Dispatchers.IO) {
        val dataDir = WorkDirManager.getAppDataDir(context, appPath)
        dataDir.deleteRecursively()
        dataDir.mkdirs()
    }

    private suspend fun createPreparation(
        descriptor: Descriptor,
        jarFile: File?,
        forceStatus: InstallVersionStatus?,
        sourceUri: Uri?,
        cleanup: List<File>
    ): InstallPreparation {
        val existing = appDao.getByNameAndVendor(descriptor.name, descriptor.vendor)
        val appsDir = WorkDirManager.getAppsDir(context)
        val dirName: String
        val targetDir: File
        val computedStatus: InstallVersionStatus

        if (existing == null) {
            dirName = generateUniqueDirName(appsDir, descriptor.name)
            targetDir = File(appsDir, dirName)
            computedStatus = InstallVersionStatus.NEW
        } else {
            dirName = existing.path
            targetDir = File(appsDir, dirName)
            computedStatus = when (descriptor.compareVersion(existing.version)) {
                1 -> InstallVersionStatus.NEWER
                0 -> InstallVersionStatus.EQUAL
                else -> InstallVersionStatus.OLDER
            }
        }

        return InstallPreparation(
            descriptor = descriptor,
            status = forceStatus ?: computedStatus,
            existingApp = existing,
            targetDirName = dirName,
            targetDir = targetDir,
            jarFile = jarFile,
            sourceUri = sourceUri,
            tempFilesToClean = cleanup
        )
    }

    private fun generateUniqueDirName(appsDir: File, rawName: String): String {
        val sanitized = rawName.replace(Regex("[/\\\\:*?\"<>|\\x00-\\x1F]"), "").trim()
            .ifEmpty { "midlet" }
        var candidate = sanitized
        var idx = 1
        while (File(appsDir, candidate).exists()) {
            candidate = "${sanitized}_$idx"
            idx++
        }
        return candidate
    }

    private fun migrateAppFolders(oldPath: String, newPath: String) {
        val dataDir = WorkDirManager.getDataDir(context)
        val oldData = File(dataDir, oldPath)
        val newData = File(dataDir, newPath)
        if (oldData.exists()) {
            newData.deleteRecursively()
            oldData.renameTo(newData)
        }
        val cfgDir = WorkDirManager.getConfigsDir(context)
        val oldCfg = File(cfgDir, oldPath)
        val newCfg = File(cfgDir, newPath)
        if (oldCfg.exists()) {
            newCfg.deleteRecursively()
            oldCfg.renameTo(newCfg)
        }
        File(WorkDirManager.getAppsDir(context), oldPath).deleteRecursively()
    }

    private fun parseKjx(kjxFile: File): Pair<File, File> {
        DataInputStream(FileInputStream(kjxFile)).use { dis ->
            val magic = ByteArray(3)
            dis.readFully(magic)
            if (!magic.contentEquals("KJX".toByteArray())) {
                throw DescriptorException("Invalid KJX header")
            }
            dis.readByte() // startJadPos
            val lenKjxName = dis.readUnsignedByte()
            dis.skipBytes(lenKjxName)
            val lenJadContent = dis.readUnsignedShort()
            val lenJadName = dis.readUnsignedByte()
            val jadNameBytes = ByteArray(lenJadName)
            dis.readFully(jadNameBytes)
            val jadFileName = String(jadNameBytes)
            val baseName = jadFileName.removeSuffix(".jad").removeSuffix(".JAD")

            val jadFile = File(cacheDir, jadFileName)
            val jarFile = File(cacheDir, "$baseName.jar")
            val buffer = ByteArray(4096)

            FileOutputStream(jadFile).use { fos ->
                var remaining = lenJadContent
                while (remaining > 0) {
                    val read = dis.read(buffer, 0, minOf(remaining, buffer.size))
                    if (read <= 0) break
                    fos.write(buffer, 0, read)
                    remaining -= read
                }
            }

            FileOutputStream(jarFile).use { fos ->
                while (true) {
                    val read = dis.read(buffer)
                    if (read <= 0) break
                    fos.write(buffer, 0, read)
                }
            }
            return jadFile to jarFile
        }
    }

    private fun loadManifestFromJar(jar: File): Descriptor {
        ZipFile(jar).use { zip ->
            val entry = zip.getEntry(JarFile.MANIFEST_NAME)
                ?: throw DescriptorException("JAR missing ${JarFile.MANIFEST_NAME}")
            val text = zip.getInputStream(entry).bufferedReader().use { it.readText() }
            return Descriptor(text, isJad = false)
        }
    }

    private fun extractZipEntry(jar: File, entryPath: String, outFile: File): Boolean {
        return runCatching {
            ZipFile(jar).use { zip ->
                val normalized = entryPath.trimStart('/')
                val entry = zip.getEntry(normalized)
                    ?: zip.entries().asSequence().firstOrNull {
                        it.name.equals(normalized, ignoreCase = true)
                    }
                    ?: return false
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                }
                true
            }
        }.getOrDefault(false)
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment
    }

    private fun copyUriToFile(uri: Uri, dest: File) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to read URI: $uri")
        input.use { src ->
            FileOutputStream(dest).use { dst -> src.copyTo(dst) }
        }
    }

    private fun resolveRemoteJarUrl(jadUri: Uri, jarUrl: String): String {
        val parsed = Uri.parse(jarUrl)
        if (parsed.scheme != null) return jarUrl
        val segments = jadUri.pathSegments
        val parentPath = if (segments.size > 1) {
            segments.dropLast(1).joinToString("/", prefix = "/") + "/"
        } else {
            "/"
        }
        return jadUri.buildUpon().path(parentPath + jarUrl.trimStart('/')).build().toString()
    }

    private fun downloadToFile(urlString: String, dest: File) {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            conn.inputStream.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
        } finally {
            conn.disconnect()
        }
    }
}
