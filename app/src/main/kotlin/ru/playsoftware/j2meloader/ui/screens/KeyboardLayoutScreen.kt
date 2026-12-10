package ru.playsoftware.j2meloader.ui.screens

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.playsoftware.j2meloader.R
import ru.playsoftware.j2meloader.data.model.ProfileModel
import ru.playsoftware.j2meloader.data.storage.VirtualKeyboardLayoutEngine
import ru.playsoftware.j2meloader.ui.ConfigViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyboardLayoutScreen(
    appPath: String,
    profileName: String,
    viewModel: ConfigViewModel,
    onBack: () -> Unit
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(appPath, profileName) {
        if (profile == null) {
            viewModel.loadTarget(appPath, profileName)
        }
    }

    val p = profile ?: return
    val engine = remember(p.dir) { VirtualKeyboardLayoutEngine(p) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var revision by remember { mutableIntStateOf(0) }
    var scaleMode by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var presetDialogOpen by remember { mutableStateOf(false) }
    var hideButtonsOpen by remember { mutableStateOf(false) }

    var activeDragKey by remember { mutableIntStateOf(-1) }
    var activeScaleGroup by remember { mutableIntStateOf(-1) }
    var dragOriginLeft by remember { mutableStateOf(0f) }
    var dragOriginTop by remember { mutableStateOf(0f) }
    var dragOriginScaleX by remember { mutableStateOf(1f) }
    var dragOriginScaleY by remember { mutableStateOf(1f) }
    var totalDragX by remember { mutableStateOf(0f) }
    var totalDragY by remember { mutableStateOf(0f) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.keyboard_layout_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("vk_layout_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            engine.saveLayout()
                            viewModel.updateProfile { it.copy(vkType = engine.layoutVariant) }
                            onBack()
                        },
                        modifier = Modifier.testTag("vk_layout_save")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = stringResource(R.string.action_save))
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("vk_layout_menu")) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Layout options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Switch Layout Preset") },
                                onClick = {
                                    menuOpen = false
                                    presetDialogOpen = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Hide / Show Buttons") },
                                leadingIcon = { Icon(Icons.Default.Visibility, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    hideButtonsOpen = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Reset Current Preset") },
                                leadingIcon = { Icon(Icons.Default.RestartAlt, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    val preset = if (engine.layoutVariant == VirtualKeyboardLayoutEngine.TYPE_CUSTOM) {
                                        VirtualKeyboardLayoutEngine.TYPE_NUM_ARR
                                    } else engine.layoutVariant
                                    engine.resetToPreset(preset)
                                    if (canvasSize.width > 0) {
                                        engine.computeLayout(canvasSize.width.toFloat(), canvasSize.height.toFloat())
                                    }
                                    revision++
                                    scope.launch { snackbarHostState.showSnackbar("Reset to preset") }
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                FilterChip(
                    selected = !scaleMode,
                    onClick = { scaleMode = false },
                    label = { Text("Move & Snap") },
                    leadingIcon = { Icon(Icons.Default.DragIndicator, contentDescription = null) }
                )
                FilterChip(
                    selected = scaleMode,
                    onClick = { scaleMode = true },
                    label = { Text("Scale Groups") },
                    leadingIcon = { Icon(Icons.Default.AspectRatio, contentDescription = null) }
                )
                Spacer(Modifier.weight(1f))
                Text(
                    VirtualKeyboardLayoutEngine.LAYOUT_NAMES.getOrElse(engine.layoutVariant) { "Custom" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF000000.toInt() or (p.screenBackgroundColor and 0xFFFFFF)))
                    .onSizeChanged { sz ->
                        canvasSize = sz
                        if (sz.width > 0 && sz.height > 0) {
                            engine.computeLayout(sz.width.toFloat(), sz.height.toFloat())
                            revision++
                        }
                    }
                    .pointerInput(scaleMode, canvasSize) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                val hit = engine.keys.lastOrNull {
                                    it.visible && it.rect.contains(offset.x, offset.y)
                                }
                                if (hit != null) {
                                    if (scaleMode) {
                                        activeScaleGroup = engine.findGroupForKey(hit.index)
                                        if (activeScaleGroup >= 0) {
                                            dragOriginScaleX = engine.keyScales[activeScaleGroup * 2]
                                            dragOriginScaleY = engine.keyScales[activeScaleGroup * 2 + 1]
                                        }
                                    } else {
                                        activeDragKey = hit.index
                                        dragOriginLeft = hit.rect.left
                                        dragOriginTop = hit.rect.top
                                    }
                                    totalDragX = 0f
                                    totalDragY = 0f
                                }
                            },
                            onDragEnd = {
                                activeDragKey = -1
                                activeScaleGroup = -1
                                engine.saveLayout()
                            },
                            onDragCancel = {
                                activeDragKey = -1
                                activeScaleGroup = -1
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                totalDragX += dragAmount.x
                                totalDragY += dragAmount.y
                                val w = canvasSize.width.toFloat()
                                val h = canvasSize.height.toFloat()
                                if (scaleMode && activeScaleGroup >= 0) {
                                    val sx = dragOriginScaleX + totalDragX / 180f
                                    val sy = dragOriginScaleY + totalDragY / 180f
                                    engine.scaleGroup(activeScaleGroup, sx, sy, w, h)
                                    revision++
                                } else if (!scaleMode && activeDragKey >= 0) {
                                    engine.moveKey(
                                        activeDragKey,
                                        dragOriginLeft + totalDragX,
                                        dragOriginTop + totalDragY,
                                        RectF(0f, 0f, w, h)
                                    )
                                    revision++
                                }
                            }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Read revision to redraw on layout mutation
                    @Suppress("UNUSED_VARIABLE")
                    val tick = revision
                    val bgColor = Color((p.vkAlpha.coerceIn(40, 255) shl 24) or (p.vkBgColor and 0xFFFFFF))
                    val fgColor = (0xFF shl 24) or (p.vkFgColor and 0xFFFFFF)
                    val borderColor = Color(0xFF000000.toInt() or (p.vkOutlineColor and 0xFFFFFF))

                    val paint = android.graphics.Paint().apply {
                        isAntiAlias = true
                        color = fgColor
                        textAlign = android.graphics.Paint.Align.CENTER
                    }

                    engine.keys.forEach { key ->
                        if (!key.visible) return@forEach
                        val r = key.rect
                        val pad = 3f
                        val left = r.left + pad
                        val top = r.top + pad
                        val kw = (r.width() - pad * 2).coerceAtLeast(8f)
                        val kh = (r.height() - pad * 2).coerceAtLeast(8f)
                        val corner = when (p.vkButtonShape) {
                            ProfileModel.SHAPE_OVAL -> minOf(kw, kh) / 2f
                            ProfileModel.SHAPE_RECT -> 0f
                            else -> minOf(kw, kh) * 0.22f
                        }
                        drawRoundRect(
                            color = bgColor,
                            topLeft = Offset(left, top),
                            size = Size(kw, kh),
                            cornerRadius = CornerRadius(corner, corner)
                        )
                        drawRoundRect(
                            color = borderColor,
                            topLeft = Offset(left, top),
                            size = Size(kw, kh),
                            cornerRadius = CornerRadius(corner, corner),
                            style = Stroke(width = 2f)
                        )
                        paint.textSize = (minOf(kw, kh) * 0.42f).coerceIn(18f, 48f)
                        val baseline = r.centerY() - (paint.descent() + paint.ascent()) / 2f
                        drawContext.canvas.nativeCanvas.drawText(key.label, r.centerX(), baseline, paint)
                    }
                }
            }
        }
    }

    if (presetDialogOpen) {
        AlertDialog(
            onDismissRequest = { presetDialogOpen = false },
            title = { Text("Switch Layout Preset") },
            text = {
                Column {
                    VirtualKeyboardLayoutEngine.LAYOUT_NAMES.forEachIndexed { idx, label ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable {
                                    engine.setLayout(idx)
                                    if (canvasSize.width > 0) {
                                        engine.computeLayout(canvasSize.width.toFloat(), canvasSize.height.toFloat())
                                    }
                                    revision++
                                    presetDialogOpen = false
                                }
                        ) {
                            RadioButton(selected = engine.layoutVariant == idx, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(label)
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
            title = { Text("Visible Buttons") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(engine.keys, key = { it.index }) { key ->
                        var vis by remember(key.index, revision) { mutableStateOf(key.visible) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clickable {
                                    vis = !vis
                                    key.visible = vis
                                    engine.saveLayout()
                                    revision++
                                }
                        ) {
                            Checkbox(
                                checked = vis,
                                onCheckedChange = {
                                    vis = it
                                    key.visible = it
                                    engine.saveLayout()
                                    revision++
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
}
