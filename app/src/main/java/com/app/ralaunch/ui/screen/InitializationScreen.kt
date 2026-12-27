package com.app.ralaunch.ui.screen

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.app.ralaunch.BuildConfig
import com.app.ralaunch.MainActivity
import com.app.ralaunch.R
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.Pane
import com.app.ralaunch.utils.AssetsManager
import kotlin.time.Duration.Companion.milliseconds

/*******************************************************************************
 * RotatingArtLauncher - InitializationScreen
 *
 * This file is part of the RotatingArtLauncher project.
 *
 * Copyright (C) 2026 RotatingArtLauncher Contributors
 *
 * Created by: eternalfuture-e38299 (2026/7/4)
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

@SuppressLint("InlinedApi", "UseKtx")
@Composable
fun InitializationScreen(
    appContext: android.content.Context,
    prefs: android.content.SharedPreferences,
    onNavigateToMain: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = LocalActivity.current

    // ====== 从 AssetsManager 获取状态 ======
    val installState by AssetsManager.state.collectAsState()
    val hasPermissions by remember { derivedStateOf { MainActivity.hasStoragePermission } }

    // ====== 页面状态 ======
    var currentPage by rememberSaveable { mutableStateOf(InitPage.LEGAL) }

    // ====== 初始化 ======
    LaunchedEffect(Unit) {
        AssetsManager.init()
    }

    // ====== 监听安装完成 ======
    LaunchedEffect(installState.isComplete) {
        if (installState.isComplete) {
            kotlinx.coroutines.delay(1000.milliseconds)
            onNavigateToMain()
        }
    }

    // ====== 权限请求 ======
    // 权限弹窗关闭后由 MainActivity.onResume 重新检查权限。
    val legacyStorageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }
    fun requestManageStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                intent.data = "package:${context.packageName}".toUri()
                context.startActivity(intent)
            } catch (_: Exception) {
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    context.startActivity(intent)
                } catch (_: Exception) {
                    // 忽略
                }
            }
        } else {
            legacyStorageLauncher.launch(arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ))
        }
    }

    // ====== UI ======
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column {
            AnimatedContent(
                targetState = currentPage,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "page_transition"
            ) { page ->
                when (page) {
                    InitPage.LEGAL -> LegalPage(
                        onAccept = {
                            currentPage = InitPage.SETUP
                        },
                        onDecline = { activity?.finish() },
                        onOpenOfficialDownload = {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW,
                                        "https://github.com/FireworkSky/RotatingartLauncher".toUri())
                                )
                            } catch (_: Exception) {
                                // 忽略
                            }
                        }
                    )
                    InitPage.SETUP -> SetupPage(
                        installState = installState,
                        hasPermissions = hasPermissions,
                        onRequestPermissions = { requestManageStoragePermission() },
                        onStartInstallation = {
                            AssetsManager.startInstallation(
                                context = appContext,
                                prefs = prefs,
                                onComplete = onNavigateToMain
                            )
                        },
                        onCancelInstallation = { AssetsManager.cancelInstallation() },
                        onReset = { AssetsManager.reset(prefs) }
                    )
                }
            }
        }
    }
}

// ============================================================
// 枚举和数据类
// ============================================================

enum class InitPage { LEGAL, SETUP }

// ============================================================
// UI 组件 - LegalPage
// ============================================================

@Composable
private fun LegalPage(
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onOpenOfficialDownload: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(16.dp))
        Icon(
            painter = painterResource(R.drawable.ic_init_logo),
            contentDescription = Strings.initialization.logo,
            modifier = Modifier.size(76.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = Strings.appName,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            text = Strings.initialization.appVersion(BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.largeIncreased,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = Strings.initialization.agreementTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = Strings.initialization.agreementBody(Strings.appName, Strings.initialization.accept),
                    style = MaterialTheme.typography.bodyMedium
                )
                TextButton(onClick = onOpenOfficialDownload) {
                    Text(Strings.initialization.visitRepository)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = onAccept, modifier = Modifier.fillMaxWidth()) {
            Text(Strings.initialization.accept)
        }
        OutlinedButton(onClick = onDecline, modifier = Modifier.fillMaxWidth()) {
            Text(Strings.initialization.exit)
        }
    }
}

// ============================================================
// UI 组件 - SetupPage
// ============================================================

@Composable
private fun SetupPage(
    installState: AssetsManager.InstallState,
    hasPermissions: Boolean,
    onRequestPermissions: () -> Unit,
    onStartInstallation: () -> Unit,
    onCancelInstallation: () -> Unit,
    onReset: () -> Unit
) {
    Pane(Strings.initialization.installTitle) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.largeIncreased,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!hasPermissions && !installState.isComplete && !installState.isExtracting) {
                        PermissionHint()
                    } else {
                        Text(
                            text = when {
                                installState.isComplete -> Strings.installer.complete
                                installState.isExtracting -> Strings.settings.launcher.installing
                                else -> Strings.initialization.installHint
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${installState.overallProgress}%",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { installState.overallProgress / 100f },
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                        )
                        Text(
                            text = installState.statusMessage.ifBlank { Strings.initialization.ready },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 错误信息
                    installState.errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
                        ErrorCard(error = error)
                    }

                    // 按钮组
                    ActionButtons(
                        hasPermissions = hasPermissions,
                        isExtracting = installState.isExtracting,
                        isComplete = installState.isComplete,
                        onRequestPermissions = onRequestPermissions,
                        onStartInstallation = onStartInstallation,
                        onCancelInstallation = onCancelInstallation,
                        onReset = onReset
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            ComponentListCard(installState.components, installState.isComplete)
        }
    }
}

// ============================================================
// 子组件
// ============================================================

@Composable
private fun ErrorCard(error: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer
    ) {
        Text(
            text = error,
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun PermissionHint() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = Strings.initialization.storageRequired,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = Strings.initialization.permissionExplanation,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun ActionButtons(
    hasPermissions: Boolean,
    isExtracting: Boolean,
    isComplete: Boolean,
    onRequestPermissions: () -> Unit,
    onStartInstallation: () -> Unit,
    onCancelInstallation: () -> Unit,
    onReset: () -> Unit
) {
    when {
        !hasPermissions && !isComplete && !isExtracting -> {
            Button(
                onClick = onRequestPermissions,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    painter = painterResource(android.R.drawable.ic_menu_manage),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(Strings.initialization.grantFileAccess)
            }
        }
        isExtracting -> {
            OutlinedButton(
                onClick = onCancelInstallation,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Icon(
                    painter = painterResource(android.R.drawable.ic_menu_close_clear_cancel),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(Strings.initialization.cancelInstall)
            }
        }
        isComplete -> {
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    painter = painterResource(android.R.drawable.ic_menu_revert),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(Strings.initialization.reinstall)
            }
        }
        else -> {
            Button(
                onClick = onStartInstallation,
                enabled = hasPermissions && !isExtracting && !isComplete,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    painter = painterResource(android.R.drawable.ic_menu_save),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(Strings.initialization.startInstall)
            }
        }
    }
}

@Composable
private fun ComponentListCard(
    components: List<AssetsManager.ComponentState>,
    isComplete: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.largeIncreased,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Strings.initialization.components,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${components.count { it.isInstalled }}/${components.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isComplete) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (components.isEmpty()) {
                Text(
                    text = Strings.initialization.empty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                components.forEach { component ->
                    HorizontalDivider()
                    ComponentItem(component)
                }
            }
        }
    }
}

@Composable
private fun ComponentItem(component: AssetsManager.ComponentState) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = component.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            when {
                component.isInstalled -> Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = Strings.initialization.componentInstalled,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                component.progress > 0 -> Text(
                    "${component.progress}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Text(
            text = component.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (component.status.isNotBlank()) {
            Text(
                text = component.status,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LinearProgressIndicator(
            progress = {
                if (component.isInstalled) 1f else component.progress / 100f
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp),
            color = if (component.isInstalled)
                MaterialTheme.colorScheme.primary
            else
                MaterialTheme.colorScheme.secondary
        )
    }
}
