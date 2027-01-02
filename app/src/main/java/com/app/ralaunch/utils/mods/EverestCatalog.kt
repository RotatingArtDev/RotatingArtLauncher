package com.app.ralaunch.utils.mods

import org.apache.commons.io.input.BoundedInputStream
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.events.Event.ID
import org.yaml.snakeyaml.events.ScalarEvent
import org.yaml.snakeyaml.parser.Parser
import org.yaml.snakeyaml.parser.ParserImpl
import org.yaml.snakeyaml.reader.StreamReader
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.Reader
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.net.ssl.HttpsURLConnection

internal object EverestCatalog : RemoteCatalog {
    private const val MAX_AGE = 6 * 60 * 60 * 1000L
    private val gameBanana = Regex("https://gamebanana\\.com/mmdl/([0-9]+)")
    private val digest = Regex("[0-9a-f]{16}")

    override fun load(cacheDir: File, refresh: Boolean) = load(cacheDir, refresh, ::openDatabase)

    private data class Snapshot(val file: File, val modified: Long, val mods: List<RemoteMod>)
    private var memory: Snapshot? = null

    @Synchronized
    internal fun load(cacheDir: File, refresh: Boolean, open: (String) -> Reader): List<RemoteMod> {
        val cache = cacheDir.resolve("everest-catalog-v1.gz")
        val modified = cache.lastModified()
        val cached = if (refresh || modified == 0L) null else try {
            memory?.takeIf { it.file == cache && it.modified == modified }
                ?: Snapshot(cache, modified, readCache(cache)).also { memory = it }
        } catch (_: IOException) {
            null
        }
        if (cached != null && System.currentTimeMillis() - modified in 0..MAX_AGE) return cached.mods

        val mods = try {
            val updates = open("modupdater").use { reader -> entries(reader) { update(it) } }
            val graph = open("modgraph").use { reader -> entries(reader) { graph(updates[it]?.mod) } }
            require(graph.isNotEmpty()) { "Empty Everest catalog" }
            graph.values.sortedByDescending { updates.getValue(it.id).timestamp }
        } catch (e: Exception) {
            return cached?.mods ?: throw e
        }
        try {
            writeCache(cache, mods)
            memory = Snapshot(cache, cache.lastModified(), mods)
        } catch (_: IOException) {
            // The cache is expendable, including when Android reclaims it while we're writing.
        }
        return mods
    }

    // Everest's ModUpdaterHelper publishes the current database locations through these pointers.
    private fun openDatabase(name: String): Reader {
        val url = https("https://everestapi.github.io/$name.txt").use { input ->
            val bytes = BoundedInputStream.builder().setInputStream(input).setMaxCount(2048).get().readBytes()
            require(bytes.size < 2048)
            bytes.decodeToString().trim()
        }
        return https(url).bufferedReader()
    }

    private fun https(url: String) = (URL(url).openConnection() as? HttpsURLConnection
        ?: throw IOException("Expected an HTTPS catalog URL")).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = false
        useCaches = false
        if (responseCode != 200) {
            val code = responseCode
            disconnect()
            throw IOException("Everest catalog HTTP $code")
        }
    }.inputStream

    // Consume events rather than composing the entire graph (tens of thousands of dependency
    // mappings). Raw scalar text also keeps names like On and versions like 1.10 intact.
    private fun <T : Any> entries(reader: Reader, parse: Parser.(String) -> T?): Map<String, T> {
        val options = LoaderOptions().apply { codePointLimit = 12 * 1024 * 1024 }
        val parser = ParserImpl(StreamReader(reader), options)
        val result = linkedMapOf<String, T>()
        parser.expect(ID.StreamStart)
        parser.expect(ID.DocumentStart)
        parser.mapping { name ->
            val id = name.trim()
            val mod = parser.parse(id)
            if (id.isNotEmpty() && mod != null) result[id] = mod
        }
        parser.expect(ID.DocumentEnd)
        parser.expect(ID.StreamEnd)
        return result
    }

    private data class Release(val mod: RemoteMod, val timestamp: Long)

    private fun Parser.update(id: String): Release? {
        var timestamp = 0L
        var version = ""
        var url = ""
        var size = 0L
        var hash: String? = null
        mapping { key ->
            when (key) {
                "Version" -> version = scalar().trim()
                "URL" -> url = scalar()
                "LastUpdate" -> timestamp = scalar().toLongOrNull() ?: 0L
                "Size" -> size = scalar().toLongOrNull()?.coerceAtLeast(0) ?: 0
                "xxHash" -> sequence {
                    // Only the first digest refers to the current download, not previous builds.
                    val value = scalar()
                    if (hash == null) hash = value.lowercase()
                }
                else -> scalar()
            }
        }
        if (version.isEmpty() || !digest.matches(hash.orEmpty())) return null
        val file = gameBanana.matchEntire(url)?.groupValues?.get(1) ?: return null
        // Everest's Jade mirror serves the same archives and supports HTTP range requests.
        return Release(RemoteMod(id, version, mirror(file), size, hash = hash), timestamp)
    }

    private const val MIRROR = "https://celestemodupdater.0x0a.de/banana-mirror/"
    private fun mirror(file: String) = "$MIRROR$file.zip"

    fun fileId(mod: RemoteMod): Long? = mod.url.removePrefix(MIRROR).removeSuffix(".zip").toLongOrNull()

    private fun Parser.graph(mod: RemoteMod?): RemoteMod? {
        val dependencies = mutableListOf<ModDependency>()
        var url: String? = null
        var hasRequired = false
        mapping { key ->
            when (key) {
                "URL" -> url = gameBanana.matchEntire(scalar())?.groupValues?.get(1)?.let(::mirror)
                "Dependencies", "OptionalDependencies" -> {
                    val optional = key == "OptionalDependencies"
                    if (!optional) hasRequired = true
                    sequence {
                        var name = ""
                        var version: String? = null
                        mapping { field ->
                            when (field) {
                                "Name" -> name = scalar().trim()
                                "Version" -> version = scalar().trim().takeUnless { it.isEmpty() || it == "NoVersion" }
                                else -> scalar()
                            }
                        }
                        require(name.isNotEmpty())
                        // As in ModUpdaterHelper, ignore malformed versions. NoVersion is the
                        // graph's sentinel for a missing requirement (Everest defaults to 1.0).
                        if (everestVersion(version) != null) {
                            dependencies.add(ModDependency(name, version, optional))
                        }
                    }
                }
                else -> scalar()
            }
        }
        // The two feeds may be published seconds apart. Never install with a stale/missing graph.
        if (!hasRequired || mod == null || mod.url != url) return null
        return mod.copy(dependencies = dependencies)
    }

    private fun Parser.scalar() = (event as ScalarEvent).value
    private fun Parser.expect(id: ID) = require(event.eventId == id)

    private inline fun Parser.mapping(field: (String) -> Unit) {
        expect(ID.MappingStart)
        while (!checkEvent(ID.MappingEnd)) field(scalar())
        expect(ID.MappingEnd)
    }

    private inline fun Parser.sequence(item: () -> Unit) {
        expect(ID.SequenceStart)
        while (!checkEvent(ID.SequenceEnd)) item()
        expect(ID.SequenceEnd)
    }

    // Cache only the joined fields. A single atomic rename publishes both feeds together.
    private fun writeCache(cache: File, mods: List<RemoteMod>) {
        cache.parentFile?.mkdirs()
        val temp = File.createTempFile("everest-", ".tmp", cache.parentFile)
        try {
            DataOutputStream(GZIPOutputStream(temp.outputStream()).buffered()).use { out ->
                out.writeInt(mods.size)
                for (mod in mods) {
                    out.writeUTF(mod.id)
                    out.writeUTF(mod.version)
                    out.writeUTF(mod.url)
                    out.writeLong(mod.size)
                    out.writeUTF(requireNotNull(mod.hash))
                    out.writeInt(mod.dependencies.size)
                    for (dep in mod.dependencies) {
                        out.writeUTF(dep.name)
                        out.writeUTF(dep.version.orEmpty())
                        out.writeBoolean(dep.optional)
                    }
                }
            }
            Files.move(temp.toPath(), cache.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    private fun readCache(cache: File): List<RemoteMod> = cache.inputStream().use { input ->
        DataInputStream(GZIPInputStream(input).buffered()).use { data ->
            val count = data.readInt()
            if (count !in 1..100_000) throw IOException("Invalid catalog count")
            val mods = List(count) {
                val id = data.readUTF()
                val version = data.readUTF()
                val url = data.readUTF()
                val size = data.readLong()
                val hash = data.readUTF()
                val n = data.readInt()
                if (n !in 0..100_000) throw IOException("Invalid dependency count")
                val deps = List(n) {
                    ModDependency(data.readUTF(), data.readUTF().ifEmpty { null }, data.readBoolean())
                }
                RemoteMod(id, version, url, size, deps, hash = hash)
            }
            if (data.read() != -1) throw IOException("Trailing catalog data") // also verify gzip CRC
            mods
        }
    }
}
