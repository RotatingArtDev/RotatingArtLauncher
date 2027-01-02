package com.app.ralaunch.utils.mods

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import net.jpountz.xxhash.XXHashFactory
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

private val contentRange = Regex("bytes (\\d+)-(\\d+)/(\\d+)", RegexOption.IGNORE_CASE)
private val strongTag = Regex("\"[!#-~]*\"")
private const val BUFFER_SIZE = 64 * 1024

private val File.validator get() = File(parentFile, "$name.etag")

internal fun discardModDownload(target: File) {
    target.validator.delete()
    target.delete()
}

internal suspend fun downloadMod(mod: RemoteMod, target: File, progress: (Long, Long) -> Unit) =
    downloadMod(mod, target, progress) { it.openConnection() as HttpURLConnection }

internal suspend fun downloadMod(
    mod: RemoteMod,
    target: File,
    progress: (Long, Long) -> Unit,
    open: (URL) -> HttpURLConnection
) {
    coroutineContext.ensureActive()
    var url = URL(mod.url)
    val validator = target.validator
    val tag = if (mod.hash == null && validator.isFile) validator.readText().takeIf(strongTag::matches) else null
    // 没有目录哈希时，仅在有强 ETag 可以校验同一资源时续传。
    var offset = if (mod.hash != null || tag != null) target.length() else 0L
    if (offset > 0 && mod.size > 0 && offset >= mod.size) {
        if (offset == mod.size && mod.hash != null && target.xxHash64() == mod.hash) {
            validator.delete()
            progress(offset, offset)
            return
        }
        offset = 0L
    }

    target.parentFile?.mkdirs()
    var redirects = 0
    while (true) {
        coroutineContext.ensureActive()
        if (url.protocol != "https") throw IOException("HTTPS required")
        val connection = open(url)
        val completed = coroutineScope {
            // 在 IO 线程上断开连接，让暂停也能中断阻塞的读取。
            val closer = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    connection.disconnect()
                }
            }
            try {
                connection.apply {
                    instanceFollowRedirects = false
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("Accept-Encoding", "identity")
                    if (offset > 0) {
                        setRequestProperty("Range", "bytes=$offset-")
                        if (tag != null) setRequestProperty("If-Range", tag)
                    }
                }
                when (val status = connection.responseCode) {
                    301, 302, 303, 307, 308 -> {
                        val location = connection.getHeaderField("Location") ?: throw IOException("HTTP $status")
                        if (++redirects > 5) throw IOException("Too many redirects")
                        url = URL(url, location)
                        false
                    }
                    416 -> {
                        if (offset == 0L) throw IOException("HTTP 416")
                        offset = 0L
                        false
                    }
                    200, 206 -> {
                        if (status == 200) offset = 0L
                        else if (offset == 0L) throw IOException("Unexpected partial response")
                        connection.save(mod, target, offset, tag, progress)
                        true
                    }
                    else -> throw IOException("HTTP $status")
                }
            } finally {
                closer.cancel()
            }
        }
        if (completed) break
    }
    if (mod.hash != null && target.xxHash64() != mod.hash) {
        discardModDownload(target)
        throw IOException("XXH64 mismatch")
    }
    validator.delete()
}

private suspend fun HttpURLConnection.save(
    mod: RemoteMod,
    target: File,
    offset: Long,
    tag: String?,
    progress: (Long, Long) -> Unit
) {
    if (contentEncoding != null && !contentEncoding.equals("identity", ignoreCase = true)) {
        throw IOException("Unexpected encoding: $contentEncoding")
    }
    val length = contentLengthLong
    val responseTag = getHeaderField("ETag")
    val total = if (offset > 0) {
        val (start, end, size) = contentRange.matchEntire(getHeaderField("Content-Range").orEmpty())?.destructured
            ?: throw IOException("Invalid Content-Range")
        val total = size.toLongOrNull() ?: throw IOException("Invalid range size")
        if (start.toLongOrNull() != offset || end.toLongOrNull() != total - 1 || total <= offset ||
            (tag != null && responseTag != null && tag != responseTag)
        ) throw IOException("Mismatched range response")
        total
    } else {
        mod.size.takeIf { it > 0 } ?: length.coerceAtLeast(0)
    }
    if ((mod.size > 0 && mod.size != total) || (length >= 0 && length != total - offset)) {
        throw IOException("Size mismatch")
    }

    coroutineContext.ensureActive()
    inputStream.use { input ->
        FileOutputStream(target, offset > 0).use { output ->
            if (offset == 0L) {
                java.nio.file.Files.deleteIfExists(target.validator.toPath())
                if (mod.hash == null && responseTag != null && strongTag.matches(responseTag)) {
                    target.validator.writeText(responseTag)
                }
            }
            val buffer = ByteArray(BUFFER_SIZE)
            var done = offset
            var lastUpdate = 0L
            progress(done, total)
            while (true) {
                coroutineContext.ensureActive()
                val count = input.read(buffer)
                coroutineContext.ensureActive()
                if (count < 0) break
                if (total > 0 && count > total - done) throw IOException("Oversized response")
                output.write(buffer, 0, count)
                done += count
                val now = System.nanoTime()
                if (done == total || lastUpdate == 0L || now - lastUpdate >= 100_000_000L) {
                    progress(done, total)
                    lastUpdate = now
                }
            }
            if (done == 0L || (total > 0 && done != total)) throw IOException("Incomplete download")
            if (total == 0L) progress(done, done)
        }
    }
}

private suspend fun File.xxHash64(): String = XXHashFactory.safeInstance().newStreamingHash64(0L).use { hash ->
    inputStream().use { input ->
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            coroutineContext.ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            hash.update(buffer, 0, count)
        }
    }
    hash.value.toULong().toString(16).padStart(16, '0')
}
