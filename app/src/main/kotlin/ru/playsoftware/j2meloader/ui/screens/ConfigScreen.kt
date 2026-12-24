package ru.playsoftware.j2meloader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.playsoftware.j2meloader.data.model.KeyMapper
import ru.playsoftware.j2meloader.data.model.ProfileModel
import ru.playsoftware.j2meloader.data.storage.UiLanguage
import ru.playsoftware.j2meloader.ui.s40.HardwareKey
import ru.playsoftware.j2meloader.ui.s40.RegisterS40Handler
import ru.playsoftware.j2meloader.ui.s40.S40ColorPickerOverlay
import ru.playsoftware.j2meloader.ui.s40.S40Copy
import ru.playsoftware.j2meloader.ui.s40.S40ListItemRow
import ru.playsoftware.j2meloader.ui.s40.S40MenuAction
import ru.playsoftware.j2meloader.ui.s40.S40PopupMenuOverlay
import ru.playsoftware.j2meloader.ui.s40.S40ScrollbarTrack
import ru.playsoftware.j2meloader.ui.s40.S40SectionHeader
import ru.playsoftware.j2meloader.ui.s40.S40Strings
import ru.playsoftware.j2meloader.ui.s40.S40TextInputOverlay
import ru.playsoftware.j2meloader.ui.s40.ScreenChrome
import ru.playsoftware.j2meloader.ui.s40.SetS40Chrome
import ru.playsoftware.j2meloader.ui.s40.SoftkeyLabels
import ru.playsoftware.j2meloader.ui.theme.BodyFont
import ru.playsoftware.j2meloader.ui.theme.MonoFont

private sealed interface ConfigListNode {
    data class Header(val id: String, val title: String, val shortcutDigit: Int) : ConfigListNode
    data class Item(
        val id: String,
        val label: String,
        val valueText: String,
        val hint: String,
        val colorPreviewRgb: Int? = null,
        val onStep: (Int) -> Unit = {},
        val onActivate: () -> Unit
    ) : ConfigListNode
}

@Composable
fun ConfigScreen(
    title: String,
    initialModel: ProfileModel,
    isProfileMode: Boolean,
    availableProfiles: List<String>,
    uiLanguage: UiLanguage,
    showStatusBar: Boolean,
    onLoadProfile: (String) -> ProfileModel,
    onSaveProfileAs: (String, ProfileModel) -> Unit,
    onSave: (ProfileModel) -> Unit,
    onSaveAndStart: ((ProfileModel) -> Unit)?,
    onBack: () -> Unit
) {
    val copy = remember(uiLanguage) { S40Strings.forLanguage(uiLanguage) }
    val vi = uiLanguage == UiLanguage.VI
    var model by remember(title) { mutableStateOf(initialModel.copy()) }

    var showOptions by remember { mutableStateOf(false) }
    var showPresetsOverlay by remember { mutableStateOf(false) }
    var showLoadProfile by remember { mutableStateOf(false) }
    var showSaveProfile by remember { mutableStateOf(false) }
    var showKeyCodeEditor by remember { mutableStateOf(false) }
    var showPropsEditor by remember { mutableStateOf(false) }
    var editWidthOverlay by remember { mutableStateOf(false) }
    var editHeightOverlay by remember { mutableStateOf(false) }
    var colorPickerTarget by remember { mutableStateOf<String?>(null) }

    val scaleOptions = remember(vi) {
        if (vi) listOf(0 to "Không co giãn (1:1)", 1 to "Vừa màn (giữ tỷ lệ)", 2 to "Kéo giãn toàn màn")
        else listOf(0 to "No scaling (1:1)", 1 to "Fit aspect ratio", 2 to "Stretch to fill")
    }
    val gravityOptions = remember(vi) {
        if (vi) listOf(
            ProfileModel.GRAVITY_LEFT to "Trái",
            ProfileModel.GRAVITY_TOP to "Trên",
            ProfileModel.GRAVITY_CENTER to "Giữa",
            ProfileModel.GRAVITY_RIGHT to "Phải",
            ProfileModel.GRAVITY_BOTTOM to "Dưới"
        ) else listOf(
            ProfileModel.GRAVITY_LEFT to "Left",
            ProfileModel.GRAVITY_TOP to "Top",
            ProfileModel.GRAVITY_CENTER to "Center",
            ProfileModel.GRAVITY_RIGHT to "Right",
            ProfileModel.GRAVITY_BOTTOM to "Bottom"
        )
    }
    val orientationOptions = remember(vi) {
        if (vi) listOf(
            ProfileModel.ORIENTATION_DEFAULT to "Mặc định",
            ProfileModel.ORIENTATION_AUTO to "Tự động",
            ProfileModel.ORIENTATION_PORTRAIT to "Dọc",
            ProfileModel.ORIENTATION_LANDSCAPE to "Ngang"
        ) else listOf(
            ProfileModel.ORIENTATION_DEFAULT to "Default",
            ProfileModel.ORIENTATION_AUTO to "Auto",
            ProfileModel.ORIENTATION_PORTRAIT to "Portrait",
            ProfileModel.ORIENTATION_LANDSCAPE to "Landscape"
        )
    }
    val graphicsOptions = remember(vi) {
        if (vi) listOf(0 to "Canvas (Phần mềm)", 1 to "OpenGL ES 2", 2 to "Tăng tốc phần cứng")
        else listOf(0 to "Canvas (Software)", 1 to "OpenGL ES 2", 2 to "Hardware accelerated")
    }
    val vkLayoutOptions = remember(vi) {
        if (vi) listOf(
            ProfileModel.VK_TYPE_PHONE_ARROWS to "Điện thoại + Điều hướng",
            ProfileModel.VK_TYPE_PHONE to "Điện thoại (0–9, Soft)",
            ProfileModel.VK_TYPE_ARROWS to "Điều hướng + OK",
            ProfileModel.VK_TYPE_NUMBERS to "Bàn phím số",
            ProfileModel.VK_TYPE_NUM_ARR to "Số / Điều hướng",
            ProfileModel.VK_TYPE_ARR_NUM to "Điều hướng / Số"
        ) else listOf(
            ProfileModel.VK_TYPE_PHONE_ARROWS to "Phone + Arrows",
            ProfileModel.VK_TYPE_PHONE to "Phone (0–9, Soft)",
            ProfileModel.VK_TYPE_ARROWS to "Arrows + Fire",
            ProfileModel.VK_TYPE_NUMBERS to "Numeric Pad",
            ProfileModel.VK_TYPE_NUM_ARR to "Numbers / Arrows",
            ProfileModel.VK_TYPE_ARR_NUM to "Arrows / Numbers"
        )
    }
    val vkShapeOptions = remember(vi) {
        if (vi) listOf(
            ProfileModel.VK_SHAPE_ROUND_RECT to "Bo góc",
            ProfileModel.VK_SHAPE_RECT to "Chữ nhật",
            ProfileModel.VK_SHAPE_OVAL to "Tròn / Oval"
        ) else listOf(
            ProfileModel.VK_SHAPE_ROUND_RECT to "Rounded rectangle",
            ProfileModel.VK_SHAPE_RECT to "Rectangle",
            ProfileModel.VK_SHAPE_OVAL to "Oval / Circle"
        )
    }

    fun <T> cycleId(current: Int, options: List<Pair<Int, T>>, dir: Int): Int {
        val idx = options.indexOfFirst { it.first == current }.coerceAtLeast(0)
        val next = (idx + dir + options.size) % options.size
        return options[next].first
    }

    fun labelFor(current: Int, options: List<Pair<Int, String>>): String =
        options.find { it.first == current }?.second ?: options.first().second

    fun onLabel(enabled: Boolean) = if (enabled) copy.onLabel else copy.offLabel

    val nodes = remember(model, uiLanguage, isProfileMode) {
        buildList<ConfigListNode> {
            // Primary action item right at top for instant keypad access
            if (isProfileMode || onSaveAndStart == null) {
                add(
                    ConfigListNode.Item(
                        id = "act_save_profile",
                        label = "▶ ${copy.saveProfile}",
                        valueText = title,
                        hint = copy.softOk,
                        onActivate = {
                            onSave(model)
                            onBack()
                        }
                    )
                )
            } else {
                add(
                    ConfigListNode.Item(
                        id = "act_save_start",
                        label = "▶ ${copy.saveAndStart}",
                        valueText = "${model.screenWidth}×${model.screenHeight} · ${labelFor(model.keyCodesLayout, KeyMapper.LAYOUT_NAMES)}",
                        hint = copy.softOk,
                        onActivate = { onSaveAndStart(model) }
                    )
                )
            }

            // 1. Display & Resolution
            add(ConfigListNode.Header("h_disp", if (vi) "1. Hiển thị & Độ phân giải" else "1. Display & Resolution", 1))
            add(
                ConfigListNode.Item(
                    id = "res_preset",
                    label = if (vi) "Mẫu độ phân giải" else "Screen preset",
                    valueText = "${model.screenWidth}×${model.screenHeight}",
                    hint = "◀ ▶",
                    onStep = { dir ->
                        val presets = ProfileModel.SCREEN_PRESETS
                        val curIdx = presets.indexOfFirst { it.first == model.screenWidth && it.second == model.screenHeight }
                        val nextIdx = if (curIdx < 0) 0 else (curIdx + dir + presets.size) % presets.size
                        val (w, h) = presets[nextIdx]
                        model = model.copy(screenWidth = w, screenHeight = h)
                    },
                    onActivate = { showPresetsOverlay = true }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "res_w",
                    label = if (vi) "Chiều rộng (px)" else "Screen width (px)",
                    valueText = "${model.screenWidth} px",
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(screenWidth = (model.screenWidth + dir * 8).coerceIn(64, 2160)) },
                    onActivate = { editWidthOverlay = true }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "res_h",
                    label = if (vi) "Chiều cao (px)" else "Screen height (px)",
                    valueText = "${model.screenHeight} px",
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(screenHeight = (model.screenHeight + dir * 8).coerceIn(64, 2160)) },
                    onActivate = { editHeightOverlay = true }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "res_swap",
                    label = if (vi) "Đảo rộng ↔ cao" else "Swap width ↔ height",
                    valueText = "${model.screenWidth}×${model.screenHeight} → ${model.screenHeight}×${model.screenWidth}",
                    hint = copy.softToggle,
                    onActivate = {
                        model = model.copy(screenWidth = model.screenHeight, screenHeight = model.screenWidth)
                    }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "scale_mode",
                    label = if (vi) "Chế độ co giãn" else "Scale mode",
                    valueText = labelFor(model.screenScaleType, scaleOptions),
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(screenScaleType = cycleId(model.screenScaleType, scaleOptions, dir)) },
                    onActivate = { model = model.copy(screenScaleType = cycleId(model.screenScaleType, scaleOptions, 1)) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "gravity",
                    label = if (vi) "Canh lề màn hình" else "Screen gravity",
                    valueText = labelFor(model.screenGravity, gravityOptions),
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(screenGravity = cycleId(model.screenGravity, gravityOptions, dir)) },
                    onActivate = { model = model.copy(screenGravity = cycleId(model.screenGravity, gravityOptions, 1)) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "orientation",
                    label = if (vi) "Xoay màn hình" else "Orientation",
                    valueText = labelFor(model.orientation, orientationOptions),
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(orientation = cycleId(model.orientation, orientationOptions, dir)) },
                    onActivate = { model = model.copy(orientation = cycleId(model.orientation, orientationOptions, 1)) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "bg_color",
                    label = if (vi) "Màu nền màn hình" else "Background color",
                    valueText = String.format("#%06X", model.screenBackgroundColor and 0xFFFFFF),
                    hint = copy.softChange,
                    colorPreviewRgb = model.screenBackgroundColor,
                    onActivate = { colorPickerTarget = "screen_bg" }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "img_filter",
                    label = if (vi) "Lọc mịn hình ảnh" else "Image filtering",
                    valueText = onLabel(model.screenFilter),
                    hint = copy.softToggle,
                    onStep = { model = model.copy(screenFilter = !model.screenFilter) },
                    onActivate = { model = model.copy(screenFilter = !model.screenFilter) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "fullscreen",
                    label = if (vi) "Toàn màn hình LCD" else "Force fullscreen",
                    valueText = onLabel(model.forceFullscreen),
                    hint = copy.softToggle,
                    onStep = { model = model.copy(forceFullscreen = !model.forceFullscreen) },
                    onActivate = { model = model.copy(forceFullscreen = !model.forceFullscreen) }
                )
            )

            // 2. Graphics & Performance
            add(ConfigListNode.Header("h_gfx", if (vi) "2. Đồ họa & Hiệu năng" else "2. Graphics & Performance", 2))
            add(
                ConfigListNode.Item(
                    id = "gfx_mode",
                    label = if (vi) "Chế độ đồ họa" else "Graphics mode",
                    valueText = labelFor(model.graphicsMode, graphicsOptions),
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(graphicsMode = cycleId(model.graphicsMode, graphicsOptions, dir)) },
                    onActivate = { model = model.copy(graphicsMode = cycleId(model.graphicsMode, graphicsOptions, 1)) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "show_fps",
                    label = if (vi) "Hiện chỉ số FPS" else "Show FPS counter",
                    valueText = onLabel(model.showFps),
                    hint = copy.softToggle,
                    onStep = { model = model.copy(showFps = !model.showFps) },
                    onActivate = { model = model.copy(showFps = !model.showFps) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "fps_limit",
                    label = if (vi) "Giới hạn FPS" else "FPS limit",
                    valueText = if (model.fpsLimit == 0) (if (vi) "Không giới hạn" else "Unlimited") else "${model.fpsLimit} FPS",
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(fpsLimit = (model.fpsLimit + dir * 5).coerceIn(0, 60)) },
                    onActivate = { model = model.copy(fpsLimit = if (model.fpsLimit >= 60) 0 else model.fpsLimit + 15) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "immediate",
                    label = if (vi) "Chế độ tức thì (Immediate)" else "Immediate mode",
                    valueText = onLabel(model.immediateMode),
                    hint = copy.softToggle,
                    onStep = { model = model.copy(immediateMode = !model.immediateMode) },
                    onActivate = { model = model.copy(immediateMode = !model.immediateMode) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "parallel",
                    label = if (vi) "Vẽ lại song song" else "Parallel redraw",
                    valueText = onLabel(model.parallelRedrawScreen),
                    hint = copy.softToggle,
                    onStep = { model = model.copy(parallelRedrawScreen = !model.parallelRedrawScreen) },
                    onActivate = { model = model.copy(parallelRedrawScreen = !model.parallelRedrawScreen) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "m3g_light",
                    label = if (vi) "Tắt ánh sáng M3G" else "Disable M3G lighting",
                    valueText = onLabel(model.m3gForceDisableLighting),
                    hint = copy.softToggle,
                    onStep = { model = model.copy(m3gForceDisableLighting = !model.m3gForceDisableLighting) },
                    onActivate = { model = model.copy(m3gForceDisableLighting = !model.m3gForceDisableLighting) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "disable_pause",
                    label = if (vi) "Không tạm dừng khi ẩn" else "Disable pause",
                    valueText = onLabel(model.disablePause),
                    hint = copy.softToggle,
                    onStep = { model = model.copy(disablePause = !model.disablePause) },
                    onActivate = { model = model.copy(disablePause = !model.disablePause) }
                )
            )

            // 3. Fonts
            add(ConfigListNode.Header("h_font", if (vi) "3. Phông chữ MIDP" else "3. Fonts", 3))
            add(
                ConfigListNode.Item(
                    id = "font_preset",
                    label = if (vi) "Bộ cỡ chữ mẫu" else "Font size preset",
                    valueText = "${model.fontSizeSmall} / ${model.fontSizeMedium} / ${model.fontSizeLarge} px",
                    hint = "◀ ▶",
                    onStep = { dir ->
                        val presets = ProfileModel.FONT_PRESETS
                        val cur = presets.indexOfFirst {
                            it.second.first == model.fontSizeSmall &&
                                it.second.second == model.fontSizeMedium &&
                                it.second.third == model.fontSizeLarge
                        }
                        val next = if (cur < 0) 0 else (cur + dir + presets.size) % presets.size
                        val (s, m, l) = presets[next].second
                        model = model.copy(fontSizeSmall = s, fontSizeMedium = m, fontSizeLarge = l)
                    },
                    onActivate = {
                        val presets = ProfileModel.FONT_PRESETS
                        val cur = presets.indexOfFirst {
                            it.second.first == model.fontSizeSmall &&
                                it.second.second == model.fontSizeMedium &&
                                it.second.third == model.fontSizeLarge
                        }
                        val next = if (cur < 0) 0 else (cur + 1) % presets.size
                        val (s, m, l) = presets[next].second
                        model = model.copy(fontSizeSmall = s, fontSizeMedium = m, fontSizeLarge = l)
                    }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "font_s",
                    label = if (vi) "Cỡ chữ nhỏ" else "Small font",
                    valueText = "${model.fontSizeSmall} px",
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(fontSizeSmall = (model.fontSizeSmall + dir).coerceIn(8, 32)) },
                    onActivate = { model = model.copy(fontSizeSmall = if (model.fontSizeSmall >= 32) 8 else model.fontSizeSmall + 1) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "font_m",
                    label = if (vi) "Cỡ chữ vừa" else "Medium font",
                    valueText = "${model.fontSizeMedium} px",
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(fontSizeMedium = (model.fontSizeMedium + dir).coerceIn(10, 40)) },
                    onActivate = { model = model.copy(fontSizeMedium = if (model.fontSizeMedium >= 40) 10 else model.fontSizeMedium + 1) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "font_l",
                    label = if (vi) "Cỡ chữ lớn" else "Large font",
                    valueText = "${model.fontSizeLarge} px",
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(fontSizeLarge = (model.fontSizeLarge + dir).coerceIn(12, 48)) },
                    onActivate = { model = model.copy(fontSizeLarge = if (model.fontSizeLarge >= 48) 12 else model.fontSizeLarge + 1) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "font_aa",
                    label = if (vi) "Khử răng cưa chữ" else "Font anti-aliasing",
                    valueText = onLabel(model.fontAA),
                    hint = copy.softToggle,
                    onStep = { model = model.copy(fontAA = !model.fontAA) },
                    onActivate = { model = model.copy(fontAA = !model.fontAA) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "font_dim",
                    label = if (vi) "Áp dụng tỷ lệ khung chữ" else "Apply scaled dimensions",
                    valueText = onLabel(model.fontApplyDimensions),
                    hint = copy.softToggle,
                    onStep = { model = model.copy(fontApplyDimensions = !model.fontApplyDimensions) },
                    onActivate = { model = model.copy(fontApplyDimensions = !model.fontApplyDimensions) }
                )
            )

            // 4. Keypad & Mapping
            add(ConfigListNode.Header("h_keys", if (vi) "4. Bàn phím & Ánh xạ phím" else "4. Keypad & Mapping", 4))
            add(
                ConfigListNode.Item(
                    id = "key_codes_layout",
                    label = if (vi) "Bộ mã phím thiết bị" else "Device key codes",
                    valueText = labelFor(model.keyCodesLayout, KeyMapper.LAYOUT_NAMES),
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(keyCodesLayout = cycleId(model.keyCodesLayout, KeyMapper.LAYOUT_NAMES, dir)) },
                    onActivate = { model = model.copy(keyCodesLayout = cycleId(model.keyCodesLayout, KeyMapper.LAYOUT_NAMES, 1)) }
                )
            )
            if (model.keyCodesLayout == KeyMapper.LAYOUT_CUSTOM) {
                add(
                    ConfigListNode.Item(
                        id = "edit_custom_keys",
                        label = if (vi) "Chỉnh mã phím tùy biến" else "Edit custom key codes",
                        valueText = "${model.keyCodeMap.size} mapped",
                        hint = copy.softEdit,
                        onActivate = { showKeyCodeEditor = true }
                    )
                )
            }
            add(
                ConfigListNode.Item(
                    id = "touch_input",
                    label = if (vi) "Cảm ứng màn hình" else "Touch input",
                    valueText = onLabel(model.touchInput),
                    hint = copy.softToggle,
                    onStep = { model = model.copy(touchInput = !model.touchInput) },
                    onActivate = { model = model.copy(touchInput = !model.touchInput) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "vk_feedback",
                    label = if (vi) "Rung phím cho game này" else "Game keypad haptic",
                    valueText = onLabel(model.vkFeedback),
                    hint = copy.softToggle,
                    onStep = { model = model.copy(vkFeedback = !model.vkFeedback) },
                    onActivate = { model = model.copy(vkFeedback = !model.vkFeedback) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "vk_layout",
                    label = if (vi) "Kiểu ánh xạ bàn phím" else "Keypad layout profile",
                    valueText = labelFor(model.vkType, vkLayoutOptions),
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(vkType = cycleId(model.vkType, vkLayoutOptions, dir)) },
                    onActivate = { model = model.copy(vkType = cycleId(model.vkType, vkLayoutOptions, 1)) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "vk_shape",
                    label = if (vi) "Kiểu dáng nút" else "Button shape",
                    valueText = labelFor(model.vkButtonShape, vkShapeOptions),
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(vkButtonShape = cycleId(model.vkButtonShape, vkShapeOptions, dir)) },
                    onActivate = { model = model.copy(vkButtonShape = cycleId(model.vkButtonShape, vkShapeOptions, 1)) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "vk_alpha",
                    label = if (vi) "Độ mờ phím" else "Key opacity",
                    valueText = "${(model.vkAlpha / 255f * 100).toInt()}%",
                    hint = "◀ ▶",
                    onStep = { dir -> model = model.copy(vkAlpha = (model.vkAlpha + dir * 16).coerceIn(40, 255)) },
                    onActivate = { model = model.copy(vkAlpha = if (model.vkAlpha >= 240) 64 else model.vkAlpha + 32) }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "vk_bg",
                    label = if (vi) "Màu nền phím" else "Key background",
                    valueText = String.format("#%06X", model.vkBgColor and 0xFFFFFF),
                    hint = copy.softChange,
                    colorPreviewRgb = model.vkBgColor,
                    onActivate = { colorPickerTarget = "vk_bg" }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "vk_fg",
                    label = if (vi) "Màu chữ phím" else "Key foreground",
                    valueText = String.format("#%06X", model.vkFgColor and 0xFFFFFF),
                    hint = copy.softChange,
                    colorPreviewRgb = model.vkFgColor,
                    onActivate = { colorPickerTarget = "vk_fg" }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "vk_bg_sel",
                    label = if (vi) "Màu nền khi nhấn" else "Pressed background",
                    valueText = String.format("#%06X", model.vkBgColorSelected and 0xFFFFFF),
                    hint = copy.softChange,
                    colorPreviewRgb = model.vkBgColorSelected,
                    onActivate = { colorPickerTarget = "vk_bg_sel" }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "vk_fg_sel",
                    label = if (vi) "Màu chữ khi nhấn" else "Pressed foreground",
                    valueText = String.format("#%06X", model.vkFgColorSelected and 0xFFFFFF),
                    hint = copy.softChange,
                    colorPreviewRgb = model.vkFgColorSelected,
                    onActivate = { colorPickerTarget = "vk_fg_sel" }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "vk_outline",
                    label = if (vi) "Màu viền phím" else "Key outline",
                    valueText = String.format("#%06X", model.vkOutlineColor and 0xFFFFFF),
                    hint = copy.softChange,
                    colorPreviewRgb = model.vkOutlineColor,
                    onActivate = { colorPickerTarget = "vk_outline" }
                )
            )

            // 5. System Properties & Encoding
            add(ConfigListNode.Header("h_sys", if (vi) "5. Hệ thống & Mã ký tự" else "5. System Props & Encoding", 5))
            add(
                ConfigListNode.Item(
                    id = "charset",
                    label = if (vi) "Bảng mã ký tự" else "Charset encoding",
                    valueText = model.getEncoding(),
                    hint = "◀ ▶",
                    onStep = { dir ->
                        val encs = ProfileModel.CHARSETS
                        val idx = encs.indexOfFirst { it.equals(model.getEncoding(), ignoreCase = true) }.coerceAtLeast(0)
                        val next = encs[(idx + dir + encs.size) % encs.size]
                        model = model.withEncoding(next)
                    },
                    onActivate = {
                        val encs = ProfileModel.CHARSETS
                        val idx = encs.indexOfFirst { it.equals(model.getEncoding(), ignoreCase = true) }.coerceAtLeast(0)
                        val next = encs[(idx + 1) % encs.size]
                        model = model.withEncoding(next)
                    }
                )
            )
            add(
                ConfigListNode.Item(
                    id = "sys_props",
                    label = "system.props",
                    valueText = "${model.systemProperties.lines().count { it.isNotBlank() }} line(s)",
                    hint = copy.softEdit,
                    onActivate = { showPropsEditor = true }
                )
            )
        }
    }

    val selectableNodeIndices = remember(nodes) {
        nodes.mapIndexedNotNull { index, node -> if (node is ConfigListNode.Item) index else null }
    }
    var focusedSelectableIdx by remember { mutableIntStateOf(0) }
    if (selectableNodeIndices.isNotEmpty() && focusedSelectableIdx >= selectableNodeIndices.size) {
        focusedSelectableIdx = selectableNodeIndices.lastIndex
    }

    val listState = rememberLazyListState()
    LaunchedEffect(focusedSelectableIdx, nodes.size) {
        val nodeIndex = selectableNodeIndices.getOrNull(focusedSelectableIdx) ?: return@LaunchedEffect
        listState.animateScrollToItem(nodeIndex)
    }

    BackHandler {
        when {
            showOptions -> showOptions = false
            showPresetsOverlay -> showPresetsOverlay = false
            showLoadProfile -> showLoadProfile = false
            showSaveProfile -> showSaveProfile = false
            showKeyCodeEditor -> showKeyCodeEditor = false
            showPropsEditor -> showPropsEditor = false
            editWidthOverlay -> editWidthOverlay = false
            editHeightOverlay -> editHeightOverlay = false
            colorPickerTarget != null -> colorPickerTarget = null
            else -> onBack()
        }
    }

    SetS40Chrome(
        ScreenChrome(
            title = title,
            softkeys = SoftkeyLabels(
                left = copy.softOptions,
                center = copy.softChange,
                right = copy.softBack
            ),
            showStatusBar = showStatusBar
        )
    )

    RegisterS40Handler("config_screen") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        val activeNodeIdx = selectableNodeIndices.getOrNull(focusedSelectableIdx)
        val activeItem = activeNodeIdx?.let { nodes.getOrNull(it) as? ConfigListNode.Item }
        when (key) {
            HardwareKey.UP -> {
                if (selectableNodeIndices.isNotEmpty()) {
                    focusedSelectableIdx = (focusedSelectableIdx - 1 + selectableNodeIndices.size) % selectableNodeIndices.size
                }
            }
            HardwareKey.DOWN -> {
                if (selectableNodeIndices.isNotEmpty()) {
                    focusedSelectableIdx = (focusedSelectableIdx + 1) % selectableNodeIndices.size
                }
            }
            HardwareKey.LEFT -> activeItem?.onStep?.invoke(-1)
            HardwareKey.RIGHT -> activeItem?.onStep?.invoke(1)
            HardwareKey.OK -> activeItem?.onActivate?.invoke()
            HardwareKey.CALL -> {
                if (!isProfileMode && onSaveAndStart != null) {
                    onSaveAndStart(model)
                } else {
                    onSave(model)
                    onBack()
                }
            }
            HardwareKey.LSK -> showOptions = true
            HardwareKey.RSK, HardwareKey.END -> onBack()
            else -> {
                // Number keys 1-5 jump straight to the matching section's first item
                val digit = key.digit
                if (digit != null && digit in 1..5) {
                    val headerPos = nodes.indexOfFirst { it is ConfigListNode.Header && it.shortcutDigit == digit }
                    if (headerPos >= 0) {
                        val firstSelect = selectableNodeIndices.indexOfFirst { it > headerPos }
                        if (firstSelect >= 0) {
                            focusedSelectableIdx = firstSelect
                        }
                    }
                }
            }
        }
        true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Subtle keypad hint strip inside Config LCD
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x66061326))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (vi) "▲▼ Chọn · ◀▶ Chỉnh · 1-5 Nhóm · Gọi: Chạy" else "▲▼ Nav · ◀▶ Tune · 1-5 Sec · Call: Run",
                    fontFamily = MonoFont,
                    fontSize = 9.sp,
                    color = Color(0xFF93C5FD),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    itemsIndexed(
                        items = nodes,
                        key = { _, n ->
                            when (n) {
                                is ConfigListNode.Header -> n.id
                                is ConfigListNode.Item -> n.id
                            }
                        }
                    ) { nodeIdx, node ->
                        when (node) {
                            is ConfigListNode.Header -> S40SectionHeader(node.title)
                            is ConfigListNode.Item -> {
                                val selIdx = selectableNodeIndices.indexOf(nodeIdx)
                                val isFocused = selIdx == focusedSelectableIdx
                                ConfigS40Row(
                                    item = node,
                                    focused = isFocused,
                                    onClick = {
                                        if (selIdx >= 0) focusedSelectableIdx = selIdx
                                        node.onActivate()
                                    }
                                )
                            }
                        }
                    }
                }
                S40ScrollbarTrack(
                    listState = listState,
                    totalCount = nodes.size,
                    modifier = Modifier.fillMaxHeight()
                )
            }
        }

        // In-LCD Options Popup (LSK)
        if (showOptions) {
            val actions = buildList {
                if (!isProfileMode && onSaveAndStart != null) {
                    add(S40MenuAction("save_start", copy.saveAndStart) { onSaveAndStart(model) })
                }
                add(S40MenuAction("save", copy.softSave) {
                    onSave(model)
                    if (isProfileMode) onBack()
                })
                add(S40MenuAction("swap", if (vi) "Đảo rộng ↔ cao" else "Swap W × H") {
                    model = model.copy(screenWidth = model.screenHeight, screenHeight = model.screenWidth)
                })
                if (!isProfileMode) {
                    add(S40MenuAction("load_p", copy.loadProfile) { showLoadProfile = true })
                    add(S40MenuAction("save_p", copy.saveAsProfile) { showSaveProfile = true })
                }
                add(S40MenuAction("back", copy.softBack) { onBack() })
            }
            S40PopupMenuOverlay(
                title = copy.softOptions,
                actions = actions,
                copy = copy,
                onDismiss = { showOptions = false }
            )
        }

        // Screen Presets picker
        if (showPresetsOverlay) {
            S40ResolutionPresetsOverlay(
                currentWidth = model.screenWidth,
                currentHeight = model.screenHeight,
                copy = copy,
                vi = vi,
                onSelect = { w, h ->
                    model = model.copy(screenWidth = w, screenHeight = h)
                    showPresetsOverlay = false
                },
                onDismiss = { showPresetsOverlay = false }
            )
        }

        if (editWidthOverlay) {
            S40TextInputOverlay(
                title = if (vi) "Chiều rộng (64–2160)" else "Screen width (64–2160)",
                initialValue = model.screenWidth.toString(),
                copy = copy,
                onDismiss = { editWidthOverlay = false },
                onConfirm = { raw ->
                    raw.toIntOrNull()?.coerceIn(64, 2160)?.let {
                        model = model.copy(screenWidth = it)
                    }
                    editWidthOverlay = false
                }
            )
        }

        if (editHeightOverlay) {
            S40TextInputOverlay(
                title = if (vi) "Chiều cao (64–2160)" else "Screen height (64–2160)",
                initialValue = model.screenHeight.toString(),
                copy = copy,
                onDismiss = { editHeightOverlay = false },
                onConfirm = { raw ->
                    raw.toIntOrNull()?.coerceIn(64, 2160)?.let {
                        model = model.copy(screenHeight = it)
                    }
                    editHeightOverlay = false
                }
            )
        }

        colorPickerTarget?.let { target ->
            val initial = when (target) {
                "screen_bg" -> model.screenBackgroundColor
                "vk_bg" -> model.vkBgColor
                "vk_fg" -> model.vkFgColor
                "vk_bg_sel" -> model.vkBgColorSelected
                "vk_fg_sel" -> model.vkFgColorSelected
                else -> model.vkOutlineColor
            }
            S40ColorPickerOverlay(
                title = if (vi) "Chọn màu" else "Pick color",
                initialRgb = initial,
                copy = copy,
                onDismiss = { colorPickerTarget = null },
                onConfirm = { rgb ->
                    model = when (target) {
                        "screen_bg" -> model.copy(screenBackgroundColor = rgb)
                        "vk_bg" -> model.copy(vkBgColor = rgb)
                        "vk_fg" -> model.copy(vkFgColor = rgb)
                        "vk_bg_sel" -> model.copy(vkBgColorSelected = rgb)
                        "vk_fg_sel" -> model.copy(vkFgColorSelected = rgb)
                        else -> model.copy(vkOutlineColor = rgb)
                    }
                    colorPickerTarget = null
                }
            )
        }

        if (showLoadProfile) {
            S40ProfilePickerOverlay(
                title = copy.loadProfile,
                profiles = availableProfiles,
                emptyMessage = if (vi) "Chưa có hồ sơ nào được lưu." else "No saved profiles yet.",
                copy = copy,
                onSelect = { name ->
                    model = onLoadProfile(name)
                    showLoadProfile = false
                },
                onDismiss = { showLoadProfile = false }
            )
        }

        if (showSaveProfile) {
            S40TextInputOverlay(
                title = copy.saveAsProfile,
                initialValue = "",
                copy = copy,
                onDismiss = { showSaveProfile = false },
                onConfirm = { name ->
                    onSaveProfileAs(name, model)
                    showSaveProfile = false
                }
            )
        }

        if (showKeyCodeEditor) {
            S40CustomKeyCodeOverlay(
                initialMap = model.keyCodeMap,
                copy = copy,
                vi = vi,
                onDismiss = { showKeyCodeEditor = false },
                onConfirm = { updated ->
                    model = model.copy(keyCodeMap = updated)
                    showKeyCodeEditor = false
                }
            )
        }

        if (showPropsEditor) {
            S40SystemPropsOverlay(
                initialProps = model.systemProperties,
                copy = copy,
                onDismiss = { showPropsEditor = false },
                onConfirm = { updated ->
                    model = model.copy(systemProperties = updated)
                    showPropsEditor = false
                }
            )
        }
    }
}

@Composable
private fun ConfigS40Row(
    item: ConfigListNode.Item,
    focused: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .background(
                if (focused) Brush.horizontalGradient(listOf(Color(0xCC2563EB), Color(0x991E40AF)))
                else Brush.horizontalGradient(listOf(Color(0x33071326), Color(0x22071326)))
            )
            .border(
                width = if (focused) 1.dp else 0.5.dp,
                color = if (focused) Color(0xFF93C5FD) else Color(0x2293C5FD),
                shape = RoundedCornerShape(7.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag("config_row_${item.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = item.label,
                fontFamily = BodyFont,
                fontSize = 12.sp,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.valueText,
                fontFamily = MonoFont,
                fontSize = 10.sp,
                color = if (focused) Color(0xFFFDE68A) else Color(0xFF93C5FD),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (item.colorPreviewRgb != null) {
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF000000 or (item.colorPreviewRgb and 0xFFFFFF).toLong()))
                    .border(1.dp, Color.White, CircleShape)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = item.hint,
            fontFamily = MonoFont,
            fontSize = 10.sp,
            color = if (focused) Color.White else Color(0xFF94A3B8)
        )
    }
}

@Composable
private fun S40ResolutionPresetsOverlay(
    currentWidth: Int,
    currentHeight: Int,
    copy: S40Copy,
    vi: Boolean,
    onSelect: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val presets = ProfileModel.SCREEN_PRESETS
    var idx by remember {
        mutableIntStateOf(
            presets.indexOfFirst { it.first == currentWidth && it.second == currentHeight }.coerceAtLeast(0)
        )
    }
    val listState = rememberLazyListState()
    LaunchedEffect(idx) {
        listState.animateScrollToItem(idx)
    }

    SetS40Chrome(
        ScreenChrome(
            title = if (vi) "Mẫu độ phân giải" else "Screen presets",
            softkeys = SoftkeyLabels(copy.softSelect, copy.softOk, copy.softCancel)
        )
    )

    RegisterS40Handler("s40_res_presets") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.UP -> idx = (idx - 1 + presets.size) % presets.size
            HardwareKey.DOWN -> idx = (idx + 1) % presets.size
            HardwareKey.LSK, HardwareKey.OK -> {
                val (w, h) = presets[idx]
                onSelect(w, h)
            }
            HardwareKey.RSK, HardwareKey.END -> onDismiss()
            else -> {
                val d = key.digit
                if (d != null && d in 1..presets.size) {
                    val (w, h) = presets[d - 1]
                    onSelect(w, h)
                }
            }
        }
        true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD9040A16))
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E203D))
                .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                .padding(8.dp)
        ) {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(presets) { i, (w, h) ->
                    val current = w == currentWidth && h == currentHeight
                    S40ListItemRow(
                        label = "${i + 1}. ${w}×$h",
                        trailingHint = if (current) "✓" else null,
                        focused = i == idx,
                        onClick = { onSelect(w, h) }
                    )
                }
            }
        }
    }
}

@Composable
private fun S40ProfilePickerOverlay(
    title: String,
    profiles: List<String>,
    emptyMessage: String,
    copy: S40Copy,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var idx by remember { mutableIntStateOf(0) }
    SetS40Chrome(
        ScreenChrome(
            title = title,
            softkeys = SoftkeyLabels(
                left = if (profiles.isNotEmpty()) copy.softSelect else "",
                center = if (profiles.isNotEmpty()) copy.softOk else "",
                right = copy.softBack
            )
        )
    )

    RegisterS40Handler("s40_load_profile") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.UP -> if (profiles.isNotEmpty()) idx = (idx - 1 + profiles.size) % profiles.size
            HardwareKey.DOWN -> if (profiles.isNotEmpty()) idx = (idx + 1) % profiles.size
            HardwareKey.LSK, HardwareKey.OK -> profiles.getOrNull(idx)?.let(onSelect) ?: onDismiss()
            HardwareKey.RSK, HardwareKey.END -> onDismiss()
            else -> {
                val d = key.digit
                if (d != null && d in 1..profiles.size) {
                    onSelect(profiles[d - 1])
                }
            }
        }
        true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD9040A16))
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E203D))
                .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (profiles.isEmpty()) {
                Text(emptyMessage, fontFamily = BodyFont, fontSize = 12.sp, color = Color(0xFFE2E8F0))
            } else {
                profiles.forEachIndexed { i, name ->
                    S40ListItemRow(
                        label = "${i + 1}. $name",
                        focused = i == idx,
                        onClick = { onSelect(name) }
                    )
                }
            }
        }
    }
}

@Composable
private fun S40CustomKeyCodeOverlay(
    initialMap: Map<Int, Int>,
    copy: S40Copy,
    vi: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (MutableMap<Int, Int>) -> Unit
) {
    val editable = remember {
        initialMap.toMutableMap().apply {
            KeyMapper.DEFAULT_EDITABLE_KEYS.forEach { (code, _) -> putIfAbsent(code, code) }
        }
    }
    val keys = KeyMapper.DEFAULT_EDITABLE_KEYS
    var idx by remember { mutableIntStateOf(0) }
    var version by remember { mutableIntStateOf(0) }
    var editingBaseCode by remember { mutableStateOf<Int?>(null) }

    val listState = rememberLazyListState()
    LaunchedEffect(idx) {
        listState.animateScrollToItem(idx)
    }

    SetS40Chrome(
        ScreenChrome(
            title = if (vi) "Mã phím tùy biến" else "Custom Key Codes",
            softkeys = SoftkeyLabels(copy.softSave, copy.softEdit, copy.softCancel)
        )
    )

    RegisterS40Handler("s40_custom_key_codes") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        val baseCode = keys[idx].first
        val current = editable[baseCode] ?: baseCode
        when (key) {
            HardwareKey.UP -> idx = (idx - 1 + keys.size) % keys.size
            HardwareKey.DOWN -> idx = (idx + 1) % keys.size
            HardwareKey.LEFT -> {
                editable[baseCode] = current - 1
                version++
            }
            HardwareKey.RIGHT -> {
                editable[baseCode] = current + 1
                version++
            }
            HardwareKey.OK -> editingBaseCode = baseCode
            HardwareKey.LSK -> onConfirm(editable)
            HardwareKey.RSK, HardwareKey.END -> onDismiss()
            else -> {}
        }
        true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD9040A16))
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E203D))
                .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (vi) "◀▶ +/-1 · OK nhập số · LSK lưu" else "◀▶ +/-1 · OK type · LSK save",
                fontFamily = MonoFont,
                fontSize = 9.sp,
                color = Color(0xFF93C5FD)
            )
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(keys) { i, (baseCode, label) ->
                    // Read version so changes recompose
                    val mapped = remember(version, baseCode) { editable[baseCode] ?: baseCode }
                    S40ListItemRow(
                        label = label,
                        valueText = "default $baseCode → $mapped",
                        trailingHint = "◀ ▶",
                        focused = i == idx,
                        onClick = {
                            idx = i
                            editingBaseCode = baseCode
                        }
                    )
                }
            }
        }

        editingBaseCode?.let { base ->
            val current = editable[base] ?: base
            S40TextInputOverlay(
                title = keys.find { it.first == base }?.second ?: "Key $base",
                initialValue = current.toString(),
                copy = copy,
                onDismiss = { editingBaseCode = null },
                onConfirm = { raw ->
                    raw.toIntOrNull()?.let {
                        editable[base] = it
                        version++
                    }
                    editingBaseCode = null
                }
            )
        }
    }
}

@Composable
private fun S40SystemPropsOverlay(
    initialProps: String,
    copy: S40Copy,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var propsText by remember { mutableStateOf(initialProps) }

    SetS40Chrome(
        ScreenChrome(
            title = "system.props",
            softkeys = SoftkeyLabels(copy.softSave, copy.softOk, copy.softCancel)
        )
    )

    RegisterS40Handler("s40_props_editor") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.LSK -> onConfirm(propsText)
            HardwareKey.RSK, HardwareKey.END -> onDismiss()
            else -> {}
        }
        true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD9040A16))
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E203D))
                .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = propsText,
                onValueChange = { propsText = it },
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = MonoFont,
                    fontSize = 11.sp,
                    color = Color.White
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF60A5FA),
                    unfocusedBorderColor = Color(0xFF475569),
                    cursorColor = Color(0xFFFBBF24)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
            Text(
                text = "${copy.softSave} (LSK) · ${copy.softCancel} (RSK)",
                fontFamily = MonoFont,
                fontSize = 9.sp,
                color = Color(0xFF93C5FD)
            )
        }
    }
}
