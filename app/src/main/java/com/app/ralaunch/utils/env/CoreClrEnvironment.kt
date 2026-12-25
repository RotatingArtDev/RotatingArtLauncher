package com.app.ralaunch.utils.env

import com.app.ralaunch.core.model.AppSettings

internal fun coreClrEnvironment(settings: AppSettings, root: String, traceFile: String?): EnvVars = buildMap {
    put("DOTNET_ROOT", root)
    // 应用 GC 配置
    put("DOTNET_gcServer", if (settings.serverGC) "1" else "0")
    put("DOTNET_gcConcurrent", if (settings.concurrentGC) "1" else "0")
    put("DOTNET_GCHeapCount", settings.gcHeapCount.takeIf { it != "auto" })
    put("DOTNET_GCRetainVM", if (settings.retainVM) "1" else "0")

    // 应用 JIT 配置
    put("DOTNET_TieredCompilation", if (settings.tieredCompilation) "1" else "0")
    put("DOTNET_TC_QuickJit", if (settings.tieredCompilation && settings.quickJIT) "1" else "0")
    put("DOTNET_JitOptimizeType", settings.jitOptimizeType.toString())

    // 应用日志配置
    put("COMPlus_DebugWriteToStdErr", "1")
    put("COREHOST_TRACE", if (settings.verboseLogging) "1" else "0")
    put("COREHOST_TRACEFILE", traceFile.takeIf { settings.verboseLogging })

    // 应用版本前滚策略
    put("DOTNET_ROLL_FORWARD", "LatestMajor")
    put("DOTNET_ROLL_FORWARD_ON_NO_CANDIDATE_FX", "2")
    put("DOTNET_ROLL_FORWARD_TO_PRERELEASE", "1")
    put("RAL_CORECLR_XIAOMI_COMPAT", if (settings.coreClrXiaomiCompatEnabled) "1" else null)
    if (settings.coreClrXiaomiCompatEnabled) {
        put("DOTNET_EnableDiagnostics", "0")
        put("DOTNET_gcConcurrent", "0")
        put("DOTNET_TieredCompilation", "0")
        put("DOTNET_TC_QuickJit", "0")
        // CoreCLR PAL 按十六进制解析栈大小，100000 = 1 MiB。
        put("DOTNET_Thread_DefaultStackSize", "100000")
    }
}
