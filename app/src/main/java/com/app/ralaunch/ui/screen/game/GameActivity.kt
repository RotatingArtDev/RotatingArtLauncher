package com.app.ralaunch.ui.screen.game

import com.app.ralaunch.RALApp
import com.app.ralaunch.utils.launch.GameLaunchRequest
import kotlinx.serialization.json.Json
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.view.Display
import android.view.KeyEvent
import android.view.Surface
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import com.app.ralaunch.ui.screen.crash.CrashReportActivity
import com.app.ralaunch.config.AppConfig
import timber.log.Timber
import com.app.ralaunch.utils.DensityAdapter
import com.app.ralaunch.utils.LocaleManager
import com.app.ralaunch.utils.logging.ConsoleManager
import com.app.ralaunch.utils.logging.CrashHandler
import com.app.ralaunch.models.ThemeMode
import org.libsdl.app.SDLActivity
import org.libsdl.app.SDLSurface
import kotlin.system.exitProcess

/**
 * 游戏运行界面
 * 继承 SDLActivity，实现 MVP 的 View 层
 */
class GameActivity : SDLActivity(), GameContract.View {

    companion object {
        private const val EXTRA_REQUEST = "game_launch_request"
        private const val COMMAND_FIRST_FRAME = 0x8001 // core/src/sdl/first_frame.c

        @JvmStatic
        var instance: GameActivity? = null
            private set

        fun launch(request: GameLaunchRequest) {
            val context = RALApp.context()
            val intent = Intent(context, GameActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_REQUEST, Json.encodeToString(request))
            context.startActivity(intent)
        }

        internal fun readRequest(intent: Intent): GameLaunchRequest? =
            intent.getStringExtra(EXTRA_REQUEST)?.let { Json.decodeFromString<GameLaunchRequest>(it) }
    }

    // MVP
    private val presenter: GamePresenter = GamePresenter()

    // 管理器
    private var fullscreenManager: GameFullscreenManager? = null
    private val virtualControlsManager = GameVirtualControlsManager()
    private var lastRequestedRefreshRate: Float = 0f

    // ==================== 生命周期 ====================

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        DensityAdapter.adapt(this, true)
        applyThemeMode()
        super.onCreate(savedInstanceState)

        instance = this
        presenter.attach(this)

        forceLandscapeOrientation()
        initializeFullscreenManager()
        ConsoleManager.setDebugLogVisible(true)
        initializeVirtualControls()
        requestHighRefreshRate("onCreate")
        Timber.i("=== GameActivity Process Started ===")
        Timber.i("Game process PID: ${Process.myPid()}")
        Timber.i("GameActivity onCreate completed")
    }

    private fun applyThemeMode() {
        val themeMode = AppConfig.c.themeMode
        val nightMode = when (themeMode) {
            ThemeMode.FOLLOW_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
        }
        AppCompatDelegate.setDefaultNightMode(nightMode)
    }

    private fun forceLandscapeOrientation() {
        try {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } catch (_: Exception) {
        }
    }

    private fun initializeFullscreenManager() {
        fullscreenManager = GameFullscreenManager(this).apply {
            enableFullscreen()
            configureIME()
        }
    }

    private fun initializeVirtualControls() {
        virtualControlsManager.initialize(
            activity = this,
            sdlLayout = mLayout as ViewGroup,
            sdlSurface = mSurface,
            onExitGame = { exitGame() }
        )
    }

    private fun exitGame() {
        // 通过 Presenter 正常退出游戏
        finish()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        fullscreenManager?.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            requestHighRefreshRate("onWindowFocusChanged")
        }
    }

    override fun onResume() {
        super.onResume()
        requestHighRefreshRate("onResume")
    }

    @SuppressLint("MissingSuperCall")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // 按下返回键不做任何操作，由悬浮菜单控制
        // 用户可以通过悬浮菜单退出游戏
    }

    override fun onDestroy() {
        Timber.d("GameActivity.onDestroy() called")

        virtualControlsManager.stop()
        ConsoleManager.setDebugLogVisible(false)
        presenter.detach()

        super.onDestroy()
        CrashHandler.endSession(this)

        // [重要] .NET runtime 不支持多次初始化
        // GameActivity 运行在独立进程，终止不影响主应用
        Handler(Looper.getMainLooper()).postDelayed({
            Timber.d("Terminating game process to ensure clean .NET runtime state")
            Process.killProcess(Process.myPid())
            exitProcess(0)
        }, 100)
    }

    // ==================== SDL 重写 ====================

    override fun setOrientationBis(w: Int, h: Int, resizable: Boolean, hint: String?) {
        super.setOrientationBis(w, h, resizable, "LandscapeLeft LandscapeRight")
    }

    override fun onUnhandledMessage(command: Int, param: Any?): Boolean {
        if (command != COMMAND_FIRST_FRAME) return super.onUnhandledMessage(command, param)
        ConsoleManager.setDebugLogVisible(false)
        return true
    }

    override fun createSDLSurface(context: Context): SDLSurface = GameSurface(context)

    override fun runMain(library: String, function: String, arguments: Array<String>) {
        // SDLMain already requested DISPLAY priority. Keep it if the device denies the boost.
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
        } catch (e: SecurityException) {
            Timber.d(e, "Cannot raise SDL thread priority")
        }
        nativeAndroidJNISetEnvCurrent()
        try {
            presenter.launchGame()
        } finally {
            nativeAndroidJNISetEnvNull()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // 返回键处理：切换悬浮球可见性
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                virtualControlsManager.toggleFloatingBall()
            }
            return true  // 拦截返回键，不退出游戏
        }
        
        return super.dispatchKeyEvent(event)
    }

    // ==================== 公开方法 ====================

    fun toggleVirtualControls() {
        virtualControlsManager.toggle(this)
    }

    fun setVirtualControlsVisible(visible: Boolean) {
        virtualControlsManager.setVisible(visible)
    }

    // ==================== GameContract.View 实现 ====================

    override fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun showError(title: String, message: String) {
        showToast("$title: $message")
    }

    override fun showCrashReport(
        stackTrace: String,
        errorDetails: String,
        exceptionClass: String,
        exceptionMessage: String
    ) {
        CrashReportActivity.launch(
            context = this,
            stackTrace = stackTrace,
            errorDetails = errorDetails,
            exceptionClass = exceptionClass,
            exceptionMessage = exceptionMessage
        )
        finish()
    }

    override fun runOnMainThread(action: () -> Unit) {
        runOnUiThread { action() }
    }

    override fun finishActivity() {
        finish()
    }

    override fun getActivityIntent(): Intent = intent

    override fun getAppVersionName(): String? {
        return try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (_: Exception) {
            null
        }
    }

    private fun requestHighRefreshRate(caller: String) {
        val display = getCurrentDisplay() ?: run {
            Timber.w("[$caller] Display is null, skip refresh vote")
            return
        }

        val targetMode = selectTargetMode(display)
        val targetRefresh = targetMode?.refreshRate ?: display.refreshRate

        if (targetMode != null) {
            try {
                val params = window.attributes
                if (params.preferredDisplayModeId != targetMode.modeId) {
                    params.preferredDisplayModeId = targetMode.modeId
                    window.attributes = params
                }
                Timber.i("[$caller] Requested display mode id=${targetMode.modeId}, " + "rate=${targetMode.refreshRate}Hz, size=${targetMode.physicalWidth}x${targetMode.physicalHeight}")
            } catch (e: Exception) {
                Timber.w("[$caller] Failed to request preferred display mode: ${e.message}")
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sdlSurface = mSurface?.holder?.surface
            if (sdlSurface != null && sdlSurface.isValid) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        sdlSurface.setFrameRate(
                            targetRefresh,
                            Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                            Surface.CHANGE_FRAME_RATE_ALWAYS
                        )
                    } else {
                        sdlSurface.setFrameRate(
                            targetRefresh,
                            Surface.FRAME_RATE_COMPATIBILITY_DEFAULT
                        )
                    }
                    Timber.i("[$caller] Surface frame-rate vote applied: ${targetRefresh}Hz")
                } catch (e: Throwable) {
                    Timber.w("[$caller] Failed to apply frame-rate vote: ${e.message}")
                }
            } else {
                Timber.d("[$caller] SDL surface is not ready for frame-rate vote")
            }
        }

        if (lastRequestedRefreshRate != targetRefresh) {
            lastRequestedRefreshRate = targetRefresh
            Timber.i("[$caller] Target refresh updated to ${targetRefresh}Hz")
        }
    }

    private fun getCurrentDisplay(): Display? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.let { return it }
        }
        val displayManager = getSystemService(DisplayManager::class.java) ?: return null
        return displayManager.getDisplay(Display.DEFAULT_DISPLAY)
    }

    private fun selectTargetMode(display: Display): Display.Mode? {

        return try {
            val currentMode = display.mode ?: return null
            val supportedModes = display.supportedModes ?: return null
            val sameResolutionModes = supportedModes.filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            val candidates = sameResolutionModes.ifEmpty { supportedModes.toList() }
            candidates.maxByOrNull { it.refreshRate }
        } catch (e: Exception) {
            Timber.w("Failed to select target display mode: ${e.message}")
            null
        }
    }
}
