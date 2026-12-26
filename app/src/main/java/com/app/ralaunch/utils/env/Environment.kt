package com.app.ralaunch.utils.env

import com.app.ralaunch.strings.StringsResource.Strings
import android.system.Os
import com.app.ralaunch.utils.NativeMethods
import java.nio.file.Path

/** null 表示 unset；合并时后面的配置覆盖前面的配置。 */
typealias EnvVars = Map<String, String?>

private val placeholder = Regex("\\{([A-Za-z0-9_-]+)\\}")

fun EnvVars.interpolate(values: EnvVars): EnvVars = mapValues { (_, value) ->
    value?.let {
        placeholder.replace(it) { match ->
            requireNotNull(values[match.groupValues[1]]) { Strings.game.unknownPlaceholder(match.value) }
        }
    }
}

internal interface ProcessState {
    var directory: String
    operator fun get(name: String): String?
    operator fun set(name: String, value: String?)
}

internal object AndroidProcess : ProcessState {
    override var directory: String
        get() = Os.readlink("/proc/self/cwd")
        set(value) { check(NativeMethods.chdir(value) == 0) { Strings.game.changeDirectoryFailed(value) } }

    override fun get(name: String): String? = Os.getenv(name)
    override fun set(name: String, value: String?) {
        if (value == null) Os.unsetenv(name) else Os.setenv(name, value, true)
    }
}

/** cwd 和 environ 是进程共享状态。安装器返回或初始化失败时也必须还原。 */
internal fun <T> ProcessState.withEnvironment(
    directory: Path,
    variables: EnvVars,
    run: () -> T
): T {
    val previousDirectory = this.directory
    val previous = mutableMapOf<String, String?>()
    return try {
        this.directory = directory.toString()
        for ((name, value) in variables) {
            require(name.isNotEmpty() && '=' !in name && '\u0000' !in name) { Strings.game.invalidEnvironmentKey }
            val old = this[name]
            this[name] = value
            previous[name] = old
        }
        run()
    } finally {
        try {
            previous.forEach { (name, value) -> this[name] = value }
        } finally {
            this.directory = previousDirectory
        }
    }
}
