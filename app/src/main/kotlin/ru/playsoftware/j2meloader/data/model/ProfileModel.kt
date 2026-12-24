package ru.playsoftware.j2meloader.data.model

import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName

/**
 * Kotlin equivalent of original ProfileModel.java preserving exact Gson JSON keys.
 */
data class ProfileModel(
    @SerializedName("Version")
    var version: Int = VERSION,

    @SerializedName("ScreenWidth")
    var screenWidth: Int = 240,

    @SerializedName("ScreenHeight")
    var screenHeight: Int = 320,

    @SerializedName("ScreenBackgroundColor")
    var screenBackgroundColor: Int = 0x111827,

    @SerializedName("ScreenScaleRatio")
    var screenScaleRatio: Int = 100,

    @SerializedName("Orientation")
    var orientation: Int = ORIENTATION_DEFAULT,

    @SerializedName("ScreenScaleToFit")
    var screenScaleToFit: Boolean = true,

    @SerializedName("ScreenKeepAspectRatio")
    var screenKeepAspectRatio: Boolean = true,

    @SerializedName("ScreenScaleType")
    var screenScaleType: Int = SCALE_FIT_ASPECT,

    @SerializedName("ScreenGravity")
    var screenGravity: Int = GRAVITY_CENTER,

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

    /** Shader of the core's ShaderInfo, kept as-is so saving from this UI does not drop it */
    @SerializedName("Shader")
    var shader: JsonElement? = null,

    @SerializedName("ParallelRedrawScreen")
    var parallelRedrawScreen: Boolean = false,

    @SerializedName("ShowFps")
    var showFps: Boolean = true,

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
    var vkType: Int = VK_TYPE_PHONE_ARROWS,

    @SerializedName("ButtonShape")
    var vkButtonShape: Int = VK_SHAPE_ROUND_RECT,

    @SerializedName("VirtualKeyboardAlpha")
    var vkAlpha: Int = 180,

    @SerializedName("VirtualKeyboardForceOpacity")
    var vkForceOpacity: Boolean = false,

    @SerializedName("VirtualKeyboardFeedback")
    var vkFeedback: Boolean = true,

    @SerializedName("VirtualKeyboardDelay")
    var vkHideDelay: Int = 0,

    @SerializedName("VirtualKeyboardColorBackground")
    var vkBgColor: Int = 0x1E293B,

    @SerializedName("VirtualKeyboardColorBackgroundSelected")
    var vkBgColorSelected: Int = 0x2563EB,

    @SerializedName("VirtualKeyboardColorForeground")
    var vkFgColor: Int = 0xE2E8F0,

    @SerializedName("VirtualKeyboardColorForegroundSelected")
    var vkFgColorSelected: Int = 0xFFFFFF,

    @SerializedName("VirtualKeyboardColorOutline")
    var vkOutlineColor: Int = 0x60A5FA,

    @SerializedName("Layout")
    var keyCodesLayout: Int = KeyMapper.LAYOUT_DEFAULT,

    @SerializedName("KeyCodeMap")
    var keyCodeMap: MutableMap<Int, Int> = mutableMapOf(),

    @SerializedName("KeyMappings")
    var keyMappings: MutableMap<Int, Int> = mutableMapOf(),

    @SerializedName("SoundBank")
    var soundBank: String? = null,

    @SerializedName("SystemProperties")
    var systemProperties: String = "",

    @SerializedName("DisablePause")
    var disablePause: Boolean = false
) {
    fun getEncoding(): String {
        val regex = Regex("microedition\\.encoding\\s*:\\s*([^\\r\\n]+)", RegexOption.IGNORE_CASE)
        return regex.find(systemProperties)?.groupValues?.get(1)?.trim() ?: "ISO-8859-1"
    }

    fun withEncoding(encoding: String): ProfileModel {
        val regex = Regex("microedition\\.encoding\\s*:[^\\r\\n]*", RegexOption.IGNORE_CASE)
        val updated = if (regex.containsMatchIn(systemProperties)) {
            regex.replace(systemProperties, "microedition.encoding: $encoding")
        } else {
            systemProperties.trimEnd() + "\nmicroedition.encoding: $encoding\n"
        }
        return copy(systemProperties = updated)
    }

    companion object {
        const val VERSION = 3

        // Values of MicroActivity
        const val ORIENTATION_DEFAULT = 0
        const val ORIENTATION_AUTO = 1
        const val ORIENTATION_PORTRAIT = 2
        const val ORIENTATION_LANDSCAPE = 3

        const val SCALE_NONE = 0
        const val SCALE_FIT_ASPECT = 1
        const val SCALE_STRETCH = 2

        // Values of Canvas.setScale
        const val GRAVITY_LEFT = 0
        const val GRAVITY_TOP = 1
        const val GRAVITY_CENTER = 2
        const val GRAVITY_RIGHT = 3
        const val GRAVITY_BOTTOM = 4

        const val VK_SHAPE_OVAL = 0
        const val VK_SHAPE_RECT = 1
        const val VK_SHAPE_ROUND_RECT = 2

        const val VK_TYPE_CUSTOM = 0
        const val VK_TYPE_PHONE = 1
        const val VK_TYPE_PHONE_ARROWS = 2
        const val VK_TYPE_NUM_ARR = 3
        const val VK_TYPE_ARR_NUM = 4
        const val VK_TYPE_NUMBERS = 5
        const val VK_TYPE_ARROWS = 6

        val SCREEN_PRESETS = listOf(
            128 to 128,
            128 to 160,
            176 to 208,
            176 to 220,
            240 to 320,
            320 to 240,
            352 to 416,
            360 to 640
        )

        val FONT_PRESETS = listOf(
            Triple("128 × 128", Triple(9, 13, 15), 128 to 128),
            Triple("128 × 160", Triple(13, 15, 20), 128 to 160),
            Triple("176 × 220", Triple(15, 18, 22), 176 to 220),
            Triple("240 × 320", Triple(18, 22, 26), 240 to 320),
            Triple("360 × 640", Triple(22, 26, 30), 360 to 640)
        )

        val CHARSETS = listOf(
            "ISO-8859-1",
            "UTF-8",
            "Windows-1251",
            "Windows-1252",
            "Shift_JIS",
            "GBK",
            "EUC-KR",
            "KOI8-R"
        )
    }
}
