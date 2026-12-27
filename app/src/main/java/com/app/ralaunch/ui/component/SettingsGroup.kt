@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.app.ralaunch.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/*******************************************************************************
 * RotatingArtLauncher - SettingsGroup
 * 
 * This file is part of the RotatingArtLauncher project.
 * 
 * Copyright (C) 2026 RotatingArtLauncher Contributors
 * 
 * Created by: eternalfuture-e38299 (2026/7/5)
 * 
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *******************************************************************************/

class SettingsGroupScope internal constructor() {
    @Composable
    fun Item(content: @Composable () -> Unit) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = ListItemDefaults.shapes().shape,
            color = MaterialTheme.colorScheme.surfaceBright
        ) {
            Column { content() }
        }
    }

    @Composable
    fun SettingItem(
        icon: ImageVector,
        title: String,
        description: String,
        enabled: Boolean = true,
        onClick: (() -> Unit)? = null,
        value: String? = null,
        valueBelow: Boolean = false,
        trailingContent: @Composable () -> Unit = {},
        belowContent: @Composable () -> Unit = {}
    ) {
        Item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (onClick == null) Modifier else Modifier.clickable(enabled = enabled, onClick = onClick))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .alpha(if (enabled) 1f else 0.5f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (valueBelow && value != null) {
                        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (!valueBelow && value != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            value,
                            modifier = Modifier.widthIn(max = 96.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.End
                        )
                        trailingContent()
                    }
                } else {
                    trailingContent()
                }
            }
            belowContent()
        }
    }

    @Composable
    fun <T> ChoiceItem(
        icon: ImageVector,
        title: String,
        description: String,
        value: String,
        options: List<T>,
        label: (T) -> String,
        onSelect: (T) -> Unit
    ) {
        var expanded by remember { mutableStateOf(false) }
        SettingItem(
            icon = icon,
            title = title,
            description = description,
            value = value,
            enabled = options.isNotEmpty(),
            onClick = { expanded = true },
            trailingContent = {
                Box {
                    Icon(
                        Icons.Rounded.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        options.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(label(option)) },
                                onClick = {
                                    expanded = false
                                    onSelect(option)
                                }
                            )
                        }
                    }
                }
            }
        )
    }
}

@Composable
fun SettingsGroup(content: @Composable SettingsGroupScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        SettingsGroupScope().content()
    }
}
