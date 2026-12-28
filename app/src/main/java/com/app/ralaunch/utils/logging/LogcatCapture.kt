package com.app.ralaunch.utils.logging

import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import kotlin.concurrent.thread

// 通过管道读取，避免应用退出后 logcat 子进程仍能直接写入日志文件。
internal class LogcatCapture(
    directory: File,
    processName: String = "",
    private val pid: Int? = null,
    private val startProcess: (List<String>) -> Process = { command ->
        ProcessBuilder(command).redirectErrorStream(true).start()
    }
) {
    private val baseName = if (processName.isEmpty()) "logcat" else "logcat-$processName"
    private val current = File(directory, "$baseName.log")
    private val previous = File(directory, "$baseName.1.log")
    private var worker: Thread? = null
    private var process: Process? = null
    private var limit = 0L
    private var output: FileOutputStream? = null
    private var size = 0L

    @Synchronized
    fun files() = listOf(previous, current).filter { it.isFile }

    @Synchronized
    fun configure(enabled: Boolean, maxBytes: Long) {
        limit = maxBytes
        if (!enabled) {
            stop()
        } else if (worker == null) {
            // 不回读开启或清空之前的系统日志。
            val now = System.currentTimeMillis()
            val since = String.format(Locale.ROOT, "%d.%03d", now / 1000, now % 1000)
            worker = thread(start = false, name = "LogcatCapture", isDaemon = true) { capture(since) }
            worker?.start()
        }
    }

    @Synchronized
    fun clear() {
        stop()
        files().forEach { if (!it.delete()) Timber.w("Cannot delete ${it.name}") }
    }

    private fun stop() {
        worker = null
        process?.destroy()
        process = null
        val stream = output
        output = null
        try {
            stream?.close()
        } catch (e: IOException) {
            Timber.w(e, "Closing Logcat file failed")
        }
    }

    @Synchronized
    private fun append(session: Thread, bytes: ByteArray, count: Int): Boolean {
        // 清空或快速重新开启时，旧线程不能再写入或轮转新文件。
        if (worker !== session) return false
        if (output == null) size = current.length()
        if (size + count > limit) {
            output?.close()
            output = null
            if (!current.renameTo(previous)) throw IOException("Cannot rotate ${current.name}")
            size = 0L
        }
        val stream = output ?: FileOutputStream(current, true).also { output = it }
        stream.write(bytes, 0, count)
        size += count
        return true
    }

    private fun capture(since: String) {
        val session = Thread.currentThread()
        var child: Process? = null
        try {
            val command = mutableListOf(
                "/system/bin/logcat", "-b", "main,system,events,crash", "-v", "threadtime", "-T", since
            )
            // 主进程保留系统日志，子进程只抓取自己的 PID。
            if (pid != null) command += "--pid=$pid"
            child = startProcess(command)
            synchronized(this) {
                if (worker !== session) return
                process = child
            }
            child.inputStream.use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0 || !append(session, buffer, count)) break
                }
            }
            val status = child.waitFor()
            synchronized(this) {
                if (worker === session) Timber.w("Logcat stopped: $status")
            }
        } catch (e: Exception) {
            synchronized(this) {
                if (worker === session) Timber.e(e, "Logcat capture failed")
            }
        } finally {
            child?.destroy()
            synchronized(this) {
                if (worker === session) stop()
            }
        }
    }
}
