package ru.playsoftware.j2meloader.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.WebAsset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.playsoftware.j2meloader.R
import ru.playsoftware.j2meloader.data.storage.AppThemeMode
import ru.playsoftware.j2meloader.data.storage.WorkDirManager
import ru.playsoftware.j2meloader.ui.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenBackup: () -> Unit
) {
    val settings by viewModel.globalSettings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val workDir = remember { WorkDirManager.getWorkDir(context).absolutePath }
    var themeDialogOpen by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                item {
                    SettingsSectionCard("Appearance") {
                        SettingsActionItem(
                            icon = Icons.Default.DarkMode,
                            title = "App Theme",
                            subtitle = when (settings.themeMode) {
                                AppThemeMode.SYSTEM -> "Follow System"
                                AppThemeMode.LIGHT -> "Light"
                                AppThemeMode.DARK -> "Dark"
                            },
                            testTag = "setting_theme",
                            onClick = { themeDialogOpen = true }
                        )
                        SettingsSwitchItem(
                            icon = Icons.Default.Contrast,
                            title = "AMOLED Black Background",
                            subtitle = "Use pure black surfaces in dark mode",
                            checked = settings.blackBackground,
                            testTag = "setting_black_bg",
                            onCheckedChange = viewModel::setBlackBackground
                        )
                    }
                }

                item {
                    SettingsSectionCard("Storage & Profiles") {
                        SettingsActionItem(
                            icon = Icons.Default.Layers,
                            title = "Default Profile",
                            subtitle = settings.defaultProfile ?: "None (Built-in defaults)",
                            testTag = "setting_default_profile",
                            onClick = onOpenProfiles
                        )
                        SettingsActionItem(
                            icon = Icons.Default.Folder,
                            title = "Working Directory",
                            subtitle = workDir,
                            testTag = "setting_work_dir",
                            onClick = {}
                        )
                    }
                }

                item {
                    SettingsSectionCard("Emulator Window & Feedback") {
                        SettingsSwitchItem(
                            icon = Icons.Default.PhoneAndroid,
                            title = "Keep Screen On",
                            subtitle = "Prevent device sleep while a MIDlet is running",
                            checked = settings.keepScreenOn,
                            testTag = "setting_keep_screen",
                            onCheckedChange = viewModel::setKeepScreenOn
                        )
                        SettingsSwitchItem(
                            icon = Icons.Default.WebAsset,
                            title = "Show Action Bar in Runner",
                            subtitle = "Display quick controls bar when running MIDlets",
                            checked = settings.showActionBar,
                            testTag = "setting_action_bar",
                            onCheckedChange = viewModel::setShowActionBar
                        )
                        SettingsSwitchItem(
                            icon = Icons.Default.NotificationsOff,
                            title = "Show Status Bar",
                            subtitle = "Keep Android system status bar visible",
                            checked = settings.showStatusBar,
                            testTag = "setting_status_bar",
                            onCheckedChange = viewModel::setShowStatusBar
                        )
                        SettingsSwitchItem(
                            icon = Icons.Default.Screenshot,
                            title = "Extend Into Cutout Area",
                            subtitle = "Allow runner canvas to extend around display notches",
                            checked = settings.addCutoutArea,
                            testTag = "setting_cutout",
                            onCheckedChange = viewModel::setAddCutoutArea
                        )
                        SettingsSwitchItem(
                            icon = Icons.Default.Vibration,
                            title = "Haptic Vibration",
                            subtitle = "Allow MIDlet vibration and haptic key feedback",
                            checked = settings.vibrationEnabled,
                            testTag = "setting_vibration",
                            onCheckedChange = viewModel::setVibrationEnabled
                        )
                        SettingsSwitchItem(
                            icon = Icons.Default.PhotoCamera,
                            title = "Raw Screenshot Mode",
                            subtitle = "Save screenshots at exact MIDlet virtual resolution",
                            checked = settings.rawScreenshotMode,
                            testTag = "setting_raw_screenshot",
                            onCheckedChange = viewModel::setRawScreenshotMode
                        )
                    }
                }

                item {
                    SettingsSectionCard("Data Portability") {
                        SettingsActionItem(
                            icon = Icons.Default.Backup,
                            title = stringResource(R.string.backup_title),
                            subtitle = "Export or restore MIDlets, RMS data, and profiles as ZIP",
                            testTag = "setting_backup_restore",
                            onClick = onOpenBackup
                        )
                    }
                }
            }
        }
    }

    if (themeDialogOpen) {
        AlertDialog(
            onDismissRequest = { themeDialogOpen = false },
            title = { Text("App Theme") },
            text = {
                Column {
                    AppThemeMode.entries.forEach { mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable {
                                    viewModel.setThemeMode(mode)
                                    themeDialogOpen = false
                                }
                                .testTag("theme_option_${mode.name.lowercase()}")
                        ) {
                            RadioButton(selected = settings.themeMode == mode, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                when (mode) {
                                    AppThemeMode.SYSTEM -> "Follow System"
                                    AppThemeMode.LIGHT -> "Light"
                                    AppThemeMode.DARK -> "Dark"
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { themeDialogOpen = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsActionItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
