package ru.playsoftware.j2meloader.ui.s40

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.playsoftware.j2meloader.data.storage.CrtMode
import ru.playsoftware.j2meloader.data.storage.ShellColor
import ru.playsoftware.j2meloader.ui.theme.BodyFont
import ru.playsoftware.j2meloader.ui.theme.DisplayFont
import ru.playsoftware.j2meloader.ui.theme.MonoFont
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

private data class ShellPalette(
    val bodyTop: Color,
    val bodyMid: Color,
    val bodyBottom: Color,
    val bodyRim: Color,
    val bezelOuter: Color,
    val bezelInner: Color,
    val brandText: Color,
    val keyTop: Color,
    val keyBottom: Color,
    val keyPressedTop: Color,
    val keyPressedBottom: Color,
    val keyBorder: Color,
    val keyPressedBorder: Color,
    val keyPrimaryText: Color,
    val keySecondaryText: Color,
    val dpadOuterTop: Color,
    val dpadOuterBottom: Color,
    val dpadCenterTop: Color,
    val dpadCenterBottom: Color,
    val callTint: Color,
    val endTint: Color
)

private val BlackShellPalette = ShellPalette(
    bodyTop = Color(0xFF1B1F2A),
    bodyMid = Color(0xFF0E1016),
    bodyBottom = Color(0xFF07080B),
    bodyRim = Color(0xFF333B4D),
    bezelOuter = Color(0xFF050608),
    bezelInner = Color(0xFF1E2430),
    brandText = Color(0xFFE5E9F0),
    keyTop = Color(0xFF232834),
    keyBottom = Color(0xFF12151C),
    keyPressedTop = Color(0xFF2D436B),
    keyPressedBottom = Color(0xFF1A2A47),
    keyBorder = Color(0xFF374151),
    keyPressedBorder = Color(0xFF60A5FA),
    keyPrimaryText = Color(0xFFF8FAFC),
    keySecondaryText = Color(0xFF94A3B8),
    dpadOuterTop = Color(0xFF252A36),
    dpadOuterBottom = Color(0xFF11141B),
    dpadCenterTop = Color(0xFF2D3443),
    dpadCenterBottom = Color(0xFF161A23),
    callTint = Color(0xFF34D399),
    endTint = Color(0xFFF87171)
)

private val CyanShellPalette = ShellPalette(
    bodyTop = Color(0xFF28B5F4),
    bodyMid = Color(0xFF1697D8),
    bodyBottom = Color(0xFF0C73AE),
    bodyRim = Color(0xFF6DD4FF),
    bezelOuter = Color(0xFF0A3958),
    bezelInner = Color(0xFF105986),
    brandText = Color(0xFFF0F9FF),
    keyTop = Color(0xFF2BB4F2),
    keyBottom = Color(0xFF1386C6),
    keyPressedTop = Color(0xFF56C9FA),
    keyPressedBottom = Color(0xFF1C97DA),
    keyBorder = Color(0xFF67D2FF),
    keyPressedBorder = Color(0xFFFFFFFF),
    keyPrimaryText = Color(0xFFFFFFFF),
    keySecondaryText = Color(0xFFCFF0FF),
    dpadOuterTop = Color(0xFF2FB8F5),
    dpadOuterBottom = Color(0xFF1284C2),
    dpadCenterTop = Color(0xFF42C4FA),
    dpadCenterBottom = Color(0xFF1A96D8),
    callTint = Color(0xFFE0FFF4),
    endTint = Color(0xFFFFE4E6)
)

/**
 * Full-screen Mokia Series 40 handheld wrapper:
 * - Upper glossy bezel with earpiece + MOKIA mark + LCD viewport (S40 StatusBar, Wallpaper, Content, SoftkeyBar, CRT Overlay)
 * - Lower tactile physical keypad with Haptic Feedback
 */
@Composable
fun MokiaHandheldScaffold(
    shellColor: ShellColor,
    crtMode: CrtMode,
    hapticEnabled: Boolean,
    keyHost: S40KeyHost,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = if (shellColor == ShellColor.CYAN) CyanShellPalette else BlackShellPalette
    val chrome = keyHost.chrome

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF05070B))
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        // Handheld phone body
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxSize()
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(palette.bodyTop, palette.bodyMid, palette.bodyBottom)
                    )
                )
                .border(1.5.dp, palette.bodyRim, RoundedCornerShape(28.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top earpiece + MOKIA badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // Earpiece speaker grille
                    Box(
                        modifier = Modifier
                            .width(46.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF06080C))
                            .border(0.75.dp, palette.bodyRim.copy(alpha = 0.6f), RoundedCornerShape(50))
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "MOKIA",
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 3.5.sp,
                        color = palette.brandText
                    )
                }
            }

            // Recessed glossy LCD bezel + S40 screen
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.bezelOuter)
                    .border(1.5.dp, palette.bezelInner, RoundedCornerShape(12.dp))
                    .padding(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(8.dp))
                        .drawBehind {
                            // Classic S40 blue ocean wave gradient wallpaper
                            drawRect(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF0B2545),
                                        Color(0xFF134074),
                                        Color(0xFF1B5B97),
                                        Color(0xFF0E2A4D)
                                    )
                                )
                            )
                            // Subtle flowing S40 wave arcs
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0x337DD3FC), Color.Transparent),
                                    center = Offset(size.width * 0.25f, size.height * 0.28f),
                                    radius = size.width * 0.85f
                                ),
                                radius = size.width * 0.85f,
                                center = Offset(size.width * 0.25f, size.height * 0.28f)
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0x2838BDF8), Color.Transparent),
                                    center = Offset(size.width * 0.85f, size.height * 0.72f),
                                    radius = size.width * 0.7f
                                ),
                                radius = size.width * 0.7f,
                                center = Offset(size.width * 0.85f, size.height * 0.72f)
                            )
                        }
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (chrome.showStatusBar) {
                            S40StatusBar(title = chrome.title)
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            content()
                        }

                        if (chrome.showSoftkeyBar) {
                            S40SoftkeyBar(
                                labels = chrome.softkeys,
                                onLeft = {
                                    keyHost.dispatch(HardwareKey.LSK, true)
                                    keyHost.dispatch(HardwareKey.LSK, false)
                                },
                                onCenter = {
                                    keyHost.dispatch(HardwareKey.OK, true)
                                    keyHost.dispatch(HardwareKey.OK, false)
                                },
                                onRight = {
                                    keyHost.dispatch(HardwareKey.RSK, true)
                                    keyHost.dispatch(HardwareKey.RSK, false)
                                }
                            )
                        }
                    }

                    // CRT / LCD Simulation Overlay (Off by default)
                    if (crtMode != CrtMode.OFF) {
                        CrtSimulationOverlay(mode = crtMode)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Lower Mokia Physical Keypad
            MokiaPhysicalKeypad(
                palette = palette,
                hapticEnabled = hapticEnabled,
                onKey = { key, pressed -> keyHost.dispatch(key, pressed) }
            )
        }
    }
}

@Composable
private fun S40StatusBar(title: String) {
    var timeText by remember { mutableStateOf(formatClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            timeText = formatClock()
            delay(15_000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xCC061124), Color(0x990D2240))
                )
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Signal bars + 3G + Battery
            Canvas(modifier = Modifier.size(width = 22.dp, height = 11.dp)) {
                val barW = size.width / 6f
                for (i in 0 until 4) {
                    val h = size.height * (0.35f + i * 0.21f)
                    drawRect(
                        color = Color(0xFFE2E8F0),
                        topLeft = Offset(i * (barW * 1.35f), size.height - h),
                        size = Size(barW, h)
                    )
                }
            }
            Spacer(Modifier.width(3.dp))
            Text(
                "3G",
                fontFamily = MonoFont,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF7DD3FC)
            )
            Spacer(Modifier.width(6.dp))
            // Classic green S40 battery icon
            Canvas(modifier = Modifier.size(width = 18.dp, height = 10.dp)) {
                drawRoundRect(
                    color = Color(0xFFE2E8F0),
                    topLeft = Offset(0f, 1f),
                    size = Size(size.width - 3f, size.height - 2f),
                    cornerRadius = CornerRadius(2f, 2f),
                    style = Stroke(width = 1.4f)
                )
                drawRect(
                    color = Color(0xFFE2E8F0),
                    topLeft = Offset(size.width - 2.5f, size.height * 0.3f),
                    size = Size(2.5f, size.height * 0.4f)
                )
                drawRect(
                    color = Color(0xFF22C55E),
                    topLeft = Offset(2f, 3f),
                    size = Size(size.width - 7f, size.height - 6f)
                )
            }

            Spacer(Modifier.width(8.dp))

            Text(
                text = title,
                fontFamily = BodyFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )

            Spacer(Modifier.width(8.dp))

            Text(
                text = timeText,
                fontFamily = MonoFont,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFE2E8F0)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0x4493C5FD))
        )
    }
}

private fun formatClock(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

@Composable
private fun S40SoftkeyBar(
    labels: SoftkeyLabels,
    onLeft: () -> Unit,
    onCenter: () -> Unit,
    onRight: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xAA0A1931), Color(0xE6061020))
                )
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0x5593C5FD))
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = labels.left,
                fontFamily = BodyFont,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFE2E8F0),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = labels.left.isNotEmpty(), onClick = onLeft)
                    .padding(vertical = 4.dp, horizontal = 2.dp)
            )
            Text(
                text = labels.center,
                fontFamily = BodyFont,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = labels.center.isNotEmpty(), onClick = onCenter)
                    .padding(vertical = 4.dp, horizontal = 2.dp)
            )
            Text(
                text = labels.right,
                fontFamily = BodyFont,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFE2E8F0),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = labels.right.isNotEmpty(), onClick = onRight)
                    .padding(vertical = 4.dp, horizontal = 2.dp)
            )
        }
    }
}

@Composable
private fun CrtSimulationOverlay(mode: CrtMode) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val scanStep = if (mode == CrtMode.CLASSIC) 3.dp.toPx() else 3.5.dp.toPx()
        val scanAlpha = if (mode == CrtMode.CLASSIC) 0.24f else 0.11f
        var y = 0f
        while (y < size.height) {
            drawLine(
                color = Color.Black.copy(alpha = scanAlpha),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = if (mode == CrtMode.CLASSIC) 1.4.dp.toPx() else 1.dp.toPx()
            )
            y += scanStep
        }

        if (mode == CrtMode.CLASSIC) {
            // Subtle vertical phosphor subpixel grille
            val xStep = 4.dp.toPx()
            var x = 0f
            while (x < size.width) {
                drawLine(
                    color = Color(0x0B7DD3FC),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f
                )
                x += xStep
            }
        }

        // CRT edge vignette & subtle glass reflection
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.Black.copy(alpha = if (mode == CrtMode.CLASSIC) 0.36f else 0.16f)
                ),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = maxOf(size.width, size.height) * 0.72f
            )
        )
        // Diagonal glass reflection sheen
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(Color(0x18FFFFFF), Color.Transparent),
                start = Offset(0f, 0f),
                end = Offset(size.width * 0.45f, size.height * 0.45f)
            ),
            start = Offset(0f, 0f),
            end = Offset(size.width, 0f),
            strokeWidth = size.height * 0.08f
        )
    }
}

@Composable
private fun MokiaPhysicalKeypad(
    palette: ShellPalette,
    hapticEnabled: Boolean,
    onKey: (HardwareKey, Boolean) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Upper navigation cluster: [LSK/Call] [4-way D-Pad + OK] [RSK/End]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left cluster: LSK + Call
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                HardwareKeyCap(
                    palette = palette,
                    hapticEnabled = hapticEnabled,
                    onKey = { onKey(HardwareKey.LSK, it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("hw_key_lsk")
                ) {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(palette.keyPrimaryText)
                    )
                }
                HardwareKeyCap(
                    palette = palette,
                    hapticEnabled = hapticEnabled,
                    onKey = { onKey(HardwareKey.CALL, it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("hw_key_call")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "Call",
                        tint = palette.callTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Center 4-way D-Pad + OK island
            MokiaDPadCluster(
                palette = palette,
                hapticEnabled = hapticEnabled,
                onKey = onKey,
                modifier = Modifier
                    .weight(1.3f)
                    .fillMaxHeight()
            )

            // Right cluster: RSK + End/Power
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                HardwareKeyCap(
                    palette = palette,
                    hapticEnabled = hapticEnabled,
                    onKey = { onKey(HardwareKey.RSK, it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("hw_key_rsk")
                ) {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(palette.keyPrimaryText)
                    )
                }
                HardwareKeyCap(
                    palette = palette,
                    hapticEnabled = hapticEnabled,
                    onKey = { onKey(HardwareKey.END, it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("hw_key_end")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = "End / Back",
                        tint = palette.endTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 3x4 T9 Numeric Keypad
        val rows = listOf(
            listOf(Triple(HardwareKey.NUM_1, "1", "∞"), Triple(HardwareKey.NUM_2, "2", "abc"), Triple(HardwareKey.NUM_3, "3", "def")),
            listOf(Triple(HardwareKey.NUM_4, "4", "ghi"), Triple(HardwareKey.NUM_5, "5", "jkl"), Triple(HardwareKey.NUM_6, "6", "mno")),
            listOf(Triple(HardwareKey.NUM_7, "7", "pqrs"), Triple(HardwareKey.NUM_8, "8", "tuv"), Triple(HardwareKey.NUM_9, "9", "wxyz")),
            listOf(Triple(HardwareKey.STAR, "*", "+"), Triple(HardwareKey.NUM_0, "0", "␣"), Triple(HardwareKey.POUND, "#", "⇧"))
        )
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { (hwKey, digit, sub) ->
                    HardwareKeyCap(
                        palette = palette,
                        hapticEnabled = hapticEnabled,
                        onKey = { onKey(hwKey, it) },
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("hw_key_$digit")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = digit,
                                fontFamily = DisplayFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = palette.keyPrimaryText
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = sub,
                                fontFamily = BodyFont,
                                fontSize = 10.sp,
                                color = palette.keySecondaryText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MokiaDPadCluster(
    palette: ShellPalette,
    hapticEnabled: Boolean,
    onKey: (HardwareKey, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val currentHaptic by rememberUpdatedState(hapticEnabled)
    val currentOnKey by rememberUpdatedState(onKey)

    var activeDirs by remember { mutableStateOf(emptySet<HardwareKey>()) }
    var centerPressed by remember { mutableStateOf(false) }

    val centerScale by animateFloatAsState(if (centerPressed) 0.92f else 1f, tween(60), label = "centerScale")

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(listOf(palette.dpadOuterTop, palette.dpadOuterBottom))
            )
            .border(1.2.dp, palette.keyBorder, RoundedCornerShape(18.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()

                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val cx = w / 2f
                    val cy = h / 2f
                    val okHalfW = 21.dp.toPx()
                    val okHalfH = 17.dp.toPx()
                    val dragSlop = viewConfiguration.touchSlop

                    fun inCenterCore(p: Offset): Boolean =
                        abs(p.x - cx) <= okHalfW && abs(p.y - cy) <= okHalfH

                    fun syncDirections(nextDirs: Set<HardwareKey>) {
                        val prev = activeDirs
                        if (prev == nextDirs) return
                        for (removed in prev) {
                            if (removed !in nextDirs) {
                                currentOnKey(removed, false)
                            }
                        }
                        var addedAny = false
                        for (added in nextDirs) {
                            if (added !in prev) {
                                currentOnKey(added, true)
                                addedAny = true
                            }
                        }
                        if (addedAny && currentHaptic) {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        }
                        activeDirs = nextDirs
                    }

                    val downPos = down.position
                    var directionalLocked = !inCenterCore(downPos)
                    var okCommitted = false
                    var finished = false
                    var okTimerJob: Job? = null

                    if (directionalLocked) {
                        centerPressed = false
                        computeDPadDirections(downPos, w, h)?.let { syncDirections(it) }
                    } else {
                        centerPressed = true
                        okTimerJob = scope.launch {
                            delay(110L)
                            if (!finished && !directionalLocked && !okCommitted) {
                                okCommitted = true
                                if (currentHaptic) {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                }
                                currentOnKey(HardwareKey.OK, true)
                            }
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                change?.consume()
                                break
                            }
                            change.consume()
                            val pos = change.position
                            val moveDist = hypot(pos.x - downPos.x, pos.y - downPos.y)

                            if (!directionalLocked) {
                                // If finger leaves Center OK cap or slides noticeably toward an edge before OK commits,
                                // cancel Center OK cleanly and enter continuous directional D-Pad sliding mode.
                                if (!inCenterCore(pos) || (!okCommitted && moveDist > maxOf(dragSlop * 2f, 18.dp.toPx()))) {
                                    if (!okCommitted) {
                                        okTimerJob?.cancel()
                                        centerPressed = false
                                        directionalLocked = true
                                        computeDPadDirections(pos, w, h)?.let { syncDirections(it) }
                                    }
                                }
                            } else {
                                // Already in directional intent: gliding over Center OK ignores OK completely
                                centerPressed = false
                                computeDPadDirections(pos, w, h)?.let { syncDirections(it) }
                            }
                        }

                        finished = true
                        okTimerJob?.cancel()
                        if (!directionalLocked) {
                            if (okCommitted) {
                                currentOnKey(HardwareKey.OK, false)
                                okCommitted = false
                            } else {
                                if (currentHaptic) {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                }
                                currentOnKey(HardwareKey.OK, true)
                                currentOnKey(HardwareKey.OK, false)
                            }
                        }
                    } finally {
                        finished = true
                        okTimerJob?.cancel()
                        if (okCommitted) {
                            currentOnKey(HardwareKey.OK, false)
                        }
                        val remaining = activeDirs
                        if (remaining.isNotEmpty()) {
                            for (dir in remaining) {
                                currentOnKey(dir, false)
                            }
                            activeDirs = emptySet()
                        }
                        centerPressed = false
                    }
                }
            }
            .padding(3.dp),
        contentAlignment = Alignment.Center
    ) {
        val upActive = HardwareKey.UP in activeDirs
        val downActive = HardwareKey.DOWN in activeDirs
        val leftActive = HardwareKey.LEFT in activeDirs
        val rightActive = HardwareKey.RIGHT in activeDirs

        // Subtle diagonal corner glow indicators when holding between two directions
        DPadCornerIndicator(upActive && leftActive, Modifier.align(Alignment.TopStart).padding(6.dp))
        DPadCornerIndicator(upActive && rightActive, Modifier.align(Alignment.TopEnd).padding(6.dp))
        DPadCornerIndicator(downActive && leftActive, Modifier.align(Alignment.BottomStart).padding(6.dp))
        DPadCornerIndicator(downActive && rightActive, Modifier.align(Alignment.BottomEnd).padding(6.dp))

        // Directional visual zones
        DPadDirectionIndicator(
            pressed = upActive,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(0.58f)
                .height(24.dp)
                .testTag("hw_key_up")
        ) {
            Icon(
                Icons.Rounded.KeyboardArrowUp,
                "Up",
                tint = if (upActive) Color.White else palette.keySecondaryText,
                modifier = Modifier.size(16.dp)
            )
        }

        DPadDirectionIndicator(
            pressed = downActive,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(0.58f)
                .height(24.dp)
                .testTag("hw_key_down")
        ) {
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                "Down",
                tint = if (downActive) Color.White else palette.keySecondaryText,
                modifier = Modifier.size(16.dp)
            )
        }

        DPadDirectionIndicator(
            pressed = leftActive,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(26.dp)
                .fillMaxHeight(0.62f)
                .testTag("hw_key_left")
        ) {
            Icon(
                Icons.Rounded.KeyboardArrowLeft,
                "Left",
                tint = if (leftActive) Color.White else palette.keySecondaryText,
                modifier = Modifier.size(16.dp)
            )
        }

        DPadDirectionIndicator(
            pressed = rightActive,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(26.dp)
                .fillMaxHeight(0.62f)
                .testTag("hw_key_right")
        ) {
            Icon(
                Icons.Rounded.KeyboardArrowRight,
                "Right",
                tint = if (rightActive) Color.White else palette.keySecondaryText,
                modifier = Modifier.size(16.dp)
            )
        }

        // Raised Center OK visual cap (pointer handled cleanly by parent D-Pad cluster)
        val okShape = RoundedCornerShape(12.dp)
        Box(
            modifier = Modifier
                .size(width = 48.dp, height = 40.dp)
                .graphicsLayer { scaleX = centerScale; scaleY = centerScale }
                .clip(okShape)
                .background(
                    Brush.verticalGradient(
                        if (centerPressed) listOf(palette.keyPressedTop, palette.keyPressedBottom)
                        else listOf(palette.dpadCenterTop, palette.dpadCenterBottom)
                    )
                )
                .border(
                    width = if (centerPressed) 1.4.dp else 1.dp,
                    color = if (centerPressed) palette.keyPressedBorder else palette.keyBorder,
                    shape = okShape
                )
                .testTag("hw_key_ok"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .border(
                        1.5.dp,
                        if (centerPressed) Color.White else palette.keySecondaryText.copy(alpha = 0.7f),
                        CircleShape
                    )
            )
        }
    }
}

private fun computeDPadDirections(pos: Offset, width: Float, height: Float): Set<HardwareKey>? {
    val cx = width / 2f
    val cy = height / 2f
    if (cx <= 0f || cy <= 0f) return null
    val nx = (pos.x - cx) / cx
    val ny = (pos.y - cy) / cy
    // Inside a tiny dead-center pinpoint, keep current directions stable during cross-swipes
    if (hypot(nx, ny) < 0.08f) return null

    val angle = Math.toDegrees(atan2(ny.toDouble(), nx.toDouble()))
    return when {
        angle >= -22.5 && angle < 22.5 -> setOf(HardwareKey.RIGHT)
        angle >= 22.5 && angle < 67.5 -> setOf(HardwareKey.DOWN, HardwareKey.RIGHT)
        angle >= 67.5 && angle < 112.5 -> setOf(HardwareKey.DOWN)
        angle >= 112.5 && angle < 157.5 -> setOf(HardwareKey.DOWN, HardwareKey.LEFT)
        angle >= 157.5 || angle < -157.5 -> setOf(HardwareKey.LEFT)
        angle >= -157.5 && angle < -112.5 -> setOf(HardwareKey.UP, HardwareKey.LEFT)
        angle >= -112.5 && angle < -67.5 -> setOf(HardwareKey.UP)
        else -> setOf(HardwareKey.UP, HardwareKey.RIGHT)
    }
}

@Composable
private fun DPadCornerIndicator(active: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(if (active) Color(0xCC60A5FA) else Color.Transparent)
    )
}

@Composable
private fun DPadDirectionIndicator(
    pressed: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val scale by animateFloatAsState(if (pressed) 0.90f else 1f, tween(60), label = "dpadScale")

    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(8.dp))
            .background(if (pressed) Color(0x4460A5FA) else Color.Transparent),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
private fun HardwareKeyCap(
    palette: ShellPalette,
    hapticEnabled: Boolean,
    onKey: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val view = LocalView.current
    val currentHaptic by rememberUpdatedState(hapticEnabled)
    val currentOnKey by rememberUpdatedState(onKey)
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, tween(60), label = "keyScale")
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    if (pressed) listOf(palette.keyPressedTop, palette.keyPressedBottom)
                    else listOf(palette.keyTop, palette.keyBottom)
                )
            )
            .border(
                width = if (pressed) 1.4.dp else 1.dp,
                color = if (pressed) palette.keyPressedBorder else palette.keyBorder,
                shape = shape
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        if (currentHaptic) {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        }
                        currentOnKey(true)
                        try {
                            awaitRelease()
                        } finally {
                            pressed = false
                            currentOnKey(false)
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center,
        content = content
    )
}
