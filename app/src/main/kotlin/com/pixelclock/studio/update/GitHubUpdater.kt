package com.pixelclock.studio.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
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
  private const val MAX_JSON_BYTES = 1 * 1024 * 1024
  private const val MAX_APK_BYTES = 100L * 1024L * 1024L

  private val ALLOWED_GITHUB_HOSTS = setOf(
    "github.com",
    "api.github.com",
    "objects.githubusercontent.com",
    "release-assets.githubusercontent.com",
  )

  fun formatBriefReleaseNotes(rawBody: String, maxLines: Int = 4): String {
    if (rawBody.isBlank()) return ""
    val commitPrefixRegex = Regex("^(?:feat|fix|refactor|perf|style|docs|chore|security|build|ci)(?:\\([^)]*\\))?:\\s*", RegexOption.IGNORE_CASE)
    val prSuffixRegex = Regex("\\s*(?:by @\\S+|in https?://\\S+|\\(#\\d+\\))+\\s*$")
    val cleaned = rawBody
      .lineSequence()
      .map { it.trim() }
      .filter { line ->
        line.isNotEmpty() &&
          !line.startsWith("#") &&
          !line.startsWith("**Full Changelog**", ignoreCase = true) &&
          !line.startsWith("Full Changelog", ignoreCase = true) &&
          !line.startsWith("http://") &&
          !line.startsWith("https://")
      }
      .map { line ->
        val noBullet = line.removePrefix("* ").removePrefix("- ").removePrefix("• ").trim()
        val noPrefix = commitPrefixRegex.replaceFirst(noBullet, "")
        val noPr = prSuffixRegex.replace(noPrefix, "").trim()
        val summary = if (noPr.length > 110) noPr.take(107).trimEnd() + "…" else noPr
        "• $summary"
      }
      .filter { it.length > 2 }
      .take(maxLines)
      .toList()
    return cleaned.joinToString("\n")
  }

  fun isAllowedGitHubUrl(rawUrl: String): Boolean {
    val parsed = runCatching { URL(rawUrl) }.getOrNull() ?: return false
    if (!parsed.protocol.equals("https", ignoreCase = true)) return false
    val host = parsed.host.lowercase()
    return host in ALLOWED_GITHUB_HOSTS
  }

  suspend fun checkForUpdate(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
    runCatching {
      val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 8000
        readTimeout = 8000
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "PixelWidget-Android/$currentVersion")
      }
      try {
        val code = conn.responseCode
        if (code == 404) {
          return@runCatching UpdateCheckResult.UpToDate(currentVersion)
        }
        if (code !in 200..299) {
          return@runCatching UpdateCheckResult.Error("Erreur GitHub ($code)")
        }
        val body = conn.inputStream.bufferedReader().use { reader ->
          val chars = CharArray(MAX_JSON_BYTES)
          val count = reader.read(chars)
          if (count <= 0) "" else String(chars, 0, count)
        }
        val json = JSONObject(body)
        val tag = json.optString("tag_name").trim()
        val remoteVersion = normalizeVersion(tag)
        val releaseTitle = json.optString("name").ifBlank { tag }
        val releaseNotes = formatBriefReleaseNotes(json.optString("body"))
        val rawHtmlUrl = json.optString("html_url").ifBlank { "$REPO_URL/releases" }
        val htmlUrl = if (isAllowedGitHubUrl(rawHtmlUrl)) rawHtmlUrl else "$REPO_URL/releases"

        var apkUrl: String? = null
        var apkSize = 0L
        val assets = json.optJSONArray("assets")
        if (assets != null) {
          for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name")
            val candidateUrl = asset.optString("browser_download_url")
            if (name.endsWith(".apk", ignoreCase = true) && isAllowedGitHubUrl(candidateUrl)) {
              apkUrl = candidateUrl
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
      } finally {
        conn.disconnect()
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
      require(isAllowedGitHubUrl(downloadUrl)) { "URL de téléchargement non autorisée" }
      val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
      val outFile = File(updatesDir, "pixel-widget-update.apk")
      if (outFile.exists()) outFile.delete()

      val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = true
        connectTimeout = 15000
        readTimeout = 30000
        setRequestProperty("User-Agent", "PixelWidget-Android")
      }
      try {
        val code = conn.responseCode
        require(code in 200..299) { "Erreur HTTP ($code)" }
        require(isAllowedGitHubUrl(conn.url.toString())) { "Redirection vers un domaine non autorisé" }

        val totalBytes = conn.contentLengthLong.coerceAtLeast(1L)
        require(totalBytes <= MAX_APK_BYTES) { "Fichier APK trop volumineux" }

        conn.inputStream.use { input ->
          FileOutputStream(outFile).use { output ->
            val buffer = ByteArray(16 * 1024)
            var downloaded = 0L
            while (true) {
              val read = input.read(buffer)
              if (read == -1) break
              downloaded += read
              if (downloaded > MAX_APK_BYTES) {
                throw SecurityException("Taille maximale APK dépassée")
              }
              output.write(buffer, 0, read)
              onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
            }
            output.flush()
          }
        }
      } finally {
        conn.disconnect()
      }

      if (!verifyApkSignature(context, outFile)) {
        outFile.delete()
        throw SecurityException("Signature de l'APK invalide ou différente de l'application installée")
      }

      outFile
    }
  }

  fun verifyApkSignature(context: Context, apkFile: File): Boolean {
    return runCatching {
      val pm = context.packageManager
      val installedFlags = PackageManager.GET_SIGNING_CERTIFICATES
      val installedInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(installedFlags.toLong()))
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(context.packageName, installedFlags)
      }
      val apkInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(installedFlags.toLong()))
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageArchiveInfo(apkFile.absolutePath, installedFlags)
      } ?: return@runCatching false

      if (apkInfo.packageName != context.packageName) return@runCatching false

      val installedSigners = installedInfo.signingInfo?.apkContentsSigners?.map { sha256Hex(it.toByteArray()) }?.toSet()
        ?: return@runCatching false
      val apkSigners = apkInfo.signingInfo?.apkContentsSigners?.map { sha256Hex(it.toByteArray()) }?.toSet()
        ?: return@runCatching false

      installedSigners.isNotEmpty() && installedSigners == apkSigners
    }.getOrDefault(false)
  }

  private fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
  }

  fun launchApkInstaller(context: Context, apkFile: File): Boolean {
    if (!verifyApkSignature(context, apkFile)) {
      apkFile.delete()
      return false
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
      val settingsIntent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}"),
      ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(settingsIntent)
      return true
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
    val installIntent = Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, "application/vnd.android.package-archive")
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(installIntent)
    return true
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
