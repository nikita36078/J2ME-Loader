package ru.playsoftware.j2meloader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideogameAsset
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.playsoftware.j2meloader.data.db.AppFolderEntity
import ru.playsoftware.j2meloader.data.db.AppItemEntity
import ru.playsoftware.j2meloader.data.storage.AppPreferences
import ru.playsoftware.j2meloader.data.storage.EmulatorStorage
import ru.playsoftware.j2meloader.data.storage.SortField
import ru.playsoftware.j2meloader.data.storage.UiLanguage
import ru.playsoftware.j2meloader.ui.components.MidletIcon
import ru.playsoftware.j2meloader.ui.s40.HardwareKey
import ru.playsoftware.j2meloader.ui.s40.RegisterS40Handler
import ru.playsoftware.j2meloader.ui.s40.S40ConfirmOverlay
import ru.playsoftware.j2meloader.ui.s40.S40Copy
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
import ru.playsoftware.j2meloader.ui.theme.MonoFont
import ru.playsoftware.j2meloader.ui.viewmodel.LibraryUiState
import ru.playsoftware.j2meloader.ui.viewmodel.MainViewModel

private sealed interface S40LibrarySlot {
    data class FolderSlot(val folder: AppFolderEntity, val count: Int) : S40LibrarySlot
    data class AppSlot(val app: AppItemEntity) : S40LibrarySlot
    data class SystemTile(val kind: SystemTileKind) : S40LibrarySlot
}

private enum class SystemTileKind {
    INSTALL, PROFILES, SETTINGS
}

@Composable
fun AppsListScreen(
    state: LibraryUiState,
    prefs: AppPreferences,
    profileCount: Int,
    storage: EmulatorStorage,
    viewModel: MainViewModel,
    onPickInstallFiles: () -> Unit,
    onRunApp: (AppItemEntity) -> Unit,
    onConfigureApp: (AppItemEntity) -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenHelp: () -> Unit
) {
    val copy = remember(prefs.uiLanguage) { S40Strings.forLanguage(prefs.uiLanguage) }
    val isSelectionMode = state.selectedAppIds.isNotEmpty()
    val currentFolder = remember(state.folders, state.currentFolderId) {
        state.folders.find { it.id == state.currentFolderId }
    }

    val slots = remember(state.folders, state.apps, state.allApps, state.currentFolderId, state.searchQuery) {
        buildList<S40LibrarySlot> {
            val showFolders = state.currentFolderId == 0 && state.searchQuery.isBlank()
            if (showFolders) {
                state.folders.forEach { folder ->
                    add(S40LibrarySlot.FolderSlot(folder, state.allApps.count { it.folderId == folder.id }))
                }
            }
            state.apps.forEach { add(S40LibrarySlot.AppSlot(it)) }
            if (state.currentFolderId == 0 && state.searchQuery.isBlank()) {
                add(S40LibrarySlot.SystemTile(SystemTileKind.INSTALL))
                add(S40LibrarySlot.SystemTile(SystemTileKind.PROFILES))
                add(S40LibrarySlot.SystemTile(SystemTileKind.SETTINGS))
            }
        }
    }

    var focusedIndex by remember { mutableIntStateOf(0) }
    if (slots.isNotEmpty() && focusedIndex >= slots.size) {
        focusedIndex = slots.lastIndex
    }

    var showOptionsMenu by remember { mutableStateOf(false) }
    var searchExpanded by remember { mutableStateOf(false) }
    var showSortOverlay by remember { mutableStateOf(false) }
    var showNewFolderOverlay by remember { mutableStateOf(false) }
    var appToRename by remember { mutableStateOf<AppItemEntity?>(null) }
    var appToDelete by remember { mutableStateOf<AppItemEntity?>(null) }
    var appToMove by remember { mutableStateOf<AppItemEntity?>(null) }
    var appToInspect by remember { mutableStateOf<AppItemEntity?>(null) }
    var folderToRename by remember { mutableStateOf<AppFolderEntity?>(null) }
    var folderToDelete by remember { mutableStateOf<AppFolderEntity?>(null) }
    var showBulkMove by remember { mutableStateOf(false) }
    var showBulkDelete by remember { mutableStateOf(false) }

    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()

    LaunchedEffect(focusedIndex, prefs.gridView) {
        if (slots.isEmpty()) return@LaunchedEffect
        val clamped = focusedIndex.coerceIn(0, slots.lastIndex)
        if (prefs.gridView) {
            gridState.animateScrollToItem(clamped)
        } else {
            listState.animateScrollToItem(clamped)
        }
    }

    fun activateSlot(slot: S40LibrarySlot) {
        when (slot) {
            is S40LibrarySlot.FolderSlot -> viewModel.openFolder(slot.folder.id)
            is S40LibrarySlot.AppSlot -> {
                if (isSelectionMode) viewModel.toggleSelection(slot.app.id)
                else onRunApp(slot.app)
            }
            is S40LibrarySlot.SystemTile -> when (slot.kind) {
                SystemTileKind.INSTALL -> onPickInstallFiles()
                SystemTileKind.PROFILES -> onOpenProfiles()
                SystemTileKind.SETTINGS -> onOpenSettings()
            }
        }
    }

    val screenTitle = when {
        isSelectionMode -> "${state.selectedAppIds.size} ${copy.softSelect}"
        currentFolder != null -> currentFolder.name
        else -> copy.menuTitle
    }
    val rightSoftLabel = when {
        isSelectionMode -> copy.clearSelection
        searchExpanded -> copy.softCancel
        state.currentFolderId != 0 -> copy.softBack
        else -> copy.softExit
    }

    SetS40Chrome(
        ScreenChrome(
            title = screenTitle,
            softkeys = SoftkeyLabels(
                left = copy.softOptions,
                center = if (slots.isNotEmpty()) copy.softSelect else "",
                right = rightSoftLabel
            ),
            showStatusBar = prefs.showStatusBar
        )
    )

    BackHandler(enabled = showOptionsMenu || isSelectionMode || searchExpanded || state.currentFolderId != 0) {
        when {
            showOptionsMenu -> showOptionsMenu = false
            isSelectionMode -> viewModel.clearSelection()
            searchExpanded -> {
                searchExpanded = false
                viewModel.updateSearch("")
            }
            state.currentFolderId != 0 -> viewModel.openFolder(0)
        }
    }

    RegisterS40Handler(token = "library_screen") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        if (slots.isEmpty() && key !in listOf(HardwareKey.LSK, HardwareKey.RSK, HardwareKey.END)) {
            return@RegisterS40Handler true
        }
        val cols = if (prefs.gridView) 3 else 1
        when (key) {
            HardwareKey.UP -> {
                if (slots.isNotEmpty()) {
                    focusedIndex = (focusedIndex - cols + slots.size) % slots.size
                }
            }
            HardwareKey.DOWN -> {
                if (slots.isNotEmpty()) {
                    focusedIndex = (focusedIndex + cols) % slots.size
                }
            }
            HardwareKey.LEFT -> {
                if (slots.isNotEmpty()) {
                    focusedIndex = (focusedIndex - 1 + slots.size) % slots.size
                }
            }
            HardwareKey.RIGHT -> {
                if (slots.isNotEmpty()) {
                    focusedIndex = (focusedIndex + 1) % slots.size
                }
            }
            HardwareKey.OK, HardwareKey.CALL -> {
                slots.getOrNull(focusedIndex)?.let { activateSlot(it) }
            }
            HardwareKey.LSK -> {
                showOptionsMenu = true
            }
            HardwareKey.RSK, HardwareKey.END -> {
                when {
                    isSelectionMode -> viewModel.clearSelection()
                    searchExpanded -> {
                        searchExpanded = false
                        viewModel.updateSearch("")
                    }
                    state.currentFolderId != 0 -> viewModel.openFolder(0)
                }
            }
            else -> {
                val digit = key.digit
                if (digit != null && digit in 1..9 && digit <= slots.size) {
                    focusedIndex = digit - 1
                    activateSlot(slots[digit - 1])
                }
            }
        }
        true
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(visible = searchExpanded) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = { viewModel.updateSearch(it) },
                    placeholder = { Text(copy.search, fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF7DD3FC),
                        unfocusedBorderColor = Color(0xFF475569),
                        cursorColor = Color(0xFFFBBF24)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("search_input")
                )
            }

            if (state.apps.isEmpty() && state.folders.isEmpty() && state.currentFolderId == 0 && state.searchQuery.isBlank()) {
                // Show quick hint banner above S40 system tiles
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x55061529))
                        .border(1.dp, Color(0x447DD3FC), RoundedCornerShape(8.dp))
                        .clickable(onClick = onPickInstallFiles)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.VideogameAsset, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(copy.emptyTitle, fontFamily = BodyFont, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                        Text(copy.emptyHint, fontFamily = BodyFont, fontSize = 10.sp, color = Color(0xFFCBD5E1))
                    }
                }
            }

            if (slots.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        copy.emptyFilteredHint,
                        fontFamily = BodyFont,
                        fontSize = 12.sp,
                        color = Color(0xFFE2E8F0),
                        textAlign = TextAlign.Center
                    )
                }
            } else if (prefs.gridView) {
                Row(modifier = Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        itemsIndexed(slots) { index, slot ->
                            S40GridTile(
                                slot = slot,
                                slotNumber = if (index < 9) index + 1 else null,
                                focused = index == focusedIndex,
                                isSelectionMode = isSelectionMode,
                                selectedIds = state.selectedAppIds,
                                storage = storage,
                                copy = copy,
                                profileCount = profileCount,
                                onClick = {
                                    focusedIndex = index
                                    activateSlot(slot)
                                }
                            )
                        }
                        if (state.apps.isNotEmpty() || state.folders.isNotEmpty()) {
                            item(span = { GridItemSpan(3) }) {
                                Text(
                                    text = "${state.allApps.size} Java · ${state.folders.size} 📁",
                                    fontFamily = MonoFont,
                                    fontSize = 9.sp,
                                    color = Color(0xAA93C5FD),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                )
                            }
                        }
                    }
                    // Slim S40 right scrollbar indicator
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .fillMaxHeight()
                            .padding(vertical = 6.dp, horizontal = 1.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x33FFFFFF))
                    )
                }
            } else {
                Row(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        itemsIndexed(slots) { index, slot ->
                            S40ListSlotRow(
                                slot = slot,
                                focused = index == focusedIndex,
                                isSelectionMode = isSelectionMode,
                                selectedIds = state.selectedAppIds,
                                storage = storage,
                                copy = copy,
                                onClick = {
                                    focusedIndex = index
                                    activateSlot(slot)
                                }
                            )
                        }
                    }
                    S40ScrollbarTrack(
                        listState = listState,
                        totalCount = slots.size,
                        modifier = Modifier.fillMaxHeight()
                    )
                }
            }
        }

        // In-LCD S40 Options Popup Menu
        if (showOptionsMenu) {
            val focusedSlot = slots.getOrNull(focusedIndex)
            val actions = buildList {
                if (isSelectionMode) {
                    add(S40MenuAction("sel_all", copy.selectAll) { viewModel.selectAllVisible() })
                    add(S40MenuAction("sel_move", copy.moveSelected) { showBulkMove = true })
                    add(S40MenuAction("sel_del", copy.deleteSelected) { showBulkDelete = true })
                    add(S40MenuAction("sel_clr", copy.clearSelection) { viewModel.clearSelection() })
                } else {
                    when (focusedSlot) {
                        is S40LibrarySlot.AppSlot -> {
                            val app = focusedSlot.app
                            add(S40MenuAction("run", copy.runGame) { onRunApp(app) })
                            add(S40MenuAction("cfg", copy.gameSettings) { onConfigureApp(app) })
                            add(S40MenuAction("ins", copy.inspectJar) { appToInspect = app })
                            add(S40MenuAction("ren", copy.rename) { appToRename = app })
                            add(S40MenuAction("mov", copy.moveToFolder) { appToMove = app })
                            add(S40MenuAction("mark", copy.multiSelect) { viewModel.toggleSelection(app.id) })
                            add(S40MenuAction("del", copy.delete) { appToDelete = app })
                        }
                        is S40LibrarySlot.FolderSlot -> {
                            val folder = focusedSlot.folder
                            add(S40MenuAction("open", copy.softOpen) { viewModel.openFolder(folder.id) })
                            add(S40MenuAction("ren_f", copy.rename) { folderToRename = folder })
                            add(S40MenuAction("del_f", copy.delete) { folderToDelete = folder })
                        }
                        else -> {}
                    }
                    add(S40MenuAction("install", copy.installJar) { onPickInstallFiles() })
                    if (state.currentFolderId == 0) {
                        add(S40MenuAction("new_folder", copy.newFolder) { showNewFolderOverlay = true })
                    }
                    add(S40MenuAction("search", copy.search) {
                        searchExpanded = !searchExpanded
                        if (!searchExpanded) viewModel.updateSearch("")
                    })
                    add(S40MenuAction("view", if (prefs.gridView) copy.viewList else copy.viewGrid) {
                        viewModel.toggleViewMode()
                    })
                    add(S40MenuAction("sort", copy.sort) { showSortOverlay = true })
                    add(S40MenuAction("profiles", copy.profiles) { onOpenProfiles() })
                    add(S40MenuAction("settings", copy.settings) { onOpenSettings() })
                    add(S40MenuAction("help", copy.help) { onOpenHelp() })
                    add(S40MenuAction("about", copy.about) { onOpenAbout() })
                }
            }
            S40PopupMenuOverlay(
                title = copy.softOptions,
                actions = actions,
                copy = copy,
                onDismiss = { showOptionsMenu = false }
            )
        }

        if (showSortOverlay) {
            S40SortOverlay(
                currentField = prefs.sortField,
                ascending = prefs.sortAscending,
                lang = prefs.uiLanguage,
                copy = copy,
                onSelect = {
                    viewModel.setSort(it)
                    showSortOverlay = false
                },
                onDismiss = { showSortOverlay = false }
            )
        }

        if (showNewFolderOverlay) {
            S40TextInputOverlay(
                title = copy.newFolder,
                initialValue = "",
                copy = copy,
                onDismiss = { showNewFolderOverlay = false },
                onConfirm = { name ->
                    viewModel.createFolder(name)
                    showNewFolderOverlay = false
                }
            )
        }

        appToRename?.let { app ->
            S40TextInputOverlay(
                title = copy.rename,
                initialValue = app.title,
                copy = copy,
                onDismiss = { appToRename = null },
                onConfirm = { title ->
                    viewModel.renameApp(app.id, title)
                    appToRename = null
                }
            )
        }

        folderToRename?.let { folder ->
            S40TextInputOverlay(
                title = copy.rename,
                initialValue = folder.name,
                copy = copy,
                onDismiss = { folderToRename = null },
                onConfirm = { name ->
                    viewModel.renameFolder(folder.id, name)
                    folderToRename = null
                }
            )
        }

        appToDelete?.let { app ->
            S40ConfirmOverlay(
                title = copy.delete,
                message = "\"${app.title}\"?",
                confirmLabel = copy.delete,
                copy = copy,
                onDismiss = { appToDelete = null },
                onConfirm = {
                    viewModel.deleteApps(listOf(app))
                    appToDelete = null
                }
            )
        }

        folderToDelete?.let { folder ->
            S40ConfirmOverlay(
                title = copy.delete,
                message = "\"${folder.name}\"?",
                confirmLabel = copy.delete,
                copy = copy,
                onDismiss = { folderToDelete = null },
                onConfirm = {
                    viewModel.deleteFolder(folder)
                    folderToDelete = null
                }
            )
        }

        if (showBulkDelete) {
            val selectedApps = state.allApps.filter { state.selectedAppIds.contains(it.id) }
            S40ConfirmOverlay(
                title = copy.deleteSelected,
                message = "${selectedApps.size} MIDlet(s)?",
                confirmLabel = copy.delete,
                copy = copy,
                onDismiss = { showBulkDelete = false },
                onConfirm = {
                    viewModel.deleteApps(selectedApps)
                    showBulkDelete = false
                }
            )
        }

        appToMove?.let { app ->
            S40FolderPickerOverlay(
                folders = state.folders,
                copy = copy,
                onSelect = { fId ->
                    viewModel.moveApps(listOf(app.id), fId)
                    appToMove = null
                },
                onDismiss = { appToMove = null }
            )
        }

        if (showBulkMove) {
            S40FolderPickerOverlay(
                folders = state.folders,
                copy = copy,
                onSelect = { fId ->
                    viewModel.moveApps(state.selectedAppIds, fId)
                    showBulkMove = false
                },
                onDismiss = { showBulkMove = false }
            )
        }

        appToInspect?.let { app ->
            val descriptor = remember(app.path) { viewModel.loadDescriptor(app.path) }
            val report = remember(app.path) { viewModel.loadInspectionReport(app.path) }
            S40DescriptorOverlay(
                title = app.title,
                descriptor = descriptor,
                report = report,
                copy = copy,
                onDismiss = { appToInspect = null }
            )
        }
    }
}

@Composable
private fun S40GridTile(
    slot: S40LibrarySlot,
    slotNumber: Int?,
    focused: Boolean,
    isSelectionMode: Boolean,
    selectedIds: Set<Int>,
    storage: EmulatorStorage,
    copy: S40Copy,
    profileCount: Int,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (focused) Brush.verticalGradient(listOf(Color(0x667DD3FC), Color(0x332563EB)))
                else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
            )
            .border(
                width = if (focused) 1.4.dp else 0.dp,
                color = if (focused) Color(0xCCE0F2FE) else Color.Transparent,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 7.dp)
    ) {
        if (slotNumber != null) {
            Text(
                text = "$slotNumber",
                fontFamily = MonoFont,
                fontSize = 8.sp,
                color = if (focused) Color(0xFFFBBF24) else Color(0x66FFFFFF),
                modifier = Modifier.align(Alignment.TopStart)
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (slot) {
                is S40LibrarySlot.FolderSlot -> {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xCC0284C7)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Folder, slot.folder.name, tint = Color(0xFFFDE047), modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        slot.folder.name,
                        fontFamily = BodyFont,
                        fontSize = 10.sp,
                        fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
                is S40LibrarySlot.AppSlot -> {
                    val selected = selectedIds.contains(slot.app.id)
                    Box {
                        MidletIcon(storage = storage, imagePath = slot.app.imagePath, title = slot.app.title, size = 44.dp)
                        if (isSelectionMode) {
                            Icon(
                                if (selected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (selected) Color(0xFFFBBF24) else Color.White,
                                modifier = Modifier
                                    .size(16.dp)
                                    .align(Alignment.TopEnd)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        slot.app.title,
                        fontFamily = BodyFont,
                        fontSize = 10.sp,
                        fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
                is S40LibrarySlot.SystemTile -> {
                    val (icon, bg, label) = when (slot.kind) {
                        SystemTileKind.INSTALL -> Triple(Icons.Rounded.Add, Color(0xFF0EA5E9), copy.installJar.substringBefore(" "))
                        SystemTileKind.PROFILES -> Triple(Icons.Rounded.Layers, Color(0xFF8B5CF6), "${copy.profilesTitle} ($profileCount)")
                        SystemTileKind.SETTINGS -> Triple(Icons.Rounded.Settings, Color(0xFF475569), copy.settings)
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(bg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, label, tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        label,
                        fontFamily = BodyFont,
                        fontSize = 10.sp,
                        fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun S40ListSlotRow(
    slot: S40LibrarySlot,
    focused: Boolean,
    isSelectionMode: Boolean,
    selectedIds: Set<Int>,
    storage: EmulatorStorage,
    copy: S40Copy,
    onClick: () -> Unit
) {
    when (slot) {
        is S40LibrarySlot.FolderSlot -> S40ListItemRow(
            label = "📁 ${slot.folder.name}",
            valueText = "${slot.count} item(s)",
            focused = focused,
            onClick = onClick
        )
        is S40LibrarySlot.AppSlot -> {
            val selected = selectedIds.contains(slot.app.id)
            S40ListItemRow(
                label = if (isSelectionMode) (if (selected) "[✓] ${slot.app.title}" else "[ ] ${slot.app.title}") else slot.app.title,
                valueText = "${slot.app.author} · v${slot.app.version}",
                focused = focused,
                onClick = onClick
            )
        }
        is S40LibrarySlot.SystemTile -> {
            val label = when (slot.kind) {
                SystemTileKind.INSTALL -> "+ ${copy.installJar}"
                SystemTileKind.PROFILES -> "⚙ ${copy.profiles}"
                SystemTileKind.SETTINGS -> "⚙ ${copy.settings}"
            }
            S40ListItemRow(label = label, focused = focused, onClick = onClick)
        }
    }
}

@Composable
private fun S40SortOverlay(
    currentField: SortField,
    ascending: Boolean,
    lang: UiLanguage,
    copy: S40Copy,
    onSelect: (SortField) -> Unit,
    onDismiss: () -> Unit
) {
    val fields = SortField.entries
    var idx by remember { mutableIntStateOf(fields.indexOf(currentField).coerceAtLeast(0)) }
    SetS40Chrome(ScreenChrome(copy.sort, SoftkeyLabels(copy.softSelect, copy.softOk, copy.softCancel)))
    RegisterS40Handler("s40_sort") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.UP -> idx = (idx - 1 + fields.size) % fields.size
            HardwareKey.DOWN -> idx = (idx + 1) % fields.size
            HardwareKey.LSK, HardwareKey.OK -> onSelect(fields[idx])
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
                .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            fields.forEachIndexed { i, field ->
                val lbl = if (lang == UiLanguage.VI) field.labelVi else field.labelEn
                val mark = if (field == currentField) (if (ascending) "↑" else "↓") else ""
                S40ListItemRow(label = lbl, trailingHint = mark, focused = idx == i, onClick = { onSelect(field) })
            }
        }
    }
}

@Composable
private fun S40FolderPickerOverlay(
    folders: List<AppFolderEntity>,
    copy: S40Copy,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val entries = remember(folders) { listOf(0 to "Root") + folders.map { it.id to it.name } }
    var idx by remember { mutableIntStateOf(0) }
    SetS40Chrome(ScreenChrome(copy.moveToFolder, SoftkeyLabels(copy.softSelect, copy.softOk, copy.softCancel)))
    RegisterS40Handler("s40_move_folder") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.UP -> idx = (idx - 1 + entries.size) % entries.size
            HardwareKey.DOWN -> idx = (idx + 1) % entries.size
            HardwareKey.LSK, HardwareKey.OK -> onSelect(entries[idx].first)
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
                .heightIn(max = 260.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E203D))
                .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            entries.forEachIndexed { i, (id, name) ->
                S40ListItemRow(label = "📁 $name", focused = idx == i, onClick = { onSelect(id) })
            }
        }
    }
}
