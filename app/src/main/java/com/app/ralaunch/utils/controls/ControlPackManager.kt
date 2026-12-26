package com.app.ralaunch.utils.controls

import com.app.ralaunch.config.AppConstants
import com.app.ralaunch.jsonconfig.ControlPackManagerStateFlowJsonConfigGenerated
import com.app.ralaunch.models.ControlLayout
import com.app.ralaunch.models.ControlPackInfo
import com.app.ralaunch.models.ControlPackManagerState
import com.app.ralaunch.strings.StringsResource.Strings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import timber.log.Timber
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.isDirectory

/**
 * 控件包管理单例；应用启动时经 [initialize] 固定受管理目录，进程内共享同一份状态。
 * 与 [com.app.ralaunch.utils.GameManager] / [com.app.ralaunch.utils.ModuleManager] 同构：
 * initialize 之后内存状态是唯一事实来源，读取不触盘；所有变更经 mutex 串行化并
 * 在磁盘写入成功后才发布。
 *
 * 磁盘布局（受管理目录由调用方注入）：
 * ```
 * {rootDirectory}/                     ← 受管理根目录 [initialize]
 *   ├── pack_manager.json              ← 管理器状态（选中包 / 快速切换列表）
 *   └── installed/{pack_id}/           ← 每个直属子目录一个控件包
 *       ├── manifest.json              ← 包元数据（id 必须等于目录名）
 *       ├── layout.json                ← 布局配置
 *       └── icon.png / assets/         ← 可选资源
 * ```
 *
 * 包列表以 installed/ 目录扫描为准（按 id 字典序）；manifest 缺失、非法或 id 与
 * 目录名不一致的目录跳过并 Timber.w，不使 initialize/refresh 失败。
 * 管理目录被外部直接改动（如商店服务逐文件下载）后经 [refresh] 重新登记。
 *
 * ```
 * ControlPackManager.initialize(rootDirectory)
 * val pack = ControlPackManager.create("Xbox 布局")
 * ControlPackManager.select(pack.id)
 * ControlPackManager.setQuickSwitch(pack.id, true)
 * val layout = ControlPackManager.layout(pack.id)
 * ControlPackManager.save(pack.id, layout)
 * ControlPackManager.install(zip)          // 导入 .zip（manifest 在根或单层子目录）
 * ControlPackManager.remove(pack.id)
 * ```
 */
@OptIn(ExperimentalPathApi::class)
object ControlPackManager {

    /** 已安装的控件包目录名 */
    const val INSTALLED_DIR_NAME = "installed"

    @Volatile
    private var rootDirectoryValue: Path? = null

    @Volatile
    private var stateConfigValue: ControlPackManagerStateFlowJsonConfigGenerated? = null

    /** 受管理根目录；[initialize] 之前访问会抛出 [IllegalStateException]。 */
    val rootDirectory: Path
        get() = requireNotNull(rootDirectoryValue) { "ControlPackManager is not initialized" }

    /** 已安装控件包目录（根目录下的 installed/）；[initialize] 之前访问会抛出 [IllegalStateException]。 */
    val packsDirectory: Path
        get() = rootDirectory.resolve(INSTALLED_DIR_NAME)

    /** 状态 pack_manager.json：整个管理器固定一份（同 GameManager 模式）。 */
    private val stateConfig: ControlPackManagerStateFlowJsonConfigGenerated
        get() = requireNotNull(stateConfigValue) { "ControlPackManager is not initialized" }

    private val mutex = Mutex()
    private val packState = MutableStateFlow<List<ControlPackInfo>>(emptyList())

    /** 固定受管理根目录并从磁盘重建内存状态；应用启动或测试准备时调用，可重复调用。 */
    @Synchronized
    fun initialize(rootDirectory: Path) {
        val root = rootDirectory.createDirectories().toRealPath()
        rootDirectoryValue = root
        root.resolve(INSTALLED_DIR_NAME).createDirectories()
        stateConfigValue = object : ControlPackManagerStateFlowJsonConfigGenerated() {
            override val configPath = root.resolve(AppConstants.Files.CONTROL_PACK_MANAGER).toString()
        }
        stateConfig.load()
        packState.value = scanLocked()
    }

    /** 每个订阅者取得独立列表快照；条目不可变，浅拷贝即可。 */
    val packs: Flow<List<ControlPackInfo>> = packState.map { it.toList() }

    val currentPacks: List<ControlPackInfo>
        get() = packState.value.toList()

    fun get(id: String): ControlPackInfo? = packState.value.find { it.id == id }

    /**
     * 当前选中的控件包 id。状态中的 id 已卸载或为 null 时回退首个已安装包；
     * 只做读取侧归一化，不回写状态文件。
     */
    val selectedPackId: String?
        get() = stateConfig.value.selectedPackId
            ?.takeIf { id -> packState.value.any { it.id == id } }
            ?: packState.value.firstOrNull()?.id

    /** 当前选中的布局配置；无选中包或布局文件缺失时为 null。 */
    val currentLayout: ControlLayout?
        get() = selectedPackId?.let { layout(it) }

    /** 游戏内快速切换的控件包 id 列表（已过滤卸载的包）。 */
    val quickSwitchIds: List<String>
        get() = stateConfig.value.quickSwitchPackIds.filter { id -> packState.value.any { it.id == id } }

    /** 游戏内快速切换的控件包信息列表。 */
    val quickSwitchPacks: List<ControlPackInfo>
        get() = quickSwitchIds.mapNotNull { get(it) }

    /** 重扫磁盘并发布内存状态；管理目录被外部直接改动后调用。 */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        mutex.withLock { packState.value = scanLocked() }
    }

    /** 设置当前选中的控件包；[id] 必须已登记，传 null 清除选中。 */
    suspend fun select(id: String?) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (id != null) {
                require(packState.value.any { it.id == id }) { Strings.controlPack.notFound(id) }
            }
            persistStateLocked { it.copy(selectedPackId = id) }
        }
    }

    /** 加入/移出游戏内快速切换列表（同 [com.app.ralaunch.utils.ModuleManager.setEnabled] 语义）；
     * 加入时 [id] 必须已登记且幂等，移出未在列表中时幂等。 */
    suspend fun setQuickSwitch(id: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (enabled) {
                require(packState.value.any { it.id == id }) { Strings.controlPack.notFound(id) }
                persistStateLocked { state ->
                    if (id in state.quickSwitchPackIds) state
                    else state.copy(quickSwitchPackIds = state.quickSwitchPackIds + id)
                }
            } else {
                persistStateLocked { it.copy(quickSwitchPackIds = it.quickSwitchPackIds - id) }
            }
        }
    }

    /** 创建新控件包（空布局 + manifest）并登记；id 由时间戳生成，保证目录不冲突。 */
    suspend fun create(
        name: String,
        author: String = "",
        description: String = ""
    ): ControlPackInfo = withContext(Dispatchers.IO) {
        mutex.withLock {
            require(name.isNotBlank()) { "Control pack name must not be blank" }
            var id = "pack_${System.currentTimeMillis()}"
            while (storagePath(id).exists()) id = "${id}_x"
            val dir = storagePath(id).createDirectories()
            val now = System.currentTimeMillis()
            val info = ControlPackInfo(
                id = id,
                name = name,
                author = author,
                description = description,
                createdAt = now,
                updatedAt = now
            )
            info.saveTo(dir.resolve(ControlPackInfo.MANIFEST_FILE_NAME))
            val layout = ControlLayout(name = name).also { it.id = id }
            layout.saveTo(dir.resolve(ControlPackInfo.LAYOUT_FILE_NAME))
            publishLocked(info)
            Timber.i("Created control pack: %s (%s)", id, name)
            info
        }
    }

    /** 保存布局到指定包，并同步 manifest 的名称与更新时间。 */
    suspend fun save(id: String, layout: ControlLayout) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = requireNotNull(get(id)) { Strings.controlPack.notFound(id) }
            val dir = directory(id)
            layout.saveTo(dir.resolve(ControlPackInfo.LAYOUT_FILE_NAME))
            val updated = current.copy(name = layout.name, updatedAt = System.currentTimeMillis())
            updated.saveTo(dir.resolve(ControlPackInfo.MANIFEST_FILE_NAME))
            publishLocked(updated)
        }
    }

    /** 重命名控件包；manifest 总是更新，布局文件存在时同步更新其名称。 */
    suspend fun rename(id: String, newName: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            require(newName.isNotBlank()) { "Control pack name must not be blank" }
            val current = requireNotNull(get(id)) { Strings.controlPack.notFound(id) }
            val dir = directory(id)
            layout(id)?.let { existing ->
                existing.name = newName
                existing.saveTo(dir.resolve(ControlPackInfo.LAYOUT_FILE_NAME))
            }
            val updated = current.copy(name = newName, updatedAt = System.currentTimeMillis())
            updated.saveTo(dir.resolve(ControlPackInfo.MANIFEST_FILE_NAME))
            publishLocked(updated)
        }
    }

    /** 删除控件包目录并注销登记，同时清理选中与快速切换状态中的残留；未知包返回 false。 */
    suspend fun remove(id: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (packState.value.none { it.id == id }) return@withContext false
            directory(id).deleteRecursively()
            val remaining = packState.value.filterNot { it.id == id }
            persistStateLocked { state ->
                state.copy(
                    selectedPackId = state.selectedPackId?.takeIf { it != id },
                    quickSwitchPackIds = state.quickSwitchPackIds - id
                )
            }
            packState.value = remaining
            Timber.i("Deleted control pack: %s", id)
            true
        }
    }

    // ========== 内容读取 ==========

    /** 读取控件包的布局配置；包未登记或布局文件缺失/非法时为 null。 */
    fun layout(id: String): ControlLayout? {
        get(id) ?: return null
        val layoutFile = storagePath(id).resolve(ControlPackInfo.LAYOUT_FILE_NAME)
        if (!layoutFile.exists()) return null
        return try {
            ControlLayout.loadFrom(layoutFile)?.also { it.id = id }
        } catch (e: Exception) {
            Timber.e(e, "Failed to load pack layout: %s", id)
            null
        }
    }

    /** 控件包目录的校验路径（必须已存在于磁盘）。 */
    fun directory(id: String): Path {
        val dir = storagePath(id).toRealPath()
        require(dir.parent == packsDirectory && dir.isDirectory()) {
            Strings.controlPack.invalidDirectory(id)
        }
        return dir
    }

    /** 控件包目录的校验路径（仅校验 id 为单段相对名，允许尚不存在，供下载/安装写入）。 */
    fun storagePath(id: String): Path {
        val relative = Path(id)
        require(id.isNotBlank() && !relative.isAbsolute && relative.nameCount == 1 &&
            id != "." && id != "..") { Strings.controlPack.invalidId(id) }
        return packsDirectory.resolve(relative)
    }

    /** 纹理资源目录（仅当存在时）。 */
    fun assetsDirectory(id: String): Path? {
        get(id) ?: return null
        return storagePath(id).resolve(ControlPackInfo.ASSETS_DIR_NAME)
            .takeIf { it.isDirectory() }
    }

    /** 获取或创建纹理资源目录；包未登记时返回 null。 */
    fun createAssetsDirectory(id: String): Path? {
        if (get(id) == null) {
            Timber.w("Pack directory does not exist: %s", id)
            return null
        }
        return storagePath(id).resolve(ControlPackInfo.ASSETS_DIR_NAME)
            .createDirectories()
    }

    /** 图标文件路径（仅当存在时）。 */
    fun iconPath(id: String): Path? {
        get(id) ?: return null
        return storagePath(id).resolve(ControlPackInfo.ICON_FILE_NAME)
            .takeIf { it.exists() }
    }

    // ========== 导入导出 ==========

    /**
     * 从 .zip 安装控件包：manifest.json 位于压缩包根或单层子目录（子目录作为
     * 前缀剥去）。已存在同 id 包时整目录替换，保留选中与快速切换状态。
     * 条目路径穿越包目录时拒绝安装。
     */
    suspend fun install(sourceZip: Path): Result<ControlPackInfo> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                ZipFile.builder().setPath(sourceZip).get().use { zip ->
                    var manifestEntry = zip.getEntry(ControlPackInfo.MANIFEST_FILE_NAME)
                    var prefixToRemove = ""
                    if (manifestEntry == null) {
                        manifestEntry = zip.entries.asSequence().find { entry ->
                            entry.name.endsWith("/${ControlPackInfo.MANIFEST_FILE_NAME}") ||
                                entry.name.endsWith("\\${ControlPackInfo.MANIFEST_FILE_NAME}")
                        }
                        if (manifestEntry != null) {
                            prefixToRemove = manifestEntry.name
                                .substringBeforeLast(ControlPackInfo.MANIFEST_FILE_NAME)
                            Timber.i("Found manifest in subdirectory: %s", prefixToRemove)
                        }
                    }
                    requireNotNull(manifestEntry) { Strings.controlPack.missingManifest }

                    val manifestContent = zip.getInputStream(manifestEntry).bufferedReader().readText()
                    val info = requireNotNull(
                        ControlPackInfo.fromJson(manifestContent)
                    ) { Strings.controlPack.invalidManifest }

                    // storagePath 校验 id 为单段相对名，防目录穿越
                    val packDir = storagePath(info.id)
                    packDir.deleteRecursively()
                    packDir.createDirectories()

                    zip.entries.asSequence().forEach { entry ->
                        var entryName = entry.name
                        if (prefixToRemove.isNotEmpty() && entryName.startsWith(prefixToRemove)) {
                            entryName = entryName.removePrefix(prefixToRemove)
                        }
                        if (entryName.isEmpty()) return@forEach

                        val targetFile = packDir.resolve(entryName).normalize()
                        require(targetFile.startsWith(packDir)) {
                            Strings.controlPack.unsafeEntry(entry.name)
                        }
                        if (entry.isDirectory) {
                            targetFile.createDirectories()
                        } else {
                            targetFile.parent?.createDirectories()
                            zip.getInputStream(entry).use { input ->
                                Files.newOutputStream(targetFile).use { output ->
                                    input.copyTo(output)
                                }
                            }
                        }
                    }

                    publishLocked(info)
                    Timber.i("Installed pack from file: %s (%s)", info.name, info.id)
                    info
                }
            }.onFailure { e ->
                Timber.e(e, "Failed to install pack from file")
            }
        }
    }

    /** 导出控件包为 .zip（包目录下所有文件，相对路径写入压缩包根）。 */
    suspend fun export(id: String, target: Path): Result<Path> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                require(packState.value.any { it.id == id }) { Strings.controlPack.notFound(id) }
                val packDir = directory(id)
                ZipArchiveOutputStream(Files.newOutputStream(target)).use { zip ->
                    Files.walk(packDir).use { stream ->
                        stream.filter { Files.isRegularFile(it) }.forEach { file ->
                            val entryName = packDir.relativize(file).toString().replace('\\', '/')
                            zip.putArchiveEntry(ZipArchiveEntry(entryName))
                            Files.newInputStream(file).use { it.copyTo(zip) }
                            zip.closeArchiveEntry()
                        }
                    }
                }
                Timber.i("Exported pack to file: %s -> %s", id, target)
                target
            }.onFailure { e ->
                Timber.e(e, "Failed to export pack")
            }
        }
    }

    // ========== 内部实现 ==========

    /** 在 mutex 内调用；重扫 installed/ 并按 id 字典序返回合法包列表。 */
    private fun scanLocked(): List<ControlPackInfo> {
        val metas = mutableListOf<ControlPackInfo>()
        Files.newDirectoryStream(packsDirectory).use { stream ->
            for (path in stream) {
                if (Files.isSymbolicLink(path)) {
                    Timber.w("Skipping control pack symbolic link: %s", path)
                    continue
                }
                if (!path.isDirectory()) continue
                val info = ControlPackInfo.fromFile(
                    path.resolve(ControlPackInfo.MANIFEST_FILE_NAME)
                )
                if (info == null || info.id != path.fileName.toString()) {
                    Timber.w("Skipping invalid control pack directory: %s", path)
                    continue
                }
                metas += info
            }
        }
        return metas.sortedBy { it.id }
    }

    /** 在 mutex 内调用；用同 id 新条目原位替换（或末尾追加）后按 id 字典序发布。 */
    private fun publishLocked(updated: ControlPackInfo) {
        packState.value =
            (packState.value.filterNot { it.id == updated.id } + updated).sortedBy { it.id }
    }

    /** 在 mutex 内调用；状态文件写入成功后才返回，异常传给变更操作的调用方。 */
    private fun persistStateLocked(transform: (ControlPackManagerState) -> ControlPackManagerState) {
        stateConfig.update { transform(it) }
        check(stateConfig.save()) { Strings.controlPack.saveStateFailed }
    }
}
