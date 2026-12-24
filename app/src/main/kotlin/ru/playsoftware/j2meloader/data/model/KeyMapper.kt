package ru.playsoftware.j2meloader.data.model

/**
 * Port of KeyMapper.java preserving device key-code layouts and MIDP mappings.
 */
object KeyMapper {
    const val LAYOUT_DEFAULT = 0
    const val LAYOUT_SIEMENS = 1
    const val LAYOUT_MOTOROLA = 2
    const val LAYOUT_CUSTOM = 3
    const val LAYOUT_NOKIA_E62 = 4

    // Standard MIDP Canvas key codes
    const val KEY_NUM0 = 48
    const val KEY_NUM1 = 49
    const val KEY_NUM2 = 50
    const val KEY_NUM3 = 51
    const val KEY_NUM4 = 52
    const val KEY_NUM5 = 53
    const val KEY_NUM6 = 54
    const val KEY_NUM7 = 55
    const val KEY_NUM8 = 56
    const val KEY_NUM9 = 57
    const val KEY_STAR = 42
    const val KEY_POUND = 35

    const val KEY_UP = -1
    const val KEY_DOWN = -2
    const val KEY_LEFT = -3
    const val KEY_RIGHT = -4
    const val KEY_FIRE = -5
    const val KEY_SOFT_LEFT = -6
    const val KEY_SOFT_RIGHT = -7
    const val KEY_CLEAR = -8
    const val KEY_SEND = -10
    const val KEY_END = -11
    const val SE_KEY_A = -13
    const val SE_KEY_B = -14

    val LAYOUT_NAMES = listOf(
        LAYOUT_DEFAULT to "Default (Nokia / Sony Ericsson)",
        LAYOUT_SIEMENS to "Siemens",
        LAYOUT_MOTOROLA to "Motorola",
        LAYOUT_CUSTOM to "Custom",
        LAYOUT_NOKIA_E62 to "Nokia E62"
    )

    val DEFAULT_EDITABLE_KEYS = listOf(
        KEY_SOFT_LEFT to "Soft Left (LSK)",
        KEY_SOFT_RIGHT to "Soft Right (RSK)",
        KEY_UP to "Up",
        KEY_DOWN to "Down",
        KEY_LEFT to "Left",
        KEY_RIGHT to "Right",
        KEY_FIRE to "Fire / Select",
        KEY_CLEAR to "Clear (C)",
        SE_KEY_A to "Gaming A",
        SE_KEY_B to "Gaming B",
        KEY_STAR to "Star (*)",
        KEY_POUND to "Pound (#)"
    )

    fun mapKeyCode(baseKeyCode: Int, profile: ProfileModel): Int {
        return when (profile.keyCodesLayout) {
            LAYOUT_SIEMENS -> when (baseKeyCode) {
                KEY_UP -> -59
                KEY_DOWN -> -60
                KEY_LEFT -> -61
                KEY_RIGHT -> -62
                KEY_SOFT_LEFT -> -1
                KEY_SOFT_RIGHT -> -4
                else -> baseKeyCode
            }
            LAYOUT_MOTOROLA -> when (baseKeyCode) {
                KEY_UP -> -1
                KEY_DOWN -> -6
                KEY_LEFT -> -2
                KEY_RIGHT -> -5
                KEY_FIRE -> -20
                KEY_SOFT_LEFT -> -21
                KEY_SOFT_RIGHT -> -22
                else -> baseKeyCode
            }
            LAYOUT_NOKIA_E62 -> when (baseKeyCode) {
                KEY_NUM0 -> 109
                KEY_NUM1 -> 114
                KEY_NUM2 -> 116
                KEY_NUM3 -> 121
                KEY_NUM4 -> 102
                KEY_NUM5 -> 103
                KEY_NUM6 -> 104
                KEY_NUM7 -> 118
                KEY_NUM8 -> 98
                KEY_NUM9 -> 110
                KEY_STAR -> 117
                KEY_POUND -> 106
                else -> baseKeyCode
            }
            LAYOUT_CUSTOM -> profile.keyCodeMap[baseKeyCode] ?: baseKeyCode
            else -> baseKeyCode
        }
    }

    fun getKeyName(keyCode: Int): String = when (keyCode) {
        KEY_UP -> "UP"
        KEY_DOWN -> "DOWN"
        KEY_LEFT -> "LEFT"
        KEY_RIGHT -> "RIGHT"
        KEY_FIRE -> "FIRE"
        KEY_SOFT_LEFT -> "LSK"
        KEY_SOFT_RIGHT -> "RSK"
        KEY_CLEAR -> "CLR"
        KEY_SEND -> "SEND"
        KEY_END -> "END"
        SE_KEY_A -> "GAME_A"
        SE_KEY_B -> "GAME_B"
        KEY_STAR -> "*"
        KEY_POUND -> "#"
        in KEY_NUM0..KEY_NUM9 -> (keyCode - KEY_NUM0).toString()
        else -> "KEY($keyCode)"
    }
}
