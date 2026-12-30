package com.app.ralaunch.utils.runtime

import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.RALApp
import com.app.ralaunch.config.AppConfig
import com.app.ralaunch.config.AppConstants
import com.app.ralaunch.utils.GameManager
import com.app.ralaunch.utils.extractor.ArchiveSource
import com.app.ralaunch.utils.runtime.coreclr.CoreClrRuntime
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.io.path.isRegularFile

/*******************************************************************************
 * RotatingArtLauncher - RuntimeManager
 *
 * This file is part of the RotatingArtLauncher project.
 *
 * Copyright (C) 2026 RotatingArtLauncher Contributors
 *
 * Created by: eternalfuture-e38299 (2026/7/31)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *******************************************************************************/

object RuntimeManager {

    data class InstalledRuntime(
        val type: RuntimeType,
        val version: String,
        val rootPath: Path
    )

    private val backends = mapOf(
        RuntimeType.CORECLR to CoreClrRuntime
    )
    val supportedTypes: Set<RuntimeType> get() = backends.keys

    internal fun backend(type: RuntimeType): RuntimeBackend? = backends[type]

    private lateinit var runtimesRootPath: Path

    fun initialize(
        runtimesRootPath: Path = RALApp.context().filesDir.toPath().resolve(AppConstants.Dirs.RUNTIMES)
    ) {
        this.runtimesRootPath = runtimesRootPath.toAbsolutePath().normalize()
    }

    fun getRuntimesRootPath(): Path {
        return runtimesRootPath
    }

    fun getRuntimeTypeRootPath(type: RuntimeType): Path {
        return getRuntimesRootPath().resolve(type.dirName)
    }

    fun getRuntimeInstallPath(type: RuntimeType, version: String): Path {
        return getRuntimeTypeRootPath(type).resolve(version.trim())
    }

    fun getInstalledRuntimes(type: RuntimeType): List<InstalledRuntime> {
        val backend = backend(type)
        return getRuntimeTypeRootPath(type).toFile().listFiles().orEmpty()
            .filter { it.isDirectory }
            .filter { backend?.isValid(it.toPath(), it.name) ?: !it.list().isNullOrEmpty() }
            .map { InstalledRuntime(type, it.name, it.toPath()) }
            .sortedWith { left, right -> compareVersions(right.version, left.version) }
    }

    fun getInstalledVersions(type: RuntimeType): List<String> {
        return getInstalledRuntimes(type).map { it.version }
    }

    fun getSelectedRuntime(type: RuntimeType, version: String? = null): InstalledRuntime? {
        val installed = getInstalledRuntimes(type)
        val resolved = resolveVersion(installed.map { it.version }, getSelectedRuntimeVersion(type), version)
        return installed.firstOrNull { it.version == resolved }
    }

    internal fun requireInstalled(path: Path, runtime: RuntimeSelection): InstalledRuntime {
        check(runtime.type in supportedTypes) { Strings.runtime.unsupported(runtime.type.displayName) }
        require(path.isRegularFile()) { Strings.runtime.executableMissing(path) }
        return checkNotNull(getSelectedRuntime(runtime.type, runtime.version)) {
            Strings.runtime.missingInstallation(runtime.type.displayName)
        }
    }

    private fun sealContents(root: Path) {
        // Android 17 (target 37) 的 System.load() 拒绝可写文件。保留原有执行位。
        Files.walk(root).use { paths ->
            paths.filter { it != root }.forEach { path ->
                check(path.toFile().setReadOnly()) { "Cannot make runtime read-only: $path" }
            }
        }
    }

    @OptIn(ExperimentalPathApi::class)
    internal fun deleteRuntimeTree(root: Path) {
        // 删除只需要目录写权限，不必让库文件重新可写。
        Files.walk(root).use { paths ->
            paths.filter { Files.isDirectory(it, NOFOLLOW_LINKS) }.forEach { dir ->
                check(dir.toFile().setWritable(true)) { "Cannot unlock runtime directory: $dir" }
            }
        }
        root.deleteRecursively()
    }

    /** 界面与实际启动共用：单次指定 > 全局选择 > 最新安装版本。 */
    fun resolveVersion(installed: List<String>, selected: String?, requested: String? = null): String? =
        requested?.trim()?.takeIf { it in installed }
            ?: selected?.trim()?.takeIf { it in installed }
            ?: installed.firstOrNull()

    fun getSelectedRuntimeVersion(type: RuntimeType): String? {
        val selected = when (type) {
            RuntimeType.CORECLR -> AppConfig.c.selectedDotnetRuntimeVersion
            RuntimeType.MONO -> AppConfig.c.selectedMonoRuntimeVersion
            RuntimeType.BOX64 -> AppConfig.c.selectedBox64RuntimeVersion
        }.trim()

        return selected.ifBlank { null }
    }

    fun setSelectedRuntimeVersion(type: RuntimeType, version: String) {
        val normalizedVersion = version.trim()
        AppConfig.updateSave {
            when (type) {
                RuntimeType.CORECLR -> it.copy(selectedDotnetRuntimeVersion = normalizedVersion)
                RuntimeType.MONO -> it.copy(selectedMonoRuntimeVersion = normalizedVersion)
                RuntimeType.BOX64 -> it.copy(selectedBox64RuntimeVersion = normalizedVersion)
            }
        }
    }

    /** 手动导入不覆盖已有版本，也不更改全局选择。 */
    internal fun install(source: ArchiveSource, manifest: RuntimeManifest) =
        installPackage(source, manifest, bundled = null) {}

    internal fun installBundled(bundle: BundledRuntime, progress: (Int) -> Unit): String =
        installPackage(bundle.source, bundle.manifest, bundle, progress)

    private fun installPackage(
        source: ArchiveSource, manifest: RuntimeManifest, bundled: BundledRuntime?, progress: (Int) -> Unit
    ): String {
        val backend = requireNotNull(backend(manifest.type))
        val directory = Files.createDirectories(getRuntimeTypeRootPath(manifest.type))
        val destination = directory.resolve(manifest.version).normalize()
        require(destination.parent == directory)
        if (bundled == null && Files.exists(destination)) throw FileAlreadyExistsException(destination.toString())
        val staging = Files.createTempDirectory(getRuntimesRootPath(), ".import-")
        val backup = staging.resolve("previous")
        try {
            val payload = Files.createDirectory(staging.resolve("runtime"))
            RuntimePackage.extract(source, manifest, payload, progress)
            if (bundled == null) require(backend.canImport(payload, manifest.version))
            else bundled.prepareCommit(payload)
            sealContents(payload)
            progress(100) // 最后一次取消检查；之后必须完成提交或回滚。
            // 移动目录可能需要写入 ..，仅在移动期间保留版本根目录的写权限。
            val replace = bundled != null && Files.exists(destination)
            if (replace) {
                require(Files.isDirectory(destination, NOFOLLOW_LINKS))
                check(destination.toFile().setWritable(true))
                try {
                    Files.move(destination, backup)
                } catch (e: Exception) {
                    destination.toFile().setReadOnly()
                    throw e
                }
            }
            try {
                Files.move(payload, destination)
                check(destination.toFile().setReadOnly()) { "Cannot make runtime read-only: $destination" }
            } catch (e: Exception) {
                if (Files.notExists(payload)) Files.move(destination, payload)
                if (replace) {
                    Files.move(backup, destination)
                    check(destination.toFile().setReadOnly())
                }
                throw e
            }
            if (replace) deleteRuntimeTree(backup)
            return manifest.version
        } finally {
            // 若回滚也失败，保留原安装以便恢复。
            if (Files.notExists(backup)) deleteRuntimeTree(staging)
        }
    }

    fun pinnedVersions(type: RuntimeType): Set<String> =
        GameManager.currentGames.mapNotNullTo(mutableSetOf()) { game ->
            game.runtime.takeIf { it.type == type }?.version?.trim()
        }

    fun remove(type: RuntimeType, version: String) {
        val installed = getInstalledRuntimes(type)
        val target = installed.single { it.version == version }
        val active = resolveVersion(installed.map { it.version }, getSelectedRuntimeVersion(type))
        check(version != active && version !in pinnedVersions(type))
        deleteRuntimeTree(target.rootPath)
    }
}

internal fun compareVersions(left: String, right: String): Int {
    val leftParts = left.split(".").map { it.toIntOrNull() ?: 0 }
    val rightParts = right.split(".").map { it.toIntOrNull() ?: 0 }
    val maxLength = maxOf(leftParts.size, rightParts.size)
    for (index in 0 until maxLength) {
        val leftPart = leftParts.getOrElse(index) { 0 }
        val rightPart = rightParts.getOrElse(index) { 0 }
        if (leftPart != rightPart) {
            return leftPart.compareTo(rightPart)
        }
    }
    return 0
}
