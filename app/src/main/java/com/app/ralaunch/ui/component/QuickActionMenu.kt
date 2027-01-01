package com.app.ralaunch.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.app.ralaunch.strings.StringsResource.Strings

internal data class QuickAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

// Leave room for the standard FAB, its bottom margin and the list's normal padding.
internal val QuickActionListPadding = PaddingValues(bottom = 56.dp + 16.dp + 12.dp)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickActionMenu(vararg actions: QuickAction) {
    var expanded by remember { mutableStateOf(false) }
    BackHandler(enabled = expanded) { expanded = false }

    // Overlay the unpadded pane: Material already insets the menu by 16 dp at both edges.
    Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.BottomEnd) {
        if (expanded) {
            Box(Modifier.matchParentSize().pointerInput(Unit) {
                detectTapGestures { expanded = false }
            })
        }
        FloatingActionButtonMenu(
            expanded = expanded,
            button = {
                ToggleFloatingActionButton(
                    checked = expanded,
                    onCheckedChange = { expanded = it }
                ) {
                    val icon by remember {
                        derivedStateOf { if (checkedProgress > 0.5f) Icons.Default.Close else Icons.Default.Add }
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = if (expanded) Strings.layouts.hideQuickActions else Strings.layouts.showQuickActions,
                        modifier = Modifier.animateIcon({ checkedProgress })
                    )
                }
            }
        ) {
            for (action in actions) {
                FloatingActionButtonMenuItem(
                    onClick = {
                        expanded = false
                        action.onClick()
                    },
                    text = { Text(action.label) },
                    icon = { Icon(action.icon, contentDescription = null) }
                )
            }
        }
    }
}
