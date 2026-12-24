package ru.playsoftware.j2meloader.data.model

import java.text.DecimalFormat

/**
 * Port of original Descriptor.java parsing JAD and JAR META-INF/MANIFEST.MF descriptors.
 */
data class MidletDescriptor(
    val attributes: Map<String, String>,
    val isJad: Boolean
) {
    val name: String get() = attributes[MIDLET_NAME] ?: "Unknown MIDlet"
    val vendor: String get() = attributes[MIDLET_VENDOR] ?: "Unknown Vendor"
    val version: String get() = attributes[MIDLET_VERSION] ?: "1.0"
    val iconPath: String? get() = extractIconPath()
    val jarUrl: String? get() = attributes[MIDLET_JAR_URL]
    val jarSize: String? get() = attributes[MIDLET_JAR_SIZE]
    val description: String? get() = attributes[MIDLET_DESCRIPTION]
    val profile: String? get() = attributes[MICROEDITION_PROFILE]
    val configuration: String? get() = attributes[MICROEDITION_CONFIGURATION]
    val dataSize: String? get() = attributes[MIDLET_DATA_SIZE]
    val infoUrl: String? get() = attributes[MIDLET_INFO_URL]

    val midletEntries: List<MidletEntry>
        get() {
            val result = mutableListOf<MidletEntry>()
            var idx = 1
            while (true) {
                val raw = attributes["MIDlet-$idx"] ?: break
                val parts = raw.split(",").map { it.trim() }
                if (parts.isNotEmpty()) {
                    result.add(
                        MidletEntry(
                            index = idx,
                            name = parts.getOrNull(0).orEmpty(),
                            icon = parts.getOrNull(1).orEmpty(),
                            className = parts.getOrNull(2).orEmpty()
                        )
                    )
                }
                idx++
            }
            return result
        }

    private fun extractIconPath(): String? {
        val direct = attributes[MIDLET_ICON]?.trim()
        if (!direct.isNullOrEmpty()) return direct
        val fromFirst = midletEntries.firstOrNull()?.icon?.trim()
        return fromFirst?.takeIf { it.isNotEmpty() }
    }

    fun compareVersion(other: String?): Int {
        if (other == null) return 1
        val mv = version.split(".")
        val ov = other.split(".")
        val len = maxOf(mv.size, ov.size)
        for (i in 0 until len) {
            val m = mv.getOrNull(i)?.trim()?.toIntOrNull() ?: 0
            val o = ov.getOrNull(i)?.trim()?.toIntOrNull() ?: 0
            if (m != o) return (m - o).coerceIn(-1, 1)
        }
        return 0
    }

    fun formattedJarSize(): String? = jarSize?.toLongOrNull()?.let { formatBytes(it) }

    fun formattedDataSize(): String? = dataSize?.toLongOrNull()?.let { formatBytes(it) }

    companion object {
        const val MIDLET_NAME = "MIDlet-Name"
        const val MIDLET_VENDOR = "MIDlet-Vendor"
        const val MIDLET_VERSION = "MIDlet-Version"
        const val MIDLET_JAR_URL = "MIDlet-Jar-URL"
        const val MIDLET_JAR_SIZE = "MIDlet-Jar-Size"
        const val MIDLET_DESCRIPTION = "MIDlet-Description"
        const val MIDLET_ICON = "MIDlet-Icon"
        const val MIDLET_DATA_SIZE = "MIDlet-Data-Size"
        const val MIDLET_INFO_URL = "MIDlet-Info-URL"
        const val MICROEDITION_PROFILE = "MicroEdition-Profile"
        const val MICROEDITION_CONFIGURATION = "MicroEdition-Configuration"

        fun parse(source: String, isJad: Boolean): MidletDescriptor {
            val clean = if (source.startsWith('\uFEFF')) source.substring(1) else source
            val lines = clean.split(Regex("[\\r\\n]+"))
            val attrs = linkedMapOf<String, String>()
            var currentKey = "Manifest-Version"
            val currentValue = StringBuilder("1.0")

            for (line in lines) {
                if (line.isEmpty()) continue
                val colon = line.indexOf(':')
                if (colon == -1) {
                    if (line.startsWith(" ")) {
                        currentValue.append(line.substring(1))
                    } else {
                        currentValue.append(line)
                    }
                } else {
                    attrs[currentKey] = currentValue.toString().trim()
                    currentValue.clear()
                    currentKey = line.substring(0, colon).trim()
                    if (colon + 1 < line.length) {
                        currentValue.append(line.substring(colon + 1))
                    }
                }
            }
            attrs[currentKey] = currentValue.toString().trim()

            if (isJad) {
                val sizeStr = attrs[MIDLET_JAR_SIZE]?.trim()
                if (sizeStr.isNullOrEmpty() || sizeStr.toLongOrNull() == null) {
                    throw IllegalArgumentException("Invalid or missing $MIDLET_JAR_SIZE in JAD")
                }
                if (attrs[MIDLET_JAR_URL].isNullOrBlank()) {
                    throw IllegalArgumentException("Missing $MIDLET_JAR_URL in JAD")
                }
            }
            if (attrs[MIDLET_NAME].isNullOrBlank()) {
                // Fallback gently if manifest omits optional formatting
                throw IllegalArgumentException("Missing required attribute: $MIDLET_NAME")
            }
            return MidletDescriptor(attrs, isJad)
        }

        fun formatBytes(bytes: Long): String {
            val df = DecimalFormat("0.##")
            return when {
                bytes >= 1024L * 1024L -> "${df.format(bytes / (1024f * 1024f))} MB"
                bytes >= 1024L -> "${df.format(bytes / 1024f)} KB"
                else -> "$bytes B"
            }
        }
    }
}

data class MidletEntry(
    val index: Int,
    val name: String,
    val icon: String,
    val className: String
)

data class JarInspectionReport(
    val totalEntries: Int = 0,
    val classFileCount: Int = 0,
    val imageCount: Int = 0,
    val audioCount: Int = 0,
    val m3gCount: Int = 0,
    val fileSizeBytes: Long = 0L,
    val sampleResources: List<String> = emptyList()
)
