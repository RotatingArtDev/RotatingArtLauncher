package com.app.ralaunch.ui.controls.editor

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.app.ralaunch.R
import com.app.ralaunch.strings.StringsResource.Strings

@Composable
fun FloatingBall(
    isExpanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (isExpanded) 1.15f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "ballScale"
    )

    val rotation by animateFloatAsState(
        targetValue = if (isExpanded) 90f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "ballRotation"
    )

    Box(
        modifier = modifier
            .size(40.dp)
            .scale(scale)
            .graphicsLayer { rotationZ = rotation }
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primaryContainer
                    )
                )
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_ral),
            contentDescription = Strings.editor.menu,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(20.dp)
        )
        
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Transparent,
            border = androidx.compose.foundation.BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)
            ),
            shape = RoundedCornerShape(10.dp)
        ) {}
    }
}

@Composable
fun ActionWindowMenu(
    isPaletteVisible: Boolean,
    isGhostMode: Boolean,
    isGridVisible: Boolean = true,
    onTogglePalette: () -> Unit,
    onToggleGhostMode: () -> Unit,
    onToggleGrid: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onSave: () -> Unit,
    onCloseMenu: () -> Unit,
    onExit: () -> Unit
) {
    val scrollState = rememberScrollState()

    Surface(
        modifier = Modifier
            .width(240.dp)
            .heightIn(max = 420.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.95f),
        tonalElevation = 8.dp,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Strings.editor.quickMenu,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(onClick = onCloseMenu, modifier = Modifier.size(24.dp)) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = Strings.editor.collapseMenu,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            
            HorizontalDivider(modifier = Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .verticalScroll(scrollState)
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MenuRowItem(
                    icon = Icons.Default.AddCircle,
                    label = Strings.editor.componentLibrary,
                    isActive = isPaletteVisible,
                    onClick = onTogglePalette
                )
                
                MenuRowItem(
                    icon = if (isGhostMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    label = Strings.editor.ghostMode,
                    isActive = isGhostMode,
                    onClick = onToggleGhostMode
                )

                MenuRowItem(
                    icon = if (isGridVisible) Icons.Default.GridOn else Icons.Default.GridOff,
                    label = Strings.editor.gridDisplay,
                    isActive = isGridVisible,
                    onClick = onToggleGrid
                )

                MenuRowItem(
                    icon = Icons.Default.Settings,
                    label = Strings.editor.settings,
                    isActive = false,
                    onClick = onOpenSettings
                )

                HorizontalDivider(modifier = Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)))

                MenuRowItem(
                    icon = Icons.Default.Save,
                    label = Strings.editor.saveLayout,
                    isActive = false,
                    onClick = onSave,
                    tint = MaterialTheme.colorScheme.primary
                )

                MenuRowItem(
                    icon = Icons.Default.ExitToApp,
                    label = Strings.editor.exitEditor,
                    isActive = false,
                    onClick = onExit,
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
fun MenuRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    tint: Color = Color.Unspecified
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) 
                else Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(20.dp),
                tint = if (isActive) MaterialTheme.colorScheme.primary else if (tint != Color.Unspecified) tint else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            if (isActive) {
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
            }
        }
    }
}

@Composable
fun ComponentPalette(
    onAddControl: (String) -> Unit,
    onClose: () -> Unit
) {
    val paletteItems = listOf(
        Triple(Icons.Default.RadioButtonChecked, Strings.editor.defaultButtonName, "button"),
        Triple(Icons.Default.Games, Strings.editor.controlTypeJoystick, "joystick"),
        Triple(Icons.Default.TouchApp, Strings.editor.touchLabel, "touchpad"),
        Triple(Icons.Default.Mouse, Strings.editor.defaultMousewheelName, "mousewheel"),
        Triple(Icons.Default.TextFields, Strings.editor.defaultTextName, "text"),
        Triple(Icons.Default.DonutLarge, Strings.editor.radialMenuLabel, "radialmenu"),
        Triple(Icons.Default.Gamepad, Strings.editor.dpadLabel, "dpad")
    )

    Surface(
        modifier = Modifier
            .width(320.dp)
            .heightIn(max = 420.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.95f),
        tonalElevation = 12.dp,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    Strings.editor.componentLibrary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onClose, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, contentDescription = Strings.close, modifier = Modifier.size(16.dp))
                }
            }

            LazyVerticalGrid(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .weight(1f),
                columns = GridCells.Adaptive(minSize = 88.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = paletteItems,
                    key = { it.third }
                ) { (icon, label, type) ->
                    PaletteItem(
                        icon = icon,
                        label = label,
                        type = type,
                        onAdd = onAddControl
                    )
                }
            }
        }
    }
}

@Composable
fun PaletteItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    type: String,
    onAdd: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onAdd(type) }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(48.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.padding(12.dp).size(24.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
