package com.app.ralaunch.core.di.service

import android.content.Context
import android.os.Environment
import com.app.ralaunch.core.platform.AppConstants
import kotlin.io.path.Path
import kotlin.io.path.absolutePathString

/**
 * 存储路径提供器。
 */
class StoragePathsProviderServiceV1(
    private val context: Context
) {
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
        val externalFilesDir = requireNotNull(context.getExternalFilesDir(null)) {
            "External files directory is unavailable"
        }
        Path(externalFilesDir.absolutePath)
    }
}
