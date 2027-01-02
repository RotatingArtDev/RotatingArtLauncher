package com.app.ralaunch.utils.mods

import com.app.ralaunch.RALApp
import com.app.ralaunch.models.GameItem
import com.app.ralaunch.utils.GameManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.util.UUID

internal enum class DownloadStatus { Waiting, Running, Installing, Paused, Failed, Complete }

@Serializable
internal data class ModDownload(
    val id: String,
    val loader: String,
    val gameId: String,
    val gameName: String,
    val root: String,
    val files: List<RemoteMod>,
    val index: Int = 0,
    @Transient val status: DownloadStatus = DownloadStatus.Paused,
    @Transient val bytes: Long = 0,
    @Transient val total: Long = 0,
    @Transient val error: String? = null
) {
    fun fileStatus(i: Int) = when {
        i < index -> DownloadStatus.Complete
        i == index -> status
        else -> DownloadStatus.Waiting
    }

    fun received(i: Int) = when {
        i < index -> files[i].size
        i == index -> bytes
        else -> 0L
    }
    fun size(i: Int) = if (i == index && total > 0) total else files[i].size
}

/** The queue outlives navigation. Only commit the next package after its dependencies succeed. */
internal object ModDownloads {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val directory by lazy { File(RALApp.context().noBackupFilesDir, "mod-downloads") }
    private val transfers = Mutex()
    private val jobs = mutableMapOf<String, Job>()
    private val queue = MutableStateFlow<List<ModDownload>>(emptyList())
    val downloads = queue.asStateFlow()

    init {
        scope.launch {
            for (dir in directory.listFiles().orEmpty()) {
                try {
                    val task = Json.decodeFromString<ModDownload>(dir.resolve("plan.json").readText())
                    require(task.id == dir.name && task.index in task.files.indices)
                    val restored = task.copy(bytes = dir.resolve("${task.index}.part").length())
                    queue.update { list -> if (list.any { it.id == task.id }) list else list + restored }
                } catch (e: Exception) {
                    Timber.w(e, "Cannot restore mod download")
                }
            }
        }
    }

    @Synchronized
    fun enqueue(game: GameItem, root: String, files: List<RemoteMod>) {
        require(files.isNotEmpty() && ModManager.supports(game))
        if (downloads.value.any { it.gameId == game.id && it.root == root && it.status != DownloadStatus.Complete }) return
        val task = ModDownload(UUID.randomUUID().toString(), game.gameId, game.id, game.displayedName, root, files)
        queue.update { it + task }
        resume(task.id)
    }

    @Synchronized
    fun pause(id: String) {
        jobs[id]?.cancel()
    }

    @Synchronized
    fun remove(id: String) {
        if (jobs.containsKey(id) || downloads.value.none { it.id == id }) return
        queue.update { list -> list.filterNot { it.id == id } }
        scope.launch { directory.resolve(id).deleteRecursively() }
    }

    private fun publish(task: ModDownload) {
        queue.update { list -> list.map { if (it.id == task.id) task else it } }
    }

    @Synchronized
    fun resume(id: String) {
        if (id in jobs) return
        val initial = downloads.value.find { it.id == id && it.index < it.files.size } ?: return
        publish(initial.copy(status = DownloadStatus.Waiting, error = null))
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val dir = directory.resolve(id)
                dir.mkdirs()
                save(dir, initial)
                transfers.withLock { runBatch(dir, initial) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive() // disconnect() on pause can throw SocketException
                Timber.e(e, "Mod download failed")
                val current = downloads.value.first { it.id == id }
                publish(current.copy(status = DownloadStatus.Failed, error = e.message))
            }
        }
        jobs[id] = job
        job.invokeOnCompletion {
            synchronized(this) {
                jobs.remove(id)
                val current = downloads.value.first { it.id == id }
                if (job.isCancelled && current.status != DownloadStatus.Complete) {
                    publish(current.copy(status = DownloadStatus.Paused))
                }
            }
        }
        job.start()
    }

    private fun save(dir: File, task: ModDownload) {
        val temp = dir.resolve("plan.tmp")
        temp.writeText(Json.encodeToString(task))
        Files.move(temp.toPath(), dir.resolve("plan.json").toPath(), ATOMIC_MOVE)
    }

    private suspend fun runBatch(dir: File, initial: ModDownload) {
        var task = initial.copy(error = null)
        while (task.index < task.files.size) {
            currentCoroutineContext().ensureActive()
            val mod = task.files[task.index]
            val file = dir.resolve("${task.index}.part")
            task = task.copy(status = DownloadStatus.Running, bytes = file.length())
            publish(task)
            downloadMod(mod, file) { bytes, total ->
                task = task.copy(bytes = bytes, total = total)
                publish(task)
            }
            currentCoroutineContext().ensureActive()
            publish(task.copy(status = DownloadStatus.Installing))
            val game = requireNotNull(GameManager.get(task.gameId))
            require(game.gameId == task.loader && ModManager.supports(game))
            ModManager.change { ModManager.sources.getValue(task.loader).install(game, mod, file) }
            val files = if (mod.size > 0) task.files else task.files.toMutableList().apply {
                this[task.index] = mod.copy(size = file.length())
            }
            task = task.copy(files = files, index = task.index + 1, bytes = 0, total = 0)
            if (task.index == task.files.size) {
                dir.deleteRecursively()
                publish(task.copy(status = DownloadStatus.Complete))
            } else {
                save(dir, task)
                discardModDownload(file)
                publish(task)
            }
        }
    }
}
