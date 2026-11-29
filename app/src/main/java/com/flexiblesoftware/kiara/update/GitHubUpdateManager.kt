package com.flexiblesoftware.kiara.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.flexiblesoftware.kiara.BuildConfig
import com.flexiblesoftware.kiara.R
import com.flexiblesoftware.kiara.data.db.AuditLogEntity
import com.flexiblesoftware.kiara.data.db.DownloadRecordEntity
import com.flexiblesoftware.kiara.data.db.KiaraDatabase
import com.flexiblesoftware.kiara.security.DiagnosticLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

@Serializable
data class ReleaseMetadata(
    val versionName: String,
    val versionCode: Int,
    val mandatory: Boolean = true,
    val minSupportedVersionCode: Int = 1,
    val changelog: String = "",
    val apkAssetName: String = "",
    val sha256: String = "",
    val packageId: String = "com.flexiblesoftware.kiara",
    val signingCertSha256: String = "",
    val publishedAt: String = ""
)

data class AvailableUpdate(
    val metadata: ReleaseMetadata,
    val apkDownloadUrl: String,
    val releaseHtmlUrl: String
)

enum class UpdateStage { IDLE, CHECKING, UP_TO_DATE, UPDATE_AVAILABLE, DOWNLOADING, VERIFYING, READY_TO_INSTALL, ERROR }

data class UpdateUiState(
    val stage: UpdateStage = UpdateStage.IDLE,
    val availableUpdate: AvailableUpdate? = null,
    val progressPercent: Int = 0,
    val bytesDownloaded: Long = 0,
    val totalBytes: Long = 0,
    val speedBytesPerSec: Long = 0,
    val etaSeconds: Long = 0,
    val statusMessage: String = "Not checked yet",
    val downloadedApkFile: File? = null,
    val errorMessage: String? = null
)

class GitHubUpdateManager(
    private val context: Context,
    private val db: KiaraDatabase
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    @Volatile
    private var cancelRequested = false

    suspend fun checkForUpdates(owner: String, repo: String): Result<AvailableUpdate?> = withContext(Dispatchers.IO) {
        if (owner.isBlank() || repo.isBlank()) {
            _state.value = _state.value.copy(stage = UpdateStage.ERROR, errorMessage = "GitHub repository owner/name is not configured.")
            return@withContext Result.failure(IllegalArgumentException("Missing GitHub repo config"))
        }
        _state.value = _state.value.copy(stage = UpdateStage.CHECKING, statusMessage = "Checking GitHub Releases ($owner/$repo)...", errorMessage = null)

        runCatching {
            val apiUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "KIARA-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    _state.value = _state.value.copy(stage = UpdateStage.UP_TO_DATE, statusMessage = "No published GitHub Releases yet for $owner/$repo.")
                    return@runCatching null
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("GitHub API returned HTTP ${resp.code}")
                }
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                val tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty().removePrefix("v")
                val releaseBody = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val publishedAt = root["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val assets = root["assets"]?.jsonArray ?: return@runCatching null

                var apkUrl = ""
                var apkName = ""
                var metadataUrl = ""
                for (a in assets) {
                    val obj = a.jsonObject
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val dl = obj["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (name.endsWith(".apk", ignoreCase = true) && apkUrl.isBlank()) {
                        apkUrl = dl; apkName = name
                    } else if (name.equals("release-metadata.json", ignoreCase = true)) {
                        metadataUrl = dl
                    }
                }

                if (apkUrl.isBlank()) {
                    _state.value = _state.value.copy(stage = UpdateStage.UP_TO_DATE, statusMessage = "Latest release has no APK asset.")
                    return@runCatching null
                }

                val meta = if (metadataUrl.isNotBlank()) {
                    fetchMetadataJson(metadataUrl) ?: fallbackMetadata(tagName, releaseBody, apkName, publishedAt)
                } else {
                    fallbackMetadata(tagName, releaseBody, apkName, publishedAt)
                }

                if (meta.versionCode <= BuildConfig.VERSION_CODE) {
                    _state.value = _state.value.copy(
                        stage = UpdateStage.UP_TO_DATE,
                        statusMessage = "You are on the latest version (v${BuildConfig.VERSION_NAME}).",
                        availableUpdate = null
                    )
                    return@runCatching null
                }

                val update = AvailableUpdate(meta, apkUrl, htmlUrl)
                _state.value = _state.value.copy(
                    stage = UpdateStage.UPDATE_AVAILABLE,
                    availableUpdate = update,
                    statusMessage = "New ${if (meta.mandatory) "mandatory" else "optional"} release v${meta.versionName} available."
                )
                DiagnosticLogger.info("UpdateManager", "Detected release v${meta.versionName} (code=${meta.versionCode}, mandatory=${meta.mandatory}).")
                update
            }
        }.onFailure { err ->
            DiagnosticLogger.error("UpdateManager", "Update check failed: ${err.message}")
            _state.value = _state.value.copy(
                stage = UpdateStage.ERROR,
                errorMessage = "Could not check updates: ${err.message}"
            )
        }
    }

    private fun fetchMetadataJson(url: String): ReleaseMetadata? = runCatching {
        val req = Request.Builder().url(url).header("User-Agent", "KIARA-Android/${BuildConfig.VERSION_NAME}").get().build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return@runCatching null
            json.decodeFromString<ReleaseMetadata>(r.body?.string().orEmpty())
        }
    }.getOrNull()

    private fun fallbackMetadata(tag: String, body: String, apkName: String, publishedAt: String): ReleaseMetadata {
        val parts = tag.split(".")
        val inferredCode = (parts.getOrNull(0)?.toIntOrNull() ?: 1) * 10000 +
            (parts.getOrNull(1)?.toIntOrNull() ?: 0) * 100 +
            (parts.getOrNull(2)?.toIntOrNull() ?: 0)
        return ReleaseMetadata(
            versionName = tag.ifBlank { "1.0.1" },
            versionCode = inferredCode.coerceAtLeast(BuildConfig.VERSION_CODE),
            mandatory = true,
            changelog = body.ifBlank { "New KIARA release published on GitHub." },
            apkAssetName = apkName,
            publishedAt = publishedAt
        )
    }

    suspend fun downloadAndVerifyUpdate(): Result<File> = withContext(Dispatchers.IO) {
        val update = _state.value.availableUpdate
            ?: return@withContext Result.failure(IllegalStateException("No available update to download."))
        cancelRequested = false
        val dir = File(context.filesDir, "updates").apply { mkdirs() }
        val fileName = update.metadata.apkAssetName.ifBlank { "kiara-v${update.metadata.versionName}.apk" }
        val targetFile = File(dir, fileName)
        val partFile = File(dir, "$fileName.part")

        _state.value = _state.value.copy(
            stage = UpdateStage.DOWNLOADING,
            progressPercent = 0,
            statusMessage = "Downloading $fileName...",
            errorMessage = null
        )

        runCatching {
            val req = Request.Builder().url(update.apkDownloadUrl).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("Download HTTP ${resp.code}")
                val body = resp.body ?: throw IllegalStateException("Empty APK stream")
                val total = body.contentLength()
                val startTime = System.currentTimeMillis()
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buf = ByteArray(16384)
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            if (cancelRequested) {
                                partFile.delete()
                                throw InterruptedException("Download cancelled by user.")
                            }
                            output.write(buf, 0, read)
                            downloaded += read
                            val elapsedSec = ((System.currentTimeMillis() - startTime) / 1000.0).coerceAtLeast(0.2)
                            val speed = (downloaded / elapsedSec).toLong()
                            val pct = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
                            val eta = if (total > 0 && speed > 0) ((total - downloaded) / speed).coerceAtLeast(0) else 0L
                            _state.value = _state.value.copy(
                                progressPercent = pct,
                                bytesDownloaded = downloaded,
                                totalBytes = total,
                                speedBytesPerSec = speed,
                                etaSeconds = eta,
                                statusMessage = "Downloading $pct%"
                            )
                        }
                    }
                }
            }

            if (targetFile.exists()) targetFile.delete()
            partFile.renameTo(targetFile)

            _state.value = _state.value.copy(stage = UpdateStage.VERIFYING, statusMessage = "Verifying SHA-256, package ID & signing certificate...")
            val actualSha = ApkSecurityVerifier.computeFileSha256(targetFile)
            val verification = if (update.metadata.sha256.isNotBlank()) {
                ApkSecurityVerifier.verifyApkFile(
                    context = context,
                    apkFile = targetFile,
                    expectedSha256 = update.metadata.sha256,
                    expectedSigningCertSha256 = update.metadata.signingCertSha256.ifBlank { null },
                    installedVersionCode = BuildConfig.VERSION_CODE
                )
            } else {
                ApkVerificationResult.Rejected("Release metadata is missing trusted SHA-256 checksum. Installation blocked for security.")
            }

            when (verification) {
                is ApkVerificationResult.Rejected -> {
                    targetFile.delete()
                    db.automationDao().insertDownload(
                        DownloadRecordEntity(
                            versionName = update.metadata.versionName,
                            fileName = fileName,
                            sha256 = actualSha,
                            status = "REJECTED: ${verification.reason}",
                            bytesDownloaded = targetFile.length()
                        )
                    )
                    throw SecurityException(verification.reason)
                }
                ApkVerificationResult.Verified -> {
                    db.automationDao().insertDownload(
                        DownloadRecordEntity(
                            versionName = update.metadata.versionName,
                            fileName = fileName,
                            sha256 = actualSha,
                            status = "VERIFIED",
                            bytesDownloaded = targetFile.length()
                        )
                    )
                    db.automationDao().insertAuditLog(
                        AuditLogEntity(source = "UPDATE", action = "Verified v${update.metadata.versionName}", status = "SUCCESS", details = "SHA-256=$actualSha")
                    )
                    _state.value = _state.value.copy(
                        stage = UpdateStage.READY_TO_INSTALL,
                        progressPercent = 100,
                        downloadedApkFile = targetFile,
                        statusMessage = "APK verified. Tap Install to launch Android Package Installer."
                    )
                    targetFile
                }
            }
        }.onFailure { err ->
            partFile.delete()
            DiagnosticLogger.error("UpdateManager", "Download/verify failed: ${err.message}")
            _state.value = _state.value.copy(
                stage = UpdateStage.ERROR,
                errorMessage = err.message ?: "Download or verification failed."
            )
        }
    }

    fun cancelDownload() {
        cancelRequested = true
    }

    fun launchAndroidInstaller(apkFile: File): Result<Unit> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            throw IllegalStateException("Enable 'Allow from this source' for KIARA in Android Settings, then tap Install again.")
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        DiagnosticLogger.info("UpdateManager", "Handed off verified APK to Android Package Installer.")
    }

    fun clearObsoleteApks(): Int {
        val dir = File(context.filesDir, "updates")
        if (!dir.exists()) return 0
        var count = 0
        dir.listFiles()?.forEach { f ->
            if (f.delete()) count++
        }
        return count
    }

    fun dismissOptionalUpdate() {
        val current = _state.value.availableUpdate
        if (current != null && !current.metadata.mandatory) {
            _state.value = _state.value.copy(stage = UpdateStage.IDLE, availableUpdate = null)
        }
    }
}

class UpdateDownloadService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val chId = "kiara_update_download"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(chId, "KIARA Update Downloads", NotificationManager.IMPORTANCE_LOW))
        }
        val notif = NotificationCompat.Builder(this, chId)
            .setSmallIcon(R.drawable.ic_kiara_notification)
            .setContentTitle("KIARA Update Manager")
            .setContentText("Downloading verified update package...")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(4002, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(4002, notif)
        }
        return START_NOT_STICKY
    }
}
