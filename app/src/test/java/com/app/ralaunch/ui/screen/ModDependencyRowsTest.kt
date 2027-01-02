package com.app.ralaunch.ui.screen

import com.app.ralaunch.utils.mods.*
import org.junit.Assert.*
import org.junit.Test

class ModDependencyRowsTest {
    private fun mod(name: String, vararg deps: ModDependency) =
        RemoteMod(name, "1.2", "https://example.com/$name", 100, deps.toList())

    @Test fun `one row per dependency including indirect downloads but not the root`() {
        val root = mod("Root", ModDependency("A", "1.0"), ModDependency("Everest", null), ModDependency("Extra", null, optional = true))
        val a = mod("A", ModDependency("B", "1.0"))
        val b = mod("B")
        val local = listOf(LocalMod("a.zip", true, listOf(ModModule("A", "1.1"))))
        val plan = EverestSource.plan(root, listOf(root, a, b).associateBy { it.id }, local)
        val rows = EverestSource.dependencyRows(root, plan, local)
        assertEquals(listOf("B", "A", "Everest", "Extra"), rows.map { it.dependency.name })
        assertEquals(listOf(b, a), rows.mapNotNull { it.download })
        assertEquals(DependencyStatus.Available, rows[1].dependency.status)
        assertEquals(DependencyStatus.BuiltIn, rows[2].dependency.status)
        assertTrue(rows[3].dependency.optional)
    }

    @Test fun `blocked plan does not advertise downloads and no game still shows declarations`() {
        val root = mod("Root", ModDependency("A", null))
        val a = mod("A", ModDependency("Missing", null))
        val plan = EverestSource.plan(root, listOf(root, a).associateBy { it.id }, emptyList())
        val rows = EverestSource.dependencyRows(root, plan, emptyList())
        assertEquals(listOf("A", "Missing"), rows.map { it.dependency.name })
        assertTrue(rows.none { it.download != null })
        assertEquals("A", EverestSource.dependencyRows(root, null, null).single().dependency.name)
    }
}
