package com.app.ralaunch.utils.controls

import com.app.ralaunch.models.ControlLayout
import com.app.ralaunch.models.ControlPackInfo
import com.app.ralaunch.strings.StringsResource.Strings
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import kotlin.io.path.createDirectories
import kotlin.io.path.inputStream
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.isRegularFile
import kotlin.io.path.isSymbolicLink
import kotlin.io.path.outputStream
import kotlin.io.path.relativeTo
import kotlin.io.path.walk

/** 仅处理 ZIP 格式；解压目标必须是独立的空暂存目录。 */
internal object ControlPackArchive {
    fun extract(source: Path, destination: Path): ControlPackInfo {
        ZipFile.builder().setPath(source).get().use { zip ->
            val entries = zip.entries.asSequence().map { entry ->
                val name = entry.name.replace('\\', '/')
                require(!name.startsWith('/') && ".." !in name.split('/') && !entry.isUnixSymlink) {
                    Strings.controlPack.unsafeEntry(entry.name)
                }
                entry to name
            }.toList()
            val manifest = ControlPackInfo.MANIFEST_FILE_NAME
            val prefix = if (entries.any { it.second == manifest }) "" else {
                val nested = entries.singleOrNull { (_, name) ->
                    name.endsWith("/$manifest") && name.count { it == '/' } == 1
                } ?: error(Strings.controlPack.missingManifest)
                nested.second.removeSuffix(manifest)
            }
            for ((entry, name) in entries) {
                if (!name.startsWith(prefix) || name == prefix) continue
                val target = destination.resolve(name.removePrefix(prefix)).normalize()
                require(target.startsWith(destination)) { Strings.controlPack.unsafeEntry(name) }
                if (entry.isDirectory) {
                    target.createDirectories()
                } else {
                    target.parent.createDirectories()
                    // 不覆盖已解压的同名文件（包括路径归一化后的别名）。
                    zip.getInputStream(entry).use { input ->
                        target.outputStream(CREATE_NEW).use { input.copyTo(it) }
                    }
                }
            }
        }
        val info = requireNotNull(ControlPackInfo.fromFile(destination.resolve(ControlPackInfo.MANIFEST_FILE_NAME))) {
            Strings.controlPack.invalidManifest
        }
        val layout = destination.resolve(ControlPackInfo.LAYOUT_FILE_NAME)
        require(layout.isRegularFile() && ControlLayout.loadFrom(layout) != null) {
            Strings.controlPack.invalidLayout
        }
        return info
    }

    fun write(directory: Path, target: Path) {
        require(!target.toAbsolutePath().parent.toRealPath().startsWith(directory) && !target.isSymbolicLink()) {
            Strings.controlPack.invalidDirectory(target.toString())
        }
        ZipArchiveOutputStream(target.outputStream()).use { zip ->
            directory.walk().filter { it.isRegularFile(NOFOLLOW_LINKS) }.forEach { file ->
                val name = file.relativeTo(directory).invariantSeparatorsPathString
                zip.putArchiveEntry(ZipArchiveEntry(name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeArchiveEntry()
            }
        }
    }
}
