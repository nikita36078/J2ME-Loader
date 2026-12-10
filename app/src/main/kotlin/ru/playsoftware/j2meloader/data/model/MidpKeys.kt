package ru.playsoftware.j2meloader.data.model

import android.view.KeyEvent

/**
 * MIDP 2.0 Canvas & Vendor key codes and default Android hardware key mappings,
 * faithfully ported from Canvas.java and KeyMapper.java.
 */
object MidpKeys {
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

    const val KEY_OPTIONS_MENU = 0
    const val SE_KEY_SPECIAL_GAMING_A = -13
    const val SE_KEY_SPECIAL_GAMING_B = -14

    const val AXIS_RIGHT_STICK_UP = -101
    const val AXIS_RIGHT_STICK_DOWN = -102
    const val AXIS_RIGHT_STICK_LEFT = -103
    const val AXIS_RIGHT_STICK_RIGHT = -104
    const val AXIS_LEFT_TRIGGER = -105
    const val AXIS_RIGHT_TRIGGER = -106

    const val LAYOUT_DEFAULT = 0
    const val LAYOUT_SIEMENS = 1
    const val LAYOUT_MOTOROLA = 2
    const val LAYOUT_CUSTOM = 3
    const val LAYOUT_NOKIA_E62 = 4

    data class KeyCodeSpec(val defaultCode: Int, val label: String)

    val editableKeyCodes = listOf(
        KeyCodeSpec(KEY_SOFT_LEFT, "Left Soft (L)"),
        KeyCodeSpec(KEY_SOFT_RIGHT, "Right Soft (R)"),
        KeyCodeSpec(KEY_UP, "Up"),
        KeyCodeSpec(KEY_DOWN, "Down"),
        KeyCodeSpec(KEY_LEFT, "Left"),
        KeyCodeSpec(KEY_RIGHT, "Right"),
        KeyCodeSpec(KEY_FIRE, "Fire / Select (F)"),
        KeyCodeSpec(KEY_SEND, "Call / D"),
        KeyCodeSpec(KEY_END, "End / C"),
        KeyCodeSpec(KEY_NUM1, "1"),
        KeyCodeSpec(KEY_NUM2, "2"),
        KeyCodeSpec(KEY_NUM3, "3"),
        KeyCodeSpec(KEY_NUM4, "4"),
        KeyCodeSpec(KEY_NUM5, "5"),
        KeyCodeSpec(KEY_NUM6, "6"),
        KeyCodeSpec(KEY_NUM7, "7"),
        KeyCodeSpec(KEY_NUM8, "8"),
        KeyCodeSpec(KEY_NUM9, "9"),
        KeyCodeSpec(KEY_NUM0, "0"),
        KeyCodeSpec(KEY_STAR, "*"),
        KeyCodeSpec(KEY_POUND, "#")
    )

    val mapperButtons = listOf(
        KeyCodeSpec(KEY_SOFT_LEFT, "L"),
        KeyCodeSpec(KEY_SOFT_RIGHT, "R"),
        KeyCodeSpec(KEY_SEND, "D"),
        KeyCodeSpec(KEY_END, "C"),
        KeyCodeSpec(KEY_UP, "Up"),
        KeyCodeSpec(KEY_DOWN, "Down"),
        KeyCodeSpec(KEY_LEFT, "Left"),
        KeyCodeSpec(KEY_RIGHT, "Right"),
        KeyCodeSpec(KEY_FIRE, "F"),
        KeyCodeSpec(KEY_NUM1, "1"),
        KeyCodeSpec(KEY_NUM2, "2"),
        KeyCodeSpec(KEY_NUM3, "3"),
        KeyCodeSpec(KEY_NUM4, "4"),
        KeyCodeSpec(KEY_NUM5, "5"),
        KeyCodeSpec(KEY_NUM6, "6"),
        KeyCodeSpec(KEY_NUM7, "7"),
        KeyCodeSpec(KEY_NUM8, "8"),
        KeyCodeSpec(KEY_NUM9, "9"),
        KeyCodeSpec(KEY_NUM0, "0"),
        KeyCodeSpec(KEY_STAR, "*"),
        KeyCodeSpec(KEY_POUND, "#"),
        KeyCodeSpec(SE_KEY_SPECIAL_GAMING_A, "A"),
        KeyCodeSpec(SE_KEY_SPECIAL_GAMING_B, "B"),
        KeyCodeSpec(KEY_OPTIONS_MENU, "Menu")
    )

    fun defaultAndroidKeyMap(): LinkedHashMap<Int, Int> = linkedMapOf(
        KeyEvent.KEYCODE_SOFT_LEFT to KEY_SOFT_LEFT,
        KeyEvent.KEYCODE_SOFT_RIGHT to KEY_SOFT_RIGHT,
        KeyEvent.KEYCODE_BACK to KEY_OPTIONS_MENU,
        KeyEvent.KEYCODE_CALL to KEY_SEND,
        KeyEvent.KEYCODE_ENDCALL to KEY_END,
        KeyEvent.KEYCODE_0 to KEY_NUM0,
        KeyEvent.KEYCODE_1 to KEY_NUM1,
        KeyEvent.KEYCODE_2 to KEY_NUM2,
        KeyEvent.KEYCODE_3 to KEY_NUM3,
        KeyEvent.KEYCODE_4 to KEY_NUM4,
        KeyEvent.KEYCODE_5 to KEY_NUM5,
        KeyEvent.KEYCODE_6 to KEY_NUM6,
        KeyEvent.KEYCODE_7 to KEY_NUM7,
        KeyEvent.KEYCODE_8 to KEY_NUM8,
        KeyEvent.KEYCODE_9 to KEY_NUM9,
        KeyEvent.KEYCODE_STAR to KEY_STAR,
        KeyEvent.KEYCODE_POUND to KEY_POUND,
        KeyEvent.KEYCODE_DPAD_UP to KEY_UP,
        KeyEvent.KEYCODE_DPAD_DOWN to KEY_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT to KEY_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT to KEY_RIGHT,
        KeyEvent.KEYCODE_ENTER to KEY_FIRE,
        KeyEvent.KEYCODE_DEL to KEY_CLEAR
    )

    fun androidKeyName(keyCode: Int): String = when (keyCode) {
        AXIS_RIGHT_STICK_UP -> "RIGHT_STICK_UP"
        AXIS_RIGHT_STICK_DOWN -> "RIGHT_STICK_DOWN"
        AXIS_RIGHT_STICK_LEFT -> "RIGHT_STICK_LEFT"
        AXIS_RIGHT_STICK_RIGHT -> "RIGHT_STICK_RIGHT"
        AXIS_LEFT_TRIGGER -> "LEFT_TRIGGER"
        AXIS_RIGHT_TRIGGER -> "RIGHT_TRIGGER"
        else -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
    }

    fun resolveEffectiveKeyCode(midpCode: Int, layoutType: Int, customMap: Map<Int, Int>?): Int {
        return when (layoutType) {
            LAYOUT_SIEMENS -> when (midpCode) {
                KEY_UP -> -59
                KEY_DOWN -> -60
                KEY_LEFT -> -61
                KEY_RIGHT -> -62
                KEY_SOFT_LEFT -> -1
                KEY_SOFT_RIGHT -> -4
                else -> midpCode
            }
            LAYOUT_MOTOROLA -> when (midpCode) {
                KEY_UP -> -1
                KEY_DOWN -> -6
                KEY_LEFT -> -2
                KEY_RIGHT -> -5
                KEY_FIRE -> -20
                KEY_SOFT_LEFT -> -21
                KEY_SOFT_RIGHT -> -22
                else -> midpCode
            }
            LAYOUT_NOKIA_E62 -> when (midpCode) {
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
                else -> midpCode
            }
            LAYOUT_CUSTOM -> customMap?.get(midpCode) ?: midpCode
            else -> midpCode
        }
    }
}
