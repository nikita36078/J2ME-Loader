package ru.playsoftware.j2meloader.data.installer

import java.io.File
import java.io.IOException
import java.text.DecimalFormat
import kotlin.math.max
import kotlin.math.sign

class DescriptorException(message: String, cause: Throwable? = null) : IOException(message, cause)

data class MidletEntry(
    val title: String,
    val icon: String?,
    val mainClass: String
)

class Descriptor(source: String, val isJad: Boolean) {
    val attributes = linkedMapOf<String, String>()

    init {
        try {
            parse(source)
        } catch (e: Exception) {
            throw DescriptorException("Invalid descriptor format", e)
        }
        if (isJad) verifyJadAttrs()
        verifyRequired()
    }

    private fun parse(source: String) {
        val rawLines = source.split(Regex("[\\n\\r]+"))
        if (rawLines.isEmpty()) throw IllegalArgumentException("Empty descriptor")
        val lines = rawLines.toMutableList()
        if (lines[0].isNotEmpty() && lines[0][0] == '\uFEFF') {
            lines[0] = lines[0].substring(1)
        }
        val sb = StringBuilder("1.0")
        var key = "Manifest-Version"
        for (line in lines) {
            val colon = line.indexOf(':')
            if (colon == -1) {
                if (line.isEmpty()) continue
                if (line[0] == ' ') sb.append(line, 1, line.length)
                else sb.append(line)
            } else {
                attributes[key] = sb.toString().trim()
                sb.setLength(0)
                key = line.substring(0, colon).trim()
                if (line.length > colon + 1) {
                    sb.append(line, colon + 1, line.length)
                }
            }
        }
        attributes[key] = sb.toString().trim()
    }

    private fun verifyJadAttrs() {
        val sizeStr = attributes[MIDLET_JAR_SIZE]?.trim()
            ?: throw DescriptorException("Missing $MIDLET_JAR_SIZE")
        if (sizeStr.isEmpty() || sizeStr.toLongOrNull() == null) {
            throw DescriptorException("Invalid $MIDLET_JAR_SIZE: '$sizeStr'")
        }
        attributes[MIDLET_JAR_SIZE] = sizeStr
        val url = attributes[MIDLET_JAR_URL]?.trim()
            ?: throw DescriptorException("Missing $MIDLET_JAR_URL")
        if (url.isEmpty()) throw DescriptorException("Empty $MIDLET_JAR_URL")
        attributes[MIDLET_JAR_URL] = url
    }

    private fun verifyRequired() {
        if (name.isBlank()) throw DescriptorException("Missing $MIDLET_NAME")
        if (vendor.isBlank()) throw DescriptorException("Missing $MIDLET_VENDOR")
        if (version.isBlank()) throw DescriptorException("Missing $MIDLET_VERSION")
    }

    val name: String get() = attributes[MIDLET_NAME].orEmpty()
    val vendor: String get() = attributes[MIDLET_VENDOR].orEmpty()
    val version: String get() = attributes[MIDLET_VERSION].orEmpty()
    val description: String? get() = attributes[MIDLET_DESCRIPTION]?.takeIf { it.isNotBlank() }
    val jarUrl: String? get() = attributes[MIDLET_JAR_URL]
    val jarSizePretty: String?
        get() {
            if (!isJad) return null
            val size = attributes[MIDLET_JAR_SIZE]?.toLongOrNull() ?: return null
            val df = DecimalFormat("0.##")
            return when {
                size >= 1024L * 1024L * 1024L -> "${df.format(size / (1024.0 * 1024.0 * 1024.0))} GB"
                size >= 1024L * 1024L -> "${df.format(size / (1024.0 * 1024.0))} MB"
                size >= 1024L -> "${df.format(size / 1024.0)} KB"
                else -> "$size B"
            }
        }

    fun getIconPath(): String? {
        var icon = attributes[MIDLET_ICON]?.trim()
        if (icon.isNullOrEmpty()) {
            val midlet1 = attributes["${MIDLET_N}1"] ?: return null
            val firstComma = midlet1.indexOf(',')
            if (firstComma != -1) {
                val secondComma = midlet1.indexOf(',', firstComma + 1)
                if (secondComma != -1) {
                    icon = midlet1.substring(firstComma + 1, secondComma).trim()
                }
            }
        }
        return icon?.trimStart('/')?.takeIf { it.isNotEmpty() }
    }

    fun listMidlets(): List<MidletEntry> {
        val list = mutableListOf<MidletEntry>()
        var i = 1
        while (true) {
            val value = attributes["$MIDLET_N$i"] ?: break
            val parts = value.split(',').map { it.trim() }
            if (parts.size >= 3) {
                list.add(MidletEntry(parts[0], parts[1].ifEmpty { null }, parts[2]))
            } else if (parts.size == 2) {
                list.add(MidletEntry(parts[0], null, parts[1]))
            }
            i++
        }
        return list
    }

    fun compareVersion(otherVersion: String?): Int {
        if (otherVersion == null) return 1
        val mv = version.split('.')
        val ov = otherVersion.split('.')
        val len = max(mv.size, ov.size)
        for (i in 0 until len) {
            val m = mv.getOrNull(i)?.trim()?.toIntOrNull() ?: 0
            val o = ov.getOrNull(i)?.trim()?.toIntOrNull() ?: 0
            if (m != o) return (m - o).sign
        }
        return 0
    }

    fun matchesIdentity(other: Descriptor): Boolean =
        name == other.name && vendor == other.vendor

    fun merge(other: Descriptor) {
        attributes.putAll(other.attributes)
    }

    fun writeTo(file: File) {
        val content = buildString {
            for ((k, v) in attributes) {
                append(k).append(": ").append(v).append("\r\n")
            }
        }
        file.writeText(content)
    }

    companion object {
        const val MIDLET_NAME = "MIDlet-Name"
        const val MIDLET_VERSION = "MIDlet-Version"
        const val MIDLET_VENDOR = "MIDlet-Vendor"
        const val MIDLET_JAR_URL = "MIDlet-Jar-URL"
        const val MIDLET_JAR_SIZE = "MIDlet-Jar-Size"
        const val MIDLET_N = "MIDlet-"
        const val MIDLET_DESCRIPTION = "MIDlet-Description"
        const val MIDLET_ICON = "MIDlet-Icon"

        fun fromFile(file: File, isJad: Boolean): Descriptor =
            Descriptor(file.readText(), isJad)
    }
}
