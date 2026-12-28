package com.app.ralaunch.ui.screen.game

import android.app.ActivityManager
import android.os.SystemClock
import android.system.Os
import com.app.ralaunch.strings.StringsResource.Strings
import kotlin.io.path.Path
import kotlin.io.path.bufferedReader
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.isReadable

/** 每个可见周期独占一个采样器。只在 IO 调度器上运行，返回值不持有 View。 */
internal class GamePerformanceSampler(private val activityManager: ActivityManager) {
    private var nextSystemSample = 0L
    private val memInfo = ActivityManager.MemoryInfo()
    private var currentFPS = 0f
    private var frameTimeMs = 0f
    private var cpuUsage = -1f   // -1 表示无数据
    private var gpuUsage = -1f   // -1 表示无数据
    private var ramUsage = ""
    private var glDiagLine = ""
    private var glPathLine = ""
    private var glTimingLine = ""
    private var glCountWindowLine = ""
    private var glUploadWindowLine = ""
    private var glCountTotalLine = ""
    private var glUploadTotalLine = ""
    private var glUploadPath = ""
    private var glDrawPerSec = -1f
    private var glDrawPerFrame = -1f
    private var glUploadMbPerSec = -1f
    private var glFrameMs = -1f
    private var glSwapMs = -1f
    private var glSleepMs = -1f
    private var glMapRatio = -1f
    private var glHintLine = ""

    // CPU 频率估算（兼容 Android 8+，无需 root）
    private val numCpuCores = Runtime.getRuntime().availableProcessors()
    private val cpuMinFreqs = IntArray(numCpuCores)
    private val cpuMaxFreqs = IntArray(numCpuCores)

    // GPU 频率估算 fallback
    private var gpuFreqPath: String? = null
    private var gpuMinFreq = 0L
    private var gpuMaxFreq = 0L
    private var gpuFreqInited = false

    // 直接读取 GPU 利用率的已知可用路径（缓存，避免每次扫描）
    private var knownGpuUtilPath: String? = null
    private var knownGpuUtilParser: ((String) -> Float)? = null
    private var gpuPathScanned = false

    /** 更新所有数据 */
    fun sample(): List<String> {
        try {
            // 从 SDL 底层读取 FPS（滑动窗口平均）
            Os.getenv("RAL_FPS")?.takeIf { it.isNotEmpty() }?.let {
                currentFPS = it.toFloatOrNull() ?: currentFPS
            }
            // 从 SDL 底层读取帧时间
            Os.getenv("RAL_FRAME_TIME")?.takeIf { it.isNotEmpty() }?.let {
                frameTimeMs = it.toFloatOrNull() ?: frameTimeMs
            }
        } catch (_: Exception) { }

        val now = SystemClock.elapsedRealtime()
        if (now >= nextSystemSample) {
            updateCpuUsage()
            updateGpuUsage()
            updateRamUsage()
            nextSystemSample = now + 1000L
        }
        updateGlDiagnostics()
        return displayLines()
    }

    /**
     * 更新 CPU 使用率（基于核心频率估算，和 Winlator/AndroidCPU 相同方案）
     * 原理：读取每个核心的当前频率，相对于最小/最大频率估算负载
     * 兼容 Android 8+ (Oreo)，无需 root 权限
     */
    private fun updateCpuUsage() {
        try {
            var totalUsage = 0f
            var activeCores = 0
            for (i in 0 until numCpuCores) {
                val directory = "/sys/devices/system/cpu/cpu$i/cpufreq"
                val curFreq = readIntFromFile("$directory/scaling_cur_freq")
                if (curFreq <= 0) continue
                if (cpuMaxFreqs[i] == 0 || cpuMinFreqs[i] == 0) {
                    cpuMinFreqs[i] = readIntFromFile("$directory/cpuinfo_min_freq")
                    cpuMaxFreqs[i] = readIntFromFile("$directory/cpuinfo_max_freq")
                }
                val minFreq = cpuMinFreqs[i]
                val maxFreq = cpuMaxFreqs[i]
                if (maxFreq > minFreq) {
                    val coreUsage = ((curFreq - minFreq).toFloat() / (maxFreq - minFreq).toFloat()) * 100f
                    totalUsage += coreUsage.coerceIn(0f, 100f)
                    activeCores++
                }
            }

            if (activeCores > 0) {
                cpuUsage = (totalUsage / activeCores).coerceIn(0f, 100f)
            }
        } catch (_: Exception) { }
    }

    /** 读取 sysfs 整数文件，失败返回 0 */
    private fun readIntFromFile(path: String): Int {
        return try {
            Path(path).bufferedReader(bufferSize = 128).use { it.readLine()?.trim()?.toIntOrNull() ?: 0 }
        } catch (_: Exception) { 0 }
    }

    /** 读取 sysfs 长整数文件，失败返回 0 */
    private fun readLongFromFile(path: String): Long {
        return try {
            Path(path).bufferedReader(bufferSize = 128).use { it.readLine()?.trim()?.toLongOrNull() ?: 0L }
        } catch (_: Exception) { 0L }
    }

    /**
     * 更新 GPU 使用率
     * 策略1: 直接读取 GPU 利用率文件（部分设备可用）
     * 策略2: 通过 GPU 频率估算负载（和 CPU 频率估算同理，兼容性更好）
     */
    private fun updateGpuUsage() {
        // 策略1: 尝试直接读取 GPU 利用率
        if (tryReadGpuUtilization()) return

        // 策略2: GPU 频率估算
        tryGpuFreqEstimation()
    }

    /** 尝试直接读取 GPU 利用率文件，成功返回 true */
    private fun tryReadGpuUtilization(): Boolean {
        // 如果之前已经找到可用路径，直接读
        knownGpuUtilPath?.let { path ->
            try {
                Path(path).bufferedReader(bufferSize = 128).use { reader ->
                    val line = reader.readLine()
                    if (line != null) {
                        val result = knownGpuUtilParser?.invoke(line) ?: -1f
                        if (result >= 0f) {
                            gpuUsage = result.coerceIn(0f, 100f)
                            return true
                        }
                    }
                }
            } catch (_: Exception) {
                knownGpuUtilPath = null // 路径失效，下次重新扫描
                knownGpuUtilParser = null
                gpuPathScanned = false
            }
        }

        // 只扫描一次
        if (gpuPathScanned) return false
        gpuPathScanned = true

        val gpuPaths = listOf(
            // Adreno GPU (Qualcomm)
            "/sys/class/kgsl/kgsl-3d0/gpubusy" to ::parseAdrenoGpuBusy,
            "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage" to ::parsePercentage,
            // Mali GPU (ARM)
            "/sys/kernel/gpu/gpu_busy" to ::parsePercentage,
            "/sys/class/misc/mali0/device/utilization" to ::parsePercentage,
            // 联发科 (MediaTek)
            "/sys/kernel/ged/hal/gpu_utilization" to ::parsePercentage,
            "/sys/module/ged/parameters/gpu_loading" to ::parsePercentage,
            // Samsung Exynos
            "/sys/devices/platform/17500000.g3d/utilization" to ::parsePercentage,
            "/sys/devices/platform/18500000.g3d/utilization" to ::parsePercentage,
        )

        for ((path, parser) in gpuPaths) {
            try {
                val file = Path(path)
                if (file.isReadable()) {
                    Path(path).bufferedReader(bufferSize = 128).use { reader ->
                        val line = reader.readLine()
                        if (line != null) {
                            val result = parser(line)
                            if (result >= 0f) {
                                knownGpuUtilPath = path
                                knownGpuUtilParser = parser
                                gpuUsage = result.coerceIn(0f, 100f)
                                return true
                            }
                        }
                    }
                }
            } catch (_: Exception) { }
        }
        return false
    }

    /** 通过 GPU 频率估算负载（cur_freq 相对于 min/max 的位置） */
    private fun tryGpuFreqEstimation() {
        try {
            if (!gpuFreqInited) {
                initGpuFreqPaths()
                gpuFreqInited = true
            }

            val path = gpuFreqPath ?: return
            val curFreq = readLongFromFile(path)
            if (curFreq > 0 && gpuMaxFreq > gpuMinFreq) {
                gpuUsage = ((curFreq - gpuMinFreq).toFloat() / (gpuMaxFreq - gpuMinFreq).toFloat() * 100f)
                    .coerceIn(0f, 100f)
            }
        } catch (_: Exception) { }
    }

    /** 初始化 GPU 频率路径（自动检测 GPU 类型） */
    private fun initGpuFreqPaths() {
        // Adreno (Qualcomm) - devfreq 路径
        val adrenoPath = "/sys/class/kgsl/kgsl-3d0/devfreq"
        if (Path(adrenoPath, "cur_freq").isReadable()) {
            gpuFreqPath = "$adrenoPath/cur_freq"
            gpuMinFreq = readLongFromFile("$adrenoPath/min_freq")
            gpuMaxFreq = readLongFromFile("$adrenoPath/max_freq")
            if (gpuMaxFreq > 0) return
        }

        // 通用 devfreq: 扫描 /sys/class/devfreq/ 下包含 gpu/mali/kgsl/g3d 的设备
        try {
            for (device in Path("/sys/class/devfreq").listDirectoryEntries()) {
                val name = device.name.lowercase()
                if (listOf("gpu", "mali", "kgsl", "g3d").none { name.contains(it) }) continue
                if (!device.resolve("cur_freq").isReadable()) continue
                gpuFreqPath = "$device/cur_freq"
                gpuMinFreq = readLongFromFile("$device/min_freq")
                gpuMaxFreq = readLongFromFile("$device/max_freq")
                if (gpuMaxFreq > 0) return
            }
        } catch (_: Exception) { }

        // Adreno 备用路径
        val kgslPath = "/sys/class/kgsl/kgsl-3d0"
        if (Path(kgslPath, "gpuclk").isReadable()) {
            gpuFreqPath = "$kgslPath/gpuclk"
            gpuMinFreq = Path(kgslPath, "gpu_available_frequencies").bufferedReader().use { reader ->
                reader.readLine()?.trim()?.split(Regex("\\s+"))?.mapNotNull { it.toLongOrNull() }?.minOrNull()
            } ?: 0L
            gpuMaxFreq = readLongFromFile("$kgslPath/max_gpuclk")
        }
    }

    private fun parseAdrenoGpuBusy(line: String): Float {
        val parts = line.trim().split("\\s+".toRegex())
        if (parts.size >= 2) {
            val busy = parts[0].toLongOrNull() ?: return -1f
            val total = parts[1].toLongOrNull() ?: return -1f
            if (total > 0) return (busy.toFloat() / total.toFloat()) * 100f
        }
        return -1f
    }

    private fun parsePercentage(line: String): Float {
        val cleaned = line.trim().replace("%", "").replace("@", " ").split("\\s+".toRegex())[0]
        return cleaned.toFloatOrNull() ?: -1f
    }

    /** 更新 RAM 使用 */
    private fun updateRamUsage() {
        try {
            activityManager.getMemoryInfo(memInfo)
            val usedMB = (memInfo.totalMem - memInfo.availMem) / (1024 * 1024)
            val totalMB = memInfo.totalMem / (1024 * 1024)
            ramUsage = "${usedMB}/${totalMB}MB"
        } catch (_: Exception) {
            ramUsage = ""
        }
    }

    /** 更新 OpenGL/FNA3D 诊断信息（由 native 侧定期写入环境变量） */
    private fun updateGlDiagnostics() {
        try {
            if (Os.getenv("RAL_GL_DIAGNOSTICS") != "1") {
                clearGlDiagnostics()
                return
            }
            glDiagLine = Os.getenv("RAL_GL_DIAG") ?: ""
            glPathLine = Os.getenv("RAL_GL_PATH") ?: ""
            glTimingLine = Os.getenv("RAL_GL_TIMING") ?: ""
            glCountWindowLine = Os.getenv("RAL_GL_COUNT_W") ?: ""
            glUploadWindowLine = Os.getenv("RAL_GL_UPLOAD_W") ?: ""
            glCountTotalLine = Os.getenv("RAL_GL_COUNT_T") ?: ""
            glUploadTotalLine = Os.getenv("RAL_GL_UPLOAD_T") ?: ""
            glUploadPath = Os.getenv("RAL_GL_UPLOAD_PATH") ?: ""
            glDrawPerSec = Os.getenv("RAL_GL_DRAW_S")?.toFloatOrNull() ?: -1f
            glDrawPerFrame = Os.getenv("RAL_GL_DRAWS_FRAME")?.toFloatOrNull() ?: -1f
            glUploadMbPerSec = Os.getenv("RAL_GL_UPLOAD_MB_S")?.toFloatOrNull() ?: -1f
            glFrameMs = Os.getenv("RAL_GL_FRAME_MS")?.toFloatOrNull() ?: -1f
            glSwapMs = Os.getenv("RAL_GL_SWAP_MS")?.toFloatOrNull() ?: -1f
            glSleepMs = Os.getenv("RAL_GL_SLEEP_MS")?.toFloatOrNull() ?: -1f
            glMapRatio = Os.getenv("RAL_GL_MAP_RATIO")?.toFloatOrNull() ?: -1f
            glHintLine = buildGlHint()
        } catch (_: Exception) {
            clearGlDiagnostics()
        }
    }

    private fun clearGlDiagnostics() {
        glDiagLine = ""
        glPathLine = ""
        glTimingLine = ""
        glCountWindowLine = ""
        glUploadWindowLine = ""
        glCountTotalLine = ""
        glUploadTotalLine = ""
        glUploadPath = ""
        glDrawPerSec = -1f
        glDrawPerFrame = -1f
        glUploadMbPerSec = -1f
        glFrameMs = -1f
        glSwapMs = -1f
        glSleepMs = -1f
        glMapRatio = -1f
        glHintLine = ""
    }

    private fun buildGlHint(): String {
        val fpsLow = currentFPS in 0.1f..30f
        if (fpsLow && glSleepMs >= 6f) {
            return Strings.fps.limiter
        }
        if (fpsLow && glSwapMs >= 25f) {
            return Strings.fps.presentWait
        }
        if (fpsLow && glUploadPath.startsWith("BufferSubData") && glUploadMbPerSec >= 8f) {
            return Strings.fps.upload
        }
        if (fpsLow && glUploadPath == "Mixed" && glMapRatio in 0f..35f && glUploadMbPerSec >= 8f) {
            return Strings.fps.mapCoverage
        }
        if (fpsLow && glDrawPerFrame >= 700f && glDrawPerSec >= 8000f && glSwapMs in 0f..12f) {
            return Strings.fps.drawCalls
        }
        if (fpsLow && glFrameMs >= 50f && glSwapMs in 0f..8f && cpuUsage in 40f..85f) {
            return Strings.fps.cpuSubmit
        }
        if (fpsLow && cpuUsage >= 90f && (gpuUsage < 0f || gpuUsage <= 70f)) {
            return Strings.fps.cpuLimit
        }
        if (fpsLow && gpuUsage >= 90f) {
            return Strings.fps.gpuLimit
        }
        return ""
    }

    private fun displayLines(): List<String> {
        val fpsText = if (currentFPS > 0) {
            if (frameTimeMs > 0) {
                String.format("%.1f FPS (%.1fms)", currentFPS, frameTimeMs)
            } else {
                String.format("%.1f FPS", currentFPS)
            }
        } else "-- FPS"

        // 构建显示信息行
        val lines = mutableListOf(fpsText)
        // CPU 和 GPU 使用率
        val cpuStr = if (cpuUsage >= 0f) String.format("%.0f%%", cpuUsage) else Strings.fps.notAvailable
        val gpuStr = if (gpuUsage >= 0f) String.format("%.0f%%", gpuUsage) else Strings.fps.notAvailable
        lines.add("CPU: $cpuStr  GPU: $gpuStr")
        if (ramUsage.isNotEmpty()) lines.add("RAM: $ramUsage")
        if (glDiagLine.isNotEmpty()) lines.add("GL: $glDiagLine")
        if (glTimingLine.isNotEmpty()) lines.add(glTimingLine)
        if (glCountWindowLine.isNotEmpty()) lines.add(glCountWindowLine)
        if (glUploadWindowLine.isNotEmpty()) lines.add(glUploadWindowLine)
        if (glCountTotalLine.isNotEmpty()) lines.add(glCountTotalLine)
        if (glUploadTotalLine.isNotEmpty()) lines.add(glUploadTotalLine)
        if (glPathLine.isNotEmpty()) lines.add(glPathLine)
        if (glHintLine.isNotEmpty()) lines.add(glHintLine)

        return lines
    }
}
