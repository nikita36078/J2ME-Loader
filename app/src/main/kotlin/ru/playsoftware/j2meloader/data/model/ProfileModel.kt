package ru.playsoftware.j2meloader.data.model

import com.google.gson.TypeAdapter
import com.google.gson.annotations.JsonAdapter
import com.google.gson.annotations.SerializedName
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import java.io.File

class IntMapJsonAdapter : TypeAdapter<Map<Int, Int>?>() {
    override fun write(out: JsonWriter, value: Map<Int, Int>?) {
        if (value == null) {
            out.nullValue()
            return
        }
        out.beginObject()
        for ((k, v) in value) {
            out.name(k.toString()).value(v)
        }
        out.endObject()
    }

    override fun read(reader: JsonReader): Map<Int, Int>? {
        if (reader.peek() == JsonToken.NULL) {
            reader.nextNull()
            return null
        }
        val map = linkedMapOf<Int, Int>()
        reader.beginObject()
        while (reader.hasNext()) {
            val key = reader.nextName().toIntOrNull()
            val value = reader.nextInt()
            if (key != null) {
                map[key] = value
            }
        }
        reader.endObject()
        return map
    }
}

data class ProfileModel(
    @SerializedName("Version")
    var version: Int = CURRENT_VERSION,

    @SerializedName("ScreenWidth")
    var screenWidth: Int = 240,

    @SerializedName("ScreenHeight")
    var screenHeight: Int = 320,

    @SerializedName("ScreenBackgroundColor")
    var screenBackgroundColor: Int = 0xD0D0D0,

    @SerializedName("ScreenScaleRatio")
    var screenScaleRatio: Int = 100,

    @SerializedName("Orientation")
    var orientation: Int = 0,

    @SerializedName("ScreenScaleToFit")
    var screenScaleToFit: Boolean = true,

    @SerializedName("ScreenKeepAspectRatio")
    var screenKeepAspectRatio: Boolean = true,

    @SerializedName("ScreenScaleType")
    var screenScaleType: Int = 1,

    @SerializedName("ScreenGravity")
    var screenGravity: Int = 1,

    @SerializedName("ScreenFilter")
    var screenFilter: Boolean = false,

    @SerializedName("ImmediateMode")
    var immediateMode: Boolean = false,

    @SerializedName("HwAcceleration")
    var hwAcceleration: Boolean = false,

    @SerializedName("GraphicsMode")
    var graphicsMode: Int = 1,

    @SerializedName("M3GForceDisableLighting")
    var m3gForceDisableLighting: Boolean = false,

    @SerializedName("Shader")
    var shader: ShaderInfo? = null,

    @SerializedName("ParallelRedrawScreen")
    var parallelRedrawScreen: Boolean = false,

    @SerializedName("ShowFps")
    var showFps: Boolean = false,

    @SerializedName("FpsLimit")
    var fpsLimit: Int = 0,

    @SerializedName("ForceFullscreen")
    var forceFullscreen: Boolean = false,

    @SerializedName("FontSizeSmall")
    var fontSizeSmall: Int = 18,

    @SerializedName("FontSizeMedium")
    var fontSizeMedium: Int = 22,

    @SerializedName("FontSizeLarge")
    var fontSizeLarge: Int = 26,

    @SerializedName("FontApplyDimensions")
    var fontApplyDimensions: Boolean = false,

    @SerializedName("FontAntiAlias")
    var fontAA: Boolean = true,

    @SerializedName("TouchInput")
    var touchInput: Boolean = true,

    @SerializedName("ShowKeyboard")
    var showKeyboard: Boolean = true,

    @SerializedName("VirtualKeyboardType")
    var vkType: Int = 3, // TYPE_NUM_ARR default in VirtualKeyboard

    @SerializedName("ButtonShape")
    var vkButtonShape: Int = SHAPE_ROUND_RECT,

    @SerializedName("VirtualKeyboardAlpha")
    var vkAlpha: Int = 64,

    @SerializedName("VirtualKeyboardForceOpacity")
    var vkForceOpacity: Boolean = false,

    @SerializedName("VirtualKeyboardFeedback")
    var vkFeedback: Boolean = false,

    @SerializedName("VirtualKeyboardDelay")
    var vkHideDelay: Int = 0,

    @SerializedName("VirtualKeyboardColorBackground")
    var vkBgColor: Int = 0xD0D0D0,

    @SerializedName("VirtualKeyboardColorBackgroundSelected")
    var vkBgColorSelected: Int = 0x000080,

    @SerializedName("VirtualKeyboardColorForeground")
    var vkFgColor: Int = 0x000080,

    @SerializedName("VirtualKeyboardColorForegroundSelected")
    var vkFgColorSelected: Int = 0xFFFFFF,

    @SerializedName("VirtualKeyboardColorOutline")
    var vkOutlineColor: Int = 0xFFFFFF,

    @SerializedName("Layout")
    var keyCodesLayout: Int = 0,

    @JsonAdapter(IntMapJsonAdapter::class)
    @SerializedName("KeyCodeMap")
    var keyCodeMap: Map<Int, Int>? = null,

    @JsonAdapter(IntMapJsonAdapter::class)
    @SerializedName("KeyMappings")
    var keyMappings: Map<Int, Int>? = null,

    @SerializedName("SoundBank")
    var soundBank: String? = null,

    @SerializedName("SystemProperties")
    var systemProperties: String = "",

    @SerializedName("DisablePause")
    var disablePause: Boolean = false,

    @Transient
    var isNew: Boolean = false,

    @Transient
    var dir: File? = null
) {
    companion object {
        const val CURRENT_VERSION = 3
        const val SHAPE_OVAL = 0
        const val SHAPE_RECT = 1
        const val SHAPE_ROUND_RECT = 2
    }
}

data class ProfileSummary(
    val name: String,
    val dir: File,
    val hasConfig: Boolean,
    val isDefault: Boolean
)
