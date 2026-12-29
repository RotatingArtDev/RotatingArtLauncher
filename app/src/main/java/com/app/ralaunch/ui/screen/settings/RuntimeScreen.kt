package com.app.ralaunch.ui.screen.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.*
import com.app.ralaunch.ui.screen.MainRoute
import com.app.ralaunch.ui.screen.RuntimePage
import com.app.ralaunch.utils.runtime.RuntimeManager
import com.app.ralaunch.utils.runtime.RuntimeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun RuntimeScreen(onOpen: (MainRoute.Runtime) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        RuntimeManager.supportedTypes.forEach { type ->
            val current by produceState<String?>(null, type) {
                value = withContext(Dispatchers.IO) {
                    RuntimeManager.getSelectedRuntime(type)?.version ?: Strings.runtime.notInstalled
                }
            }
            SettingsSectionLabel(type.displayName)
            SettingsGroup {
                SettingItem(
                    Icons.Rounded.Tune, Strings.runtime.options,
                    when (type) {
                        RuntimeType.CORECLR -> Strings.runtime.coreClrSummary
                        else -> type.displayName
                    },
                    onClick = { onOpen(MainRoute.Runtime(type, RuntimePage.Options)) },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }
                )
                SettingItem(
                    Icons.Rounded.Storage, Strings.runtime.versions, Strings.runtime.currentVersion,
                    value = current,
                    onClick = { onOpen(MainRoute.Runtime(type, RuntimePage.Versions)) },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }
                )
            }
        }
    }
}

@Composable
internal fun RuntimeOptionsScreen(type: RuntimeType, onBack: () -> Unit) {
    Pane("${type.displayName} · ${Strings.runtime.options}", onBack = onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            when (type) {
                RuntimeType.CORECLR -> CoreClrOptions()
                else -> Text(Strings.runtime.unsupported(type.displayName))
            }
        }
    }
}

@Composable
private fun CoreClrOptions() {
    val settings by AppConfig.state.collectAsStateWithLifecycle()
    val advanced = Strings.settings.advanced
    val compat = settings.coreClrXiaomiCompatEnabled
    val tiered = !compat && settings.tieredCompilation
    SettingsSectionLabel("GC")
    SettingsGroup {
        Toggle(Icons.Rounded.Storage, advanced.serverGc, advanced.serverGcDesc, settings.serverGC) {
            AppConfig.s.serverGC = it
        }
        if (settings.serverGC) {
            // CoreCLR reads numeric environment variables in hexadecimal.
            val counts = (0..Runtime.getRuntime().availableProcessors()).toList()
            ChoiceItem(
                Icons.Rounded.Memory, Strings.runtime.heaps, Strings.runtime.heapsDesc,
                value = settings.gcHeapCount.toIntOrNull(16)?.toString() ?: Strings.auto,
                options = counts, label = { if (it == 0) Strings.auto else it.toString() },
                onSelect = { AppConfig.s.gcHeapCount = if (it == 0) "auto" else it.toString(16) }
            )
        }
        Toggle(Icons.Rounded.Sync, advanced.concurrentGc, advanced.concurrentGcDesc,
            !compat && settings.concurrentGC, enabled = !compat) { AppConfig.s.concurrentGC = it }
        Toggle(Icons.Rounded.Memory, Strings.runtime.retain, Strings.runtime.retainDesc, settings.retainVM) {
            AppConfig.s.retainVM = it
        }
    }
    Spacer(Modifier.height(20.dp))
    SettingsSectionLabel("JIT")
    SettingsGroup {
        Toggle(Icons.Rounded.Speed, advanced.tieredCompilation, advanced.tieredCompilationDesc,
            tiered, enabled = !compat) { AppConfig.s.tieredCompilation = it }
        Toggle(Icons.Rounded.Bolt, "Quick JIT", Strings.runtime.quickDesc,
            tiered && settings.quickJIT, enabled = tiered) { AppConfig.s.quickJIT = it }
    }
    Spacer(Modifier.height(20.dp))
    SettingsSectionLabel(Strings.runtime.compatibility)
    SettingsGroup {
        Toggle(Icons.Rounded.PhoneAndroid, advanced.coreclrCompat, advanced.coreclrCompatDesc, compat) {
            AppConfig.s.coreClrXiaomiCompatEnabled = it
        }
    }
}

@Composable
private fun SettingsGroupScope.Toggle(
    icon: ImageVector, title: String, description: String, checked: Boolean,
    enabled: Boolean = true, onChange: (Boolean) -> Unit
) {
    SettingItem(icon, title, description, enabled, onClick = { onChange(!checked) },
        trailingContent = { Switch(checked, onChange, enabled = enabled) })
}
