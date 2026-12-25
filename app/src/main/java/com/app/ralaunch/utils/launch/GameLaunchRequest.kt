package com.app.ralaunch.utils.launch

import com.app.ralaunch.utils.env.EnvVars
import com.app.ralaunch.utils.runtime.RuntimeSelection
import kotlinx.serialization.Serializable

/** 从主进程传到游戏进程的启动快照，不依赖可变的 GameItem。 */
@Serializable
data class GameLaunchRequest(
    val executable: String,
    val gameId: String,
    val arguments: List<String> = emptyList(),
    val runtime: RuntimeSelection = RuntimeSelection(),
    val renderer: String? = null,
    val environment: EnvVars = emptyMap()
)
