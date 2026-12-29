package com.app.ralaunch.utils

import android.content.Context
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.runtime.BundledRuntime
import com.app.ralaunch.utils.runtime.RuntimeManager
import com.app.ralaunch.utils.runtime.RuntimeType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean

/*******************************************************************************
 * RotatingArtLauncher - AssetsManager
 *
 * This file is part of the RotatingArtLauncher project.
 *
 * Copyright (C) 2026 RotatingArtLauncher Contributors
 *
 * Created by: eternalfuture-e38299 (2026/7/31)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 *******************************************************************************/

object AssetsManager {
    enum class Phase { CHECKING, INSTALLING, READY, CANCELLED, FAILED }

    data class ComponentState(
        val type: RuntimeType,
        val version: String,
        val progress: Int = 0,
        val status: String = ""
    ) {
        val isInstalled get() = progress == 100
        val name get() = if (type == RuntimeType.CORECLR) Strings.settings.game.dotnetRuntime else type.displayName
    }

    data class InstallState(
        val phase: Phase = Phase.CHECKING,
        val components: List<ComponentState> = emptyList(),
        val statusMessage: String = "",
        val errorMessage: String? = null
    ) {
        val isComplete get() = phase == Phase.READY
        val isExtracting get() = phase == Phase.INSTALLING
        val overallProgress get() = components.sumOf { it.progress } / components.size.coerceAtLeast(1)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val current = MutableStateFlow(InstallState())
    val state = current.asStateFlow()
    private var active: Deferred<InstallState>? = null
    private var cancellation = AtomicBoolean()

    // 页面只等待结果，不拥有任务。重建时加入正在执行的任务，不重置其状态。
    suspend fun install(context: Context, force: Boolean = false): InstallState =
        start(context.applicationContext, force).await()

    @Synchronized
    private fun start(context: Context, force: Boolean): Deferred<InstallState> {
        active?.takeUnless { it.isCompleted }?.let { return it }
        val cancelled = AtomicBoolean()
        cancellation = cancelled
        current.value = InstallState()
        return scope.async {
            try {
                installRequired(context, force, cancelled)
                current.value.copy(phase = Phase.READY, statusMessage = Strings.initialization.installed)
            } catch (_: CancellationException) {
                current.value.copy(phase = Phase.CANCELLED, statusMessage = Strings.installer.cancelled)
            } catch (e: Exception) {
                Timber.e(e, "Bundled runtime installation failed")
                current.value.copy(phase = Phase.FAILED, statusMessage = Strings.installer.failed,
                    errorMessage = e.message ?: Strings.initialization.retry)
            }.also { current.value = it }
        }.also { active = it }
    }

    @Synchronized
    fun cancelInstallation() {
        if (current.value.isExtracting) cancellation.set(true)
    }

    private fun installRequired(context: Context, force: Boolean, cancelled: AtomicBoolean) {
        val bundles = BundledRuntime.required(context)
        val components = bundles.map { ComponentState(it.type, it.version) }.toMutableList()
        for ((index, bundle) in bundles.withIndex()) {
            fun checkCancelled() {
                if (cancelled.get()) throw CancellationException()
            }
            fun update(percent: Int, message: String) {
                components[index] = components[index].copy(progress = percent, status = message)
                current.value = InstallState(Phase.INSTALLING, components.toList(), message)
            }
            checkCancelled()
            if (!force && bundle.status() == BundledRuntime.Status.READY) {
                components[index] = components[index].copy(progress = 100, status = Strings.initialization.noExtractionNeeded)
                current.value = current.value.copy(components = components.toList())
                continue
            }
            update(0, Strings.initialization.extracting)
            checkCancelled()
            RuntimeManager.installBundled(bundle) { percent ->
                checkCancelled()
                val progress = percent.coerceAtMost(99)
                if (progress != components[index].progress) update(progress, Strings.initialization.extracting)
            }
            // 不覆盖全局选择。未指定或旧版本不存在时 RuntimeManager 自动回退到最新可用版本。
            check(bundle.status() == BundledRuntime.Status.READY) { Strings.initialization.retry }
            update(100, Strings.initialization.complete)
        }
    }
}
