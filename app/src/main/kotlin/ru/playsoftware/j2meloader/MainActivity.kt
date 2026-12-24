package ru.playsoftware.j2meloader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import ru.playsoftware.j2meloader.data.db.AppItemEntity
import ru.playsoftware.j2meloader.data.model.MidletDescriptor
import ru.playsoftware.j2meloader.data.storage.InstallResult
import ru.playsoftware.j2meloader.data.storage.UiLanguage
import ru.playsoftware.j2meloader.ui.navigation.Routes
import ru.playsoftware.j2meloader.ui.s40.HardwareKey
import ru.playsoftware.j2meloader.ui.s40.LocalS40KeyHost
import ru.playsoftware.j2meloader.ui.s40.MokiaHandheldScaffold
import ru.playsoftware.j2meloader.ui.s40.RegisterS40Handler
import ru.playsoftware.j2meloader.ui.s40.S40ConfirmOverlay
import ru.playsoftware.j2meloader.ui.s40.S40Copy
import ru.playsoftware.j2meloader.ui.s40.S40KeyHost
import ru.playsoftware.j2meloader.ui.s40.S40Strings
import ru.playsoftware.j2meloader.ui.s40.ScreenChrome
import ru.playsoftware.j2meloader.ui.s40.SetS40Chrome
import ru.playsoftware.j2meloader.ui.s40.SoftkeyLabels
import ru.playsoftware.j2meloader.ui.screens.AppsListScreen
import ru.playsoftware.j2meloader.ui.screens.BackupScreen
import ru.playsoftware.j2meloader.ui.screens.ConfigScreen
import ru.playsoftware.j2meloader.ui.screens.ProfilesScreen
import ru.playsoftware.j2meloader.ui.screens.RunnerScreen
import ru.playsoftware.j2meloader.config.Config
import androidx.compose.ui.platform.LocalContext
import ru.playsoftware.j2meloader.ui.screens.SettingsScreen
import ru.playsoftware.j2meloader.ui.theme.BodyFont
import ru.playsoftware.j2meloader.ui.theme.J2MELoaderTheme
import ru.playsoftware.j2meloader.ui.theme.MonoFont
import ru.playsoftware.j2meloader.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val prefs by viewModel.preferences.collectAsState()
            J2MELoaderTheme(
                themeMode = prefs.themeMode,
                blackBackground = prefs.blackBackground
            ) {
                J2meLoaderRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri ->
                viewModel.installUris(listOf(uri))
            }
        }
    }
}

@Composable
private fun J2meLoaderRoot(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val prefs by viewModel.preferences.collectAsState()
    val libraryState by viewModel.libraryState.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val backupState by viewModel.backupState.collectAsState()
    val installSummary by viewModel.installSummary.collectAsState()

    val copy = remember(prefs.uiLanguage) { S40Strings.forLanguage(prefs.uiLanguage) }
    val vi = prefs.uiLanguage == UiLanguage.VI
    val keyHost = remember { S40KeyHost() }

    var showAbout by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Start the real emulator core (MicroActivity) for the selected MIDlet
    val launchContext = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.launchRequests.collect { request ->
            Config.startApp(launchContext, request.name, request.appPath, false)
        }
    }

    val installLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.installUris(uris)
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackup(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
        }
    }

    CompositionLocalProvider(LocalS40KeyHost provides keyHost) {
        MokiaHandheldScaffold(
            shellColor = prefs.shellColor,
            crtMode = prefs.crtMode,
            hapticEnabled = prefs.vibration,
            keyHost = keyHost
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.LIBRARY,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(Routes.LIBRARY) {
                    AppsListScreen(
                        state = libraryState,
                        prefs = prefs,
                        profileCount = profiles.size,
                        storage = viewModel.storage,
                        viewModel = viewModel,
                        onPickInstallFiles = {
                            installLauncher.launch(
                                arrayOf(
                                    "application/java-archive",
                                    "application/x-java-archive",
                                    "application/java",
                                    "text/vnd.sun.j2me.app-descriptor",
                                    "application/octet-stream",
                                    "*/*"
                                )
                            )
                        },
                        onRunApp = { app -> viewModel.launchApp(app) },
                        onConfigureApp = { app -> navController.navigate(Routes.configApp(app.id)) },
                        onOpenProfiles = { navController.navigate(Routes.PROFILES) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onOpenAbout = { showAbout = true },
                        onOpenHelp = { showHelp = true }
                    )
                }

                composable(
                    route = Routes.CONFIG_APP,
                    arguments = listOf(navArgument("appId") { type = NavType.IntType })
                ) { entry ->
                    val appId = entry.arguments?.getInt("appId") ?: return@composable
                    val app by produceState<AppItemEntity?>(initialValue = null, appId) {
                        value = viewModel.getAppById(appId)
                    }
                    val loaded = app
                    if (loaded == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFF7DD3FC))
                        }
                    } else {
                        val model = remember(loaded.path) { viewModel.loadAppConfig(loaded.path) }
                        ConfigScreen(
                            title = loaded.title,
                            initialModel = model,
                            isProfileMode = false,
                            availableProfiles = profiles,
                            uiLanguage = prefs.uiLanguage,
                            showStatusBar = prefs.showStatusBar,
                            onLoadProfile = { viewModel.loadProfileConfig(it) },
                            onSaveProfileAs = { name, m -> viewModel.saveProfileConfig(name, m) },
                            onSave = { m -> viewModel.saveAppConfig(loaded.path, m) },
                            onSaveAndStart = { m ->
                                viewModel.launchApp(loaded, m)
                                navController.popBackStack()
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                composable(
                    route = Routes.CONFIG_PROFILE,
                    arguments = listOf(navArgument("profileName") { type = NavType.StringType })
                ) { entry ->
                    val name = Uri.decode(entry.arguments?.getString("profileName").orEmpty())
                    val model = remember(name) { viewModel.loadProfileConfig(name) }
                    ConfigScreen(
                        title = "${copy.profilesTitle}: $name",
                        initialModel = model,
                        isProfileMode = true,
                        availableProfiles = profiles,
                        uiLanguage = prefs.uiLanguage,
                        showStatusBar = prefs.showStatusBar,
                        onLoadProfile = { viewModel.loadProfileConfig(it) },
                        onSaveProfileAs = { _, _ -> },
                        onSave = { m -> viewModel.saveProfileConfig(name, m) },
                        onSaveAndStart = null,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = Routes.RUNNER,
                    arguments = listOf(navArgument("appId") { type = NavType.IntType })
                ) { entry ->
                    val appId = entry.arguments?.getInt("appId") ?: return@composable
                    val app by produceState<AppItemEntity?>(initialValue = null, appId) {
                        value = viewModel.getAppById(appId)
                    }
                    val loaded = app
                    if (loaded == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFF7DD3FC))
                        }
                    } else {
                        val profile = remember(loaded.path) { viewModel.loadAppConfig(loaded.path) }
                        val descriptor = remember(loaded.path) { viewModel.loadDescriptor(loaded.path) }
                        val report = remember(loaded.path) { viewModel.loadInspectionReport(loaded.path) }
                        RunnerScreen(
                            app = loaded,
                            profile = profile,
                            descriptor = descriptor,
                            report = report,
                            prefs = prefs,
                            storage = viewModel.storage,
                            onOpenSettings = { navController.navigate(Routes.configApp(loaded.id)) },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                composable(Routes.PROFILES) {
                    ProfilesScreen(
                        profiles = profiles,
                        defaultProfile = prefs.defaultProfile,
                        uiLanguage = prefs.uiLanguage,
                        showStatusBar = prefs.showStatusBar,
                        onCreateProfile = { name -> navController.navigate(Routes.configProfile(name)) },
                        onEditProfile = { name -> navController.navigate(Routes.configProfile(name)) },
                        onRenameProfile = { oldName, newName -> viewModel.renameProfile(oldName, newName) },
                        onDeleteProfile = { name -> viewModel.deleteProfile(name) },
                        onSetDefault = { name -> viewModel.setDefaultProfile(name) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        prefs = prefs,
                        storage = viewModel.storage,
                        viewModel = viewModel,
                        onOpenProfiles = { navController.navigate(Routes.PROFILES) },
                        onOpenBackup = {
                            viewModel.clearBackupStatus()
                            navController.navigate(Routes.BACKUP)
                        },
                        onOpenAbout = { showAbout = true },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.BACKUP) {
                    BackupScreen(
                        state = backupState,
                        uiLanguage = prefs.uiLanguage,
                        showStatusBar = prefs.showStatusBar,
                        onExportClick = {
                            val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                            exportBackupLauncher.launch("Mokia-Nostalgia-backup-$stamp.zip")
                        },
                        onImportClick = {
                            importBackupLauncher.launch(
                                arrayOf(
                                    "application/zip",
                                    "application/x-zip-compressed",
                                    "application/octet-stream"
                                )
                            )
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
            }

            installSummary?.let { results ->
                S40InstallSummaryOverlay(
                    results = results,
                    copy = copy,
                    vi = vi,
                    onDismiss = { viewModel.dismissInstallSummary() },
                    onConfigureApp = { appId ->
                        viewModel.dismissInstallSummary()
                        navController.navigate(Routes.configApp(appId))
                    }
                )
            }

            pendingImportUri?.let { uri ->
                S40ConfirmOverlay(
                    title = if (vi) "Khôi phục bản sao lưu?" else "Restore backup?",
                    message = if (vi) {
                        "Thao tác này sẽ thay thế toàn bộ game, thư mục, cấu hình và hồ sơ hiện có bằng nội dung trong file ZIP đã chọn."
                    } else {
                        "This will replace your current installed MIDlets, folders, configs, and profiles with the contents of the selected ZIP archive."
                    },
                    confirmLabel = if (vi) "Khôi phục" else "Restore",
                    copy = copy,
                    onDismiss = { pendingImportUri = null },
                    onConfirm = {
                        pendingImportUri = null
                        viewModel.importBackup(uri)
                    }
                )
            }

            if (showAbout) {
                S40InfoOverlay(
                    title = copy.about,
                    body = if (vi) {
                        "Mokia Nostalgia v2.0.0 — Mokia S40 Edition\n\n" +
                            "Thiết kế mô phỏng trọn vẹn chiếc điện thoại Mokia S40 cổ điển với vỏ đen bóng / xanh cyan, " +
                            "bàn phím T9 & D-Pad phản hồi rung haptic, tùy chọn màn hình CRT cổ điển, " +
                            "cài đặt .JAR/.JAD qua SAF, hồ sơ cấu hình riêng cho từng game điều khiển hoàn toàn bằng phím cứng, " +
                            "và sao lưu / khôi phục dữ liệu ZIP.\n\nGiấy phép Apache 2.0"
                    } else {
                        "Mokia Nostalgia v2.0.0 — Mokia S40 Edition\n\n" +
                            "Classic Mokia Series 40 handheld interface with glossy black / cyan shell, " +
                            "tactile haptic T9 & D-Pad keypad, optional CRT scanline simulation, " +
                            "SAF .JAR/.JAD importing, keypad-navigable per-game settings and profiles, " +
                            "and ZIP backup/restore.\n\nApache License 2.0"
                    },
                    copy = copy,
                    onDismiss = { showAbout = false }
                )
            }

            if (showHelp) {
                S40InfoOverlay(
                    title = copy.help,
                    body = if (vi) {
                        "• Dùng phím điều hướng D-Pad (▲ ▼ ◀ ▶) + phím giữa OK để di chuyển và mở ứng dụng.\n" +
                            "• Phím số 1–9 mở nhanh từng mục theo thứ tự trên lưới S40 hoặc trong menu.\n" +
                            "• Phím mềm trái (Tùy chọn) để mở menu cài .JAR, tạo thư mục, tìm kiếm, sắp xếp hoặc vào Cài đặt game.\n" +
                            "• Trong Cài đặt game: ▲▼ chọn mục, ◀▶ chỉnh thông số, 1–5 nhảy nhanh tới từng nhóm, nút Gọi để Lưu & Chạy.\n" +
                            "• Bật mô phỏng CRT, đổi vỏ xanh Cyan hoặc chuyển ngôn ngữ Việt/Anh trong Cài đặt máy."
                    } else {
                        "• Use the D-Pad (▲ ▼ ◀ ▶) and center OK key to navigate and launch apps.\n" +
                            "• Numeric keys 1–9 trigger quick shortcuts on the S40 grid and menus.\n" +
                            "• Left softkey (Options) opens actions: Install .JAR, New folder, Search, Sort, and App settings.\n" +
                            "• Inside App settings: ▲▼ moves focus, ◀▶ tunes values, 1–5 jumps sections, Call saves & starts.\n" +
                            "• Toggle CRT Simulation, Cyan shell, or VI/EN language in Phone Settings."
                    },
                    copy = copy,
                    onDismiss = { showHelp = false }
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun S40InfoOverlay(
    title: String,
    body: String,
    copy: S40Copy,
    onDismiss: () -> Unit
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    BackHandler(onBack = onDismiss)

    SetS40Chrome(
        ScreenChrome(
            title = title,
            softkeys = SoftkeyLabels(left = "", center = copy.softOk, right = copy.softBack)
        )
    )

    RegisterS40Handler("s40_info_overlay") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.UP -> scope.launch { scroll.animateScrollTo((scroll.value - 120).coerceAtLeast(0)) }
            HardwareKey.DOWN -> scope.launch { scroll.animateScrollTo((scroll.value + 120).coerceAtMost(scroll.maxValue)) }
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
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 270.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E203D))
                .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                .clickable(enabled = false) {}
                .verticalScroll(scroll)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, fontFamily = BodyFont, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFFBBF24))
            Text(body, fontFamily = BodyFont, fontSize = 11.sp, lineHeight = 15.sp, color = Color(0xFFE2E8F0))
        }
    }
}

@Composable
private fun S40InstallSummaryOverlay(
    results: List<InstallResult>,
    copy: S40Copy,
    vi: Boolean,
    onDismiss: () -> Unit,
    onConfigureApp: (Int) -> Unit
) {
    val singleSuccess = results.singleOrNull() as? InstallResult.Success
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    BackHandler(onBack = onDismiss)

    SetS40Chrome(
        ScreenChrome(
            title = if (vi) "Kết quả cài đặt" else "Install Result",
            softkeys = SoftkeyLabels(
                left = if (singleSuccess != null) copy.gameSettings else copy.softOk,
                center = copy.softOk,
                right = copy.softBack
            )
        )
    )

    RegisterS40Handler("s40_install_summary") { key, pressed ->
        if (!pressed) return@RegisterS40Handler true
        when (key) {
            HardwareKey.UP -> scope.launch { scroll.animateScrollTo((scroll.value - 100).coerceAtLeast(0)) }
            HardwareKey.DOWN -> scope.launch { scroll.animateScrollTo((scroll.value + 100).coerceAtMost(scroll.maxValue)) }
            HardwareKey.LSK -> if (singleSuccess != null) onConfigureApp(singleSuccess.app.id) else onDismiss()
            HardwareKey.OK, HardwareKey.RSK, HardwareKey.END -> onDismiss()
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
                .heightIn(max = 270.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0E203D))
                .border(1.5.dp, Color(0xFF60A5FA), RoundedCornerShape(10.dp))
                .verticalScroll(scroll)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            results.forEach { result ->
                when (result) {
                    is InstallResult.Success -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0x661E3A8A))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CheckCircle, "Success", tint = Color(0xFF34D399))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    result.descriptor.name,
                                    fontFamily = BodyFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${result.descriptor.vendor} · v${result.descriptor.version}",
                                    fontFamily = BodyFont,
                                    fontSize = 10.sp,
                                    color = Color(0xFFCBD5E1)
                                )
                                Text(
                                    "${result.report.classFileCount} cls · ${result.report.imageCount} img · ${MidletDescriptor.formatBytes(result.report.fileSizeBytes)}",
                                    fontFamily = MonoFont,
                                    fontSize = 9.sp,
                                    color = Color(0xFF7DD3FC)
                                )
                            }
                        }
                    }
                    is InstallResult.Error -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0x66991B1B))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, "Error", tint = Color(0xFFF87171))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(result.fileName, fontFamily = BodyFont, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White)
                                Text(result.message, fontFamily = BodyFont, fontSize = 10.sp, color = Color(0xFFFECACA))
                            }
                        }
                    }
                }
            }
        }
    }
}
