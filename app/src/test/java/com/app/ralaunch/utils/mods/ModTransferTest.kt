package com.app.ralaunch.utils.mods

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class ModTransferTest {
    @get:Rule val temp = TemporaryFolder()
    private val target get() = File(temp.root, "mod.part")
    private val mod = RemoteMod("Test", "1", "https://example.com/mod", 3L, hash = "44bc2cf5ad770999")

    private class Response(
        private val code: Int,
        private val body: String = "",
        private vararg val headers: Pair<String, String>
    ) : HttpURLConnection(URL("https://example.com/mod")) {
        var closed = false
        override fun getResponseCode() = code
        override fun getHeaderField(name: String?) = headers.firstOrNull { it.first.equals(name, true) }?.second
        override fun getInputStream() = body.byteInputStream()
        override fun connect() = Unit
        override fun disconnect() { closed = true }
        override fun usingProxy() = false
    }

    @Test fun interruptedDownloadResumesAndChecksWholeFile() = runBlocking {
        val interrupted = Response(200, "a", "Content-Length" to "3")
        val first = runCatching { downloadMod(mod, target, { _, _ -> }) { interrupted } }
        assertTrue(first.exceptionOrNull() is IOException)
        assertTrue(interrupted.closed)
        assertEquals("a", target.readText())

        val resumed = Response(206, "bc", "Content-Range" to "bytes 1-2/3", "Content-Length" to "2")
        val updates = mutableListOf<Pair<Long, Long>>()
        downloadMod(mod, target, { done, size -> updates.add(done to size) }) { resumed }
        assertEquals("identity", resumed.getRequestProperty("Accept-Encoding"))
        assertEquals("bytes=1-", resumed.getRequestProperty("Range"))
        assertEquals(listOf(1L to 3L, 3L to 3L), updates)
        assertEquals("abc", target.readText())
        assertTrue(resumed.closed)
        downloadMod(mod, target, { _, _ -> }) { error("Already complete") }
    }

    @Test fun ignoredOrUnsatisfiableRangesRestartWithoutAppending() = runBlocking {
        target.writeText("ab")
        val full = Response(200, "abc")
        downloadMod(mod, target, { _, _ -> }) { full }
        assertEquals("bytes=2-", full.getRequestProperty("Range"))
        assertEquals("abc", target.readText())

        target.writeText("x")
        val retry = Response(200, "abc")
        val replies = ArrayDeque(listOf(Response(416), retry))
        downloadMod(mod, target, { _, _ -> }) { replies.removeFirst() }
        assertNull(retry.getRequestProperty("Range"))
        assertEquals("abc", target.readText())
    }

    @Test fun wrongOffsetOrSizeDoesNotAlterPrefix() = runBlocking {
        target.writeText("a")
        for (reply in listOf(
            Response(206, "bc"),
            Response(206, "bc", "Content-Range" to "bytes 0-1/3"),
            Response(206, "bc", "Content-Range" to "bytes 1-3/4"),
            Response(206, "bc", "Content-Range" to "bytes 1-2/3", "Content-Length" to "3"),
            Response(200, "abcd", "Content-Length" to "4"),
            Response(500)
        )) {
            val result = runCatching { downloadMod(mod, target, { _, _ -> }) { reply } }
            assertTrue(result.exceptionOrNull() is IOException)
            assertEquals("a", target.readText())
        }
    }

    @Test fun corruptedPrefixIsDiscardedAfterChecksumFailure() = runBlocking {
        target.writeText("x")
        val result = runCatching {
            downloadMod(mod, target, { _, _ -> }) { Response(206, "bc", "Content-Range" to "bytes 1-2/3") }
        }
        assertTrue(result.exceptionOrNull() is IOException)
        assertFalse(target.exists())
    }

    @Test fun cancellationPersistsStrongValidatorWhenHashIsUnavailable() = runBlocking {
        val unverified = mod.copy(hash = null)
        val first = Response(200, "a", "ETag" to "\"v1\"")
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            downloadMod(unverified, target, { done, _ -> if (done == 1L) cancel() }) { first }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertTrue(first.closed)
        assertEquals("a", target.readText())
        val resumed = Response(206, "bc", "Content-Range" to "bytes 1-2/3", "ETag" to "\"v1\"")
        downloadMod(unverified, target, { _, _ -> }) { resumed }
        assertEquals("\"v1\"", resumed.getRequestProperty("If-Range"))
        assertEquals("bytes=1-", resumed.getRequestProperty("Range"))
        assertEquals("abc", target.readText())
        assertEquals(listOf(target), temp.root.listFiles()!!.toList())
    }

    @Test fun unknownLengthAndNoValidatorRestartFromZero() = runBlocking {
        target.writeText("stale")
        val full = Response(200, "abc")
        val updates = mutableListOf<Pair<Long, Long>>()
        downloadMod(mod.copy(size = 0, hash = null), target, { n, size -> updates.add(n to size) }) { full }
        assertNull(full.getRequestProperty("Range"))
        assertEquals(0L to 0L, updates.first())
        assertEquals(3L to 3L, updates.last())
        assertEquals("abc", target.readText())
    }

    @Test fun rejectsInsecureRedirectBeforeOpeningIt() = runBlocking {
        val redirect = Response(302, "", "Location" to "http://example.com/file")
        val result = runCatching {
            downloadMod(mod, target, { _, _ -> }) { url ->
                assertEquals(mod.url, url.toString())
                redirect
            }
        }
        assertTrue(result.exceptionOrNull() is IOException)
        assertFalse(redirect.instanceFollowRedirects)
        assertTrue(redirect.closed)
        assertFalse(target.exists())
    }
}
