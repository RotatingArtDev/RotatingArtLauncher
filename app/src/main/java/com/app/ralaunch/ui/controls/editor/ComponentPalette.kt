package com.app.ralaunch.ui.controls.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.app.ralaunch.R
import com.app.ralaunch.strings.StringsResource.Strings

@Composable
internal fun BoxWithConstraintsScope.EditorMenuButton(
    visible: Boolean,
    onClick: () -> Unit,
    onDragging: (Boolean) -> Unit
) {
    val size = 48.dp
    val buttonSize = with(LocalDensity.current) { size.roundToPx() }
    val maxX = (constraints.maxWidth - buttonSize).coerceAtLeast(0)
    val maxY = (constraints.maxHeight - buttonSize).coerceAtLeast(0)
    var offset by remember { mutableStateOf(Offset.Zero) }
    if (!visible) return
    FloatingActionButton(
        onClick = onClick,
        modifier = Modifier.align(AbsoluteAlignment.TopLeft).size(size)
            .absoluteOffset {
                IntOffset(offset.x.roundToInt().coerceIn(0, maxX), offset.y.roundToInt().coerceIn(0, maxY))
            }
            .pointerInput(maxX, maxY) {
                detectDragGestures(
                    onDragStart = { onDragging(true) },
                    onDragEnd = { onDragging(false) },
                    onDragCancel = { onDragging(false) }
                ) { change, delta ->
                    change.consume()
                    offset = Offset(
                        (offset.x + delta.x).coerceIn(0f, maxX.toFloat()),
                        (offset.y + delta.y).coerceIn(0f, maxY.toFloat())
                    )
                }
            },
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.primaryContainer
    ) {
        Icon(painterResource(R.drawable.ic_ral), Strings.editor.menu, Modifier.size(28.dp))
    }
}

@Composable
internal fun BoxScope.EditorTools(
    expanded: Boolean,
    isPaletteVisible: Boolean,
    isGhostMode: Boolean,
    isGridVisible: Boolean,
    onTogglePalette: () -> Unit,
    onToggleGhostMode: () -> Unit,
    onToggleGrid: () -> Unit,
    onOpenSettings: () -> Unit,
    onSave: () -> Unit,
    onCloseMenu: () -> Unit,
    onAddControl: (String) -> Unit,
    onExit: () -> Unit,
    exitLabel: String = Strings.editor.exitEditor
) {
    AnimatedVisibility(
        visible = expanded,
        modifier = Modifier.align(Alignment.TopCenter),
        enter = slideInVertically { -it / 2 } + fadeIn(),
        exit = slideOutVertically { -it / 2 } + fadeOut()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = onTogglePalette, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                            Icon(if (isPaletteVisible) Icons.Default.Remove else Icons.Default.Add, null)
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text(Strings.editor.componentLibrary)
                        }
                        ToolAction(Icons.Default.GridOn, Strings.editor.gridDisplay, onToggleGrid, isGridVisible)
                        ToolAction(Icons.Default.VisibilityOff, Strings.editor.ghostMode, onToggleGhostMode, isGhostMode)
                        ToolAction(Icons.Default.Settings, Strings.editor.settings, onOpenSettings)
                        VerticalDivider(Modifier.height(28.dp))
                        ToolAction(Icons.Default.Save, Strings.editor.saveLayout, onSave)
                        ToolAction(Icons.AutoMirrored.Filled.ExitToApp, exitLabel, onExit, tint = MaterialTheme.colorScheme.error)
                    }
                    FilledTonalIconButton(onClick = onCloseMenu) {
                        Icon(Icons.Default.Close, Strings.editor.collapseMenu)
                    }
                }
            }
            AnimatedVisibility(visible = isPaletteVisible) {
                ComponentPalette(
                    onAddControl = { type ->
                        onCloseMenu()
                        onAddControl(type)
                    },
                    modifier = Modifier.width(400.dp)
                )
            }
        }
    }
}

@Composable
private fun ToolAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    checked: Boolean? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    val content: @Composable () -> Unit = {
        Column(
            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(icon, null, Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
    if (checked == null) {
        Surface(onClick = onClick, shape = MaterialTheme.shapes.large, color = Color.Transparent, contentColor = tint, content = content)
    } else {
        Surface(
            checked = checked,
            onCheckedChange = { onClick() },
            shape = MaterialTheme.shapes.large,
            color = if (checked) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
            contentColor = if (checked) MaterialTheme.colorScheme.onSecondaryContainer else tint,
            content = content
        )
    }
}

@Composable
private fun ComponentPalette(
    onAddControl: (String) -> Unit,
    modifier: Modifier
) {
    val paletteItems = listOf(
        Triple(Icons.Default.RadioButtonChecked, Strings.editor.defaultButtonName, "button"),
        Triple(Icons.Default.SportsEsports, Strings.editor.controlTypeJoystick, "joystick"),
        Triple(Icons.Default.TouchApp, Strings.editor.touchLabel, "touchpad"),
        Triple(Icons.Default.Mouse, Strings.editor.defaultMousewheelName, "mousewheel"),
        Triple(Icons.Default.TextFields, Strings.editor.defaultTextName, "text"),
        Triple(Icons.Default.DonutLarge, Strings.editor.radialMenuLabel, "radialmenu"),
        Triple(Icons.Default.Gamepad, Strings.editor.dpadLabel, "dpad")
    )

    Surface(
        modifier = modifier.heightIn(max = 420.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 4.dp
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 82.dp),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(paletteItems, key = { it.third }) { (icon, label, type) ->
                PaletteItem(icon, label, type, onAddControl)
            }
        }
    }
}

@Composable
private fun PaletteItem(
    icon: ImageVector,
    label: String,
    type: String,
    onAdd: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = { onAdd(type) },
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceBright,
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
