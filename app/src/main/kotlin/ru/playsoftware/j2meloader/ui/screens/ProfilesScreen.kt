package ru.playsoftware.j2meloader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.playsoftware.j2meloader.data.storage.UiLanguage
import ru.playsoftware.j2meloader.ui.s40.HardwareKey
import ru.playsoftware.j2meloader.ui.s40.RegisterS40Handler
import ru.playsoftware.j2meloader.ui.s40.S40ConfirmOverlay
import ru.playsoftware.j2meloader.ui.s40.S40ListItemRow
import ru.playsoftware.j2meloader.ui.s40.S40MenuAction
import ru.playsoftware.j2meloader.ui.s40.S40PopupMenuOverlay
import ru.playsoftware.j2meloader.ui.s40.S40ScrollbarTrack
import ru.playsoftware.j2meloader.ui.s40.S40Strings
import ru.playsoftware.j2meloader.ui.s40.S40TextInputOverlay
import ru.playsoftware.j2meloader.ui.s40.ScreenChrome
import ru.playsoftware.j2meloader.ui.s40.SetS40Chrome
import ru.playsoftware.j2meloader.ui.s40.SoftkeyLabels
import ru.playsoftware.j2meloader.ui.theme.BodyFont

@Composable
fun ProfilesScreen(
    profiles: List<String>,
    defaultProfile: String,
    uiLanguage: UiLanguage,
    showStatusBar: Boolean,
    onCreateProfile: (String) -> Unit,
    onEditProfile: (String) -> Unit,
    onRenameProfile: (String, String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onSetDefault: (String) -> Unit,
    onBack: () -> Unit
) {
    val copy = remember(uiLanguage) { S40Strings.forLanguage(uiLanguage) }
    var focusedIdx by remember { mutableIntStateOf(0) }
    if (profiles.isNotEmpty() && focusedIdx >= profiles.size) focusedIdx = profiles.lastIndex

    var showOptions by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    LaunchedEffect(focusedIdx) {
        if (profiles.isNotEmpty()) listState.animateScrollToItem(focusedIdx.coerceIn(0, profiles.lastIndex))
    }

    BackHandler {
        if (showOptions) showOptions = false else onBack()
    }

    SetS40Chrome(
        ScreenChrome(
            title = copy.profilesTitle,
            softkeys = SoftkeyLabels(
                left = copy.softOptions,
                center = if (profiles.isNotEmpty()) copy.softEdit else copy.createProfile,
                right = copy.softBack
            ),
            showStatusBar = showStatusBar
        )
    )

    RegisterS40Handler("profiles_screen") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.UP -> if (profiles.isNotEmpty()) focusedIdx = (focusedIdx - 1 + profiles.size) % profiles.size
            HardwareKey.DOWN -> if (profiles.isNotEmpty()) focusedIdx = (focusedIdx + 1) % profiles.size
            HardwareKey.OK -> {
                val target = profiles.getOrNull(focusedIdx)
                if (target != null) onEditProfile(target) else showCreate = true
            }
            HardwareKey.LSK -> showOptions = true
            HardwareKey.RSK, HardwareKey.END -> onBack()
            else -> {
                val d = key.digit
                if (d != null && d in 1..9 && d <= profiles.size) {
                    focusedIdx = d - 1
                    onEditProfile(profiles[d - 1])
                }
            }
        }
        true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (profiles.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(copy.profilesTitle, fontFamily = BodyFont, fontSize = 14.sp, color = Color.White)
                Text(
                    copy.createProfile,
                    fontFamily = BodyFont,
                    fontSize = 11.sp,
                    color = Color(0xFF93C5FD),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    itemsIndexed(profiles) { idx, name ->
                        val isDef = name == defaultProfile
                        S40ListItemRow(
                            label = if (isDef) "★ $name" else name,
                            valueText = if (isDef) copy.defaultBadge else null,
                            focused = idx == focusedIdx,
                            onClick = {
                                focusedIdx = idx
                                onEditProfile(name)
                            }
                        )
                    }
                }
                S40ScrollbarTrack(listState = listState, totalCount = profiles.size, modifier = Modifier.fillMaxHeight())
            }
        }

        if (showOptions) {
            val selected = profiles.getOrNull(focusedIdx)
            val actions = buildList {
                add(S40MenuAction("new", copy.createProfile) { showCreate = true })
                if (selected != null) {
                    val isDef = selected == defaultProfile
                    add(S40MenuAction("edit", copy.softEdit) { onEditProfile(selected) })
                    add(S40MenuAction("def", if (isDef) copy.clearDefault else copy.setDefault) {
                        onSetDefault(if (isDef) "" else selected)
                    })
                    add(S40MenuAction("ren", copy.rename) { renameTarget = selected })
                    add(S40MenuAction("del", copy.delete) { deleteTarget = selected })
                }
            }
            S40PopupMenuOverlay(
                title = copy.softOptions,
                actions = actions,
                copy = copy,
                onDismiss = { showOptions = false }
            )
        }

        if (showCreate) {
            S40TextInputOverlay(
                title = copy.createProfile,
                initialValue = "",
                copy = copy,
                onDismiss = { showCreate = false },
                onConfirm = { name ->
                    showCreate = false
                    onCreateProfile(name)
                }
            )
        }

        renameTarget?.let { oldName ->
            S40TextInputOverlay(
                title = copy.rename,
                initialValue = oldName,
                copy = copy,
                onDismiss = { renameTarget = null },
                onConfirm = { newName ->
                    onRenameProfile(oldName, newName)
                    renameTarget = null
                }
            )
        }

        deleteTarget?.let { name ->
            S40ConfirmOverlay(
                title = copy.delete,
                message = "\"$name\"?",
                confirmLabel = copy.delete,
                copy = copy,
                onDismiss = { deleteTarget = null },
                onConfirm = {
                    onDeleteProfile(name)
                    deleteTarget = null
                }
            )
        }
    }
}
