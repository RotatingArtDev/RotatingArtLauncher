package com.app.ralaunch.models

import com.app.ralaunch.jsonconfig.FlowJsonConfig
import kotlinx.serialization.Serializable

/**
 * 控件包管理器状态（pack_manager.json，位于受管理目录根）。
 *
 * 只登记管理器自身状态（选中包、快速切换列表）；控件包列表以受管理目录扫描
 * 结果为准，不在状态文件中持久化。指向已卸载包的条目在读取侧归一化，不主动回写。
 */
@FlowJsonConfig
@Serializable
data class ControlPackManagerState(
    /** 当前选中的控件包 id；无可用包时为 null */
    val selectedPackId: String? = null,
    /** 游戏内快速切换的控件包 id 列表 */
    val quickSwitchPackIds: List<String> = emptyList()
)
