package com.app.ralaunch.utils.mods

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readBytes
import kotlin.io.path.readText
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText

class EverestModsTest {
    @get:Rule val folder = TemporaryFolder()
    private val directory get() = folder.root.toPath().resolve("Mods")
    private val mods get() = EverestMods(directory)
    private val manifest = "- Name: Test\n  Version: 1.10"

    @Test fun `matches Everest containers and manifest precedence without flattening modules`() {
        assertTrue(mods.list().isEmpty())
        directory.resolve("Cache").createDirectories()
        directory.resolve("ignored.ZIP").writeBytes(zip("everest.yaml" to manifest))
        directory.resolve("favorites.txt").writeText("Folder")
        val dir = directory.resolve("Folder").createDirectories()
        dir.resolve("everest.yaml").writeText(manifest)
        dir.resolve("everest.yml").writeText("invalid")
        directory.resolve("Loose").createDirectories()
        directory.resolve("Assets.zip").writeBytes(zip("nested/everest.yaml" to manifest))
        val pack = """
            - Name: 'A: B'
              Version: 1.0.0-beta
              Dependencies:
                - Name: Everest
                  Version: 1.0
            - {Name: On, Version: 2.20}
        """.trimIndent()
        directory.resolve("Pack.zip").writeBytes(zip("everest.yml" to pack, "everest.yaml" to manifest))
        assertEquals(listOf(
            LocalMod("Assets.zip", true),
            LocalMod("Folder", true, listOf(ModModule("Test", "1.10"))),
            LocalMod("Loose", true),
            LocalMod("Pack.zip", true, listOf(
                ModModule("A: B", "1.0.0-beta", listOf(ModDependency("Everest", "1.0", status = DependencyStatus.BuiltIn))),
                ModModule("On", "2.20")
            ))
        ), mods.list())
    }

    @Test fun `dependencies use module identities and follow blacklist and removal`() {
        val consumer = """
            - Name: Main
              Dependencies:
                - {Name: EverestCore, Version: 1.5000.0}
                - Name: On # YAML 1.1 boolean-like name
                  Version: 1.10
              OptionalDependencies: [{Name: Extra, Version: '2.0'}]
            - Name: Secondary
              Dependencies: [{Name: Main}, {Name: Celeste}, {Name: API}]
        """.trimIndent()
        directory.resolve("Providers").createDirectories().resolve("everest.yml")
            .writeText("- {Name: On, Version: 1.11.0-beta}\n- {Name: Other, Version: 2.0}")
        mods.install("App.zip", zip("everest.yaml" to consumer).inputStream())
        fun app() = mods.list().single { it.id == "App.zip" }
        val result = app()
        assertEquals("Main, Secondary", result.name)
        assertEquals(listOf(
            ModDependency("EverestCore", "1.5000.0", status = DependencyStatus.BuiltIn),
            ModDependency("On", "1.10", status = DependencyStatus.Available),
            ModDependency("Extra", "2.0", optional = true)
        ), result.modules.first().dependencies)
        assertFalse(result.hasIssues)
        assertEquals(listOf(DependencyStatus.Available, DependencyStatus.BuiltIn, DependencyStatus.BuiltIn),
            result.modules.last().dependencies.map { it.status })
        mods.setEnabled("Providers", false)
        assertEquals(DependencyStatus.Disabled, app().modules.first().dependencies[1].status)
        assertTrue(app().hasIssues)
        mods.setEnabled("Providers", true)
        assertFalse(app().hasIssues)
        mods.remove("Providers")
        assertEquals(DependencyStatus.Missing, app().modules.first().dependencies[1].status)
        assertTrue(app().hasIssues)
    }

    @Test fun `version compatibility follows Everest major minor build and revision rules`() {
        val app = LocalMod("A", true, listOf(ModModule("A", null, listOf(ModDependency("B", "1.10.2.3")))))
        fun status(version: String): DependencyStatus {
            val provider = LocalMod("B.zip", true, listOf(ModModule("B", version)))
            return resolveEverestDependencies(listOf(app, provider)).first().modules.single().dependencies.single().status
        }
        for (version in listOf("1.10.2.3", "1.10.2.4-beta", "1.11", "0.0.1")) {
            assertEquals(version, DependencyStatus.Available, status(version))
        }
        for (version in listOf("2.0", "1.9.9", "1.10", "1.10.2", "1.10.2.2")) {
            assertEquals(version, DependencyStatus.Incompatible, status(version))
        }
    }

    @Test fun `blacklist matches trimmed exact filenames and only changes their active lines`() {
        directory.resolve("Bundle").createDirectories()
        directory.resolve("Bundle.zip").writeBytes(zip("everest.yaml" to manifest))
        val blacklist = directory.resolve("blacklist.txt")
        val keep = "\uFEFF# heading\r\n#Bundle.zip\r\nbundle.zip\r\n\r\nBundle"
        blacklist.writeText(keep + "\r\n Bundle.zip \r\nBundle.zip")
        assertTrue(mods.list().none { it.enabled })
        mods.setEnabled("Bundle.zip", true)
        assertEquals(keep + "\r\n", blacklist.readText())
        assertEquals(listOf("Bundle.zip"), mods.list().filter { it.enabled }.map { it.id })
        blacklist.writeText(keep)
        repeat(2) { mods.setEnabled("Bundle.zip", false) }
        assertEquals(keep + "\r\nBundle.zip\r\n", blacklist.readText())
        assertEquals(3, directory.listDirectoryEntries().size)
    }

    @Test fun `install creates store and preserves archive on collision`() {
        val original = zip("everest.yml" to manifest)
        mods.install("one.zip", original.inputStream())
        assertEquals(LocalMod("one.zip", true, listOf(ModModule("Test", "1.10"))), mods.list().single())
        assertThrows(FileAlreadyExistsException::class.java) {
            mods.install("one.zip", zip("everest.yaml" to "- Name: Another").inputStream())
        }
        assertArrayEquals(original, directory.listDirectoryEntries().single().readBytes())
        mods.remove("one.zip")
        assertTrue(directory.listDirectoryEntries().isEmpty())
    }

    @Test fun `invalid imports and interrupted copies never publish or leak partial files`() {
        val bad = listOf(
            byteArrayOf(1, 2), zip("nested/everest.yaml" to manifest),
            zip("everest.yaml" to manifest, "../outside" to ""),
            zip("everest.yaml" to "- Version: 1.2"), zip("everest.yaml" to "- Name: ["),
            zip("everest.yaml" to "!!java.lang.String [value]"),
            zip("everest.yaml" to "- Name: Test\n  Dependencies: invalid"),
            zip("everest.yaml" to "- Name: Test\n  OptionalDependencies: [{Version: 1.0}]"),
            zip("everest.yaml" to "- Name: Test\n  Other: " + "[".repeat(50) + "]".repeat(50)),
            zip("everest.yaml" to manifest + "\n#" + "a".repeat(300_000))
        )
        bad.forEach { bytes ->
            assertThrows(IllegalArgumentException::class.java) { mods.install("bad.zip", bytes.inputStream()) }
        }
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException()
            override fun close() = error("Caller owns stream")
        }
        assertThrows(IOException::class.java) { mods.install("bad.zip", broken) }
        assertTrue(directory.listDirectoryEntries().isEmpty())
    }

    @Test fun `corrupt local containers are listed and removable`() {
        directory.resolve("Valid").createDirectories()
        directory.resolve("Broken").createDirectories().resolve("everest.yml").writeText("not a list")
        directory.resolve("corrupt.zip").writeText("not a zip")
        assertEquals(setOf("Broken", "corrupt.zip"), mods.list().filter { it.invalid }.map { it.id }.toSet())
        mods.remove("corrupt.zip")
        mods.remove("Broken")
        assertEquals(LocalMod("Valid", true), mods.list().single())
    }

    @Test fun `mutations reject unrelated files paths and links without following nested links`() {
        directory.resolve("Cache").createDirectories()
        val outside = folder.newFolder("outside").toPath()
        val sentinel = outside.resolve("sentinel.zip").also { it.writeText("safe") }
        directory.resolve("settings.txt").writeText("keep")
        val dir = directory.resolve("Folder").createDirectories()
        Files.createSymbolicLink(directory.resolve("linked.zip"), sentinel)
        Files.createSymbolicLink(directory.resolve("linked"), outside)
        Files.createSymbolicLink(dir.resolve("nested"), outside)
        Files.createSymbolicLink(dir.resolve("everest.yaml"), sentinel)
        assertTrue(mods.list().single().invalid)
        for (id in listOf(".", "..", "Cache", "settings.txt", "linked.zip", "linked", "../outside/sentinel.zip", sentinel.toString())) {
            assertThrows(IllegalArgumentException::class.java) { mods.remove(id) }
            assertThrows(IllegalArgumentException::class.java) { mods.setEnabled(id, false) }
        }
        for (id in listOf("../new.zip", "sub/mod.zip", "sub\\mod.zip", "mod\nother.zip", "settings.txt")) {
            assertThrows(IllegalArgumentException::class.java) { mods.install(id, zip("everest.yml" to manifest).inputStream()) }
        }
        Files.createSymbolicLink(directory.resolve("blacklist.txt"), sentinel)
        assertThrows(IllegalArgumentException::class.java) { mods.setEnabled("Folder", false) }
        mods.remove("Folder")
        assertFalse(dir.exists())
        assertTrue(directory.resolve("Cache").exists())
        assertEquals("keep", directory.resolve("settings.txt").readText())
        assertEquals("safe", sentinel.readText())
    }

    private fun zip(vararg files: Pair<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for ((name, text) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }
}
