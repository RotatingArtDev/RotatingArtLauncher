package com.app.ralaunch.utils

import android.content.Context
import com.app.ralaunch.strings.StringsResource.Strings
import com.app.ralaunch.utils.runtime.BundledRuntime
import com.app.ralaunch.utils.runtime.RuntimeManager
import com.app.ralaunch.utils.runtime.RuntimeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Path

/*******************************************************************************
 * RotatingArtLauncher - AssetIntegrityChecker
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

object AssetIntegrityChecker {
    data class CheckResult(val issues: List<Issue>) {
        val isValid get() = issues.isEmpty()
        val summary get() = if (isValid) Strings.assetCheck.summaryAllPassed
            else Strings.assetCheck.summaryIssuesFound(issues.size)

        val canAutoFix get() = issues.any { it.canAutoFix }

        data class Issue(val description: String, val canAutoFix: Boolean = true)
    }

    suspend fun checkIntegrity(context: Context): CheckResult = withContext(Dispatchers.IO) {
        val issues = mutableListOf<CheckResult.Issue>()
        val bundles = BundledRuntime.required(context)
        for (bundle in bundles) {
            val name = "${bundle.type.displayName} ${bundle.version}"
            when (bundle.status()) {
                BundledRuntime.Status.READY -> continue
                BundledRuntime.Status.MISSING -> issues += CheckResult.Issue(Strings.assetCheck.issueDirectoryMissing(name))
                BundledRuntime.Status.OUTDATED -> issues += CheckResult.Issue(Strings.assetCheck.issueOutdated(name))
                BundledRuntime.Status.CORRUPTED -> {
                    issues += diagnose(bundle.type, bundle.version, bundle.root, canAutoFix = true)
                }
            }
        }
        // 手动导入的版本只能提示用户重新导入，不能替换为内置包。
        for (type in bundles.map { it.type }.distinct()) {
            val selected = RuntimeManager.getSelectedRuntime(type) ?: continue
            if (bundles.none { it.root == selected.rootPath }) {
                issues += diagnose(type, selected.version, selected.rootPath, canAutoFix = false)
            }
        }
        CheckResult(issues)
    }

    private fun diagnose(type: RuntimeType, version: String, root: Path, canAutoFix: Boolean): List<CheckResult.Issue> {
        val backend = requireNotNull(RuntimeManager.backend(type))
        val name = "${type.displayName} $version"
        val issues = backend.criticalFiles(root, version).mapNotNull { (file, size) ->
            checkFile(file.toFile(), name, size)?.let { CheckResult.Issue(it, canAutoFix) }
        }
        if (issues.isNotEmpty() || backend.canImport(root, version)) return issues
        return listOf(CheckResult.Issue(Strings.assetCheck.issueLayout(name), canAutoFix))
    }

    suspend fun getStatusSummary(): String = withContext(Dispatchers.IO) {
        val versions = RuntimeManager.getInstalledVersions(RuntimeType.CORECLR)
        if (versions.isEmpty()) Strings.assetCheck.statusDotnetNotInstalled
        else Strings.assetCheck.statusDotnetInstalledVersions(versions.joinToString())
    }

    private fun checkFile(file: File, component: String, minimum: Long): String? =
        when {
            !file.isFile -> Strings.assetCheck.issueMissingFile(component, file.name)
            !file.canRead() -> Strings.assetCheck.issuePermissionError(component, file.name)
            file.length() == 0L -> Strings.assetCheck.issueEmptyFile(component, file.name)
            file.length() < minimum -> Strings.assetCheck.issueCorruptedFile(component, file.name, file.length(), minimum)
            else -> null
        }
}
