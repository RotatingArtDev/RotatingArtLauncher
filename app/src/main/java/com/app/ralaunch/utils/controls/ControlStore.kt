package com.app.ralaunch.utils.controls

import com.app.ralaunch.models.ControlPackInfo
import com.app.ralaunch.utils.JsonHttpRepositoryClient
import com.app.ralaunch.utils.runtime.compareVersions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.io.path.createTempFile
import kotlin.io.path.deleteIfExists
import kotlin.io.path.outputStream

private const val STORE = "https://raw.githubusercontent.com/RotatingArtDev/RAL-ControlPacks/main"
private val checksum = Regex("[0-9a-f]{64}")

@Serializable
internal data class StorePack(
    val id: String,
    val name: String,
    val author: String,
    val version: String,
    val description: String,
    val gameId: String,
    val tags: List<String>,
    val fileSize: Long,
    val sha256: String,
    val hasPreview: Boolean
) {
    init {
        require(ControlPackInfo.isValidId(id) && name.isNotBlank() && gameId.isNotBlank())
        require(fileSize in 1..64L * 1024 * 1024 && checksum.matches(sha256))
    }

    val previewUrl get() = if (hasPreview) "$STORE/previews/$id.png" else null

    fun isUpdateFor(installedVersion: String): Boolean =
        ControlPackInfo.isValidVersion(version) && compareVersions(version, installedVersion) > 0

    fun matches(term: String): Boolean =
        listOf(name, author, gameId, description).any { it.contains(term, ignoreCase = true) } ||
            tags.any { it.contains(term, ignoreCase = true) }
}

@Serializable
internal data class StoreIndex(val version: Int, val packs: List<StorePack>) {
    init {
        require(version == 2 && packs.distinctBy { it.id }.size == packs.size)
    }
}

internal suspend fun fetchStorePacks(): List<StorePack> = withContext(Dispatchers.IO) {
    JsonHttpRepositoryClient.getJson<StoreIndex>(
        "$STORE/repository.json", Json { ignoreUnknownKeys = true }, 15_000, 30_000
    ).getOrThrow().packs
}

internal suspend fun StorePack.install(cache: Path, replace: Boolean) = withContext(Dispatchers.IO) {
    val zip = createTempFile(cache, "store-", ".zip")
    try {
        val connection = JsonHttpRepositoryClient.openConnection("$STORE/packs/$id.zip", 15_000, 30_000)
        try {
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            connection.inputStream.use { input ->
                zip.outputStream().buffered().use { output -> copyVerified(input, output) }
            }
        } finally {
            connection.disconnect()
        }
        ensureActive()
        ControlPackManager.install(zip, expectedId = id, replaceExisting = replace).getOrThrow()
    } finally {
        zip.deleteIfExists()
    }
}

internal suspend fun StorePack.copyVerified(input: InputStream, output: OutputStream) {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var size = 0L
    while (true) {
        currentCoroutineContext().ensureActive()
        val count = input.read(buffer)
        if (count < 0) break
        size += count
        check(size <= fileSize)
        digest.update(buffer, 0, count)
        output.write(buffer, 0, count)
    }
    check(size == fileSize && digest.digest().toHexString() == sha256)
}
