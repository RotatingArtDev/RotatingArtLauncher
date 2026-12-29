package com.app.ralaunch.utils.extractor

import android.app.Application
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.channels.NonWritableChannelException
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.nio.file.Files
import java.nio.file.Path

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AssetExtractorTest {
    private lateinit var tempDir: Path

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("asset-extractor-test")
    }

    @After
    fun tearDown() {
        tempDir.toFile().deleteRecursively()
    }

    @Test
    fun assetChannelSeeksWithinApkEntryOnly() {
        val apk = Files.write(tempDir.resolve("sample.apk"), byteArrayOf(9, 9, 1, 2, 3, 9))
        val file = FileChannel.open(apk)
        AssetChannel(file, 2, 3).use { channel ->
            val dst = ByteBuffer.allocate(6)
            dst.position(1)
            assertEquals(3L, channel.size())
            assertEquals(3, channel.read(dst))
            assertEquals(-1, channel.read(dst))
            assertEquals(2, channel.position(1).read(dst))
            assertArrayEquals(byteArrayOf(0, 1, 2, 3, 2, 3), dst.array())
            assertThrows(IllegalArgumentException::class.java) { channel.position(-1) }
            assertThrows(NonWritableChannelException::class.java) { channel.write(dst) }
        }
        assertFalse(file.isOpen)
    }

    @Test
    fun copiesBundledAssetToFile() {
        val target = tempDir.resolve("runtime.data")
        val expected = RuntimeEnvironment.getApplication().assets
            .open("dotnet.zip")
            .use { it.readBytes() }

        AssetExtractor.copyAssetToFile(
            RuntimeEnvironment.getApplication(),
            "dotnet.zip",
            target
        )

        assertArrayEquals(expected, Files.readAllBytes(target))
    }
}
