package com.app.ralaunch.ui.screen.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.provider.RaLaunchFileProvider
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.ui.component.SettingsSectionLabel

import com.app.ralaunch.ui.component.SettingsGroup
import com.app.ralaunch.ui.component.Switch
import com.app.ralaunch.utils.logging.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream

/*******************************************************************************
 * RotatingArtLauncher - DeveloperScreen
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


private fun AppLogger.LogLevel.displayName(): String = when (this) {
    AppLogger.LogLevel.VERBOSE -> Strings.settings.advanced.logVerbose
    AppLogger.LogLevel.DEBUG -> Strings.settings.advanced.debug
    AppLogger.LogLevel.INFO -> Strings.settings.advanced.logInfo
    AppLogger.LogLevel.WARN -> Strings.settings.advanced.logWarn
    AppLogger.LogLevel.ERROR -> Strings.settings.advanced.logError
    AppLogger.LogLevel.ASSERT -> Strings.settings.advanced.logAssert
    AppLogger.LogLevel.NONE -> Strings.settings.advanced.logNone
}

@Composable
fun AdvancedScreen() {
    val context = LocalContext.current
    var sharingLogs by remember { mutableStateOf(false) }
    var killUI by remember { mutableStateOf(false) }
    val settings by AppConfig.state.collectAsStateWithLifecycle()
    val logSizeEnabled = settings.logFileEnabled || settings.captureLogcat
    val canReadSystemLogs = context.checkSelfPermission(Manifest.permission.READ_LOGS) == PackageManager.PERMISSION_GRANTED
    val logLevel = settings.logLevel
    val logFileMaxSizeMb = settings.logFileMaxSizeMb

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val saveLogLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val exported = withContext(Dispatchers.IO) {
                        val zipFile = exportLogsToZip(context) ?: return@withContext false
                        try {
                            checkNotNull(context.contentResolver.openOutputStream(uri)).use { output ->
                                zipFile.inputStream().use { it.copyTo(output) }
                            }
                            true
                        } finally {
                            zipFile.delete()
                        }
                    }
                    if (exported) {
                        snackbarHostState.showSnackbar(
                            message = Strings.settings.advanced.logsExported,
                            duration = SnackbarDuration.Short
                        )
                    } else {
                        snackbarHostState.showSnackbar(
                            message = Strings.settings.advanced.noLogFiles,
                            duration = SnackbarDuration.Short
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    snackbarHostState.showSnackbar(
                        message = Strings.settings.advanced.exportFailed(
                            e.message ?: Strings.settings.launcher.unknownError
                        ),
                        duration = SnackbarDuration.Short
                    )
                }
            }
        }
    }


    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
        ) {
            SettingsSectionLabel(Strings.settings.advanced.logs)

            SettingsGroup {
                SettingItem(
                    icon = Icons.Rounded.Description,
                    title = Strings.settings.advanced.enableLogFile,
                    description = Strings.settings.advanced.enableLogFileDesc,
                    trailingContent = {
                        Switch(
                            checked = settings.logFileEnabled,
                            onCheckedChange = {
                                AppConfig.s.logFileEnabled = it
                                AppLogger.updateLoggingConfig()
                            }
                        )
                    }
                )

                SettingItem(
                    icon = Icons.Rounded.Description,
                    title = Strings.settings.advanced.captureLogcat,
                    description = if (canReadSystemLogs) Strings.settings.advanced.captureLogcatDesc
                        else Strings.settings.advanced.captureLogcatRestricted,
                    trailingContent = {
                        Switch(
                            checked = settings.captureLogcat,
                            onCheckedChange = {
                                AppConfig.s.captureLogcat = it
                                AppLogger.updateLoggingConfig()
                            }
                        )
                    }
                )

                ChoiceItem(
                    icon = Icons.Rounded.Visibility,
                    title = Strings.settings.advanced.logLevel,
                    description = Strings.settings.advanced.logLevelDesc,
                    value = AppLogger.LogLevel.fromName(logLevel).displayName(),
                    options = AppLogger.LogLevel.entries,
                    label = { it.displayName() },
                    onSelect = {
                        AppConfig.s.logLevel = it.name
                        AppLogger.updateLoggingConfig()
                    }
                )

                SettingItem(
                    icon = Icons.Rounded.Storage,
                    title = Strings.settings.advanced.logMaxSize,
                    description = Strings.settings.advanced.logMaxSizeDesc(logFileMaxSizeMb),
                    enabled = logSizeEnabled,
                    value = "${logFileMaxSizeMb}MB",
                    belowContent = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Slider(
                                    enabled = logSizeEnabled,
                                    value = logFileMaxSizeMb.toFloat(),
                                    onValueChange = { newValue ->
                                        // 拖动期间仅更新内存态，松手才落盘
                                        AppConfig.c.logFileMaxSizeMb = newValue.toInt()
                                    },
                                    onValueChangeFinished = {
                                        AppConfig.s.logFileMaxSizeMb = AppConfig.c.logFileMaxSizeMb
                                        AppLogger.updateLoggingConfig()
                                    },
                                    valueRange = AppLogger.LOG_FILE_MIN_SIZE_MB.toFloat()..AppLogger.LOG_FILE_MAX_SIZE_MB.toFloat(),
                                    steps = AppLogger.LOG_FILE_MAX_SIZE_MB,
                                    modifier = Modifier.weight(2f)
                                )
                            }
                        }
                    }
                )


                SettingItem(
                    icon = Icons.Rounded.Download,
                    title = Strings.settings.advanced.exportLogs,
                    description = Strings.settings.advanced.exportLogsDesc,
                    onClick = {
                        saveLogLauncher.launch(logArchiveName())
                    }
                )

                SettingItem(
                    icon = Icons.Rounded.Share,
                    title = Strings.settings.advanced.shareLogs,
                    description = Strings.settings.advanced.shareLogsDesc,
                    enabled = !sharingLogs,
                    onClick = {
                        scope.launch {
                            sharingLogs = true
                            try {
                                val zip = withContext(Dispatchers.IO) { exportLogsToZip(context) }
                                if (zip == null) {
                                    snackbarHostState.showSnackbar(Strings.settings.advanced.noLogFiles)
                                } else {
                                    shareLogs(context, zip)
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                snackbarHostState.showSnackbar(
                                    Strings.crash.shareFailed(e.message ?: Strings.settings.launcher.unknownError)
                                )
                            } finally {
                                sharingLogs = false
                            }
                        }
                    }
                )

                SettingItem(
                    icon = Icons.Rounded.Delete,
                    title = Strings.settings.advanced.clearLogs,
                    description = Strings.settings.advanced.clearLogsDesc,
                    onClick = {
                        scope.launch {
                            AppLogger.clearLogs()
                            snackbarHostState.showSnackbar(
                                message = Strings.settings.advanced.logsCleared,
                                duration = SnackbarDuration.Long
                            )
                        }
                    })
            }

            Spacer(modifier = Modifier.height(20.dp))

            SettingsSectionLabel(Strings.settings.advanced.debug)

            SettingsGroup {
                SettingItem(
                    icon = Icons.Rounded.ClearAll,
                    title = Strings.settings.advanced.killUi,
                    description = Strings.settings.advanced.killUiDesc, trailingContent = {
                        Switch(
                            checked = killUI,
                            onCheckedChange = { killUI = it }
                        )
                    })
            }

            Spacer(modifier = Modifier.height(20.dp))

            SettingsSectionLabel(Strings.settings.advanced.dotnet)

            SettingsGroup {
                SettingItem(
                    icon = Icons.Rounded.Storage,
                    title = Strings.settings.advanced.serverGc,
                    description = Strings.settings.advanced.serverGcDesc,
                    trailingContent = {
                        Switch(
                            checked = true,
                            onCheckedChange = {}
                        )
                    }
                )

                SettingItem(
                    icon = Icons.Rounded.Sync,
                    title = Strings.settings.advanced.concurrentGc,
                    description = Strings.settings.advanced.concurrentGcDesc,
                    trailingContent = {
                        Switch(
                            checked = true,
                            onCheckedChange = {}
                        )
                    }
                )

                SettingItem(
                    icon = Icons.Rounded.Speed,
                    title = Strings.settings.advanced.tieredCompilation,
                    description = Strings.settings.advanced.tieredCompilationDesc, trailingContent = {
                        Switch(
                            checked = true,
                            onCheckedChange = {}
                        )
                    })
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

private fun logArchiveName() = "logs-${LocalDate.now()}_${Random.nextInt(100_000, 1_000_000)}.zip"

private fun shareLogs(context: Context, zip: File) {
    val uri = FileProvider.getUriForFile(context, RaLaunchFileProvider.AUTHORITY, zip, logArchiveName())
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/zip"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, Strings.settings.advanced.shareLogs))
}

private fun exportLogsToZip(context: Context): File? {
    val logFiles = AppLogger.getLogFiles()

    if (logFiles.isEmpty()) {
        Timber.w("No log files found")
        return null
    }

    // 接收应用可能稍后才读取附件，下一次打包时再清理过期文件。
    val directory = File(context.cacheDir, "log-archives").apply { mkdirs() }
    val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
    directory.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
    val zipFile = File.createTempFile("logs_", ".zip", directory)

    ZipArchiveOutputStream(FileOutputStream(zipFile)).use { zos ->
        logFiles.forEach { file ->
            zos.putArchiveEntry(ZipArchiveEntry(file.name))
            file.inputStream().use { input ->
                input.copyTo(zos)
            }
            zos.closeArchiveEntry()
        }
    }

    Timber.i("Exported ${logFiles.size} logs to ${zipFile.absolutePath}")
    return zipFile
}
