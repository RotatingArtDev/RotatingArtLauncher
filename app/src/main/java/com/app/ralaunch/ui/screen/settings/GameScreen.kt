package com.app.ralaunch.ui.screen.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.IntegrationInstructions
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.models.FpsLimit
import com.app.ralaunch.models.QualityLevel
import com.app.ralaunch.utils.RendererManager
import com.app.ralaunch.ui.component.RendererOption
import com.app.ralaunch.ui.component.RendererSelectDialog
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.SettingsSectionLabel

import com.app.ralaunch.ui.component.SettingsGroup
import com.app.ralaunch.ui.component.Switch
import com.app.ralaunch.utils.runtime.RuntimeManager
import com.app.ralaunch.utils.runtime.RuntimeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*******************************************************************************
 * RotatingArtLauncher - GameScreen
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

@Composable
fun GameScreen() {
    var showRendererDialog by remember { mutableStateOf(false) }
    val availableRenderers = buildRendererOptions()
    val settings by AppConfig.state.collectAsStateWithLifecycle()
    val rendererId = settings.fnaRenderer
    val renderer = remember(rendererId) { RendererManager.resolve(rendererId) }
    val qualityLevel = QualityLevel.fromValue(settings.qualityLevel)
    val targetFps = FpsLimit.fromValue(settings.targetFps)
    val bigCore = settings.setThreadAffinityToBigCore
    val lowLatency = settings.sdlAaudioLowLatency
    val shaderLowPrecision = settings.shaderLowPrecision
    val dotnetVersion = settings.selectedDotnetRuntimeVersion

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
    ) {
        SettingsSectionLabel(Strings.settings.game.performance)

        SettingsGroup {
            SettingItem(
                icon = Icons.Rounded.Memory,
                title = Strings.settings.game.bigCore,
                description = Strings.settings.game.bigCoreDesc,
                trailingContent = {
                    Switch(
                        checked = bigCore,
                        onCheckedChange = { AppConfig.s.setThreadAffinityToBigCore = it }
                    )
                })

            SettingItem(
                icon = Icons.Rounded.Audiotrack,
                title = Strings.settings.game.lowLatency,
                description = Strings.settings.game.lowLatencyDesc, trailingContent = {
                    Switch(
                        checked = lowLatency,
                        onCheckedChange = { AppConfig.s.sdlAaudioLowLatency = it }
                    )
                })
        }

        Spacer(modifier = Modifier.height(20.dp))

        SettingsSectionLabel(Strings.settings.game.quality)

        SettingsGroup {
            ChoiceItem(
                icon = Icons.Rounded.Settings,
                title = Strings.settings.game.qualityPreset,
                description = Strings.settings.game.qualityPresetDesc,
                value = qualityLevel.displayName(),
                options = QualityLevel.entries,
                label = { it.displayName() },
                onSelect = { AppConfig.s.qualityLevel = it.value }
            )

            SettingItem(
                icon = Icons.Rounded.IntegrationInstructions,
                title = Strings.settings.game.shaderPrecision,
                description = Strings.settings.game.shaderPrecisionDesc,
                trailingContent = {
                    Switch(
                        checked = shaderLowPrecision,
                        onCheckedChange = { AppConfig.s.shaderLowPrecision = it }
                    )
                })

            ChoiceItem(
                icon = Icons.Rounded.MoreVert,
                title = Strings.settings.game.fpsLimit,
                description = Strings.settings.game.fpsLimitDesc,
                value = targetFps.displayName(),
                options = FpsLimit.entries,
                label = { it.displayName() },
                onSelect = { AppConfig.s.targetFps = it.value }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        SettingsSectionLabel(Strings.settings.game.runtime)

        SettingsGroup {
            val versions by produceState(initialValue = emptyList<String>()) {
                value = withContext(Dispatchers.IO) {
                    RuntimeManager.getInstalledVersions(RuntimeType.CORECLR)
                }
            }
            val selected = RuntimeManager.resolveVersion(versions, dotnetVersion)
            ChoiceItem(
                icon = Icons.Rounded.Storage,
                title = Strings.settings.game.dotnetRuntime,
                description = Strings.settings.game.dotnetRuntimeDesc,
                value = selected ?: Strings.settings.game.dotnetNotSelected,
                options = versions,
                label = { it },
                onSelect = { AppConfig.s.selectedDotnetRuntimeVersion = it }
            )

            SettingItem(
                icon = Icons.Rounded.GraphicEq,
                title = Strings.settings.game.renderer,
                description = Strings.settings.game.rendererDesc,
                value = renderer.name(),
                onClick = { showRendererDialog = true }
            )
        }

        if (showRendererDialog) {
            RendererSelectDialog(
                currentRenderer = renderer.id,
                renderers = availableRenderers,
                onSelect = { selected ->
                    AppConfig.s.fnaRenderer = selected
                },
                onDismiss = { showRendererDialog = false }
            )
        }
    }
}

private fun FpsLimit.displayName(): String = when (this) {
    FpsLimit.UNLIMITED -> Strings.settings.game.fpsUnlimited
    FpsLimit.FPS_30 -> Strings.settings.game.fps30
    FpsLimit.FPS_45 -> Strings.settings.game.fps45
    FpsLimit.FPS_60 -> Strings.settings.game.fps60
}

private fun QualityLevel.displayName(): String = when (this) {
    QualityLevel.HIGH -> Strings.settings.game.qualityHigh
    QualityLevel.MEDIUM -> Strings.settings.game.qualityMedium
    QualityLevel.LOW -> Strings.settings.game.qualityLow
}

@Composable
private fun buildRendererOptions(): List<RendererOption> =
    remember { RendererManager.compatible() }.map { renderer ->
        RendererOption(
            renderer = renderer.id,
            name = renderer.name(),
            description = renderer.description()
        )
    }
