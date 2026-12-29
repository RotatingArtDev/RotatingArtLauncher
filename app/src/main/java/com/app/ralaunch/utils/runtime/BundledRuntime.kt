package com.app.ralaunch.utils.runtime

import android.content.Context
import com.app.ralaunch.utils.extractor.ArchiveSource
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/** 与运行时一起提交修订号，避免安装失败或进程退出后留下虚假的成功标记。 */
internal data class BundledRuntime(
    val source: ArchiveSource,
    val manifest: RuntimeManifest,
    val revision: String
) {
    val type get() = manifest.type
    val version get() = manifest.version
    val root: Path get() = RuntimeManager.getRuntimeInstallPath(type, version)

    enum class Status { MISSING, CORRUPTED, OUTDATED, READY }

    fun status(): Status {
        if (!Files.isDirectory(root)) return Status.MISSING
        if (!validPayload(root)) return Status.CORRUPTED
        val marker = root.resolve(MARKER).toFile()
        if (!marker.isFile || marker.length() != revision.length.toLong()) return Status.OUTDATED
        return try {
            if (marker.readText() == revision) Status.READY else Status.OUTDATED
        } catch (_: IOException) {
            Status.OUTDATED
        }
    }

    fun prepareCommit(payload: Path) {
        require(validPayload(payload)) { "Invalid ${type.displayName} $version" }
        Files.createFile(payload.resolve(MARKER)).toFile().writeText(revision)
    }

    private fun validPayload(path: Path): Boolean {
        val backend = requireNotNull(RuntimeManager.backend(type))
        return backend.canImport(path, version) && backend.criticalFiles(path, version).all { (file, minimum) ->
            Files.isReadable(file) && file.toFile().length() >= minimum
        }
    }

    companion object {
        private const val MARKER = ".ral-revision"

        // 只注册必需的内置包；版本、ABI 和修订号均来自包本身。
        fun required(context: Context) = listOf(
            RuntimePackage.bundled(ArchiveSource.AssetSource(context.assets, "dotnet.zip"), RuntimeType.CORECLR)
        )
    }
}
