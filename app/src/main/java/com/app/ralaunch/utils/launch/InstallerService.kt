package com.app.ralaunch.utils.launch

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.RemoteException
import com.app.ralaunch.RALApp
import com.app.ralaunch.utils.env.EnvVars
import com.app.ralaunch.utils.runtime.RuntimeLauncher
import java.nio.file.Path
import java.util.concurrent.FutureTask
import kotlin.io.path.Path
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/** 一次绑定对应一次安装。CoreCLR 退出后不能在同一进程内重新初始化。 */
class InstallerService : Service() {
    override fun onBind(intent: Intent): IBinder = object : IInstaller.Stub() {
        override fun run(assembly: String, environment: Bundle, output: ParcelFileDescriptor): Int = output.use {
            val variables = environment.keySet().associateWith { environment.getString(it) }.toMutableMap()
            variables["DOTNET_ANDROID_STDOUT_FD"] = output.fd.toString()
            variables["DOTNET_ANDROID_STDERR_FD"] = output.fd.toString()
            // Binder 线程栈较小，使用与游戏启动服务相同的栈大小。
            val task = FutureTask { RuntimeLauncher.launch(Path(assembly), environment = variables) }
            Thread(null, task, "Installer", 8L * 1024 * 1024).start()
            val result = task.get()
            result.error?.let { ParcelFileDescriptor.AutoCloseOutputStream(output).use { stream ->
                stream.write("\n$it\n".encodeToByteArray())
            } }
            result.exitCode
        }
    }

    override fun onUnbind(intent: Intent): Boolean {
        // 取消时也必须停止托管代码，释放 CoreCLR 复制的管道写端。
        Process.killProcess(Process.myPid())
        return false
    }
}

internal suspend fun runInstaller(
    assembly: Path,
    environment: EnvVars,
    onOutput: (String) -> Unit
): Int = withContext(Dispatchers.IO) {
    val context = RALApp.context()
    val ready = CompletableDeferred<IInstaller>()
    val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            ready.complete(IInstaller.Stub.asInterface(binder))
        }

        override fun onServiceDisconnected(name: ComponentName) {
            ready.completeExceptionally(RemoteException("Installer disconnected"))
        }

        override fun onBindingDied(name: ComponentName) = onServiceDisconnected(name)
        override fun onNullBinding(name: ComponentName) = onServiceDisconnected(name)
    }
    val intent = Intent(context, InstallerService::class.java)
    check(context.bindService(intent, connection, Context.BIND_AUTO_CREATE))
    try {
        val installer = withTimeoutOrNull(15_000) { ready.await() } ?: return@withContext -1
        val variables = Bundle().apply { environment.forEach { (key, value) -> putString(key, value) } }
        val (reader, writer) = ParcelFileDescriptor.createPipe()
        writer.use {
            // 并行读取，避免输出写满管道；作用域在解绑后等待 EOF，保留最后一段输出。
            val drain = launch {
                ParcelFileDescriptor.AutoCloseInputStream(reader).reader(Charsets.UTF_8).use { input ->
                    val buffer = CharArray(4096)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        onOutput(String(buffer, 0, count))
                    }
                }
            }
            drain.invokeOnCompletion { reader.close() }
            // await 可取消，即使同步 Binder 调用仍阻塞也能先解绑并终止子进程。
            async {
                try {
                    installer.run(assembly.toString(), variables, writer)
                } catch (e: RemoteException) {
                    Timber.e(e, "Installer process failed")
                    -1
                }
            }.await()
        }
    } finally {
        context.unbindService(connection)
    }
}
