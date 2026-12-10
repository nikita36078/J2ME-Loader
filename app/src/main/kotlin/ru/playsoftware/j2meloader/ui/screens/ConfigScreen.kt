package ru.playsoftware.j2meloader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.playsoftware.j2meloader.R
import ru.playsoftware.j2meloader.data.model.ProfileModel
import ru.playsoftware.j2meloader.data.storage.ProfilesRepository
import ru.playsoftware.j2meloader.data.storage.VirtualKeyboardLayoutEngine
import ru.playsoftware.j2meloader.ui.ConfigViewModel
import ru.playsoftware.j2meloader.ui.components.ConfirmDialog
import ru.playsoftware.j2meloader.ui.components.HexColorPickerDialog
import ru.playsoftware.j2meloader.ui.theme.JetBrainsMonoFamily
import kotlin.math.roundToInt

private enum class ConfigChoiceDialog {
    ORIENTATION,
    SCALE_TYPE,
    SCREEN_GRAVITY,
    GRAPHICS_MODE,
    SHADER,
    VK_TYPE,
    KEY_CODES_LAYOUT,
    BUTTON_SHAPE,
    SOUNDBANK
}

private enum class ConfigColorTarget {
    SCREEN_BG,
    VK_BG,
    VK_BG_SELECTED,
    VK_FG,
    VK_FG_SELECTED,
    VK_OUTLINE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigScreen(
    appId: Int,
    appPath: String,
    profileName: String,
    title: String,
    viewModel: ConfigViewModel,
    onBack: () -> Unit,
    onStartApp: (Int) -> Unit,
    onOpenKeyMapper: () -> Unit,
    onOpenKeyCodes: () -> Unit,
    onOpenKeyboardLayout: () -> Unit,
    onOpenConfigFiles: (String) -> Unit
) {
    val isAppMode = appId >= 0 && appPath.isNotBlank()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val globalSettings by viewModel.globalSettings.collectAsStateWithLifecycle()
    val shaders by viewModel.shaders.collectAsStateWithLifecycle()
    val soundbanks by viewModel.soundbanks.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var presetsOpen by remember { mutableStateOf(false) }
    var choiceDialog by remember { mutableStateOf<ConfigChoiceDialog?>(null) }
    var colorTarget by remember { mutableStateOf<ConfigColorTarget?>(null) }
    var fontSizesOpen by remember { mutableStateOf(false) }
    var shaderTuneOpen by remember { mutableStateOf(false) }
    var opacityOpen by remember { mutableStateOf(false) }
    var charsetOpen by remember { mutableStateOf(false) }
    var loadProfileOpen by remember { mutableStateOf(false) }
    var saveProfileOpen by remember { mutableStateOf(false) }
    var clearDataConfirmOpen by remember { mutableStateOf(false) }
    var resetSettingsConfirmOpen by remember { mutableStateOf(false) }
    var lockAspectRatio by remember { mutableStateOf(false) }

    LaunchedEffect(appPath, profileName) {
        viewModel.loadTarget(appPath, profileName)
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(title.ifBlank { stringResource(R.string.config_title) }, maxLines = 1) },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            viewModel.saveNow()
                            onBack()
                        },
                        modifier = Modifier.testTag("config_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (isAppMode) {
                        IconButton(
                            onClick = {
                                viewModel.saveNow()
                                onStartApp(appId)
                            },
                            modifier = Modifier.testTag("config_start_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.action_start))
                        }
                    } else {
                        IconButton(
                            onClick = {
                                viewModel.saveNow()
                                onBack()
                            },
                            modifier = Modifier.testTag("config_save_button")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = stringResource(R.string.action_save))
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.testTag("config_overflow_button")
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Config options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_load_profile)) },
                                leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    viewModel.refreshAssets()
                                    loadProfileOpen = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_save_profile)) },
                                leadingIcon = { Icon(Icons.Default.Save, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    saveProfileOpen = true
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_reset_layout)) },
                                leadingIcon = { Icon(Icons.Default.RestartAlt, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    viewModel.resetKeyLayout()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_reset_settings)) },
                                leadingIcon = { Icon(Icons.Default.RestartAlt, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    resetSettingsConfirmOpen = true
                                }
                            )
                            if (isAppMode) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_clear_data)) },
                                    leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        clearDataConfirmOpen = true
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        val p = profile
        if (p == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        var widthText by remember(p.screenWidth) { mutableStateOf(p.screenWidth.toString()) }
        var heightText by remember(p.screenHeight) { mutableStateOf(p.screenHeight.toString()) }
        var ratioText by remember(p.screenScaleRatio) { mutableStateOf(p.screenScaleRatio.toString()) }
        var fpsText by remember(p.fpsLimit) { mutableStateOf(p.fpsLimit.toString()) }
        var delayText by remember(p.vkHideDelay) { mutableStateOf(p.vkHideDelay.toString()) }
        var sysPropsText by remember(p.systemProperties) { mutableStateOf(p.systemProperties) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 40.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
            ) {
                item {
                    ConfigCard("Virtual Screen") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = widthText,
                                onValueChange = { raw ->
                                    val digits = raw.filter(Char::isDigit).take(4)
                                    widthText = digits
                                    val w = digits.toIntOrNull()
                                    if (w != null && w >= 16) {
                                        if (lockAspectRatio && p.screenWidth > 0) {
                                            val newH = (w.toFloat() * p.screenHeight / p.screenWidth).roundToInt().coerceAtLeast(16)
                                            heightText = newH.toString()
                                            viewModel.updateProfile { it.copy(screenWidth = w, screenHeight = newH) }
                                        } else {
                                            viewModel.updateProfile { it.copy(screenWidth = w) }
                                        }
                                    }
                                },
                                label = { Text("Width") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("config_screen_width")
                            )
                            IconButton(
                                onClick = {
                                    val oldW = p.screenWidth
                                    val oldH = p.screenHeight
                                    widthText = oldH.toString()
                                    heightText = oldW.toString()
                                    viewModel.updateProfile { it.copy(screenWidth = oldH, screenHeight = oldW) }
                                },
                                modifier = Modifier.testTag("config_swap_dimensions")
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = "Swap width and height")
                            }
                            OutlinedTextField(
                                value = heightText,
                                onValueChange = { raw ->
                                    val digits = raw.filter(Char::isDigit).take(4)
                                    heightText = digits
                                    val h = digits.toIntOrNull()
                                    if (h != null && h >= 16) {
                                        if (lockAspectRatio && p.screenHeight > 0) {
                                            val newW = (h.toFloat() * p.screenWidth / p.screenHeight).roundToInt().coerceAtLeast(16)
                                            widthText = newW.toString()
                                            viewModel.updateProfile { it.copy(screenWidth = newW, screenHeight = h) }
                                        } else {
                                            viewModel.updateProfile { it.copy(screenHeight = h) }
                                        }
                                    }
                                },
                                label = { Text("Height") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("config_screen_height")
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = lockAspectRatio, onCheckedChange = { lockAspectRatio = it })
                                Text("Lock aspect ratio", style = MaterialTheme.typography.bodyMedium)
                            }
                            OutlinedButton(
                                onClick = { presetsOpen = true },
                                modifier = Modifier.testTag("config_screen_presets")
                            ) {
                                Text("Presets")
                            }
                        }
                        ConfigSelectRow(
                            label = "Orientation",
                            value = ORIENTATION_LABELS.getOrElse(p.orientation) { ORIENTATION_LABELS[0] },
                            onClick = { choiceDialog = ConfigChoiceDialog.ORIENTATION }
                        )
                        ConfigSelectRow(
                            label = "Scale Type",
                            value = SCALE_TYPE_LABELS.getOrElse(p.screenScaleType) { SCALE_TYPE_LABELS[1] },
                            onClick = { choiceDialog = ConfigChoiceDialog.SCALE_TYPE }
                        )
                        OutlinedTextField(
                            value = ratioText,
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit).take(3)
                                ratioText = digits
                                val v = digits.toIntOrNull()
                                if (v != null && v in 10..300) {
                                    viewModel.updateProfile { it.copy(screenScaleRatio = v) }
                                }
                            },
                            label = { Text("Scale Ratio (%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        ConfigSelectRow(
                            label = "Screen Gravity",
                            value = GRAVITY_LABELS.getOrElse(p.screenGravity) { GRAVITY_LABELS[1] },
                            onClick = { choiceDialog = ConfigChoiceDialog.SCREEN_GRAVITY }
                        )
                        ConfigColorRow(
                            label = "Background Color",
                            rgb = p.screenBackgroundColor,
                            onClick = { colorTarget = ConfigColorTarget.SCREEN_BG }
                        )
                        ConfigSwitchRow(
                            label = "Bilinear Screen Filtering",
                            checked = p.screenFilter,
                            onCheckedChange = { v -> viewModel.updateProfile { it.copy(screenFilter = v) } }
                        )
                        ConfigSwitchRow(
                            label = "Force Fullscreen",
                            checked = p.forceFullscreen,
                            onCheckedChange = { v -> viewModel.updateProfile { it.copy(forceFullscreen = v) } }
                        )
                    }
                }

                item {
                    ConfigCard("Graphics & Performance") {
                        ConfigSelectRow(
                            label = "Graphics Mode",
                            value = GRAPHICS_MODE_LABELS.getOrElse(p.graphicsMode) { GRAPHICS_MODE_LABELS[1] },
                            onClick = { choiceDialog = ConfigChoiceDialog.GRAPHICS_MODE }
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                ConfigSelectRow(
                                    label = "Shader",
                                    value = p.shader?.name ?: "Identity (Sharp)",
                                    onClick = { choiceDialog = ConfigChoiceDialog.SHADER }
                                )
                            }
                            if (p.shader != null && p.shader?.fragment != null) {
                                IconButton(
                                    onClick = { shaderTuneOpen = true },
                                    modifier = Modifier.testTag("config_shader_tune")
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = "Tune shader")
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { onOpenConfigFiles("shaders") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("config_manage_shaders")
                        ) {
                            Text("Manage Custom Shaders")
                        }
                        ConfigSwitchRow(
                            label = "Parallel Screen Redraw",
                            checked = p.parallelRedrawScreen,
                            onCheckedChange = { v -> viewModel.updateProfile { it.copy(parallelRedrawScreen = v) } }
                        )
                        ConfigSwitchRow(
                            label = "Immediate Canvas Processing",
                            checked = p.immediateMode,
                            onCheckedChange = { v -> viewModel.updateProfile { it.copy(immediateMode = v) } }
                        )
                        ConfigSwitchRow(
                            label = "M3G Disable Lighting",
                            checked = p.m3gForceDisableLighting,
                            onCheckedChange = { v -> viewModel.updateProfile { it.copy(m3gForceDisableLighting = v) } }
                        )
                        ConfigSwitchRow(
                            label = "Show FPS Counter",
                            checked = p.showFps,
                            onCheckedChange = { v -> viewModel.updateProfile { it.copy(showFps = v) } }
                        )
                        OutlinedTextField(
                            value = fpsText,
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit).take(3)
                                fpsText = digits
                                val v = digits.toIntOrNull() ?: 0
                                viewModel.updateProfile { it.copy(fpsLimit = v.coerceIn(0, 240)) }
                            },
                            label = { Text("FPS Limit (0 = Unlimited)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                item {
                    ConfigCard("MIDP Fonts") {
                        ConfigSelectRow(
                            label = "Font Sizes (S / M / L)",
                            value = "${p.fontSizeSmall} / ${p.fontSizeMedium} / ${p.fontSizeLarge} px",
                            onClick = { fontSizesOpen = true }
                        )
                        ConfigSwitchRow(
                            label = "Apply Scaled Dimensions (sp)",
                            checked = p.fontApplyDimensions,
                            onCheckedChange = { v -> viewModel.updateProfile { it.copy(fontApplyDimensions = v) } }
                        )
                        ConfigSwitchRow(
                            label = "Font Anti-Aliasing",
                            checked = p.fontAA,
                            onCheckedChange = { v -> viewModel.updateProfile { it.copy(fontAA = v) } }
                        )
                    }
                }

                item {
                    ConfigCard("Input & Virtual Keyboard") {
                        ConfigSwitchRow(
                            label = "Touchscreen Input",
                            checked = p.touchInput,
                            onCheckedChange = { v -> viewModel.updateProfile { it.copy(touchInput = v) } }
                        )
                        ConfigSwitchRow(
                            label = "Show Virtual Keyboard",
                            checked = p.showKeyboard,
                            onCheckedChange = { v -> viewModel.updateProfile { it.copy(showKeyboard = v) } }
                        )
                        ConfigSelectRow(
                            label = "Virtual Keyboard Type",
                            value = VirtualKeyboardLayoutEngine.LAYOUT_NAMES.getOrElse(p.vkType) { "Numbers + Arrows" },
                            onClick = { choiceDialog = ConfigChoiceDialog.VK_TYPE }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.saveNow()
                                    onOpenKeyboardLayout()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("config_edit_vk_layout")
                            ) { Text("Edit Layout") }
                            OutlinedButton(
                                onClick = {
                                    viewModel.saveNow()
                                    onOpenKeyMapper()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("config_open_key_mapper")
                            ) { Text("Key Mapper") }
                        }
                        ConfigSelectRow(
                            label = "Key Codes Layout",
                            value = KEY_CODE_LAYOUT_LABELS.getOrElse(p.keyCodesLayout) { KEY_CODE_LAYOUT_LABELS[0] },
                            onClick = { choiceDialog = ConfigChoiceDialog.KEY_CODES_LAYOUT }
                        )
                        OutlinedButton(
                            onClick = {
                                viewModel.saveNow()
                                onOpenKeyCodes()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("config_custom_key_codes")
                        ) {
                            Text("Customize Key Codes")
                        }
                        ConfigSelectRow(
                            label = "Button Shape",
                            value = BUTTON_SHAPE_LABELS.getOrElse(p.vkButtonShape) { BUTTON_SHAPE_LABELS[2] },
                            onClick = { choiceDialog = ConfigChoiceDialog.BUTTON_SHAPE }
                        )
                        ConfigSelectRow(
                            label = "Keyboard Opacity",
                            value = "${(p.vkAlpha / 255f * 100f).roundToInt()}%",
                            onClick = { opacityOpen = true }
                        )
                        ConfigSwitchRow(
                            label = "Force Opacity Over Screen",
                            checked = p.vkForceOpacity,
                            onCheckedChange = { v -> viewModel.updateProfile { it.copy(vkForceOpacity = v) } }
                        )
                        ConfigSwitchRow(
                            label = "Haptic Key Feedback",
                            checked = p.vkFeedback,
                            onCheckedChange = { v -> viewModel.updateProfile { it.copy(vkFeedback = v) } }
                        )
                        OutlinedTextField(
                            value = delayText,
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit).take(4)
                                delayText = digits
                                val v = digits.toIntOrNull() ?: 0
                                viewModel.updateProfile { it.copy(vkHideDelay = v) }
                            },
                            label = { Text("Auto-Hide Delay (ms, 0 = Never)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        ConfigColorRow("Key Background", p.vkBgColor) { colorTarget = ConfigColorTarget.VK_BG }
                        ConfigColorRow("Key Background (Pressed)", p.vkBgColorSelected) { colorTarget = ConfigColorTarget.VK_BG_SELECTED }
                        ConfigColorRow("Key Foreground", p.vkFgColor) { colorTarget = ConfigColorTarget.VK_FG }
                        ConfigColorRow("Key Foreground (Pressed)", p.vkFgColorSelected) { colorTarget = ConfigColorTarget.VK_FG_SELECTED }
                        ConfigColorRow("Key Outline", p.vkOutlineColor) { colorTarget = ConfigColorTarget.VK_OUTLINE }
                    }
                }

                item {
                    ConfigCard("Audio & System") {
                        ConfigSelectRow(
                            label = "MIDI Soundbank",
                            value = p.soundBank ?: "Built-in Default",
                            onClick = { choiceDialog = ConfigChoiceDialog.SOUNDBANK }
                        )
                        OutlinedButton(
                            onClick = { onOpenConfigFiles("soundbanks") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("config_manage_soundbanks")
                        ) {
                            Text("Manage Soundbanks")
                        }
                        ConfigSwitchRow(
                            label = "Disable Pause on Focus Loss",
                            checked = p.disablePause,
                            onCheckedChange = { v -> viewModel.updateProfile { it.copy(disablePause = v) } }
                        )
                        OutlinedTextField(
                            value = sysPropsText,
                            onValueChange = { text ->
                                sysPropsText = text
                                viewModel.updateProfile { it.copy(systemProperties = text) }
                            },
                            label = { Text("System Properties (key: value)") },
                            minLines = 3,
                            maxLines = 8,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("config_sys_props")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { charsetOpen = true },
                                modifier = Modifier.weight(1f)
                            ) { Text("Select Encoding") }
                            OutlinedButton(
                                onClick = {
                                    val normalized = ProfilesRepository.normalizeSystemProperties(sysPropsText)
                                    sysPropsText = normalized
                                    viewModel.updateProfile { it.copy(systemProperties = normalized) }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Normalize") }
                        }
                    }
                }
            }
        }
    }

    val p = profile ?: return

    if (presetsOpen) {
        ScreenPresetsDialog(
            customPresets = globalSettings.customResolutionPresets,
            onSelect = { w, h -> viewModel.updateProfile { it.copy(screenWidth = w, screenHeight = h) } },
            onAddCustom = viewModel::addCustomResolution,
            onUpdateCustom = viewModel::updateCustomResolution,
            onDeleteCustom = viewModel::deleteCustomResolution,
            onDismiss = { presetsOpen = false }
        )
    }

    when (choiceDialog) {
        ConfigChoiceDialog.ORIENTATION -> SingleChoiceListDialog(
            title = "Screen Orientation",
            options = ORIENTATION_LABELS,
            selectedIndex = p.orientation,
            onSelect = { idx -> viewModel.updateProfile { it.copy(orientation = idx) } },
            onDismiss = { choiceDialog = null }
        )
        ConfigChoiceDialog.SCALE_TYPE -> SingleChoiceListDialog(
            title = "Scale Type",
            options = SCALE_TYPE_LABELS,
            selectedIndex = p.screenScaleType,
            onSelect = { idx ->
                viewModel.updateProfile {
                    it.copy(
                        screenScaleType = idx,
                        screenScaleToFit = idx > 0,
                        screenKeepAspectRatio = idx == 1
                    )
                }
            },
            onDismiss = { choiceDialog = null }
        )
        ConfigChoiceDialog.SCREEN_GRAVITY -> SingleChoiceListDialog(
            title = "Screen Gravity",
            options = GRAVITY_LABELS,
            selectedIndex = p.screenGravity,
            onSelect = { idx -> viewModel.updateProfile { it.copy(screenGravity = idx) } },
            onDismiss = { choiceDialog = null }
        )
        ConfigChoiceDialog.GRAPHICS_MODE -> SingleChoiceListDialog(
            title = "Graphics Mode",
            options = GRAPHICS_MODE_LABELS,
            selectedIndex = p.graphicsMode,
            onSelect = { idx -> viewModel.updateProfile { it.copy(graphicsMode = idx, hwAcceleration = idx == 1) } },
            onDismiss = { choiceDialog = null }
        )
        ConfigChoiceDialog.SHADER -> {
            val selectedIdx = shaders.indexOfFirst { it.name == p.shader?.name }.coerceAtLeast(0)
            SingleChoiceListDialog(
                title = "Select Shader",
                options = shaders.map { "${it.name ?: "Unnamed"} (${it.author ?: "unknown"})" },
                selectedIndex = selectedIdx,
                onSelect = { idx ->
                    val chosen = shaders.getOrNull(idx)
                    viewModel.updateProfile {
                        it.copy(shader = if (chosen?.fragment == null) null else chosen.apply { ensureDefaultValues() })
                    }
                },
                onDismiss = { choiceDialog = null }
            )
        }
        ConfigChoiceDialog.VK_TYPE -> SingleChoiceListDialog(
            title = "Virtual Keyboard Type",
            options = VirtualKeyboardLayoutEngine.LAYOUT_NAMES,
            selectedIndex = p.vkType,
            onSelect = { idx -> viewModel.updateProfile { it.copy(vkType = idx) } },
            onDismiss = { choiceDialog = null }
        )
        ConfigChoiceDialog.KEY_CODES_LAYOUT -> SingleChoiceListDialog(
            title = "Key Codes Layout",
            options = KEY_CODE_LAYOUT_LABELS,
            selectedIndex = p.keyCodesLayout,
            onSelect = { idx -> viewModel.updateProfile { it.copy(keyCodesLayout = idx) } },
            onDismiss = { choiceDialog = null }
        )
        ConfigChoiceDialog.BUTTON_SHAPE -> SingleChoiceListDialog(
            title = "Button Shape",
            options = BUTTON_SHAPE_LABELS,
            selectedIndex = p.vkButtonShape,
            onSelect = { idx -> viewModel.updateProfile { it.copy(vkButtonShape = idx) } },
            onDismiss = { choiceDialog = null }
        )
        ConfigChoiceDialog.SOUNDBANK -> {
            val options = listOf("Built-in Default") + soundbanks
            val currentIdx = p.soundBank?.let { sb -> options.indexOf(sb) }?.takeIf { it >= 0 } ?: 0
            SingleChoiceListDialog(
                title = "MIDI Soundbank",
                options = options,
                selectedIndex = currentIdx,
                onSelect = { idx ->
                    val sb = if (idx == 0) null else options[idx]
                    viewModel.updateProfile { it.copy(soundBank = sb) }
                },
                onDismiss = { choiceDialog = null }
            )
        }
        null -> Unit
    }

    colorTarget?.let { target ->
        val (dialogTitle, initialRgb) = when (target) {
            ConfigColorTarget.SCREEN_BG -> "Screen Background" to p.screenBackgroundColor
            ConfigColorTarget.VK_BG -> "Key Background" to p.vkBgColor
            ConfigColorTarget.VK_BG_SELECTED -> "Key Background (Pressed)" to p.vkBgColorSelected
            ConfigColorTarget.VK_FG -> "Key Foreground" to p.vkFgColor
            ConfigColorTarget.VK_FG_SELECTED -> "Key Foreground (Pressed)" to p.vkFgColorSelected
            ConfigColorTarget.VK_OUTLINE -> "Key Outline" to p.vkOutlineColor
        }
        HexColorPickerDialog(
            title = dialogTitle,
            initialRgb = initialRgb,
            onDismiss = { colorTarget = null },
            onConfirm = { rgb ->
                colorTarget = null
                viewModel.updateProfile {
                    when (target) {
                        ConfigColorTarget.SCREEN_BG -> it.copy(screenBackgroundColor = rgb)
                        ConfigColorTarget.VK_BG -> it.copy(vkBgColor = rgb)
                        ConfigColorTarget.VK_BG_SELECTED -> it.copy(vkBgColorSelected = rgb)
                        ConfigColorTarget.VK_FG -> it.copy(vkFgColor = rgb)
                        ConfigColorTarget.VK_FG_SELECTED -> it.copy(vkFgColorSelected = rgb)
                        ConfigColorTarget.VK_OUTLINE -> it.copy(vkOutlineColor = rgb)
                    }
                }
            }
        )
    }

    if (fontSizesOpen) {
        FontSizesDialog(
            small = p.fontSizeSmall,
            medium = p.fontSizeMedium,
            large = p.fontSizeLarge,
            onApply = { s, m, l -> viewModel.updateProfile { it.copy(fontSizeSmall = s, fontSizeMedium = m, fontSizeLarge = l) } },
            onDismiss = { fontSizesOpen = false }
        )
    }

    if (shaderTuneOpen && p.shader != null) {
        ShaderTuneDialog(
            shader = p.shader!!,
            onApply = { vals ->
                val updatedShader = p.shader!!.copy(values = vals)
                viewModel.updateProfile { it.copy(shader = updatedShader) }
            },
            onDismiss = { shaderTuneOpen = false }
        )
    }

    if (opacityOpen) {
        OpacitySliderDialog(
            currentAlpha = p.vkAlpha,
            onApply = { alpha -> viewModel.updateProfile { it.copy(vkAlpha = alpha) } },
            onDismiss = { opacityOpen = false }
        )
    }

    if (charsetOpen) {
        CharsetPickerDialog(
            onSelect = { charset ->
                val lines = p.systemProperties.lines().filterNot { it.startsWith("microedition.encoding:") }
                val updated = (lines.filter { it.isNotBlank() } + "microedition.encoding: $charset").joinToString("\n") + "\n"
                viewModel.updateProfile { it.copy(systemProperties = updated) }
            },
            onDismiss = { charsetOpen = false }
        )
    }

    if (loadProfileOpen) {
        LoadProfileDialog(
            profiles = profiles,
            onConfirm = { summary, cfg, layout -> viewModel.loadFromProfile(summary, cfg, layout) },
            onDismiss = { loadProfileOpen = false }
        )
    }

    if (saveProfileOpen) {
        SaveProfileDialog(
            onConfirm = { name, cfg, layout -> viewModel.saveAsProfile(name, cfg, layout) },
            onDismiss = { saveProfileOpen = false }
        )
    }

    if (resetSettingsConfirmOpen) {
        ConfirmDialog(
            title = stringResource(R.string.action_reset_settings),
            message = "Reset all configuration options back to default values?",
            confirmLabel = stringResource(R.string.action_reset),
            onDismiss = { resetSettingsConfirmOpen = false },
            onConfirm = {
                resetSettingsConfirmOpen = false
                viewModel.resetSettings()
            }
        )
    }

    if (clearDataConfirmOpen) {
        ConfirmDialog(
            title = stringResource(R.string.action_clear_data),
            message = "Erase saved RMS records and private files for this MIDlet?",
            confirmLabel = stringResource(R.string.action_delete),
            onDismiss = { clearDataConfirmOpen = false },
            onConfirm = {
                clearDataConfirmOpen = false
                viewModel.clearAppData()
            }
        )
    }
}

@Composable
private fun ConfigCard(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun ConfigSelectRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ConfigSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp, horizontal = 4.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ConfigColorRow(label: String, rgb: Int, onClick: () -> Unit) {
    val clean = rgb and 0xFFFFFF
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                "#%06X".format(clean),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF000000.toInt() or clean))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
        )
    }
}

private val ORIENTATION_LABELS = listOf("Auto", "Landscape", "Portrait", "Sensor Landscape", "Sensor Portrait")
private val SCALE_TYPE_LABELS = listOf("None (1:1)", "Fit (Keep Aspect)", "Stretch / Crop Fill")
private val GRAVITY_LABELS = listOf("Left / Top", "Center", "Right / Bottom")
private val GRAPHICS_MODE_LABELS = listOf("Software (Canvas)", "OpenGL ES (Hardware)", "OpenGL ES + Shader")
private val KEY_CODE_LAYOUT_LABELS = listOf("Default (MIDP)", "Siemens", "Motorola", "Custom", "Nokia E62")
private val BUTTON_SHAPE_LABELS = listOf("Oval", "Rectangle", "Rounded Rectangle")
