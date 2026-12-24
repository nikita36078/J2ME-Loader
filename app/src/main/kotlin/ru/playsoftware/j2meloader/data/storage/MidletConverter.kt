package ru.playsoftware.j2meloader.data.storage

import com.android.dx.command.dexer.Main
import ru.playsoftware.j2meloader.config.Config
import ru.woesss.j2me.jar.Descriptor
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/**
 * Bridge between the Mokia library and the J2ME core: converts an installed JAR
 * into the files MicroActivity loads (converted.dex + converted.dex.conf next to res.jar).
 */
object MidletConverter {
    private const val TMP_DEX = "converted.tmp.dex"

    fun isConverted(appDir: File): Boolean =
        File(appDir, Config.MIDLET_DEX_FILE).isFile && File(appDir, Config.MIDLET_MANIFEST_FILE).isFile

    @Synchronized
    @Throws(IOException::class)
    fun convert(appDir: File) {
        val jar = File(appDir, Config.MIDLET_RES_FILE)
        if (!jar.isFile) {
            throw IOException("JAR file is missing. Install the .jar of this MIDlet.")
        }
        val descriptor = Descriptor(readManifest(appDir, jar), false)

        val tmpDex = File(appDir, TMP_DEX)
        val dex = File(appDir, Config.MIDLET_DEX_FILE)
        try {
            Main.main(
                arrayOf(
                    "--no-optimize",
                    "--core-library",
                    "--output=${tmpDex.absolutePath}",
                    jar.absolutePath
                )
            )
            dex.delete()
            if (!tmpDex.renameTo(dex)) {
                throw IOException("Can't move '$tmpDex' to '$dex'")
            }
        } catch (e: Throwable) {
            tmpDex.delete()
            throw IOException("Dexing error: ${e.message ?: e.javaClass.simpleName}", e)
        }
        descriptor.writeTo(File(appDir, Config.MIDLET_MANIFEST_FILE))
    }

    private fun readManifest(appDir: File, jar: File): String {
        val copy = File(appDir, EmulatorStorage.MANIFEST_COPY)
        if (copy.isFile) return copy.readText(Charsets.UTF_8)
        ZipFile(jar).use { zip ->
            val entry = zip.entries().asSequence().firstOrNull {
                it.name.equals("META-INF/MANIFEST.MF", ignoreCase = true)
            } ?: throw IOException("JAR not have META-INF/MANIFEST.MF")
            return zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
    }
}
