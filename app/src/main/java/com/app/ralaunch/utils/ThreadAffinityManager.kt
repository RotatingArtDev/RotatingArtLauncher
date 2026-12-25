package com.app.ralaunch.utils

import timber.log.Timber

/** 仅影响调用线程。设备不支持绑定大核时，保留系统调度策略。 */
object ThreadAffinityManager {
    fun setThreadAffinityToBigCores(): Boolean = try {
        System.loadLibrary("main")
        nativeSetThreadAffinityToBigCores() == 0
    } catch (e: UnsatisfiedLinkError) {
        Timber.w(e, "Thread affinity unavailable")
        false
    }

    private external fun nativeSetThreadAffinityToBigCores(): Int
}
