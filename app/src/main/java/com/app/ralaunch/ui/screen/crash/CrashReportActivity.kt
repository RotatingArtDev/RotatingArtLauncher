package com.app.ralaunch.ui.screen.crash

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.app.ralaunch.ui.theme.RaLaunchTheme
import com.app.ralaunch.utils.DensityAdapter
import com.app.ralaunch.utils.logging.CrashHandler

/**
 * 崩溃报告 Activity - 纯 Compose 版本
 */
class CrashReportActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_SESSION = "crash_session"
        const val EXTRA_STACK_TRACE = "stack_trace"
        const val EXTRA_ERROR_DETAILS = "error_details"
        const val EXTRA_EXCEPTION_CLASS = "exception_class"
        const val EXTRA_EXCEPTION_MESSAGE = "exception_message"

        @JvmStatic
        fun createLaunchIntent(
            context: Context,
            stackTrace: String,
            errorDetails: String,
            exceptionClass: String,
            exceptionMessage: String?
        ): Intent {
            return Intent(context, CrashReportActivity::class.java).apply {
                putExtra(EXTRA_STACK_TRACE, stackTrace)
                putExtra(EXTRA_ERROR_DETAILS, errorDetails)
                putExtra(EXTRA_EXCEPTION_CLASS, exceptionClass)
                putExtra(EXTRA_EXCEPTION_MESSAGE, exceptionMessage)
            }
        }

        @JvmStatic
        fun launch(
            context: Context,
            stackTrace: String,
            errorDetails: String,
            exceptionClass: String,
            exceptionMessage: String?,
            sessionId: String? = null
        ) {
            val intent = createLaunchIntent(
                context = context,
                stackTrace = stackTrace,
                errorDetails = errorDetails,
                exceptionClass = exceptionClass,
                exceptionMessage = exceptionMessage
            ).apply {
                putExtra(EXTRA_SESSION, sessionId)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
            (context as? Activity)?.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        DensityAdapter.adapt(this, true)

        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        intent.getStringExtra(EXTRA_SESSION)?.let { CrashHandler.acknowledge(this, it) }
        val stackTrace = intent.getStringExtra(EXTRA_STACK_TRACE)
        val errorDetails = intent.getStringExtra(EXTRA_ERROR_DETAILS)

        setContent {
            RaLaunchTheme {
                CrashReportScreen(
                    errorDetails = errorDetails,
                    stackTrace = stackTrace,
                    onReturnToApp = { returnToApp() },
                    onClose = { finishApp() },
                    onRestart = { restartApp() }
                )
            }
        }
    }

    private fun returnToApp() {
        packageManager.getLaunchIntentForPackage(packageName)?.let { intent ->
            intent.addFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            startActivity(intent)
        }
        finish()
    }

    private fun finishApp() {
        finishAndRemoveTask()
    }

    private fun restartApp() {
        packageManager.getLaunchIntentForPackage(packageName)?.let { intent ->
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        }
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        finishApp()
    }
}
