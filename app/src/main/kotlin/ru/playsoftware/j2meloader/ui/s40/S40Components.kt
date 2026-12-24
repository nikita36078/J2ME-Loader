package ru.playsoftware.j2meloader.ui.s40

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.playsoftware.j2meloader.ui.theme.BodyFont
import ru.playsoftware.j2meloader.ui.theme.MonoFont

/**
 * S40-styled popup Options Menu rendered inside the LCD viewport and fully controllable
 * by D-Pad Up/Down, Center OK, LSK, RSK, and numeric 1-9 keys.
 */
data class S40MenuAction(
    val id: String,
    val label: String,
    val onTrigger: () -> Unit
)

@Composable
fun S40PopupMenuOverlay(
    title: String,
    actions: List<S40MenuAction>,
    copy: S40Copy,
    onDismiss: () -> Unit
) {
    var selectedIdx by remember(actions) { mutableIntStateOf(0) }

    BackHandler(onBack = onDismiss)

    SetS40Chrome(
        ScreenChrome(
            title = title,
            softkeys = SoftkeyLabels(left = copy.softSelect, center = copy.softOk, right = copy.softBack)
        )
    )

    RegisterS40Handler(token = "s40_popup_menu") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.UP -> {
                if (actions.isNotEmpty()) selectedIdx = (selectedIdx - 1 + actions.size) % actions.size
            }
            HardwareKey.DOWN -> {
                if (actions.isNotEmpty()) selectedIdx = (selectedIdx + 1) % actions.size
            }
            HardwareKey.OK, HardwareKey.LSK, HardwareKey.CALL -> {
                actions.getOrNull(selectedIdx)?.let {
                    onDismiss()
                    it.onTrigger()
                }
            }
            HardwareKey.RSK, HardwareKey.END -> onDismiss()
            else -> {
                val d = key.digit
                if (d != null && d in 1..actions.size) {
                    onDismiss()
                    actions[d - 1].onTrigger()
                }
            }
        }
        true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99020814))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomStart
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .heightIn(max = 270.dp)
                .padding(6.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xF20D1F3C))
                .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(8.dp))
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState())
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            actions.forEachIndexed { idx, action ->
                val focused = idx == selectedIdx
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (focused) Brush.horizontalGradient(listOf(Color(0xFF2563EB), Color(0xFF1D4ED8)))
                            else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                        )
                        .clickable {
                            onDismiss()
                            action.onTrigger()
                        }
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (idx < 9) {
                        Text(
                            "${idx + 1}.",
                            fontFamily = MonoFont,
                            fontSize = 10.sp,
                            color = if (focused) Color(0xFFFBBF24) else Color(0xFF7DD3FC),
                            modifier = Modifier.width(18.dp)
                        )
                    }
                    Text(
                        text = action.label,
                        fontFamily = BodyFont,
                        fontSize = 12.sp,
                        fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun S40ListItemRow(
    label: String,
    valueText: String? = null,
    focused: Boolean,
    onClick: () -> Unit,
    trailingHint: String? = null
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
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                fontFamily = BodyFont,
                fontSize = 12.sp,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!valueText.isNullOrEmpty()) {
                Text(
                    text = valueText,
                    fontFamily = MonoFont,
                    fontSize = 10.sp,
                    color = if (focused) Color(0xFFFDE68A) else Color(0xFF93C5FD),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!trailingHint.isNullOrEmpty()) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = trailingHint,
                fontFamily = MonoFont,
                fontSize = 10.sp,
                color = if (focused) Color.White else Color(0xFF94A3B8)
            )
        }
    }
}

@Composable
fun S40SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        fontFamily = MonoFont,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFFFBBF24),
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
    )
}

@Composable
fun S40ScrollbarTrack(
    listState: LazyListState,
    totalCount: Int,
    modifier: Modifier = Modifier
) {
    if (totalCount <= 0) return
    val first = listState.firstVisibleItemIndex
    val ratio = (first.toFloat() / maxOf(1, totalCount - 1)).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .width(4.dp)
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0x33FFFFFF))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxSize(0.28f)
                .align(
                    when {
                        ratio < 0.33f -> Alignment.TopCenter
                        ratio > 0.67f -> Alignment.BottomCenter
                        else -> Alignment.Center
                    }
                )
                .clip(RoundedCornerShape(50))
                .background(Color(0xCC93C5FD))
        )
    }
}

/**
 * In-LCD Text Input Dialog controlled via touch OR D-Pad / LSK(Save) / RSK(Cancel).
 */
@Composable
fun S40TextInputOverlay(
    title: String,
    initialValue: String,
    copy: S40Copy,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }

    BackHandler(onBack = onDismiss)

    SetS40Chrome(
        ScreenChrome(
            title = title,
            softkeys = SoftkeyLabels(left = copy.softSave, center = copy.softOk, right = copy.softCancel)
        )
    )

    RegisterS40Handler(token = "s40_text_input") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.LSK, HardwareKey.OK -> {
                val trimmed = text.trim()
                if (trimmed.isNotEmpty()) onConfirm(trimmed)
            }
            HardwareKey.RSK, HardwareKey.END -> onDismiss()
            else -> {}
        }
        true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC040A16))
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E203D))
                .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, fontFamily = BodyFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF60A5FA),
                    unfocusedBorderColor = Color(0xFF475569),
                    cursorColor = Color(0xFFFBBF24)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "${copy.softSave} (LSK) · ${copy.softCancel} (RSK)",
                fontFamily = MonoFont,
                fontSize = 10.sp,
                color = Color(0xFF93C5FD)
            )
        }
    }
}

/**
 * In-LCD Confirmation Dialog navigable by LSK/OK (Confirm) and RSK/End (Cancel).
 */
@Composable
fun S40ConfirmOverlay(
    title: String,
    message: String,
    confirmLabel: String,
    copy: S40Copy,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    SetS40Chrome(
        ScreenChrome(
            title = title,
            softkeys = SoftkeyLabels(left = confirmLabel, center = copy.softOk, right = copy.softCancel)
        )
    )

    RegisterS40Handler(token = "s40_confirm") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.LSK, HardwareKey.OK -> onConfirm()
            HardwareKey.RSK, HardwareKey.END -> onDismiss()
            else -> {}
        }
        true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC040A16))
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E203D))
                .border(1.5.dp, Color(0xFFF59E0B), RoundedCornerShape(10.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, fontFamily = BodyFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFFBBF24))
            Text(message, fontFamily = BodyFont, fontSize = 12.sp, color = Color(0xFFE2E8F0))
        }
    }
}

/**
 * In-LCD Color Picker navigable by D-Pad Up/Down (channel), Left/Right (step +/-16), and OK/LSK (apply).
 */
@Composable
fun S40ColorPickerOverlay(
    title: String,
    initialRgb: Int,
    copy: S40Copy,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var r by remember { mutableFloatStateOf(((initialRgb shr 16) and 0xFF).toFloat()) }
    var g by remember { mutableFloatStateOf(((initialRgb shr 8) and 0xFF).toFloat()) }
    var b by remember { mutableFloatStateOf((initialRgb and 0xFF).toFloat()) }
    var activeChannel by remember { mutableIntStateOf(0) }

    val combined = ((r.toInt() and 0xFF) shl 16) or ((g.toInt() and 0xFF) shl 8) or (b.toInt() and 0xFF)

    BackHandler(onBack = onDismiss)

    SetS40Chrome(
        ScreenChrome(
            title = title,
            softkeys = SoftkeyLabels(left = copy.softSave, center = copy.softOk, right = copy.softCancel)
        )
    )

    RegisterS40Handler(token = "s40_color_picker") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.UP -> activeChannel = (activeChannel + 2) % 3
            HardwareKey.DOWN -> activeChannel = (activeChannel + 1) % 3
            HardwareKey.LEFT -> when (activeChannel) {
                0 -> r = (r - 16f).coerceIn(0f, 255f)
                1 -> g = (g - 16f).coerceIn(0f, 255f)
                else -> b = (b - 16f).coerceIn(0f, 255f)
            }
            HardwareKey.RIGHT -> when (activeChannel) {
                0 -> r = (r + 16f).coerceIn(0f, 255f)
                1 -> g = (g + 16f).coerceIn(0f, 255f)
                else -> b = (b + 16f).coerceIn(0f, 255f)
            }
            HardwareKey.LSK, HardwareKey.OK -> onConfirm(combined)
            HardwareKey.RSK, HardwareKey.END -> onDismiss()
            else -> {}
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
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E203D))
                .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF000000 or combined.toLong()))
                        .border(1.dp, Color.White, RoundedCornerShape(6.dp))
                )
                Text(String.format("#%06X", combined), fontFamily = MonoFont, fontSize = 13.sp, color = Color.White)
            }
            listOf(Triple(0, "R: ${r.toInt()}", r to { v: Float -> r = v }),
                Triple(1, "G: ${g.toInt()}", g to { v: Float -> g = v }),
                Triple(2, "B: ${b.toInt()}", b to { v: Float -> b = v })
            ).forEach { (idx, lbl, pair) ->
                val focused = activeChannel == idx
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (focused) Color(0x333B82F6) else Color.Transparent)
                        .padding(horizontal = 4.dp)
                ) {
                    Text(lbl, fontFamily = MonoFont, fontSize = 11.sp, color = Color.White, modifier = Modifier.width(54.dp))
                    Slider(
                        value = pair.first,
                        onValueChange = { activeChannel = idx; pair.second(it) },
                        valueRange = 0f..255f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFFFBBF24),
                            activeTrackColor = Color(0xFF60A5FA)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
