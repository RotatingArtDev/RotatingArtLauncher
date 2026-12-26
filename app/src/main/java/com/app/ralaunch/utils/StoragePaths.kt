package com.app.ralaunch.utils

import com.app.ralaunch.strings.StringsResource.Strings
import android.os.Environment
import com.app.ralaunch.RALApp
import com.app.ralaunch.config.AppConstants
import kotlin.io.path.Path
import kotlin.io.path.absolutePathString

/**
 * 存储路径提供器。
 */
object StoragePaths {
    fun gamesDirPathFull(): String =
        externalFilesDirPath().resolve(AppConstants.Dirs.GAMES).absolutePathString()

    fun modulesDirPathFull(): String =
        externalFilesDirPath().resolve(AppConstants.Dirs.MODULES).absolutePathString()

    fun controlPacksDirPathFull(): String =
        Path(Environment.getExternalStorageDirectory().absolutePath)
            .resolve(AppConstants.Dirs.EXT_DIR)
            .resolve(AppConstants.Dirs.CONTROL_PACKS)
            .absolutePathString()

    fun logsDirPathFull(): String =
        externalFilesDirPath().resolve(AppConstants.Dirs.LOGS).absolutePathString()

    private fun externalFilesDirPath() = run {
        val externalFilesDir = requireNotNull(RALApp.instance().getExternalFilesDir(null)) {
            Strings.game.externalDirectoryUnavailable
        }
        Path(externalFilesDir.absolutePath)
    }
}
