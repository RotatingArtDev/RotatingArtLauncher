package com.app.ralaunch.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.Pane
import com.app.ralaunch.ui.component.SettingsSectionLabel
import com.app.ralaunch.ui.component.SettingsGroup
import com.app.ralaunch.ui.screen.settings.*
import com.app.ralaunch.ui.screen.settings.ControlsScreen as ControlSettingsScreen

/*******************************************************************************
 * RotatingArtLauncher - SettingsScreen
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

internal enum class SettingsPage { Appearance, Controls, Game, Runtime, Launcher, Advanced, About }

private class SettingCategory(
    val page: SettingsPage,
    val icon: ImageVector,
    val title: String,
    val summary: String
)

private fun settingsCategories() = with(Strings.settings) {
    listOf(
        SettingCategory(SettingsPage.Appearance, Icons.Outlined.Palette, appearance.title,
            "${appearance.theme} · ${appearance.language}"),
        SettingCategory(SettingsPage.Controls, Icons.Outlined.TouchApp, controls.title,
            "${controls.touch} · ${controls.vibration} · ${controls.controller}"),
        SettingCategory(SettingsPage.Game, Icons.Outlined.SportsEsports, game.title,
            "${game.performance} · ${game.quality}"),
        SettingCategory(SettingsPage.Runtime, Icons.Outlined.Storage, Strings.runtime.title,
            "${Strings.runtime.options} · ${Strings.runtime.versions}"),
        SettingCategory(SettingsPage.Launcher, Icons.Outlined.Rocket, launcher.title,
            "${launcher.assets} · ${launcher.patches} · ${Strings.nav.pluginsTab}"),
        SettingCategory(SettingsPage.Advanced, Icons.Outlined.Code, advanced.title,
            "${advanced.logs} · ${advanced.debug}"),
        SettingCategory(SettingsPage.About, Icons.Outlined.Info, about.title,
            "${about.appInfo} · ${about.community} · ${about.support}")
    )
}

@Composable
internal fun SettingsScreen(onOpen: (SettingsPage) -> Unit) {
    val categories = settingsCategories()
    Pane(Strings.nav.settings) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            val groups = listOf(
                Strings.nav.preferences to categories.take(3),
                Strings.nav.application to categories.drop(3)
            )
            groups.forEach { (label, entries) ->
                Spacer(Modifier.height(16.dp))
                SettingsSectionLabel(label)
                SettingsGroup {
                    entries.forEach { category ->
                        SettingItem(
                            icon = category.icon,
                            title = category.title,
                            description = category.summary,
                            onClick = { onOpen(category.page) },
                            trailingContent = {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsDetailScreen(
    page: SettingsPage,
    onRuntime: (MainRoute.Runtime) -> Unit,
    onPlugins: () -> Unit,
    onBack: () -> Unit
) {
    val category = settingsCategories().first { it.page == page }
    Pane(category.title, onBack = onBack) {
        when (page) {
            SettingsPage.Appearance -> AppearanceScreen()
            SettingsPage.Controls -> ControlSettingsScreen()
            SettingsPage.Game -> GameScreen()
            SettingsPage.Runtime -> RuntimeScreen(onRuntime)
            SettingsPage.Launcher -> LauncherScreen(onPlugins)
            SettingsPage.Advanced -> AdvancedScreen()
            SettingsPage.About -> AboutScreen()
        }
    }
}
