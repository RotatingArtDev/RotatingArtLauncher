package com.app.ralaunch.utils.extractor

import com.app.ralaunch.strings.StringsResource.Strings
import android.content.Context
import android.content.res.AssetManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.NonWritableChannelException
import java.nio.channels.FileChannel
import java.nio.channels.SeekableByteChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

/**
 * 解压数据源：本地文件、APK 资源或 SAF 返回的 content URI。
 *
 * tar/tar.gz 等流式格式通过 [openInputStream] 读取；zip/7z 等需要随机访问的格式
 * 通过 [openSeekableChannel] 读取。每次调用都会打开新的流/通道，由调用方负责关闭。
 */
sealed interface ArchiveSource {

    /** 打开新的只读流。 */
    fun openInputStream(): InputStream

    /** 打开新的可随机访问通道。 */
    fun openSeekableChannel(): SeekableByteChannel

    /** 数据源总大小（字节）。 */
    fun size(): Long

    /** APK 内未压缩的资源，通道的零点和末尾必须相对于资源而非整个 APK。 */
    class AssetSource(private val assets: AssetManager, private val name: String) : ArchiveSource {
        override fun openInputStream(): InputStream = assets.open(name)
        override fun size(): Long = assets.openFd(name).use { it.length }

        override fun openSeekableChannel(): SeekableByteChannel {
            val asset = assets.openFd(name)
            val channel = ParcelFileDescriptor.AutoCloseInputStream(asset.parcelFileDescriptor).channel
            return AssetChannel(channel, asset.startOffset, asset.length)
        }
    }

    /** 本地文件数据源。 */
    class PathSource(private val path: Path) : ArchiveSource {
        override fun toString(): String = path.toString()

        override fun openInputStream(): InputStream =
            Files.newInputStream(path, StandardOpenOption.READ)

        override fun openSeekableChannel(): SeekableByteChannel =
            FileChannel.open(path, StandardOpenOption.READ)

        override fun size(): Long = Files.size(path)
    }

    /**
     * SAF content URI 数据源。
     *
     * zip/7z 解析依赖 `ContentResolver.openFileDescriptor` 返回的可寻址通道；
     * 本地文件类 Provider（系统文件选择器、下载、外置存储）均支持。
     */
    class SafUriSource(context: Context, private val uri: Uri) : ArchiveSource {
        private val resolver = context.applicationContext.contentResolver

        override fun toString(): String = uri.toString()

        override fun openInputStream(): InputStream =
            resolver.openInputStream(uri)
                ?: throw IOException(Strings.extractor.openFailed(uri))

        override fun openSeekableChannel(): FileChannel {
            val pfd = resolver.openFileDescriptor(uri, "r")
                ?: throw IOException(Strings.extractor.openFailed(uri))
            // AutoCloseInputStream 强持有 pfd：通道存活期间（FileChannelImpl 以
            // parent 引用持有 stream），pfd 不会被终结器/CloseGuard 提前关闭；
            // channel.close() 依次联动关闭 stream 与 pfd，共享的 FileDescriptor
            // 在首次关闭后即失效，fd 恰好关闭一次。
            // 注：先前 detachFd 后直接复用 fd 的写法在部分真机 Provider 上
            // 会在通道使用期间被提前关闭（size() 抛 Bad file descriptor）。
            return ParcelFileDescriptor.AutoCloseInputStream(pfd).channel
        }

        override fun size(): Long =
            openSeekableChannel().use { it.size() }
    }

    companion object {
        fun of(path: Path): ArchiveSource = PathSource(path)

        fun of(context: Context, uri: Uri): ArchiveSource = SafUriSource(context, uri)
    }
}

/** FileChannel 的只读区间视图，持有并关闭底层资源描述符。 */
internal class AssetChannel(
    private val file: FileChannel,
    private val offset: Long,
    private val length: Long
) : SeekableByteChannel {
    private var cursor = 0L

    override fun read(dst: ByteBuffer): Int {
        if (!dst.hasRemaining()) return 0
        if (cursor >= length) return -1
        val window = dst.slice()
        window.limit(minOf(window.remaining().toLong(), length - cursor).toInt())
        val count = file.read(window, offset + cursor)
        if (count > 0) {
            dst.position(dst.position() + count)
            cursor += count
        }
        return count
    }

    override fun position() = cursor
    override fun position(newPosition: Long) = apply {
        require(newPosition >= 0)
        cursor = newPosition
    }
    override fun size() = length
    override fun isOpen() = file.isOpen
    override fun close() = file.close()
    override fun truncate(size: Long): Nothing = throw NonWritableChannelException()
    override fun write(src: ByteBuffer): Nothing = throw NonWritableChannelException()
}
