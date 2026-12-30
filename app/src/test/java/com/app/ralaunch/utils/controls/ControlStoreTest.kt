package com.app.ralaunch.utils.controls

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.nio.file.Paths
import kotlin.io.path.inputStream
import kotlin.io.path.readText

class ControlStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private val pack = StorePack(
        "pack-1", "Layout", "Author", "1.0.0", "", "Celeste", listOf("Keyboard"), 3,
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", false
    )

    @Test fun `reject unsafe ids and ambiguous indexes`() {
        assertThrows(IllegalArgumentException::class.java) { pack.copy(id = "../other") }
        assertThrows(IllegalArgumentException::class.java) { StoreIndex(2, listOf(pack, pack)) }
        assertThrows(IllegalArgumentException::class.java) { StoreIndex(1, listOf(pack)) }
        assertThrows(IllegalArgumentException::class.java) { pack.copy(gameId = " ") }
        assertTrue(pack.matches("celeste"))
        assertTrue(pack.matches("AUTH"))
    }

    @Test fun `require exact size and digest`() {
        fun verify(text: String) = runBlocking {
            val output = ByteArrayOutputStream()
            pack.copyVerified(text.byteInputStream(), output)
            output.toString()
        }
        assertEquals("abc", verify("abc"))
        for (bad in listOf("ab", "abcd", "xyz")) {
            assertThrows(IllegalStateException::class.java) { verify(bad) }
        }
    }

    @Test fun `install published packs with launcher parser`() = runBlocking {
        val checkout = System.getenv("RAL_CONTROL_PACKS")
        assumeNotNull(checkout)
        val root = Paths.get(checkout)
        val index = Json.decodeFromString<StoreIndex>(root.resolve("repository.json").readText())
        assertTrue(index.packs.isNotEmpty())
        ControlPackManager.initialize(temp.newFolder().toPath())
        for (entry in index.packs) {
            val zip = root.resolve("packs/${entry.id}.zip")
            zip.inputStream().use { entry.copyVerified(it, java.io.OutputStream.nullOutputStream()) }
            val info = ControlPackManager.install(zip, entry.id, false).getOrThrow()
            assertEquals(entry.version, info.version)
            assertEquals(entry.gameId, info.gameId)
            assertTrue(entry.id, ControlPackManager.layout(entry.id)!!.controls.isNotEmpty())
        }
    }
}
