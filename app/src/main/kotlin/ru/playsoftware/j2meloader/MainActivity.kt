package ru.playsoftware.j2meloader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ru.playsoftware.j2meloader.ui.ConfigViewModel
import ru.playsoftware.j2meloader.ui.MainViewModel
import ru.playsoftware.j2meloader.ui.navigation.AppRoutes
import ru.playsoftware.j2meloader.ui.screens.BackupScreen
import ru.playsoftware.j2meloader.ui.screens.ConfigFilesScreen
import ru.playsoftware.j2meloader.ui.screens.ConfigScreen
import ru.playsoftware.j2meloader.ui.screens.KeyCodesScreen
import ru.playsoftware.j2meloader.ui.screens.KeyMapperScreen
import ru.playsoftware.j2meloader.ui.screens.KeyboardLayoutScreen
import ru.playsoftware.j2meloader.ui.screens.LibraryScreen
import ru.playsoftware.j2meloader.ui.screens.MidletRunnerScreen
import ru.playsoftware.j2meloader.ui.screens.ProfilesScreen
import ru.playsoftware.j2meloader.ui.screens.SettingsScreen
import ru.playsoftware.j2meloader.ui.theme.J2meLoaderTheme
import ru.playsoftware.j2meloader.util.AppHelpers

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val mainVm: MainViewModel = viewModel()
            val configVm: ConfigViewModel = viewModel()
            val globalSettings by mainVm.globalSettings.collectAsStateWithLifecycle()
            val navController = rememberNavController()

            LaunchedEffect(intent) {
                handleIncomingIntent(intent, mainVm) { appId ->
                    navController.navigate(AppRoutes.runner(appId))
                }
            }

            J2meLoaderTheme(
                themeMode = globalSettings.themeMode,
                blackBackground = globalSettings.blackBackground
            ) {
                NavHost(
                    navController = navController,
                    startDestination = AppRoutes.LIBRARY
                ) {
                    composable(AppRoutes.LIBRARY) {
                        LibraryScreen(
                            viewModel = mainVm,
                            onOpenConfig = { app ->
                                navController.navigate(AppRoutes.configForApp(app.id, app.path, app.title))
                            },
                            onLaunchApp = { app ->
                                navController.navigate(AppRoutes.runner(app.id))
                            },
                            onOpenProfiles = {
                                navController.navigate(AppRoutes.PROFILES)
                            },
                            onOpenSettings = {
                                navController.navigate(AppRoutes.SETTINGS)
                            }
                        )
                    }

                    composable(AppRoutes.PROFILES) {
                        ProfilesScreen(
                            viewModel = mainVm,
                            onBack = { navController.popBackStack() },
                            onEditProfile = { name ->
                                navController.navigate(AppRoutes.configForProfile(name))
                            }
                        )
                    }

                    composable(AppRoutes.SETTINGS) {
                        SettingsScreen(
                            viewModel = mainVm,
                            onBack = { navController.popBackStack() },
                            onOpenProfiles = { navController.navigate(AppRoutes.PROFILES) },
                            onOpenBackup = { navController.navigate(AppRoutes.BACKUP) }
                        )
                    }

                    composable(AppRoutes.BACKUP) {
                        BackupScreen(
                            viewModel = mainVm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = AppRoutes.CONFIG_PATTERN,
                        arguments = listOf(
                            navArgument("appPath") { type = NavType.StringType; defaultValue = "" },
                            navArgument("profileName") { type = NavType.StringType; defaultValue = "" },
                            navArgument("appTitle") { type = NavType.StringType; defaultValue = "" },
                            navArgument("appId") { type = NavType.IntType; defaultValue = -1 }
                        )
                    ) { entry ->
                        val appPath = entry.arguments?.getString("appPath").orEmpty()
                        val profileName = entry.arguments?.getString("profileName").orEmpty()
                        val appTitle = entry.arguments?.getString("appTitle").orEmpty()
                        val appId = entry.arguments?.getInt("appId") ?: -1
                        ConfigScreen(
                            appId = appId,
                            appPath = appPath,
                            profileName = profileName,
                            title = appTitle,
                            viewModel = configVm,
                            onBack = { navController.popBackStack() },
                            onStartApp = { id -> navController.navigate(AppRoutes.runner(id)) },
                            onOpenKeyMapper = { navController.navigate(AppRoutes.keyMapper(appPath, profileName)) },
                            onOpenKeyCodes = { navController.navigate(AppRoutes.keyCodes(appPath, profileName)) },
                            onOpenKeyboardLayout = { navController.navigate(AppRoutes.keyboardLayout(appPath, profileName)) },
                            onOpenConfigFiles = { kind -> navController.navigate(AppRoutes.configFiles(kind)) }
                        )
                    }

                    composable(
                        route = AppRoutes.KEY_CODES_PATTERN,
                        arguments = listOf(
                            navArgument("appPath") { type = NavType.StringType; defaultValue = "" },
                            navArgument("profileName") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { entry ->
                        KeyCodesScreen(
                            appPath = entry.arguments?.getString("appPath").orEmpty(),
                            profileName = entry.arguments?.getString("profileName").orEmpty(),
                            viewModel = configVm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = AppRoutes.KEY_MAPPER_PATTERN,
                        arguments = listOf(
                            navArgument("appPath") { type = NavType.StringType; defaultValue = "" },
                            navArgument("profileName") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { entry ->
                        KeyMapperScreen(
                            appPath = entry.arguments?.getString("appPath").orEmpty(),
                            profileName = entry.arguments?.getString("profileName").orEmpty(),
                            viewModel = configVm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = AppRoutes.KEYBOARD_LAYOUT_PATTERN,
                        arguments = listOf(
                            navArgument("appPath") { type = NavType.StringType; defaultValue = "" },
                            navArgument("profileName") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { entry ->
                        KeyboardLayoutScreen(
                            appPath = entry.arguments?.getString("appPath").orEmpty(),
                            profileName = entry.arguments?.getString("profileName").orEmpty(),
                            viewModel = configVm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = AppRoutes.CONFIG_FILES_PATTERN,
                        arguments = listOf(navArgument("kind") { type = NavType.StringType })
                    ) { entry ->
                        ConfigFilesScreen(
                            kind = entry.arguments?.getString("kind") ?: "shaders",
                            viewModel = configVm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = AppRoutes.RUNNER_PATTERN,
                        arguments = listOf(navArgument("appId") { type = NavType.IntType })
                    ) { entry ->
                        val appId = entry.arguments?.getInt("appId") ?: -1
                        MidletRunnerScreen(
                            appId = appId,
                            viewModel = mainVm,
                            onBackToLibrary = { navController.popBackStack() },
                            onOpenSettings = { app ->
                                navController.navigate(AppRoutes.configForApp(app.id, app.path, app.title))
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    private fun handleIncomingIntent(
        intent: Intent?,
        mainVm: MainViewModel,
        onLaunchAppId: (Int) -> Unit
    ) {
        if (intent == null) return
        val launchId = intent.getIntExtra(AppHelpers.EXTRA_LAUNCH_APP_ID, -1)
        if (launchId >= 0) {
            intent.removeExtra(AppHelpers.EXTRA_LAUNCH_APP_ID)
            onLaunchAppId(launchId)
            return
        }
        if (intent.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            intent.data = null
            mainVm.prepareSingleInstall(uri)
        }
    }
}
