package com.app.ralaunch.utils.controls

import android.graphics.BitmapFactory
import com.app.ralaunch.config.AppConstants
import com.app.ralaunch.jsonconfig.ControlPackManagerStateFlowJsonConfigGenerated
import com.app.ralaunch.models.ControlLayout
import com.app.ralaunch.models.ControlPackInfo
import com.app.ralaunch.models.ControlPackManagerState
import com.app.ralaunch.strings.StringsResource.Strings
import timber.log.Timber
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.util.UUID
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteExisting
import kotlin.io.path.deleteIfExists
import kotlin.io.path.deleteRecursively
import kotlin.io.path.extension
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.moveTo
import kotlin.io.path.name
import kotlin.io.path.useDirectoryEntries

/** 管理 installed/ 下的文件。写入由 ControlPackManager 串行调用。 */
@OptIn(ExperimentalPathApi::class)
internal class ControlPackStorage(val root: Path) {
    val installed = root.resolve(ControlPackManager.INSTALLED_DIR_NAME).createDirectories()

    init {
        require(installed.isDirectory(NOFOLLOW_LINKS)) { Strings.controlPack.invalidDirectory(installed.toString()) }
    }

    private val settingsFile = root.resolve(AppConstants.Files.CONTROL_PACK_MANAGER)
    private val config = object : ControlPackManagerStateFlowJsonConfigGenerated() {}

    fun loadSettings(): ControlPackManagerState {
        config.load(settingsFile.toFile())
        return config.value
    }

    fun saveSettings(settings: ControlPackManagerState): Unit = staged { work ->
        val temp = work.resolve(settingsFile.fileName)
        config.update { settings }
        check(config.save(temp.toFile())) { Strings.controlPack.saveStateFailed }
        temp.moveTo(settingsFile, overwrite = true)
    }

    fun path(id: String): Path {
        require(id.isNotBlank() && id != "." && id != ".." && '/' !in id && '\\' !in id) {
            Strings.controlPack.invalidId(id)
        }
        return installed.resolve(id)
    }

    fun directory(id: String): Path {
        val dir = path(id)
        require(dir.toRealPath() == dir && dir.isDirectory(NOFOLLOW_LINKS)) {
            Strings.controlPack.invalidDirectory(id)
        }
        return dir
    }

    fun scan(): List<ControlPackInfo> = installed.useDirectoryEntries { stream ->
        stream.mapNotNull { dir ->
            if (!dir.isDirectory(NOFOLLOW_LINKS)) return@mapNotNull null
            val manifest = dir.resolve(ControlPackInfo.MANIFEST_FILE_NAME)
            val info = if (manifest.isRegularFile(NOFOLLOW_LINKS)) ControlPackInfo.fromFile(manifest) else null
            if (info == null || info.id != dir.name || info.id.isBlank() || '\\' in info.id) {
                Timber.w("Skipping invalid control pack directory: %s", dir)
                null
            } else info
        }.sortedBy { it.id }.toList()
    }

    fun layout(id: String): ControlLayout? = try {
        val file = directory(id).resolve(ControlPackInfo.LAYOUT_FILE_NAME)
        if (file.isRegularFile(NOFOLLOW_LINKS)) ControlLayout.loadFrom(file)?.also { it.id = id } else null
    } catch (e: Exception) {
        Timber.e(e, "Failed to load pack layout: %s", id)
        null
    }

    fun assets(id: String, create: Boolean = false): Path? {
        val dir = path(id).takeIf { it.isDirectory(NOFOLLOW_LINKS) } ?: return null
        val assets = dir.resolve(ControlPackInfo.ASSETS_DIR_NAME)
        if (create) assets.createDirectories()
        return assets.takeIf { it.isDirectory(NOFOLLOW_LINKS) }
    }

    fun icon(id: String): Path? = path(id).takeIf { it.isDirectory(NOFOLLOW_LINKS) }
        ?.resolve(ControlPackInfo.ICON_FILE_NAME)?.takeIf { it.isRegularFile(NOFOLLOW_LINKS) }

    fun previews(info: ControlPackInfo): List<Path> {
        val dir = path(info.id)
        if (!dir.isDirectory(NOFOLLOW_LINKS)) return emptyList()
        val names = info.previewImagePaths.ifEmpty { listOf("preview.jpg", "preview.png", "preview.webp") }
        return names.mapNotNull { name ->
            runCatching {
                val file = dir.resolve(name).normalize()
                file.takeIf { it.startsWith(dir) && it.isRegularFile() && it.toRealPath().startsWith(dir) }
            }.getOrNull()
        }
    }

    /** 与元数据、ID 一起提交。只删除原包中确实用作预览的图片，不触碰图标和控件纹理。 */
    fun editPreviews(
        current: ControlPackInfo,
        removed: List<Path>,
        added: List<() -> InputStream>,
        commit: (List<String>) -> Unit
    ) {
        if (removed.isEmpty() && added.isEmpty()) return commit(current.previewImagePaths)
        val dir = directory(current.id)
        val existing = previews(current).distinct()
        val retained = (existing - removed.toSet()).map { dir.relativize(it).toString() }
        val assets = dir.resolve(ControlPackInfo.ASSETS_DIR_NAME)
        val icons = setOf(dir.resolve(ControlPackInfo.ICON_FILE_NAME), dir.resolve(current.iconPath).normalize())
        val formats = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "avif", "bmp", "img")
        staged { work ->
            val incoming = added.map { open ->
                val file = work.resolve(UUID.randomUUID().toString())
                val extension = try {
                    open().use { Files.copy(it, file) }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.toString(), bounds)
                    require(bounds.outWidth > 0 && bounds.outHeight > 0)
                    when (bounds.outMimeType) {
                        "image/jpeg" -> "jpg"
                        "image/png" -> "png"
                        "image/webp" -> "webp"
                        "image/gif" -> "gif"
                        "image/heif", "image/heic" -> "heic"
                        "image/avif" -> "avif"
                        else -> "img"
                    }
                } catch (e: Exception) {
                    throw IllegalArgumentException(Strings.game.iconReadFailed, e)
                }
                file to dir.resolve("preview_${file.fileName}.$extension")
            }
            val backup = work.resolve("previous").createDirectories()
            val moved = mutableListOf<Pair<Path, Path>>()
            try {
                for (file in existing) {
                    if (file !in removed || file.startsWith(assets) || file in icons) continue
                    if (file.extension.lowercase() !in formats || file.toRealPath() != file) continue
                    moved += file to file.moveTo(backup.resolve(moved.size.toString()))
                }
                for ((file, target) in incoming) moved += file to file.moveTo(target)
                commit(retained + incoming.map { it.second.name })
            } catch (e: Exception) {
                for ((from, to) in moved.asReversed()) to.moveTo(from)
                backup.deleteExisting()
                throw e
            }
        }
    }

    fun create(info: ControlPackInfo): Unit = staged { work ->
        val dir = work.resolve("new").createDirectories()
        info.saveTo(dir.resolve(ControlPackInfo.MANIFEST_FILE_NAME))
        ControlLayout(name = info.name).saveTo(dir.resolve(ControlPackInfo.LAYOUT_FILE_NAME))
        dir.moveTo(path(info.id))
    }

    /** 只替换 JSON，不复制纹理。先写完两个文件，再提交；清单提交失败时还原布局。 */
    fun update(info: ControlPackInfo, layout: ControlLayout?): Unit = staged { work ->
        val dir = directory(info.id)
        val manifest = work.resolve(ControlPackInfo.MANIFEST_FILE_NAME)
        info.saveTo(manifest)
        val target = dir.resolve(ControlPackInfo.LAYOUT_FILE_NAME)
        val backup = work.resolve("previous")
        if (layout != null) {
            val next = work.resolve(ControlPackInfo.LAYOUT_FILE_NAME)
            layout.saveTo(next)
            if (target.exists(NOFOLLOW_LINKS)) {
                require(target.isRegularFile(NOFOLLOW_LINKS)) { Strings.controlPack.invalidLayout }
                target.copyTo(backup)
            }
            try {
                next.moveTo(target, overwrite = true)
            } catch (e: Exception) {
                backup.deleteIfExists()
                throw e
            }
        }
        try {
            manifest.moveTo(dir.resolve(manifest.fileName), overwrite = true)
        } catch (e: Exception) {
            if (layout != null) {
                if (backup.exists()) backup.moveTo(target, overwrite = true) else target.deleteExisting()
            }
            throw e
        }
    }

    /** 先移出 installed 再改名，兼容大小写不敏感的存储。只备份可能改写的 JSON。 */
    fun changeId(originalId: String, info: ControlPackInfo, layout: ControlLayout?, commit: () -> Unit) = staged { work ->
        val source = directory(originalId)
        val target = path(info.id)
        val files = buildList {
            add(ControlPackInfo.MANIFEST_FILE_NAME)
            if (layout != null) add(ControlPackInfo.LAYOUT_FILE_NAME)
        }
        for (file in files) {
            require(source.resolve(file).isRegularFile(NOFOLLOW_LINKS)) { Strings.controlPack.invalidManifest }
            source.resolve(file).copyTo(work.resolve(file))
        }
        moveAside(source, work) { backup ->
            require(!target.exists(NOFOLLOW_LINKS)) { Strings.layouts.idExists }
            backup.moveTo(target)
            try {
                update(info, layout)
                commit()
            } catch (e: Exception) {
                target.moveTo(backup)
                for (file in files) work.resolve(file).moveTo(backup.resolve(file), overwrite = true)
                throw e
            }
        }
    }

    fun install(source: Path, expectedId: String?, replaceExisting: Boolean): ControlPackInfo = staged { work ->
        val next = work.resolve("new").createDirectories()
        val info = ControlPackArchive.extract(source, next)
        require(ControlPackInfo.isValidId(info.id)) { Strings.layouts.idHint }
        require(expectedId == null || info.id == expectedId) { Strings.controlPack.invalidManifest }
        val target = path(info.id)
        if (target.exists(NOFOLLOW_LINKS)) {
            require(replaceExisting) { Strings.layouts.nameExists }
            moveAside(directory(info.id), work) { next.moveTo(target) }
        } else {
            next.moveTo(target)
        }
        info
    }

    fun remove(id: String, commit: () -> Unit) = staged { work ->
        moveAside(directory(id), work) { commit() }
    }

    private fun moveAside(dir: Path, work: Path, commit: (Path) -> Unit) {
        val backup = dir.moveTo(work.resolve("previous"))
        try {
            commit(backup)
        } catch (e: Exception) {
            if (backup.exists(NOFOLLOW_LINKS)) backup.moveTo(dir)
            throw e
        }
    }

    /** 暂存区位于 installed/ 之外，扫描不会登记半成品。回滚失败时保留备份。 */
    private fun <T> staged(block: (Path) -> T): T {
        val work = createTempDirectory(root, ".pack-")
        var committed = false
        try {
            return block(work).also { committed = true }
        } finally {
            if (committed || !work.resolve("previous").exists()) {
                runCatching { work.deleteRecursively() }.onFailure { Timber.w(it, "Cannot clean %s", work) }
            } else {
                Timber.w("Control pack backup retained at %s", work)
            }
        }
    }
}
