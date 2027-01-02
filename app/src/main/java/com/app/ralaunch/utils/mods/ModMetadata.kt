package com.app.ralaunch.utils.mods

import kotlinx.serialization.Serializable
import java.io.File

/** Optional, blocking presentation data. Never used for resolving or installing packages. */
internal interface ModMetadata {
    fun fileId(mod: RemoteMod): Long?
    fun categories(cacheDir: File): List<ModCategory>
    fun browse(cacheDir: File, page: ModPage, refresh: Boolean): List<ModListing>
    fun detailPreview(cacheDir: File, mod: RemoteMod): ModInfo?
    fun details(cacheDir: File, preview: ModInfo): ModInfo = preview
}

internal enum class ModSort { Latest, Updated, Downloads, Views, Likes }

@Serializable
internal data class ModCategory(val label: String, val id: String, val subId: String? = null)

internal data class ModPage(
    val number: Int = 0,
    val sort: ModSort = ModSort.Latest,
    val category: ModCategory? = null,
    val query: String = ""
) {
    val first get() = if (sort == ModSort.Latest && category == null) 0 else 1
    val hasPrevious get() = query.isEmpty() && number > first
    val hasNext get() = query.isEmpty()
    init { require(number >= first) }
}

@Serializable
internal data class ModListing(val info: ModInfo, val fileIds: List<Long>)

@Serializable
internal data class ModInfo(
    val title: String,
    val author: String,
    val summary: String,
    val downloads: Long?,
    val updatedSeconds: Long?,
    val screenshots: List<String>,
    val thumbnail: String? = screenshots.firstOrNull(),
    val pageUrl: String? = null,
    val descriptionHtml: String = ""
)
