package com.app.ralaunch.utils

import com.app.ralaunch.strings.StringsResource.Strings
import android.content.Context
import android.content.SharedPreferences
import com.app.ralaunch.MainActivity
import com.app.ralaunch.utils.extractor.ArchiveSource
import com.app.ralaunch.utils.extractor.AssetExtractor
import com.app.ralaunch.config.AppConstants
import com.app.ralaunch.utils.runtime.RuntimeManager
import com.app.ralaunch.utils.runtime.RuntimeType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import androidx.core.content.edit
import kotlin.time.Duration.Companion.milliseconds

/*******************************************************************************
 * RotatingArtLauncher - AssetsManager
 *
 * This file is part of the RotatingArtLauncher project.
 *
 * Copyright (C) 2026 RotatingArtLauncher Contributors
 *
 * Created by: eternalfuture-e38299 (2026/7/31)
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

/**
 * Asset Manager - Responsible for runtime component installation and management
 */
object AssetsManager {

    // ====== State Definitions ======

    /**
     * Component state
     */
    data class ComponentState(
        val name: String,
        val description: String,
        val fileName: String,
        val runtimeType: RuntimeType,
        val needsExtraction: Boolean = true,
        val isInstalled: Boolean = false,
        val progress: Int = 0,
        val status: String = ""
    )

    /**
     * Installation state
     */
    data class InstallState(
        val isExtracting: Boolean = false,
        val isComplete: Boolean = false,
        val overallProgress: Int = 0,
        val statusMessage: String = "",
        val errorMessage: String? = null,
        val components: List<ComponentState> = emptyList(),
        val isCancelled: Boolean = false
    )

    // ====== State Flow ======

    private val _state = MutableStateFlow(InstallState())
    val state: StateFlow<InstallState> = _state.asStateFlow()

    private var installationJob: kotlinx.coroutines.Job? = null

    // ====== Initialization ======

    private fun getInitialComponents() = listOf(
        ComponentState(
            name = Strings.settings.game.dotnetRuntime,
            description = Strings.initialization.componentDotnetDesc,
            fileName = "dotnet.zip",
            runtimeType = RuntimeType.CORECLR
        )
    )

    // ====== Public Methods ======

    /**
     * Initialize state
     */
    fun init() {
        _state.update { current ->
            current.copy(
                components = getInitialComponents(),
                isExtracting = false,
                isComplete = false,
                overallProgress = 0,
                statusMessage = Strings.initialization.ready,
                errorMessage = null,
                isCancelled = false
            )
        }
    }

    /**
     * Start installation
     */
    fun startInstallation(
        context: Context,
        prefs: SharedPreferences,
        onComplete: () -> Unit = {}
    ) {
        // Prevent duplicate installation
        if (_state.value.isExtracting || _state.value.isComplete) return

        // Check permissions
        if (!MainActivity.hasStoragePermission) {
            _state.update { it.copy(errorMessage = Strings.initialization.storageRequired) }
            return
        }

        // Reset state
        _state.update { current ->
            current.copy(
                components = getInitialComponents(),
                overallProgress = 0,
                statusMessage = Strings.installer.starting,
                errorMessage = null,
                isCancelled = false,
                isExtracting = true,
                isComplete = false
            )
        }

        installationJob = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            performInstallation(context, prefs, onComplete)
        }
    }

    /**
     * Cancel installation
     */
    fun cancelInstallation() {
        if (!_state.value.isExtracting || _state.value.isComplete) return

        _state.update { it.copy(isCancelled = true) }
        installationJob?.cancel()
        installationJob = null

        _state.update {
            it.copy(
                isExtracting = false,
                statusMessage = Strings.installer.cancelled
            )
        }
    }

    /**
     * Reset all states
     */
    fun reset(prefs: SharedPreferences) {
        if (_state.value.isExtracting) {
            cancelInstallation()
        }

        _state.update { current ->
            current.copy(
                components = getInitialComponents(),
                overallProgress = 0,
                isComplete = false,
                isExtracting = false,
                statusMessage = Strings.initialization.reset,
                errorMessage = null,
                isCancelled = false
            )
        }

        prefs.edit { putBoolean(AppConstants.InitKeys.COMPONENTS_EXTRACTED, false) }
    }

    // ====== Internal Methods ======

    private suspend fun performInstallation(
        context: Context,
        prefs: SharedPreferences,
        onComplete: () -> Unit
    ) {
        try {
            // Check permissions again
            if (!MainActivity.hasStoragePermission) {
                throw SecurityException(Strings.initialization.storageRequired)
            }

            val components = _state.value.components

            components.forEachIndexed { index, component ->
                // Check if cancelled
                if (_state.value.isCancelled) {
                    throw CancellationException(Strings.installer.cancelled)
                }

                if (!component.needsExtraction) {
                    updateComponent(index, 100, true, Strings.initialization.noExtractionNeeded)
                    return@forEachIndexed
                }

                updateComponent(index, 10, false, Strings.initialization.preparingFile)

                val tempFile = File(context.cacheDir, "temp_${component.fileName}")
                try {
                    AssetExtractor.copyAssetToFile(context, component.fileName, tempFile.toPath())
                    if (_state.value.isCancelled) throw CancellationException(Strings.installer.cancelled)
                    updateComponent(index, 30, false, Strings.initialization.extracting)
                    val version = RuntimeManager.installBundled(component.runtimeType, ArchiveSource.of(tempFile.toPath())) { files ->
                        if (_state.value.isCancelled) throw CancellationException(Strings.installer.cancelled)
                        if (files % 10 == 0) {
                            val progress = 40 + minOf(files / 10, 50)
                            updateComponent(index, progress, false, Strings.initialization.extractingFiles(files))
                        }
                    }
                    RuntimeManager.setSelectedRuntimeVersion(component.runtimeType, version)
                } finally {
                    tempFile.delete()
                }

                updateComponent(index, 100, true, Strings.initialization.complete)
                prefs.edit { putBoolean(AppConstants.InitKeys.COMPONENTS_EXTRACTED, true)}
            }

            // Installation complete
            withContext(Dispatchers.Main) {
                _state.update {
                    it.copy(
                        isExtracting = false,
                        isComplete = true,
                        statusMessage = Strings.initialization.installed,
                        overallProgress = 100
                    )
                }

                // Delay before navigation
                kotlinx.coroutines.delay(1500.milliseconds)
                onComplete()
            }

        } catch (_: CancellationException) {
            withContext(Dispatchers.Main) {
                _state.update {
                    it.copy(
                        isExtracting = false,
                        isCancelled = false,
                        statusMessage = Strings.installer.cancelled
                    )
                }
            }
        } catch (_: SecurityException) {
            withContext(Dispatchers.Main) {
                _state.update {
                    it.copy(
                        isExtracting = false,
                        errorMessage = "${Strings.initialization.storageRequired}\n${Strings.initialization.grantPermission}",
                        statusMessage = Strings.initialization.permissionDenied
                    )
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Installation failed")
            withContext(Dispatchers.Main) {
                _state.update {
                    it.copy(
                        isExtracting = false,
                        errorMessage = e.message ?: Strings.initialization.retry,
                        statusMessage = Strings.installer.failed
                    )
                }
            }
        } finally {
            withContext(Dispatchers.Main) {
                _state.update { it.copy(isExtracting = false) }
                installationJob = null
            }
        }
    }

    private fun updateComponent(index: Int, progress: Int, installed: Boolean, status: String) {
        if (_state.value.isCancelled) return

        _state.update { current ->
            val updatedComponents = current.components.toMutableList()
            if (index in updatedComponents.indices) {
                updatedComponents[index] = updatedComponents[index].copy(
                    progress = progress,
                    isInstalled = installed,
                    status = status
                )
            }

            val total = if (updatedComponents.isNotEmpty()) {
                updatedComponents.sumOf { it.progress.coerceIn(0, 100) } / updatedComponents.size
            } else 0

            current.copy(
                components = updatedComponents,
                overallProgress = total,
                statusMessage = status
            )
        }
    }
}
