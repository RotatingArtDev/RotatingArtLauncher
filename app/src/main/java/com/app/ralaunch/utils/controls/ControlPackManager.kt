package com.app.ralaunch.utils.controls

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
import timber.log.Timber
import java.io.InputStream
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists

/**
 * 控件包管理单例；应用启动时经 [initialize] 固定受管理目录，进程内共享同一份状态。
 * 与 [com.app.ralaunch.utils.GameManager] / [com.app.ralaunch.utils.ModuleManager] 同构：
 * initialize 之后内存状态是唯一事实来源，列表与选择读取不触盘；所有变更经 mutex 串行化并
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
object ControlPackManager {

    /** 已安装的控件包目录名 */
    const val INSTALLED_DIR_NAME = "installed"

    @Volatile
    private lateinit var storage: ControlPackStorage

    @Volatile
    private lateinit var settings: ControlPackManagerState

    /** 受管理根目录；[initialize] 之前访问会抛出 [IllegalStateException]。 */
    val rootDirectory: Path
        get() = storage.root

    /** 已安装控件包目录（根目录下的 installed/）；[initialize] 之前访问会抛出 [IllegalStateException]。 */
    val packsDirectory: Path
        get() = storage.installed

    private val mutex = Mutex()
    private val packState = MutableStateFlow<List<ControlPackInfo>>(emptyList())

    /** 固定受管理根目录并从磁盘重建内存状态；应用启动或测试准备时调用，可重复调用。 */
    @Synchronized
    fun initialize(rootDirectory: Path) {
        val root = rootDirectory.createDirectories().toRealPath()
        storage = ControlPackStorage(root)
        settings = storage.loadSettings()
        packState.value = storage.scan()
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
        get() = settings.selectedPackId
            ?.takeIf { id -> packState.value.any { it.id == id } }
            ?: packState.value.firstOrNull()?.id

    /** 当前选中的布局配置；无选中包或布局文件缺失时为 null。 */
    val currentLayout: ControlLayout?
        get() = selectedPackId?.let { layout(it) }

    /** 游戏内快速切换的控件包 id 列表（已过滤卸载的包）。 */
    val quickSwitchIds: List<String>
        get() = settings.quickSwitchPackIds.filter { id -> packState.value.any { it.id == id } }

    /** 游戏内快速切换的控件包信息列表。 */
    val quickSwitchPacks: List<ControlPackInfo>
        get() = quickSwitchIds.mapNotNull { get(it) }

    /** 重扫磁盘并发布内存状态；管理目录被外部直接改动后调用。 */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        mutex.withLock { packState.value = storage.scan() }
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
            while (storagePath(id).exists(NOFOLLOW_LINKS)) id = "${id}_x"
            val now = System.currentTimeMillis()
            val info = ControlPackInfo(
                id = id,
                name = name,
                author = author,
                description = description,
                createdAt = now,
                updatedAt = now
            )
            storage.create(info)
            publishLocked(info)
            Timber.i("Created control pack: %s (%s)", id, name)
            info
        }
    }

    /** 保存布局到指定包，并同步 manifest 的名称与更新时间。 */
    suspend fun save(id: String, layout: ControlLayout) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = requireNotNull(get(id)) { Strings.controlPack.notFound(id) }
            val updated = current.copy(name = layout.name, updatedAt = System.currentTimeMillis())
            storage.update(updated, layout)
            publishLocked(updated)
        }
    }

    private fun checkedName(current: ControlPackInfo, input: String): String {
        val name = input.trim()
        require(name.isNotEmpty()) { Strings.layouts.nameHint }
        if (name != current.name) {
            require(packState.value.none { it.id != current.id && it.name.equals(name, ignoreCase = true) }) {
                Strings.layouts.nameExists
            }
        }
        return name
    }

    /** 快捷改名不校验或改写旧包的其他发布信息。 */
    suspend fun rename(id: String, newName: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = requireNotNull(get(id)) { Strings.controlPack.notFound(id) }
            val name = checkedName(current, newName)
            if (name == current.name) return@withLock
            val updated = current.copy(name = name, updatedAt = System.currentTimeMillis())
            storage.update(updated, layout(id)?.apply { this.name = name })
            publishLocked(updated)
        }
    }

    /** 仅合并可编辑的发布信息，保留当前包的资源路径和管理字段。 */
    suspend fun updateInfo(
        originalId: String,
        info: ControlPackInfo,
        removedPreviews: List<Path> = emptyList(),
        newPreviews: List<() -> InputStream> = emptyList()
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = requireNotNull(get(originalId)) { Strings.controlPack.notFound(originalId) }
            require(ControlPackInfo.isValidId(info.id)) { Strings.layouts.idHint }
            require(originalId == info.id || get(info.id) == null) { Strings.layouts.idExists }
            val name = checkedName(current, info.name)
            require(ControlPackInfo.isValidVersion(info.version.trim())) { Strings.layouts.invalidVersion }
            val updated = current.copy(
                id = info.id, name = name, author = info.author.trim(), description = info.description,
                version = info.version.trim(), gameId = info.gameId.trim(),
                tags = info.tags.toList(),
                updatedAt = System.currentTimeMillis()
            )
            val layout = if (name != current.name) layout(originalId)?.apply { this.name = updated.name } else null
            storage.editPreviews(current, removedPreviews, newPreviews) { paths ->
                val saved = updated.copy(previewImagePaths = paths)
                saveInfoLocked(originalId, saved, layout)
                publishLocked(saved, originalId)
            }
        }
    }

    private fun saveInfoLocked(originalId: String, updated: ControlPackInfo, layout: ControlLayout?) {
        if (originalId == updated.id) {
            storage.update(updated, layout)
        } else {
            val next = settings.copy(
                selectedPackId = selectedPackId?.let { if (it == originalId) updated.id else it },
                quickSwitchPackIds = settings.quickSwitchPackIds.map {
                    if (it == originalId) updated.id else it
                }.distinct()
            )
            storage.changeId(originalId, updated, layout) {
                if (next != settings) storage.saveSettings(next)
            }
            settings = next
        }
    }

    /** 删除控件包目录并注销登记，同时清理选中与快速切换状态中的残留；未知包返回 false。 */
    suspend fun remove(id: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (packState.value.none { it.id == id }) return@withContext false
            storage.remove(id) {
                persistStateLocked { state ->
                    state.copy(
                        selectedPackId = state.selectedPackId?.takeIf { it != id },
                        quickSwitchPackIds = state.quickSwitchPackIds - id
                    )
                }
            }
            packState.value = packState.value.filterNot { it.id == id }
            Timber.i("Deleted control pack: %s", id)
            true
        }
    }

    // ========== 内容读取 ==========

    /** 读取控件包的布局配置；包未登记或布局文件缺失/非法时为 null。 */
    fun layout(id: String): ControlLayout? = get(id)?.let { storage.layout(id) }

    fun directory(id: String): Path = storage.directory(id)

    fun storagePath(id: String): Path = storage.path(id)

    fun previewImages(id: String): List<Path> = get(id)?.let { storage.previews(it) }.orEmpty()

    fun assetsDirectory(id: String): Path? = get(id)?.let { storage.assets(id) }

    fun createAssetsDirectory(id: String): Path? = get(id)?.let { storage.assets(id, create = true) }

    fun iconPath(id: String): Path? = get(id)?.let { storage.icon(id) }

    // ========== 导入导出 ==========

    /**
     * 从 .zip 安装控件包：manifest.json 位于压缩包根或单层子目录（子目录作为
     * 前缀剥去）。已存在同 id 包时整目录替换，保留选中与快速切换状态。
     * 条目路径穿越包目录时拒绝安装。
     */
    suspend fun install(
        sourceZip: Path,
        expectedId: String? = null,
        replaceExisting: Boolean = true
    ): Result<ControlPackInfo> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                storage.install(sourceZip, expectedId, replaceExisting).also { publishLocked(it) }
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
                ControlPackArchive.write(directory(id), target)
                Timber.i("Exported pack to file: %s -> %s", id, target)
                target
            }.onFailure { e ->
                Timber.e(e, "Failed to export pack")
            }
        }
    }

    // ========== 内部实现 ==========

    /** 在 mutex 内调用；用新条目替换原 id（或末尾追加）后按 id 字典序发布。 */
    private fun publishLocked(updated: ControlPackInfo, originalId: String = updated.id) {
        packState.value =
            (packState.value.filterNot { it.id == originalId } + updated).sortedBy { it.id }
    }

    /** 在 mutex 内调用；状态文件写入成功后才返回，异常传给变更操作的调用方。 */
    private fun persistStateLocked(transform: (ControlPackManagerState) -> ControlPackManagerState) {
        val next = transform(settings)
        storage.saveSettings(next)
        settings = next
    }
}
