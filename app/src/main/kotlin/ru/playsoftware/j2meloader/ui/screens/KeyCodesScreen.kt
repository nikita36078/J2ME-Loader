package ru.playsoftware.j2meloader.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.playsoftware.j2meloader.R
import ru.playsoftware.j2meloader.data.model.MidpKeys
import ru.playsoftware.j2meloader.ui.ConfigViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyCodesScreen(
    appPath: String,
    profileName: String,
    viewModel: ConfigViewModel,
    onBack: () -> Unit
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(appPath, profileName) {
        if (profile == null) {
            viewModel.loadTarget(appPath, profileName)
        }
    }

    val inputs = remember(profile?.keyCodeMap) {
        mutableStateMapOf<Int, String>().apply {
            val saved = profile?.keyCodeMap.orEmpty()
            MidpKeys.editableKeyCodes.forEach { spec ->
                put(spec.defaultCode, (saved[spec.defaultCode] ?: spec.defaultCode).toString())
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.key_codes_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("key_codes_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            MidpKeys.editableKeyCodes.forEach { spec ->
                                inputs[spec.defaultCode] = spec.defaultCode.toString()
                            }
                            viewModel.updateProfile { it.copy(keyCodeMap = null) }
                            scope.launch { snackbarHostState.showSnackbar("Reset key codes to defaults") }
                        },
                        modifier = Modifier.testTag("key_codes_reset")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = stringResource(R.string.action_reset))
                    }
                    IconButton(
                        onClick = {
                            val parsed = linkedMapOf<Int, Int>()
                            val seen = hashSetOf<Int>()
                            var errorMsg: String? = null
                            for (spec in MidpKeys.editableKeyCodes) {
                                val raw = inputs[spec.defaultCode].orEmpty().trim()
                                val num = raw.toIntOrNull()
                                if (num == null) {
                                    errorMsg = "Invalid integer for ${spec.label}"
                                    break
                                }
                                if (!seen.add(num)) {
                                    errorMsg = "Duplicate key code $num on ${spec.label}"
                                    break
                                }
                                parsed[spec.defaultCode] = num
                            }
                            if (errorMsg != null) {
                                scope.launch { snackbarHostState.showSnackbar(errorMsg) }
                            } else {
                                viewModel.updateProfile {
                                    it.copy(keyCodeMap = parsed, keyCodesLayout = MidpKeys.LAYOUT_CUSTOM)
                                }
                                onBack()
                            }
                        },
                        modifier = Modifier.testTag("key_codes_apply")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = stringResource(R.string.action_apply))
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
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
            ) {
                items(MidpKeys.editableKeyCodes, key = { it.defaultCode }) { spec ->
                    val valStr = inputs[spec.defaultCode] ?: spec.defaultCode.toString()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(spec.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Default: ${spec.defaultCode}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        OutlinedTextField(
                            value = valStr,
                            onValueChange = { next ->
                                if (next.isEmpty() || next == "-" || next.toIntOrNull() != null) {
                                    inputs[spec.defaultCode] = next.take(5)
                                }
                            },
                            singleLine = true,
                            isError = valStr.toIntOrNull() == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .width(120.dp)
                                .testTag("key_code_input_${spec.defaultCode}")
                        )
                    }
                }
            }
        }
    }
}
