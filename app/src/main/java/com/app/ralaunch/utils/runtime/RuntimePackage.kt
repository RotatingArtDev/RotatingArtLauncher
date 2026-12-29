package com.app.ralaunch.utils.runtime

import com.app.ralaunch.utils.extractor.ArchiveSource
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarConstants
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import org.apache.commons.io.input.BoundedInputStream
import org.tukaani.xz.XZInputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream

@Serializable
internal data class RuntimeManifest(
    val schemaVersion: Int,
    val type: RuntimeType,
    val version: String,
    val abi: String,
    val name: String,
    val author: String? = null
)

/** ZIP 负责随机访问清单，XZ 负责压缩整个运行时；安装时不落盘中间归档。 */
internal object RuntimePackage {
    private const val MANIFEST = "runtime.json"
    private const val PAYLOAD = "runtime.tar.xz"
    private const val MAX_TAR = 1024L * 1024 * 1024
    private val versionPattern = Regex("[0-9][A-Za-z0-9.+_-]{0,127}")

    fun preview(source: ArchiveSource, type: RuntimeType): RuntimeManifest =
        open(source) { zip -> readManifest(zip, type) }

    fun bundled(source: ArchiveSource, type: RuntimeType): BundledRuntime = open(source) { zip ->
        val manifest = readManifest(zip, type)
        // 中央目录中的 CRC 可识别同版本更新，无需在启动时读取整个载荷。
        val revision = "${zip.getEntry(MANIFEST).crc}-${zip.getEntry(PAYLOAD).crc}"
        BundledRuntime(source, manifest, revision)
    }

    fun extract(source: ArchiveSource, expected: RuntimeManifest, root: Path, progress: (Int) -> Unit) {
        open(source) { zip ->
            // SAF 文件在用户确认期间可能变化，必须从同一个 ZIP 重新核对清单再解包。
            require(readManifest(zip, expected.type) == expected)
            val payload = zip.getEntry(PAYLOAD)
            readChecked(zip, payload) { input ->
                val xz = XZInputStream(input.buffered(), 96 * 1024) // 解码器内存上限，单位 KiB
                val decoded = BoundedInputStream.builder().setInputStream(xz).setMaxCount(MAX_TAR + 1).get()
                TarArchiveInputStream(decoded).use { tar ->
                    unpack(tar, root) { progress((input.count * 100 / payload.size).toInt()) }
                    // TAR 结束标记可能早于 XZ 流尾，读完填充并触发 XZ 完整性检查。
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (decoded.read(buffer) != -1) require(decoded.count <= MAX_TAR)
                    require(decoded.count <= MAX_TAR)
                }
            }
        }
    }

    private fun unpack(tar: TarArchiveInputStream, root: Path, progress: () -> Unit) {
        val buffer = ByteArray(64 * 1024)
        var entries = 0
        while (true) {
            val entry = tar.nextEntry ?: break
            require(++entries <= 16384 && !entry.isSparse)
            require(entry.linkFlag == TarConstants.LF_NORMAL || entry.linkFlag == TarConstants.LF_OLDNORM ||
                entry.linkFlag == TarConstants.LF_DIR)
            val relative = entry.name.removePrefix("./").removeSuffix("/")
            if (relative.isEmpty() && entry.isDirectory) continue
            require('\\' !in relative && relative.split('/').none { it.isEmpty() || it == "." || it == ".." })
            val target = root.resolve(relative)
            if (entry.isDirectory) {
                Files.createDirectories(target)
                continue
            }
            require(entry.size in 0..MAX_TAR)
            Files.createDirectories(target.parent)
            Files.newOutputStream(target, CREATE_NEW).buffered().use { output ->
                var written = 0L
                while (true) {
                    val count = tar.read(buffer)
                    if (count == -1) break
                    output.write(buffer, 0, count)
                    written += count
                    progress()
                }
                require(written == entry.size)
            }
            if (entry.mode and 0x40 != 0) target.toFile().setExecutable(true)
        }
    }

    private fun <T> open(source: ArchiveSource, block: (ZipFile) -> T): T =
        source.openSeekableChannel().use { channel ->
            ZipFile.builder()
                .setSeekableByteChannel(channel)
                .setIgnoreLocalFileHeader(true)
                .get().use(block)
        }

    private fun readManifest(zip: ZipFile, type: RuntimeType): RuntimeManifest {
        require(zip.entries.asSequence().count() == 2)
        val payload = requireNotNull(zip.getEntry(PAYLOAD))
        require(!payload.isUnixSymlink && payload.size in 1..MAX_TAR && zip.canReadEntryData(payload))
        val entry = requireNotNull(zip.getEntry(MANIFEST))
        require(!entry.isUnixSymlink && entry.size in 1..65536L && zip.canReadEntryData(entry))
        val bytes = readChecked(zip, entry) { it.readBytes() }
        val manifest = Json.decodeFromString<RuntimeManifest>(bytes.decodeToString(throwOnInvalidSequence = true))
        require(manifest.schemaVersion == 1 && manifest.type == type)
        // 与 app/build.gradle.kts 当前发布的 ABI 一致。
        require(manifest.abi == "arm64-v8a" && versionPattern.matches(manifest.version))
        for (label in listOfNotNull(manifest.name, manifest.author)) {
            require(label.isNotBlank() && label.length <= 100 && label.none { it.isISOControl() })
        }
        return manifest
    }

    private fun <T> readChecked(zip: ZipFile, entry: ZipArchiveEntry, read: (BoundedInputStream) -> T): T {
        val crc = CRC32()
        val checked = CheckedInputStream(zip.getInputStream(entry), crc)
        return BoundedInputStream.builder().setInputStream(checked).setMaxCount(entry.size + 1).get().use { input ->
            val result = read(input)
            require(input.count == entry.size && crc.value == entry.crc)
            result
        }
    }
}
