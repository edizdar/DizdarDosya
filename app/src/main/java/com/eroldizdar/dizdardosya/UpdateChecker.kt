package com.eroldizdar.dizdardosya

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseUpdateInfo(
    val latestVersion: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?
)

sealed class UpdateCheckResult {
    data class Available(val info: ReleaseUpdateInfo) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data object Error : UpdateCheckResult()
}

object UpdateChecker {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/edizdar/DizdarDosya/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/edizdar/DizdarDosya/releases"

    fun checkLatestRelease(currentVersion: String = BuildConfig.VERSION_NAME): UpdateCheckResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(LATEST_RELEASE_API)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DizdarDosya/$currentVersion")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                return UpdateCheckResult.Error
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            if (tagName.isBlank()) return UpdateCheckResult.Error

            val latestClean = tagName.removePrefix("v").removePrefix("V")
            if (!isNewerVersion(latestClean, currentVersion)) {
                return UpdateCheckResult.UpToDate
            }

            val htmlUrl = json.optString("html_url", RELEASES_PAGE_URL).ifBlank { RELEASES_PAGE_URL }
            val notes = json.optString("body", "").trim().take(600)

            var apkUrl: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "").ifBlank { null }
                        if (apkUrl != null) break
                    }
                }
            }

            UpdateCheckResult.Available(
                ReleaseUpdateInfo(
                    latestVersion = "v$latestClean",
                    releaseNotes = notes,
                    releasePageUrl = htmlUrl,
                    apkDownloadUrl = apkUrl
                )
            )
        } catch (_: Exception) {
            UpdateCheckResult.Error
        } finally {
            conn?.disconnect()
        }
    }

    fun downloadAndPromptInstall(context: Context, apkUrl: String, versionTag: String): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(apkUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "DizdarDosya/${BuildConfig.VERSION_NAME}")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return false

            val safeVer = versionTag.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val apkFile = File(context.cacheDir, "DizdarDosya-$safeVer.apk")
            conn.inputStream.use { inp ->
                FileOutputStream(apkFile).use { out ->
                    val buf = ByteArray(16 * 1024)
                    var r: Int
                    while (inp.read(buf).also { r = it } != -1) {
                        out.write(buf, 0, r)
                    }
                    out.flush()
                }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    internal fun isNewerVersion(latest: String, current: String): Boolean {
        val latestParts = latest.removePrefix("v").removePrefix("V").split(".").map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val currentParts = current.removePrefix("v").removePrefix("V").split(".").map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val maxLen = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }
}
