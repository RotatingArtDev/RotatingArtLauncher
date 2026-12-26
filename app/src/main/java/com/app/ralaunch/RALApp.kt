package com.app.ralaunch

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.system.Os
import androidx.appcompat.app.AppCompatDelegate
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.strings.StringsResource
import com.app.ralaunch.utils.DensityAdapter
import com.app.ralaunch.utils.LocaleManager
import com.app.ralaunch.utils.hasStoragePermission
import com.app.ralaunch.utils.StoragePaths
import com.app.ralaunch.utils.runtime.RuntimeManager
import timber.log.Timber
import com.app.ralaunch.models.ThemeMode
import com.app.ralaunch.utils.logging.AppLogger
import com.app.ralaunch.utils.VibrationManager
import com.app.ralaunch.utils.GameManager
import com.app.ralaunch.utils.logging.CrashHandler
import com.app.ralaunch.utils.ModuleManager
import com.app.ralaunch.utils.RendererManager
import com.app.ralaunch.utils.controls.ControlPackManager
import com.app.ralaunch.utils.modules.PatchModuleHandler
import kotlin.io.path.Path
import kotlinx.coroutines.runBlocking

class RALApp : Application() {

    companion object {

        @Volatile
        private var _instance: RALApp? = null

        /**
         * 获取全局 Application 实例
         */
        @JvmStatic
        fun instance(): RALApp = _instance
            ?: throw IllegalStateException("Application not initialized")

        /**
         * 获取全局 Context（兼容旧代码）
         */
        @JvmStatic
        fun context(): Context = instance().applicationContext
    }

    override fun onCreate() {
        super.onCreate()
        _instance = this
        CrashHandler.init(this)
        val isReporter = CrashHandler.isReporter(this)
        if (!isReporter) AppLogger.init()

        // 初始化密度适配（必须最先）
        DensityAdapter.init(this)

        // 加载应用配置（settings.json）
        // 报告进程不加载游戏运行时或本地日志库，避免重复触发启动崩溃。
        if (isReporter) {
            runCatching { AppConfig.load() }
        } else {
            AppConfig.load()
        }
        // 每个进程都在首次组合前初始化，避免全局语言状态落在临时 Compose 快照中。
        StringsResource.refreshLanguage()
        if (isReporter) return

        // 按当前进程的配置启用日志文件
        AppLogger.updateLoggingConfig()

        // 初始化震动管理器（虚拟控件反馈）
        VibrationManager.initialize(this)

        // 初始化运行时管理器（runtimes 目录固定后才能被各组件直接使用）
        RuntimeManager.initialize()
        RendererManager.initialize()

        // 初始化游戏管理器（games 目录固定后才能被各组件直接使用）
        GameManager.initialize(Path(StoragePaths.gamesDirPathFull()))

        // 初始化模块管理器（modules 目录固定后才能被各组件直接使用）
        ModuleManager.initialize(Path(StoragePaths.modulesDirPathFull()))

        // 游戏进程也需要控件包，但共享目录只能在授权后访问。
        initializeControlPacksIfPermitted()

        // 应用主题设置
        applyThemeFromSettings()

        // 部署 Bootstrap 程序集（补丁系统统一启动钩子，游戏启动前必须就位）
        PatchModuleHandler.deployBootstrapAssembly()

        // 后台安装补丁
        installPatchesInBackground()

        // 设置环境变量
        setupEnvironmentVariables()

        applyIconAlias()
    }

    private var controlPacksInitialized = false

    fun initializeControlPacksIfPermitted(): Boolean {
        if (!hasStoragePermission()) {
            controlPacksInitialized = false
            return false
        }
        if (!controlPacksInitialized) {
            ControlPackManager.initialize(Path(StoragePaths.controlPacksDirPathFull()))
            controlPacksInitialized = true
        }
        return true
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleManager.applyLanguage(base))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        LocaleManager.applyLanguage(this)
        applyIconAlias()
    }


    private fun applyThemeFromSettings() {
        try {
            val nightMode = when (AppConfig.c.themeMode) {
                ThemeMode.FOLLOW_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
                ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            }
            AppCompatDelegate.setDefaultNightMode(nightMode)
        } catch (e: Exception) {
            Timber.e("Failed to apply theme: ${e.message}")
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        }
    }

    /**
     * 后台安装补丁
     */
    private fun installPatchesInBackground() {
        Thread({
            try {
                runBlocking { PatchModuleHandler.installBuiltInPatches(applicationContext, false) }
            } catch (e: Exception) {
                Timber.e("Failed to install patches: ${e.message}")
            }
        }, "PatchInstaller").start()
    }

    /**
     * 设置环境变量
     */
    private fun setupEnvironmentVariables() {
        try {
            Os.setenv("PACKAGE_NAME", packageName, true)

            val externalStorage = android.os.Environment.getExternalStorageDirectory()
            externalStorage?.let {
                Os.setenv("EXTERNAL_STORAGE_DIRECTORY", it.absolutePath, true)
                Timber.d("EXTERNAL_STORAGE_DIRECTORY: ${it.absolutePath}")
            }
        } catch (e: Exception) {
            Timber.e("Failed to set environment variables: ${e.message}")
        }
    }

    /**
     * 根据系统主题切换应用图标
     */
    private fun applyIconAlias() {
        try {
            val pm = packageManager
            val pkg = packageName
            val isDarkMode = isSystemInDarkMode()
            val targetAlias = if (isDarkMode) {
                "$pkg.MainActivityDark"
            } else {
                "$pkg.MainActivityLight"
            }

            // 获取当前状态
            val lightState = pm.getComponentEnabledSetting(
                ComponentName(pkg, "$pkg.MainActivityLight")
            )
            val darkState = pm.getComponentEnabledSetting(
                ComponentName(pkg, "$pkg.MainActivityDark")
            )

            // 检查是否已经是正确状态
            val lightShouldBeEnabled = targetAlias == "$pkg.MainActivityLight"
            val darkShouldBeEnabled = targetAlias == "$pkg.MainActivityDark"

            val lightIsCorrect = if (lightShouldBeEnabled) {
                lightState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                lightState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }

            val darkIsCorrect = if (darkShouldBeEnabled) {
                darkState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                darkState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }

            // 如果状态都正确，直接返回
            if (lightIsCorrect && darkIsCorrect) {
                return
            }

            // 执行切换
            listOf(".MainActivityLight", ".MainActivityDark").forEach { alias ->
                val fullAlias = if (alias.startsWith(".")) pkg + alias else alias
                val shouldEnable = fullAlias == targetAlias
                val state = if (shouldEnable) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }

                pm.setComponentEnabledSetting(
                    ComponentName(pkg, fullAlias),
                    state,
                    PackageManager.DONT_KILL_APP
                )
            }
        } catch (_: Exception) {
            // 静默处理异常
        }
    }

    /**
     * 检查系统是否处于暗色模式
     */
    private fun isSystemInDarkMode(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val uiMode = resources.configuration.uiMode
            (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        } else {
            false
        }
    }

    // ==================== 兼容旧代码的访问方法 ====================
}
