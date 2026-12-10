package ru.playsoftware.j2meloader.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ru.playsoftware.j2meloader.R
import ru.playsoftware.j2meloader.data.model.ProfileSummary
import ru.playsoftware.j2meloader.data.model.ShaderInfo
import java.nio.charset.Charset
import kotlin.math.roundToInt

val BUILTIN_SCREEN_PRESETS = listOf(
    "128x128",
    "128x160",
    "132x176",
    "176x208",
    "176x220",
    "240x320",
    "240x400",
    "320x240",
    "360x640",
    "480x800"
)

@Composable
fun ScreenPresetsDialog(
    customPresets: Set<String>,
    onSelect: (Int, Int) -> Unit,
    onAddCustom: (String) -> Unit,
    onUpdateCustom: (String, String) -> Unit,
    onDeleteCustom: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var editingPreset by remember { mutableStateOf<String?>(null) }
    var addingNew by remember { mutableStateOf(false) }

    val sortedCustom = remember(customPresets) { customPresets.sorted() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Screen Resolution Presets") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(BUILTIN_SCREEN_PRESETS) { preset ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable {
                                    parsePreset(preset)?.let { (w, h) ->
                                        onSelect(w, h)
                                        onDismiss()
                                    }
                                }
                                .padding(horizontal = 8.dp)
                        ) {
                            Text(preset, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    if (sortedCustom.isNotEmpty()) {
                        item { HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp)) }
                        items(sortedCustom, key = { "custom_$it" }) { preset ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clickable {
                                        parsePreset(preset)?.let { (w, h) ->
                                            onSelect(w, h)
                                            onDismiss()
                                        }
                                    }
                                    .padding(start = 8.dp)
                            ) {
                                Text(
                                    "$preset (Custom)",
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { editingPreset = preset }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit preset")
                                }
                                IconButton(onClick = { onDeleteCustom(preset) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete preset")
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { addingNew = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add Custom Preset")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )

    if (addingNew || editingPreset != null) {
        val initial = editingPreset?.let(::parsePreset) ?: (240 to 320)
        var wText by remember { mutableStateOf(initial.first.toString()) }
        var hText by remember { mutableStateOf(initial.second.toString()) }
        AlertDialog(
            onDismissRequest = {
                addingNew = false
                editingPreset = null
            },
            title = { Text(if (editingPreset != null) "Edit Preset" else "Add Preset") },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = wText,
                        onValueChange = { wText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Width") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = hText,
                        onValueChange = { hText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Height") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            },
            confirmButton = {
                val w = wText.toIntOrNull()
                val h = hText.toIntOrNull()
                Button(
                    enabled = w != null && h != null && w in 16..4096 && h in 16..4096,
                    onClick = {
                        val formatted = "${w}x${h}"
                        val old = editingPreset
                        if (old != null) onUpdateCustom(old, formatted)
                        else onAddCustom(formatted)
                        addingNew = false
                        editingPreset = null
                    }
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    addingNew = false
                    editingPreset = null
                }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

private fun parsePreset(preset: String): Pair<Int, Int>? {
    val parts = preset.lowercase().split('x')
    if (parts.size != 2) return null
    val w = parts[0].trim().toIntOrNull() ?: return null
    val h = parts[1].trim().toIntOrNull() ?: return null
    return w to h
}

@Composable
fun SingleChoiceListDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                options.forEachIndexed { idx, label ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clickable {
                                onSelect(idx)
                                onDismiss()
                            }
                    ) {
                        RadioButton(selected = idx == selectedIndex, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun FontSizesDialog(
    small: Int,
    medium: Int,
    large: Int,
    onApply: (Int, Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var s by remember { mutableStateOf(small.toString()) }
    var m by remember { mutableStateOf(medium.toString()) }
    var l by remember { mutableStateOf(large.toString()) }
    val presets = listOf(
        "Small (14/18/22)" to Triple(14, 18, 22),
        "Default (18/22/26)" to Triple(18, 22, 26),
        "Large (22/26/32)" to Triple(22, 26, 32)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Font Sizes (px)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = s,
                        onValueChange = { s = it.filter(Char::isDigit).take(3) },
                        label = { Text("Small") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = m,
                        onValueChange = { m = it.filter(Char::isDigit).take(3) },
                        label = { Text("Med") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = l,
                        onValueChange = { l = it.filter(Char::isDigit).take(3) },
                        label = { Text("Large") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                presets.forEach { (label, triple) ->
                    OutlinedButton(
                        onClick = {
                            s = triple.first.toString()
                            m = triple.second.toString()
                            l = triple.third.toString()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(label) }
                }
            }
        },
        confirmButton = {
            val sv = s.toIntOrNull()
            val mv = m.toIntOrNull()
            val lv = l.toIntOrNull()
            Button(
                enabled = sv != null && mv != null && lv != null && sv > 4 && mv > 4 && lv > 4,
                onClick = {
                    onApply(sv!!, mv!!, lv!!)
                    onDismiss()
                }
            ) { Text(stringResource(R.string.action_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun ShaderTuneDialog(
    shader: ShaderInfo,
    onApply: (FloatArray) -> Unit,
    onDismiss: () -> Unit
) {
    val activeValues = remember(shader) {
        val base = shader.values ?: shader.ensureDefaultValues() ?: FloatArray(4)
        mutableStateListOf(base[0], base[1], base[2], base[3])
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tune Shader: ${shader.name.orEmpty()}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                var anySetting = false
                for (i in 0 until 4) {
                    val setting = shader.settings[i] ?: continue
                    anySetting = true
                    val v = activeValues[i]
                    Text(
                        "${setting.name.ifBlank { "Param ${i + 1}" }}: ${"%.2f".format(v)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = v.coerceIn(setting.min, setting.max),
                        onValueChange = { activeValues[i] = it },
                        valueRange = setting.min..setting.max.coerceAtLeast(setting.min + 0.01f)
                    )
                }
                if (!anySetting) {
                    Text(
                        "This shader does not define tunable uniform parameters.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onApply(floatArrayOf(activeValues[0], activeValues[1], activeValues[2], activeValues[3]))
                onDismiss()
            }) { Text(stringResource(R.string.action_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun LoadProfileDialog(
    profiles: List<ProfileSummary>,
    onConfirm: (ProfileSummary, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember { mutableStateOf(profiles.firstOrNull()) }
    var loadCfg by remember { mutableStateOf(true) }
    var loadLayout by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_load_profile)) },
        text = {
            if (profiles.isEmpty()) {
                Text("No saved profiles available yet. Create one via Save as Profile.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                        items(profiles, key = { it.name }) { item ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clickable { selected = item }
                            ) {
                                RadioButton(selected = selected?.name == item.name, onClick = null)
                                Spacer(Modifier.width(8.dp))
                                Text(item.name)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = loadCfg, onCheckedChange = { loadCfg = it })
                        Text("Load configuration")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = loadLayout, onCheckedChange = { loadLayout = it })
                        Text("Load virtual keyboard layout")
                    }
                }
            }
        },
        confirmButton = {
            if (profiles.isNotEmpty()) {
                Button(
                    enabled = selected != null && (loadCfg || loadLayout),
                    onClick = {
                        selected?.let { onConfirm(it, loadCfg, loadLayout) }
                        onDismiss()
                    }
                ) { Text("Load") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun SaveProfileDialog(
    onConfirm: (String, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var saveCfg by remember { mutableStateOf(true) }
    var saveLayout by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_save_profile)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_profile_name_input")
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = saveCfg, onCheckedChange = { saveCfg = it })
                    Text("Include configuration")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = saveLayout, onCheckedChange = { saveLayout = it })
                    Text("Include virtual keyboard layout")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().isNotEmpty() && (saveCfg || saveLayout),
                onClick = {
                    onConfirm(name.trim(), saveCfg, saveLayout)
                    onDismiss()
                },
                modifier = Modifier.testTag("save_profile_confirm")
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun CharsetPickerDialog(
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var filter by remember { mutableStateOf("") }
    val charsets = remember { Charset.availableCharsets().keys.sorted() }
    val filtered = remember(filter, charsets) {
        if (filter.isBlank()) charsets
        else charsets.filter { it.contains(filter.trim(), ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select microedition.encoding") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    label = { Text("Filter charsets") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                    items(filtered) { cs ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clickable {
                                    onSelect(cs)
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp)
                        ) {
                            Text(cs)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun OpacitySliderDialog(
    currentAlpha: Int,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var alpha by remember { mutableFloatStateOf(currentAlpha.coerceIn(0, 255).toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Keyboard Opacity") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${(alpha / 255f * 100f).roundToInt()}% (${alpha.roundToInt()}/255)")
                Slider(
                    value = alpha,
                    onValueChange = { alpha = it },
                    valueRange = 0f..255f
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onApply(alpha.roundToInt())
                onDismiss()
            }) { Text(stringResource(R.string.action_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
