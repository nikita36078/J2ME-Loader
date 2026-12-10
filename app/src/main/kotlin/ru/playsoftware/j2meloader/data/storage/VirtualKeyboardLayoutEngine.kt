package ru.playsoftware.j2meloader.data.storage

import android.graphics.PointF
import android.graphics.RectF
import ru.playsoftware.j2meloader.data.model.MidpKeys
import ru.playsoftware.j2meloader.data.model.ProfileModel
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.min

/**
 * Kotlin port of VirtualKeyboard.java + RectSnap.java layout engine and binary VirtualKeyboardLayout
 * persistence (0x564B4C00 v3), supporting all 7 layout presets, key snapping, group scaling, and visibility.
 */
object RectSnap {
    const val NO_SNAP = 0
    const val EXT_NORTH = 1 shl 0
    const val EXT_SOUTH = 1 shl 1
    const val EXT_WEST = 1 shl 2
    const val EXT_EAST = 1 shl 3
    const val INT_NORTH = 1 shl 4
    const val INT_SOUTH = 1 shl 5
    const val INT_WEST = 1 shl 6
    const val INT_EAST = 1 shl 7

    const val EXT_NORTHWEST = EXT_NORTH or EXT_WEST
    const val EXT_NORTHEAST = EXT_NORTH or EXT_EAST
    const val EXT_SOUTHWEST = EXT_SOUTH or EXT_WEST
    const val EXT_SOUTHEAST = EXT_SOUTH or EXT_EAST
    const val INT_NORTHWEST = INT_NORTH or INT_WEST
    const val INT_NORTHEAST = INT_NORTH or INT_EAST
    const val INT_SOUTHWEST = INT_SOUTH or INT_WEST
    const val INT_SOUTHEAST = INT_SOUTH or INT_EAST

    private val snapModes = intArrayOf(
        EXT_NORTHWEST, EXT_NORTHEAST, EXT_SOUTHWEST, EXT_SOUTHEAST,
        EXT_NORTH, EXT_SOUTH, EXT_WEST, EXT_EAST
    )

    fun snap(rect: RectF, origin: RectF, mode: Int, offset: PointF) {
        val w = rect.width()
        val h = rect.height()
        when {
            (mode and EXT_NORTH) != 0 -> {
                rect.bottom = origin.top
                rect.top = rect.bottom - h
            }
            (mode and EXT_SOUTH) != 0 -> {
                rect.top = origin.bottom
                rect.bottom = rect.top + h
            }
            (mode and INT_NORTH) != 0 -> {
                rect.top = origin.top
                rect.bottom = rect.top + h
            }
            (mode and INT_SOUTH) != 0 -> {
                rect.bottom = origin.bottom
                rect.top = rect.bottom - h
            }
            else -> {
                rect.top = origin.centerY() - h / 2f
                rect.bottom = rect.top + h
            }
        }
        when {
            (mode and EXT_WEST) != 0 -> {
                rect.right = origin.left
                rect.left = rect.right - w
            }
            (mode and EXT_EAST) != 0 -> {
                rect.left = origin.right
                rect.right = rect.left + w
            }
            (mode and INT_WEST) != 0 -> {
                rect.left = origin.left
                rect.right = rect.left + w
            }
            (mode and INT_EAST) != 0 -> {
                rect.right = origin.right
                rect.left = rect.right - w
            }
            else -> {
                rect.left = origin.centerX() - w / 2f
                rect.right = rect.left + w
            }
        }
        rect.offset(offset.x, offset.y)
    }

    fun getScreenSnap(rect: RectF, screen: RectF, offset: PointF): Int {
        var mode = NO_SNAP
        val cx = rect.centerX()
        val cy = rect.centerY()
        if (cy < screen.centerY()) {
            mode = mode or INT_NORTH
            offset.y = rect.top - screen.top
        } else {
            mode = mode or INT_SOUTH
            offset.y = rect.bottom - screen.bottom
        }
        if (cx < screen.centerX()) {
            mode = mode or INT_WEST
            offset.x = rect.left - screen.left
        } else {
            mode = mode or INT_EAST
            offset.x = rect.right - screen.right
        }
        return mode
    }

    fun findNeighborSnap(rect: RectF, origin: RectF, radius: Float): Int {
        val probe = RectF(rect)
        val zero = PointF(0f, 0f)
        for (mode in snapModes) {
            snap(probe, origin, mode, zero)
            if (abs(rect.left - probe.left) <= radius && abs(rect.top - probe.top) <= radius) {
                return mode
            }
        }
        return NO_SNAP
    }
}

class VirtualKeyState(
    val index: Int,
    val keyCode: Int,
    val secondKeyCode: Int = 0,
    val label: String,
    val hash: Int = if (secondKeyCode == 0) 31 * (31 + keyCode) else 31 * (31 + keyCode) + secondKeyCode,
    var snapOrigin: Int = SCREEN,
    var snapMode: Int = RectSnap.INT_SOUTH,
    val snapOffset: PointF = PointF(0f, 0f),
    var snapValid: Boolean = false,
    var visible: Boolean = true,
    var selected: Boolean = false,
    var opaque: Boolean = true,
    val rect: RectF = RectF()
) {
    companion object {
        const val SCREEN = -1
    }
}

class VirtualKeyboardLayoutEngine(private val profile: ProfileModel) {
    companion object {
        private const val LAYOUT_SIGNATURE = 0x564B4C00
        private const val LAYOUT_VERSION = 3
        private const val LAYOUT_EOF = -1
        private const val LAYOUT_KEYS = 0
        private const val LAYOUT_SCALES = 1
        private const val LAYOUT_TYPE = 3

        const val TYPE_CUSTOM = 0
        const val TYPE_PHONE = 1
        const val TYPE_PHONE_ARROWS = 2
        const val TYPE_NUM_ARR = 3
        const val TYPE_ARR_NUM = 4
        const val TYPE_NUMBERS = 5
        const val TYPE_ARROWS = 6

        val LAYOUT_NAMES = listOf(
            "Custom",
            "Phone",
            "Phone + Arrows",
            "Numbers + Arrows",
            "Arrows + Numbers",
            "Numbers Only",
            "Arrows Only"
        )

        const val KEY_NUM1 = 0
        const val KEY_NUM2 = 1
        const val KEY_NUM3 = 2
        const val KEY_NUM4 = 3
        const val KEY_NUM5 = 4
        const val KEY_NUM6 = 5
        const val KEY_NUM7 = 6
        const val KEY_NUM8 = 7
        const val KEY_NUM9 = 8
        const val KEY_NUM0 = 9
        const val KEY_STAR = 10
        const val KEY_POUND = 11
        const val KEY_SOFT_LEFT = 12
        const val KEY_SOFT_RIGHT = 13
        const val KEY_D = 14
        const val KEY_C = 15
        const val KEY_UP_LEFT = 16
        const val KEY_UP = 17
        const val KEY_UP_RIGHT = 18
        const val KEY_LEFT = 19
        const val KEY_RIGHT = 20
        const val KEY_DOWN_LEFT = 21
        const val KEY_DOWN = 22
        const val KEY_DOWN_RIGHT = 23
        const val KEY_FIRE = 24
        const val KEY_A = 25
        const val KEY_B = 26
        const val KEY_MENU = 27
        const val KEYBOARD_SIZE = 28

        val KEY_SCALE_GROUPS = arrayOf(
            intArrayOf(KEY_UP_LEFT, KEY_UP, KEY_UP_RIGHT, KEY_LEFT, KEY_RIGHT, KEY_DOWN_LEFT, KEY_DOWN, KEY_DOWN_RIGHT),
            intArrayOf(KEY_SOFT_LEFT, KEY_SOFT_RIGHT),
            intArrayOf(KEY_A, KEY_B, KEY_C, KEY_D),
            intArrayOf(KEY_NUM1, KEY_NUM2, KEY_NUM3, KEY_NUM4, KEY_NUM5, KEY_NUM6, KEY_NUM7, KEY_NUM8, KEY_NUM9, KEY_NUM0, KEY_STAR, KEY_POUND),
            intArrayOf(KEY_FIRE),
            intArrayOf(KEY_MENU)
        )
    }

    val keyScales = FloatArray(12) { 1f }
    val keys: List<VirtualKeyState> = buildList {
        for (i in 0 until 9) {
            add(VirtualKeyState(i, MidpKeys.KEY_NUM1 + i, label = "${i + 1}"))
        }
        add(VirtualKeyState(KEY_NUM0, MidpKeys.KEY_NUM0, label = "0"))
        add(VirtualKeyState(KEY_STAR, MidpKeys.KEY_STAR, label = "*"))
        add(VirtualKeyState(KEY_POUND, MidpKeys.KEY_POUND, label = "#"))
        add(VirtualKeyState(KEY_SOFT_LEFT, MidpKeys.KEY_SOFT_LEFT, label = "L"))
        add(VirtualKeyState(KEY_SOFT_RIGHT, MidpKeys.KEY_SOFT_RIGHT, label = "R"))
        add(VirtualKeyState(KEY_D, MidpKeys.KEY_SEND, label = "D"))
        add(VirtualKeyState(KEY_C, MidpKeys.KEY_END, label = "C"))
        add(VirtualKeyState(KEY_UP_LEFT, MidpKeys.KEY_UP, MidpKeys.KEY_LEFT, label = "\u2196"))
        add(VirtualKeyState(KEY_UP, MidpKeys.KEY_UP, label = "\u2191"))
        add(VirtualKeyState(KEY_UP_RIGHT, MidpKeys.KEY_UP, MidpKeys.KEY_RIGHT, label = "\u2197"))
        add(VirtualKeyState(KEY_LEFT, MidpKeys.KEY_LEFT, label = "\u2190"))
        add(VirtualKeyState(KEY_RIGHT, MidpKeys.KEY_RIGHT, label = "\u2192"))
        add(VirtualKeyState(KEY_DOWN_LEFT, MidpKeys.KEY_DOWN, MidpKeys.KEY_LEFT, label = "\u2199"))
        add(VirtualKeyState(KEY_DOWN, MidpKeys.KEY_DOWN, label = "\u2193"))
        add(VirtualKeyState(KEY_DOWN_RIGHT, MidpKeys.KEY_DOWN, MidpKeys.KEY_RIGHT, label = "\u2198"))
        add(VirtualKeyState(KEY_FIRE, MidpKeys.KEY_FIRE, label = "F"))
        add(VirtualKeyState(KEY_A, MidpKeys.SE_KEY_SPECIAL_GAMING_A, label = "A"))
        add(VirtualKeyState(KEY_B, MidpKeys.SE_KEY_SPECIAL_GAMING_B, label = "B"))
        add(VirtualKeyState(KEY_MENU, MidpKeys.KEY_OPTIONS_MENU, label = "M"))
    }

    var layoutVariant: Int = TYPE_NUM_ARR
        private set

    private val saveFile: File? = profile.dir?.let { File(it, WorkDirManager.MIDLET_KEY_LAYOUT_FILE) }

    init {
        val savedType = readLayoutType()
        layoutVariant = if (savedType != -1) savedType else {
            if (profile.vkType == TYPE_CUSTOM) TYPE_NUM_ARR else profile.vkType
        }
        resetLayout(layoutVariant)
        if (layoutVariant == TYPE_CUSTOM) {
            runCatching { readCustomLayout() }.onFailure {
                layoutVariant = TYPE_NUM_ARR
                resetLayout(TYPE_NUM_ARR)
            }
        }
    }

    fun isPhone(): Boolean = layoutVariant == TYPE_PHONE || layoutVariant == TYPE_PHONE_ARROWS

    fun setLayout(variant: Int) {
        layoutVariant = variant
        resetLayout(variant)
        if (variant == TYPE_CUSTOM) {
            runCatching { readCustomLayout() }.onFailure { resetLayout(TYPE_NUM_ARR) }
        }
        saveLayout()
    }

    fun resetToPreset(variant: Int) {
        layoutVariant = variant
        resetLayout(variant)
        saveLayout()
    }

    fun computeLayout(width: Float, height: Float, virtualScreen: RectF = RectF()) {
        if (width <= 0f || height <= 0f) return
        val screen = RectF(0f, 0f, width, height)
        val minDim = min(width, height)
        val maxDim = maxOf(width, height)
        val landscape = width > height
        val nonWide = maxDim / minDim < 2f
        val baseKeySize = when {
            isPhone() -> minDim / 6.0f
            nonWide || landscape -> maxDim / 12f
            else -> minDim / 6.5f
        }

        for (group in KEY_SCALE_GROUPS.indices) {
            val w = baseKeySize * keyScales[group * 2]
            val h = baseKeySize * keyScales[group * 2 + 1]
            for (keyIdx in KEY_SCALE_GROUPS[group]) {
                val k = keys[keyIdx]
                k.rect.right = k.rect.left + w
                k.rect.bottom = k.rect.top + h
                k.snapValid = false
            }
        }

        val visited = BooleanArray(KEYBOARD_SIZE)
        for (i in keys.indices) {
            snapKeyRecursive(i, screen, visited)
            val k = keys[i]
            k.opaque = !(!isPhone() && RectF.intersects(k.rect, virtualScreen)) || profile.vkForceOpacity
        }
    }

    private fun snapKeyRecursive(idx: Int, screen: RectF, visited: BooleanArray) {
        val k = keys[idx]
        if (k.snapValid || visited[idx]) return
        visited[idx] = true
        if (k.snapOrigin == VirtualKeyState.SCREEN || k.snapOrigin !in keys.indices) {
            RectSnap.snap(k.rect, screen, k.snapMode, k.snapOffset)
        } else {
            val originKey = keys[k.snapOrigin]
            if (!originKey.snapValid) snapKeyRecursive(k.snapOrigin, screen, visited)
            RectSnap.snap(k.rect, originKey.rect, k.snapMode, k.snapOffset)
        }
        k.snapValid = true
    }

    fun moveKey(keyIndex: Int, newLeft: Float, newTop: Float, screen: RectF) {
        val k = keys[keyIndex]
        val w = k.rect.width()
        val h = k.rect.height()
        k.rect.set(newLeft, newTop, newLeft + w, newTop + h)
        val snapRadius = (min(screen.width(), screen.height()) / 6f) * 0.25f

        var matched = false
        for (i in keys.indices) {
            if (i == keyIndex || !keys[i].visible) continue
            val mode = RectSnap.findNeighborSnap(k.rect, keys[i].rect, snapRadius)
            if (mode != RectSnap.NO_SNAP && !wouldLoop(keyIndex, i)) {
                k.snapOrigin = i
                k.snapMode = mode
                k.snapOffset.set(0f, 0f)
                matched = true
                break
            }
        }
        if (!matched) {
            k.snapOrigin = VirtualKeyState.SCREEN
            k.snapMode = RectSnap.getScreenSnap(k.rect, screen, k.snapOffset)
            if (abs(k.snapOffset.x) <= snapRadius) k.snapOffset.x = 0f
            if (abs(k.snapOffset.y) <= snapRadius) k.snapOffset.y = 0f
        }
        layoutVariant = TYPE_CUSTOM
        computeLayout(screen.width(), screen.height())
    }

    private fun wouldLoop(target: Int, origin: Int): Boolean {
        var cur = origin
        repeat(KEYBOARD_SIZE) {
            if (cur == target) return true
            val next = keys.getOrNull(cur)?.snapOrigin ?: return false
            if (next == VirtualKeyState.SCREEN) return false
            cur = next
        }
        return true
    }

    fun findGroupForKey(keyIndex: Int): Int {
        return KEY_SCALE_GROUPS.indexOfFirst { keyIndex in it }
    }

    fun scaleGroup(groupIndex: Int, scaleX: Float, scaleY: Float, screenWidth: Float, screenHeight: Float) {
        if (groupIndex !in KEY_SCALE_GROUPS.indices) return
        keyScales[groupIndex * 2] = scaleX.coerceIn(0.45f, 3.0f)
        keyScales[groupIndex * 2 + 1] = scaleY.coerceIn(0.45f, 3.0f)
        layoutVariant = TYPE_CUSTOM
        computeLayout(screenWidth, screenHeight)
    }

    private fun setSnap(key: Int, origin: Int, mode: Int, visible: Boolean) {
        val k = keys[key]
        k.snapOrigin = origin
        k.snapMode = mode
        k.snapOffset.set(0f, 0f)
        k.snapValid = false
        k.visible = visible
    }

    private fun resetLayout(variant: Int) {
        when (variant) {
            TYPE_PHONE -> {
                for (i in keyScales.indices step 2) {
                    keyScales[i] = 2.0f
                    keyScales[i + 1] = 0.75f
                }
                setSnap(KEY_NUM0, VirtualKeyState.SCREEN, RectSnap.INT_SOUTH, true)
                setSnap(KEY_STAR, KEY_NUM0, RectSnap.EXT_WEST, true)
                setSnap(KEY_POUND, KEY_NUM0, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM7, KEY_STAR, RectSnap.EXT_NORTH, true)
                setSnap(KEY_NUM8, KEY_NUM7, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM9, KEY_NUM8, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM4, KEY_NUM7, RectSnap.EXT_NORTH, true)
                setSnap(KEY_NUM5, KEY_NUM4, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM6, KEY_NUM5, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM1, KEY_NUM4, RectSnap.EXT_NORTH, true)
                setSnap(KEY_NUM2, KEY_NUM1, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM3, KEY_NUM2, RectSnap.EXT_EAST, true)
                setSnap(KEY_SOFT_LEFT, KEY_NUM1, RectSnap.EXT_NORTH, true)
                setSnap(KEY_FIRE, KEY_NUM2, RectSnap.EXT_NORTH, true)
                setSnap(KEY_SOFT_RIGHT, KEY_NUM3, RectSnap.EXT_NORTH, true)

                setSnap(KEY_A, VirtualKeyState.SCREEN, RectSnap.INT_NORTHWEST, false)
                setSnap(KEY_B, VirtualKeyState.SCREEN, RectSnap.INT_NORTHEAST, false)
                setSnap(KEY_C, KEY_A, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_D, KEY_B, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_UP_LEFT, KEY_C, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_UP, KEY_C, RectSnap.EXT_SOUTHEAST, false)
                setSnap(KEY_UP_RIGHT, KEY_D, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_LEFT, KEY_UP_LEFT, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_MENU, KEY_UP, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_RIGHT, KEY_UP_RIGHT, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_DOWN_LEFT, KEY_LEFT, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_DOWN, KEY_MENU, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_DOWN_RIGHT, KEY_RIGHT, RectSnap.EXT_SOUTH, false)
            }
            TYPE_PHONE_ARROWS -> {
                for (i in keyScales.indices step 2) {
                    keyScales[i] = 2.0f
                    keyScales[i + 1] = 0.75f
                }
                setSnap(KEY_NUM0, VirtualKeyState.SCREEN, RectSnap.INT_SOUTH, true)
                setSnap(KEY_STAR, KEY_NUM0, RectSnap.EXT_WEST, true)
                setSnap(KEY_POUND, KEY_NUM0, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM7, KEY_STAR, RectSnap.EXT_NORTH, true)
                setSnap(KEY_DOWN, KEY_NUM7, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM9, KEY_DOWN, RectSnap.EXT_EAST, true)
                setSnap(KEY_LEFT, KEY_NUM7, RectSnap.EXT_NORTH, true)
                setSnap(KEY_FIRE, KEY_LEFT, RectSnap.EXT_EAST, true)
                setSnap(KEY_RIGHT, KEY_FIRE, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM1, KEY_LEFT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_UP, KEY_NUM1, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM3, KEY_UP, RectSnap.EXT_EAST, true)
                setSnap(KEY_SOFT_LEFT, KEY_NUM1, RectSnap.EXT_NORTH, true)
                setSnap(KEY_MENU, KEY_UP, RectSnap.EXT_NORTH, true)
                setSnap(KEY_SOFT_RIGHT, KEY_NUM3, RectSnap.EXT_NORTH, true)

                setSnap(KEY_A, VirtualKeyState.SCREEN, RectSnap.INT_NORTHWEST, false)
                setSnap(KEY_B, VirtualKeyState.SCREEN, RectSnap.INT_NORTHEAST, false)
                setSnap(KEY_C, KEY_A, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_D, KEY_B, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_UP_LEFT, KEY_C, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_NUM2, KEY_C, RectSnap.EXT_SOUTHEAST, false)
                setSnap(KEY_UP_RIGHT, KEY_D, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_NUM4, KEY_UP_LEFT, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_NUM5, KEY_NUM2, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_NUM6, KEY_UP_RIGHT, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_DOWN_LEFT, KEY_NUM4, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_DOWN_RIGHT, KEY_NUM6, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_NUM8, KEY_NUM5, RectSnap.EXT_SOUTH, false)
            }
            TYPE_ARR_NUM -> {
                keyScales.fill(1.0f)
                setSnap(KEY_DOWN_LEFT, VirtualKeyState.SCREEN, RectSnap.INT_SOUTHWEST, true)
                setSnap(KEY_DOWN, KEY_DOWN_LEFT, RectSnap.EXT_EAST, true)
                setSnap(KEY_DOWN_RIGHT, KEY_DOWN, RectSnap.EXT_EAST, true)
                setSnap(KEY_LEFT, KEY_DOWN_LEFT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_RIGHT, KEY_DOWN_RIGHT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_UP_RIGHT, KEY_RIGHT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_UP, KEY_UP_RIGHT, RectSnap.EXT_WEST, true)
                setSnap(KEY_UP_LEFT, KEY_UP, RectSnap.EXT_WEST, true)
                setSnap(KEY_FIRE, KEY_DOWN_RIGHT, RectSnap.EXT_NORTHWEST, true)
                setSnap(KEY_SOFT_LEFT, KEY_UP_LEFT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_SOFT_RIGHT, KEY_UP_RIGHT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_POUND, VirtualKeyState.SCREEN, RectSnap.INT_SOUTHEAST, true)
                setSnap(KEY_NUM0, KEY_POUND, RectSnap.EXT_WEST, true)
                setSnap(KEY_STAR, KEY_NUM0, RectSnap.EXT_WEST, true)
                setSnap(KEY_NUM7, KEY_STAR, RectSnap.EXT_NORTH, true)
                setSnap(KEY_NUM8, KEY_NUM7, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM9, KEY_NUM8, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM4, KEY_NUM7, RectSnap.EXT_NORTH, true)
                setSnap(KEY_NUM5, KEY_NUM4, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM6, KEY_NUM5, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM1, KEY_NUM4, RectSnap.EXT_NORTH, true)
                setSnap(KEY_NUM2, KEY_NUM1, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM3, KEY_NUM2, RectSnap.EXT_EAST, true)

                setSnap(KEY_D, KEY_NUM1, RectSnap.EXT_NORTH, false)
                setSnap(KEY_C, KEY_NUM3, RectSnap.EXT_NORTH, false)
                setSnap(KEY_A, VirtualKeyState.SCREEN, RectSnap.INT_NORTHWEST, false)
                setSnap(KEY_B, VirtualKeyState.SCREEN, RectSnap.INT_NORTHEAST, false)
                setSnap(KEY_MENU, KEY_UP, RectSnap.EXT_NORTH, false)
            }
            TYPE_NUMBERS -> {
                keyScales.fill(1.0f)
                setSnap(KEY_NUM0, VirtualKeyState.SCREEN, RectSnap.INT_SOUTH, true)
                setSnap(KEY_STAR, KEY_NUM0, RectSnap.EXT_WEST, true)
                setSnap(KEY_POUND, KEY_NUM0, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM7, KEY_STAR, RectSnap.EXT_NORTH, true)
                setSnap(KEY_NUM8, KEY_NUM7, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM9, KEY_NUM8, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM4, KEY_NUM7, RectSnap.EXT_NORTH, true)
                setSnap(KEY_NUM5, KEY_NUM4, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM6, KEY_NUM5, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM1, KEY_NUM4, RectSnap.EXT_NORTH, true)
                setSnap(KEY_NUM2, KEY_NUM1, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM3, KEY_NUM2, RectSnap.EXT_EAST, true)
                setSnap(KEY_SOFT_LEFT, KEY_NUM1, RectSnap.EXT_WEST, true)
                setSnap(KEY_SOFT_RIGHT, KEY_NUM3, RectSnap.EXT_EAST, true)

                setSnap(KEY_UP, VirtualKeyState.SCREEN, RectSnap.INT_NORTH, false)
                setSnap(KEY_UP_LEFT, KEY_UP, RectSnap.EXT_WEST, false)
                setSnap(KEY_UP_RIGHT, KEY_UP, RectSnap.EXT_EAST, false)
                setSnap(KEY_FIRE, KEY_UP, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_LEFT, KEY_UP_LEFT, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_RIGHT, KEY_UP_RIGHT, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_DOWN_LEFT, KEY_LEFT, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_DOWN_RIGHT, KEY_RIGHT, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_DOWN, KEY_DOWN_LEFT, RectSnap.EXT_EAST, false)
                setSnap(KEY_A, KEY_NUM4, RectSnap.EXT_WEST, false)
                setSnap(KEY_B, KEY_NUM6, RectSnap.EXT_EAST, false)
                setSnap(KEY_C, KEY_NUM7, RectSnap.EXT_WEST, false)
                setSnap(KEY_D, KEY_NUM9, RectSnap.EXT_EAST, false)
                setSnap(KEY_MENU, VirtualKeyState.SCREEN, RectSnap.INT_NORTHEAST, false)
            }
            TYPE_ARROWS -> {
                keyScales.fill(1.0f)
                setSnap(KEY_DOWN, VirtualKeyState.SCREEN, RectSnap.INT_SOUTH, true)
                setSnap(KEY_DOWN_RIGHT, KEY_DOWN, RectSnap.EXT_EAST, true)
                setSnap(KEY_DOWN_LEFT, KEY_DOWN, RectSnap.EXT_WEST, true)
                setSnap(KEY_LEFT, KEY_DOWN_LEFT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_RIGHT, KEY_DOWN_RIGHT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_UP_RIGHT, KEY_RIGHT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_UP, KEY_UP_RIGHT, RectSnap.EXT_WEST, true)
                setSnap(KEY_UP_LEFT, KEY_UP, RectSnap.EXT_WEST, true)
                setSnap(KEY_FIRE, KEY_DOWN_RIGHT, RectSnap.EXT_NORTHWEST, true)
                setSnap(KEY_SOFT_LEFT, KEY_UP_LEFT, RectSnap.EXT_WEST, true)
                setSnap(KEY_SOFT_RIGHT, KEY_UP_RIGHT, RectSnap.EXT_EAST, true)

                setSnap(KEY_NUM1, KEY_NUM2, RectSnap.EXT_WEST, false)
                setSnap(KEY_NUM2, VirtualKeyState.SCREEN, RectSnap.INT_NORTH, false)
                setSnap(KEY_NUM3, KEY_NUM2, RectSnap.EXT_EAST, false)
                setSnap(KEY_NUM4, KEY_NUM1, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_NUM5, KEY_NUM2, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_NUM6, KEY_NUM3, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_NUM7, KEY_NUM4, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_NUM8, KEY_NUM5, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_NUM9, KEY_NUM6, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_STAR, KEY_NUM7, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_NUM0, KEY_NUM8, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_POUND, KEY_NUM9, RectSnap.EXT_SOUTH, false)
                setSnap(KEY_A, KEY_LEFT, RectSnap.EXT_WEST, false)
                setSnap(KEY_B, KEY_RIGHT, RectSnap.EXT_EAST, false)
                setSnap(KEY_C, KEY_DOWN_LEFT, RectSnap.EXT_WEST, false)
                setSnap(KEY_D, KEY_DOWN_RIGHT, RectSnap.EXT_EAST, false)
                setSnap(KEY_MENU, VirtualKeyState.SCREEN, RectSnap.INT_NORTHEAST, false)
            }
            else -> {
                keyScales.fill(1.0f)
                setSnap(KEY_DOWN_RIGHT, VirtualKeyState.SCREEN, RectSnap.INT_SOUTHEAST, true)
                setSnap(KEY_DOWN, KEY_DOWN_RIGHT, RectSnap.EXT_WEST, true)
                setSnap(KEY_DOWN_LEFT, KEY_DOWN, RectSnap.EXT_WEST, true)
                setSnap(KEY_LEFT, KEY_DOWN_LEFT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_RIGHT, KEY_DOWN_RIGHT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_UP_RIGHT, KEY_RIGHT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_UP, KEY_UP_RIGHT, RectSnap.EXT_WEST, true)
                setSnap(KEY_UP_LEFT, KEY_UP, RectSnap.EXT_WEST, true)
                setSnap(KEY_FIRE, KEY_DOWN_RIGHT, RectSnap.EXT_NORTHWEST, true)
                setSnap(KEY_SOFT_LEFT, KEY_UP_LEFT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_SOFT_RIGHT, KEY_UP_RIGHT, RectSnap.EXT_NORTH, true)
                setSnap(KEY_STAR, VirtualKeyState.SCREEN, RectSnap.INT_SOUTHWEST, true)
                setSnap(KEY_NUM0, KEY_STAR, RectSnap.EXT_EAST, true)
                setSnap(KEY_POUND, KEY_NUM0, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM7, KEY_STAR, RectSnap.EXT_NORTH, true)
                setSnap(KEY_NUM8, KEY_NUM7, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM9, KEY_NUM8, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM4, KEY_NUM7, RectSnap.EXT_NORTH, true)
                setSnap(KEY_NUM5, KEY_NUM4, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM6, KEY_NUM5, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM1, KEY_NUM4, RectSnap.EXT_NORTH, true)
                setSnap(KEY_NUM2, KEY_NUM1, RectSnap.EXT_EAST, true)
                setSnap(KEY_NUM3, KEY_NUM2, RectSnap.EXT_EAST, true)

                setSnap(KEY_D, KEY_NUM1, RectSnap.EXT_NORTH, false)
                setSnap(KEY_C, KEY_NUM3, RectSnap.EXT_NORTH, false)
                setSnap(KEY_A, VirtualKeyState.SCREEN, RectSnap.INT_NORTHWEST, false)
                setSnap(KEY_B, VirtualKeyState.SCREEN, RectSnap.INT_NORTHEAST, false)
                setSnap(KEY_MENU, KEY_UP, RectSnap.EXT_NORTH, false)
            }
        }
    }

    fun saveLayout() {
        val file = saveFile ?: return
        file.parentFile?.mkdirs()
        runCatching {
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(0)
                raf.writeInt(LAYOUT_SIGNATURE)
                raf.writeInt(LAYOUT_VERSION)
                raf.writeInt(LAYOUT_TYPE)
                raf.writeInt(1)
                raf.write(layoutVariant)
                if (layoutVariant == TYPE_CUSTOM) {
                    raf.writeInt(LAYOUT_KEYS)
                    raf.writeInt(keys.size * 21 + 4)
                    raf.writeInt(keys.size)
                    for (k in keys) {
                        raf.writeInt(k.hash)
                        raf.writeBoolean(k.visible)
                        raf.writeInt(k.snapOrigin)
                        raf.writeInt(k.snapMode)
                        raf.writeFloat(k.snapOffset.x)
                        raf.writeFloat(k.snapOffset.y)
                    }
                    raf.writeInt(LAYOUT_SCALES)
                    raf.writeInt(keyScales.size * 4 + 4)
                    raf.writeInt(keyScales.size)
                    for (s in keyScales) raf.writeFloat(s)
                }
                raf.writeInt(LAYOUT_EOF)
                raf.writeInt(0)
                raf.setLength(raf.filePointer)
            }
        }
    }

    private fun readLayoutType(): Int {
        val file = saveFile ?: return -1
        if (!file.isFile) return -1
        return runCatching {
            DataInputStream(FileInputStream(file)).use { dis ->
                if (dis.readInt() != LAYOUT_SIGNATURE) return -1
                val version = dis.readInt()
                if (version !in 1..LAYOUT_VERSION) return -1
                var customMask = 0
                while (true) {
                    val block = dis.readInt()
                    var length = dis.readInt()
                    when (block) {
                        LAYOUT_EOF -> return if (customMask == 3) 0 else -1
                        LAYOUT_TYPE -> return dis.read()
                        LAYOUT_KEYS -> {
                            if (version >= 2) length = dis.readInt() * 21
                            if (dis.skipBytes(length) != length) return -1
                            customMask = customMask or 1
                        }
                        LAYOUT_SCALES -> {
                            if (dis.skipBytes(length) != length) return -1
                            customMask = customMask or 2
                        }
                        else -> if (dis.skipBytes(length) != length) return -1
                    }
                }
            }
            -1
        }.getOrDefault(-1)
    }

    private fun readCustomLayout() {
        val file = saveFile ?: throw IOException("No layout file")
        DataInputStream(FileInputStream(file)).use { dis ->
            if (dis.readInt() != LAYOUT_SIGNATURE) throw IOException("Invalid signature")
            val version = dis.readInt()
            if (version !in 1..LAYOUT_VERSION) throw IOException("Incompatible version")
            while (true) {
                val block = dis.readInt()
                val length = dis.readInt()
                when (block) {
                    LAYOUT_EOF -> return
                    LAYOUT_KEYS -> {
                        val count = dis.readInt()
                        repeat(count) {
                            val hash = dis.readInt()
                            val match = keys.firstOrNull { it.hash == hash }
                            if (match != null) {
                                if (version >= 2) match.visible = dis.readBoolean()
                                match.snapOrigin = dis.readInt()
                                match.snapMode = dis.readInt()
                                match.snapOffset.x = dis.readFloat()
                                match.snapOffset.y = dis.readFloat()
                            } else {
                                dis.skipBytes(if (version >= 2) 17 else 16)
                            }
                        }
                    }
                    LAYOUT_SCALES -> {
                        val count = dis.readInt()
                        if (version >= 3) {
                            for (i in 0 until count) {
                                val v = dis.readFloat()
                                if (i < keyScales.size) keyScales[i] = v
                            }
                        } else {
                            dis.skipBytes(count * 4)
                        }
                    }
                    else -> dis.skipBytes(length)
                }
            }
        }
    }
}
