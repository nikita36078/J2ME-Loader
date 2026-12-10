package ru.playsoftware.j2meloader.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shortcut
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import ru.playsoftware.j2meloader.R
import ru.playsoftware.j2meloader.data.installer.InstallVersionStatus
import ru.playsoftware.j2meloader.data.model.AppItem
import ru.playsoftware.j2meloader.data.storage.AppSortField
import ru.playsoftware.j2meloader.data.storage.AppsViewMode
import ru.playsoftware.j2meloader.ui.InstallerUiState
import ru.playsoftware.j2meloader.ui.MainViewModel
import ru.playsoftware.j2meloader.ui.components.AboutDialog
import ru.playsoftware.j2meloader.ui.components.ConfirmDialog
import ru.playsoftware.j2meloader.ui.components.HelpDialog
import ru.playsoftware.j2meloader.ui.components.LicensesDialog
import ru.playsoftware.j2meloader.ui.components.TextPromptDialog
import ru.playsoftware.j2meloader.ui.theme.JetBrainsMonoFamily
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: MainViewModel,
    onOpenConfig: (AppItem) -> Unit,
    onLaunchApp: (AppItem) -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val apps by viewModel.filteredApps.collectAsStateWithLifecycle()
    val settings by viewModel.globalSettings.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val installerState by viewModel.installerState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var searchOpen by remember { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(false) }
    var sortDialogOpen by remember { mutableStateOf(false) }
    var installSheetOpen by remember { mutableStateOf(false) }
    var urlDialogOpen by remember { mutableStateOf(false) }
    var helpOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }
    var licensesOpen by remember { mutableStateOf(false) }

    var contextApp by remember { mutableStateOf<AppItem?>(null) }
    var renamingApp by remember { mutableStateOf<AppItem?>(null) }
    var deletingApp by remember { mutableStateOf<AppItem?>(null) }

    val openPackagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.installUris(uris)
        }
    }

    val pickJarForJadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.attachJarForPendingJad(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (searchOpen) {
                TopAppBar(
                    title = {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = viewModel::setSearchQuery,
                            placeholder = { Text(stringResource(R.string.action_search_hint)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("library_search_input")
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                searchOpen = false
                                viewModel.setSearchQuery("")
                            },
                            modifier = Modifier.testTag("library_search_close")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close search")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            } else {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.library_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                            if (apps.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(99.dp)
                                ) {
                                    Text(
                                        text = "${apps.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { searchOpen = true },
                            modifier = Modifier.testTag("library_search_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search MIDlets")
                        }
                        IconButton(
                            onClick = viewModel::toggleViewMode,
                            modifier = Modifier.testTag("library_toggle_view_button")
                        ) {
                            Icon(
                                imageVector = if (settings.appsViewMode == AppsViewMode.GRID) {
                                    Icons.AutoMirrored.Filled.ViewList
                                } else {
                                    Icons.Default.GridView
                                },
                                contentDescription = stringResource(R.string.action_toggle_view)
                            )
                        }
                        IconButton(
                            onClick = { sortDialogOpen = true },
                            modifier = Modifier.testTag("library_sort_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = stringResource(R.string.action_sort))
                        }
                        Box {
                            IconButton(
                                onClick = { overflowOpen = true },
                                modifier = Modifier.testTag("library_overflow_button")
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More options")
                            }
                            DropdownMenu(
                                expanded = overflowOpen,
                                onDismissRequest = { overflowOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.profiles_title)) },
                                    leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null) },
                                    onClick = {
                                        overflowOpen = false
                                        onOpenProfiles()
                                    },
                                    modifier = Modifier.testTag("menu_profiles")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.settings_title)) },
                                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                    onClick = {
                                        overflowOpen = false
                                        onOpenSettings()
                                    },
                                    modifier = Modifier.testTag("menu_settings")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_save_log)) },
                                    leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                                    onClick = {
                                        overflowOpen = false
                                        viewModel.saveLog()
                                    },
                                    modifier = Modifier.testTag("menu_save_log")
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_help)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null) },
                                    onClick = {
                                        overflowOpen = false
                                        helpOpen = true
                                    },
                                    modifier = Modifier.testTag("menu_help")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_about)) },
                                    leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                    onClick = {
                                        overflowOpen = false
                                        aboutOpen = true
                                    },
                                    modifier = Modifier.testTag("menu_about")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_licenses)) },
                                    leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                                    onClick = {
                                        overflowOpen = false
                                        licensesOpen = true
                                    },
                                    modifier = Modifier.testTag("menu_licenses")
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { installSheetOpen = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Install") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("install_midlet_fab")
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (apps.isEmpty()) {
                EmptyLibraryState(
                    hasQuery = searchQuery.isNotBlank(),
                    onClearSearch = { viewModel.setSearchQuery("") },
                    onInstallClick = { installSheetOpen = true },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (settings.appsViewMode == AppsViewMode.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 152.dp),
                    contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(apps, key = { it.id }) { app ->
                        MidletGridCard(
                            app = app,
                            appsRootDir = viewModel.appsRootDir,
                            onClick = { onOpenConfig(app) },
                            onLongClick = { contextApp = app },
                            onStartClick = { onLaunchApp(app) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                ) {
                    items(apps, key = { it.id }) { app ->
                        MidletListCard(
                            app = app,
                            appsRootDir = viewModel.appsRootDir,
                            onClick = { onOpenConfig(app) },
                            onLongClick = { contextApp = app },
                            onStartClick = { onLaunchApp(app) },
                            onMoreClick = { contextApp = app }
                        )
                    }
                }
            }
        }
    }

    if (sortDialogOpen) {
        SortDialog(
            currentField = settings.sortField,
            descending = settings.sortDescending,
            onSelect = { field ->
                viewModel.selectSort(field)
            },
            onDismiss = { sortDialogOpen = false }
        )
    }

    if (installSheetOpen) {
        ModalBottomSheet(onDismissRequest = { installSheetOpen = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Install MIDlet Package",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    "Choose local .jar, .jad, or .kjx files (single or batch) or fetch a remote JAD descriptor.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                ListItem(
                    headlineContent = { Text(stringResource(R.string.action_install_file)) },
                    supportingContent = { Text("Select one or multiple MIDlet archives") },
                    leadingContent = {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            installSheetOpen = false
                            openPackagesLauncher.launch(arrayOf("*/*"))
                        }
                        .testTag("install_from_file_option")
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.action_install_url)) },
                    supportingContent = { Text("Download JAD and linked JAR over HTTP/HTTPS") },
                    leadingContent = {
                        Icon(Icons.Default.Link, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            installSheetOpen = false
                            urlDialogOpen = true
                        }
                        .testTag("install_from_url_option")
                )
            }
        }
    }

    if (urlDialogOpen) {
        TextPromptDialog(
            title = stringResource(R.string.action_install_url),
            initialValue = "https://",
            label = "JAD URL",
            confirmText = "Fetch",
            testTagPrefix = "jad_url",
            onDismiss = { urlDialogOpen = false },
            onConfirm = { urlText ->
                urlDialogOpen = false
                viewModel.prepareSingleInstall(Uri.parse(urlText.trim()))
            }
        )
    }

    contextApp?.let { selected ->
        AppActionsBottomSheet(
            app = selected,
            onDismiss = { contextApp = null },
            onStart = {
                contextApp = null
                onLaunchApp(selected)
            },
            onSettings = {
                contextApp = null
                onOpenConfig(selected)
            },
            onRename = {
                contextApp = null
                renamingApp = selected
            },
            onReinstall = {
                contextApp = null
                viewModel.prepareReinstall(selected)
            },
            onShortcut = {
                contextApp = null
                viewModel.createShortcut(selected)
            },
            onDelete = {
                contextApp = null
                deletingApp = selected
            }
        )
    }

    renamingApp?.let { target ->
        TextPromptDialog(
            title = stringResource(R.string.action_rename),
            initialValue = target.title,
            label = "Title",
            confirmText = stringResource(R.string.action_save),
            testTagPrefix = "rename_app",
            onDismiss = { renamingApp = null },
            onConfirm = { newTitle ->
                renamingApp = null
                viewModel.renameApp(target, newTitle)
            }
        )
    }

    deletingApp?.let { target ->
        ConfirmDialog(
            title = stringResource(R.string.action_delete),
            message = "Delete ${target.title} along with its configuration and RMS save data?",
            confirmLabel = stringResource(R.string.action_delete),
            onDismiss = { deletingApp = null },
            onConfirm = {
                deletingApp = null
                viewModel.deleteApp(target)
            }
        )
    }

    InstallerDialogs(
        state = installerState,
        onDismiss = viewModel::dismissInstaller,
        onConfirmInstall = viewModel::confirmInstall,
        onPickJar = { pickJarForJadLauncher.launch(arrayOf("application/java-archive", "*/*")) },
        onLaunchInstalled = { app ->
            viewModel.dismissInstaller()
            onOpenConfig(app)
        }
    )

    if (helpOpen) HelpDialog(onDismiss = { helpOpen = false })
    if (aboutOpen) AboutDialog(onDismiss = { aboutOpen = false })
    if (licensesOpen) LicensesDialog(onDismiss = { licensesOpen = false })
}

@Composable
private fun EmptyLibraryState(
    hasQuery: Boolean,
    onClearSearch: () -> Unit,
    onInstallClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(R.drawable.img_empty_midlet_1796899584420),
            contentDescription = "No MIDlets installed illustration",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .widthIn(max = 280.dp)
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(22.dp))
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = if (hasQuery) "No Matching MIDlets" else stringResource(R.string.empty_library_title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (hasQuery) "Try clearing your search filter or checking a different title or vendor."
            else stringResource(R.string.empty_library_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp)
        )
        Spacer(Modifier.height(20.dp))
        if (hasQuery) {
            OutlinedButton(
                onClick = onClearSearch,
                modifier = Modifier.testTag("empty_clear_search_button")
            ) {
                Text("Clear Search")
            }
        } else {
            Button(
                onClick = onInstallClick,
                modifier = Modifier.testTag("empty_install_button")
            ) {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_install_file))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MidletGridCard(
    app: AppItem,
    appsRootDir: File,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onStartClick: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("midlet_grid_card_${app.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MidletIconBox(app = app, appsRootDir = appsRootDir, sizeDp = 56)
            Spacer(Modifier.height(10.dp))
            Text(
                text = app.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = app.author,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "v${app.version}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
                IconButton(
                    onClick = onStartClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("midlet_quick_play_${app.id}")
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Launch ${app.title}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MidletListCard(
    app: AppItem,
    appsRootDir: File,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onStartClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("midlet_list_card_${app.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MidletIconBox(app = app, appsRootDir = appsRootDir, sizeDp = 48)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${app.author}  •  v${app.version}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onStartClick,
                modifier = Modifier.testTag("midlet_list_play_${app.id}")
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = "Start ${app.title}",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.testTag("midlet_list_more_${app.id}")
            ) {
                Icon(Icons.Default.MoreVert, contentDescription = "More actions for ${app.title}")
            }
        }
    }
}

@Composable
fun MidletIconBox(app: AppItem, appsRootDir: File, sizeDp: Int) {
    val iconFile = remember(app.imagePath, appsRootDir) { app.getIconFile(appsRootDir) }
    if (iconFile != null && iconFile.isFile) {
        AsyncImage(
            model = iconFile,
            contentDescription = "${app.title} icon",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp)
        )
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
        ) {
            Text(
                text = app.title.take(2).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun SortDialog(
    currentField: AppSortField,
    descending: Boolean,
    onSelect: (AppSortField) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_sort)) },
        text = {
            Column {
                AppSortField.entries.forEach { field ->
                    val selected = field == currentField
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onSelect(field)
                                onDismiss()
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("sort_option_${field.name.lowercase()}")
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when (field) {
                                AppSortField.NAME -> "Name"
                                AppSortField.AUTHOR -> "Vendor / Author"
                                AppSortField.VERSION -> "Version"
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Icon(
                                imageVector = if (descending) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                                contentDescription = if (descending) "Descending" else "Ascending",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppActionsBottomSheet(
    app: AppItem,
    onDismiss: () -> Unit,
    onStart: () -> Unit,
    onSettings: () -> Unit,
    onRename: () -> Unit,
    onReinstall: () -> Unit,
    onShortcut: () -> Unit,
    onDelete: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = app.title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            Text(
                text = "${app.author}  •  v${app.version}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
            )
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            SheetActionRow(Icons.Default.PlayArrow, stringResource(R.string.action_start), "ctx_start", onStart)
            SheetActionRow(Icons.Default.Tune, stringResource(R.string.action_settings), "ctx_settings", onSettings)
            SheetActionRow(Icons.Default.DriveFileRenameOutline, stringResource(R.string.action_rename), "ctx_rename", onRename)
            SheetActionRow(Icons.Default.Refresh, stringResource(R.string.action_reinstall), "ctx_reinstall", onReinstall)
            SheetActionRow(Icons.Default.Shortcut, stringResource(R.string.action_shortcut), "ctx_shortcut", onShortcut)
            SheetActionRow(Icons.Default.DeleteOutline, stringResource(R.string.action_delete), "ctx_delete", onDelete, isDestructive = true)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
    isDestructive: Boolean = false
) {
    val tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .combinedClickable(onClick = onClick)
            .padding(horizontal = 20.dp)
            .testTag(tag)
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
private fun InstallerDialogs(
    state: InstallerUiState,
    onDismiss: () -> Unit,
    onConfirmInstall: () -> Unit,
    onPickJar: () -> Unit,
    onLaunchInstalled: (AppItem) -> Unit
) {
    when (state) {
        InstallerUiState.Idle -> Unit
        is InstallerUiState.Preparing -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Inspecting Package") },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(16.dp))
                        Text(state.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                },
                confirmButton = {}
            )
        }
        is InstallerUiState.ConfirmInstall -> {
            val prep = state.preparation
            val desc = prep.descriptor
            val statusMessage = when (prep.status) {
                InstallVersionStatus.NEW -> "Ready to install new MIDlet package."
                InstallVersionStatus.NEWER -> "Update installed v${prep.existingApp?.version} to v${desc.version}?"
                InstallVersionStatus.EQUAL -> "Reinstall version v${desc.version}?"
                InstallVersionStatus.OLDER -> "Downgrade installed v${prep.existingApp?.version} to older v${desc.version}?"
                InstallVersionStatus.UNMATCHED -> "Selected JAR does not match the JAD MIDlet-Name and MIDlet-Vendor."
                InstallVersionStatus.NEED_JAR -> "This local JAD references '${desc.jarUrl}'. Please select the matching .jar file."
            }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(desc.name) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Vendor: ${desc.vendor}", style = MaterialTheme.typography.bodyMedium)
                        Text("Version: ${desc.version}", style = MaterialTheme.typography.bodyMedium)
                        desc.jarSizePretty?.let {
                            Text("Package Size: $it", style = MaterialTheme.typography.bodySmall)
                        }
                        desc.description?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (prep.status == InstallVersionStatus.UNMATCHED) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                },
                confirmButton = {
                    if (prep.status == InstallVersionStatus.NEED_JAR || prep.status == InstallVersionStatus.UNMATCHED) {
                        Button(
                            onClick = onPickJar,
                            modifier = Modifier.testTag("installer_pick_jar_button")
                        ) {
                            Text("Select JAR")
                        }
                    } else {
                        Button(
                            onClick = onConfirmInstall,
                            modifier = Modifier.testTag("installer_confirm_button")
                        ) {
                            Text("Install")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                }
            )
        }
        is InstallerUiState.Installing -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Installing MIDlet") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(state.title)
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                },
                confirmButton = {}
            )
        }
        is InstallerUiState.Installed -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(if (state.wasUpdated) "Updated" else "Installed") },
                text = { Text("${state.app.title} v${state.app.version} is ready to configure or run.") },
                confirmButton = {
                    Button(
                        onClick = { onLaunchInstalled(state.app) },
                        modifier = Modifier.testTag("installer_configure_button")
                    ) {
                        Text("Configure")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
                }
            )
        }
        is InstallerUiState.BatchRunning -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Batch Installing (${state.current}/${state.total})") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(state.currentName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        LinearProgressIndicator(
                            progress = { state.current.toFloat() / state.total.coerceAtLeast(1) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {}
            )
        }
        is InstallerUiState.BatchFinished -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Batch Install Complete") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Installed ${state.succeeded} of ${state.total} packages.")
                        if (state.failures.isNotEmpty()) {
                            Text(
                                state.failures.joinToString("\n"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
                }
            )
        }
        is InstallerUiState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Installation Error") },
                text = { Text(state.message) },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
                }
            )
        }
    }
}
