package com.app.ralaunch.utils

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.app.ralaunch.core.config.AppConfig

/**
 * 震动管理器（虚拟控件触感反馈）
 */
object VibrationManager {

    @Volatile
    private var vibrator: Vibrator? = null

    fun initialize(context: Context) {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private val isEnabled: Boolean
        get() = vibrator?.hasVibrator() == true && AppConfig.c.vibrationEnabled

    /**
     * 自定义时长和强度振动
     */
    fun vibrateOneShot(milliseconds: Long, amplitude: Int = VibrationEffect.DEFAULT_AMPLITUDE) {
        if (!isEnabled) return
        vibrator?.vibrate(VibrationEffect.createOneShot(milliseconds, amplitude))
    }
}