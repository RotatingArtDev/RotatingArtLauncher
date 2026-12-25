package com.app.ralaunch.feature.init.vm

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.extractor.ArchiveExtractor
import com.app.ralaunch.utils.extractor.AssetExtractor
import com.app.ralaunch.core.platform.AppConstants
import com.app.ralaunch.feature.init.model.ComponentState
import com.app.ralaunch.feature.init.model.InitStep
import com.app.ralaunch.feature.init.model.InitUiState
import com.app.ralaunch.utils.runtime.RuntimeManager
import com.app.ralaunch.utils.runtime.RuntimeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import kotlin.io.path.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.moveTo

sealed class InitializationEffect {
    data class OpenUrl(val url: String) : InitializationEffect()
}

class InitializationViewModel(
    private val appContext: Context,
    private val prefs: SharedPreferences
) : ViewModel() {
    private val _uiState = MutableStateFlow(InitUiState())
    val uiState: StateFlow<InitUiState> = _uiState.asStateFlow()

    private val _effect = MutableSharedFlow<InitializationEffect>()
    val effect: SharedFlow<InitializationEffect> = _effect.asSharedFlow()

    val appVersionName: String = runCatching {
        @Suppress("DEPRECATION")
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName.orEmpty()
    }.getOrDefault("").ifBlank { Strings.crash.unknown }

    init {
        _uiState.value = InitUiState(
            step = if (prefs.getBoolean(AppConstants.InitKeys.LEGAL_AGREED, false)) {
                InitStep.PERMISSION
            } else {
                InitStep.LEGAL
            },
            components = listOf(
                ComponentState(
                    name = "dotnet",
                    description = Strings.initialization.componentDotnetDesc,
                    fileName = "dotnet.tar.xz",
                    needsExtraction = true
                )
            )
        )
    }

    fun markPermissions(hasPermissions: Boolean) {
        _uiState.update {
            it.copy(
                hasPermissions = hasPermissions,
                step = if (it.step == InitStep.LEGAL) it.step else if (hasPermissions) InitStep.EXTRACTION else InitStep.PERMISSION
            )
        }
        if (hasPermissions) {
            prefs.edit().putBoolean(AppConstants.InitKeys.PERMISSIONS_GRANTED, true).apply()
        }
    }

    fun acceptLegal() {
        prefs.edit().putBoolean(AppConstants.InitKeys.LEGAL_AGREED, true).apply()
        _uiState.update { it.copy(step = if (it.hasPermissions) InitStep.EXTRACTION else InitStep.PERMISSION) }
    }

    fun startExtraction() {
        val state = _uiState.value
        if (state.isExtracting || state.isComplete || !state.hasPermissions) return

        _uiState.update {
            it.copy(
                isExtracting = true,
                statusMessage = Strings.initialization.preparingFile,
                error = null,
                step = InitStep.EXTRACTION
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                extractAll(_uiState.value.components)
                prefs.edit().putBoolean(AppConstants.InitKeys.COMPONENTS_EXTRACTED, true).apply()
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        isComplete = true,
                        overallProgress = 100,
                        statusMessage = Strings.initialization.complete
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        error = e.message ?: Strings.defaultError
                    )
                }
            }
        }
    }

    fun openOfficialDownloadPage() {
        viewModelScope.launch {
            _effect.emit(
                InitializationEffect.OpenUrl("https://github.com/FireworkSky/RotatingartLauncher")
            )
        }
    }

    @OptIn(ExperimentalPathApi::class)
    private suspend fun extractAll(components: List<ComponentState>) {
        components.forEachIndexed { index, component ->
            if (!component.needsExtraction) {
                updateComponent(index, 100, true, Strings.initialization.noExtractionNeeded)
                return@forEachIndexed
            }

            updateComponent(index, 10, false, Strings.initialization.preparingFile)

            val tempFile = File(appContext.cacheDir, "temp_${component.fileName}")
            AssetExtractor.copyAssetToFile(appContext, component.fileName, tempFile.toPath())

            updateComponent(index, 30, false, Strings.initialization.extracting)

            val runtimeType = RuntimeType.fromDirName(component.name)
                ?: error("Unsupported runtime component: ${component.name}")
            val stagingRootDir = Path(appContext.cacheDir.absolutePath, "runtime-staging")
            val stagingDir = stagingRootDir.resolve(component.name)
            if (stagingDir.exists()) {
                stagingDir.deleteRecursively()
            }
            stagingDir.createDirectories()

            when (val result = ArchiveExtractor.builder()
                .from(tempFile.toPath())
                .to(stagingDir)
                .callback { event ->
                    if (event is ArchiveExtractor.Event.Progress &&
                        event.progress < 1f &&
                        event.processedEntries % 10 == 0
                    ) {
                        val files = event.processedEntries
                        updateComponent(
                            index,
                            40 + minOf(files / 10, 50),
                            false,
                            Strings.initialization.extractingFiles(files)
                        )
                    }
                }
                .build()
                .extract()) {
                is ArchiveExtractor.Result.Success -> Unit
                is ArchiveExtractor.Result.Failure -> throw result.cause
            }

            val runtimeVersion = RuntimeManager.detectVersion(runtimeType, stagingDir)
                ?: throw IllegalStateException(Strings.initialization.versionMissing(component.name))

            val installDir = RuntimeManager.getRuntimeInstallPath(runtimeType, runtimeVersion)
            val runtimeTypeDir = RuntimeManager.getRuntimeTypeRootPath(runtimeType)
            runtimeTypeDir.createDirectories()
            if (installDir.exists()) {
                installDir.deleteRecursively()
            }
            stagingDir.moveTo(installDir)
            RuntimeManager.setSelectedRuntimeVersion(runtimeType, runtimeVersion)

            tempFile.delete()
            updateComponent(index, 100, true, Strings.initialization.complete)
        }
    }

    private fun updateComponent(index: Int, progress: Int, installed: Boolean, status: String) {
        _uiState.update { state ->
            val nextComponents = state.components.toMutableList()
            if (index in nextComponents.indices) {
                nextComponents[index] = nextComponents[index].copy(
                    progress = progress,
                    isInstalled = installed,
                    status = status
                )
            }
            val overall = if (nextComponents.isNotEmpty()) {
                nextComponents.sumOf { it.progress.coerceIn(0, 100) } / nextComponents.size
            } else {
                0
            }
            state.copy(
                components = nextComponents,
                overallProgress = overall,
                statusMessage = status
            )
        }
    }
}
