package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AppUpdateRelease(
    val versionName: String,
    val tagName: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val releaseNotes: String,
)

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(val currentVersion: String) : AppUpdateUiState
    data class UpdateAvailable(val release: AppUpdateRelease) : AppUpdateUiState
    data class Downloading(val release: AppUpdateRelease, val progress: Float) : AppUpdateUiState
    data class ReadyToInstall(val release: AppUpdateRelease, val apkFile: File) : AppUpdateUiState
    data class Error(val message: String) : AppUpdateUiState
}

enum class InstallLaunchResult {
    LAUNCHED_INSTALLER,
    NEEDS_PERMISSION,
    SIGNATURE_CONFLICT,
    FILE_MISSING,
    FAILED,
}

object AppUpdateManager {
    const val DEFAULT_GITHUB_REPO = "AntonFPG/Sledger"
    private const val PREFS_NAME = "sledger_update_prefs"
    private const val KEY_GITHUB_REPO = "github_repo"
    private const val KEY_PENDING_APK_VERSION = "pending_apk_version"
    private const val KEY_PENDING_APK_NAME = "pending_apk_name"
    private const val UPDATE_DIR_NAME = "app_updates"
    private const val STALE_APK_MAX_AGE_MS = 24L * 60L * 60L * 1000L
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_REDIRECTS = 5

    private val REPO_REGEX = Regex("^[a-zA-Z0-9._-]+/[a-zA-Z0-9._-]+$")
    private val ALLOWED_DOWNLOAD_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
        "uploads.github.com",
        "codeload.github.com",
    )

    fun loadRepo(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_GITHUB_REPO, DEFAULT_GITHUB_REPO)
            ?.trim()
            ?.takeIf { REPO_REGEX.matches(it) }
            ?: DEFAULT_GITHUB_REPO
    }

    fun saveRepo(context: Context, rawRepo: String): Result<String> {
        val normalized = normalizeRepoInput(rawRepo)
            ?: return Result.failure(IllegalArgumentException("Use format owner/repo (e.g. AntonFPG/Sledger)."))
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GITHUB_REPO, normalized)
            .apply()
        return Result.success(normalized)
    }

    fun normalizeRepoInput(raw: String): String? {
        val cleaned = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .trim('/')
            .removeSuffix(".git")
        return cleaned.takeIf { REPO_REGEX.matches(it) }
    }

    /**
     * Compares numeric semantic versions such as "1.0.8" vs "v1.0.9" or "1.10.0".
     * Returns > 0 if [candidate] is newer than [current], 0 if equal, < 0 if older.
     */
    fun compareVersions(candidate: String, current: String): Int {
        val a = parseVersionParts(candidate)
        val b = parseVersionParts(current)
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val clean = raw.trim().removePrefix("v").removePrefix("V")
        val core = clean.substringBefore('-').substringBefore('+')
        return core.split('.')
            .map { part -> part.filter { it.isDigit() }.toIntOrNull() ?: 0 }
            .ifEmpty { listOf(0) }
    }

    private fun updatesDir(context: Context): File =
        File(context.cacheDir, UPDATE_DIR_NAME).apply { mkdirs() }

    /**
     * Automatically deletes downloaded APKs after an update completes (installed version >= pending)
     * or if a cached installer APK is stale (>24h old).
     */
    fun cleanupStaleApks(context: Context): Int {
        val dir = File(context.cacheDir, UPDATE_DIR_NAME)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pendingVersion = prefs.getString(KEY_PENDING_APK_VERSION, null)
        val pendingFileName = prefs.getString(KEY_PENDING_APK_NAME, null)
        val currentVersion = BuildConfig.VERSION_NAME
        val updateCompleted = !pendingVersion.isNullOrBlank() &&
            compareVersions(currentVersion, pendingVersion) >= 0

        if (!dir.exists()) {
            if (updateCompleted) {
                prefs.edit().remove(KEY_PENDING_APK_VERSION).remove(KEY_PENDING_APK_NAME).apply()
            }
            return 0
        }

        val now = System.currentTimeMillis()
        var deletedCount = 0
        dir.listFiles()?.forEach { file ->
            val isStale = (now - file.lastModified()) > STALE_APK_MAX_AGE_MS
            val isOrphan = file.name != pendingFileName
            val shouldDelete = updateCompleted || isStale || isOrphan || !file.name.endsWith(".apk")
            if (shouldDelete && file.delete()) {
                deletedCount++
            }
        }
        if (updateCompleted || (pendingFileName != null && !File(dir, pendingFileName).exists())) {
            prefs.edit().remove(KEY_PENDING_APK_VERSION).remove(KEY_PENDING_APK_NAME).apply()
        }
        return deletedCount
    }

    fun deleteAllCachedApks(context: Context) {
        val dir = File(context.cacheDir, UPDATE_DIR_NAME)
        dir.listFiles()?.forEach { it.delete() }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_PENDING_APK_VERSION)
            .remove(KEY_PENDING_APK_NAME)
            .apply()
    }

    suspend fun checkLatestRelease(
        context: Context,
        repoOverride: String? = null,
    ): Result<AppUpdateRelease?> = withContext(Dispatchers.IO) {
        val repo = (repoOverride?.let { normalizeRepoInput(it) } ?: loadRepo(context))
        val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Sledger-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            when (code) {
                HttpURLConnection.HTTP_OK -> {
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val json = JSONObject(body)
                    val tagName = json.optString("tag_name").trim()
                    val cleanVersion = tagName.removePrefix("v").removePrefix("V").ifBlank {
                        return@withContext Result.failure(IllegalStateException("Latest release has no version tag."))
                    }
                    val assets = json.optJSONArray("assets")
                    var apkUrl: String? = null
                    var apkName: String? = null
                    var apkSize = 0L
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.optJSONObject(i) ?: continue
                            val name = asset.optString("name")
                            val url = asset.optString("browser_download_url")
                            if (name.endsWith(".apk", ignoreCase = true) && isAllowedHttpsUrl(url)) {
                                apkUrl = url
                                apkName = sanitizeFileName(name)
                                apkSize = asset.optLong("size", 0L)
                                break
                            }
                        }
                    }
                    if (apkUrl == null || apkName == null) {
                        return@withContext Result.failure(
                            IllegalStateException("Latest release ($tagName) has no downloadable APK asset yet.")
                        )
                    }
                    if (compareVersions(cleanVersion, BuildConfig.VERSION_NAME) <= 0) {
                        return@withContext Result.success(null)
                    }
                    val notes = if (json.isNull("body")) {
                        ""
                    } else {
                        json.optString("body", "").trim().take(280)
                    }
                    Result.success(
                        AppUpdateRelease(
                            versionName = cleanVersion,
                            tagName = tagName,
                            apkDownloadUrl = apkUrl,
                            apkFileName = apkName,
                            apkSizeBytes = apkSize,
                            releaseNotes = notes,
                        )
                    )
                }
                HttpURLConnection.HTTP_NOT_FOUND -> Result.failure(
                    IllegalStateException("Repository or release not found for $repo. Check the repo name in Settings.")
                )
                403 -> Result.failure(
                    IllegalStateException("GitHub rate limit reached or repo is private.")
                )
                else -> Result.failure(
                    IllegalStateException("Update check failed (HTTP $code).")
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(e.localizedMessage ?: "Unable to reach GitHub Releases.")
            )
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadReleaseApk(
        context: Context,
        release: AppUpdateRelease,
        onProgress: (Float) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!isAllowedHttpsUrl(release.apkDownloadUrl)) {
            return@withContext Result.failure(IllegalStateException("Blocked untrusted download URL."))
        }
        // Remove any previous cached APK before downloading the new one
        deleteAllCachedApks(context)

        val dir = updatesDir(context)
        val targetFile = File(dir, sanitizeFileName(release.apkFileName))
        val partFile = File(dir, "${targetFile.name}.part")
        var conn: HttpURLConnection? = null
        try {
            conn = openHttpsWithAllowedRedirects(release.apkDownloadUrl)
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                return@withContext Result.failure(IllegalStateException("Download failed (HTTP $code)."))
            }
            val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            var downloaded = 0L
            var lastReported = -1
            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReported) {
                                lastReported = pct
                                onProgress(pct / 100f)
                            }
                        }
                    }
                    output.flush()
                }
            }
            if (downloaded <= 0L || (release.apkSizeBytes > 0L && downloaded < release.apkSizeBytes)) {
                partFile.delete()
                return@withContext Result.failure(IllegalStateException("Downloaded APK was incomplete."))
            }
            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PENDING_APK_VERSION, release.versionName)
                .putString(KEY_PENDING_APK_NAME, targetFile.name)
                .apply()
            onProgress(1f)
            Result.success(targetFile)
        } catch (e: CancellationException) {
            partFile.delete()
            throw e
        } catch (e: Exception) {
            partFile.delete()
            targetFile.delete()
            Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to download update APK."))
        } finally {
            conn?.disconnect()
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): InstallLaunchResult {
        if (!apkFile.exists()) return InstallLaunchResult.FILE_MISSING
        if (hasSignatureConflict(context, apkFile)) {
            deleteAllCachedApks(context)
            return InstallLaunchResult.SIGNATURE_CONFLICT
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching {
                context.startActivity(settingsIntent)
                InstallLaunchResult.NEEDS_PERMISSION
            }.getOrDefault(InstallLaunchResult.FAILED)
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.LAUNCHED_INSTALLER
        }.getOrDefault(InstallLaunchResult.FAILED)
    }

    private fun openHttpsWithAllowedRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            if (!isAllowedHttpsUrl(currentUrl)) {
                throw SecurityException("Redirect blocked to untrusted host.")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "Sledger-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val next = conn.getHeaderField("Location")
                conn.disconnect()
                if (next.isNullOrBlank()) {
                    throw IllegalStateException("Redirect location missing.")
                }
                currentUrl = URL(URL(currentUrl), next).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading APK.")
    }

    private fun isAllowedHttpsUrl(rawUrl: String): Boolean {
        val url = runCatching { URL(rawUrl) }.getOrNull() ?: return false
        if (!url.protocol.equals("https", ignoreCase = true)) return false
        val host = url.host.lowercase()
        return ALLOWED_DOWNLOAD_HOSTS.any { allowed -> host == allowed || host.endsWith(".$allowed") }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "Sledger-update.apk"
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }

    @Suppress("DEPRECATION")
    private fun hasSignatureConflict(context: Context, apkFile: File): Boolean = runCatching {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val installedInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageInfo(context.packageName, flags)
        }
        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } ?: return@runCatching false

        val installedCerts = extractCertDigests(installedInfo)
        val archiveCerts = extractCertDigests(archiveInfo)
        if (installedCerts.isEmpty() || archiveCerts.isEmpty()) return@runCatching false
        installedCerts != archiveCerts
    }.getOrDefault(false)

    @Suppress("DEPRECATION")
    private fun extractCertDigests(info: PackageInfo): Set<String> {
        val rawSigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            info.signatures
        } ?: return emptySet()

        val md = MessageDigest.getInstance("SHA-256")
        return rawSigs.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }
}
