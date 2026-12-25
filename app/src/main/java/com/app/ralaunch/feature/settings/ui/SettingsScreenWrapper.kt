package com.app.ralaunch.feature.settings.ui

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.strings.StringsResource
import com.app.ralaunch.core.ui.dialog.defaultLanguages
import com.app.ralaunch.core.common.util.AssetIntegrityChecker
import com.app.ralaunch.core.common.util.LocaleManager
import com.app.ralaunch.core.config.AppConfig
import com.app.ralaunch.core.logging.LogFilePolicy
import com.app.ralaunch.core.model.AppInfo
import com.app.ralaunch.core.model.AppSettings
import com.app.ralaunch.core.navigation.NavState
import com.app.ralaunch.core.navigation.navigateToLogViewer
import com.app.ralaunch.utils.RendererManager
import com.app.ralaunch.core.ui.dialog.RuntimeSelectDialog
import com.app.ralaunch.core.ui.dialog.LanguageSelectDialog
import com.app.ralaunch.core.ui.dialog.LicenseDialog
import com.app.ralaunch.core.ui.dialog.RendererSelectDialog
import com.app.ralaunch.core.ui.dialog.ThemeColorSelectDialog
import com.app.ralaunch.core.model.BackgroundType
import com.app.ralaunch.core.model.FpsLimit
import com.app.ralaunch.core.model.QualityLevel
import com.app.ralaunch.core.model.ThemeMode
import com.app.ralaunch.core.theme.AppThemeState
import com.app.ralaunch.feature.settings.ui.ClickableSettingItem
import com.app.ralaunch.feature.settings.ui.SettingsCategory
import com.app.ralaunch.feature.settings.ui.SettingsDivider
import com.app.ralaunch.feature.settings.ui.SettingsScreenContent
import com.app.ralaunch.feature.settings.ui.SettingsSection
import com.app.ralaunch.feature.settings.ui.SliderSettingItem
import com.app.ralaunch.feature.settings.ui.SwitchSettingItem
import com.app.ralaunch.utils.runtime.RuntimeManager
import com.app.ralaunch.utils.runtime.RuntimeType
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreenWrapper(
    navState: NavState,
    onCheckLauncherUpdate: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity ?: return
    var currentCategory by rememberSaveable { mutableStateOf(SettingsCategory.APPEARANCE) }
    val assetStatusSummaryState = remember { mutableStateOf("") }
    var installedDotNetRuntimeVersions by remember { mutableStateOf(emptyList<String>()) }

    LaunchedEffect(Unit) {
        assetStatusSummaryState.value = AssetIntegrityChecker.getStatusSummary()
    }

    LaunchedEffect(Unit) {
        installedDotNetRuntimeVersions = withContext(Dispatchers.IO) {
            RuntimeManager.getInstalledVersions(RuntimeType.CORECLR)
        }
    }

    SettingsScreenContent(
        currentCategory = currentCategory,
        onCategoryClick = { currentCategory = it }
    ) { category ->
        when (category) {
            SettingsCategory.APPEARANCE -> AppearanceSettingsPane(
                activity = activity
            )

            SettingsCategory.CONTROLS -> ControlsSettingsPane()

            SettingsCategory.GAME -> GameSettingsPane(
                installedDotNetRuntimeVersions = installedDotNetRuntimeVersions
            )

            SettingsCategory.LAUNCHER -> LauncherSettingsPane(
                navState = navState,
                assetStatusSummaryState = assetStatusSummaryState
            )

            SettingsCategory.DEVELOPER -> DeveloperSettingsPane(
                navState = navState
            )

            SettingsCategory.ABOUT -> AboutSettingsPane(
                onCheckLauncherUpdate = onCheckLauncherUpdate
            )
        }
    }
}

@Composable
private fun SettingsPaneColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content
    )
}

@Composable
private fun languageLabel(languageCode: String): String {
    return defaultLanguages().firstOrNull { it.code == languageCode }?.nativeName ?: languageCode
}

@Composable
private fun themeModeLabel(mode: ThemeMode): String {
    return when (mode) {
        ThemeMode.FOLLOW_SYSTEM -> Strings.settings.system
        ThemeMode.DARK -> Strings.settings.theme.dark
        ThemeMode.LIGHT -> Strings.settings.theme.light
    }
}

@Composable
private fun AppearanceSettingsPane(
    activity: Activity
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeColorDialog by remember { mutableStateOf(false) }
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { selectedUri ->
            scope.launch {
                handleImageSelection(context, selectedUri)
            }
        }
    }
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { selectedUri ->
            scope.launch {
                handleVideoSelection(context, selectedUri)
            }
        }
    }

    val themeMode by AppConfig.flowOf(AppSettings::themeMode).collectAsStateWithLifecycle(ThemeMode.LIGHT)
    val themeColor by AppConfig.flowOf(AppSettings::themeColor).collectAsStateWithLifecycle(0xFF6750A4.toInt())
    val backgroundType by AppConfig.flowOf(AppSettings::backgroundType).collectAsStateWithLifecycle(BackgroundType.DEFAULT)
    val backgroundOpacity by AppConfig.flowOf(AppSettings::backgroundOpacity).collectAsStateWithLifecycle(0)
    val videoPlaybackSpeed by AppConfig.flowOf(AppSettings::videoPlaybackSpeed).collectAsStateWithLifecycle(1.0f)
    val language by AppConfig.flowOf(AppSettings::language).collectAsStateWithLifecycle("auto")

    SettingsPaneColumn {
        SettingsSection(title = Strings.settings.appearance.theme) {
            ClickableSettingItem(
                title = Strings.settings.appearance.themeMode,
                subtitle = Strings.settings.appearance.themeModeDesc,
                value = themeModeLabel(themeMode),
                icon = Icons.Default.DarkMode,
                onClick = {
                    val nextModeIndex = (ThemeMode.entries.indexOf(themeMode) + 1) % ThemeMode.entries.size
                    val nextMode = ThemeMode.entries[nextModeIndex]
                    AppConfig.s.themeMode = nextMode
                    AppThemeState.updateThemeMode(nextMode)
                    recreateActivityForUiRefresh(activity)
                }
            )

            SettingsDivider()

            ClickableSettingItem(
                title = Strings.settings.appearance.themeColor,
                subtitle = Strings.settings.appearance.themeColorDesc,
                icon = Icons.Default.Palette,
                onClick = { showThemeColorDialog = true }
            )
        }

        SettingsSection(title = Strings.settings.appearance.background) {
            ClickableSettingItem(
                title = Strings.settings.appearance.backgroundImage,
                subtitle = if (backgroundType == BackgroundType.IMAGE) {
                    Strings.settings.appearance.backgroundSet
                } else {
                    Strings.settings.appearance.backgroundSelectImage
                },
                icon = Icons.Default.Image,
                onClick = { imagePickerLauncher.launch("image/*") }
            )

            SettingsDivider()

            ClickableSettingItem(
                title = Strings.settings.appearance.backgroundVideo,
                subtitle = if (backgroundType == BackgroundType.VIDEO) {
                    Strings.settings.appearance.backgroundSet
                } else {
                    Strings.settings.appearance.backgroundSelectVideo
                },
                icon = Icons.Default.VideoLibrary,
                onClick = { videoPickerLauncher.launch("video/*") }
            )

            if (backgroundType != BackgroundType.DEFAULT) {
                SettingsDivider()

                SliderSettingItem(
                    title = Strings.settings.appearance.backgroundOpacity,
                    subtitle = Strings.settings.appearance.backgroundOpacityDesc,
                    icon = Icons.Default.Opacity,
                    value = backgroundOpacity.toFloat(),
                    valueRange = BACKGROUND_OPACITY_RANGE,
                    steps = BACKGROUND_OPACITY_STEP_COUNT,
                    valueLabel = "$backgroundOpacity%",
                    onValueChange = {
                        val opacity = it.toInt()
                        // 拖动期间仅更新内存态，松手才落盘
                        AppConfig.c.backgroundOpacity = opacity
                        applyOpacityChange(opacity)
                    },
                    onValueChangeFinished = {
                        AppConfig.s.backgroundOpacity = AppConfig.c.backgroundOpacity
                    }
                )
            }

            if (backgroundType == BackgroundType.VIDEO) {
                SettingsDivider()

                SliderSettingItem(
                    title = Strings.settings.appearance.videoSpeed,
                    subtitle = Strings.settings.appearance.videoSpeedDesc,
                    icon = Icons.Default.Speed,
                    value = videoPlaybackSpeed,
                    valueRange = VIDEO_PLAYBACK_SPEED_RANGE,
                    steps = VIDEO_PLAYBACK_SPEED_STEP_COUNT,
                    valueLabel = String.format(Locale.US, "%.1fx", videoPlaybackSpeed),
                    onValueChange = { speed ->
                        AppConfig.c.videoPlaybackSpeed = speed
                        applyVideoSpeedChange(speed)
                    },
                    onValueChangeFinished = {
                        AppConfig.s.videoPlaybackSpeed = AppConfig.c.videoPlaybackSpeed
                    }
                )
            }

            if (backgroundType != BackgroundType.DEFAULT) {
                SettingsDivider()

                ClickableSettingItem(
                    title = Strings.settings.appearance.restoreBackground,
                    subtitle = Strings.settings.appearance.restoreBackgroundDesc,
                    icon = Icons.Default.Restore,
                    onClick = {
                        restoreDefaultBackground()
                        Toast.makeText(
                            context,
                            Strings.settings.appearance.backgroundRestored,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            }
        }

        SettingsSection(title = Strings.settings.appearance.language) {
            ClickableSettingItem(
                title = Strings.settings.appearance.language,
                subtitle = Strings.settings.appearance.languageDesc,
                value = languageLabel(language),
                icon = Icons.Default.Language,
                onClick = { showLanguageDialog = true }
            )
        }
    }

    if (showLanguageDialog) {
        LanguageSelectDialog(
            currentLanguage = language,
            onSelect = { code ->
                LocaleManager.setLanguage(context, code)
                StringsResource.refreshLanguage()
                showLanguageDialog = false
                recreateActivityForUiRefresh(activity)
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showThemeColorDialog) {
        ThemeColorSelectDialog(
            currentColor = themeColor,
            onSelect = { color ->
                AppConfig.s.themeColor = color
                AppThemeState.updateThemeColor(color)
                showThemeColorDialog = false
            },
            onDismiss = { showThemeColorDialog = false }
        )
    }
}

@Composable
private fun ControlsSettingsPane() {
    val touchMultitouchEnabled by AppConfig.flowOf(AppSettings::touchMultitouchEnabled).collectAsStateWithLifecycle(true)
    val vibrationEnabled by AppConfig.flowOf(AppSettings::vibrationEnabled).collectAsStateWithLifecycle(true)
    val vibrationStrength by AppConfig.flowOf(AppSettings::virtualControllerVibrationIntensity).collectAsStateWithLifecycle(1.0f)
    val virtualControllerAsFirst by AppConfig.flowOf(AppSettings::virtualControllerAsFirst).collectAsStateWithLifecycle(false)

    SettingsPaneColumn {
        SettingsSection(title = Strings.settings.controls.touch) {
            SwitchSettingItem(
                title = Strings.settings.controls.multitouch,
                subtitle = Strings.settings.controls.multitouchDesc,
                icon = Icons.Default.TouchApp,
                checked = touchMultitouchEnabled,
                onCheckedChange = { AppConfig.s.touchMultitouchEnabled = it }
            )
        }

        SettingsSection(title = Strings.settings.controls.vibration) {
            SwitchSettingItem(
                title = Strings.settings.controls.vibrationFeedback,
                subtitle = Strings.settings.controls.vibrationFeedbackDesc,
                icon = Icons.Default.Gamepad,
                checked = vibrationEnabled,
                onCheckedChange = { AppConfig.s.vibrationEnabled = it }
            )

            if (vibrationEnabled) {
                SettingsDivider()

                SliderSettingItem(
                    title = Strings.settings.controls.vibrationIntensity,
                    value = vibrationStrength,
                    valueRange = 0f..1f,
                    valueLabel = "${(vibrationStrength * 100).toInt()}%",
                    icon = Icons.Default.Tune,
                    onValueChange = { AppConfig.c.virtualControllerVibrationIntensity = it },
                    onValueChangeFinished = {
                        AppConfig.s.virtualControllerVibrationIntensity =
                            AppConfig.c.virtualControllerVibrationIntensity
                    }
                )
            }
        }

        SettingsSection(title = Strings.settings.controls.controller) {
            SwitchSettingItem(
                title = Strings.settings.controls.virtualController,
                subtitle = Strings.settings.controls.virtualControllerDesc,
                icon = Icons.Default.Gamepad,
                checked = virtualControllerAsFirst,
                onCheckedChange = { AppConfig.s.virtualControllerAsFirst = it }
            )
        }
    }
}

@Composable
private fun GameSettingsPane(
    installedDotNetRuntimeVersions: List<String>
) {
    val context = LocalContext.current
    var showDotNetRuntimeDialog by remember { mutableStateOf(false) }
    var showRendererDialog by remember { mutableStateOf(false) }
    val availableRenderers = buildRendererOptions()
    val qualityOptions = listOf(
        QualityLevel.HIGH to Strings.settings.game.qualityHigh,
        QualityLevel.MEDIUM to Strings.settings.game.qualityMedium,
        QualityLevel.LOW to Strings.settings.game.qualityLow
    )
    val fpsOptions = listOf(
        FpsLimit.UNLIMITED to Strings.settings.game.fpsUnlimited,
        FpsLimit.FPS_30 to Strings.settings.game.fps30,
        FpsLimit.FPS_45 to Strings.settings.game.fps45,
        FpsLimit.FPS_60 to Strings.settings.game.fps60
    )
    val selectedDotNetRuntimeVersionRaw by AppConfig.flowOf(AppSettings::selectedDotnetRuntimeVersion).collectAsStateWithLifecycle("")
    val selectedDotNetRuntimeVersion = selectedDotNetRuntimeVersionRaw.trim().ifBlank { null }
    val bigCoreAffinityEnabled by AppConfig.flowOf(AppSettings::setThreadAffinityToBigCore).collectAsStateWithLifecycle(false)
    val lowLatencyAudioEnabled by AppConfig.flowOf(AppSettings::sdlAaudioLowLatency).collectAsStateWithLifecycle(false)
    val ralAudioBufferSizeRaw by AppConfig.flowOf(AppSettings::ralAudioBufferSize).collectAsStateWithLifecycle(null)
    val ralAudioBufferSize = normalizeRalAudioBufferSize(ralAudioBufferSizeRaw)
    val rendererTypeRaw by AppConfig.flowOf(AppSettings::fnaRenderer).collectAsStateWithLifecycle("native")
    val rendererType = remember(rendererTypeRaw) { RendererManager.resolve(rendererTypeRaw) }
    val qualityLevelRaw by AppConfig.flowOf(AppSettings::qualityLevel).collectAsStateWithLifecycle(0)
    val qualityLevel = QualityLevel.fromValue(qualityLevelRaw)
    val shaderLowPrecision by AppConfig.flowOf(AppSettings::shaderLowPrecision).collectAsStateWithLifecycle(false)
    val targetFpsRaw by AppConfig.flowOf(AppSettings::targetFps).collectAsStateWithLifecycle(0)
    val targetFps = FpsLimit.fromValue(targetFpsRaw)

    val currentDotNetRuntimeVersion = RuntimeManager.resolveVersion(
        installedDotNetRuntimeVersions, selectedDotNetRuntimeVersion
    )
    val currentFpsName = fpsOptions.find { it.first == targetFps }?.second
        ?: Strings.settings.game.fpsUnlimited

    SettingsPaneColumn {
        SettingsSection(title = Strings.settings.game.performance) {
            SwitchSettingItem(
                title = Strings.settings.game.bigCore,
                subtitle = Strings.settings.game.bigCoreDesc,
                icon = Icons.Default.Memory,
                checked = bigCoreAffinityEnabled,
                onCheckedChange = { AppConfig.s.setThreadAffinityToBigCore = it }
            )

            SettingsDivider()

            SwitchSettingItem(
                title = Strings.settings.game.lowLatency,
                subtitle = Strings.settings.game.lowLatencyDesc,
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                checked = lowLatencyAudioEnabled,
                onCheckedChange = { AppConfig.s.sdlAaudioLowLatency = it }
            )

            SettingsDivider()

            SliderSettingItem(
                title = Strings.settings.game.audioBuffer,
                subtitle = Strings.settings.game.audioBufferDesc,
                icon = Icons.Default.Tune,
                value = audioBufferSizeToSliderPosition(ralAudioBufferSize),
                valueRange = audioBufferSizeSliderRange(),
                steps = audioBufferSizeSliderSteps(),
                valueLabel = ralAudioBufferSize?.toString()
                    ?: Strings.auto,
                onValueChange = {
                    AppConfig.c.ralAudioBufferSize = sliderPositionToAudioBufferSize(it)
                },
                onValueChangeFinished = {
                    AppConfig.s.ralAudioBufferSize = AppConfig.c.ralAudioBufferSize
                }
            )
        }

        SettingsSection(title = Strings.settings.game.runtime) {
            ClickableSettingItem(
                title = Strings.settings.game.dotnetRuntime,
                subtitle = Strings.settings.game.dotnetRuntimeDesc,
                value = currentDotNetRuntimeVersion
                    ?: Strings.runtime.notInstalled,
                icon = Icons.Default.Storage,
                onClick = {
                    if (installedDotNetRuntimeVersions.isNotEmpty()) {
                        showDotNetRuntimeDialog = true
                    }
                }
            )
        }

        SettingsSection(title = Strings.settings.game.renderer) {
            ClickableSettingItem(
                title = Strings.settings.game.renderer,
                subtitle = Strings.settings.game.rendererDesc,
                value = rendererType.name(),
                icon = Icons.Default.Tv,
                onClick = { showRendererDialog = true }
            )
        }

        SettingsSection(title = Strings.settings.game.quality) {
            ClickableSettingItem(
                title = Strings.settings.game.qualityPreset,
                subtitle = Strings.settings.game.qualityPresetDesc,
                value = qualityOptions.find { it.first == qualityLevel }?.second
                    ?: qualityOptions.first().second,
                icon = Icons.Default.Tune,
                onClick = {
                    val currentIndex = qualityOptions.indexOfFirst { it.first == qualityLevel }
                        .takeIf { it >= 0 } ?: 0
                    val nextIndex = (currentIndex + 1) % qualityOptions.size
                    val next = qualityOptions[nextIndex]
                    AppConfig.s.qualityLevel = next.first.value
                    Toast.makeText(
                        context,
                        Strings.settings.game.qualityAppliedToast(next.second),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )

            SettingsDivider()

            SwitchSettingItem(
                title = Strings.settings.game.shaderPrecision,
                subtitle = Strings.settings.game.shaderPrecisionDesc,
                icon = Icons.Default.FilterAlt,
                checked = shaderLowPrecision,
                onCheckedChange = {
                    AppConfig.s.shaderLowPrecision = it
                    Toast.makeText(context, Strings.settings.restartRequiredToast, Toast.LENGTH_SHORT).show()
                }
            )

            SettingsDivider()

            ClickableSettingItem(
                title = Strings.settings.game.fpsLimit,
                subtitle = Strings.settings.game.fpsLimitDesc,
                value = currentFpsName,
                icon = Icons.Default.Speed,
                onClick = {
                    val currentIndex = fpsOptions.indexOfFirst { it.first == targetFps }
                        .takeIf { it >= 0 } ?: 0
                    val nextIndex = (currentIndex + 1) % fpsOptions.size
                    val next = fpsOptions[nextIndex]
                    AppConfig.s.targetFps = next.first.value
                    Toast.makeText(
                        context,
                        Strings.settings.game.fpsLimitAppliedToast(next.second),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
    }

    if (showDotNetRuntimeDialog) {
        RuntimeSelectDialog(
            currentRuntimeVersion = currentDotNetRuntimeVersion,
            versions = installedDotNetRuntimeVersions,
            onSelect = { version ->
                val normalized = version.trim()
                if (normalized.isNotEmpty()) {
                    AppConfig.s.selectedDotnetRuntimeVersion = normalized
                    Toast.makeText(
                        context,
                        Strings.main.runtimeSwitched(normalized),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                showDotNetRuntimeDialog = false
            },
            onDismiss = { showDotNetRuntimeDialog = false }
        )
    }

    if (showRendererDialog) {
        RendererSelectDialog(
            currentRenderer = rendererType.id,
            renderers = availableRenderers,
            onSelect = { renderer ->
                AppConfig.s.fnaRenderer = renderer
                showRendererDialog = false
            },
            onDismiss = { showRendererDialog = false }
        )
    }
}

@Composable
private fun LauncherSettingsPane(
    navState: NavState,
    assetStatusSummaryState: MutableState<String>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showMultiplayerDisclaimerDialog by remember { mutableStateOf(false) }
    var showAssetCheckDialog by remember { mutableStateOf(false) }
    var showForceAssetReinstallDialog by remember { mutableStateOf(false) }
    var assetCheckResult by remember { mutableStateOf<AssetIntegrityChecker.CheckResult?>(null) }
    var isCheckingAssets by remember { mutableStateOf(false) }
    var isForceReinstallingAssets by remember { mutableStateOf(false) }
    val assetStatusSummary = assetStatusSummaryState.value
    val multiplayerEnabled by AppConfig.flowOf(AppSettings::multiplayerEnabled).collectAsStateWithLifecycle(false)
    val multiplayerDisclaimerAccepted by AppConfig.flowOf(AppSettings::multiplayerDisclaimerAccepted).collectAsStateWithLifecycle(false)

    SettingsPaneColumn {
        SettingsSection(title = Strings.settings.launcher.assets) {
            if (assetStatusSummary.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = assetStatusSummary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            ClickableSettingItem(
                title = Strings.settings.launcher.checkIntegrity,
                subtitle = Strings.settings.launcher.checkIntegrityDesc,
                icon = Icons.Default.VerifiedUser,
                onClick = {
                    scope.launch {
                        isCheckingAssets = true
                        showAssetCheckDialog = true
                        assetCheckResult = AssetIntegrityChecker.checkIntegrity(context)
                        isCheckingAssets = false
                        assetStatusSummaryState.value = AssetIntegrityChecker.getStatusSummary()
                    }
                }
            )

            SettingsDivider()

            ClickableSettingItem(
                title = Strings.settings.launcher.reextractRuntime,
                subtitle = Strings.settings.launcher.reextractRuntimeDesc,
                icon = Icons.Default.Refresh,
                onClick = { showForceAssetReinstallDialog = true }
            )
        }

        SettingsSection(title = Strings.settings.launcher.multiplayer) {
            SwitchSettingItem(
                title = Strings.settings.launcher.enableMultiplayer,
                subtitle = Strings.settings.launcher.enableMultiplayerDesc,
                icon = Icons.Default.Wifi,
                checked = multiplayerEnabled,
                onCheckedChange = { enabled ->
                    if (enabled && !multiplayerDisclaimerAccepted) {
                        showMultiplayerDisclaimerDialog = true
                    } else {
                        AppConfig.s.multiplayerEnabled = enabled
                    }
                }
            )
        }

        SettingsSection(title = Strings.settings.launcher.patches) {
            ClickableSettingItem(
                title = Strings.settings.launcher.reinstallPatches,
                subtitle = Strings.settings.launcher.reinstallPatchesDesc,
                icon = Icons.Default.Refresh,
                onClick = { forceReinstallPatches(context) }
            )
        }
    }

    if (showMultiplayerDisclaimerDialog) {
        MultiplayerDisclaimerDialog(
            onConfirm = {
                showMultiplayerDisclaimerDialog = false
                AppConfig.updateSave {
                    it.copy(multiplayerDisclaimerAccepted = true, multiplayerEnabled = true)
                }
                Toast.makeText(
                    context,
                    Strings.settings.launcher.multiplayerEnabled,
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { showMultiplayerDisclaimerDialog = false }
        )
    }

    if (showForceAssetReinstallDialog) {
        ForceAssetReinstallDialog(
            isReinstalling = isForceReinstallingAssets,
            onConfirm = {
                scope.launch {
                    isForceReinstallingAssets = true
                    val fixResult = AssetIntegrityChecker.forceReinstall(context)
                    isForceReinstallingAssets = false
                    assetStatusSummaryState.value = AssetIntegrityChecker.getStatusSummary()

                    if (fixResult.success) {
                        showForceAssetReinstallDialog = false
                        Toast.makeText(context, fixResult.message, Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(
                            context,
                            Strings.settings.launcher.fixFailed(
                                fixResult.errors.firstOrNull() ?: fixResult.message
                            ),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            onDismiss = { showForceAssetReinstallDialog = false }
        )
    }

    if (showAssetCheckDialog) {
        AssetCheckResultDialog(
            isChecking = isCheckingAssets,
            result = assetCheckResult,
            onAutoFix = {
                assetCheckResult?.let { result ->
                    scope.launch {
                        isCheckingAssets = true
                        val fixResult = AssetIntegrityChecker.autoFix(context, result.issues) { _, _ -> }
                        isCheckingAssets = false

                        if (fixResult.success) {
                            Toast.makeText(context, fixResult.message, Toast.LENGTH_LONG).show()
                            if (fixResult.needsRestart) {
                                Toast.makeText(
                                    context,
                                    Strings.settings.launcher.fixRestartRequired,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            showAssetCheckDialog = false
                            assetCheckResult = AssetIntegrityChecker.checkIntegrity(context)
                            assetStatusSummaryState.value = AssetIntegrityChecker.getStatusSummary()
                        } else {
                            Toast.makeText(
                                context,
                                Strings.settings.launcher.fixFailed(fixResult.message),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            },
            onDismiss = { showAssetCheckDialog = false }
        )
    }
}

@Composable
private fun DeveloperSettingsPane(
    navState: NavState
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val logExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        uri?.let { exportUri ->
            scope.launch {
                exportLogs(context, exportUri)
            }
        }
    }

    val loggingEnabled by AppConfig.flowOf(AppSettings::logSystemEnabled).collectAsStateWithLifecycle(true)
    val verboseLogging by AppConfig.flowOf(AppSettings::verboseLogging).collectAsStateWithLifecycle(false)
    val bigCoreAffinityEnabled by AppConfig.flowOf(AppSettings::setThreadAffinityToBigCore).collectAsStateWithLifecycle(false)
    val killLauncherUIEnabled by AppConfig.flowOf(AppSettings::killLauncherUIAfterLaunch).collectAsStateWithLifecycle(false)
    val lowLatencyAudioEnabled by AppConfig.flowOf(AppSettings::sdlAaudioLowLatency).collectAsStateWithLifecycle(false)
    val serverGCEnabled by AppConfig.flowOf(AppSettings::serverGC).collectAsStateWithLifecycle(false)
    val concurrentGCEnabled by AppConfig.flowOf(AppSettings::concurrentGC).collectAsStateWithLifecycle(true)
    val tieredCompilationEnabled by AppConfig.flowOf(AppSettings::tieredCompilation).collectAsStateWithLifecycle(true)
    val coreClrXiaomiCompatEnabled by AppConfig.flowOf(AppSettings::coreClrXiaomiCompatEnabled).collectAsStateWithLifecycle(false)
    val fnaMapBufferRangeOptEnabled by AppConfig.flowOf(AppSettings::fnaMapBufferRangeOptimization).collectAsStateWithLifecycle(true)
    val fnaGlPerfDiagnosticsEnabled by AppConfig.flowOf(AppSettings::fnaGlPerfDiagnosticsEnabled).collectAsStateWithLifecycle(false)

    SettingsPaneColumn {
        SettingsSection(title = Strings.settings.advanced.logging) {
            SwitchSettingItem(
                title = Strings.settings.advanced.loggingEnable,
                subtitle = Strings.settings.advanced.loggingEnableDesc,
                icon = Icons.Default.Description,
                checked = loggingEnabled,
                onCheckedChange = { AppConfig.s.logSystemEnabled = it }
            )

            SettingsDivider()

            SwitchSettingItem(
                title = Strings.settings.advanced.verboseLogging,
                subtitle = Strings.settings.advanced.verboseLoggingDesc,
                icon = Icons.Default.BugReport,
                checked = verboseLogging,
                onCheckedChange = { AppConfig.s.verboseLogging = it }
            )

            SettingsDivider()

            ClickableSettingItem(
                title = Strings.settings.advanced.viewLogs,
                subtitle = Strings.settings.advanced.viewLogsDesc,
                icon = Icons.Default.Visibility,
                onClick = { navState.navigateToLogViewer() }
            )

            SettingsDivider()

            ClickableSettingItem(
                title = Strings.settings.advanced.exportLogs,
                subtitle = Strings.settings.advanced.exportLogsDesc,
                icon = Icons.Default.Download,
                onClick = { logExportLauncher.launch(LogFilePolicy.appLogFileName()) }
            )

            SettingsDivider()

            ClickableSettingItem(
                title = Strings.settings.advanced.shareLogs,
                subtitle = Strings.settings.advanced.shareLogsDesc,
                icon = Icons.Default.Share,
                onClick = {
                    scope.launch {
                        shareLogs(context)
                    }
                }
            )
        }

        SettingsSection(title = Strings.settings.advanced.performance) {
            SwitchSettingItem(
                title = Strings.settings.game.bigCore,
                subtitle = Strings.settings.game.bigCoreDesc,
                icon = Icons.Default.Memory,
                checked = bigCoreAffinityEnabled,
                onCheckedChange = { AppConfig.s.setThreadAffinityToBigCore = it }
            )

            SettingsDivider()

            SwitchSettingItem(
                title = Strings.settings.advanced.killUi,
                subtitle = Strings.settings.advanced.killUiDesc,
                icon = Icons.AutoMirrored.Filled.ExitToApp,
                checked = killLauncherUIEnabled,
                onCheckedChange = { AppConfig.s.killLauncherUIAfterLaunch = it }
            )

            SettingsDivider()

            SwitchSettingItem(
                title = Strings.settings.game.lowLatency,
                subtitle = Strings.settings.game.lowLatencyDesc,
                icon = Icons.Default.Audiotrack,
                checked = lowLatencyAudioEnabled,
                onCheckedChange = { AppConfig.s.sdlAaudioLowLatency = it }
            )
        }

        SettingsSection(title = Strings.settings.advanced.dotnet) {
            SwitchSettingItem(
                title = Strings.settings.advanced.serverGc,
                subtitle = Strings.settings.advanced.serverGcDesc,
                icon = Icons.Default.Storage,
                checked = serverGCEnabled,
                onCheckedChange = {
                    AppConfig.s.serverGC = it
                    Toast.makeText(context, Strings.settings.restartRequiredToast, Toast.LENGTH_SHORT).show()
                }
            )

            SettingsDivider()

            SwitchSettingItem(
                title = Strings.settings.advanced.concurrentGc,
                subtitle = Strings.settings.advanced.concurrentGcDesc,
                icon = Icons.Default.Sync,
                checked = concurrentGCEnabled,
                onCheckedChange = {
                    AppConfig.s.concurrentGC = it
                    Toast.makeText(context, Strings.settings.restartRequiredToast, Toast.LENGTH_SHORT).show()
                }
            )

            SettingsDivider()

            SwitchSettingItem(
                title = Strings.settings.advanced.tieredCompilation,
                subtitle = Strings.settings.advanced.tieredCompilationDesc,
                icon = Icons.Default.Layers,
                checked = tieredCompilationEnabled,
                onCheckedChange = {
                    AppConfig.s.tieredCompilation = it
                    Toast.makeText(context, Strings.settings.restartRequiredToast, Toast.LENGTH_SHORT).show()
                }
            )

            SettingsDivider()

            SwitchSettingItem(
                title = Strings.settings.advanced.coreclrCompat,
                subtitle = Strings.settings.advanced.coreclrCompatDesc,
                icon = Icons.Default.Security,
                checked = coreClrXiaomiCompatEnabled,
                onCheckedChange = { AppConfig.s.coreClrXiaomiCompatEnabled = it }
            )
        }

        SettingsSection(title = Strings.settings.advanced.fna) {
            SwitchSettingItem(
                title = Strings.settings.advanced.mapBufferRange,
                subtitle = Strings.settings.advanced.mapBufferRangeDesc,
                icon = Icons.Default.Speed,
                checked = fnaMapBufferRangeOptEnabled,
                onCheckedChange = { AppConfig.s.fnaMapBufferRangeOptimization = it }
            )

            SettingsDivider()

            SwitchSettingItem(
                title = Strings.settings.advanced.glPerfDiag,
                subtitle = Strings.settings.advanced.glPerfDiagDesc,
                icon = Icons.Default.Timeline,
                checked = fnaGlPerfDiagnosticsEnabled,
                onCheckedChange = { AppConfig.s.fnaGlPerfDiagnosticsEnabled = it }
            )
        }

        SettingsSection(title = Strings.settings.advanced.maintenance) {
            ClickableSettingItem(
                title = Strings.settings.advanced.clearCache,
                subtitle = Strings.settings.advanced.clearCacheDesc,
                icon = Icons.Default.DeleteSweep,
                onClick = { clearAppCache(context) }
            )

            SettingsDivider()

            ClickableSettingItem(
                title = Strings.settings.launcher.reinstallPatches,
                subtitle = Strings.settings.launcher.reinstallPatchesDesc,
                icon = Icons.Default.Refresh,
                onClick = { forceReinstallPatches(context) }
            )
        }
    }

}

@Composable
private fun AboutSettingsPane(
    onCheckLauncherUpdate: () -> Unit
) {
    val context = LocalContext.current
    val appInfo: AppInfo = koinInject()
    var showLicenseDialog by remember { mutableStateOf(false) }
    var appInfoTapCount by rememberSaveable { mutableIntStateOf(0) }
    val communityLinks = listOf(
        SettingsLink(
            title = Strings.settings.about.discord,
            icon = Icons.Default.Forum,
            url = "https://discord.gg/cVkrRdffGp"
        ),
        SettingsLink(
            title = Strings.settings.about.qqGroup,
            icon = Icons.Default.Group,
            url = "https://qm.qq.com/q/BWiPSj6wWQ"
        ),
        SettingsLink(
            title = Strings.settings.about.github,
            icon = Icons.Default.Code,
            url = "https://github.com/FireworkSky/RotatingartLauncher"
        )
    )
    val sponsorLinks = listOf(
        SettingsLink(
            title = Strings.settings.about.afdian,
            icon = Icons.Default.Favorite,
            url = "https://afdian.com/a/RotatingartLauncher"
        ),
        SettingsLink(
            title = Strings.settings.about.patreon,
            icon = Icons.Default.Star,
            url = "https://www.patreon.com/c/RotatingArtLauncher"
        )
    )
    val contributors = listOf(
        SettingsContributor(
            name = "FireworkSky",
            role = Strings.settings.about.projectAuthor,
            githubUrl = "https://github.com/FireworkSky"
        ),
        SettingsContributor(
            name = "LaoSparrow",
            role = Strings.settings.about.coreDeveloper,
            githubUrl = "https://github.com/LaoSparrow"
        )
    )

    val appVersion = appInfo.versionName
    val buildInfo = appInfo.versionCode.toString()

    SettingsPaneColumn {
        SettingsSection(title = Strings.settings.about.appInfo) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val nextTapCount = appInfoTapCount + 1
                        if (nextTapCount >= APP_INFO_EASTER_EGG_TRIGGER_COUNT) {
                            appInfoTapCount = 0
                            openUrl(
                                context,
                                if (isChineseLanguage(context)) {
                                    APP_INFO_EASTER_EGG_ZH_URL
                                } else {
                                    APP_INFO_EASTER_EGG_NON_ZH_URL
                                }
                            )
                        } else {
                            appInfoTapCount = nextTapCount
                        }
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Strings.appName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${Strings.settings.about.versionLabel} $appVersion",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (buildInfo.isNotEmpty()) {
                        Text(
                            text = "${Strings.settings.about.buildLabel} $buildInfo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            SettingsDivider()

            ClickableSettingItem(
                title = Strings.settings.about.checkUpdate,
                subtitle = Strings.settings.about.checkUpdateDesc,
                icon = Icons.Default.Update,
                onClick = onCheckLauncherUpdate
            )
        }

        SettingsSection(title = Strings.settings.about.community) {
            communityLinks.forEachIndexed { index, link ->
                if (index > 0) {
                    SettingsDivider()
                }
                ClickableSettingItem(
                    title = link.title,
                    subtitle = Strings.settings.about.communityDesc,
                    icon = link.icon,
                    onClick = { openUrl(context, link.url) }
                )
            }
        }

        SettingsSection(title = Strings.settings.about.support) {
            ClickableSettingItem(
                title = Strings.settings.about.sponsorWall,
                subtitle = Strings.settings.about.sponsorWallDesc,
                icon = Icons.Default.People,
                onClick = { openSponsorsPage(context) }
            )

            sponsorLinks.forEach { link ->
                SettingsDivider()
                ClickableSettingItem(
                    title = link.title,
                    subtitle = Strings.settings.about.supportDesc,
                    icon = link.icon,
                    onClick = { openUrl(context, link.url) }
                )
            }
        }

        SettingsSection(title = Strings.settings.about.contributors) {
            contributors.forEachIndexed { index, contributor ->
                if (index > 0) {
                    SettingsDivider()
                }
                ClickableSettingItem(
                    title = contributor.name,
                    subtitle = contributor.role,
                    icon = Icons.Default.Person,
                    onClick = { openUrl(context, contributor.githubUrl) }
                )
            }
        }

        SettingsSection(title = Strings.settings.about.openSource) {
            ClickableSettingItem(
                title = Strings.settings.about.openSourceLicenses,
                subtitle = Strings.settings.about.openSourceLicensesDesc,
                icon = Icons.Default.Description,
                onClick = { showLicenseDialog = true }
            )
        }
    }

    if (showLicenseDialog) {
        LicenseDialog(onDismiss = { showLicenseDialog = false })
    }
}

private data class SettingsLink(
    val title: String,
    val icon: ImageVector,
    val url: String
)

private data class SettingsContributor(
    val name: String,
    val role: String,
    val githubUrl: String
)

private val BACKGROUND_OPACITY_RANGE = 0f..100f
private const val BACKGROUND_OPACITY_STEP_COUNT = 9
private val VIDEO_PLAYBACK_SPEED_RANGE = 0.5f..2.0f
private const val VIDEO_PLAYBACK_SPEED_STEP_COUNT = 5
private val AUDIO_BUFFER_SIZE_OPTIONS: List<Int?> =
    listOf(null) + (4..10).map { 1 shl it }

private fun audioBufferSizeSliderRange(): ClosedFloatingPointRange<Float> =
    0f..AUDIO_BUFFER_SIZE_OPTIONS.lastIndex.toFloat()

private fun audioBufferSizeSliderSteps(): Int =
    (AUDIO_BUFFER_SIZE_OPTIONS.size - 2).coerceAtLeast(0)

private fun audioBufferSizeToSliderPosition(bufferSize: Int?): Float {
    val index = AUDIO_BUFFER_SIZE_OPTIONS.indexOf(bufferSize).takeIf { it >= 0 } ?: 0
    return index.toFloat()
}

/** 音频缓冲区仅接受 16..1024 的 2 的幂，其余（含手改配置的脏值）按未设置（Auto）显示 */
private fun normalizeRalAudioBufferSize(value: Int?): Int? {
    if (value == null) return null
    if (value < 16 || value > 1024) return null
    return if ((value and (value - 1)) == 0) value else null
}

private fun sliderPositionToAudioBufferSize(sliderValue: Float): Int? {
    val index = sliderValue.roundToInt().coerceIn(0, AUDIO_BUFFER_SIZE_OPTIONS.lastIndex)
    return AUDIO_BUFFER_SIZE_OPTIONS[index]
}

private const val APP_INFO_EASTER_EGG_TRIGGER_COUNT = 50
private const val APP_INFO_EASTER_EGG_NON_ZH_URL = "https://youtu.be/CB42Hz349JM"
private const val APP_INFO_EASTER_EGG_ZH_URL = "https://www.bilibili.com/video/BV19wHSe3E1v"
