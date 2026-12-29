package com.app.ralaunch.utils.runtime

import com.app.ralaunch.utils.extractor.ArchiveSource
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.tar.TarConstants
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayOutputStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RuntimePackageTest {
    @get:Rule val folder = TemporaryFolder()
    private val type = RuntimeType.CORECLR
    private val manifest = """{"schemaVersion":1,"type":"CORECLR","version":"10.0.16","abi":"arm64-v8a","name":"测试包","author":"Test"}"""
    private val shared = "shared/Microsoft.NETCore.App/10.0.16/"
    private val libraries = listOf("host/fxr/10.0.16/libhostfxr.so") + listOf(
        "libhostpolicy.so", "libcoreclr.so", "libclrjit.so", "libSystem.Native.so",
        "libSystem.Security.Cryptography.Native.Android.so"
    ).map { shared + it }

    @Before fun setup() {
        RuntimeManager.initialize(folder.newFolder("runtimes").toPath())
    }

    private fun archive(
        json: String? = manifest, files: List<String> = libraries,
        link: Boolean = false, extra: Boolean = false, payloadName: String = "runtime.tar.xz"
    ): ArchiveSource {
        val path = folder.newFile().toPath()
        val buffer = ByteArrayOutputStream()
        TarArchiveOutputStream(XZOutputStream(buffer, LZMA2Options(0))).use { tar ->
            for (file in files) {
                val content = file.toByteArray()
                tar.putArchiveEntry(TarArchiveEntry(file).apply { size = content.size.toLong() })
                tar.write(content)
                tar.closeArchiveEntry()
            }
            if (link) {
                tar.putArchiveEntry(TarArchiveEntry("link", TarConstants.LF_SYMLINK).apply { linkName = "../outside" })
                tar.closeArchiveEntry()
            }
        }
        ZipOutputStream(Files.newOutputStream(path)).use { zip ->
            val bytes = buffer.toByteArray()
            zip.putNextEntry(ZipEntry(payloadName).apply {
                method = ZipEntry.STORED
                size = bytes.size.toLong()
                crc = java.util.zip.CRC32().apply { update(bytes) }.value
            })
            zip.write(bytes)
            // 刻意将清单放在最后，预览不依赖文件顺序。
            if (json != null) {
                zip.putNextEntry(ZipEntry("runtime.json"))
                zip.write(json.toByteArray())
            }
            if (extra) zip.putNextEntry(ZipEntry("outside"))
        }
        return ArchiveSource.of(path)
    }

    @Test fun `preview writes nothing and nested import does not replace versions`() {
        val source = archive()
        val metadata = RuntimePackage.preview(source, type)
        assertEquals("测试包", metadata.name)
        assertEquals("Test", metadata.author)
        assertEquals(0, RuntimeManager.getRuntimesRootPath().toFile().list()!!.size)
        assertEquals("10.0.16", RuntimeManager.install(source, metadata))
        assertEquals(listOf("10.0.16"), RuntimeManager.getInstalledVersions(type))
        assertThrows(FileAlreadyExistsException::class.java) { RuntimeManager.install(source, metadata) }
    }

    @Test fun `preview rejects legacy malformed oversized incompatible and unsafe metadata`() {
        assertThrows(IllegalArgumentException::class.java) { RuntimePackage.preview(archive(extra = true), type) }
        assertThrows(IllegalArgumentException::class.java) { RuntimePackage.preview(archive(payloadName = "runtime/data"), type) }
        for (json in listOf(null, "{", " ".repeat(65537), manifest.replace("CORECLR", "MONO"),
            manifest.replace("arm64-v8a", "x86_64"), manifest.replace(":1,", ":2,"),
            manifest.replace("10.0.16", "../escape"))) {
            assertThrows(IllegalArgumentException::class.java) { RuntimePackage.preview(archive(json), type) }
        }
    }

    @Test fun `installation rejects changed metadata wrong layouts missing libraries and traversal without residue`() {
        val metadata = RuntimePackage.preview(archive(), type)
        for (source in listOf(archive(manifest.replace("Test", "Other")), archive(files = libraries.dropLast(1)),
            archive(files = libraries.drop(1)), archive(files = libraries + "host/fxr/11.0.0/libhostfxr.so"),
            archive(files = libraries + "../../escape"), archive(link = true))) {
            assertThrows(IllegalArgumentException::class.java) { RuntimeManager.install(source, metadata) }
        }
        val wrongVersion = archive(manifest.replace("10.0.16", "10.0.17"))
        assertThrows(IllegalArgumentException::class.java) {
            RuntimeManager.install(wrongVersion, RuntimePackage.preview(wrongVersion, type))
        }
        assertFalse(RuntimeManager.getRuntimesRootPath().resolve("escape").toFile().exists())
        assertEquals(listOf("dotnet"), RuntimeManager.getRuntimesRootPath().toFile().list()!!.toList())
        assertEquals(emptyList<String>(), RuntimeManager.getInstalledVersions(type))
    }

    @Test fun `preview skips payload but installation checks its CRC`() {
        val source = archive()
        val path = java.io.File(source.toString()).toPath()
        // 只修改第一个中央目录条目的 CRC，保持 XZ 流完好。
        val bytes = Files.readAllBytes(path)
        val zip = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val directory = zip.getInt(bytes.size - 22 + 16)
        assertEquals(0x02014b50, zip.getInt(directory))
        bytes[directory + 16]++
        Files.write(path, bytes)
        val metadata = RuntimePackage.preview(source, type)
        assertEquals("10.0.16", metadata.version)
        assertThrows(IllegalArgumentException::class.java) {
            RuntimePackage.extract(source, metadata, folder.newFolder().toPath()) {}
        }
    }

    @Test fun `bundled package installs and supports reinitialization`() {
        val source = ArchiveSource.of(java.io.File("src/main/assets/dotnet.zip").toPath())
        val metadata = RuntimePackage.preview(source, type)
        java.util.zip.ZipFile(source.toString()).use { zip ->
            assertEquals(ZipEntry.STORED, zip.getEntry("runtime.tar.xz").method)
        }
        repeat(2) {
            assertEquals(metadata.version, RuntimeManager.installBundled(type, source) {})
            assertEquals(listOf(metadata.version), RuntimeManager.getInstalledVersions(type))
        }
    }
}
