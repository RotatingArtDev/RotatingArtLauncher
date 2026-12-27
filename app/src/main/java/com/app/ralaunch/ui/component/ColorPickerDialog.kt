package com.app.ralaunch.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.app.ralaunch.strings.StringsResource.Strings
import kotlin.math.roundToInt

private val presetRows = listOf(
    0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF393E46.toInt(), 0xFF00ADB5.toInt(),
    0xFF355C7D.toInt(), 0xFF8C82FC.toInt(), 0xFF00B8A9.toInt(), 0xFF71C9CE.toInt(),
    0xFFFF2E63.toInt(), 0xFFF6416C.toInt(), 0xFFFC5185.toInt(), 0xFFF38181.toInt(),
    0xFFFF9A00.toInt(), 0xFFFFD460.toInt(), 0xFFAA96DA.toInt(), 0xFFB83B5E.toInt()
).chunked(8)

@Composable
fun ColorPickerDialog(
    currentColor: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    // Keep HSV while dragging: converting through RGB loses the hue at grey or black.
    var color by remember(currentColor) { mutableStateOf(HsvColor.fromArgb(currentColor)) }
    var hex by remember(currentColor) { mutableStateOf(currentColor.toHex()) }
    val valid = parseColorHex(hex) != null
    fun updateColor(next: HsvColor) {
        color = next
        hex = next.argb.toHex()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.displayCutoutPadding().padding(8.dp).widthIn(max = 760.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 8.dp
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        Strings.settings.appearance.colorPickerTitle,
                        Modifier.weight(1f).padding(start = 6.dp),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, Strings.close) }
                }
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    val stacked = maxWidth < 560.dp
                    val height = maxHeight.coerceIn(200.dp, 260.dp)
                    val controls: @Composable (Modifier) -> Unit = { modifier ->
                        ColorControls(color, ::updateColor, modifier.height(height))
                    }
                    val details: @Composable (Modifier) -> Unit = { modifier ->
                        ColorDetails(
                            currentColor, color.argb, hex, valid,
                            onHexChange = { input ->
                                hex = input
                                parseColorHex(input)?.let { color = HsvColor.fromArgb(it) }
                            },
                            onSelect = { updateColor(HsvColor.fromArgb(it)) },
                            modifier = modifier
                        )
                    }
                    val body = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    if (stacked) {
                        Column(body, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            controls(Modifier.fillMaxWidth())
                            details(Modifier.fillMaxWidth())
                        }
                    } else {
                        val detailsWidth = (maxWidth * 0.46f).coerceIn(300.dp, 352.dp)
                        Row(body, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            controls(Modifier.weight(1f))
                            details(Modifier.width(detailsWidth).heightIn(min = height))
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text(Strings.cancel) }
                    Button(
                        enabled = valid,
                        onClick = {
                            onSelect(color.argb)
                            onDismiss()
                        }
                    ) { Text(Strings.confirm) }
                }
            }
        }
    }
}

@Composable
private fun ColorDetails(
    original: Int,
    argb: Int,
    hex: String,
    valid: Boolean,
    onHexChange: (String) -> Unit,
    onSelect: (Int) -> Unit,
    modifier: Modifier
) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    Column(
        modifier.background(colors.surfaceContainerHigh, MaterialTheme.shapes.large).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val preview = Modifier.weight(1f).height(48.dp).clip(MaterialTheme.shapes.medium)
                .border(1.dp, colors.outlineVariant, MaterialTheme.shapes.medium).checkerboardBackground()
            val current = Strings.editor.currentLayout(original.toHex())
            val next = "${Strings.layouts.preview}: ${argb.toHex()}"
            Box(preview.background(Color(original)).semantics { contentDescription = current }
                .clickable(role = Role.Button) { onSelect(original) })
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp), colors.onSurfaceVariant)
            Box(preview.background(Color(argb)).semantics { contentDescription = next })
            OutlinedTextField(
                value = hex,
                onValueChange = onHexChange,
                modifier = Modifier.width(140.dp),
                label = { Text("HEX") },
                singleLine = true,
                isError = !valid,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                shape = MaterialTheme.shapes.medium
            )
        }
        Text(
            if (valid) "RGBA  ${argb shr 16 and 255}, ${argb shr 8 and 255}, ${argb and 255}, ${argb ushr 24}"
            else "#RRGGBB / #AARRGGBB",
            style = MaterialTheme.typography.bodySmall,
            color = if (valid) colors.onSurfaceVariant else colors.error
        )
        HorizontalDivider(Modifier.padding(vertical = 2.dp))
        Text(Strings.colorPicker.presets, style = MaterialTheme.typography.labelLarge)
        presetRows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { preset ->
                    val active = (argb or 0xFF000000.toInt()) == preset
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(Color(preset))
                            .border(1.dp, colors.outline.copy(alpha = 0.35f), CircleShape)
                            .semantics { contentDescription = preset.toHex(); selected = active }
                            .clickable(role = Role.Button) {
                                onSelect((argb and 0xFF000000.toInt()) or (preset and 0xFFFFFF))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (active) Icon(
                            Icons.Default.Check, null, Modifier.size(18.dp),
                            tint = if (Color(preset).luminance() > 0.18f) Color.Black else Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorControls(color: HsvColor, onChange: (HsvColor) -> Unit, modifier: Modifier) {
    val opaque = Color.hsv(color.hue, color.saturation, color.value)
    val hue = Color.hsv(color.hue, 1f, 1f)
    Column(modifier) {
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .colorInput(color.saturation, 1f - color.value, opaque) { x, y ->
                    onChange(color.copy(saturation = x, value = 1f - y))
                }
                .clip(MaterialTheme.shapes.large)
                .background(Brush.horizontalGradient(listOf(Color.White, hue)))
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        )
        Spacer(Modifier.height(4.dp))
        ColorTrack(
            "H", color.hue / 360f, hue,
            remember { Brush.horizontalGradient((0..360 step 60).map { Color.hsv(it.toFloat(), 1f, 1f) }) },
            Modifier.fillMaxWidth()
        ) { onChange(color.copy(hue = it * 360f)) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val label = Strings.colorPicker.alpha
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ColorTrack(
                label, color.alpha / 255f, Color.Transparent,
                Brush.horizontalGradient(listOf(opaque.copy(alpha = 0f), opaque)),
                Modifier.weight(1f), checkerboard = true
            ) { onChange(color.copy(alpha = (it * 255).roundToInt())) }
            Text("${(color.alpha * 100f / 255).roundToInt()}%", Modifier.widthIn(min = 36.dp),
                style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun ColorTrack(
    label: String,
    position: Float,
    thumb: Color,
    gradient: Brush,
    modifier: Modifier,
    checkerboard: Boolean = false,
    onChange: (Float) -> Unit
) {
    Box(
        modifier.height(36.dp).semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(position, 0f..1f)
            setProgress { onChange(it.coerceIn(0f, 1f)); true }
        }.colorInput(position, 0.5f, thumb) { x, _ -> onChange(x) },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.fillMaxWidth().height(18.dp).clip(CircleShape)
            .then(if (checkerboard) Modifier.checkerboardBackground(6.dp) else Modifier)
            .background(gradient))
    }
}

@Composable
private fun Modifier.colorInput(x: Float, y: Float, thumb: Color, onChange: (Float, Float) -> Unit): Modifier {
    val update by rememberUpdatedState(onChange)
    return pointerInput(Unit) {
        awaitEachGesture {
            var change = awaitFirstDown()
            while (true) {
                change.consume()
                update(
                    (change.position.x / size.width).coerceIn(0f, 1f),
                    (change.position.y / size.height).coerceIn(0f, 1f)
                )
                if (!change.pressed) break
                val id = change.id
                change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: break
            }
        }
    }.drawWithContent {
        drawContent()
        val radius = minOf(10.dp.toPx(), size.minDimension / 2)
        val center = Offset(
            (x * size.width).coerceIn(radius, size.width - radius),
            (y * size.height).coerceIn(radius, size.height - radius)
        )
        drawCircle(thumb, radius, center)
        drawCircle(Color.Black.copy(alpha = 0.45f), radius, center, style = Stroke(4.dp.toPx()))
        drawCircle(Color.White, radius, center, style = Stroke(2.dp.toPx()))
    }
}

private fun Int.toHex() = "#" + toUInt().toString(16).uppercase().padStart(8, '0')

internal fun parseColorHex(input: String): Int? {
    val digits = input.trim().removePrefix("#")
    if (digits.length != 6 && digits.length != 8) return null
    if (digits.any { it !in "0123456789abcdefABCDEF" }) return null
    val value = digits.toUInt(16).toInt()
    return if (digits.length == 6) value or 0xFF000000.toInt() else value
}

private data class HsvColor(val hue: Float, val saturation: Float, val value: Float, val alpha: Int) {
    val argb: Int get() = Color.hsv(hue, saturation, value, alpha / 255f).toArgb()

    companion object {
        fun fromArgb(argb: Int): HsvColor {
            val color = Color(argb)
            val r = color.red
            val g = color.green
            val b = color.blue
            val max = maxOf(r, g, b)
            val delta = max - minOf(r, g, b)
            val hue = when {
                delta == 0f -> 0f
                max == r -> (g - b) / delta
                max == g -> (b - r) / delta + 2f
                else -> (r - g) / delta + 4f
            } * 60f
            return HsvColor(
                if (hue < 0f) hue + 360f else hue,
                if (max == 0f) 0f else delta / max,
                max, argb ushr 24
            )
        }
    }
}
