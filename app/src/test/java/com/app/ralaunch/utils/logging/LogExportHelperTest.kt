package com.app.ralaunch.utils.logging

import com.app.ralaunch.utils.GameManager
import com.app.ralaunch.utils.ModuleManager
import com.app.ralaunch.models.GameItem
import com.app.ralaunch.utils.runtime.RuntimeSelection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files


class LogExportHelperTest {
    @Test
    fun unavailableLogDirectoryStillExportsDiagnostics() {
        assertTrue(LogExportHelper.getLogFiles(null).isEmpty())
        assertTrue(LogExportHelper.buildExportContent(null).contains("Game Manager Information"))
    }

    @Test
    fun managedLogsAreChronologicalAcrossProcesses() = withTempLogDir { dir ->
        val launcher = dir.createLogFile("ralaunch-launcher.log", "launcher", modified = 3_000L)
        val game = dir.createLogFile("ralaunch-game.1.log", "game", modified = 2_000L)
        val oldest = dir.createLogFile("ralaunch-game.2.log", "oldest", modified = 1_000L)
        val main = dir.createLogFile("ralaunch.log", "main", modified = 4_000L)
        dir.createLogFile("other.log", "ignored", modified = 4_000L)
        dir.createLogFile("ralaunch_2026-04-26_logcat.log", "ignored", modified = 5_000L)

        assertEquals(listOf(oldest, game, launcher, main), LogExportHelper.getLogFiles(dir))
    }

    @Test
    fun equalTimestampsOrderNumericBackupsBeforeActiveFile() = withTempLogDir { dir ->
        val active = dir.createLogFile("ralaunch-game.log", "active", modified = 1_000L)
        val second = dir.createLogFile("ralaunch-game.2.log", "second", modified = 1_000L)
        val first = dir.createLogFile("ralaunch-game.1.log", "first", modified = 1_000L)
        dir.createLogFile("ralaunch-game.3.log", "excluded", modified = 1_000L)

        assertEquals(listOf(second, first, active), LogExportHelper.getLogFiles(dir))
    }

    @Test
    fun exportContinuesWhenBackupDisappearsAfterListing() = withTempLogDir { dir ->
        val backup = dir.createLogFile("ralaunch.1.log", "old", modified = 1_000L)
        dir.createLogFile("ralaunch.log", "remaining", modified = 2_000L)
        val files = LogExportHelper.getLogFiles(dir)
        assertTrue(backup in files)
        assertTrue(backup.delete())

        val content = with(LogExportHelper) { buildString { appendLogFiles(files) } }
        assertFalse(content.contains(backup.name))
        assertTrue(content.contains("remaining"))
    }

    @Test
    fun combinedExportContentIncludesDiagnosticsThenChronologicalLogFiles() = withTempLogDir { dir ->
        dir.createLogFile("ralaunch-game.1.log", "middle\n", modified = 2_000L)
        dir.createLogFile("ralaunch-game.2.log", "oldest", modified = 1_000L)
        dir.createLogFile("ralaunch-game.log", "newest", modified = 3_000L)
        dir.createLogFile("ralaunch_2026-04-27_logcat.log", "excluded", modified = 4_000L)

        managerFor(
            dir,
            listOf(
                GameItem(
                    id = "celeste_abcd1234",
                    displayedName = "Celeste",
                    gameId = "celeste",
                    gameExePathRelative = "Celeste.exe"
                )
            )
        )
        val content = LogExportHelper.buildExportContent(dir)

        val gameIndex = content.indexOf("celeste_abcd1234")
        val oldestIndex = content.indexOf("ralaunch-game.2.log")
        val middleIndex = content.indexOf("ralaunch-game.1.log")
        val newestIndex = content.indexOf("ralaunch-game.log")

        assertTrue(gameIndex >= 0)
        assertTrue(oldestIndex > gameIndex)
        assertTrue(middleIndex > oldestIndex)
        assertTrue(newestIndex > middleIndex)
        assertFalse(content.contains("ralaunch_2026-04-27_logcat.log"))
        assertFalse(content.contains("excluded"))
        assertTrue(content.contains("newest"))
        assertTrue(content.contains("oldest"))
        assertTrue(content.contains("middle\n"))
    }

    @Test
    fun gameManagerInfoIncludesCoreGameFieldsAndRedactsEnvValues() = withTempLogDir { dir ->
        managerFor(
            dir,
            games = listOf(
                GameItem(
                    id = "celeste_abcd1234",
                    displayedName = "Celeste",
                    displayedDescription = "Platformer",
                    gameId = "celeste",
                    gameExePathRelative = "Celeste.exe",
                    iconPathRelative = "icon.png",
                    modLoaderEnabled = false,
                    rendererOverride = "angle",
                    runtime = RuntimeSelection(version = "8.0.0"),
                    gameEnvVars = mapOf(
                        "VISIBLE_KEY" to "secret-value",
                        "UNSET_KEY" to null
                    )
                )
            )
        )

        val info = LogExportHelper.buildGameManagerInfo()

        assertTrue(info.contains("Installed Games: 1"))
        assertTrue(info.contains("Id: celeste_abcd1234"))
        assertTrue(info.contains("Game Id: celeste"))
        assertTrue(info.contains("Executable Relative: Celeste.exe"))
        assertTrue(info.contains("Renderer Override: angle"))
        assertTrue(info.contains("Runtime: CoreCLR, Version Override: 8.0.0"))
        assertTrue(info.contains("VISIBLE_KEY: set"))
        assertTrue(info.contains("UNSET_KEY: unset"))
        assertFalse(info.contains("secret-value"))
    }

    @Test
    fun patchManagementInfoIncludesInstalledApplicableEnabledAndDisabledPatchSummaries() = withTempLogDir { dir ->
        val fixture = GameItem(
            id = "celeste_abcd1234",
            displayedName = "Celeste",
            gameId = "celeste",
            gameExePathRelative = "Celeste.exe"
        )
        managerFor(dir, listOf(fixture))
        val game = GameManager.get(fixture.id)!!
        writePatchModule(
            dir,
            id = "com.test.enabled_patch",
            name = "Enabled Patch",
            targetGames = listOf("celeste"),
            priority = 20
        )
        writePatchModule(
            dir,
            id = "com.test.disabled_patch",
            name = "Disabled Patch",
            targetGames = listOf("celeste"),
            priority = 10
        )
        writePatchModule(
            dir,
            id = "com.test.other_patch",
            name = "Other Patch",
            targetGames = listOf("terraria"),
            priority = 5
        )
        ModuleManager.initialize(Files.createDirectories(dir.toPath().resolve("modules")))
        runBlocking { GameManager.configure(game.id) { enabledModules = listOf("com.test.enabled_patch") } }

        val info = LogExportHelper.buildPatchManagementInfo()

        assertTrue(info.contains("Installed Patches: 3"))
        assertTrue(info.contains("Id: com.test.enabled_patch"))
        assertTrue(info.contains("Id: com.test.disabled_patch"))
        assertTrue(info.contains("Id: com.test.other_patch"))
        assertTrue(info.contains("Applicable Patches: 2"))
        assertTrue(info.contains("Enabled Applicable Patch Ids: com.test.enabled_patch"))
        assertTrue(info.contains("Disabled Applicable Patch Ids: com.test.disabled_patch"))
    }

    private fun withTempLogDir(block: (File) -> Unit) {
        val dir = Files.createTempDirectory("ralaunch-log-export-helper").toFile()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun File.createLogFile(name: String, content: String, modified: Long): File {
        return File(this, name).apply {
            writeText(content)
            setLastModified(modified)
        }
    }

    private fun managerFor(logsDir: File, games: List<GameItem>) = runBlocking {
        val root = Files.createDirectories(logsDir.toPath().resolve("games"))
        GameManager.initialize(root)
        games.forEachIndexed { index, game ->
            val directory = Files.createDirectories(root.resolve(game.id))
            Files.write(directory.resolve(game.gameExePathRelative), "assembly".toByteArray())
            GameManager.save(game, index)
        }
        GameManager.initialize(root)
    }

    /** 在 modules 根写入一个补丁模块目录（meta.json 含补丁专属字段与 DLL）。 */
    private fun writePatchModule(
        logsDir: File,
        id: String,
        name: String,
        targetGames: List<String>,
        priority: Int
    ) {
        val moduleDir = logsDir.toPath().resolve("modules").resolve(id)
        Files.createDirectories(moduleDir)
        Files.write(
            moduleDir.resolve("meta.json"),
            """
            {
              "id": "$id",
              "name": "$name",
              "description": "Test patch",
              "version": "1.2.3",
              "author": "Tester",
              "types": {
                "patch": {
                  "targetGames": [${targetGames.joinToString(",") { "\"$it\"" }}],
                  "dllFileName": "${id.substringAfterLast('.')}.dll",
                  "entryPoint": {
                    "typeName": "Test.Entry",
                    "methodName": "Start"
                  },
                  "priority": $priority,
                  "dependencies": {
                    "libs": ["lib$id.so"]
                  }
                }
              }
            }
            """.trimIndent().toByteArray(Charsets.UTF_8)
        )
    }
}
