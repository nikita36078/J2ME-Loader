package ru.playsoftware.j2meloader.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.playsoftware.j2meloader.R
import ru.playsoftware.j2meloader.data.db.AppItemEntity
import ru.playsoftware.j2meloader.data.model.JarInspectionReport
import ru.playsoftware.j2meloader.data.model.KeyMapper
import ru.playsoftware.j2meloader.data.model.MidletDescriptor
import ru.playsoftware.j2meloader.data.model.ProfileModel
import ru.playsoftware.j2meloader.data.storage.AppPreferences
import ru.playsoftware.j2meloader.data.storage.EmulatorStorage
import ru.playsoftware.j2meloader.data.storage.UiLanguage
import ru.playsoftware.j2meloader.ui.components.MidletIcon
import ru.playsoftware.j2meloader.ui.s40.HardwareKey
import ru.playsoftware.j2meloader.ui.s40.RegisterS40Handler
import ru.playsoftware.j2meloader.ui.s40.S40Copy
import ru.playsoftware.j2meloader.ui.s40.S40MenuAction
import ru.playsoftware.j2meloader.ui.s40.S40PopupMenuOverlay
import ru.playsoftware.j2meloader.ui.s40.S40Strings
import ru.playsoftware.j2meloader.ui.s40.ScreenChrome
import ru.playsoftware.j2meloader.ui.s40.SetS40Chrome
import ru.playsoftware.j2meloader.ui.s40.SoftkeyLabels
import ru.playsoftware.j2meloader.ui.theme.BodyFont
import ru.playsoftware.j2meloader.ui.theme.MonoFont

@Composable
fun RunnerScreen(
    app: AppItemEntity,
    profile: ProfileModel,
    descriptor: MidletDescriptor?,
    report: JarInspectionReport?,
    prefs: AppPreferences,
    storage: EmulatorStorage,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val copy = remember(prefs.uiLanguage) { S40Strings.forLanguage(prefs.uiLanguage) }
    val vi = prefs.uiLanguage == UiLanguage.VI

    var showFps by remember { mutableStateOf(profile.showFps) }
    var showDescriptor by remember { mutableStateOf(false) }
    var showRunnerMenu by remember { mutableStateOf(false) }
    var currentFps by remember { mutableIntStateOf(0) }
    val activeKeys = remember { mutableStateListOf<Pair<Int, String>>() }
    var lastKeyEvent by remember {
        mutableStateOf(
            if (vi) "Bấm phím vật lý bên dưới để kiểm tra mã MIDP"
            else "Press any Mokia hardware key below to test MIDP mapping"
        )
    }
    val eventHistory = remember { mutableStateListOf<String>() }

    // Honor Keep Screen On and requested orientation
    DisposableEffect(prefs.keepScreenOn, profile.orientation) {
        val activity = context as? Activity
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (prefs.keepScreenOn) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        if (profile.orientation == ProfileModel.ORIENTATION_FORCE_PORTRAIT) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else if (profile.orientation == ProfileModel.ORIENTATION_FORCE_LANDSCAPE) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = originalOrientation
        }
    }

    // Real frame-rate counter using Compose frame clock
    LaunchedEffect(showFps) {
        if (!showFps) return@LaunchedEffect
        var frameCount = 0
        var lastTime = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            frameCount++
            val elapsed = now - lastTime
            if (elapsed >= 1_000_000_000L) {
                currentFps = ((frameCount * 1_000_000_000L) / elapsed).toInt()
                frameCount = 0
                lastTime = now
            }
        }
    }

    BackHandler {
        when {
            showRunnerMenu -> showRunnerMenu = false
            showDescriptor -> showDescriptor = false
            else -> onBack()
        }
    }

    val stageBg = Color(0xFF000000 or (profile.screenBackgroundColor and 0xFFFFFF).toLong())
    val layoutLabel = KeyMapper.LAYOUT_NAMES.find { it.first == profile.keyCodesLayout }?.second ?: "Default"

    val mappedLsk = remember(profile) { KeyMapper.mapKeyCode(KeyMapper.KEY_SOFT_LEFT, profile) }
    val mappedFire = remember(profile) { KeyMapper.mapKeyCode(KeyMapper.KEY_FIRE, profile) }
    val mappedRsk = remember(profile) { KeyMapper.mapKeyCode(KeyMapper.KEY_SOFT_RIGHT, profile) }

    SetS40Chrome(
        ScreenChrome(
            title = descriptor?.name ?: app.title,
            softkeys = SoftkeyLabels(
                left = "LSK ($mappedLsk)",
                center = "FIRE ($mappedFire)",
                right = "RSK ($mappedRsk)"
            ),
            showStatusBar = prefs.showStatusBar && !profile.forceFullscreen,
            showSoftkeyBar = true
        )
    )

    fun dispatchKey(baseCode: Int, pressed: Boolean) {
        val mapped = KeyMapper.mapKeyCode(baseCode, profile)
        val name = KeyMapper.getKeyName(baseCode)
        val action = if (pressed) "KEY_DOWN" else "KEY_UP"
        val line = "$action  $name  ->  code $mapped"
        lastKeyEvent = line
        if (pressed) {
            if (activeKeys.none { it.first == baseCode }) {
                activeKeys.add(baseCode to "$name ($mapped)")
            }
            eventHistory.add(0, line)
            if (eventHistory.size > 6) eventHistory.removeAt(eventHistory.lastIndex)
        } else {
            activeKeys.removeAll { it.first == baseCode }
        }
    }

    RegisterS40Handler("runner_screen") { key, pressed ->
        if (key == HardwareKey.END) {
            if (pressed) onBack()
            return@RegisterS40Handler true
        }
        dispatchKey(key.midpCode, pressed)
        true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Optional S40 quick runner strip inside LCD
            if (prefs.showToolbarInRunner) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xCC0A1931))
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("runner_back_button")) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = copy.softExit,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            app.title,
                            color = Color.White,
                            fontFamily = BodyFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${profile.screenWidth}×${profile.screenHeight} · $layoutLabel",
                            color = Color(0xFF93C5FD),
                            fontFamily = MonoFont,
                            fontSize = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { showFps = !showFps }, modifier = Modifier.testTag("runner_fps_toggle")) {
                        Icon(
                            Icons.Rounded.Speed,
                            contentDescription = "FPS",
                            tint = if (showFps) Color(0xFFFBBF24) else Color(0xFF94A3B8),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { showDescriptor = true }, modifier = Modifier.testTag("runner_info_button")) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = copy.inspectJar,
                            tint = Color(0xFFE2E8F0),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("runner_settings_button")) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = copy.gameSettings,
                            tint = Color(0xFFE2E8F0),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { showRunnerMenu = true }, modifier = Modifier.testTag("runner_menu_button")) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = copy.softOptions,
                            tint = Color(0xFFE2E8F0),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Scaled Virtual MIDlet Canvas inside the Mokia LCD
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(0xFF040811))
                    .padding(6.dp),
                contentAlignment = when (profile.screenGravity) {
                    ProfileModel.GRAVITY_TOP -> Alignment.TopCenter
                    ProfileModel.GRAVITY_BOTTOM -> Alignment.BottomCenter
                    else -> Alignment.Center
                }
            ) {
                val aspect = profile.screenWidth.toFloat() / maxOf(1f, profile.screenHeight.toFloat())
                val maxW = maxWidth
                val maxH = maxHeight
                val (canvasW, canvasH) = when (profile.screenScaleType) {
                    ProfileModel.SCALE_STRETCH -> maxW to maxH
                    ProfileModel.SCALE_NONE -> {
                        val w = profile.screenWidth.dp.coerceAtMost(maxW)
                        val h = profile.screenHeight.dp.coerceAtMost(maxH)
                        w to h
                    }
                    else -> {
                        val fitW = maxH * aspect
                        if (fitW <= maxW) fitW to maxH else maxW to (maxW / aspect)
                    }
                }

                Box(
                    modifier = Modifier
                        .size(width = canvasW, height = canvasH)
                        .clip(RoundedCornerShape(6.dp))
                        .background(stageBg)
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(6.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MidletIcon(storage = storage, imagePath = app.imagePath, title = app.title, size = 44.dp)
                        Text(
                            descriptor?.name ?: app.title,
                            color = Color.White,
                            fontFamily = BodyFont,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${descriptor?.vendor ?: app.author} · v${descriptor?.version ?: app.version}",
                            color = Color(0xFFCBD5E1),
                            fontFamily = BodyFont,
                            fontSize = 10.sp
                        )

                        // Active pressed key(s) indicator (supports diagonal dual-key combos)
                        if (activeKeys.isNotEmpty()) {
                            Surface(
                                color = Color(0xFF2563EB),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = activeKeys.joinToString(" + ") { it.second },
                                    color = Color.White,
                                    fontFamily = MonoFont,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Surface(
                            color = Color(0xCC1E293B),
                            shape = RoundedCornerShape(7.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    stringResource(R.string.runner_notice_title),
                                    color = Color(0xFFFBBF24),
                                    fontFamily = BodyFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp
                                )
                                Text(
                                    stringResource(R.string.runner_notice_body),
                                    color = Color(0xFFE2E8F0),
                                    fontFamily = BodyFont,
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp
                                )
                            }
                        }

                        if (report != null) {
                            Surface(
                                color = Color(0xCC0F172A),
                                shape = RoundedCornerShape(7.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(7.dp))
                            ) {
                                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        if (vi) "KIỂM TRA JAR" else "JAR INSPECTION",
                                        color = Color(0xFF60A5FA),
                                        fontFamily = MonoFont,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "${MidletDescriptor.formatBytes(report.fileSizeBytes)} · ${report.totalEntries} entries\n" +
                                            "Classes: ${report.classFileCount} · Img: ${report.imageCount} · Audio: ${report.audioCount} · 3D: ${report.m3gCount}",
                                        color = Color(0xFFE2E8F0),
                                        fontFamily = MonoFont,
                                        fontSize = 9.sp,
                                        lineHeight = 12.sp
                                    )
                                }
                            }
                        }

                        Surface(
                            color = Color(0xCC0F172A),
                            shape = RoundedCornerShape(7.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFF1E3A8A), RoundedCornerShape(7.dp))
                        ) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    if (vi) "NHẬT KÝ PHÍM MIDP (BẤM PHÍM CỨNG)" else "MIDP KEY EVENT LOG (HARDWARE KEYPAD)",
                                    color = Color(0xFF38BDF8),
                                    fontFamily = MonoFont,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    lastKeyEvent,
                                    color = Color(0xFFFBBF24),
                                    fontFamily = MonoFont,
                                    fontSize = 10.sp
                                )
                                eventHistory.drop(1).forEach { entry ->
                                    Text(
                                        entry,
                                        color = Color(0xFF94A3B8),
                                        fontFamily = MonoFont,
                                        fontSize = 9.sp
                                    )
                                }
                            }
                        }

                        if (!prefs.showToolbarInRunner) {
                            Text(
                                text = if (vi) "Nhấn phím Đỏ (End) để thoát" else "Press Red End key to exit",
                                fontFamily = MonoFont,
                                fontSize = 9.sp,
                                color = Color(0xFF93C5FD)
                            )
                        }
                    }

                    // Live FPS counter badge
                    if (showFps) {
                        Surface(
                            color = Color(0xCC000000),
                            shape = RoundedCornerShape(5.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                        ) {
                            Text(
                                "$currentFps FPS",
                                color = Color(0xFF34D399),
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        if (showRunnerMenu) {
            val actions = listOf(
                S40MenuAction("fps", if (showFps) (if (vi) "Ẩn FPS" else "Hide FPS") else (if (vi) "Hiện FPS" else "Show FPS")) {
                    showFps = !showFps
                },
                S40MenuAction("info", copy.inspectJar) { showDescriptor = true },
                S40MenuAction("cfg", copy.gameSettings) { onOpenSettings() },
                S40MenuAction("exit", copy.softExit) { onBack() }
            )
            S40PopupMenuOverlay(
                title = copy.softOptions,
                actions = actions,
                copy = copy,
                onDismiss = { showRunnerMenu = false }
            )
        }

        if (showDescriptor) {
            S40DescriptorOverlay(
                title = app.title,
                descriptor = descriptor,
                report = report,
                copy = copy,
                onDismiss = { showDescriptor = false }
            )
        }
    }
}

@Composable
fun S40DescriptorOverlay(
    title: String,
    descriptor: MidletDescriptor?,
    report: JarInspectionReport?,
    copy: S40Copy,
    onDismiss: () -> Unit
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    BackHandler(onBack = onDismiss)

    SetS40Chrome(
        ScreenChrome(
            title = title,
            softkeys = SoftkeyLabels(left = "", center = copy.softOk, right = copy.softBack)
        )
    )

    RegisterS40Handler("s40_descriptor") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.UP -> scope.launch { scrollState.animateScrollTo((scrollState.value - 120).coerceAtLeast(0)) }
            HardwareKey.DOWN -> scope.launch { scrollState.animateScrollTo((scrollState.value + 120).coerceAtMost(scrollState.maxValue)) }
            HardwareKey.OK, HardwareKey.LSK, HardwareKey.RSK, HardwareKey.END -> onDismiss()
            else -> {}
        }
        true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD9040A16))
            .clickable(onClick = onDismiss)
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E203D))
                .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                .clickable(enabled = false) {}
                .verticalScroll(scrollState)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (report != null) {
                Text("JAR ARCHIVE", fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFBBF24))
                Text(
                    "Size: ${MidletDescriptor.formatBytes(report.fileSizeBytes)} | Entries: ${report.totalEntries}\n" +
                        "Classes: ${report.classFileCount} | Img: ${report.imageCount} | Audio: ${report.audioCount} | 3D: ${report.m3gCount}",
                    fontFamily = MonoFont,
                    fontSize = 10.sp,
                    color = Color(0xFFE2E8F0)
                )
                HorizontalDivider(color = Color(0x3393C5FD))
            }
            if (descriptor != null) {
                Text("MANIFEST / JAD", fontFamily = MonoFont, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7DD3FC))
                descriptor.attributes.forEach { (k, v) ->
                    Column {
                        Text(k, fontFamily = BodyFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Color.White)
                        Text(v, fontFamily = MonoFont, fontSize = 9.sp, color = Color(0xFFCBD5E1))
                    }
                }
            } else {
                Text("No descriptor found.", fontFamily = BodyFont, fontSize = 11.sp, color = Color(0xFFE2E8F0))
            }
        }
    }
}
