package ru.playsoftware.j2meloader.ui.screens

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.os.Build
import android.os.Environment
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.playsoftware.j2meloader.R
import ru.playsoftware.j2meloader.data.installer.Descriptor
import ru.playsoftware.j2meloader.data.installer.MidletEntry
import ru.playsoftware.j2meloader.data.model.AppItem
import ru.playsoftware.j2meloader.data.model.MidpKeys
import ru.playsoftware.j2meloader.data.model.ProfileModel
import ru.playsoftware.j2meloader.data.storage.ProfilesRepository
import ru.playsoftware.j2meloader.data.storage.VirtualKeyState
import ru.playsoftware.j2meloader.data.storage.VirtualKeyboardLayoutEngine
import ru.playsoftware.j2meloader.data.storage.WorkDirManager
import ru.playsoftware.j2meloader.ui.MainViewModel
import ru.playsoftware.j2meloader.ui.components.ConfirmDialog
import ru.playsoftware.j2meloader.ui.theme.JetBrainsMonoFamily
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile
import kotlin.math.roundToInt

private data class RunnerArchiveData(
    val app: AppItem,
    val profile: ProfileModel,
    val descriptor: Descriptor?,
    val midlets: List<MidletEntry>,
    val iconBitmap: Bitmap?,
    val resourceNames: List<String>,
    val previewImages: List<Pair<String, Bitmap>>
)

@Composable
fun MidletRunnerScreen(
    appId: Int,
    viewModel: MainViewModel,
    onBackToLibrary: () -> Unit,
    onOpenSettings: (AppItem) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val globalSettings by viewModel.globalSettings.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var archiveData by remember { mutableStateOf<RunnerArchiveData?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(appId) {
        withContext(Dispatchers.IO) {
            val app = viewModel.getAppById(appId)
            if (app == null) {
                loadError = "MIDlet package not found"
                return@withContext
            }
            val configDir = WorkDirManager.getAppConfigDir(context, app.path)
            val profile = ProfilesRepository.loadOrDefault(context, configDir, globalSettings.defaultProfile)
            val appDir = app.getAppDir(WorkDirManager.getAppsDir(context))
            val manifestFile = File(appDir, WorkDirManager.MIDLET_MANIFEST_FILE)
            val descriptor = if (manifestFile.isFile) {
                runCatching { Descriptor.fromFile(manifestFile, false) }.getOrNull()
            } else null
            val iconBitmap = app.getIconFile(WorkDirManager.getAppsDir(context))
                ?.takeIf { it.isFile }
                ?.let { BitmapFactory.decodeFile(it.absolutePath) }

            val resJar = File(appDir, WorkDirManager.MIDLET_RES_FILE)
            val entries = mutableListOf<String>()
            val previews = mutableListOf<Pair<String, Bitmap>>()
            if (resJar.isFile) {
                runCatching {
                    ZipFile(resJar).use { zip ->
                        val it = zip.entries()
                        while (it.hasMoreElements()) {
                            val entry = it.nextElement()
                            if (entry.isDirectory) continue
                            entries.add(entry.name)
                            val lower = entry.name.lowercase()
                            if (previews.size < 8 && (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".gif"))) {
                                zip.getInputStream(entry).use { stream ->
                                    BitmapFactory.decodeStream(stream)?.let { bmp ->
                                        previews.add(entry.name to bmp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val midlets = descriptor?.listMidlets().orEmpty()
                .ifEmpty { listOf(MidletEntry(app.title, app.imagePath, "MIDlet")) }

            archiveData = RunnerArchiveData(
                app = app,
                profile = profile,
                descriptor = descriptor,
                midlets = midlets,
                iconBitmap = iconBitmap,
                resourceNames = entries.sorted(),
                previewImages = previews
            )
        }
    }

    if (loadError != null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(loadError!!, style = MaterialTheme.typography.titleMedium)
                Button(onClick = onBackToLibrary) { Text("Back to Library") }
            }
        }
        return
    }

    val loaded = archiveData
    if (loaded == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    var profile by remember(loaded) { mutableStateOf(loaded.profile) }
    val vkEngine = remember(loaded) { VirtualKeyboardLayoutEngine(profile) }
    var selectedMidletIdx by remember { mutableIntStateOf(0) }
    var selectMidletDialogOpen by remember { mutableStateOf(loaded.midlets.size > 1) }

    var editLayoutMode by remember { mutableStateOf(false) }
    var editScaleMode by remember { mutableStateOf(false) }
    var showKeyboard by remember(profile.showKeyboard) { mutableStateOf(profile.showKeyboard) }
    var orientationLocked by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var presetDialogOpen by remember { mutableStateOf(false) }
    var hideButtonsOpen by remember { mutableStateOf(false) }
    var fpsLimitDialogOpen by remember { mutableStateOf(false) }
    var exitConfirmOpen by remember { mutableStateOf(false) }

    var surfaceSize by remember { mutableStateOf(IntSize.Zero) }
    var vkRevision by remember { mutableIntStateOf(0) }
    var lastActivityMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var vkAutoHidden by remember { mutableStateOf(false) }

    // Canvas simulation state driven by real MIDP keypad, touch, and resource inspection
    var cursorX by remember { mutableFloatStateOf(0.5f) }
    var cursorY by remember { mutableFloatStateOf(0.5f) }
    var activeViewTab by remember { mutableIntStateOf(0) } // 0 = Canvas Stage, 1 = Suite & Assets
    var activeResourceIdx by remember { mutableIntStateOf(0) }
    val activeKeys = remember { mutableStateListOf<Int>() }
    val eventLog = remember { mutableStateListOf<String>() }
    var fpsDisplay by remember { mutableIntStateOf(0) }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    // Window flags: keepScreenOn, orientation, status bar
    DisposableEffect(activity, globalSettings.keepScreenOn, globalSettings.showStatusBar, profile.orientation, orientationLocked) {
        if (activity != null) {
            if (globalSettings.keepScreenOn) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            if (!globalSettings.showStatusBar) {
                controller.hide(WindowInsetsCompat.Type.statusBars())
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                controller.show(WindowInsetsCompat.Type.statusBars())
            }
            if (!orientationLocked) {
                activity.requestedOrientation = when (profile.orientation) {
                    1 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    2 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    3 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    4 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
        }
        onDispose {
            if (activity != null) {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                    .show(WindowInsetsCompat.Type.statusBars())
            }
        }
    }

    // FPS ticker + VK auto-hide timer
    LaunchedEffect(profile.fpsLimit, profile.vkHideDelay) {
        var frames = 0
        var lastSecond = System.currentTimeMillis()
        while (isActive) {
            val targetFps = if (profile.fpsLimit > 0) profile.fpsLimit else 60
            val frameDelay = (1000L / targetFps).coerceAtLeast(8L)
            delay(frameDelay)
            frames++
            val now = System.currentTimeMillis()
            if (now - lastSecond >= 1000L) {
                fpsDisplay = frames
                frames = 0
                lastSecond = now
            }
            if (profile.vkHideDelay > 0 && !editLayoutMode && now - lastActivityMs > profile.vkHideDelay) {
                vkAutoHidden = true
            }
            // Apply held directional movement smoothly
            val step = 0.015f
            if (MidpKeys.KEY_UP in activeKeys) cursorY = (cursorY - step).coerceIn(0.08f, 0.92f)
            if (MidpKeys.KEY_DOWN in activeKeys) cursorY = (cursorY + step).coerceIn(0.08f, 0.92f)
            if (MidpKeys.KEY_LEFT in activeKeys) cursorX = (cursorX - step).coerceIn(0.08f, 0.92f)
            if (MidpKeys.KEY_RIGHT in activeKeys) cursorX = (cursorX + step).coerceIn(0.08f, 0.92f)
        }
    }

    fun pushLog(line: String) {
        eventLog.add(0, line)
        if (eventLog.size > 6) eventLog.removeAt(eventLog.lastIndex)
    }

    fun dispatchMidpKey(rawCode: Int, pressed: Boolean) {
        lastActivityMs = System.currentTimeMillis()
        vkAutoHidden = false
        val effective = MidpKeys.resolveEffectiveKeyCode(rawCode, profile.keyCodesLayout, profile.keyCodeMap)
        if (pressed) {
            if (rawCode == MidpKeys.KEY_OPTIONS_MENU) {
                menuOpen = true
                return
            }
            if (rawCode !in activeKeys) activeKeys.add(rawCode)
            if (globalSettings.vibrationEnabled && profile.vkFeedback) {
                vibrateShort(context)
            }
            when (rawCode) {
                MidpKeys.KEY_SOFT_LEFT -> activeViewTab = 0
                MidpKeys.KEY_SOFT_RIGHT -> activeViewTab = 1
                MidpKeys.KEY_FIRE -> {
                    if (loaded.previewImages.isNotEmpty()) {
                        activeResourceIdx = (activeResourceIdx + 1) % loaded.previewImages.size
                    }
                }
                MidpKeys.KEY_NUM0 -> {
                    cursorX = 0.5f
                    cursorY = 0.5f
                }
            }
            pushLog("keyPressed($effective)")
        } else {
            activeKeys.remove(rawCode)
            pushLog("keyReleased($effective)")
        }
    }

    fun computeVirtualScreenRect(containerW: Float, containerH: Float): RectF {
        if (containerW <= 0f || containerH <= 0f) return RectF()
        val vw = profile.screenWidth.coerceAtLeast(16).toFloat()
        val vh = profile.screenHeight.coerceAtLeast(16).toFloat()
        val scalePct = (profile.screenScaleRatio.coerceIn(10, 300) / 100f)

        val (drawW, drawH) = when (profile.screenScaleType) {
            0 -> vw * scalePct to vh * scalePct // None / 1:1
            2 -> containerW * scalePct to containerH * scalePct // Stretch
            else -> {
                val factor = minOf(containerW / vw, containerH / vh) * scalePct
                vw * factor to vh * factor
            }
        }
        val left = when (profile.screenGravity) {
            0 -> 0f
            2 -> (containerW - drawW).coerceAtLeast(0f)
            else -> (containerW - drawW) / 2f
        }
        val top = when (profile.screenGravity) {
            0 -> 0f
            2 -> (containerH - drawH).coerceAtLeast(0f)
            else -> (containerH - drawH) / 2f
        }
        return RectF(left, top, left + drawW, top + drawH)
    }

    BackHandler {
        if (editLayoutMode) {
            editLayoutMode = false
            vkEngine.saveLayout()
        } else {
            exitConfirmOpen = true
        }
    }

    val currentMap = remember(profile.keyMappings) {
        profile.keyMappings?.toMap() ?: MidpKeys.defaultAndroidKeyMap()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .let {
                if (globalSettings.addCutoutArea) it else it.windowInsetsPadding(WindowInsets.safeDrawing)
            }
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                val mapped = currentMap[native.keyCode]
                if (mapped != null) {
                    when (keyEvent.type) {
                        KeyEventType.KeyDown -> {
                            dispatchMidpKey(mapped, true)
                            true
                        }
                        KeyEventType.KeyUp -> {
                            dispatchMidpKey(mapped, false)
                            true
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (globalSettings.showActionBar) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    tonalElevation = 2.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 10.dp)
                    ) {
                        Text(
                            text = loaded.midlets.getOrNull(selectedMidletIdx)?.title ?: loaded.app.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { showKeyboard = !showKeyboard },
                            modifier = Modifier.testTag("runner_toggle_vk")
                        ) {
                            Icon(
                                Icons.Default.Keyboard,
                                contentDescription = "Toggle virtual keyboard",
                                tint = if (showKeyboard) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val saved = saveRunnerScreenshot(
                                        context,
                                        loaded,
                                        profile,
                                        globalSettings.rawScreenshotMode
                                    )
                                    snackbarHostState.showSnackbar(
                                        if (saved) "Screenshot saved to Pictures" else "Failed to save screenshot"
                                    )
                                }
                            },
                            modifier = Modifier.testTag("runner_screenshot")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = "Take screenshot")
                        }
                        Box {
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.testTag("runner_menu_button")
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Emulator menu")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (editLayoutMode) "Finish Layout Edit" else "Edit Key Layout") },
                                    onClick = {
                                        menuOpen = false
                                        editLayoutMode = !editLayoutMode
                                        if (!editLayoutMode) vkEngine.saveLayout()
                                    }
                                )
                                if (editLayoutMode) {
                                    DropdownMenuItem(
                                        text = { Text(if (editScaleMode) "Switch to Move Mode" else "Switch to Scale Mode") },
                                        onClick = {
                                            menuOpen = false
                                            editScaleMode = !editScaleMode
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Switch Keyboard Preset") },
                                    onClick = {
                                        menuOpen = false
                                        presetDialogOpen = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Hide / Show Keys") },
                                    leadingIcon = { Icon(Icons.Default.Visibility, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        hideButtonsOpen = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (orientationLocked) "Unlock Orientation" else "Lock Orientation") },
                                    leadingIcon = { Icon(Icons.Default.ScreenRotation, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        orientationLocked = !orientationLocked
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("FPS Limit (${if (profile.fpsLimit == 0) "Off" else profile.fpsLimit})") },
                                    leadingIcon = { Icon(Icons.Default.Speed, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        fpsLimitDialogOpen = true
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("MIDlet Settings") },
                                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onOpenSettings(loaded.app)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Exit MIDlet") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        exitConfirmOpen = true
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Virtual Display + Virtual Keyboard Overlay Surface
            var dragKeyIdx by remember { mutableIntStateOf(-1) }
            var dragScaleGroup by remember { mutableIntStateOf(-1) }
            var origLeft by remember { mutableFloatStateOf(0f) }
            var origTop by remember { mutableFloatStateOf(0f) }
            var origSX by remember { mutableFloatStateOf(1f) }
            var origSY by remember { mutableFloatStateOf(1f) }
            var dragSumX by remember { mutableFloatStateOf(0f) }
            var dragSumY by remember { mutableFloatStateOf(0f) }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { sz ->
                        surfaceSize = sz
                        val vRect = computeVirtualScreenRect(sz.width.toFloat(), sz.height.toFloat())
                        vkEngine.computeLayout(sz.width.toFloat(), sz.height.toFloat(), vRect)
                        vkRevision++
                    }
                    .then(
                        if (editLayoutMode) {
                            Modifier.pointerInput(editScaleMode, surfaceSize) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        val hit = vkEngine.keys.lastOrNull { it.visible && it.rect.contains(offset.x, offset.y) }
                                        if (hit != null) {
                                            if (editScaleMode) {
                                                dragScaleGroup = vkEngine.findGroupForKey(hit.index)
                                                if (dragScaleGroup >= 0) {
                                                    origSX = vkEngine.keyScales[dragScaleGroup * 2]
                                                    origSY = vkEngine.keyScales[dragScaleGroup * 2 + 1]
                                                }
                                            } else {
                                                dragKeyIdx = hit.index
                                                origLeft = hit.rect.left
                                                origTop = hit.rect.top
                                            }
                                            dragSumX = 0f
                                            dragSumY = 0f
                                        }
                                    },
                                    onDragEnd = {
                                        dragKeyIdx = -1
                                        dragScaleGroup = -1
                                        vkEngine.saveLayout()
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragSumX += dragAmount.x
                                        dragSumY += dragAmount.y
                                        val w = surfaceSize.width.toFloat()
                                        val h = surfaceSize.height.toFloat()
                                        if (editScaleMode && dragScaleGroup >= 0) {
                                            vkEngine.scaleGroup(dragScaleGroup, origSX + dragSumX / 180f, origSY + dragSumY / 180f, w, h)
                                            vkRevision++
                                        } else if (!editScaleMode && dragKeyIdx >= 0) {
                                            vkEngine.moveKey(dragKeyIdx, origLeft + dragSumX, origTop + dragSumY, RectF(0f, 0f, w, h))
                                            vkRevision++
                                        }
                                    }
                                )
                            }
                        } else {
                            Modifier.pointerInput(showKeyboard, vkAutoHidden, profile.touchInput, surfaceSize) {
                                val pressedByPointer = mutableMapOf<Long, VirtualKeyState>()
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val vRect = computeVirtualScreenRect(surfaceSize.width.toFloat(), surfaceSize.height.toFloat())
                                        for (change in event.changes) {
                                            val pos = change.position
                                            val pid = change.id.value
                                            when (event.type) {
                                                PointerEventType.Press -> {
                                                    lastActivityMs = System.currentTimeMillis()
                                                    vkAutoHidden = false
                                                    val hit = if (showKeyboard) {
                                                        vkEngine.keys.lastOrNull { it.visible && it.rect.contains(pos.x, pos.y) }
                                                    } else null
                                                    if (hit != null) {
                                                        hit.selected = true
                                                        pressedByPointer[pid] = hit
                                                        dispatchMidpKey(hit.keyCode, true)
                                                        if (hit.secondKeyCode != 0) dispatchMidpKey(hit.secondKeyCode, true)
                                                        vkRevision++
                                                    } else if (profile.touchInput && vRect.contains(pos.x, pos.y)) {
                                                        cursorX = ((pos.x - vRect.left) / vRect.width()).coerceIn(0.05f, 0.95f)
                                                        cursorY = ((pos.y - vRect.top) / vRect.height()).coerceIn(0.05f, 0.95f)
                                                        val px = (cursorX * profile.screenWidth).roundToInt()
                                                        val py = (cursorY * profile.screenHeight).roundToInt()
                                                        pushLog("pointerPressed($px, $py)")
                                                    }
                                                }
                                                PointerEventType.Move -> {
                                                    val prevHit = pressedByPointer[pid]
                                                    if (prevHit != null) {
                                                        val newHit = vkEngine.keys.lastOrNull { it.visible && it.rect.contains(pos.x, pos.y) }
                                                        if (newHit != prevHit) {
                                                            prevHit.selected = false
                                                            dispatchMidpKey(prevHit.keyCode, false)
                                                            if (prevHit.secondKeyCode != 0) dispatchMidpKey(prevHit.secondKeyCode, false)
                                                            if (newHit != null) {
                                                                newHit.selected = true
                                                                pressedByPointer[pid] = newHit
                                                                dispatchMidpKey(newHit.keyCode, true)
                                                                if (newHit.secondKeyCode != 0) dispatchMidpKey(newHit.secondKeyCode, true)
                                                            } else {
                                                                pressedByPointer.remove(pid)
                                                            }
                                                            vkRevision++
                                                        }
                                                    } else if (profile.touchInput && vRect.contains(pos.x, pos.y) && change.pressed) {
                                                        cursorX = ((pos.x - vRect.left) / vRect.width()).coerceIn(0.05f, 0.95f)
                                                        cursorY = ((pos.y - vRect.top) / vRect.height()).coerceAtLeast(0.05f)
                                                    }
                                                }
                                                PointerEventType.Release -> {
                                                    val prevHit = pressedByPointer.remove(pid)
                                                    if (prevHit != null) {
                                                        prevHit.selected = false
                                                        dispatchMidpKey(prevHit.keyCode, false)
                                                        if (prevHit.secondKeyCode != 0) dispatchMidpKey(prevHit.secondKeyCode, false)
                                                        vkRevision++
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    )
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_VARIABLE")
                    val tick = vkRevision
                    val vRect = computeVirtualScreenRect(size.width, size.height)
                    val screenBg = Color(0xFF000000.toInt() or (profile.screenBackgroundColor and 0xFFFFFF))

                    // Virtual MIDP Canvas viewport
                    drawRect(
                        color = screenBg,
                        topLeft = Offset(vRect.left, vRect.top),
                        size = Size(vRect.width(), vRect.height())
                    )

                    if (vRect.width() > 20f && vRect.height() > 20f) {
                        val nativeCanvas = drawContext.canvas.nativeCanvas
                        nativeCanvas.save()
                        nativeCanvas.clipRect(vRect)

                        val titlePaint = android.graphics.Paint().apply {
                            isAntiAlias = profile.fontAA
                            color = android.graphics.Color.rgb(15, 23, 42)
                            textSize = (vRect.height() * 0.055f).coerceIn(14f, 34f)
                            isFakeBoldText = true
                        }
                        val bodyPaint = android.graphics.Paint().apply {
                            isAntiAlias = profile.fontAA
                            color = android.graphics.Color.rgb(30, 41, 59)
                            textSize = (vRect.height() * 0.04f).coerceIn(12f, 24f)
                        }

                        // Softkey header bar inside virtual LCD
                        val barH = vRect.height() * 0.11f
                        drawRect(
                            color = Color(0xFF0F172A),
                            topLeft = Offset(vRect.left, vRect.top),
                            size = Size(vRect.width(), barH)
                        )
                        val barPaint = android.graphics.Paint().apply {
                            isAntiAlias = profile.fontAA
                            color = android.graphics.Color.rgb(34, 211, 238)
                            textSize = (barH * 0.52f).coerceIn(12f, 26f)
                        }
                        nativeCanvas.drawText(
                            loaded.midlets.getOrNull(selectedMidletIdx)?.title ?: loaded.app.title,
                            vRect.left + 14f,
                            vRect.top + barH * 0.68f,
                            barPaint
                        )

                        if (activeViewTab == 0) {
                            // Interactive MIDP 2.0 Canvas Stage
                            val cx = vRect.left + vRect.width() * cursorX
                            val cy = vRect.top + barH + (vRect.height() - barH * 2) * cursorY

                            loaded.previewImages.getOrNull(activeResourceIdx)?.let { (_, bmp) ->
                                val maxImg = minOf(vRect.width(), vRect.height()) * 0.34f
                                val scale = minOf(maxImg / bmp.width.coerceAtLeast(1), maxImg / bmp.height.coerceAtLeast(1))
                                val dw = (bmp.width * scale).roundToInt().coerceAtLeast(16)
                                val dh = (bmp.height * scale).roundToInt().coerceAtLeast(16)
                                drawImage(
                                    image = bmp.asImageBitmap(),
                                    dstOffset = IntOffset((cx - dw / 2f).roundToInt(), (cy - dh / 2f).roundToInt()),
                                    dstSize = IntSize(dw, dh)
                                )
                            } ?: loaded.iconBitmap?.let { bmp ->
                                val sz = (minOf(vRect.width(), vRect.height()) * 0.2f).roundToInt().coerceAtLeast(24)
                                drawImage(
                                    image = bmp.asImageBitmap(),
                                    dstOffset = IntOffset((cx - sz / 2f).roundToInt(), (cy - sz / 2f).roundToInt()),
                                    dstSize = IntSize(sz, sz)
                                )
                            } ?: run {
                                drawCircle(
                                    color = Color(0xFF0284C7),
                                    radius = minOf(vRect.width(), vRect.height()) * 0.08f,
                                    center = Offset(cx, cy)
                                )
                            }

                            nativeCanvas.drawText(
                                "${profile.screenWidth}x${profile.screenHeight} • ${loaded.resourceNames.size} JAR entries",
                                vRect.left + 12f,
                                vRect.top + barH + 34f,
                                titlePaint
                            )
                            val logLine = eventLog.firstOrNull() ?: "Use D-Pad / Touch / Fire(F) to inspect sprites"
                            nativeCanvas.drawText(
                                logLine,
                                vRect.left + 12f,
                                vRect.top + barH + 66f,
                                bodyPaint
                            )
                        } else {
                            // Suite & Resources Tab (triggered by Right Softkey)
                            nativeCanvas.drawText(
                                "Vendor: ${loaded.app.author} (v${loaded.app.version})",
                                vRect.left + 12f,
                                vRect.top + barH + 36f,
                                titlePaint
                            )
                            loaded.resourceNames.take(8).forEachIndexed { idx, resName ->
                                nativeCanvas.drawText(
                                    "• $resName",
                                    vRect.left + 14f,
                                    vRect.top + barH + 70f + idx * (bodyPaint.textSize * 1.4f),
                                    bodyPaint
                                )
                            }
                        }

                        // Softkey Footer Bar
                        drawRect(
                            color = Color(0xFF0F172A),
                            topLeft = Offset(vRect.left, vRect.bottom - barH),
                            size = Size(vRect.width(), barH)
                        )
                        nativeCanvas.drawText("Canvas", vRect.left + 12f, vRect.bottom - barH * 0.3f, barPaint)
                        val rightText = "Resources"
                        val rw = barPaint.measureText(rightText)
                        nativeCanvas.drawText(rightText, vRect.right - rw - 12f, vRect.bottom - barH * 0.3f, barPaint)
                        nativeCanvas.restore()
                    }

                    // Virtual Keyboard Overlay
                    if (showKeyboard && (!vkAutoHidden || editLayoutMode)) {
                        val bgBase = profile.vkBgColor and 0xFFFFFF
                        val bgSel = profile.vkBgColorSelected and 0xFFFFFF
                        val fgBase = (0xFF shl 24) or (profile.vkFgColor and 0xFFFFFF)
                        val fgSel = (0xFF shl 24) or (profile.vkFgColorSelected and 0xFFFFFF)
                        val outline = Color(0xFF000000.toInt() or (profile.vkOutlineColor and 0xFFFFFF))
                        val paint = android.graphics.Paint().apply {
                            isAntiAlias = true
                            textAlign = android.graphics.Paint.Align.CENTER
                        }

                        vkEngine.keys.forEach { key ->
                            if (!key.visible) return@forEach
                            val r = key.rect
                            val alpha = if (key.opaque || editLayoutMode) 215 else profile.vkAlpha.coerceIn(24, 255)
                            val fillColor = Color((alpha shl 24) or (if (key.selected) bgSel else bgBase))
                            val pad = 3f
                            val left = r.left + pad
                            val top = r.top + pad
                            val kw = (r.width() - pad * 2).coerceAtLeast(8f)
                            val kh = (r.height() - pad * 2).coerceAtLeast(8f)
                            val corner = when (profile.vkButtonShape) {
                                ProfileModel.SHAPE_OVAL -> minOf(kw, kh) / 2f
                                ProfileModel.SHAPE_RECT -> 0f
                                else -> minOf(kw, kh) * 0.22f
                            }
                            drawRoundRect(
                                color = fillColor,
                                topLeft = Offset(left, top),
                                size = Size(kw, kh),
                                cornerRadius = CornerRadius(corner, corner)
                            )
                            drawRoundRect(
                                color = outline,
                                topLeft = Offset(left, top),
                                size = Size(kw, kh),
                                cornerRadius = CornerRadius(corner, corner),
                                style = Stroke(width = if (key.selected) 3f else 1.5f)
                            )
                            paint.color = if (key.selected) fgSel else fgBase
                            paint.textSize = (minOf(kw, kh) * 0.42f).coerceIn(16f, 44f)
                            val baseline = r.centerY() - (paint.descent() + paint.ascent()) / 2f
                            drawContext.canvas.nativeCanvas.drawText(key.label, r.centerX(), baseline, paint)
                        }
                    }
                }

                if (profile.showFps) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "$fpsDisplay FPS",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = Color(0xFF22D3EE),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (editLayoutMode) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                    ) {
                        Text(
                            text = if (editScaleMode) "Scale Mode: Drag key group" else "Layout Mode: Drag keys to snap",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (selectMidletDialogOpen && loaded.midlets.size > 1) {
        AlertDialog(
            onDismissRequest = { selectMidletDialogOpen = false },
            title = { Text("Select MIDlet") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                    items(loaded.midlets.indices.toList()) { idx ->
                        val item = loaded.midlets[idx]
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable {
                                    selectedMidletIdx = idx
                                    selectMidletDialogOpen = false
                                }
                        ) {
                            RadioButton(selected = idx == selectedMidletIdx, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(item.title)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectMidletDialogOpen = false }) { Text(stringResource(R.string.action_ok)) }
            }
        )
    }

    if (presetDialogOpen) {
        AlertDialog(
            onDismissRequest = { presetDialogOpen = false },
            title = { Text("Switch Keyboard Preset") },
            text = {
                Column {
                    VirtualKeyboardLayoutEngine.LAYOUT_NAMES.forEachIndexed { idx, name ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable {
                                    vkEngine.setLayout(idx)
                                    val vRect = computeVirtualScreenRect(surfaceSize.width.toFloat(), surfaceSize.height.toFloat())
                                    vkEngine.computeLayout(surfaceSize.width.toFloat(), surfaceSize.height.toFloat(), vRect)
                                    vkRevision++
                                    presetDialogOpen = false
                                }
                        ) {
                            RadioButton(selected = vkEngine.layoutVariant == idx, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { presetDialogOpen = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (hideButtonsOpen) {
        AlertDialog(
            onDismissRequest = { hideButtonsOpen = false },
            title = { Text("Visible Keys") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(vkEngine.keys, key = { it.index }) { key ->
                        var vis by remember(key.index, vkRevision) { mutableStateOf(key.visible) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clickable {
                                    vis = !vis
                                    key.visible = vis
                                    vkEngine.saveLayout()
                                    vkRevision++
                                }
                        ) {
                            Checkbox(
                                checked = vis,
                                onCheckedChange = {
                                    vis = it
                                    key.visible = it
                                    vkEngine.saveLayout()
                                    vkRevision++
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Key ${key.label}")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { hideButtonsOpen = false }) { Text(stringResource(R.string.action_ok)) }
            }
        )
    }

    if (fpsLimitDialogOpen) {
        var fpsStr by remember(profile.fpsLimit) { mutableStateOf(profile.fpsLimit.toString()) }
        AlertDialog(
            onDismissRequest = { fpsLimitDialogOpen = false },
            title = { Text("FPS Limit") },
            text = {
                OutlinedTextField(
                    value = fpsStr,
                    onValueChange = { fpsStr = it.filter(Char::isDigit).take(3) },
                    label = { Text("Max FPS (0 = Unlimited)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val v = fpsStr.toIntOrNull()?.coerceIn(0, 240) ?: 0
                    val updated = profile.copy(fpsLimit = v).also {
                        it.dir = profile.dir
                        ProfilesRepository.saveConfig(it)
                    }
                    profile = updated
                    fpsLimitDialogOpen = false
                }) { Text(stringResource(R.string.action_apply)) }
            },
            dismissButton = {
                TextButton(onClick = { fpsLimitDialogOpen = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (exitConfirmOpen) {
        ConfirmDialog(
            title = "Exit MIDlet",
            message = "Stop running ${loaded.app.title} and return to library?",
            confirmLabel = "Exit",
            onDismiss = { exitConfirmOpen = false },
            onConfirm = {
                exitConfirmOpen = false
                onBackToLibrary()
            }
        )
    }
}

private fun vibrateShort(context: Context) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib?.vibrate(VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vib?.vibrate(18L)
            }
        }
    }
}

private suspend fun saveRunnerScreenshot(
    context: Context,
    data: RunnerArchiveData,
    profile: ProfileModel,
    rawMode: Boolean
): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val w = if (rawMode) profile.screenWidth.coerceAtLeast(64) else (profile.screenWidth * 2).coerceAtLeast(320)
        val h = if (rawMode) profile.screenHeight.coerceAtLeast(64) else (profile.screenHeight * 2).coerceAtLeast(320)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(0xFF000000.toInt() or (profile.screenBackgroundColor and 0xFFFFFF))
        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.rgb(15, 23, 42)
            textSize = (h * 0.06f).coerceIn(14f, 32f)
        }
        canvas.drawText("${data.app.title} v${data.app.version}", 16f, h * 0.14f, paint)
        data.iconBitmap?.let { icon ->
            val sz = minOf(w, h) / 4
            canvas.drawBitmap(icon, null, RectF((w - sz) / 2f, (h - sz) / 2f, (w + sz) / 2f, (h + sz) / 2f), null)
        }

        val fileName = "Screenshot_${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/J2ME-Loader")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext false
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } else {
            val outDir = File(WorkDirManager.getFsExternalDir(context), "Pictures").apply { mkdirs() }
            FileOutputStream(File(outDir, fileName)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
        true
    }.getOrDefault(false)
}
