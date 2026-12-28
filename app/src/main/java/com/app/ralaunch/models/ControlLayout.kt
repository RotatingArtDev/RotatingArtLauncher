package com.app.ralaunch.models

import com.app.ralaunch.strings.StringsResource.Strings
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
 * 控件布局配置
 *
 * 包含布局的所有控件数据，支持 JSON 序列化/反序列化
 * 仅保留单一 controls 列表。
 */
@Serializable
data class ControlLayout(
    /** 布局名称 */
    var name: String = Strings.controlPack.customLayout,
    
    /** 布局格式版本 */
    var version: Int = 3,

    /** 控件列表 */
    var controls: MutableList<ControlData> = mutableListOf()
) {
    /** 布局 ID（运行时使用，不序列化） */
    @Transient
    var id: String = "pack_${System.currentTimeMillis()}"

    fun toJson(): String = json.encodeToString(serializer(), this)

    fun saveTo(path: Path) {
        path.parent?.createDirectories()
        path.writeText(toJson())
    }

    /**
     * 创建当前布局的深拷贝
     */
    fun deepCopy(): ControlLayout {
        val jsonString = toJson()
        return loadFromJson(jsonString)?.copy()?.also { it.id = this.id } ?: this
    }

    companion object {
        val json = Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun loadFrom(path: Path): ControlLayout? {
            if (!path.exists()) {
                throw IOException("Layout file not found: $path")
            }
            return loadFromJson(path.readText())
        }

        fun loadFromJson(jsonString: String): ControlLayout? {
            return try {
                json.decodeFromString<ControlLayout>(jsonString)
            } catch (e: Exception) {
                Timber.e(e, "Failed to parse layout JSON")
                null
            }
        }
    }
}
