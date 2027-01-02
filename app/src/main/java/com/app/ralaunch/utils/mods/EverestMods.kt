package com.app.ralaunch.utils.mods

import org.apache.commons.compress.archivers.zip.ZipFile
import org.apache.commons.io.input.BoundedInputStream
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.composer.Composer
import org.yaml.snakeyaml.nodes.MappingNode
import org.yaml.snakeyaml.nodes.ScalarNode
import org.yaml.snakeyaml.nodes.SequenceNode
import org.yaml.snakeyaml.nodes.Tag
import org.yaml.snakeyaml.parser.ParserImpl
import org.yaml.snakeyaml.reader.StreamReader
import org.yaml.snakeyaml.resolver.Resolver
import java.io.InputStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.zip.CRC32
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.inputStream
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.outputStream
import kotlin.io.path.readText
import kotlin.io.path.writeText

internal class EverestMods(private val directory: Path) : LocalMods {
    private val blacklist = directory.resolve("blacklist.txt")

    override fun list(): List<LocalMod> {
        if (!directory.exists(NOFOLLOW_LINKS)) return emptyList()
        require(directory.isDirectory(NOFOLLOW_LINKS))
        val disabled = readBlacklist().removePrefix("\uFEFF").lineSequence().mapNotNull(::entry).toSet()
        val mods = directory.listDirectoryEntries().filter { it.isMod() }.sortedBy { it.name }.map { path ->
            val id = path.name
            val enabled = id !in disabled
            try {
                val modules = if (path.isDirectory(NOFOLLOW_LINKS)) directoryModules(path) else zipModules(path)
                LocalMod(id, enabled, modules.orEmpty())
            } catch (_: Exception) {
                LocalMod(id, enabled, invalid = true)
            }
        }
        return resolveEverestDependencies(mods)
    }

    private fun Path.isMod() = name != "Cache" && (isDirectory(NOFOLLOW_LINKS) ||
        (name.endsWith(".zip") && isRegularFile(NOFOLLOW_LINKS)))

    // 按实际目录项精确匹配，在大小写不敏感的存储上也不能通过 cache 删除 Cache。
    private fun installed(id: String): Path {
        require(directory.isDirectory(NOFOLLOW_LINKS))
        return requireNotNull(directory.listDirectoryEntries().firstOrNull { it.name == id && it.isMod() })
    }

    override fun setEnabled(id: String, enabled: Boolean) {
        installed(id)
        require(id == id.trim() && '\r' !in id && '\n' !in id)
        val original = readBlacklist()
        val text = original.removePrefix("\uFEFF")
        val currentlyEnabled = text.lineSequence().none { entry(it) == id }
        if (enabled == currentlyEnabled) return
        val updated = if (enabled) {
            // 保留其他条目的空白、注释、换行符及 UTF-8 BOM。
            val bom = if (original.startsWith('\uFEFF')) "\uFEFF" else ""
            bom + lines.replace(text) {
                if (entry(it.value) == id) "" else it.value
            }
        } else {
            val newline = if ("\r\n" in text) "\r\n" else "\n"
            buildString {
                append(original)
                if (text.isNotEmpty() && text.last() !in "\r\n") append(newline)
                if (id.startsWith('#')) append(' ')
                append(id).append(newline)
            }
        }
        withTempFile { temp ->
            temp.writeText(updated)
            Files.move(temp, blacklist, ATOMIC_MOVE, REPLACE_EXISTING)
        }
    }

    private fun readBlacklist(): String {
        if (!blacklist.exists(NOFOLLOW_LINKS)) return ""
        require(blacklist.isRegularFile(NOFOLLOW_LINKS))
        return blacklist.readText()
    }

    // Everest 只忽略首字符为 # 的行，之后才去掉两端空白。
    private fun entry(line: String) = line.takeUnless { it.startsWith('#') }?.trim()

    override fun install(fileName: String, source: InputStream) {
        require(fileName.endsWith(".zip") && fileName == fileName.trim())
        require(fileName.none { it in "/\\\r\n\u0000" })
        directory.createDirectories()
        require(directory.isDirectory(NOFOLLOW_LINKS))
        val target = directory.resolve(fileName)
        if (target.exists(NOFOLLOW_LINKS)) throw FileAlreadyExistsException(target.toString())
        withTempFile { temp ->
            temp.outputStream().use { source.copyTo(it) }
            try {
                validateImport(temp)
            } catch (e: Exception) {
                throw IllegalArgumentException(fileName, e)
            }
            Files.move(temp, target)
        }
    }

    /** Preserve the existing archive name (and hence blacklist state). Never replace a loose folder. */
    fun installRemote(mod: RemoteMod, source: Path) {
        directory.createDirectories()
        require(directory.isDirectory(NOFOLLOW_LINKS))
        withTempFile { temp ->
            Files.copy(source, temp, REPLACE_EXISTING)
            val modules = validateImport(temp)
            val module = modules.single { it.name == mod.id }
            require((module.version ?: "1.0").substringBefore('-') == mod.version.substringBefore('-'))
            val names = modules.map { it.name }.toSet()
            val matches = list().filter { local -> local.modules.any { it.name in names } }
            if (matches.isEmpty()) {
                val name = mod.id.replace(Regex("""[\p{Cntrl}/\\:*?"<>|]"""), "_").take(60)
                require(name.isNotBlank())
                Files.move(temp, directory.resolve("$name.zip"))
            } else {
                val local = matches.single()
                val current = local.modules.single { it.name == mod.id }
                if (!EverestSource.newer(mod.version, current.version)) return
                val target = installed(local.id)
                require(target.isRegularFile(NOFOLLOW_LINKS))
                Files.move(temp, target, ATOMIC_MOVE, REPLACE_EXISTING)
            }
        }
    }

    private inline fun withTempFile(action: (Path) -> Unit) {
        val temp = Files.createTempFile(directory, ".everest-", ".tmp")
        try {
            action(temp)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    @OptIn(ExperimentalPathApi::class)
    override fun remove(id: String) {
        installed(id).deleteRecursively()
    }

    private fun directoryModules(path: Path): List<ModModule>? {
        val manifest = manifests.map(path::resolve).firstOrNull { it.exists(NOFOLLOW_LINKS) } ?: return null
        require(manifest.isRegularFile(NOFOLLOW_LINKS))
        return manifest.inputStream().use { parse(it) }
    }

    // 列表只按名称查中央目录，避免逐项读取大型资源包的本地文件头。
    private fun zipModules(path: Path): List<ModModule>? = java.util.zip.ZipFile(path.toFile()).use { zip ->
        val matches = manifests.mapNotNull(zip::getEntry)
        val file = when (matches.size) {
            0 -> return null
            1 -> matches.single()
            // Loader.LoadZip 使用归档中遇到的第一个清单。
            else -> zip.entries().asSequence().first { it.name in manifests }
        }
        require(file.size in 1..MAX_MANIFEST)
        zip.getInputStream(file).use { parse(it, file.crc) }
    }

    private fun validateImport(path: Path): List<ModModule> {
        ZipFile.builder().setPath(path).setIgnoreLocalFileHeader(true).get().use { zip ->
            for (file in zip.entries.asSequence()) {
                val key = file.name.replace('\\', '/')
                require(!file.isUnixSymlink && !key.startsWith('/') && ".." !in key.split('/') && ':' !in key)
            }
        }
        return requireNotNull(zipModules(path))
    }

    private fun parse(input: InputStream, crc: Long? = null): List<ModModule> {
        val bytes = BoundedInputStream.builder().setInputStream(input).setMaxCount(MAX_MANIFEST + 1).get().readBytes()
        require(bytes.size <= MAX_MANIFEST && (crc == null || CRC32().apply { update(bytes) }.value == crc))
        // 只读 YAML 节点，不实例化对象，也不把 1.10、On 等标量转换成数值或布尔值。
        val options = LoaderOptions().apply {
            maxAliasesForCollections = 0
            nestingDepthLimit = 32
        }
        val parser = ParserImpl(StreamReader(bytes.decodeToString(throwOnInvalidSequence = true)), options)
        val root = Composer(parser, Resolver(), options).singleNode
        require(root is SequenceNode && root.value.isNotEmpty())
        // 标量别名不计入 maxAliasesForCollections，单独限制展开后的总量。
        var remaining = MAX_MANIFEST
        fun MappingNode.field(key: String) = value.firstOrNull { (it.keyNode as? ScalarNode)?.value == key }?.valueNode

        fun MappingNode.scalar(key: String): String? {
            val node = field(key) ?: return null
            require(node is ScalarNode)
            remaining -= node.value.length
            require(remaining >= 0)
            return node.value.trim().ifEmpty { null }
        }

        fun MappingNode.dependencies(key: String, optional: Boolean): List<ModDependency> {
            val entries = field(key) ?: return emptyList()
            if (entries.tag == Tag.NULL) return emptyList()
            require(entries is SequenceNode)
            return entries.value.map { dep ->
                require(dep is MappingNode)
                ModDependency(requireNotNull(dep.scalar("Name")), dep.scalar("Version"), optional)
            }
        }

        return root.value.map { module ->
            require(module is MappingNode)
            ModModule(
                name = requireNotNull(module.scalar("Name")),
                version = module.scalar("Version"),
                dependencies = module.dependencies("Dependencies", optional = false) +
                    module.dependencies("OptionalDependencies", optional = true)
            )
        }
    }

    private companion object {
        const val MAX_MANIFEST = 256 * 1024L
        val manifests = listOf("everest.yaml", "everest.yml")
        val lines = Regex("[^\r\n]+(?:\r\n?|\n)?")
    }
}
