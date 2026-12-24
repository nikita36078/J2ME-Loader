package ru.playsoftware.j2meloader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.playsoftware.j2meloader.data.storage.UiLanguage
import ru.playsoftware.j2meloader.ui.s40.HardwareKey
import ru.playsoftware.j2meloader.ui.s40.RegisterS40Handler
import ru.playsoftware.j2meloader.ui.s40.S40ListItemRow
import ru.playsoftware.j2meloader.ui.s40.S40Strings
import ru.playsoftware.j2meloader.ui.s40.ScreenChrome
import ru.playsoftware.j2meloader.ui.s40.SetS40Chrome
import ru.playsoftware.j2meloader.ui.s40.SoftkeyLabels
import ru.playsoftware.j2meloader.ui.theme.BodyFont
import ru.playsoftware.j2meloader.ui.theme.MonoFont
import ru.playsoftware.j2meloader.ui.viewmodel.BackupUiState

@Composable
fun BackupScreen(
    state: BackupUiState,
    uiLanguage: UiLanguage,
    showStatusBar: Boolean,
    onExportClick: () -> Unit,
    onImportClick: () -> Unit,
    onBack: () -> Unit
) {
    val copy = remember(uiLanguage) { S40Strings.forLanguage(uiLanguage) }
    var focusedIdx by remember { mutableIntStateOf(0) }

    BackHandler(onBack = onBack)

    SetS40Chrome(
        ScreenChrome(
            title = copy.backupTitle,
            softkeys = SoftkeyLabels(
                left = copy.softSelect,
                center = copy.softOk,
                right = copy.softBack
            ),
            showStatusBar = showStatusBar
        )
    )

    RegisterS40Handler("backup_screen") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.UP, HardwareKey.DOWN -> focusedIdx = (focusedIdx + 1) % 2
            HardwareKey.OK, HardwareKey.LSK -> if (!state.isWorking) {
                if (focusedIdx == 0) onExportClick() else onImportClick()
            }
            HardwareKey.NUM_1 -> if (!state.isWorking) { focusedIdx = 0; onExportClick() }
            HardwareKey.NUM_2 -> if (!state.isWorking) { focusedIdx = 1; onImportClick() }
            HardwareKey.RSK, HardwareKey.END -> onBack()
            else -> {}
        }
        true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        S40ListItemRow(
            label = "1. ${copy.exportZip}",
            valueText = copy.exportDesc,
            trailingHint = "ZIP ↑",
            focused = focusedIdx == 0,
            onClick = {
                focusedIdx = 0
                if (!state.isWorking) onExportClick()
            }
        )

        S40ListItemRow(
            label = "2. ${copy.importZip}",
            valueText = copy.importDesc,
            trailingHint = "ZIP ↓",
            focused = focusedIdx == 1,
            onClick = {
                focusedIdx = 1
                if (!state.isWorking) onImportClick()
            }
        )

        if (state.isWorking || state.statusMessage != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (state.isError) Color(0x66991B1B) else Color(0x661E3A8A))
                    .border(
                        1.dp,
                        if (state.isError) Color(0xFFF87171) else Color(0xFF60A5FA),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (state.isWorking) {
                    LinearProgressIndicator(
                        progress = { (state.progress / 100f).coerceIn(0f, 1f) },
                        color = Color(0xFFFBBF24),
                        trackColor = Color(0x33FFFFFF),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("${state.progress}%", fontFamily = MonoFont, fontSize = 10.sp, color = Color.White)
                }
                state.statusMessage?.let {
                    Text(it, fontFamily = BodyFont, fontSize = 11.sp, color = Color.White)
                }
            }
        }
    }
}
