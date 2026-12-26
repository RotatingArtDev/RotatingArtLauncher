package com.app.ralaunch.utils

import android.content.Context
import com.app.ralaunch.models.SponsorRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import timber.log.Timber

private const val GITHUB = "https://raw.githubusercontent.com/RotatingArtDev/RAL-Sponsors/main/sponsors.json"
private const val GITEE = "https://gitee.com/daohei/RAL-Sponsors/raw/main/sponsors.json"
private val sponsorJson = Json { ignoreUnknownKeys = true }

internal fun isChinese(context: Context): Boolean =
    context.resources.configuration.locales[0].language == "zh"

internal suspend fun fetchSponsors(context: Context): Result<SponsorRepository> {
    val (primary, fallback) = if (isChinese(context)) GITEE to GITHUB else GITHUB to GITEE
    return withContext(Dispatchers.IO) {
        val result = fetchFrom(primary)
        if (result.isSuccess) result else fetchFrom(fallback)
    }
}

private suspend fun fetchFrom(url: String): Result<SponsorRepository> =
    JsonHttpRepositoryClient.getJson<SponsorRepository>(
        urlString = url,
        json = sponsorJson,
        connectTimeoutMs = 15_000,
        readTimeoutMs = 30_000
    ).onFailure { Timber.e(it, "Failed to fetch sponsors from $url") }
