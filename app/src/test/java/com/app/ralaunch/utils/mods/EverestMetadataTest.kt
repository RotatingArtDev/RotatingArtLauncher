package com.app.ralaunch.utils.mods

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class EverestMetadataTest {
    @get:Rule val temp = TemporaryFolder()
    private val mod = RemoteMod("Example", "1.2", "https://celestemodupdater.0x0a.de/banana-mirror/42.zip", 100)
    private val listing = """{
        "Name":"Example & Co", "Author":"Rae", "Description":"Short", "Text":"<b>Snapshot</b>",
        "Downloads":51, "UpdatedDate":1700000000, "PageURL":"https://gamebanana.com/mods/123",
        "Screenshots":["https://images.gamebanana.com/img/ss/mods/abc.jpg", "file:///bad", "https://fake.example/b.jpg"],
        "Files":[{"MirrorName":"42","URL":"https://gamebanana.com/mmdl/42"}]
    }"""
    private val titles = """{" Example ":"Example & Co"}"""

    @Test fun `recent previews share an index and fetch full text only on demand`() {
        val requests = mutableListOf<String>()
        val metadata = EverestMetadata { url ->
            requests += url
            when {
                "mod_ids_to_names" in url -> titles
                "gamebanana-list" in url -> "[$listing]"
                "apiv11/Mod/123?" in url -> """{"_sText":"New text", "_nDownloadCount":65}"""
                else -> error(url)
            }
        }
        assertEquals("Example & Co", metadata.browse(temp.root, ModPage(1), false).single().info.title)
        val preview = requireNotNull(metadata.detailPreview(temp.root, mod))
        assertEquals("Rae", preview.author)
        assertEquals("Short", preview.summary)
        assertEquals(51L, preview.downloads)
        assertEquals(1700000000L, preview.updatedSeconds)
        assertEquals("https://images.gamebanana.com/img/ss/mods/abc.jpg", preview.screenshots.single())
        assertEquals("https://images.gamebanana.com/img/ss/mods/220-90_abc.jpg", preview.thumbnail)
        assertEquals(1, requests.size)
        val details = metadata.details(temp.root, preview)
        assertEquals(preview.copy(descriptionHtml = "New text", downloads = 65), details)
        assertEquals(2, requests.size)
        val offline = EverestMetadata { error("unexpected request $it") }
        offline.browse(temp.root, ModPage(1), false)
        assertEquals(details, offline.details(temp.root, requireNotNull(offline.detailPreview(temp.root, mod))))
    }

    @Test fun `fallback search matches archive identity not name and retains snapshot when GameBanana fails`() {
        val metadata = EverestMetadata { url ->
            when {
                "mod_ids_to_names" in url -> titles
                "gamebanana-list" in url -> "[]"
                "gamebanana-search?q=Example+%26+Co" in url -> "[${listing.replace("42", "44").replace("Rae", "Other")},$listing]"
                else -> throw IOException("offline")
            }
        }
        val details = metadata.details(temp.root, requireNotNull(metadata.detailPreview(temp.root, mod)))
        assertEquals("Rae", details.author)
        assertEquals("<b>Snapshot</b>", details.descriptionHtml)
        assertNull(metadata.detailPreview(temp.root, mod.copy(url = mod.url.replace("42", "43"))))
        temp.root.listFiles()!!.single().listFiles()!!.forEach { it.setLastModified(1000) }
        assertEquals(details, EverestMetadata { throw IOException() }.detailPreview(temp.root, mod))
    }

    @Test fun `unavailable or malformed presentation service yields no metadata`() {
        val metadata = EverestMetadata { "not JSON" }
        assertThrows(IOException::class.java) { metadata.browse(temp.root, ModPage(), false) }
        assertNull(metadata.detailPreview(temp.root, mod))
    }

    @Test fun `Olympus paging uses only feed requests and search never paginates`() {
        val requests = mutableListOf<String>()
        val metadata = EverestMetadata { url -> requests += url.substringAfterLast('/'); "[$listing]" }
        val featured = ModPage()
        assertFalse(featured.hasPrevious)
        assertTrue(featured.hasNext)
        val first = ModPage(1)
        assertTrue(first.hasPrevious)
        val sorted = ModPage(1, ModSort.Likes)
        assertFalse(sorted.hasPrevious)
        val filtered = first.copy(category = ModCategory("Maps", "Maps", "Campaign"))
        assertFalse(filtered.hasPrevious)
        assertTrue(filtered.copy(number = 2).hasPrevious)
        val search = filtered.copy(query = "A & B")
        assertFalse(search.hasPrevious)
        assertFalse(search.hasNext)
        for (page in listOf(featured, first, sorted, filtered, search, featured, search)) {
            assertEquals(listOf(42L), metadata.browse(temp.root, page, false).single().fileIds)
        }
        metadata.browse(temp.root, featured, true)
        assertEquals(listOf("gamebanana-featured", "gamebanana-list?page=1&sort=latest",
            "gamebanana-list?page=1&sort=likes", "gamebanana-list?page=1&sort=latest&category=Maps&subcategory=Campaign",
            "gamebanana-search?q=A+%26+B", "gamebanana-featured"), requests)
    }

    @Test fun `listing preserves submissions and ignores archived or mismatched files`() {
        val files = """{"MirrorName":"43","URL":"https://gamebanana.com/mmdl/43"},
            {"MirrorName":"44","URL":"https://gamebanana.com/mmdl/44","IsLatestVersion":false},
            {"MirrorName":"45","URL":"https://gamebanana.com/mmdl/46"},"""
        val metadata = EverestMetadata { "[${listing.replace("[{", "[$files{")},{\"Name\":\"Other\"}]" }
        val rows = metadata.browse(temp.root, ModPage(), false)
        assertEquals(listOf(43L, 42L), rows.first().fileIds)
        assertEquals("Other", rows.last().info.title)
        assertTrue(rows.last().fileIds.isEmpty())
    }

    @Test fun `category and subcategory retain upstream IDs`() {
        val metadata = EverestMetadata { url ->
            if (url.endsWith("-categories")) "- {formatted: All}\n- {formatted: Maps, itemtype: Mod, categoryid: M, count: 4}"
            else "Mod: {M: [{name: All}, {name: Campaign, id: C, count: 3}]}"
        }
        assertEquals(listOf(ModCategory("Maps (4)", "M"), ModCategory("Maps / Campaign (3)", "M", "C")),
            metadata.categories(temp.root))
    }
}
