package com.app.ralaunch.feature.game.legacy

import android.os.Build
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.launch.GameLauncher
import timber.log.Timber
import com.app.ralaunch.feature.game.ui.legacy.GameActivity
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 游戏界面 Presenter
 * 处理游戏启动和崩溃报告相关的业务逻辑
 */
class GamePresenter : GameContract.Presenter {

    companion object {
        private const val MAX_LOG_LINES = 200
        private const val MAX_LOG_LENGTH = 50000
    }

    private var viewRef: WeakReference<GameContract.View>? = null
    private val view: GameContract.View? get() = viewRef?.get()

    override fun attach(view: GameContract.View) {
        this.viewRef = WeakReference(view)
    }

    override fun detach() {
        this.viewRef = null
    }

    override fun launchGame(): Int {
        val view = this.view ?: return -1

        return try {
            val request = GameActivity.readRequest(view.getActivityIntent())
            if (request == null) {
                showLaunchError(view, Strings.game.launchNoParams)
                return -1
            }
            if (!File(request.executable).isFile) {
                showLaunchError(view, Strings.game.launchAssemblyNotExist(request.executable))
                return -5
            }
            val result = GameLauncher.launch(request)
            onGameExit(result.exitCode, result.error)
            result.exitCode
        } catch (e: Exception) {
            Timber.e(e, "Exception in launchGame: ${e.message}")
            showLaunchError(view, e.message ?: Strings.unknownError)
            -6
        }
    }

    private fun showLaunchError(view: GameContract.View, message: String) {
        view.runOnMainThread {
            view.showError(Strings.game.launchFailed, message)
        }
    }

    override fun onGameExit(exitCode: Int, errorMessage: String?) {
        val view = this.view ?: return

        view.runOnMainThread {
            if (exitCode == 0) {
                view.showToast(Strings.game.completedSuccessfully)
            } else {
                showCrashReport(exitCode, errorMessage)
            }
        }
    }

    private fun showCrashReport(exitCode: Int, errorMessage: String?) {
        val view = this.view ?: return

        try {
            val logcatLogs = getRecentLogcatLogs()
            val message = buildExitMessage(exitCode, errorMessage)
            val errorDetails = buildErrorDetails(view, exitCode, errorMessage)
            val stackTrace = buildStackTrace(exitCode, logcatLogs, errorMessage)

            view.showCrashReport(
                stackTrace = stackTrace,
                errorDetails = errorDetails,
                exceptionClass = "GameExitException",
                exceptionMessage = message
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to show crash report")
            val message = buildExitMessage(exitCode, errorMessage)
            view.showError(Strings.game.runFailed, message)
            view.finishActivity()
        }
    }

    private fun buildExitMessage(exitCode: Int, errorMessage: String?): String {
        return if (!errorMessage.isNullOrEmpty()) {
            "$errorMessage\n${Strings.game.exitCode(exitCode)}"
        } else {
            Strings.game.exitCode(exitCode)
        }
    }

    private fun buildErrorDetails(
        view: GameContract.View,
        exitCode: Int,
        errorMessage: String?
    ): String {
        return buildString {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            append("${Strings.crash.timeOccurred}: ${sdf.format(Date())}\n\n")

            val versionName = view.getAppVersionName() ?: Strings.crash.unknown
            append("${Strings.crash.appVersion}: $versionName\n")
            append("${Strings.crash.deviceModel}: ${Build.MANUFACTURER} ${Build.MODEL}\n")
            append("${Strings.crash.androidVersion}: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n\n")

            append("${Strings.crash.errorTypeLabel}: ${Strings.crash.gameExitedAbnormally}\n")
            append("${Strings.crash.exitCodeLabel}: $exitCode\n")

            if (!errorMessage.isNullOrEmpty()) {
                append("${Strings.crash.errorMessageLabel}: $errorMessage\n")
            }
        }
    }

    private fun buildStackTrace(
        exitCode: Int,
        logcatLogs: String?,
        errorMessage: String?
    ): String {
        return buildString {
            appendLine(Strings.crash.gameExitedAbnormally)
            append("${Strings.crash.exitCodeLabel}: $exitCode\n\n")

            if (!logcatLogs.isNullOrEmpty()) {
                append("${Strings.crash.stacktraceLogcatSection}\n")
                append("$logcatLogs\n\n")
            }

            if (!errorMessage.isNullOrEmpty()) {
                append("${Strings.crash.stacktraceErrorDetailsSection}\n")
                append(errorMessage)
            }
        }
    }

    private fun getRecentLogcatLogs(): String? {
        return try {
            // 关键日志标签列表 - 用于捕获所有重要的运行时信息
            val importantTags = listOf(
                // 核心组件
                "GameLauncher", "GamePresenter", "RuntimeLibLoader", "RuntimeLibraryLoader",
                // 渲染器
                "RendererManager", "ThreadAffinityManager", "RuntimeLauncher",
                // .NET 运行时
                "DotNetHost", "CoreClrRuntime", "CoreCLR", "MonoGame",
                // SDL 和音频
                "SDL", "SDL_android", "SDLSurface", "FNA3D", "OpenAL", "FMOD",
                // 系统层
                "libc", "linker", "art", "dalvikvm",
                // 错误相关
                "FATAL", "AndroidRuntime", "System.err"
            )
            
            // 构建 logcat 过滤器
            val tagFilters = importantTags.flatMap { listOf("$it:V") }.toTypedArray()
            val cmd = arrayOf("logcat", "-d", "-v", "threadtime", "-t", "500", "*:S") + tagFilters
            
            val process = Runtime.getRuntime().exec(cmd)
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val allLogs = reader.readLines()
            process.destroy()

            // 过滤和整理日志
            val filteredLogs = allLogs
                .filter { line ->
                    // 过滤掉空行和无关的系统日志
                    line.isNotBlank() && 
                    !line.contains("GC_") && 
                    !line.contains("Choreographer") &&
                    !line.contains("ViewRootImpl")
                }
                .takeLast(MAX_LOG_LINES)
                .joinToString("\n")

            // 如果没有找到有用的日志，尝试获取所有错误级别的日志
            if (filteredLogs.isEmpty()) {
                return getErrorLevelLogs()
            }

            var result = filteredLogs
            if (result.length > MAX_LOG_LENGTH) {
                result = Strings.crash.logcatTruncatedPrefix + "\n" + result.takeLast(MAX_LOG_LENGTH)
            }

            result.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            Timber.w(e, "Failed to get logcat logs")
            getErrorLevelLogs()
        }
    }

    /**
     * 获取错误级别的日志（备用方案）
     */
    private fun getErrorLevelLogs(): String? {
        return try {
            val process = Runtime.getRuntime().exec(
                arrayOf("logcat", "-d", "-v", "threadtime", "-t", "300", "*:E")
            )
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val logs = reader.readLines()
                .filter { line ->
                    line.isNotBlank() &&
                    (line.contains("ralaunch", ignoreCase = true) ||
                     line.contains("sdl", ignoreCase = true) ||
                     line.contains("runtime", ignoreCase = true) ||
                     line.contains("dotnet", ignoreCase = true) ||
                     line.contains("Error") ||
                     line.contains("Exception") ||
                     line.contains("FATAL"))
                }
                .takeLast(100)
                .joinToString("\n")
            
            process.destroy()
            logs.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            null
        }
    }
}
