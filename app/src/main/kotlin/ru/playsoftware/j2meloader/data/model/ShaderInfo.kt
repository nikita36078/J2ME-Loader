package ru.playsoftware.j2meloader.data.model

import com.google.gson.annotations.SerializedName

data class ShaderSetting(
    var name: String = "",
    var def: Float = 0f,
    var min: Float = 0f,
    var max: Float = 1f,
    var step: Float = 0.1f
)

data class ShaderInfo(
    @SerializedName("name")
    var name: String? = null,
    @SerializedName("author")
    var author: String? = null,
    @SerializedName("fragment")
    var fragment: String? = null,
    @SerializedName("vertex")
    var vertex: String? = null,
    @SerializedName("Settings")
    var values: FloatArray? = null,
    @Transient
    var dir: String? = null,
    @Transient
    var outputResolution: Boolean = false,
    @Transient
    var upscaling: Boolean = false,
    @Transient
    var settings: Array<ShaderSetting?> = arrayOfNulls(4)
) : Comparable<ShaderInfo> {

    fun parseSettingLine(line: String) {
        val eq = line.indexOf('=')
        if (eq < 4) return
        val key = line.substring(0, eq).trim()
        val value = line.substring(eq + 1).trim()
        when (key) {
            "Name" -> name = value
            "Author" -> author = value
            "Fragment" -> fragment = value
            "Vertex" -> vertex = value
            "OutputResolution" -> outputResolution = value.toBoolean()
            "Upscaling" -> upscaling = value.toBoolean()
            "SettingName1" -> ensureSetting(0).name = value
            "SettingName2" -> ensureSetting(1).name = value
            "SettingName3" -> ensureSetting(2).name = value
            "SettingName4" -> ensureSetting(3).name = value
            "SettingDefaultValue1" -> ensureSetting(0).def = value.toFloatOrNull() ?: 0f
            "SettingDefaultValue2" -> ensureSetting(1).def = value.toFloatOrNull() ?: 0f
            "SettingDefaultValue3" -> ensureSetting(2).def = value.toFloatOrNull() ?: 0f
            "SettingDefaultValue4" -> ensureSetting(3).def = value.toFloatOrNull() ?: 0f
            "SettingMaxValue1" -> ensureSetting(0).max = value.toFloatOrNull() ?: 1f
            "SettingMaxValue2" -> ensureSetting(1).max = value.toFloatOrNull() ?: 1f
            "SettingMaxValue3" -> ensureSetting(2).max = value.toFloatOrNull() ?: 1f
            "SettingMaxValue4" -> ensureSetting(3).max = value.toFloatOrNull() ?: 1f
            "SettingMinValue1" -> ensureSetting(0).min = value.toFloatOrNull() ?: 0f
            "SettingMinValue2" -> ensureSetting(1).min = value.toFloatOrNull() ?: 0f
            "SettingMinValue3" -> ensureSetting(2).min = value.toFloatOrNull() ?: 0f
            "SettingMinValue4" -> ensureSetting(3).min = value.toFloatOrNull() ?: 0f
            "SettingStep1" -> ensureSetting(0).step = value.toFloatOrNull() ?: 0.1f
            "SettingStep2" -> ensureSetting(1).step = value.toFloatOrNull() ?: 0.1f
            "SettingStep3" -> ensureSetting(2).step = value.toFloatOrNull() ?: 0.1f
            "SettingStep4" -> ensureSetting(3).step = value.toFloatOrNull() ?: 0.1f
        }
    }

    private fun ensureSetting(index: Int): ShaderSetting {
        val existing = settings[index]
        if (existing != null) return existing
        return ShaderSetting().also { settings[index] = it }
    }

    fun ensureDefaultValues(): FloatArray? {
        if (values != null) return values
        var created: FloatArray? = null
        for (i in 0 until 4) {
            val s = settings[i] ?: continue
            if (created == null) created = FloatArray(4)
            created[i] = s.def
        }
        values = created
        return created
    }

    override fun compareTo(other: ShaderInfo): Int {
        val a = name
        val b = other.name
        if (a == null) return if (b == null) 0 else 1
        if (b == null) return -1
        return a.lowercase().compareTo(b.lowercase())
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ShaderInfo) return false
        return name == other.name &&
            author == other.author &&
            fragment == other.fragment &&
            vertex == other.vertex
    }

    override fun hashCode(): Int {
        var result = name?.hashCode() ?: 0
        result = 31 * result + (author?.hashCode() ?: 0)
        result = 31 * result + (fragment?.hashCode() ?: 0)
        result = 31 * result + (vertex?.hashCode() ?: 0)
        return result
    }
}
