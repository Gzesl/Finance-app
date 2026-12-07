package com.gzesl.masareef.network

import com.gzesl.masareef.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val latestVersion: String,
        val releaseNotes: String,
        val downloadUrl: String,
        val releasePageUrl: String,
        val isDirectApk: Boolean
    ) : UpdateCheckResult

    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val messageArabic: String) : UpdateCheckResult
}

object GitHubUpdateChecker {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    /** Checks the public Releases feed of [repoSlug] (owner/repo). No token is sent. */
    suspend fun checkLatestRelease(
        currentVersionName: String,
        repoSlug: String = BuildConfig.UPDATE_REPO
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanSlug = repoSlug.trim().removePrefix("https://github.com/").trim('/')
        if (!cleanSlug.contains("/") || cleanSlug.split("/").size != 2) {
            return@withContext UpdateCheckResult.Error("صيغة مستودع GitHub غير صالحة (المطلوب: owner/repo)")
        }

        val url = "https://api.github.com/repos/$cleanSlug/releases/latest"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Masareef-Android/$currentVersionName")
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 404 -> {
                        UpdateCheckResult.Error("لا توجد إصدارات منشورة حتى الآن، أو أن المستودع غير عام")
                    }
                    response.code == 403 -> {
                        UpdateCheckResult.Error("تم تجاوز حد الطلبات العام مؤقتاً، حاول لاحقاً")
                    }
                    !response.isSuccessful -> {
                        UpdateCheckResult.Error("تعذر الاتصال بخادم التحديثات (رمز ${response.code})")
                    }
                    else -> {
                        val bodyStr = response.body?.string().orEmpty()
                        val release = json.decodeFromString<GitHubReleaseDto>(bodyStr)
                        val remoteVersion = release.tagName.trim().removePrefix("v").removePrefix("V")
                        if (remoteVersion.isBlank()) {
                            return@withContext UpdateCheckResult.UpToDate(currentVersionName)
                        }
                        if (isRemoteNewer(remoteVersion, currentVersionName)) {
                            val apkAsset = release.assets.firstOrNull {
                                it.name.endsWith(".apk", ignoreCase = true)
                            }
                            UpdateCheckResult.UpdateAvailable(
                                latestVersion = release.tagName,
                                releaseNotes = release.body.ifBlank { "يتوفر إصدار جديد من التطبيق." },
                                downloadUrl = apkAsset?.browserDownloadUrl ?: release.htmlUrl,
                                releasePageUrl = release.htmlUrl,
                                isDirectApk = apkAsset != null
                            )
                        } else {
                            UpdateCheckResult.UpToDate(currentVersionName)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            UpdateCheckResult.Error("تعذر فحص التحديثات، تحقق من اتصال الإنترنت")
        }
    }

    fun isRemoteNewer(remote: String, current: String): Boolean {
        val rParts = remote.replace(Regex("[^0-9.]"), "").split(".").filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
        val cParts = current.replace(Regex("[^0-9.]"), "").split(".").filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }
}
