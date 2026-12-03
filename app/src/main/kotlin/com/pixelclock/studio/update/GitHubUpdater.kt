package com.pixelclock.studio.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class GitHubReleaseInfo(
  val tagName: String,
  val versionName: String,
  val releaseTitle: String,
  val releaseNotes: String,
  val htmlUrl: String,
  val apkDownloadUrl: String?,
  val apkSizeBytes: Long,
)

sealed interface UpdateCheckResult {
  data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateCheckResult
  data class UpToDate(val currentVersion: String) : UpdateCheckResult
  data class Error(val message: String) : UpdateCheckResult
}

object GitHubUpdater {
  const val REPO_OWNER = "AndreKoutomi"
  const val REPO_NAME = "Pixel-Widget"
  const val REPO_URL = "https://github.com/$REPO_OWNER/$REPO_NAME"
  private const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

  suspend fun checkForUpdate(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
    runCatching {
      val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 8000
        readTimeout = 8000
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "PixelWidget-Android/$currentVersion")
      }
      val code = conn.responseCode
      if (code == 404) {
        return@runCatching UpdateCheckResult.UpToDate(currentVersion)
      }
      if (code !in 200..299) {
        return@runCatching UpdateCheckResult.Error("Erreur GitHub ($code)")
      }
      val body = conn.inputStream.bufferedReader().use { it.readText() }
      val json = JSONObject(body)
      val tag = json.optString("tag_name").trim()
      val remoteVersion = normalizeVersion(tag)
      val releaseTitle = json.optString("name").ifBlank { tag }
      val releaseNotes = json.optString("body").trim()
      val htmlUrl = json.optString("html_url").ifBlank { "$REPO_URL/releases" }

      var apkUrl: String? = null
      var apkSize = 0L
      val assets = json.optJSONArray("assets")
      if (assets != null) {
        for (i in 0 until assets.length()) {
          val asset = assets.getJSONObject(i)
          val name = asset.optString("name")
          if (name.endsWith(".apk", ignoreCase = true)) {
            apkUrl = asset.optString("browser_download_url")
            apkSize = asset.optLong("size", 0L)
            break
          }
        }
      }

      if (isRemoteNewer(remoteVersion, normalizeVersion(currentVersion))) {
        UpdateCheckResult.UpdateAvailable(
          GitHubReleaseInfo(
            tagName = tag,
            versionName = remoteVersion,
            releaseTitle = releaseTitle,
            releaseNotes = releaseNotes,
            htmlUrl = htmlUrl,
            apkDownloadUrl = apkUrl,
            apkSizeBytes = apkSize,
          )
        )
      } else {
        UpdateCheckResult.UpToDate(currentVersion)
      }
    }.getOrElse { err ->
      UpdateCheckResult.Error(err.localizedMessage ?: "Impossible de contacter GitHub")
    }
  }

  suspend fun downloadApk(
    context: Context,
    downloadUrl: String,
    onProgress: (Float) -> Unit,
  ): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
      val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
      val outFile = File(updatesDir, "pixel-widget-update.apk")
      if (outFile.exists()) outFile.delete()

      val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
        connectTimeout = 15000
        readTimeout = 30000
        setRequestProperty("User-Agent", "PixelWidget-Android")
      }
      val totalBytes = conn.contentLengthLong.coerceAtLeast(1L)
      conn.inputStream.use { input ->
        FileOutputStream(outFile).use { output ->
          val buffer = ByteArray(16 * 1024)
          var downloaded = 0L
          while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            output.write(buffer, 0, read)
            downloaded += read
            onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
          }
          output.flush()
        }
      }
      outFile
    }
  }

  fun launchApkInstaller(context: Context, apkFile: File) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
      val settingsIntent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}"),
      ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(settingsIntent)
      return
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
    val installIntent = Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, "application/vnd.android.package-archive")
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(installIntent)
  }

  fun normalizeVersion(raw: String): String {
    return raw.trim().removePrefix("v").removePrefix("V")
  }

  fun isRemoteNewer(remote: String, local: String): Boolean {
    val rParts = remote.split(".", "-", "_").mapNotNull { it.toIntOrNull() }
    val lParts = local.split(".", "-", "_").mapNotNull { it.toIntOrNull() }
    val maxLen = maxOf(rParts.size, lParts.size)
    for (i in 0 until maxLen) {
      val r = rParts.getOrElse(i) { 0 }
      val l = lParts.getOrElse(i) { 0 }
      if (r > l) return true
      if (r < l) return false
    }
    return false
  }
}
