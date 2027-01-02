package com.app.ralaunch.utils.mods

import kotlinx.serialization.json.*
import org.apache.commons.io.input.BoundedInputStream
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import java.io.File
import java.io.IOException
import java.net.URL
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import javax.net.ssl.HttpsURLConnection

private const val INDEX = "https://maddie480.ovh/celeste"
private const val MAX_AGE = 6 * 60 * 60 * 1000L
private val modPage = Regex("https://gamebanana\\.com/mods/([0-9]+)")
private val submission = Regex("https://gamebanana\\.com/(mods|tools|wips)/[0-9]+")
private val image = Regex("https://images\\.gamebanana\\.com/img/ss/[a-z]+/[A-Za-z0-9_.-]+")

/** Everest's GameBanana search index bridges module names and submission IDs. A title is
 * only a search hint: always verify the archive ID before attaching a result to a module. */
internal class EverestMetadata(private val fetch: (String) -> String = ::getJson) : ModMetadata {
    private val previews = LinkedHashMap<Long, ModInfo>()
    // Keep user queries in memory only, unlike the public numbered feeds.
    private val searches = LinkedHashMap<String, List<ModListing>>()

    override fun fileId(mod: RemoteMod) = EverestCatalog.fileId(mod)

    override fun categories(cacheDir: File): List<ModCategory> = cached(cacheDir, "categories") {
        val yaml = Yaml(SafeConstructor(LoaderOptions()))
        val categories = yaml.load<List<Map<String, Any>>>(fetch("$INDEX/gamebanana-categories"))
        val groups = try {
            yaml.load<Map<String, Map<String, List<Map<String, Any>>>>>(fetch("$INDEX/gamebanana-subcategories"))
        } catch (_: IOException) { emptyMap() }
        buildList {
            for (row in categories) {
                val id = row["categoryid"] as? String ?: continue
                val label = row["formatted"] as? String ?: continue
                add(ModCategory("$label (${row["count"]})", id))
                for (child in groups[row["itemtype"]]?.get(id).orEmpty()) {
                    val subId = child["id"] as? String ?: continue
                    add(ModCategory("$label / ${child["name"]} (${child["count"]})", id, subId))
                }
            }
        }
    }.orEmpty()

    override fun browse(cacheDir: File, page: ModPage, refresh: Boolean): List<ModListing> {
        val rows = when {
            page.query.isNotEmpty() -> {
                val cached = if (refresh) null else synchronized(searches) { searches[page.query] }
                cached ?: search(page.query).also { result ->
                    synchronized(searches) {
                        searches[page.query] = result
                        if (searches.size > 4) searches.remove(searches.keys.first())
                    }
                }
            }
            page.number == 0 -> cached(cacheDir, "featured", refresh) { listings("gamebanana-featured") }
            else -> {
                val path = buildString {
                    append("gamebanana-list?page=${page.number}&sort=${page.sort.name.lowercase()}")
                    page.category?.let { append("&category=${encode(it.id)}") }
                    page.category?.subId?.let { append("&subcategory=${encode(it)}") }
                }
                cached(cacheDir, path, refresh) { listings(path) }
            }
        } ?: throw IOException("Cannot load mod page")
        synchronized(previews) {
            for (row in rows) for (id in row.fileIds) previews[id] = row.info
            while (previews.size > 256) previews.remove(previews.keys.first())
        }
        return rows
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
    private fun search(query: String) = listings("gamebanana-search?q=${encode(query)}")

    override fun detailPreview(cacheDir: File, mod: RemoteMod): ModInfo? {
        val file = EverestCatalog.fileId(mod) ?: return null
        synchronized(previews) { previews[file]?.let { return it } }
        return cached(cacheDir, "file-$file") {
            val names = cached(cacheDir, "titles") {
                Json.parseToJsonElement(fetch("$INDEX/mod_ids_to_names.json")).jsonObject.entries
                    .associate { it.key.trim() to it.value.jsonPrimitive.content }
            }
            search(names?.get(mod.id) ?: mod.id).firstOrNull { file in it.fileIds }?.info
        }
    }

    override fun details(cacheDir: File, preview: ModInfo): ModInfo {
        val id = modPage.matchEntire(preview.pageUrl.orEmpty())?.groupValues?.get(1) ?: return preview
        // The index also carries a snapshot of the text, usable if GameBanana is down.
        val data = cached(cacheDir, "details-$id") {
            val fields = "_sText,_nDownloadCount,_tsDateUpdated"
            val response = fetch("https://gamebanana.com/apiv11/Mod/$id?_csvProperties=$fields")
            Json.parseToJsonElement(response).jsonObject.takeIf { "_sText" in it }
        } ?: return preview
        return preview.copy(
            descriptionHtml = data.text("_sText").ifBlank { preview.descriptionHtml },
            downloads = data.number("_nDownloadCount") ?: preview.downloads,
            updatedSeconds = data.number("_tsDateUpdated") ?: preview.updatedSeconds
        )
    }

    private fun listings(path: String): List<ModListing> = buildList {
        for (element in Json.parseToJsonElement(fetch("$INDEX/$path")).jsonArray) {
            val row = element as? JsonObject ?: continue
            val pictures = (row["Screenshots"] as? JsonArray).orEmpty().mapNotNull {
                (it as? JsonPrimitive)?.contentOrNull?.takeIf(image::matches)
            }.distinct()
            val cover = pictures.firstOrNull()
            val info = ModInfo(
                title = row.text("Name"), author = row.text("Author"), summary = row.text("Description"),
                downloads = row.number("Downloads"), updatedSeconds = row.number("UpdatedDate"),
                screenshots = pictures,
                thumbnail = cover?.let { it.substringBeforeLast('/') + "/220-90_" + it.substringAfterLast('/') },
                pageUrl = row.text("PageURL").takeIf(submission::matches), descriptionHtml = row.text("Text")
            )
            val files = mutableListOf<Long>()
            for (entry in (row["Files"] as? JsonArray).orEmpty()) {
                val archive = entry as? JsonObject ?: continue
                if (archive.text("IsLatestVersion") == "false") continue
                val id = archive.number("MirrorName") ?: continue
                if (archive.text("URL") == "https://gamebanana.com/mmdl/$id") files.add(id)
            }
            add(ModListing(info, files))
        }
    }

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
    private fun JsonObject.number(key: String) = text(key).toLongOrNull()

    private inline fun <reified T : Any> cached(root: File, key: String, refresh: Boolean = false, load: () -> T?): T? {
        val dir = root.resolve("everest-metadata")
        val file = dir.resolve("$key.json")
        val previous = if (file.isFile) runCatching { Json.decodeFromString<T>(file.readText()) }.getOrNull() else null
        if (!refresh && previous != null && System.currentTimeMillis() - file.lastModified() in 0..MAX_AGE) return previous
        val value = try { load() } catch (_: IOException) { null } catch (_: IllegalArgumentException) { null }
            ?: return previous
        try {
            dir.mkdirs()
            val temp = File.createTempFile("info-", ".tmp", dir)
            try {
                temp.writeText(Json.encodeToString(value))
                Files.move(temp.toPath(), file.toPath(), ATOMIC_MOVE)
            } finally {
                temp.delete()
            }
        } catch (_: IOException) {
            // A full or evicted cache must not prevent displaying the result.
        }
        return value
    }
}

private fun getJson(url: String): String {
    val connection = URL(url).openConnection() as HttpsURLConnection
    try {
        connection.connectTimeout = 5_000
        connection.readTimeout = 8_000
        connection.instanceFollowRedirects = false
        if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
        return connection.inputStream.use {
            BoundedInputStream.builder().setInputStream(it).setMaxCount(4L * 1024 * 1024).get()
                .bufferedReader().readText()
        }
    } finally {
        connection.disconnect()
    }
}
