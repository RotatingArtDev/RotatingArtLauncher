package com.app.ralaunch.ui.screen.game

import android.os.Build
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.logging.AppLogger
import com.app.ralaunch.utils.launch.GameLauncher
import timber.log.Timber
import java.io.File
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 游戏界面 Presenter
 * 处理游戏启动和崩溃报告相关的业务逻辑
 */
class GamePresenter : GameContract.Presenter {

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
            val recentLogs = AppLogger.recentLogs()
            val message = buildExitMessage(exitCode, errorMessage)
            val errorDetails = buildErrorDetails(view, exitCode, errorMessage)
            val stackTrace = buildStackTrace(exitCode, recentLogs, errorMessage)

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
        recentLogs: String,
        errorMessage: String?
    ): String {
        return buildString {
            appendLine(Strings.crash.gameExitedAbnormally)
            append("${Strings.crash.exitCodeLabel}: $exitCode\n\n")

            if (recentLogs.isNotEmpty()) {
                append("${Strings.crash.stacktraceLogsSection}\n")
                append("$recentLogs\n\n")
            }

            if (!errorMessage.isNullOrEmpty()) {
                append("${Strings.crash.stacktraceErrorDetailsSection}\n")
                append(errorMessage)
            }
        }
    }
}
