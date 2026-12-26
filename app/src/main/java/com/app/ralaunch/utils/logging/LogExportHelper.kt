package com.app.ralaunch.utils.logging

import com.app.ralaunch.utils.GameManager
import com.app.ralaunch.utils.StoragePaths
import android.os.Build
import com.app.ralaunch.RALApp
import timber.log.Timber
import com.app.ralaunch.utils.modules.Patch
import com.app.ralaunch.utils.modules.PatchModuleHandler
import java.io.File
import java.io.IOException
import java.nio.file.Paths
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object LogExportHelper {
    fun getLogFiles(logsDir: File? = resolveLogsDir()): List<File> {
        if (logsDir == null) return emptyList()
        // 轮转时修改时间可能变化，排序前先取快照；时间相同时编号越大越旧。
        return logsDir.listFiles { file -> LogFilePolicy.isManagedLogFile(file) }.orEmpty()
            .map { it to it.lastModified() }
            .sortedWith(
                compareBy<Pair<File, Long>> { it.second }
                    .thenByDescending { LogFilePolicy.rotationIndex(it.first) }
                    .thenBy { it.first.name }
            )
            .map { it.first }
    }

    fun buildExportContent(logsDir: File? = resolveLogsDir()): String = buildString {
        appendDiagnosticSection(buildDeviceInfo())
        appendDiagnosticSection(buildGameManagerInfo())
        appendDiagnosticSection(buildPatchManagementInfo())
        appendLogFiles(getLogFiles(logsDir))
    }

    internal fun StringBuilder.appendLogFiles(files: List<File>) {
        var hasLogs = false
        for (file in files) {
            val text = try {
                file.readText()
            } catch (_: IOException) {
                // 文件可能已在枚举后被轮转移除，继续导出其余日志。
                continue
            }
            if (hasLogs) appendLine()
            hasLogs = true
            val banner = "=============== ${file.name} ==============="
            appendLine("=".repeat(banner.length))
            appendLine(banner)
            appendLine("=".repeat(banner.length))
            append(text)
            if (!endsWith("\n")) appendLine()
        }
    }

    fun buildGameManagerInfo(): String {
        return try {
            val games = GameManager.currentGames

            buildDiagnosticSection("Game Manager Information") {
                appendLine("Games Root: ${safeValue { GameManager.gamesDirectory.toString() }}")
                appendLine("Installed Games: ${games.size}")

                if (games.isEmpty()) {
                    appendLine("No installed games.")
                }

                games.forEachIndexed { index, game ->
                    appendLine()
                    appendLine("[${index + 1}] ${game.displayedName.ifBlank { "Unknown" }}")
                    appendLine("  Id: ${game.id.ifBlank { "Unknown" }}")
                    appendLine("  Game Id: ${game.gameId.ifBlank { "Unknown" }}")
                    appendLine("  Storage Relative: ${game.storageRootPathRelative.ifBlank { "Unknown" }}")
                    appendLine("  Storage Full: ${game.storageRootPathFull ?: "Unknown"}")
                    appendLine("  Executable Relative: ${game.gameExePathRelative.ifBlank { "Unknown" }}")
                    appendLine("  Executable Full: ${game.gameExePathFull ?: "Unknown"}")
                    game.iconPathRelative?.takeIf { it.isNotBlank() }?.let {
                        appendLine("  Icon Relative: $it")
                        appendLine("  Icon Full: ${game.iconPathFull ?: "Unknown"}")
                    }
                    appendLine("  Mod Loader Enabled: ${game.modLoaderEnabled}")
                    appendLine("  Renderer Override: ${game.rendererOverride ?: "None"}")
                    appendLine("  Runtime: ${game.runtime.type.displayName}, Version Override: ${game.runtime.version ?: "None"}")
                    appendEnvVarSummary(game.gameEnvVars)
                }
            }
        } catch (e: Throwable) {
            Timber.e(e, "Failed to build game manager info")
            buildFailureSection("Game Manager Information", e)
        }
    }

    fun buildPatchManagementInfo(): String {
        return try {
            val installedPatches = PatchModuleHandler.all()
            val games = GameManager.currentGames

            buildDiagnosticSection("Patch Management Information") {
                appendLine("Status: Available")
                appendLine("Installed Patches: ${installedPatches.size}")

                if (installedPatches.isEmpty()) {
                    appendLine("No installed patches.")
                }

                installedPatches
                    .sortedWith(compareByDescending<Patch> { it.manifest.priority }.thenBy { it.id })
                    .forEachIndexed { index, patch ->
                        val module = patch.module
                        val manifest = patch.manifest
                        appendLine()
                        appendLine("[${index + 1}] ${module.name.ifBlank { module.id.ifBlank { "Unknown" } }}")
                        appendLine("  Id: ${module.id.ifBlank { "Unknown" }}")
                        appendLine("  Version: ${module.version.ifBlank { "Unknown" }}")
                        appendLine("  Author: ${module.author.ifBlank { "Unknown" }}")
                        appendLine("  Priority: ${manifest.priority}")
                        val targetGames = manifest.targetGames
                            .takeIf { it.isNotEmpty() }
                            ?.joinToString(", ")
                            ?: "None"
                        appendLine("  Target Games: $targetGames")
                        appendLine("  Entry Assembly: ${safeValue { patch.getEntryAssemblyAbsolutePath().toString() }}")
                        manifest.entryPoint?.let { entryPoint ->
                            appendLine("  Entry Point: ${entryPoint.typeName}.${entryPoint.methodName}")
                        }
                        appendLine("  Dependency Libs: ${manifest.dependencies?.libs?.size ?: 0}")
                    }

                appendLine()
                appendLine("Per-Game Patch State:")
                if (games.isEmpty()) {
                    appendLine("No installed games available for patch state.")
                }

                games.forEach { game ->
                    val gameAsmPath = Paths.get(game.gameExePathFull ?: game.gameExePathRelative)
                    val applicablePatches = PatchModuleHandler.getApplicablePatches(game.gameId)
                    val enabledPatchIds = applicablePatches
                        .filter { it.id in game.enabledModules }
                        .map { it.id }
                    val disabledPatchIds = applicablePatches
                        .filterNot { it.id in game.enabledModules }
                        .map { it.id }

                    appendLine()
                    appendLine("${game.displayedName.ifBlank { game.id }} (${game.gameId.ifBlank { "Unknown" }})")
                    appendLine("  Assembly Path: $gameAsmPath")
                    appendLine("  Applicable Patches: ${applicablePatches.size}")
                    appendLine("  Enabled Applicable Patch Ids: ${enabledPatchIds.joinOrNone()}")
                    appendLine("  Disabled Applicable Patch Ids: ${disabledPatchIds.joinOrNone()}")
                }
            }
        } catch (e: Throwable) {
            Timber.e(e, "Failed to build patch management info")
            buildFailureSection("Patch Management Information", e)
        }
    }

    private fun buildDeviceInfo(): String {
        try {
            return buildString {
                val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                appendLine("Occurred At: ${sdf.format(Date())}\n")

                val versionName = runCatching {
                    @Suppress("DEPRECATION")
                    RALApp.context().packageManager.getPackageInfo(RALApp.context().packageName, 0).versionName
                }.getOrNull()
                val versionCode = runCatching {
                    @Suppress("DEPRECATION")
                    RALApp.context().packageManager.getPackageInfo(RALApp.context().packageName, 0).longVersionCode
                }.getOrNull()
                appendLine("App Version: ${versionName ?: "Unknown"} (Version Code: ${versionCode ?: "Unknown"})")

                val packageName = runCatching {
                    RALApp.context().packageName
                }.getOrNull()
                appendLine("Package Name: ${packageName ?: "Unknown"}")

                appendLine("Device Model: ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            }
        } catch (e: Throwable) {
            Timber.e(e, "Failed to build device info")
            return ""
        }
    }

    private fun resolveLogsDir(): File? {
        val logsDirPath = runCatching { StoragePaths.logsDirPathFull() }.getOrNull() ?: return null
        return File(logsDirPath).also { logsDir ->
            if (!logsDir.exists()) {
                logsDir.mkdirs()
            }
        }
    }

    private fun StringBuilder.appendDiagnosticSection(section: String) {
        if (section.isBlank()) return
        if (isNotEmpty() && !endsWith("\n")) {
            appendLine()
        }
        append(section)
        if (!endsWith("\n")) {
            appendLine()
        }
        appendLine()
    }

    private fun buildDiagnosticSection(title: String, block: StringBuilder.() -> Unit): String {
        return buildString {
            val banner = "=============== $title ==============="
            appendLine("=".repeat(banner.length))
            appendLine(banner)
            appendLine("=".repeat(banner.length))
            block()
        }
    }

    private fun buildFailureSection(title: String, throwable: Throwable): String {
        return buildDiagnosticSection(title) {
            appendLine("Status: Failed")
            appendLine("Error: ${throwable.message ?: throwable.javaClass.simpleName}")
        }
    }

    private fun StringBuilder.appendEnvVarSummary(envVars: Map<String, String?>) {
        appendLine("  Environment Vars: ${if (envVars.isEmpty()) "None" else "${envVars.size} key(s)"}")
        envVars.keys.sorted().forEach { key ->
            val state = if (envVars[key] == null) "unset" else "set"
            appendLine("    ${key.ifBlank { "Unknown" }}: $state")
        }
    }

    private fun safeValue(valueProvider: () -> String): String {
        return runCatching { valueProvider().takeIf { it.isNotBlank() } ?: "Unknown" }
            .getOrDefault("Unknown")
    }

    private fun List<String>.joinOrNone(): String {
        return if (isEmpty()) "None" else joinToString(", ")
    }
}
