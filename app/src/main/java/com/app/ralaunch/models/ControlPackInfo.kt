package com.app.ralaunch.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.IOException
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText

/**
 * 控件包元数据信息
 * 描述一个控件包的基本信息，用于展示和管理
 */
@Serializable
data class ControlPackInfo(
    /** 唯一标识符 */
    val id: String,
    
    /** 控件包名称 */
    val name: String,
    
    /** 作者名称 */
    val author: String = "",
    
    /** 版本号 (语义化版本) */
    val version: String = "1.0.0",
    
    /** 游戏分类，使用基础游戏 ID；旧包和未分类的本地布局可为空。 */
    val gameId: String = "",

    /** 控件包介绍/描述 */
    val description: String = "",
    
    /** 支持的设备类型: phone, tablet, all */
    val deviceType: String = "all",
    
    /** 控件包标签 */
    val tags: List<String> = emptyList(),
    
    /** 图标路径 (相对路径) */
    val iconPath: String = "",
    
    /** 预览截图列表 (相对路径) */
    val previewImagePaths: List<String> = emptyList(),
    
    /** 纹理资源文件列表 (相对于 assets 目录的路径) */
    val assetFiles: List<String> = emptyList(),
    
    /** 创建时间戳 */
    val createdAt: Long = System.currentTimeMillis(),
    
    /** 更新时间戳 */
    val updatedAt: Long = System.currentTimeMillis(),
    
    /** 下载次数 (远程仓库统计) */
    val downloadCount: Int = 0,
    
    /** 文件大小 (字节) */
    val fileSize: Long = 0,
    
    /** 下载 URL (远程包使用) */
    val downloadUrl: String = "",
    
    /** 最低支持的启动器版本 */
    val minLauncherVersion: String = "1.0.0",
    
    /** 是否为本地包（非远程下载） */
    @Transient
    val isLocal: Boolean = true
) {
    companion object {
        private val idPattern = Regex("[A-Za-z0-9_-]+")
        fun isValidId(id: String): Boolean = idPattern.matches(id)

        private val versionPattern = Regex("[0-9]+[.][0-9]+[.][0-9]+")
        fun isValidVersion(version: String): Boolean =
            versionPattern.matches(version) && version.split('.').all { it.toIntOrNull() != null }

        const val MANIFEST_FILE_NAME = "manifest.json"
        const val LAYOUT_FILE_NAME = "layout.json"
        const val ICON_FILE_NAME = "icon.png"
        const val ASSETS_DIR_NAME = "assets"
        
        private val json = Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
        
        fun fromJson(jsonString: String): ControlPackInfo? {
            return try {
                json.decodeFromString<ControlPackInfo>(jsonString)
            } catch (e: Exception) {
                Timber.e(e, "Failed to parse JSON: ${e.message}")
                null
            }
        }
        
        fun fromFile(path: Path): ControlPackInfo? {
            if (!path.exists()) return null
            return try {
                fromJson(path.readText())
            } catch (e: IOException) {
                Timber.w(e, "Cannot read control pack manifest: %s", path)
                null
            } catch (e: SecurityException) {
                Timber.w(e, "Cannot access control pack manifest: %s", path)
                null
            }
        }
    }
    
    fun toJson(): String = json.encodeToString(serializer(), this)
    
    fun saveTo(path: Path) {
        path.parent?.createDirectories()
        path.writeText(toJson())
    }
}
