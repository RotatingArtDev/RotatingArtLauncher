package com.app.ralaunch.utils.mods

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RemoteModsTest {
    @get:Rule val temp = TemporaryFolder()
    private fun mod(id: String, vararg dependencies: ModDependency) =
        RemoteMod(id, "1.10", "https://example.com/$id", 100, dependencies.toList())
    private fun dep(id: String) = ModDependency(id, "1.0")

    @Test fun `required closure updates old versions once, handles cycles and ignores optional and built in modules`() {
        val root = mod("Root", dep("A"), dep("B"), dep("Everest"), dep("Optional").copy(optional = true))
        val a = mod("A", dep("Shared"))
        val b = mod("B", dep("Shared"))
        val shared = mod("Shared", dep("Root"))
        val local = listOf(LocalMod("renamed.zip", false, listOf(ModModule("Shared", "1.9"))))
        val plan = EverestSource.plan(root, listOf(root, a, b, shared, mod("Optional")).associateBy { it.id }, local)
        assertEquals(listOf(shared, b, a, root), plan.files)
        assertEquals(setOf("Shared"), plan.disabled)
        assertTrue(plan.unavailable.isEmpty())
    }

    @Test fun `newer local versions are kept and their missing dependencies are checked`() {
        val root = mod("Root")
        val local = listOf(LocalMod("x", true, listOf(ModModule("Root", "1.11", listOf(dep("A"), dep("B"), dep("C"))))))
        val a = mod("A")
        val plan = EverestSource.plan(root, listOf(root, a, mod("B").copy(version = "2.0")).associateBy { it.id }, local)
        assertEquals(setOf("B", "C"), plan.unavailable)
        assertTrue(a in plan.files)
        assertFalse(root in plan.files)
    }

    @Test fun `current root still upgrades satisfied dependencies but leaves optional modules alone`() {
        val root = mod("Root", dep("A"), dep("B").copy(optional = true))
        val a = mod("A")
        val local = listOf(LocalMod("root.zip", true, listOf(ModModule("Root", "1.10", root.dependencies))),
            LocalMod("a.zip", true, listOf(ModModule("A", "1.2"))))
        val catalog = listOf(root, a, mod("B")).associateBy { it.id }
        assertEquals(listOf(a), EverestSource.plan(root, catalog, local).files)
    }

    @Test fun `only the current file follows the batch status and partial progress`() {
        val files = listOf(mod("B"), mod("C").copy(size = 0), mod("A"))
        val task = ModDownload("id", "Everest", "game", "Celeste", "A", files, index = 1, bytes = 30, total = 80)
        for (status in DownloadStatus.entries.filterNot { it == DownloadStatus.Complete }) {
            val batch = task.copy(status = status)
            assertEquals(listOf(DownloadStatus.Complete, status, DownloadStatus.Waiting), files.indices.map(batch::fileStatus))
            assertEquals(listOf(100L, 30L, 0L), files.indices.map(batch::received))
            assertEquals(listOf(100L, 80L, 100L), files.indices.map(batch::size))
        }
        val complete = task.copy(index = files.size, status = DownloadStatus.Complete)
        assertTrue(files.indices.all { complete.fileStatus(it) == DownloadStatus.Complete })
    }

    @Test fun `journal restores only committed packages and resumes paused`() {
        val task = ModDownload("id", "Everest", "game", "Celeste", "A", listOf(mod("B"), mod("A")), 1,
            DownloadStatus.Running, 30, 100)
        assertEquals(130L, task.files.indices.sumOf(task::received))
        val restored = Json.decodeFromString<ModDownload>(Json.encodeToString(task))
        assertEquals(DownloadStatus.Paused, restored.status)
        assertEquals(1, restored.index)
        assertEquals(100L, restored.files.indices.sumOf(restored::received))
    }

    @Test fun `update preserves custom archive name and blacklist and rejects unrelated or invalid data`() {
        val mods = EverestMods(temp.newFolder().toPath())
        val file = temp.newFile().toPath()
        fun archive(name: String, version: String) {
            ZipOutputStream(file.toFile().outputStream()).use {
                it.putNextEntry(ZipEntry("everest.yaml"))
                it.write("- Name: $name\n  Version: $version".toByteArray())
            }
        }
        archive("Test", "1.9")
        file.toFile().inputStream().use { mods.install("Custom.zip", it) }
        mods.setEnabled("Custom.zip", false)
        val original = mods.list()
        archive("Other", "1.10")
        assertThrows(NoSuchElementException::class.java) { mods.installRemote(mod("Test"), file) }
        assertEquals(original, mods.list())
        archive("Test", "1.10")
        mods.installRemote(mod("Test"), file)
        assertEquals(LocalMod("Custom.zip", false, listOf(ModModule("Test", "1.10"))), mods.list().single())
        archive("Extra", "1.10")
        mods.installRemote(mod("Extra"), file)
        assertEquals(listOf("Custom.zip", "Extra.zip"), mods.list().map { it.id })
    }
}
