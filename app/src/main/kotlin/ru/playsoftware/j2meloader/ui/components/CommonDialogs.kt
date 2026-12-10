package ru.playsoftware.j2meloader.ui.components

import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ru.playsoftware.j2meloader.BuildConfig
import ru.playsoftware.j2meloader.R
import ru.playsoftware.j2meloader.ui.theme.JetBrainsMonoFamily
import kotlin.math.roundToInt

@Composable
fun TextPromptDialog(
    title: String,
    initialValue: String,
    label: String,
    confirmText: String,
    testTagPrefix: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text) },
                enabled = text.trim().isNotEmpty(),
                modifier = Modifier.testTag("${testTagPrefix}_confirm")
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm_dialog_ok")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun HexColorPickerDialog(
    title: String,
    initialRgb: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val cleanInitial = initialRgb and 0xFFFFFF
    var red by remember { mutableFloatStateOf(((cleanInitial shr 16) and 0xFF).toFloat()) }
    var green by remember { mutableFloatStateOf(((cleanInitial shr 8) and 0xFF).toFloat()) }
    var blue by remember { mutableFloatStateOf((cleanInitial and 0xFF).toFloat()) }
    var hexText by remember { mutableStateOf("%06X".format(cleanInitial)) }

    val currentRgb = ((red.roundToInt() and 0xFF) shl 16) or
        ((green.roundToInt() and 0xFF) shl 8) or
        (blue.roundToInt() and 0xFF)

    val presets = listOf(
        0xD0D0D0, 0x000000, 0xFFFFFF, 0x000080,
        0x22D3EE, 0xF59E0B, 0x10B981, 0xEF4444
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF000000.toInt() or currentRgb))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                    )
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { input ->
                            val clean = input.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(6)
                            hexText = clean
                            if (clean.length == 6) {
                                clean.toIntOrNull(16)?.let { parsed ->
                                    red = ((parsed shr 16) and 0xFF).toFloat()
                                    green = ((parsed shr 8) and 0xFF).toFloat()
                                    blue = (parsed and 0xFF).toFloat()
                                }
                            }
                        },
                        label = { Text("Hex (RRGGBB)") },
                        prefix = { Text("#") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Column {
                    Text("Red: ${red.roundToInt()}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = red,
                        onValueChange = {
                            red = it
                            val rgb = ((it.roundToInt() and 0xFF) shl 16) or
                                ((green.roundToInt() and 0xFF) shl 8) or
                                (blue.roundToInt() and 0xFF)
                            hexText = "%06X".format(rgb)
                        },
                        valueRange = 0f..255f
                    )
                    Text("Green: ${green.roundToInt()}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = green,
                        onValueChange = {
                            green = it
                            val rgb = ((red.roundToInt() and 0xFF) shl 16) or
                                ((it.roundToInt() and 0xFF) shl 8) or
                                (blue.roundToInt() and 0xFF)
                            hexText = "%06X".format(rgb)
                        },
                        valueRange = 0f..255f
                    )
                    Text("Blue: ${blue.roundToInt()}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = blue,
                        onValueChange = {
                            blue = it
                            val rgb = ((red.roundToInt() and 0xFF) shl 16) or
                                ((green.roundToInt() and 0xFF) shl 8) or
                                (it.roundToInt() and 0xFF)
                            hexText = "%06X".format(rgb)
                        },
                        valueRange = 0f..255f
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    presets.forEach { preset ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF000000.toInt() or preset))
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable {
                                    red = ((preset shr 16) and 0xFF).toFloat()
                                    green = ((preset shr 8) and 0xFF).toFloat()
                                    blue = (preset and 0xFF).toFloat()
                                    hexText = "%06X".format(preset)
                                }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(currentRgb) },
                modifier = Modifier.testTag("color_picker_apply")
            ) {
                Text(stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun HelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_help)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Installing MIDlets",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Tap the Install button to load .jar, .jad, or .kjx files, or select multiple archives at once for batch installation. Remote .jad URLs automatically resolve and fetch the linked JAR package.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Per-App Configuration & Profiles",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Tap any MIDlet to configure virtual screen resolution, scaling, aspect ratio, shaders, soundbanks, virtual keypad presets, custom key codes, and physical controller mappings. Save reusable setups as Profiles.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Keyboard Layout & Runner",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Inside the Keyboard Layout editor or active MIDlet runner, drag buttons to snap them to screen edges or neighbor keys, or switch to Scale mode to resize key groups.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
        }
    )
}

@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("J2ME Loader") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Version ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "A modern Kotlin & Jetpack Compose J2ME MIDlet suite manager, configuration studio, virtual keypad workbench, and interactive MIDP 2.0 Canvas runner.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Compatible with J2ME Loader backup archives, virtual keyboard binary layouts (VKL v3), system properties, GLSL shader presets, and SF2/DLS soundbanks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
        }
    )
}

@Composable
fun LicensesDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_licenses)) },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            loadUrl("file:///android_asset/licenses.html")
                        }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
        }
    )
}
