package com.example.data.update

import android.app.Activity
import android.app.DownloadManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.lang.ref.WeakReference
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val downloadUrl: String,
    val releaseNotes: String = ""
) {
    val currentLabel: String get() = "v${currentVersion.removePrefix("v").removePrefix("V")}"
    val latestLabel: String get() = "v${latestVersion.removePrefix("v").removePrefix("V")}"
}

sealed interface UpdateCheckResult {
    data object Idle : UpdateCheckResult
    data object Checking : UpdateCheckResult
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Unavailable(val message: String) : UpdateCheckResult
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(
        val progress: Float,
        val bytesRead: Long,
        val totalBytes: Long
    ) : UpdateDownloadState
    data class NeedsInstallPermission(val apkFile: File) : UpdateDownloadState
    data class ReadyToInstall(val apkFile: File) : UpdateDownloadState
    data class Installing(val apkFile: File) : UpdateDownloadState
    data class SignatureMismatch(
        val apkFile: File,
        val installedSha1: String,
        val updateSha1: String,
        val savedToDownloadsPath: String? = null
    ) : UpdateDownloadState
    data class Error(val message: String) : UpdateDownloadState
}

sealed interface InstallSessionEvent {
    data class PendingUserAction(val apkFile: File) : InstallSessionEvent
    data class FallbackLaunched(val apkFile: File) : InstallSessionEvent
    data class NeedsPermission(val apkFile: File) : InstallSessionEvent
    data object Success : InstallSessionEvent
    data class Cancelled(val apkFile: File) : InstallSessionEvent
    data class SignatureMismatch(
        val apkFile: File,
        val installedSha1: String,
        val updateSha1: String
    ) : InstallSessionEvent
    data class Failed(val message: String) : InstallSessionEvent
}

internal sealed interface ApkValidationResult {
    data object Valid : ApkValidationResult
    data class Invalid(val message: String) : ApkValidationResult
    data class SignatureMismatch(
        val installedSha1: String,
        val updateSha1: String
    ) : ApkValidationResult
}

/**
 * Checks updates from GitHub Releases CDN / REST API or custom HTTPS version.json,
 * downloads the APK strictly over HTTPS into cacheDir/updates/, verifies the archive
 * package ID and signing certificate compatibility, and installs it inside the app via
 * Android's PackageInstaller Session API (with ACTION_VIEW + FileProvider fallback).
 */
class AppUpdateClient(
    context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .retryOnConnectionFailure(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("miku_update_prefs", Context.MODE_PRIVATE)

    @Volatile
    private var activeInstallReceiver: BroadcastReceiver? = null

    val currentVersion: String
        get() = BuildConfig.VERSION_NAME

    val currentVersionLabel: String
        get() = "v${currentVersion.removePrefix("v").removePrefix("V")}"

    private val updatesDir: File
        get() = File(appContext.cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }

    private fun defaultGitHubFeedUrl(): String {
        val repo = BuildConfig.GITHUB_REPO.trim()
        if (repo.isBlank() || repo.startsWith("MY_")) return ""
        return normalizeSourceToFeedUrl(repo) ?: ""
    }

    fun loadFeedUrl(): String {
        val saved = prefs.getString(KEY_FEED_URL, null)?.trim()
        if (!saved.isNullOrBlank()) {
            normalizeSourceToFeedUrl(saved)?.let { return it }
        }
        return defaultGitHubFeedUrl()
    }

    fun saveFeedUrl(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return false
        val normalized = normalizeSourceToFeedUrl(trimmed) ?: return false
        prefs.edit().putString(KEY_FEED_URL, normalized).apply()
        return true
    }

    /**
     * Accepts:
     * - "owner/repo" -> "https://api.github.com/repos/owner/repo/releases/latest"
     * - "https://github.com/owner/repo" (with optional .git or /releases...) -> API latest URL
     * - Any valid https:// URL (including api.github.com or custom version.json)
     */
    fun normalizeSourceToFeedUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null

        if (REPO_SLUG_REGEX.matches(trimmed)) {
            return "https://api.github.com/repos/$trimmed/releases/latest"
        }

        if (!isValidHttpsUrl(trimmed)) return null

        return try {
            val uri = URI(trimmed)
            val host = uri.host?.lowercase().orEmpty()
            if (host == "github.com" || host == "www.github.com") {
                val segments = uri.path.orEmpty()
                    .trim('/')
                    .split('/')
                    .filter { it.isNotBlank() }
                if (segments.size >= 2) {
                    val owner = segments[0]
                    val repo = segments[1].removeSuffix(".git")
                    val candidate = "$owner/$repo"
                    if (REPO_SLUG_REGEX.matches(candidate)) {
                        return "https://api.github.com/repos/$candidate/releases/latest"
                    }
                }
                null
            } else {
                trimmed
            }
        } catch (_: Exception) {
            null
        }
    }

    fun isValidHttpsUrl(raw: String): Boolean {
        return try {
            val uri = URI(raw)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    private fun extractGitHubRepoSlug(feedUrl: String): String? {
        return try {
            val uri = URI(feedUrl)
            val host = uri.host?.lowercase().orEmpty()
            val segments = uri.path.orEmpty().trim('/').split('/').filter { it.isNotBlank() }
            when {
                host == "api.github.com" && segments.size >= 3 && segments[0] == "repos" -> {
                    val candidate = "${segments[1]}/${segments[2]}"
                    candidate.takeIf { REPO_SLUG_REGEX.matches(it) }
                }
                (host == "github.com" || host == "www.github.com") && segments.size >= 2 -> {
                    val candidate = "${segments[0]}/${segments[1].removeSuffix(".git")}"
                    candidate.takeIf { REPO_SLUG_REGEX.matches(it) }
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val feedUrl = loadFeedUrl()
        if (feedUrl.isBlank()) {
            return@withContext UpdateCheckResult.Unavailable(
                "Tap Source to set your GitHub repo (owner/repo)."
            )
        }
        if (!isValidHttpsUrl(feedUrl)) {
            return@withContext UpdateCheckResult.Unavailable("Update source must be a valid GitHub repo or https:// URL.")
        }

        val repoSlug = extractGitHubRepoSlug(feedUrl)
        if (repoSlug != null) {
            // 1. Check release asset version.json via GitHub CDN (no REST API rate limit)
            val cdnJsonUrl = "https://github.com/$repoSlug/releases/latest/download/version.json"
            val cdnResult = fetchJsonUpdate(cdnJsonUrl, isGitHubApi = false, repoSlugHint = repoSlug)
            if (cdnResult is UpdateCheckResult.UpdateAvailable || cdnResult is UpdateCheckResult.UpToDate) {
                return@withContext cdnResult
            }

            // 2. Fallback: GitHub Releases REST API discovers exact .apk asset URL regardless of filename
            val apiUrl = "https://api.github.com/repos/$repoSlug/releases/latest"
            val apiResult = fetchJsonUpdate(apiUrl, isGitHubApi = true, repoSlugHint = repoSlug)
            if (apiResult is UpdateCheckResult.UpdateAvailable || apiResult is UpdateCheckResult.UpToDate) {
                return@withContext apiResult
            }

            // 3. Final fallback: read latest tag from GitHub's /releases/latest redirect header
            val redirectResult = checkGitHubLatestRedirect(repoSlug)
            if (redirectResult != null) {
                return@withContext redirectResult
            }

            return@withContext UpdateCheckResult.Unavailable(
                "No GitHub release published yet (push to publish $currentVersionLabel)."
            )
        }

        fetchJsonUpdate(feedUrl, isGitHubApi = false, repoSlugHint = null)
    }

    private fun checkGitHubLatestRedirect(repoSlug: String): UpdateCheckResult? {
        return try {
            val noRedirectClient = httpClient.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
            val req = Request.Builder()
                .url("https://github.com/$repoSlug/releases/latest")
                .header("User-Agent", "MikuAI/$currentVersion")
                .header("Cache-Control", "no-cache")
                .head()
                .build()

            noRedirectClient.newCall(req).execute().use { response ->
                val location = response.header("Location")?.trim().orEmpty()
                if (location.isBlank() || !location.contains("/releases/tag/")) {
                    return null
                }
                val tag = location.substringAfter("/releases/tag/").substringBefore("?").substringBefore("#").trim()
                if (tag.isBlank()) return null

                val normalizedLatest = tag.removePrefix("v").removePrefix("V")
                // Direct APK asset URL matching build-apk.yml naming convention (no webpage redirect)
                val directApkUrl = "https://github.com/$repoSlug/releases/download/$tag/Miku-AI-$tag.apk"
                if (compareVersions(normalizedLatest, currentVersion) > 0) {
                    UpdateCheckResult.UpdateAvailable(
                        AppUpdateInfo(
                            currentVersion = currentVersion,
                            latestVersion = normalizedLatest,
                            downloadUrl = directApkUrl,
                            releaseNotes = "Ready to download and install right inside Miku AI."
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate(currentVersion)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchJsonUpdate(
        url: String,
        isGitHubApi: Boolean,
        repoSlugHint: String?
    ): UpdateCheckResult {
        return try {
            val requestBuilder = Request.Builder()
                .url(url)
                .header("Accept", if (isGitHubApi) "application/vnd.github+json" else "application/json")
                .header("User-Agent", "MikuAI/$currentVersion")
                .header("Cache-Control", "no-cache")
                .get()
            if (isGitHubApi) {
                requestBuilder.header("X-GitHub-Api-Version", "2022-11-28")
            }

            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return UpdateCheckResult.Unavailable(
                        if (response.code == 404) "No update file found yet (HTTP 404)."
                        else "Could not reach update source (HTTP ${response.code})."
                    )
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return UpdateCheckResult.Unavailable("Empty update response.")
                }

                val json = JSONObject(body)

                val rawLatest = when {
                    json.has("tag_name") -> json.optString("tag_name")
                    json.has("latest_version") -> json.optString("latest_version")
                    json.has("version") -> json.optString("version")
                    else -> ""
                }.trim()

                if (rawLatest.isBlank()) {
                    return UpdateCheckResult.Unavailable("Update response is missing a version number.")
                }

                val remoteVersionCode = json.optInt("version_code", 0)
                val normalizedLatest = rawLatest.removePrefix("v").removePrefix("V")
                val tag = if (rawLatest.startsWith("v", ignoreCase = true)) rawLatest else "v$normalizedLatest"
                val notes = when {
                    json.has("body") -> json.optString("body")
                    json.has("notes") -> json.optString("notes")
                    else -> ""
                }.trim()

                var downloadUrl = ""
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name").lowercase()
                        val assetUrl = asset.optString("browser_download_url").trim()
                        if (name.endsWith(".apk") && isValidHttpsUrl(assetUrl)) {
                            downloadUrl = assetUrl
                            break
                        }
                    }
                }
                if (downloadUrl.isBlank()) {
                    val candidate = when {
                        json.has("download_url") -> json.optString("download_url")
                        json.has("url") && !json.optString("url").contains("api.github.com/") -> json.optString("url")
                        repoSlugHint != null -> "https://github.com/$repoSlugHint/releases/download/$tag/Miku-AI-$tag.apk"
                        else -> ""
                    }.trim()
                    if (isValidHttpsUrl(candidate)) {
                        downloadUrl = candidate
                    }
                }

                val versionCmp = compareVersions(normalizedLatest, currentVersion)
                val isNewer = versionCmp > 0 ||
                    (versionCmp == 0 && remoteVersionCode > BuildConfig.VERSION_CODE)

                if (isNewer) {
                    if (downloadUrl.isBlank()) {
                        return UpdateCheckResult.Unavailable(
                            "Update v$normalizedLatest found, but no direct HTTPS APK URL was provided."
                        )
                    }
                    UpdateCheckResult.UpdateAvailable(
                        AppUpdateInfo(
                            currentVersion = currentVersion,
                            latestVersion = normalizedLatest,
                            downloadUrl = downloadUrl,
                            releaseNotes = notes
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate(currentVersion)
                }
            }
        } catch (e: Exception) {
            UpdateCheckResult.Unavailable(
                e.localizedMessage ?: "Unable to check for updates right now."
            )
        }
    }

    /**
     * Downloads the APK directly inside the app into cacheDir/updates/miku-update.apk
     * with live progress callbacks, strict HTTPS enforcement, canonical path check,
     * ZIP/APK magic-byte check, and PackageManager archive/signature verification.
     */
    suspend fun downloadApk(
        info: AppUpdateInfo,
        onProgress: (UpdateDownloadState.Downloading) -> Unit
    ): UpdateDownloadState = withContext(Dispatchers.IO) {
        val rawUrl = info.downloadUrl.trim()
        if (!isValidHttpsUrl(rawUrl)) {
            return@withContext UpdateDownloadState.Error("Update URL must use HTTPS.")
        }

        val dir = updatesDir
        val canonicalDir = dir.canonicalPath + File.separator
        val partFile = File(dir, "miku-update.apk.part")
        val targetFile = File(dir, "miku-update.apk")

        if (!partFile.canonicalPath.startsWith(canonicalDir) ||
            !targetFile.canonicalPath.startsWith(canonicalDir)
        ) {
            return@withContext UpdateDownloadState.Error("Invalid local update cache path.")
        }

        // Remove stale downloads before fetching the new release
        if (partFile.exists()) partFile.delete()
        if (targetFile.exists()) targetFile.delete()

        val downloadClient = httpClient.newBuilder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(false) // Refuse silent HTTPS -> HTTP downgrade
            .readTimeout(60, TimeUnit.SECONDS)
            .build()

        var lastDownloadError: Exception? = null
        for (attempt in 0 until 2) {
            if (attempt > 0) {
                if (partFile.exists()) partFile.delete()
                delay(700L)
            }
            try {
                val request = Request.Builder()
                    .url(rawUrl)
                    .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                    .header("User-Agent", "MikuAI/$currentVersion")
                    .header("Connection", "close")
                    .get()
                    .build()

                downloadClient.newCall(request).execute().use { response ->
                    if (!response.request.url.isHttps) {
                        return@withContext UpdateDownloadState.Error("Blocked insecure redirect during download.")
                    }
                    if (!response.isSuccessful) {
                        return@withContext UpdateDownloadState.Error(
                            if (response.code == 404) "APK file was not found in release ${info.latestLabel}."
                            else "Download failed (HTTP ${response.code})."
                        )
                    }

                    val contentType = response.header("Content-Type").orEmpty().lowercase()
                    if (contentType.contains("text/html")) {
                        return@withContext UpdateDownloadState.Error(
                            "Update link returned a webpage instead of an APK file."
                        )
                    }

                    val body = response.body ?: return@withContext UpdateDownloadState.Error("Empty APK download.")
                    val totalBytes = body.contentLength().coerceAtLeast(-1L)
                    var bytesRead = 0L
                    var lastEmitMs = 0L
                    val buffer = ByteArray(16 * 1024)

                    onProgress(UpdateDownloadState.Downloading(progress = 0f, bytesRead = 0L, totalBytes = totalBytes))

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                bytesRead += read

                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 100L || (totalBytes > 0 && bytesRead >= totalBytes)) {
                                    lastEmitMs = now
                                    val pct = if (totalBytes > 0) {
                                        (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        -1f
                                    }
                                    onProgress(
                                        UpdateDownloadState.Downloading(
                                            progress = pct,
                                            bytesRead = bytesRead,
                                            totalBytes = totalBytes
                                        )
                                    )
                                }
                            }
                            output.flush()
                        }
                    }

                    if (bytesRead < MIN_APK_BYTES || !hasZipMagicHeader(partFile)) {
                        partFile.delete()
                        return@withContext UpdateDownloadState.Error(
                            "Downloaded file is not a valid APK package."
                        )
                    }

                    when (val validation = inspectDownloadedApk(partFile)) {
                        ApkValidationResult.Valid -> {
                            if (!partFile.renameTo(targetFile)) {
                                partFile.copyTo(targetFile, overwrite = true)
                                partFile.delete()
                            }
                            return@withContext if (canRequestInstall()) {
                                UpdateDownloadState.ReadyToInstall(targetFile)
                            } else {
                                UpdateDownloadState.NeedsInstallPermission(targetFile)
                            }
                        }

                        is ApkValidationResult.SignatureMismatch -> {
                            if (!partFile.renameTo(targetFile)) {
                                partFile.copyTo(targetFile, overwrite = true)
                                partFile.delete()
                            }
                            return@withContext UpdateDownloadState.SignatureMismatch(
                                apkFile = targetFile,
                                installedSha1 = validation.installedSha1,
                                updateSha1 = validation.updateSha1
                            )
                        }

                        is ApkValidationResult.Invalid -> {
                            partFile.delete()
                            return@withContext UpdateDownloadState.Error(validation.message)
                        }
                    }
                }
            } catch (e: CancellationException) {
                partFile.delete()
                throw e
            } catch (e: Exception) {
                partFile.delete()
                lastDownloadError = e
            }
        }

        UpdateDownloadState.Error(
            lastDownloadError?.localizedMessage ?: "Unable to download the update APK."
        )
    }

    internal fun inspectDownloadedApk(apkFile: File): ApkValidationResult {
        if (!apkFile.exists()) return ApkValidationResult.Invalid("Downloaded APK file is missing.")
        val pm = appContext.packageManager
        val flags = signatureFlags()
        val archiveInfo = getArchiveInfoCompat(pm, apkFile.absolutePath, flags)
            ?: getArchiveInfoCompat(pm, apkFile.absolutePath, 0)
            ?: return ApkValidationResult.Invalid("Downloaded file could not be parsed as an Android APK.")

        if (archiveInfo.packageName != appContext.packageName) {
            return ApkValidationResult.Invalid(
                "Update APK package (${archiveInfo.packageName}) does not match Miku AI (${appContext.packageName})."
            )
        }

        val archiveCerts = extractCertificateDigests(archiveInfo)
        val installedInfo = getInstalledPackageInfoCompat(pm, appContext.packageName, flags)
        if (archiveCerts.isNotEmpty()) {
            val installedCerts = installedInfo?.let(::extractCertificateDigests).orEmpty()
            if (installedCerts.isNotEmpty() && archiveCerts.intersect(installedCerts).isEmpty()) {
                return ApkValidationResult.SignatureMismatch(
                    installedSha1 = installedInfo?.let(::extractCertificateSha1).orEmpty(),
                    updateSha1 = extractCertificateSha1(archiveInfo)
                )
            }
        }
        return ApkValidationResult.Valid
    }

    /**
     * Validates that [apkFile] is a valid Android APK matching Miku AI's package name
     * and checks signing certificate compatibility when available from PackageManager.
     */
    internal fun verifyDownloadedApk(apkFile: File): String? {
        return when (val result = inspectDownloadedApk(apkFile)) {
            ApkValidationResult.Valid -> null
            is ApkValidationResult.Invalid -> result.message
            is ApkValidationResult.SignatureMismatch ->
                "Update APK signature does not match the installed app (Installed ${result.installedSha1.ifBlank { "unknown" }}, Update ${result.updateSha1.ifBlank { "unknown" }})."
        }
    }

    /**
     * Installs [apkFile] using Android's official [PackageInstaller] session API so status and
     * errors are reported cleanly inside Miku AI, with automatic fallback to [createInstallIntent].
     */
    suspend fun installApk(
        context: Context,
        apkFile: File,
        onEvent: (InstallSessionEvent) -> Unit
    ) {
        val canonicalDir = updatesDir.canonicalPath + File.separator
        if (!apkFile.exists() || !apkFile.canonicalPath.startsWith(canonicalDir)) {
            onEvent(InstallSessionEvent.Failed("Downloaded APK file could not be found."))
            return
        }

        if (!canRequestInstall()) {
            onEvent(InstallSessionEvent.NeedsPermission(apkFile))
            return
        }

        val contextRef = WeakReference(context)
        unregisterActiveReceiver()

        try {
            val packageInstaller = appContext.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(appContext.packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    setInstallReason(PackageManager.INSTALL_REASON_USER)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }

            val sessionId = withContext(Dispatchers.IO) {
                var id = -1
                var session: PackageInstaller.Session? = null
                try {
                    id = packageInstaller.createSession(params)
                    session = packageInstaller.openSession(id)
                    apkFile.inputStream().use { input ->
                        session.openWrite("miku-update.apk", 0, apkFile.length()).use { out ->
                            input.copyTo(out)
                            session.fsync(out)
                        }
                    }
                    id to session
                } catch (e: Exception) {
                    try {
                        session?.abandon()
                    } catch (_: Exception) {
                    }
                    if (id != -1) {
                        try {
                            packageInstaller.abandonSession(id)
                        } catch (_: Exception) {
                        }
                    }
                    throw e
                }
            }.let { (id, session) ->
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(recvContext: Context, intent: Intent) {
                        val extraSessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
                        if (extraSessionId != -1 && extraSessionId != id) return

                        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                                val confirmIntent = IntentCompat.getParcelableExtra(
                                    intent,
                                    Intent.EXTRA_INTENT,
                                    Intent::class.java
                                )
                                if (confirmIntent != null && launchConfirmIntent(contextRef.get(), confirmIntent)) {
                                    onEvent(InstallSessionEvent.PendingUserAction(apkFile))
                                } else {
                                    unregisterReceiver(this)
                                    launchFallbackOrFail(contextRef.get(), apkFile, onEvent)
                                }
                            }

                            PackageInstaller.STATUS_SUCCESS -> {
                                unregisterReceiver(this)
                                apkFile.delete()
                                onEvent(InstallSessionEvent.Success)
                            }

                            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                                unregisterReceiver(this)
                                onEvent(InstallSessionEvent.Cancelled(apkFile))
                            }

                            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                                unregisterReceiver(this)
                                val pm = appContext.packageManager
                                val flags = signatureFlags()
                                val installedSha1 = getInstalledPackageInfoCompat(pm, appContext.packageName, flags)
                                    ?.let(::extractCertificateSha1).orEmpty()
                                val updateSha1 = getArchiveInfoCompat(pm, apkFile.absolutePath, flags)
                                    ?.let(::extractCertificateSha1).orEmpty()
                                onEvent(
                                    InstallSessionEvent.SignatureMismatch(
                                        apkFile = apkFile,
                                        installedSha1 = installedSha1,
                                        updateSha1 = updateSha1
                                    )
                                )
                            }

                            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                                unregisterReceiver(this)
                                onEvent(InstallSessionEvent.Failed("Not enough free storage space to install the update."))
                            }

                            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                                unregisterReceiver(this)
                                onEvent(InstallSessionEvent.Failed("This APK is not compatible with your Android device."))
                            }

                            else -> {
                                unregisterReceiver(this)
                                val statusMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                                onEvent(
                                    InstallSessionEvent.Failed(
                                        statusMsg.ifBlank { "Package installer failed (code $status)." }
                                    )
                                )
                            }
                        }
                    }
                }

                activeInstallReceiver = receiver
                val commitAction = installCommitAction()
                ContextCompat.registerReceiver(
                    appContext,
                    receiver,
                    IntentFilter(commitAction),
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )

                val commitIntent = Intent(commitAction).setPackage(appContext.packageName)
                val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val pendingIntent = PendingIntent.getBroadcast(appContext, id, commitIntent, pendingFlags)
                session.commit(pendingIntent.intentSender)
                session.close()
                id
            }
            // Keep lint quiet on sessionId
            if (sessionId < 0) {
                unregisterActiveReceiver()
                launchFallbackOrFail(contextRef.get(), apkFile, onEvent)
            }
        } catch (e: CancellationException) {
            unregisterActiveReceiver()
            throw e
        } catch (_: Exception) {
            unregisterActiveReceiver()
            launchFallbackOrFail(contextRef.get(), apkFile, onEvent)
        }
    }

    fun release() {
        unregisterActiveReceiver()
    }

    private fun installCommitAction(): String = "${appContext.packageName}.ACTION_INSTALL_COMMIT"

    private fun unregisterActiveReceiver() {
        activeInstallReceiver?.let { unregisterReceiver(it) }
    }

    private fun unregisterReceiver(receiver: BroadcastReceiver) {
        if (activeInstallReceiver === receiver) {
            activeInstallReceiver = null
        }
        try {
            appContext.unregisterReceiver(receiver)
        } catch (_: Exception) {
        }
    }

    private fun launchConfirmIntent(context: Context?, confirmIntent: Intent): Boolean {
        return try {
            val activity = context?.let(::findActivity)?.takeIf { !it.isFinishing && !it.isDestroyed }
            if (activity != null) {
                activity.startActivity(confirmIntent)
            } else {
                confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(confirmIntent)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun launchFallbackOrFail(
        context: Context?,
        apkFile: File,
        onEvent: (InstallSessionEvent) -> Unit
    ) {
        val intent = createInstallIntent(apkFile, fromActivity = findActivity(context) != null)
        if (intent == null) {
            onEvent(InstallSessionEvent.Failed("Downloaded APK file could not be verified."))
            return
        }
        try {
            val activity = context?.let(::findActivity)?.takeIf { !it.isFinishing && !it.isDestroyed }
            if (activity != null) {
                activity.startActivity(intent)
            } else {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(intent)
            }
            onEvent(InstallSessionEvent.FallbackLaunched(apkFile))
        } catch (e: Exception) {
            onEvent(
                InstallSessionEvent.Failed(
                    e.localizedMessage ?: "Unable to launch Android package installer."
                )
            )
        }
    }

    private fun findActivity(context: Context?): Activity? {
        var current = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return current as? Activity
    }

    private fun signatureFlags(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
    }

    private fun getArchiveInfoCompat(pm: PackageManager, path: String, flags: Int): PackageInfo? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(path, flags)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun getInstalledPackageInfoCompat(pm: PackageManager, pkg: String, flags: Int): PackageInfo? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, flags)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractRawCertificates(info: PackageInfo): List<ByteArray> {
        val out = mutableListOf<ByteArray>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            if (signingInfo != null) {
                signingInfo.apkContentsSigners?.forEach { out.add(it.toByteArray()) }
                signingInfo.signingCertificateHistory?.forEach { out.add(it.toByteArray()) }
            }
        }
        if (out.isEmpty()) {
            @Suppress("DEPRECATION")
            info.signatures?.forEach { out.add(it.toByteArray()) }
        }
        return out
    }

    private fun extractCertificateDigests(info: PackageInfo): Set<String> {
        val digest = MessageDigest.getInstance("SHA-256")
        return extractRawCertificates(info).mapTo(mutableSetOf()) { raw ->
            digest.digest(raw).joinToString("") { "%02x".format(it) }
        }
    }

    private fun extractCertificateSha1(info: PackageInfo): String {
        val firstCert = extractRawCertificates(info).firstOrNull() ?: return ""
        val digest = MessageDigest.getInstance("SHA-1").digest(firstCert)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    suspend fun saveApkToDownloads(apkFile: File, versionLabel: String): Result<String> = withContext(Dispatchers.IO) {
        val canonicalDir = updatesDir.canonicalPath + File.separator
        if (!apkFile.exists() || !apkFile.canonicalPath.startsWith(canonicalDir)) {
            return@withContext Result.failure(IllegalStateException("Downloaded APK file is missing."))
        }
        val cleanTag = versionLabel.trim().ifBlank { "latest" }
            .let { if (it.startsWith("v", ignoreCase = true)) it else "v$it" }
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        val fileName = "Miku-AI-$cleanTag.apk"

        return@withContext if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val resolver = appContext.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/MikuAI")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Could not create entry in Downloads."))
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        apkFile.inputStream().use { input -> input.copyTo(out) }
                    } ?: return@withContext Result.failure(IllegalStateException("Could not open Downloads stream."))
                    val doneValues = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    resolver.update(uri, doneValues, null, null)
                    Result.success("Downloads/MikuAI/$fileName")
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    Result.failure(e)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        } else {
            Result.failure(IllegalStateException("Use Share APK on Android 8 and older to save a copy."))
        }
    }

    fun createShareApkIntent(apkFile: File): Intent? {
        val canonicalDir = updatesDir.canonicalPath + File.separator
        if (!apkFile.exists() || !apkFile.canonicalPath.startsWith(canonicalDir)) {
            return null
        }
        val contentUri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            clipData = ClipData.newRawUri("", contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createUninstallSelfIntent(): Intent {
        return Intent(Intent.ACTION_DELETE, Uri.parse("package:${appContext.packageName}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createAppDetailsSettingsIntent(): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${appContext.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun createOpenDownloadsIntent(): Intent {
        return Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun hasZipMagicHeader(file: File): Boolean {
        return try {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                val count = input.read(header)
                count == 4 &&
                    header[0] == 0x50.toByte() && // 'P'
                    header[1] == 0x4B.toByte() && // 'K'
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }

    fun canRequestInstall(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createUnknownSourcesSettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createInstallIntent(apkFile: File, fromActivity: Boolean = false): Intent? {
        val canonicalDir = updatesDir.canonicalPath + File.separator
        if (!apkFile.exists() || !apkFile.canonicalPath.startsWith(canonicalDir)) {
            return null
        }
        val contentUri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            clipData = ClipData.newRawUri("", contentUri)
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            putExtra(Intent.EXTRA_RETURN_RESULT, true)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (!fromActivity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    /**
     * Compares dotted numeric versions like "10.14" vs "10.15" vs "11.0" vs "10.14.1".
     * Returns > 0 if [remote] is newer than [local].
     */
    fun compareVersions(remote: String, local: String): Int {
        val rParts = remote.removePrefix("v").removePrefix("V")
            .split(".")
            .map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val lParts = local.removePrefix("v").removePrefix("V")
            .split(".")
            .map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    companion object {
        private const val KEY_FEED_URL = "update_feed_url"
        private const val UPDATES_DIR_NAME = "updates"
        private const val MIN_APK_BYTES = 100_000L
        private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
    }
}
