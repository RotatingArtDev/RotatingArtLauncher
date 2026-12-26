package com.app.ralaunch.utils.installer

import com.app.ralaunch.strings.StringsResource.Strings
import android.app.Application
import com.app.ralaunch.utils.extractor.SafUriSources
import com.app.ralaunch.utils.GameManager
import com.app.ralaunch.utils.ModuleManager
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.deleteExisting
import kotlin.io.path.div
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readBytes
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 游戏文件检测回归测试：检测必须基于文件内部特征（zip 条目 / GOG gameinfo），
 * 与外层文件名无关，且本地路径与 SAF content URI 行为一致。
 *
 * 单元测试工作目录是 app/ 模块目录，仓库根目录 testcases/ 下提供真实样例。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class GameFileDetectionTest {

    // ==================== GOG .sh 安装器（gameinfo 特征） ====================

    @Test
    fun detectsTerrariaGogShByGameinfoRegardlessOfFileName() {
        val sh = createGogSh(
            fileName = "download_20260919_2134.bin",
            gameName = "Terraria",
            version = "v1.4.5.6"
        )

        val result = GameInstaller.detectGame(GameFile.of(sh))!!

        assertEquals(Strings.installer.gameTitles.terraria, result.definition.displayName)
        assertEquals("v1.4.5.6", result.version)
    }

    @Test
    fun detectsStardewValleyGogShByGameinfo() {
        val sh = createGogSh(
            fileName = "gog_offline_installer.sh",
            gameName = "Stardew Valley",
            version = "v1.6.15"
        )

        val result = GameInstaller.detectGame(GameFile.of(sh))!!

        assertEquals(Strings.installer.gameTitles.stardewValley, result.definition.displayName)
        assertEquals("v1.6.15", result.version)
    }

    @Test
    fun detectsGogShFromSafUri() {
        val sh = createGogSh(
            fileName = "saf-terraria.sh",
            gameName = "Terraria",
            version = "v1.4.5.6"
        )
        val context = RuntimeEnvironment.getApplication()
        val uri = SafUriSources.register(context, sh)

        val result = GameInstaller.detectGame(GameFile.of(context, uri))!!

        assertEquals(Strings.installer.gameTitles.terraria, result.definition.displayName)
        assertEquals("v1.4.5.6", result.version)
    }

    @Test
    fun localTerrariaGogSampleIsDetected() {
        val sample = Path.of("..", "testcases", "gogsh", "terraria_v1_4_5_6_89299.sh")
        assumeTrue("Local GOG sample is not available", Files.isRegularFile(sample))

        val result = GameInstaller.detectGame(GameFile.of(sample))!!

        assertEquals(Strings.installer.gameTitles.terraria, result.definition.displayName)
        assertEquals("v1.4.5.6", result.version)
    }

    @Test
    fun unrelatedGogShIsNotDetectedAsGame() {
        val sh = createGogSh(
            fileName = "some_other_gog_game.sh",
            gameName = "Baldur's Gate",
            version = "2.0"
        )

        assertNull(GameInstaller.detectGame(GameFile.of(sh)))
    }

    // ==================== ZIP（内部条目特征） ====================

    @Test
    fun detectsTerrariaZipByExecutableEntry() {
        val zip = createZip("no_name_match_at_all.zip", "Terraria.exe", "Content/Fonts/Death_Text.xnb")

        val result = GameInstaller.detectGame(GameFile.of(zip))!!

        assertEquals(Strings.installer.gameTitles.terraria, result.definition.displayName)
    }

    @Test
    fun detectsStardewValleyZipByExecutableEntry() {
        val zip = createZip("backup_2026.zip", "Stardew Valley.exe", "Content/XACT/Waves.xwb")

        val result = GameInstaller.detectGame(GameFile.of(zip))!!

        assertEquals(Strings.installer.gameTitles.stardewValley, result.definition.displayName)
    }

    @Test
    fun detectsCelesteZipByExecutableEntry() {
        val zip = createZip("my_game_backup.zip", "Celeste.exe", "Content/Fonts/dialog.xtt")

        val result = GameInstaller.detectGame(GameFile.of(zip))!!

        assertEquals(Strings.installer.gameTitles.celeste, result.definition.displayName)
    }

    @Test
    fun detectsCelesteItchIoZipFromSample() {
        // itch.io 发行包为扁平结构：Celeste.exe 与 Content/ 均在压缩包根目录
        val zip = Path.of("..", "testcases", "itchio", "celeste-linux.zip")
        assumeTrue("Local itch.io Celeste sample is not available", Files.isRegularFile(zip))

        val result = GameInstaller.detectGame(GameFile.of(zip))!!

        assertEquals(Strings.installer.gameTitles.celeste, result.definition.displayName)
    }

    @Test
    fun detectedNamesKeepLocalizedGameTitlesAndOmitGamePrefixesForLoaders() {
        assertEquals(Strings.installer.gameTitles.terraria, GameDefinition.TERRARIA.detectedName)
        assertEquals(Strings.installer.gameTitles.stardewValley, GameDefinition.STARDEW_VALLEY.detectedName)
        assertEquals("tModLoader", GameDefinition.TMODLOADER.detectedName)
        assertEquals("Everest", GameDefinition.EVEREST.detectedName)
        assertEquals("SMAPI", GameDefinition.SMAPI.detectedName)
    }

    @Test
    fun detectsTModLoaderByInternalEntriesOnly() {
        // 文件名不含 "tmodloader"：仅凭 tModLoader.dll + tModLoader.deps.json 识别
        val zip = createZip("unknown_release_42.zip", "tModLoader.dll", "tModLoader.deps.json", "serverconfig.txt")

        val result = GameInstaller.detectModLoader(GameFile.of(zip))!!

        assertEquals(Strings.installer.gameTitles.tModLoader, result.definition.displayName)
    }

    @Test
    fun detectsEverestZipFromSample() {
        val zip = Path.of("..", "testcases", "everest.zip")
        assumeTrue("Local everest sample is not available", Files.isRegularFile(zip))

        val result = GameInstaller.detectModLoader(GameFile.of(zip))!!

        assertEquals(Strings.installer.gameTitles.everest, result.definition.displayName)
    }

    @Test
    fun detectsSMAPIInstallerZipFromSampleWithVersion() {
        val zip = Path.of("..", "testcases", "SMAPI-4.5.2-installer.zip")
        assumeTrue("Local SMAPI sample is not available", Files.isRegularFile(zip))

        val result = GameInstaller.detectModLoader(GameFile.of(zip))!!

        assertEquals(Strings.installer.gameTitles.smapi, result.definition.displayName)
        assertEquals("4.5.2", result.version)
    }

    @Test
    fun zipPathsMatchDirectoryEntriesAndNestedNamesIgnoringCase() {
        val file = GameFile.of(createZip("release.zip", "Main/Everest-Lib/", "bin/CELESTE.EXE"))
        val zip = file.container as GameFileInspector.Container.Zip
        assertEquals(Path.of("Main", "Everest-Lib"), zip.entryPaths.first())
        assertTrue(zip.hasPath(Path.of("main/everest-lib/")))
        assertTrue(zip.hasEntryNamed("Celeste.exe"))
        assertFalse(zip.hasPath(Path.of("Celeste.exe")))
    }

    @Test
    fun detectsSmapiFromRootInternalDirectoryEvenAfterUnrelatedDat() {
        val file = GameFile.of(createZip("release.zip", "other/install.dat", "internal/linux/install.dat"))
        assertEquals(GameDefinition.SMAPI, GameInstaller.detectModLoader(file)?.definition)
    }

    @Test
    fun detectsSMAPIInstalledFormatByAssemblyEntry() {
        val zip = createZip("mod-pack.zip", "StardewModdingAPI.dll", "smapi-internal/SMAPI.Toolkit.dll")

        val result = GameInstaller.detectModLoader(GameFile.of(zip))!!

        assertEquals(Strings.installer.gameTitles.smapi, result.definition.displayName)
    }

    @Test
    fun modLoaderArchivesAreNotDetectedAsGames() {
        listOf(
            Path.of("..", "testcases", "tModLoader.zip"),
            Path.of("..", "testcases", "everest.zip"),
            Path.of("..", "testcases", "SMAPI-4.5.2-installer.zip")
        ).forEach { zip ->
            assumeTrue("Local sample is not available: $zip", Files.isRegularFile(zip))
            assertNull(GameInstaller.detectGame(GameFile.of(zip)))
        }
    }

    // ==================== 拒绝无关文件 ====================

    @Test
    fun rejectsUnrelatedZipContent() {
        val zip = createZip("celeste_like.zip", "readme.txt", "setup/other.dll")

        assertNull(GameInstaller.detectGame(GameFile.of(zip)))
        assertNull(GameInstaller.detectModLoader(GameFile.of(zip)))
    }

    @Test
    fun rejectsNonArchiveAsContainer() {
        val text = Files.createTempFile("not-an-archive", ".zip")
        text.writeText("plain text content")

        assertNull(GameFile.of(text).container)
        assertNull(GameInstaller.detectGame(GameFile.of(text)))
        assertNull(GameInstaller.detectModLoader(GameFile.of(text)))
    }

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun initializeStorage(): Path {
        val games = temporaryFolder.newFolder("games").toPath()
        GameManager.initialize(games)
        ModuleManager.initialize(temporaryFolder.newFolder("modules").toPath())
        return games
    }

    @Test
    fun rejectsMismatchedAndUnknownLoadersBeforeExtraction() = runBlocking {
        val games = initializeStorage()
        val game = GameFile.of(createZip("game.zip", "Celeste.exe"))
        val loader = GameFile.of(createZip("loader.zip", "tModLoader.dll", "tModLoader.deps.json"))
        assertSame(GameInstaller.detectGame(game)!!, GameInstaller.detectGame(game))
        assertSame(GameInstaller.detectModLoader(loader)!!, GameInstaller.detectModLoader(loader))
        for (invalid in listOf(loader, game)) {
            val result = GameInstaller.install(game, invalid) { error("Unexpected extraction") }
            assertTrue(result is GameInstaller.Result.Failure && result.cause is IllegalArgumentException)
        }
        assertTrue(GameManager.currentGames.isEmpty())
        assertTrue(games.listDirectoryEntries().none { it.isDirectory() })
    }

    @Test
    fun failureAndCancellationRollBackOnlyUncommittedFiles() = runBlocking {
        val games = initializeStorage()
        val game = GameFile.of(createZip("game.zip", "Terraria.exe", "icon.png"))
        val saved = GameInstaller.install(game) as GameInstaller.Result.Success
        val existing = games.resolve(saved.gameItem.id)
        val failure = GameInstaller.install(game) { if (it.progress == 98) error("before commit") }
        assertTrue(failure is GameInstaller.Result.Failure && failure.message == "before commit")
        val task = launch {
            GameInstaller.install(game) { if (it.progress == 95) cancel() }
        }
        task.join()
        assertTrue(task.isCancelled)
        assertEquals(listOf(existing), games.listDirectoryEntries().filter { it.isDirectory() })
        assertTrue(Files.exists(existing.resolve("Terraria.exe")))
        assertEquals(listOf(saved.gameItem.id), GameManager.currentGames.map { it.id })
    }

    @Test
    fun missingLaunchTargetRollsBackOnSaveFailure() = runBlocking {
        val games = initializeStorage()
        val game = GameFile.of(createZip("game.zip", "Terraria.exe", "icon.png"))
        val result = GameInstaller.install(game) {
            if (!it.canCancel && it.progress < 100) {
                val root = games.listDirectoryEntries().single { dir -> dir.isDirectory() }
                root.resolve("Terraria.exe").deleteExisting()
            }
        }
        assertTrue(result is GameInstaller.Result.Failure)
        assertTrue(GameManager.currentGames.isEmpty())
        assertTrue(games.listDirectoryEntries().none { it.isDirectory() })
    }

    @Test
    fun zippedTerrariaKeepsModLoaderInsideItsOwnStorage() = runBlocking {
        val games = initializeStorage()
        val game = GameFile.of(createZip("game.zip", "Terraria.exe"))
        val loader = GameFile.of(
            createZip(
                "loader.zip", "release/tModLoader.dll", "release/tModLoader.deps.json",
                "release/icon.png", "release/content/nested.txt"
            )
        )
        val result = GameInstaller.install(game, loader) { if (it.progress == 100) error("observer failed") }
        assertTrue(result.toString(), result is GameInstaller.Result.Success)
        val item = (result as GameInstaller.Result.Success).gameItem
        assertEquals("tModLoader", item.gameId)
        assertEquals("tModLoader/tModLoader.dll", item.gameExePathRelative)
        assertTrue(Files.exists(games.resolve(item.id).resolve(item.gameExePathRelative)))
        assertEquals("tModLoader/icon.png", item.iconPathRelative)
        val root = games.resolve(item.id)
        assertTrue(Files.isRegularFile(root.resolve("tModLoader/content/nested.txt")))
        assertTrue(root.listDirectoryEntries("temp_tmodloader_*").isEmpty())
        assertFalse(Files.exists(games.resolve("tModLoader")))
    }

    @Test
    fun smapiInstallerPatchesNestedFilesAndCleansTempDirectory() = runBlocking {
        val games = initializeStorage()
        val game = GameFile.of(createZip("game.zip", "Stardew Valley.exe", "icon.png"))
        val dll = ByteArray(160).apply { this[0x85] = 0x86.toByte() }
        val payload = temporaryFolder.newFile("install.dat").toPath()
        ZipOutputStream(Files.newOutputStream(payload)).use { out ->
            for (name in listOf("StardewModdingAPI.dll", "smapi-internal/lib/test.dll")) {
                out.putNextEntry(ZipEntry(name))
                out.write(dll)
                out.closeEntry()
            }
            out.putNextEntry(ZipEntry("smapi-internal/lib/test.deps.json"))
            out.write("runtime/linux-x64".toByteArray())
            out.closeEntry()
        }
        val installer = temporaryFolder.newFile("smapi.zip").toPath()
        ZipOutputStream(Files.newOutputStream(installer)).use { out ->
            out.putNextEntry(ZipEntry("SMAPI installer/internal/windows/install.dat"))
            out.write(byteArrayOf(0))
            out.closeEntry()
            out.putNextEntry(ZipEntry("SMAPI installer/internal/linux/install.dat"))
            Files.copy(payload, out)
            out.closeEntry()
        }
        val result = GameInstaller.install(game, GameFile.of(installer))
        assertTrue(result.toString(), result is GameInstaller.Result.Success)
        val root = games.resolve((result as GameInstaller.Result.Success).gameItem.id)
        assertEquals(0xAA.toByte(), root.resolve("StardewModdingAPI.dll").readBytes()[0x85])
        assertEquals(0xAA.toByte(), root.resolve("smapi-internal/lib/test.dll").readBytes()[0x85])
        assertEquals("runtime", root.resolve("smapi-internal/lib/test.deps.json").readText())
        assertTrue(root.listDirectoryEntries("_smapi_temp_*").isEmpty())
    }

    // ==================== 样例构造 ====================

    private fun createZip(fileName: String, vararg entries: String): Path {
        val dir = temporaryFolder.newFolder().toPath()
        val zip = dir / fileName
        ZipOutputStream(Files.newOutputStream(zip)).use { out ->
            entries.forEach { name ->
                out.putNextEntry(ZipEntry(name))
                out.write(ByteArray(16))
                out.closeEntry()
            }
        }
        return zip
    }

    /** 构造 makeself 头 + 内嵌 game_data.zip 的最小 GOG .sh 样例 */
    private fun createGogSh(fileName: String, gameName: String, version: String): Path {
        val dir = temporaryFolder.newFolder().toPath()
        val gameData = dir / "game_data.zip"
        ZipOutputStream(Files.newOutputStream(gameData)).use { zip ->
            zip.putNextEntry(ZipEntry("data/noarch/gameinfo"))
            zip.write("$gameName\n$version\nbuild\nen-US".toByteArray())
            zip.closeEntry()
        }
        val gogSh = dir / fileName
        Files.newOutputStream(gogSh).use { output ->
            // 与真实 makeself 一致：#! 脚本头，SKIP=3 恰好跳过 3 行头（25 字节），
            // SIZE=0 表示无 mojosetup.tar.gz 载荷，zip 数据直接跟随
            output.write("#!/bin/sh\nSKIP=3\nSIZE=0\n".toByteArray())
            output.write(Files.readAllBytes(gameData))
        }
        return gogSh
    }
}
