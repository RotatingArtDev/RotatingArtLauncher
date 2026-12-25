package com.app.ralaunch.utils.runtime

import kotlinx.serialization.Serializable

@Serializable
enum class RuntimeType(val dirName: String, val displayName: String) {
    CORECLR("dotnet", "CoreCLR"),
    MONO("mono", "Mono"),
    BOX64("box64", "Box64");

    companion object {
        fun fromDirName(value: String) = entries.find { it.dirName.equals(value, ignoreCase = true) }
    }
}

@Serializable
data class RuntimeSelection(
    val type: RuntimeType = RuntimeType.CORECLR,
    val version: String? = null
)
