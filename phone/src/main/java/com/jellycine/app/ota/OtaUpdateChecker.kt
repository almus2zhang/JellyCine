package com.jellycine.app.ota

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.jellycine.app.BuildConfig
import com.jellycine.shared.preferences.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * OTA update checker — fetches version.json from remote server,
 * compares with current BuildConfig version, and handles APK download & install.
 */
class OtaUpdateChecker(private val context: Context) {

    companion object {
        private const val UPDATE_URL =
            "https://chat.a66.nasnas.site/web/jellycine-ota/version.json"
        private const val OTA_DIR = "ota_updates"

        fun apkFileName(versionCode: Int?, fallbackUrl: String): String {
            return if (versionCode != null && versionCode > 0) {
                "jellycine-ota-v$versionCode.apk"
            } else {
                fallbackUrl.substringAfterLast("/").ifBlank { "jellycine-ota.apk" }
            }
        }
    }

    @Serializable
    data class OtaVersionInfo(
        @SerialName("versionCode") val versionCode: Int,
        @SerialName("versionName") val versionName: String,
        @SerialName("apkUrl") val apkUrl: String,
        @SerialName("changelog") val changelog: String = "",
        @SerialName("minVersionCode") val minVersionCode: Int = 1,
        @SerialName("forceUpdate") val forceUpdate: Boolean = false
    )

    sealed class UpdateStatus {
        data object NoUpdate : UpdateStatus()
        data class UpdateAvailable(
            val info: OtaVersionInfo,
            val isIgnored: Boolean = false
        ) : UpdateStatus()
        data class Downloading(val progress: Int) : UpdateStatus()
        data class ReadyToInstall(val apkFile: File) : UpdateStatus()
        data class Error(val message: String) : UpdateStatus()
    }

    private val json = Json { ignoreUnknownKeys = true }

    private val httpClient: OkHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    fun getCachedApkIfReady(versionCode: Int): File? {
        val otaDir = File(context.cacheDir, OTA_DIR)
        if (!otaDir.exists()) return null
        val file = File(otaDir, apkFileName(versionCode, ""))
        return file.takeIf { it.exists() && it.isFile && it.length() > 0L }
    }

    /**
     * Checks for update by fetching version.json from server.
     * @param checkIgnored If true, returns [UpdateStatus.NoUpdate] when the available version is <= [ignoredVersionCode].
     * @param ignoredVersionCode The version code that the user previously chose to ignore.
     * Returns [UpdateStatus.UpdateAvailable] if new version exists,
     * [UpdateStatus.NoUpdate] if current version is latest or ignored (when [checkIgnored] is true).
     */
    suspend fun checkForUpdate(
        checkIgnored: Boolean = false,
        ignoredVersionCode: Int = 0
    ): UpdateStatus = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(UPDATE_URL)
                .addHeader("Cache-Control", "no-cache")
                .build()
            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                return@withContext UpdateStatus.Error("HTTP ${response.code}")
            }
            val body = response.body.string()

            val versionInfo = json.decodeFromString<OtaVersionInfo>(body)
            if (versionInfo.versionCode > BuildConfig.VERSION_CODE) {
                val isIgnored = versionInfo.versionCode <= ignoredVersionCode
                if (checkIgnored && isIgnored) {
                    UpdateStatus.NoUpdate
                } else {
                    UpdateStatus.UpdateAvailable(versionInfo, isIgnored = isIgnored)
                }
            } else {
                UpdateStatus.NoUpdate
            }
        } catch (e: Exception) {
            UpdateStatus.Error(e.message ?: "Unknown error")
        }
    }

    /**
     * Downloads the APK from the given URL into cache/ota_updates/.
     * Writes to a .part temp file first and renames on completion.
     * Calls [onProgress] with download percentage (0-100).
     * Returns the downloaded [File] on success.
     */
    suspend fun downloadApk(
        url: String,
        versionCode: Int? = null,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val otaDir = File(context.cacheDir, OTA_DIR).apply {
                if (!exists()) mkdirs()
            }
            val fileName = apkFileName(versionCode, url)
            val outputFile = File(otaDir, fileName)
            if (outputFile.exists() && outputFile.length() > 0L) {
                withContext(Dispatchers.Main) { onProgress(100) }
                return@withContext Result.success(outputFile)
            }

            // Clean old downloads
            otaDir.listFiles()?.forEach { file ->
                if (file.name != fileName) {
                    file.delete()
                }
            }

            val partFile = File(otaDir, "$fileName.part")
            val request = Request.Builder().url(url).build()
            val response = downloadClient.newCall(request).execute()
            if (!response.isSuccessful) {
                return@withContext Result.failure(Exception("HTTP ${response.code}"))
            }

            val responseBody = response.body
            val totalBytes = responseBody.contentLength()
            var downloadedBytes = 0L
            var lastReportedProgress = -1

            responseBody.byteStream().use { input ->
                partFile.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        downloadedBytes += bytesRead
                        if (totalBytes > 0) {
                            val progress = ((downloadedBytes * 100) / totalBytes).toInt()
                            if (progress != lastReportedProgress) {
                                lastReportedProgress = progress
                                withContext(Dispatchers.Main) {
                                    onProgress(progress)
                                }
                            }
                        }
                    }
                }
            }

            if (outputFile.exists()) {
                outputFile.delete()
            }
            if (!partFile.renameTo(outputFile)) {
                partFile.copyTo(outputFile, overwrite = true)
                partFile.delete()
            }

            Result.success(outputFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Triggers APK installation via FileProvider + ACTION_VIEW intent.
     * On Android 8.0+, checks for install-from-unknown-sources permission first.
     */
    fun installApk(apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!context.packageManager.canRequestPackageInstalls()) {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return
            }
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
    }
}

data class OtaManagerState(
    val status: OtaUpdateChecker.UpdateStatus = OtaUpdateChecker.UpdateStatus.NoUpdate,
    val versionInfo: OtaUpdateChecker.OtaVersionInfo? = null,
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Int = 0
)

object OtaUpdateManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(OtaManagerState())
    val state: StateFlow<OtaManagerState> = _state.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var hasCheckedThisSession = false

    fun checkAndSilentDownload(
        context: Context,
        forceCheck: Boolean = false,
        initialDelayMs: Long = 0L
    ) {
        val current = _state.value
        if (!forceCheck && hasCheckedThisSession && (
                current.isChecking ||
                current.isDownloading ||
                current.status is OtaUpdateChecker.UpdateStatus.ReadyToInstall
            )
        ) {
            return
        }
        if (checkJob?.isActive == true) return

        val appContext = context.applicationContext
        hasCheckedThisSession = true
        checkJob = scope.launch {
            if (initialDelayMs > 0L) {
                delay(initialDelayMs)
            }
            _state.update { it.copy(isChecking = true) }

            val checker = OtaUpdateChecker(appContext)
            val ignoredVersion = Preferences(appContext).getIgnoredOtaVersion()
            val result = checker.checkForUpdate(
                checkIgnored = !forceCheck,
                ignoredVersionCode = ignoredVersion
            )

            when (result) {
                is OtaUpdateChecker.UpdateStatus.UpdateAvailable -> {
                    val cached = checker.getCachedApkIfReady(result.info.versionCode)
                    if (cached != null) {
                        _state.update {
                            it.copy(
                                isChecking = false,
                                isDownloading = false,
                                downloadProgress = 100,
                                versionInfo = result.info,
                                status = OtaUpdateChecker.UpdateStatus.ReadyToInstall(cached)
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                isChecking = false,
                                versionInfo = result.info,
                                status = result
                            )
                        }
                        if (!result.isIgnored || forceCheck) {
                            startDownload(appContext, result.info, silent = !forceCheck)
                        }
                    }
                }

                is OtaUpdateChecker.UpdateStatus.NoUpdate -> {
                    _state.update {
                        it.copy(
                            isChecking = false,
                            isDownloading = false,
                            versionInfo = null,
                            status = OtaUpdateChecker.UpdateStatus.NoUpdate
                        )
                    }
                }

                is OtaUpdateChecker.UpdateStatus.Error -> {
                    _state.update { state ->
                        if (forceCheck) {
                            state.copy(isChecking = false, status = result)
                        } else {
                            state.copy(isChecking = false)
                        }
                    }
                }

                else -> {
                    _state.update { it.copy(isChecking = false) }
                }
            }
        }
    }

    fun startDownload(
        context: Context,
        info: OtaUpdateChecker.OtaVersionInfo,
        silent: Boolean = false
    ) {
        if (downloadJob?.isActive == true) return
        val appContext = context.applicationContext
        downloadJob = scope.launch {
            _state.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = 0,
                    versionInfo = info
                )
            }
            val result = OtaUpdateChecker(appContext).downloadApk(
                url = info.apkUrl,
                versionCode = info.versionCode
            ) { progress ->
                _state.update { it.copy(downloadProgress = progress) }
            }
            result.fold(
                onSuccess = { apkFile ->
                    _state.update {
                        it.copy(
                            isDownloading = false,
                            downloadProgress = 100,
                            versionInfo = info,
                            status = OtaUpdateChecker.UpdateStatus.ReadyToInstall(apkFile)
                        )
                    }
                },
                onFailure = { error ->
                    _state.update { state ->
                        if (silent) {
                            state.copy(
                                isDownloading = false,
                                status = OtaUpdateChecker.UpdateStatus.UpdateAvailable(info)
                            )
                        } else {
                            state.copy(
                                isDownloading = false,
                                status = OtaUpdateChecker.UpdateStatus.Error(
                                    error.message ?: "Download failed"
                                )
                            )
                        }
                    }
                }
            )
        }
    }

    fun ignoreVersion(context: Context, versionCode: Int) {
        Preferences(context.applicationContext).setIgnoredOtaVersion(versionCode)
        _state.update { it.copy(status = OtaUpdateChecker.UpdateStatus.NoUpdate) }
    }

    fun unignoreVersion(context: Context) {
        Preferences(context.applicationContext).clearIgnoredOtaVersion()
        _state.update { state ->
            val updated = (state.status as? OtaUpdateChecker.UpdateStatus.UpdateAvailable)
                ?.copy(isIgnored = false)
                ?: OtaUpdateChecker.UpdateStatus.NoUpdate
            state.copy(status = updated)
        }
    }

    fun dismissInstall() {
        _state.update { it.copy(status = OtaUpdateChecker.UpdateStatus.NoUpdate) }
    }
}
