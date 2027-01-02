package com.app.ralaunch.utils.mods

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class EverestCatalogTest {
    @get:Rule val folder = TemporaryFolder()

    private val updates = """
        '   AF2024':
          Version: 0.1.0
          LastUpdate: 1712873770
          MirrorName: '1173648'
          URL: https://gamebanana.com/mmdl/1173648
          xxHash:
          - 1e49d36930301f44
          Size: 13856
        On:
          Version: 1.10
          URL: https://gamebanana.com/mmdl/123
          LastUpdate: 1712873771
          xxHash: [2AC98BC7482F8A50, 0000000000000000]
    """.trimIndent()
    private val graph = """
        AF2024:
          URL: https://gamebanana.com/mmdl/1173648
          MirrorName: '1173648'
          Dependencies:
          - Name: EverestCore
            Version: 1.4703.0
          OptionalDependencies: []
        On:
          URL: https://gamebanana.com/mmdl/123
          Dependencies:
          - Name: ' AF2024 '
            Version: 0.1.0
          OptionalDependencies:
          - Version: 1.10
            Name: Off
          - Name: Helper
            Version: NoVersion
          - Name: Invalid
            Version: Version Number
    """.trimIndent()

    private fun load(refresh: Boolean = false, updater: String = updates, dependencies: String = graph) =
        EverestCatalog.load(folder.root, refresh) { name ->
            when (name) {
                "modupdater" -> updater.reader()
                "modgraph" -> dependencies.reader()
                else -> error(name)
            }
        }

    @Test fun `joins exact names, keeps raw scalars and required and optional edges, newest first`() {
        val mods = load()
        assertEquals(listOf("On", "AF2024"), mods.map { it.id })
        assertEquals("1.10", mods.first().version)
        assertEquals(0L, mods.first().size)
        assertEquals("2ac98bc7482f8a50", mods.first().hash)
        assertEquals(listOf(
            ModDependency("AF2024", "0.1.0"),
            ModDependency("Off", "1.10", optional = true),
            ModDependency("Helper", null, optional = true)
        ), mods.first().dependencies)
        assertEquals(RemoteMod(
            "AF2024", "0.1.0", "https://celestemodupdater.0x0a.de/banana-mirror/1173648.zip",
            13856, listOf(ModDependency("EverestCore", "1.4703.0")), hash = "1e49d36930301f44"
        ), mods.last())
    }

    @Test fun `omits untrusted downloads and never uses a graph for another archive`() {
        val invalid = listOf(
            updates.replace("https://gamebanana.com/mmdl/123", "http://gamebanana.com/mmdl/123"),
            updates.replace("2AC98BC7482F8A50", "bad-digest"),
            updates.replace("mmdl/123", "mmdl/124")
        )
        for (source in invalid) assertEquals("AF2024", load(true, source).single().id)
        assertEquals("AF2024", load(true, dependencies = graph.substringBefore("On:")).single().id)
    }

    @Test fun `refresh replaces both caches and failed refresh preserves last complete pair`() {
        val mods = load()
        assertSame(mods, EverestCatalog.load(folder.root, false) { error("unexpected network") })
        val refreshed = load(true, updates.replace("1.10", "1.20"))
        assertEquals("1.20", refreshed.first().version)
        assertThrows(IllegalArgumentException::class.java) { load(true, dependencies = "{}") }
        assertSame(refreshed, EverestCatalog.load(folder.root, false) { error("unexpected network") })

        val cache = folder.root.listFiles()!!.single()
        cache.setLastModified(1_000_000L)
        var requests = 0
        val stale = EverestCatalog.load(folder.root, false) {
            requests++
            throw IOException("offline")
        }
        assertEquals(1, requests)
        assertEquals(refreshed, stale)
        cache.writeText("corrupt")
        assertEquals(mods, load())
    }
}
