package com.app.ralaunch.utils.controls

import com.app.ralaunch.config.AppConstants
import com.app.ralaunch.models.ControlLayout
import com.app.ralaunch.models.ControlPackInfo
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.outputStream
import kotlin.io.path.readText
import kotlin.io.path.writeText

class ControlPackManagerTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun newRoot(): Path =
        temporaryFolder.newFolder("ControlPacks${System.nanoTime()}").toPath()

    /** 在 installed/<id> 下写入 manifest 与 layout（模拟磁盘上的既有包）。 */
    private fun writePack(
        root: Path,
        id: String,
        name: String = id,
        layoutName: String = name
    ): Path =
        root.resolve(ControlPackManager.INSTALLED_DIR_NAME).resolve(id).createDirectories().also { dir ->
            dir.resolve(ControlPackInfo.MANIFEST_FILE_NAME)
                .writeText("""{"id":"$id","name":"$name"}""")
            dir.resolve(ControlPackInfo.LAYOUT_FILE_NAME)
                .writeText("""{"name":"$layoutName","version":3,"controls":[]}""")
        }

    private fun writeZip(zipPath: Path, vararg entries: Pair<String, String>) {
        ZipOutputStream(zipPath.outputStream().buffered()).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
    }

    private fun stateJson(root: Path): String =
        root.resolve(AppConstants.Files.CONTROL_PACK_MANAGER).readText()

    @Test
    fun `initialize scans installed packs sorted by id and skips invalid directories`() {
        val root = newRoot()
        writePack(root, "pack_b", "B")
        writePack(root, "pack_a", "A")
        // manifest 存在但无法作为文件读取
        root.resolve(ControlPackManager.INSTALLED_DIR_NAME).resolve("unreadable")
            .resolve(ControlPackInfo.MANIFEST_FILE_NAME).createDirectories()
        // 无 manifest 的目录
        root.resolve(ControlPackManager.INSTALLED_DIR_NAME).resolve("no_manifest").createDirectories()
        // manifest id 与目录名不一致
        root.resolve(ControlPackManager.INSTALLED_DIR_NAME).resolve("other").createDirectories()
            .resolve(ControlPackInfo.MANIFEST_FILE_NAME).writeText("""{"id":"mismatch","name":"X"}""")

        ControlPackManager.initialize(root)

        assertEquals(listOf("pack_a", "pack_b"), ControlPackManager.currentPacks.map { it.id })
        assertEquals(listOf("A", "B"), ControlPackManager.currentPacks.map { it.name })
    }

    @Test
    fun `createPack writes manifest and empty layout and survives restart`() = runBlocking {
        val root = newRoot()
        ControlPackManager.initialize(root)

        val pack = ControlPackManager.create("Xbox 布局", author = "alice")

        val dir = root.resolve(ControlPackManager.INSTALLED_DIR_NAME).resolve(pack.id)
        assertTrue(dir.resolve(ControlPackInfo.MANIFEST_FILE_NAME).exists())
        val layout = ControlPackManager.layout(pack.id)
        assertNotNull(layout)
        assertEquals("Xbox 布局", layout!!.name)
        assertEquals(pack.id, layout.id)
        assertEquals("alice", ControlPackManager.get(pack.id)?.author)

        // 重启后仍在列表中，且作为唯一包被回退选中
        ControlPackManager.initialize(root)
        assertEquals(listOf(pack.id), ControlPackManager.currentPacks.map { it.id })
        assertEquals(pack.id, ControlPackManager.selectedPackId)
    }

    @Test
    fun `createPack rejects blank name`() = runBlocking {
        try {
            ControlPackManager.create(" ")
            fail("Expected IllegalArgumentException for blank name")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun `selectedPackId persists explicit selection and falls back after delete`() = runBlocking {
        val root = newRoot()
        writePack(root, "pack_a", "A")
        writePack(root, "pack_b", "B")
        ControlPackManager.initialize(root)

        ControlPackManager.select("pack_b")
        assertEquals("pack_b", ControlPackManager.selectedPackId)
        assertEquals("pack_b", stateJson(root).let { Json.parseToJsonElement(it).jsonObject["selectedPackId"]!!.jsonPrimitive.content })

        // 重启后显式选中保留
        ControlPackManager.initialize(root)
        assertEquals("pack_b", ControlPackManager.selectedPackId)

        // 删除选中包后回退到首个包
        assertTrue(ControlPackManager.remove("pack_b"))
        assertEquals("pack_a", ControlPackManager.selectedPackId)
        ControlPackManager.initialize(root)
        assertEquals("pack_a", ControlPackManager.selectedPackId)
    }

    @Test
    fun `select rejects unknown pack and null clears selection`() = runBlocking {
        val root = newRoot()
        writePack(root, "pack_a", "A")
        ControlPackManager.initialize(root)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { ControlPackManager.select("ghost") }
        }
        ControlPackManager.select("pack_a")
        ControlPackManager.select(null)
        assertNull(Json.parseToJsonElement(stateJson(root)).jsonObject["selectedPackId"]?.jsonPrimitive?.contentOrNull)
        // 状态清除后读取侧仍回退首个包
        assertEquals("pack_a", ControlPackManager.selectedPackId)
    }

    @Test
    fun `quick switch tracks ids filters deleted packs and persists order`() = runBlocking {
        val root = newRoot()
        writePack(root, "pack_a", "A")
        writePack(root, "pack_b", "B")
        writePack(root, "pack_c", "C")
        ControlPackManager.initialize(root)

        assertTrue(ControlPackManager.quickSwitchIds.isEmpty())
        ControlPackManager.setQuickSwitch("pack_c", true)
        ControlPackManager.setQuickSwitch("pack_a", true)
        // 重复添加幂等
        ControlPackManager.setQuickSwitch("pack_a", true)
        assertEquals(listOf("pack_c", "pack_a"), ControlPackManager.quickSwitchIds)
        assertEquals(listOf("pack_c", "pack_a"), ControlPackManager.quickSwitchPacks.map { it.id })

        ControlPackManager.setQuickSwitch("pack_c", false)
        assertEquals(listOf("pack_a"), ControlPackManager.quickSwitchIds)

        // 删除包后自动从快速切换中消失（含重启后）
        assertTrue(ControlPackManager.remove("pack_a"))
        assertTrue(ControlPackManager.quickSwitchIds.isEmpty())
        ControlPackManager.initialize(root)
        assertTrue(ControlPackManager.quickSwitchIds.isEmpty())
    }

    @Test
    fun `loading copying and saving preserve zero and near-zero opacity`() = runBlocking {
        val root = newRoot()
        val dir = writePack(root, "pack_a")
        dir.resolve(ControlPackInfo.LAYOUT_FILE_NAME).writeText(
            """{"name":"A","version":3,"controls":[
                {"type":"button","opacity":0.0,"borderOpacity":0.0,"textOpacity":0.0},
                {"type":"text","opacity":0.01,"borderOpacity":0.005,"textOpacity":0.015}
            ]}"""
        )
        ControlPackManager.initialize(root)
        val layout = requireNotNull(ControlPackManager.layout("pack_a"))
        val copy = layout.deepCopy()
        ControlPackManager.save("pack_a", copy)
        val reloaded = requireNotNull(ControlPackManager.layout("pack_a"))
        for (snapshot in listOf(layout, copy, reloaded)) {
            assertEquals(
                listOf(Triple(0f, 0f, 0f), Triple(0.01f, 0.005f, 0.015f)),
                snapshot.controls.map { Triple(it.opacity, it.borderOpacity, it.textOpacity) }
            )
        }
    }

    @Test
    fun `save persists layout and syncs manifest name`() = runBlocking {
        val root = newRoot()
        writePack(root, "pack_a", "A")
        ControlPackManager.initialize(root)

        val layout = ControlLayout(name = "Renamed").apply {
            id = "pack_a"
            controls = mutableListOf()
        }
        ControlPackManager.save("pack_a", layout)

        val reloaded = ControlPackManager.layout("pack_a")
        assertEquals("Renamed", reloaded?.name)
        assertEquals("Renamed", ControlPackManager.get("pack_a")?.name)

        // 重启后布局与 manifest 均为新值
        ControlPackManager.initialize(root)
        assertEquals("Renamed", ControlPackManager.layout("pack_a")?.name)
        assertEquals("Renamed", ControlPackManager.get("pack_a")?.name)
    }

    @Test
    fun `save rejects unknown pack`() = runBlocking {
        ControlPackManager.initialize(newRoot())
        try {
            ControlPackManager.save("ghost", ControlLayout())
            fail("Expected IllegalArgumentException for unknown pack")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun `rename updates manifest and layout name`() = runBlocking {
        val root = newRoot()
        writePack(root, "pack_a", "A", layoutName = "A")
        ControlPackManager.initialize(root)

        ControlPackManager.rename("pack_a", "B")

        assertEquals("B", ControlPackManager.get("pack_a")?.name)
        assertEquals("B", ControlPackManager.layout("pack_a")?.name)
        ControlPackManager.initialize(root)
        assertEquals("B", ControlPackManager.get("pack_a")?.name)
    }

    @Test
    fun `remove removes directory and returns false for unknown id`() = runBlocking {
        val root = newRoot()
        writePack(root, "pack_a", "A")
        ControlPackManager.initialize(root)

        assertFalse(ControlPackManager.remove("ghost"))
        assertTrue(ControlPackManager.remove("pack_a"))
        assertFalse(
            root.resolve(ControlPackManager.INSTALLED_DIR_NAME).resolve("pack_a").exists()
        )
        assertTrue(ControlPackManager.currentPacks.isEmpty())
        assertNull(ControlPackManager.layout("pack_a"))
    }

    @Test
    fun `install installs zip with root manifest`() = runBlocking {
        val root = newRoot()
        ControlPackManager.initialize(root)
        val zip = temporaryFolder.newFolder("zips").toPath().resolve("p.zip")
        writeZip(
            zip,
            "manifest.json" to """{"id":"pack_zip","name":"Zipped"}""",
            "layout.json" to """{"name":"Zipped","version":3,"controls":[]}""",
            "assets/tex.png" to "png-bytes"
        )

        val result = ControlPackManager.install(zip)

        assertTrue(result.exceptionOrNull()?.message ?: "", result.isSuccess)
        assertEquals("pack_zip", result.getOrNull()!!.id)
        assertEquals("Zipped", ControlPackManager.layout("pack_zip")?.name)
        assertEquals(
            setOf("tex.png"),
            ControlPackManager.assetsDirectory("pack_zip")!!.listDirectoryEntries().map { it.name }.toSet()
        )
        assertTrue(ControlPackManager.install(zip, expectedId = "other").isFailure)
        assertTrue(ControlPackManager.install(zip, expectedId = "pack_zip", replaceExisting = false).isFailure)
        assertEquals("Zipped", ControlPackManager.layout("pack_zip")?.name)
        // 替换安装同 id 包
        writeZip(
            zip,
            "manifest.json" to """{"id":"pack_zip","name":"Zipped 2"}""",
            "layout.json" to """{"name":"Zipped 2","version":3,"controls":[]}"""
        )
        ControlPackManager.install(zip)
        assertEquals("Zipped 2", ControlPackManager.get("pack_zip")?.name)
        assertNull(ControlPackManager.assetsDirectory("pack_zip"))
    }

    @Test
    fun `install strips single top-level directory prefix`() = runBlocking {
        val root = newRoot()
        ControlPackManager.initialize(root)
        val zip = temporaryFolder.newFolder("zips").toPath().resolve("nested.zip")
        writeZip(
            zip,
            "pack_nested/manifest.json" to """{"id":"pack_nested","name":"Nested"}""",
            "pack_nested/layout.json" to """{"name":"Nested","version":3,"controls":[]}""",
            "pack_nested/assets/deep/tex.png" to "png-bytes"
        )

        val result = ControlPackManager.install(zip)

        assertTrue(result.exceptionOrNull()?.message ?: "", result.isSuccess)
        assertEquals("pack_nested", ControlPackManager.currentPacks.single().id)
        assertNotNull(ControlPackManager.assetsDirectory("pack_nested"))
    }

    @Test
    fun `install rejects archive without manifest and path traversal entries`() = runBlocking {
        val root = newRoot()
        ControlPackManager.initialize(root)
        val zipDir = temporaryFolder.newFolder("zips").toPath()

        val noManifest = zipDir.resolve("no_manifest.zip")
        writeZip(noManifest, "layout.json" to """{"name":"X","version":3,"controls":[]}""")
        assertTrue(ControlPackManager.install(noManifest).isFailure)
        assertTrue(ControlPackManager.currentPacks.isEmpty())

        val traversal = zipDir.resolve("traversal.zip")
        writeZip(
            traversal,
            "manifest.json" to """{"id":"pack_bad","name":"Bad"}""",
            "../evil.txt" to "evil"
        )
        assertTrue(ControlPackManager.install(traversal).isFailure)
        assertFalse(root.resolve(ControlPackManager.INSTALLED_DIR_NAME).resolve("evil.txt").exists())
        assertTrue(ControlPackManager.currentPacks.none { it.id == "pack_bad" })
    }

    @Test
    fun `failed replacements preserve installed files and settings after restart`() = runBlocking {
        val root = newRoot()
        val dir = writePack(root, "pack_a", "Original")
        val texture = dir.resolve("assets").createDirectories().resolve("tex.png")
        texture.writeText("original texture")
        ControlPackManager.initialize(root)
        ControlPackManager.setQuickSwitch("pack_a", true)
        val zip = root.resolve("replacement.zip")
        val manifest = "manifest.json" to """{"id":"pack_a","name":"New"}"""
        val layout = "layout.json" to """{"name":"New"}"""
        for (entries in listOf(
            listOf(manifest),
            listOf(manifest, "layout.json" to "invalid"),
            listOf(manifest, layout, "../outside" to "bad"),
            listOf(manifest, layout, "assets\\..\\..\\outside" to "bad"),
            listOf(manifest, layout, "./layout.json" to "duplicate")
        )) {
            writeZip(zip, *entries.toTypedArray())
            assertTrue(ControlPackManager.install(zip).isFailure)
            assertEquals("Original", ControlPackManager.get("pack_a")?.name)
            assertEquals("Original", ControlPackManager.layout("pack_a")?.name)
            assertEquals("original texture", texture.readText())
        }
        assertTrue(root.listDirectoryEntries(".pack-*").isEmpty())
        ControlPackManager.initialize(root)
        assertEquals("Original", ControlPackManager.layout("pack_a")?.name)
        assertEquals(listOf("pack_a"), ControlPackManager.quickSwitchIds)
    }

    @Test
    fun `failed manifest commit restores previous layout`() = runBlocking {
        val root = newRoot()
        val dir = writePack(root, "pack_a", "Original")
        ControlPackManager.initialize(root)
        val manifest = dir.resolve("manifest.json")
        manifest.deleteExisting()
        manifest.createDirectories().resolve("block").writeText("occupied")
        assertThrows(java.io.IOException::class.java) {
            runBlocking { ControlPackManager.updateInfo("pack_a", ControlPackManager.get("pack_a")!!.copy(name = "New")) }
        }
        assertEquals("Original", ControlPackManager.layout("pack_a")?.name)
        assertEquals("Original", ControlPackManager.get("pack_a")?.name)
    }

    @Test
    fun `failed settings commit restores removed directory and selection`() = runBlocking {
        val root = newRoot()
        writePack(root, "pack_a")
        writePack(root, "pack_b")
        ControlPackManager.initialize(root)
        ControlPackManager.select("pack_b")
        ControlPackManager.setQuickSwitch("pack_b", true)
        val state = root.resolve(AppConstants.Files.CONTROL_PACK_MANAGER)
        state.deleteExisting()
        state.createDirectories().resolve("block").writeText("occupied")
        assertThrows(java.io.IOException::class.java) {
            runBlocking { ControlPackManager.remove("pack_b") }
        }
        assertEquals("pack_b", ControlPackManager.selectedPackId)
        assertEquals(listOf("pack_b"), ControlPackManager.quickSwitchIds)
        assertNotNull(ControlPackManager.layout("pack_b"))
    }

    @Test
    fun `preview images stay inside their own pack`() {
        val root = newRoot()
        val dir = writePack(root, "pack_a")
        dir.resolve("manifest.json").writeText(
            """{"id":"pack_a","name":"A","previewImagePaths":["preview.png","../outside.png"]}"""
        )
        dir.resolve("preview.png").writeText("preview")
        dir.parent.resolve("outside.png").writeText("outside")
        ControlPackManager.initialize(root)
        assertEquals(listOf(dir.resolve("preview.png")), ControlPackManager.previewImages("pack_a"))
    }

    @Test
    fun `export then install roundtrips layout and assets`() = runBlocking {
        val root = newRoot()
        writePack(root, "pack_a", "A")
        // 追加一个资源文件
        val assets = root.resolve(ControlPackManager.INSTALLED_DIR_NAME).resolve("pack_a").resolve(ControlPackInfo.ASSETS_DIR_NAME).createDirectories()
        assets.resolve("tex.png").writeText("png-bytes")
        ControlPackManager.initialize(root)

        val zip = temporaryFolder.newFolder("out").toPath().resolve("export.zip")
        val export = ControlPackManager.export("pack_a", zip)
        assertTrue(export.exceptionOrNull()?.message ?: "", export.isSuccess)

        assertTrue(ControlPackManager.remove("pack_a"))
        val install = ControlPackManager.install(zip)
        assertTrue(install.exceptionOrNull()?.message ?: "", install.isSuccess)

        assertEquals("A", ControlPackManager.layout("pack_a")?.name)
        assertEquals("png-bytes", ControlPackManager.assetsDirectory("pack_a")!!.resolve("tex.png").readText())
    }

    @Test
    fun `export rejects destinations inside the pack before opening them`() = runBlocking {
        val root = newRoot()
        val dir = writePack(root, "pack_a")
        ControlPackManager.initialize(root)
        assertTrue(ControlPackManager.export("pack_a", dir.resolve("layout.json")).isFailure)
        assertEquals("pack_a", ControlPackManager.layout("pack_a")?.name)
    }

    @Test
    fun `export rejects unknown pack`() = runBlocking {
        ControlPackManager.initialize(newRoot())
        val out = temporaryFolder.newFolder("exports").toPath().resolve("out.zip")
        assertTrue(ControlPackManager.export("ghost", out).isFailure)
    }

    @Test
    fun `refresh registers externally written packs like store downloads`() = runBlocking {
        val root = newRoot()
        ControlPackManager.initialize(root)
        assertTrue(ControlPackManager.currentPacks.isEmpty())

        writePack(root, "pack_ext", "External")
        assertTrue(ControlPackManager.currentPacks.isEmpty())

        ControlPackManager.refresh()
        assertEquals(listOf("pack_ext"), ControlPackManager.currentPacks.map { it.id })
    }

    @Test
    fun `storagePath validates ids and directory requires existing pack`() {
        val root = newRoot()
        writePack(root, "pack_a", "A")
        ControlPackManager.initialize(root)

        for (id in listOf("", " ", "..", "../outside", "/absolute", "trailing/", "nested\\id")) {
            assertThrows(IllegalArgumentException::class.java) { ControlPackManager.storagePath(id) }
        }
        assertEquals(
            root.resolve(ControlPackManager.INSTALLED_DIR_NAME).resolve("pack_a"),
            ControlPackManager.directory("pack_a")
        )
        // 未登记的包目录不存在 → toRealPath 抛 IOException（同 GameManager.directory）
        assertThrows(java.io.IOException::class.java) { ControlPackManager.directory("ghost") }
    }

    @Test
    fun `content accessors return null for unknown pack`() {
        ControlPackManager.initialize(newRoot())
        assertNull(ControlPackManager.layout("ghost"))
        assertNull(ControlPackManager.assetsDirectory("ghost"))
        assertNull(ControlPackManager.createAssetsDirectory("ghost"))
        assertNull(ControlPackManager.iconPath("ghost"))
        assertNull(ControlPackManager.currentLayout)
    }

    @Test
    fun `createAssetsDirectory creates directory under registered pack`() {
        val root = newRoot()
        writePack(root, "pack_a", "A")
        ControlPackManager.initialize(root)

        val assetsDir = ControlPackManager.createAssetsDirectory("pack_a")

        assertNotNull(assetsDir)
        assertTrue(assetsDir!!.isDirectory())
        assertEquals(
            ControlPackManager.directory("pack_a").resolve(ControlPackInfo.ASSETS_DIR_NAME),
            assetsDir
        )
    }
}
