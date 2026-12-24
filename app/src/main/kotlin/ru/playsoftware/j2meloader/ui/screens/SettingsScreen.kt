package ru.playsoftware.j2meloader.ui.screens

import android.text.Html
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.playsoftware.j2meloader.data.storage.AppPreferences
import ru.playsoftware.j2meloader.data.storage.CrtMode
import ru.playsoftware.j2meloader.data.storage.EmulatorStorage
import ru.playsoftware.j2meloader.data.storage.ShellColor
import ru.playsoftware.j2meloader.data.storage.UiLanguage
import ru.playsoftware.j2meloader.ui.s40.HardwareKey
import ru.playsoftware.j2meloader.ui.s40.RegisterS40Handler
import ru.playsoftware.j2meloader.ui.s40.S40ListItemRow
import ru.playsoftware.j2meloader.ui.s40.S40ScrollbarTrack
import ru.playsoftware.j2meloader.ui.s40.S40Strings
import ru.playsoftware.j2meloader.ui.s40.ScreenChrome
import ru.playsoftware.j2meloader.ui.s40.SetS40Chrome
import ru.playsoftware.j2meloader.ui.s40.SoftkeyLabels
import ru.playsoftware.j2meloader.ui.theme.BodyFont
import ru.playsoftware.j2meloader.ui.viewmodel.MainViewModel

private data class SettingActionRow(
    val id: String,
    val label: String,
    val value: String,
    val hint: String,
    val onCycle: (Int) -> Unit,
    val onActivate: () -> Unit
)

@Composable
fun SettingsScreen(
    prefs: AppPreferences,
    storage: EmulatorStorage,
    viewModel: MainViewModel,
    onOpenProfiles: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenAbout: () -> Unit,
    onBack: () -> Unit
) {
    val copy = remember(prefs.uiLanguage) { S40Strings.forLanguage(prefs.uiLanguage) }
    var showLicenses by remember { mutableStateOf(false) }

    val rows = remember(prefs, copy) {
        listOf(
            SettingActionRow(
                id = "shell",
                label = copy.shellColorLabel,
                value = S40Strings.shellName(prefs.shellColor, copy),
                hint = "◀ ▶",
                onCycle = {
                    val next = if (prefs.shellColor == ShellColor.BLACK) ShellColor.CYAN else ShellColor.BLACK
                    viewModel.setShellColor(next)
                },
                onActivate = {
                    val next = if (prefs.shellColor == ShellColor.BLACK) ShellColor.CYAN else ShellColor.BLACK
                    viewModel.setShellColor(next)
                }
            ),
            SettingActionRow(
                id = "crt",
                label = copy.crtLabel,
                value = S40Strings.crtName(prefs.crtMode, copy),
                hint = "◀ ▶",
                onCycle = { dir ->
                    val all = CrtMode.entries
                    val next = all[(all.indexOf(prefs.crtMode) + dir + all.size) % all.size]
                    viewModel.setCrtMode(next)
                },
                onActivate = {
                    val all = CrtMode.entries
                    val next = all[(all.indexOf(prefs.crtMode) + 1) % all.size]
                    viewModel.setCrtMode(next)
                }
            ),
            SettingActionRow(
                id = "lang",
                label = copy.languageLabel,
                value = if (prefs.uiLanguage == UiLanguage.VI) copy.langVi else copy.langEn,
                hint = "◀ ▶",
                onCycle = {
                    val next = if (prefs.uiLanguage == UiLanguage.VI) UiLanguage.EN else UiLanguage.VI
                    viewModel.setUiLanguage(next)
                },
                onActivate = {
                    val next = if (prefs.uiLanguage == UiLanguage.VI) UiLanguage.EN else UiLanguage.VI
                    viewModel.setUiLanguage(next)
                }
            ),
            SettingActionRow(
                id = "haptic",
                label = copy.hapticLabel,
                value = if (prefs.vibration) copy.onLabel else copy.offLabel,
                hint = copy.softToggle,
                onCycle = { viewModel.setBooleanPref("vibration", !prefs.vibration) },
                onActivate = { viewModel.setBooleanPref("vibration", !prefs.vibration) }
            ),
            SettingActionRow(
                id = "keep_screen",
                label = copy.keepScreenLabel,
                value = if (prefs.keepScreenOn) copy.onLabel else copy.offLabel,
                hint = copy.softToggle,
                onCycle = { viewModel.setBooleanPref("keep_screen", !prefs.keepScreenOn) },
                onActivate = { viewModel.setBooleanPref("keep_screen", !prefs.keepScreenOn) }
            ),
            SettingActionRow(
                id = "status_bar",
                label = copy.statusBarLabel,
                value = if (prefs.showStatusBar) copy.onLabel else copy.offLabel,
                hint = copy.softToggle,
                onCycle = { viewModel.setBooleanPref("status_bar", !prefs.showStatusBar) },
                onActivate = { viewModel.setBooleanPref("status_bar", !prefs.showStatusBar) }
            ),
            SettingActionRow(
                id = "runner_toolbar",
                label = copy.runnerToolbarLabel,
                value = if (prefs.showToolbarInRunner) copy.onLabel else copy.offLabel,
                hint = copy.softToggle,
                onCycle = { viewModel.setBooleanPref("show_toolbar", !prefs.showToolbarInRunner) },
                onActivate = { viewModel.setBooleanPref("show_toolbar", !prefs.showToolbarInRunner) }
            ),
            SettingActionRow(
                id = "profiles",
                label = copy.profiles,
                value = prefs.defaultProfile.ifBlank { "—" },
                hint = "›",
                onCycle = {},
                onActivate = onOpenProfiles
            ),
            SettingActionRow(
                id = "backup",
                label = copy.backup,
                value = "ZIP",
                hint = "›",
                onCycle = {},
                onActivate = onOpenBackup
            ),
            SettingActionRow(
                id = "licenses",
                label = copy.licenses,
                value = "Apache 2.0",
                hint = "›",
                onCycle = {},
                onActivate = { showLicenses = true }
            ),
            SettingActionRow(
                id = "about",
                label = copy.about,
                value = "Mokia Nostalgia · v2.0",
                hint = "›",
                onCycle = {},
                onActivate = onOpenAbout
            )
        )
    }

    var focusedIdx by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    LaunchedEffect(focusedIdx) {
        listState.animateScrollToItem(focusedIdx.coerceIn(0, rows.lastIndex))
    }

    BackHandler {
        if (showLicenses) showLicenses = false else onBack()
    }

    SetS40Chrome(
        ScreenChrome(
            title = copy.settings,
            softkeys = SoftkeyLabels(
                left = copy.softChange,
                center = copy.softOk,
                right = copy.softBack
            ),
            showStatusBar = prefs.showStatusBar
        )
    )

    RegisterS40Handler("settings_screen") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        if (showLicenses) {
            if (key == HardwareKey.RSK || key == HardwareKey.END || key == HardwareKey.OK) {
                showLicenses = false
            }
            return@RegisterS40Handler true
        }
        when (key) {
            HardwareKey.UP -> focusedIdx = (focusedIdx - 1 + rows.size) % rows.size
            HardwareKey.DOWN -> focusedIdx = (focusedIdx + 1) % rows.size
            HardwareKey.LEFT -> rows[focusedIdx].onCycle(-1)
            HardwareKey.RIGHT -> rows[focusedIdx].onCycle(1)
            HardwareKey.OK, HardwareKey.LSK -> rows[focusedIdx].onActivate()
            HardwareKey.RSK, HardwareKey.END -> onBack()
            else -> {
                val d = key.digit
                if (d != null && d in 1..9 && d <= rows.size) {
                    focusedIdx = d - 1
                    rows[d - 1].onActivate()
                }
            }
        }
        true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                itemsIndexed(rows, key = { _, r -> r.id }) { idx, row ->
                    S40ListItemRow(
                        label = row.label,
                        valueText = row.value,
                        trailingHint = row.hint,
                        focused = idx == focusedIdx,
                        onClick = {
                            focusedIdx = idx
                            row.onActivate()
                        }
                    )
                }
            }
            S40ScrollbarTrack(listState = listState, totalCount = rows.size, modifier = Modifier.fillMaxHeight())
        }

        if (showLicenses) {
            val plain = remember {
                Html.fromHtml(storage.readLicensesHtml(), Html.FROM_HTML_MODE_COMPACT).toString()
            }
            SetS40Chrome(
                ScreenChrome(
                    title = copy.licenses,
                    softkeys = SoftkeyLabels(left = "", center = copy.softOk, right = copy.softBack),
                    showStatusBar = prefs.showStatusBar
                )
            )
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
                        .heightIn(max = 280.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0E203D))
                        .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(plain, fontFamily = BodyFont, fontSize = 10.sp, color = Color(0xFFE2E8F0))
                }
            }
        }
    }
}
