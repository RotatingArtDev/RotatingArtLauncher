package com.app.ralaunch.utils.logging

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.app.ralaunch.R
import com.app.ralaunch.ui.screen.crash.CrashReportActivity
import com.kyant.fishnet.Fishnet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.DataInputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

internal object CrashHandler {
    private const val MAX_TRACE_SIZE = 100_000
    private val sharedLog = Regex("""crash_\d{8}_\d{6}\.log""")
    private val signalLine = Regex("""\bsignal \d+ \(SIG[A-Z0-9]+\)""")
    private val signals = mapOf(
        4 to "SIGILL", 5 to "SIGTRAP", 6 to "SIGABRT", 7 to "SIGBUS",
        8 to "SIGFPE", 11 to "SIGSEGV", 31 to "SIGSYS"
    )

    @Serializable
    data class Report(val time: Long, val message: String?, val trace: String, val exceptionClass: String? = null)

    @Serializable
    data class Session(val process: String, val pid: Int, val started: Long, val report: Report? = null) {
        val id get() = "$pid-$started"
    }

    private fun logDir(context: Context) = File(context.filesDir, "crash_logs")
    private fun sessions(context: Context) = File(context.noBackupFilesDir, "crash-sessions")
    private var current: Session? = null

    fun isReporter(app: Application) = Application.getProcessName() == "${app.packageName}:crash"

    fun init(app: Application) {
        // 报告页不能在自身崩溃时再次启动自己。
        if (isReporter(app)) return
        val session = Session(Application.getProcessName(), Process.myPid(), System.currentTimeMillis())
        current = session
        save(app, session)
        runCatching { Fishnet.init(app, logDir(app).apply { mkdirs() }.absolutePath) }
            .onFailure { Timber.w(it, "Cannot initialize Fishnet") }

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val report = Report(
                    System.currentTimeMillis(), error.message?.take(4096), javaTrace(app, error), error.javaClass.name
                )
                // 后台进程启动 Activity 可能被系统拦截，报告页确认收到后才能删除。
                val crashed = session.copy(report = report)
                save(app, crashed)
                show(app, crashed)
            } catch (failure: Throwable) {
                Timber.e(failure, "Failed to report exception in %s", session.process)
                previous?.uncaughtException(thread, error)
            }
            Process.killProcess(Process.myPid())
            exitProcess(10)
        }
    }

    internal fun save(context: Context, session: Session) {
        runCatching {
            val dir = sessions(context).apply { mkdirs() }
            val temp = File(dir, "${session.id}.tmp")
            temp.writeText(Json.encodeToString(session))
            check(temp.renameTo(File(dir, session.id)))
        }.onFailure { Timber.w(it, "Cannot save crash session") }
    }

    fun acknowledge(context: Context, id: String) {
        if (id.matches(Regex("""\d+-\d+"""))) File(sessions(context), id).delete()
    }

    fun endSession(context: Context) {
        current?.let { acknowledge(context, it.id) }
    }

    /** Native 致命信号会终止进程，启动器恢复或重启时再读取报告。 */
    fun observeCrashes(launcher: ComponentActivity) {
        launcher.lifecycleScope.launch {
            launcher.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    val session = withContext(Dispatchers.IO) { pending(launcher.applicationContext) }
                        ?: return@repeatOnLifecycle
                    show(launcher, session)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Failed to recover crash")
                }
            }
        }
    }

    internal suspend fun pending(context: Context): Session? {
        val dir = sessions(context)
        val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        val candidates = dir.listFiles().orEmpty().mapNotNull { file ->
            if (file.name == current?.id) return@mapNotNull null
            if (file.lastModified() < cutoff) {
                file.delete()
                return@mapNotNull null
            }
            if (file.extension == "tmp") return@mapNotNull null
            runCatching { Json.decodeFromString<Session>(file.readText()) }.getOrNull()
        }.sortedByDescending { it.started }
        // PID 复用后，旧会话只能匹配下一次启动之前的记录。
        val nextStart = current?.let { mutableMapOf(it.pid to it.started) } ?: mutableMapOf()
        val endTimes = candidates.associate { it.id to (nextStart.put(it.pid, it.started) ?: Long.MAX_VALUE) }
        for (session in candidates) {
            if (session.report != null) return session
            val report = readFishnet(logDir(context), session.pid, session.started, endTimes.getValue(session.id))
            if (report != null) return session.copy(report = report)
        }
        if (candidates.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null

        val manager = context.getSystemService(ActivityManager::class.java) ?: return null
        // 系统退出记录可能晚于启动器的 onResume。
        val unresolved = candidates.toMutableSet()
        repeat(4) { attempt ->
            if (attempt > 0) delay(250)
            val exits = manager.getHistoricalProcessExitReasons(context.packageName, 0, 0)
            for (session in unresolved.toList()) {
                val exit = exits.firstOrNull {
                    it.pid == session.pid && it.processName == session.process &&
                        it.timestamp in session.started until endTimes.getValue(session.id)
                } ?: continue
                val message = fatalSignal(exit.reason, exit.status)
                if (message == null) {
                    unresolved.remove(session)
                    // A JVM crash may have persisted its report while the exit record was queried.
                    val file = File(dir, session.id)
                    val latest = runCatching { Json.decodeFromString<Session>(file.readText()) }.getOrNull()
                    if (latest?.report != null) return latest
                    file.delete()
                    continue
                }
                val trace = "$message\n${exit.description.orEmpty()}"
                return session.copy(report = Report(exit.timestamp, message, trace))
            }
            if (unresolved.isEmpty()) return null
        }
        return null
    }

    internal fun fatalSignal(reason: Int, status: Int): String? = when (reason) {
        ApplicationExitInfo.REASON_CRASH_NATIVE -> signals[status] ?: "Native crash (status $status)"
        ApplicationExitInfo.REASON_SIGNALED -> signals[status]
        else -> null
    }

    internal fun readFishnet(directory: File, pid: Int, started: Long, before: Long = Long.MAX_VALUE): Report? {
        val process = Regex("""\bpid:\s*$pid\s*,""")
        for (file in directory.listFiles().orEmpty()) {
            if (!file.isFile || file.lastModified() !in started until before || sharedLog.matches(file.name)) continue
            val text = runCatching {
                val bytes = ByteArray(minOf(file.length(), MAX_TRACE_SIZE.toLong()).toInt())
                DataInputStream(file.inputStream()).use { it.readFully(bytes) }
                String(bytes, Charsets.UTF_8)
            }.getOrNull() ?: continue
            if (!process.containsMatchIn(text)) continue
            val message = signalLine.find(text)?.value ?: continue
            return Report(file.lastModified(), message, text)
        }
        return null
    }

    private fun javaTrace(context: Context, error: Throwable): String {
        val trace = error.stackTraceToString()
        if (trace.length > MAX_TRACE_SIZE) {
            val suffix = "\n${context.getString(R.string.crash_logs_truncated_prefix)}"
            return trace.take(MAX_TRACE_SIZE - suffix.length) + suffix
        }
        val header = "\n\n${context.getString(R.string.crash_stacktrace_logs_section)}\n"
        val remaining = MAX_TRACE_SIZE - trace.length - header.length
        if (remaining <= 0) return trace
        val logs = runCatching { AppLogger.recentLogs().takeLast(remaining) }.getOrDefault("")
        return if (logs.isEmpty()) trace else trace + header + logs
    }

    private fun show(context: Context, session: Session) = with(context) {
        val report = requireNotNull(session.report)
        val type = report.exceptionClass ?: getString(R.string.crash_native_error_label)
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(report.time))
        val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }
            .getOrNull() ?: getString(R.string.crash_unknown)
        val details = buildString {
            appendLine("${getString(R.string.crash_time_occurred)}: $time")
            appendLine("${getString(R.string.crash_app_version)}: $version")
            appendLine("${getString(R.string.crash_device_model)}: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("${getString(R.string.crash_android_version)}: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("${getString(R.string.crash_error_type_label)}: $type")
            report.message?.let { appendLine("${getString(R.string.crash_error_message_label)}: $it") }
        }
        val trace = "${session.process} (pid ${session.pid})\n${report.trace}"
        CrashReportActivity.launch(context, trace, details, type, report.message, session.id)
    }
}
