package ru.playsoftware.j2meloader.ui.screens

import android.view.KeyEvent
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.playsoftware.j2meloader.R
import ru.playsoftware.j2meloader.data.model.MidpKeys
import ru.playsoftware.j2meloader.ui.ConfigViewModel
import ru.playsoftware.j2meloader.ui.theme.JetBrainsMonoFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyMapperScreen(
    appPath: String,
    profileName: String,
    viewModel: ConfigViewModel,
    onBack: () -> Unit
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var capturingTarget by remember { mutableStateOf<MidpKeys.KeyCodeSpec?>(null) }

    LaunchedEffect(appPath, profileName) {
        if (profile == null) {
            viewModel.loadTarget(appPath, profileName)
        }
    }

    val currentMap = remember(profile?.keyMappings) {
        profile?.keyMappings?.toMap() ?: MidpKeys.defaultAndroidKeyMap()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.key_mapper_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("key_mapper_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.updateProfile { it.copy(keyMappings = null) }
                            scope.launch { snackbarHostState.showSnackbar("Reset hardware key mappings") }
                        },
                        modifier = Modifier.testTag("key_mapper_reset")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = stringResource(R.string.action_reset))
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                Text(
                    text = "Tap any MIDP button below to bind a physical keyboard key, D-pad, or controller trigger.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(MidpKeys.mapperButtons, key = { it.defaultCode }) { spec ->
                        val boundAndroidKeys = currentMap.entries
                            .filter { it.value == spec.defaultCode }
                            .map { MidpKeys.androidKeyName(it.key) }
                        Card(
                            onClick = { capturingTarget = spec },
                            shape = MaterialTheme.shapes.small,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            modifier = Modifier
                                .height(84.dp)
                                .testTag("mapper_btn_${spec.defaultCode}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(spec.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = boundAndroidKeys.firstOrNull() ?: "Unbound",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = if (boundAndroidKeys.isNotEmpty()) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    capturingTarget?.let { target ->
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(target) {
            focusRequester.requestFocus()
        }
        AlertDialog(
            onDismissRequest = { capturingTarget = null },
            title = { Text("Bind Key: ${target.label}") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .focusRequester(focusRequester)
                        .focusable()
                        .onPreviewKeyEvent { keyEvent ->
                            val native = keyEvent.nativeKeyEvent
                            if (keyEvent.type == KeyEventType.KeyDown &&
                                native.keyCode != KeyEvent.KEYCODE_VOLUME_UP &&
                                native.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN &&
                                native.keyCode != KeyEvent.KEYCODE_POWER
                            ) {
                                val nextMap = currentMap.toMutableMap()
                                nextMap[native.keyCode] = target.defaultCode
                                val hasMenuKey = nextMap.values.contains(MidpKeys.KEY_OPTIONS_MENU)
                                viewModel.updateProfile { it.copy(keyMappings = nextMap) }
                                capturingTarget = null
                                if (!hasMenuKey) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Warning: No hardware key is mapped to Menu")
                                    }
                                }
                                true
                            } else {
                                false
                            }
                        }
                ) {
                    Text("Press any hardware keyboard key or controller button now, or pick a gamepad trigger below.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val nextMap = currentMap.toMutableMap()
                                nextMap[MidpKeys.AXIS_LEFT_TRIGGER] = target.defaultCode
                                viewModel.updateProfile { it.copy(keyMappings = nextMap) }
                                capturingTarget = null
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("L Trigger") }
                        OutlinedButton(
                            onClick = {
                                val nextMap = currentMap.toMutableMap()
                                nextMap[MidpKeys.AXIS_RIGHT_TRIGGER] = target.defaultCode
                                viewModel.updateProfile { it.copy(keyMappings = nextMap) }
                                capturingTarget = null
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("R Trigger") }
                    }
                    OutlinedButton(
                        onClick = {
                            val nextMap = currentMap.toMutableMap()
                            nextMap.entries.removeAll { it.value == target.defaultCode }
                            viewModel.updateProfile { it.copy(keyMappings = nextMap) }
                            capturingTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Clear Binding") }
                }
            },
            confirmButton = {
                TextButton(onClick = { capturingTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
