package com.jellycine.app.backup

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import com.jellycine.app.backup.oneyes.OneYesClient
import com.jellycine.app.BuildConfig
import com.jellycine.data.preferences.DownloadPreferences
import com.jellycine.data.preferences.NetworkPreferences
import com.jellycine.data.repository.AuthRepository
import com.jellycine.data.repository.AuthRepositoryProvider
import com.jellycine.data.security.SecureSessionStore
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.shared.preferences.Preferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class BackupEnvelope(
    val magic: String = MAGIC,
    val version: Int = 1,
    val isEncrypted: Boolean,
    val createdAt: Long = System.currentTimeMillis(),
    val appVersionName: String = "",
    val appVersionCode: Int = 0,
    val serverCount: Int = 0,
    val salt: String? = null,
    val iv: String? = null,
    val data: String
) {
    companion object {
        const val MAGIC = "JELLYCINE_CONFIG_BACKUP"
    }
}

@Serializable
data class ConfigBackupPayload(
    val createdAt: Long = System.currentTimeMillis(),
    val appVersionName: String = "",
    val appVersionCode: Int = 0,
    val servers: List<AuthRepository.SavedServer> = emptyList(),
    val activeServerId: String? = null,
    val tokens: Map<String, String> = emptyMap(),
    val credentials: Map<String, CredentialBackup> = emptyMap(),
    val playerPreferences: Map<String, String> = emptyMap(),
    val interfacePreferences: Map<String, String> = emptyMap(),
    val networkPreferences: Map<String, String> = emptyMap(),
    val downloadPreferences: Map<String, String> = emptyMap(),
    val seerrPreferences: Map<String, String> = emptyMap()
)

@Serializable
data class CredentialBackup(
    val username: String,
    val password: String
)

data class BackupEnvelopeInfo(
    val isEncrypted: Boolean,
    val createdAt: Long,
    val appVersionName: String,
    val serverCount: Int
)

data class BackupPreview(
    val createdAt: Long,
    val appVersionName: String,
    val serverCount: Int,
    val hasCredentials: Boolean,
    val payload: ConfigBackupPayload
)

enum class ServerComparisonStatus {
    CLOUD_ONLY,
    DIFFERENT,
    IDENTICAL
}

data class ServerComparisonItem(
    val server: AuthRepository.SavedServer,
    val token: String?,
    val credential: CredentialBackup?,
    val status: ServerComparisonStatus,
    val localServer: AuthRepository.SavedServer? = null,
    val diffDetails: List<String> = emptyList()
)

data class PreferenceComparisonItem(
    val key: String,
    val title: String,
    val cloudCount: Int,
    val localCount: Int,
    val hasDiff: Boolean,
    val diffSummary: String
)

data class ConfigComparisonData(
    val remotePayload: ConfigBackupPayload,
    val localPayload: ConfigBackupPayload,
    val remoteVersion: Int,
    val serverItems: List<ServerComparisonItem>,
    val localOnlyServers: List<AuthRepository.SavedServer>,
    val preferenceItems: List<PreferenceComparisonItem>
)

data class SelectiveApplyResult(
    val serverCount: Int,
    val preferenceCount: Int
)

class ConfigBackupManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val authRepository = AuthRepositoryProvider.getInstance(appContext)
    private val secureSessionStore = SecureSessionStore(appContext)
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    suspend fun getLocalConfigPayload(
        includeCredentials: Boolean = true
    ): ConfigBackupPayload = withContext(Dispatchers.IO) {
        val savedServers = authRepository.getSavedServers().first()
        val activeServerId = authRepository.getActiveServerId().first()

        val tokens = mutableMapOf<String, String>()
        val credentials = mutableMapOf<String, CredentialBackup>()

        if (includeCredentials) {
            savedServers.forEach { server ->
                val token = secureSessionStore.getToken(server.id)
                if (!token.isNullOrBlank()) {
                    tokens[server.id] = token
                }
                val cred = secureSessionStore.getCredentials(server.id)
                    ?: server.sourceUrl?.let { secureSessionStore.getCredentials(it) }
                if (cred != null) {
                    credentials[server.id] = CredentialBackup(cred.first, cred.second)
                }
            }
        }

        val playerPrefs = appContext.getSharedPreferences("jellycine_player_prefs", Context.MODE_PRIVATE)
        val interfacePrefs = appContext.getSharedPreferences("jellycine_download_prefs", Context.MODE_PRIVATE)
        val networkPrefs = appContext.getSharedPreferences("network_preferences", Context.MODE_PRIVATE)
        val downloadPrefs = appContext.getSharedPreferences("download_preferences", Context.MODE_PRIVATE)
        val seerrPrefs = appContext.getSharedPreferences("seerr_prefs", Context.MODE_PRIVATE)

        ConfigBackupPayload(
            createdAt = System.currentTimeMillis(),
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            servers = savedServers,
            activeServerId = activeServerId,
            tokens = tokens,
            credentials = credentials,
            playerPreferences = dumpPreferences(playerPrefs),
            interfacePreferences = dumpPreferences(interfacePrefs),
            networkPreferences = dumpPreferences(networkPrefs),
            downloadPreferences = dumpPreferences(downloadPrefs),
            seerrPreferences = dumpPreferences(seerrPrefs)
        )
    }

    suspend fun exportConfig(
        password: String?,
        includeCredentials: Boolean = true
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val payload = getLocalConfigPayload(includeCredentials)
            val payloadJson = json.encodeToString(payload)

            val envelope = if (!password.isNullOrBlank()) {
                val (ciphertext, salt, iv) = encryptAesGcm(payloadJson, password)
                BackupEnvelope(
                    isEncrypted = true,
                    createdAt = payload.createdAt,
                    appVersionName = payload.appVersionName,
                    appVersionCode = payload.appVersionCode,
                    serverCount = payload.servers.size,
                    salt = salt,
                    iv = iv,
                    data = ciphertext
                )
            } else {
                BackupEnvelope(
                    isEncrypted = false,
                    createdAt = payload.createdAt,
                    appVersionName = payload.appVersionName,
                    appVersionCode = payload.appVersionCode,
                    serverCount = payload.servers.size,
                    data = payloadJson
                )
            }

            Result.success(json.encodeToString(envelope))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun inspectBackup(jsonString: String): Result<BackupEnvelopeInfo> {
        return try {
            val trimmed = jsonString.trim()
            val envelope = json.decodeFromString<BackupEnvelope>(trimmed)
            if (envelope.magic != BackupEnvelope.MAGIC) {
                return Result.failure(IllegalArgumentException("不是有效的 JellyCine 备份文件"))
            }
            Result.success(
                BackupEnvelopeInfo(
                    isEncrypted = envelope.isEncrypted,
                    createdAt = envelope.createdAt,
                    appVersionName = envelope.appVersionName,
                    serverCount = envelope.serverCount
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("解析备份文件结构失败: ${e.message}", e))
        }
    }

    suspend fun parseAndVerify(
        jsonString: String,
        password: String? = null
    ): Result<BackupPreview> = withContext(Dispatchers.Default) {
        try {
            val envelope = json.decodeFromString<BackupEnvelope>(jsonString.trim())
            if (envelope.magic != BackupEnvelope.MAGIC) {
                return@withContext Result.failure(IllegalArgumentException("不是有效的 JellyCine 备份文件"))
            }

            val rawPayloadJson = if (envelope.isEncrypted) {
                if (password.isNullOrBlank()) {
                    return@withContext Result.failure(PasswordRequiredException())
                }
                val salt = envelope.salt ?: return@withContext Result.failure(IllegalArgumentException("备份文件缺少盐值信息"))
                val iv = envelope.iv ?: return@withContext Result.failure(IllegalArgumentException("备份文件缺少 IV 向量"))
                decryptAesGcm(envelope.data, password, salt, iv)
            } else {
                envelope.data
            }

            val payload = json.decodeFromString<ConfigBackupPayload>(rawPayloadJson)
            Result.success(
                BackupPreview(
                    createdAt = payload.createdAt,
                    appVersionName = payload.appVersionName,
                    serverCount = payload.servers.size,
                    hasCredentials = payload.tokens.isNotEmpty() || payload.credentials.isNotEmpty(),
                    payload = payload
                )
            )
        } catch (e: PasswordRequiredException) {
            Result.failure(e)
        } catch (e: javax.crypto.AEADBadTagException) {
            Result.failure(DecryptionFailedException("解密失败：密码不正确或备份已损坏"))
        } catch (e: Exception) {
            val msg = e.message ?: "未知解析错误"
            if (msg.contains("tag", ignoreCase = true) || msg.contains("cipher", ignoreCase = true)) {
                Result.failure(DecryptionFailedException("解密失败：密码不正确"))
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun applyBackup(payload: ConfigBackupPayload): Result<Int> = withContext(Dispatchers.IO) {
        try {
            // 1. Restore SharedPreferences
            val playerPrefs = appContext.getSharedPreferences("jellycine_player_prefs", Context.MODE_PRIVATE)
            val interfacePrefs = appContext.getSharedPreferences("jellycine_download_prefs", Context.MODE_PRIVATE)
            val networkPrefs = appContext.getSharedPreferences("network_preferences", Context.MODE_PRIVATE)
            val downloadPrefs = appContext.getSharedPreferences("download_preferences", Context.MODE_PRIVATE)
            val seerrPrefs = appContext.getSharedPreferences("seerr_prefs", Context.MODE_PRIVATE)

            restorePreferences(playerPrefs, payload.playerPreferences)
            restorePreferences(interfacePrefs, payload.interfacePreferences)
            restorePreferences(networkPrefs, payload.networkPreferences)
            restorePreferences(downloadPrefs, payload.downloadPreferences)
            restorePreferences(seerrPrefs, payload.seerrPreferences)

            // 2. Restore tokens & credentials
            payload.tokens.forEach { (serverId, token) ->
                if (serverId.isNotBlank() && token.isNotBlank()) {
                    secureSessionStore.putToken(serverId, token)
                }
            }
            payload.credentials.forEach { (key, cred) ->
                if (key.isNotBlank() && cred.username.isNotBlank()) {
                    secureSessionStore.saveCredentials(key, cred.username, cred.password)
                }
            }

            // 3. Restore saved servers & active server
            if (payload.servers.isNotEmpty()) {
                authRepository.importSavedServers(
                    newServers = payload.servers,
                    preferredActiveServerId = payload.activeServerId
                ).getOrThrow()
            }

            Result.success(payload.servers.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    data class OneYesSyncResult(
        val version: Int,
        val serverCount: Int,
        val isFirstUpload: Boolean,
        val message: String
    )

    fun compareWithRemote(
        remotePayload: ConfigBackupPayload,
        localPayload: ConfigBackupPayload,
        remoteVersion: Int
    ): ConfigComparisonData {
        val localServerMap = localPayload.servers.associateBy { it.id }
        val serverItems = remotePayload.servers.map { rs ->
            val ls = localServerMap[rs.id]
                ?: localPayload.servers.firstOrNull {
                    (it.serverUrl.isNotBlank() && it.serverUrl == rs.serverUrl && it.username == rs.username) ||
                    (!it.sourceUrl.isNullOrBlank() && it.sourceUrl == rs.sourceUrl && it.username == rs.username)
                }
            if (ls == null) {
                ServerComparisonItem(
                    server = rs,
                    token = remotePayload.tokens[rs.id],
                    credential = remotePayload.credentials[rs.id],
                    status = ServerComparisonStatus.CLOUD_ONLY
                )
            } else {
                val diffs = mutableListOf<String>()
                if (rs.displayName != ls.displayName) {
                    diffs.add("名称: \"${ls.displayName}\" -> \"${rs.displayName}\"")
                }
                if (rs.serverUrl != ls.serverUrl) {
                    diffs.add("地址: \"${ls.serverUrl}\" -> \"${rs.serverUrl}\"")
                }
                if (rs.username != ls.username) {
                    diffs.add("账号: \"${ls.username}\" -> \"${rs.username}\"")
                }
                val remoteToken = remotePayload.tokens[rs.id]
                val localToken = localPayload.tokens[ls.id]
                if (!remoteToken.isNullOrBlank() && remoteToken != localToken) {
                    diffs.add("登录令牌与本地不一致 (云端包含新令牌)")
                }
                if (diffs.isNotEmpty()) {
                    ServerComparisonItem(
                        server = rs,
                        token = remotePayload.tokens[rs.id],
                        credential = remotePayload.credentials[rs.id],
                        status = ServerComparisonStatus.DIFFERENT,
                        localServer = ls,
                        diffDetails = diffs
                    )
                } else {
                    ServerComparisonItem(
                        server = rs,
                        token = remotePayload.tokens[rs.id],
                        credential = remotePayload.credentials[rs.id],
                        status = ServerComparisonStatus.IDENTICAL,
                        localServer = ls
                    )
                }
            }
        }

        val remoteServerIds = remotePayload.servers.map { it.id }.toSet()
        val localOnlyServers = localPayload.servers.filter { it.id !in remoteServerIds }

        fun comparePrefs(
            key: String,
            title: String,
            remote: Map<String, String>,
            local: Map<String, String>
        ): PreferenceComparisonItem {
            val cloudCount = remote.size
            val localCount = local.size
            val diffKeys = remote.filter { (k, v) -> local[k] != v }.keys
            val hasDiff = diffKeys.isNotEmpty() || (cloudCount > 0 && cloudCount != localCount)
            val summary = when {
                cloudCount == 0 -> "云端未配置此模块"
                !hasDiff -> "与本地完全一致 (共 $cloudCount 项)"
                else -> "云端 $cloudCount 项，本地 $localCount 项 (${diffKeys.size} 项配置差异)"
            }
            return PreferenceComparisonItem(
                key = key,
                title = title,
                cloudCount = cloudCount,
                localCount = localCount,
                hasDiff = hasDiff,
                diffSummary = summary
            )
        }

        val preferenceItems = listOf(
            comparePrefs("player", "播放器偏好设置", remotePayload.playerPreferences, localPayload.playerPreferences),
            comparePrefs("network", "网络与缓存偏好", remotePayload.networkPreferences, localPayload.networkPreferences),
            comparePrefs("interface", "界面与外观偏好", remotePayload.interfacePreferences, localPayload.interfacePreferences),
            comparePrefs("download", "下载与存储偏好", remotePayload.downloadPreferences, localPayload.downloadPreferences),
            comparePrefs("seerr", "Seerr 媒体发现设置", remotePayload.seerrPreferences, localPayload.seerrPreferences)
        )

        return ConfigComparisonData(
            remotePayload = remotePayload,
            localPayload = localPayload,
            remoteVersion = remoteVersion,
            serverItems = serverItems,
            localOnlyServers = localOnlyServers,
            preferenceItems = preferenceItems
        )
    }

    suspend fun applySelectiveBackup(
        remotePayload: ConfigBackupPayload,
        selectedServerIds: Set<String>,
        selectedPreferenceKeys: Set<String>,
        applyActiveServer: Boolean
    ): Result<SelectiveApplyResult> = withContext(Dispatchers.IO) {
        try {
            var prefCount = 0

            // 1. Restore selected preferences
            if ("player" in selectedPreferenceKeys && remotePayload.playerPreferences.isNotEmpty()) {
                val playerPrefs = appContext.getSharedPreferences("jellycine_player_prefs", Context.MODE_PRIVATE)
                restorePreferences(playerPrefs, remotePayload.playerPreferences)
                prefCount++
            }
            if ("interface" in selectedPreferenceKeys && remotePayload.interfacePreferences.isNotEmpty()) {
                val interfacePrefs = appContext.getSharedPreferences("jellycine_download_prefs", Context.MODE_PRIVATE)
                restorePreferences(interfacePrefs, remotePayload.interfacePreferences)
                prefCount++
            }
            if ("network" in selectedPreferenceKeys && remotePayload.networkPreferences.isNotEmpty()) {
                val networkPrefs = appContext.getSharedPreferences("network_preferences", Context.MODE_PRIVATE)
                restorePreferences(networkPrefs, remotePayload.networkPreferences)
                prefCount++
            }
            if ("download" in selectedPreferenceKeys && remotePayload.downloadPreferences.isNotEmpty()) {
                val downloadPrefs = appContext.getSharedPreferences("download_preferences", Context.MODE_PRIVATE)
                restorePreferences(downloadPrefs, remotePayload.downloadPreferences)
                prefCount++
            }
            if ("seerr" in selectedPreferenceKeys && remotePayload.seerrPreferences.isNotEmpty()) {
                val seerrPrefs = appContext.getSharedPreferences("seerr_prefs", Context.MODE_PRIVATE)
                restorePreferences(seerrPrefs, remotePayload.seerrPreferences)
                prefCount++
            }

            // 2. Restore tokens & credentials for selected servers
            val selectedServers = remotePayload.servers.filter { it.id in selectedServerIds }
            selectedServers.forEach { server ->
                val token = remotePayload.tokens[server.id]
                if (!token.isNullOrBlank()) {
                    secureSessionStore.putToken(server.id, token)
                }
                val cred = remotePayload.credentials[server.id]
                if (cred != null && cred.username.isNotBlank()) {
                    secureSessionStore.saveCredentials(server.id, cred.username, cred.password)
                    if (!server.sourceUrl.isNullOrBlank()) {
                        secureSessionStore.saveCredentials(server.sourceUrl!!, cred.username, cred.password)
                    }
                }
            }

            // 3. Restore selected servers
            if (selectedServers.isNotEmpty()) {
                val preferredActiveId = if (applyActiveServer && !remotePayload.activeServerId.isNullOrBlank()) {
                    remotePayload.activeServerId.takeIf { it in selectedServerIds }
                } else null

                authRepository.importSavedServers(
                    newServers = selectedServers,
                    preferredActiveServerId = preferredActiveId
                ).getOrThrow()
            }

            Result.success(SelectiveApplyResult(selectedServers.size, prefCount))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncWithOneYes(
        client: OneYesClient,
        mergeStrategy: String = "remote_first"
    ): Result<OneYesSyncResult> = withContext(Dispatchers.IO) {
        try {
            client.ensureAccount().getOrThrow()

            val (remoteJson, remoteVer) = client.pull().getOrThrow()
            val localPayload = getLocalConfigPayload(includeCredentials = true)

            if (remoteJson.isNullOrBlank()) {
                val newVer = client.push(json.encodeToString(localPayload), "首次同步本地配置").getOrThrow()
                return@withContext Result.success(
                    OneYesSyncResult(
                        version = newVer,
                        serverCount = localPayload.servers.size,
                        isFirstUpload = true,
                        message = "首次同步成功，本地配置已上传至云端 (v$newVer)"
                    )
                )
            }

            val remotePayload = json.decodeFromString<ConfigBackupPayload>(remoteJson)

            val mergedServers = if (mergeStrategy == "remote_first") {
                val remoteIds = remotePayload.servers.map { it.id }.toSet()
                remotePayload.servers + localPayload.servers.filter { it.id !in remoteIds }
            } else {
                val localIds = localPayload.servers.map { it.id }.toSet()
                localPayload.servers + remotePayload.servers.filter { it.id !in localIds }
            }

            val mergedTokens = if (mergeStrategy == "remote_first") {
                localPayload.tokens.toMutableMap().apply { putAll(remotePayload.tokens) }
            } else {
                remotePayload.tokens.toMutableMap().apply { putAll(localPayload.tokens) }
            }

            val mergedCredentials = if (mergeStrategy == "remote_first") {
                localPayload.credentials.toMutableMap().apply { putAll(remotePayload.credentials) }
            } else {
                remotePayload.credentials.toMutableMap().apply { putAll(localPayload.credentials) }
            }

            val mergedPlayerPrefs = if (mergeStrategy == "remote_first") {
                localPayload.playerPreferences.toMutableMap().apply { putAll(remotePayload.playerPreferences) }
            } else {
                remotePayload.playerPreferences.toMutableMap().apply { putAll(localPayload.playerPreferences) }
            }

            val mergedInterfacePrefs = if (mergeStrategy == "remote_first") {
                localPayload.interfacePreferences.toMutableMap().apply { putAll(remotePayload.interfacePreferences) }
            } else {
                remotePayload.interfacePreferences.toMutableMap().apply { putAll(localPayload.interfacePreferences) }
            }

            val mergedNetworkPrefs = if (mergeStrategy == "remote_first") {
                localPayload.networkPreferences.toMutableMap().apply { putAll(remotePayload.networkPreferences) }
            } else {
                remotePayload.networkPreferences.toMutableMap().apply { putAll(localPayload.networkPreferences) }
            }

            val mergedDownloadPrefs = if (mergeStrategy == "remote_first") {
                localPayload.downloadPreferences.toMutableMap().apply { putAll(remotePayload.downloadPreferences) }
            } else {
                remotePayload.downloadPreferences.toMutableMap().apply { putAll(localPayload.downloadPreferences) }
            }

            val mergedSeerrPrefs = if (mergeStrategy == "remote_first") {
                localPayload.seerrPreferences.toMutableMap().apply { putAll(remotePayload.seerrPreferences) }
            } else {
                remotePayload.seerrPreferences.toMutableMap().apply { putAll(localPayload.seerrPreferences) }
            }

            val mergedPayload = ConfigBackupPayload(
                createdAt = System.currentTimeMillis(),
                appVersionName = BuildConfig.VERSION_NAME,
                appVersionCode = BuildConfig.VERSION_CODE,
                servers = mergedServers,
                activeServerId = remotePayload.activeServerId ?: localPayload.activeServerId,
                tokens = mergedTokens,
                credentials = mergedCredentials,
                playerPreferences = mergedPlayerPrefs,
                interfacePreferences = mergedInterfacePrefs,
                networkPreferences = mergedNetworkPrefs,
                downloadPreferences = mergedDownloadPrefs,
                seerrPreferences = mergedSeerrPrefs
            )

            applyBackup(mergedPayload).getOrThrow()

            var finalVer = remoteVer
            if (mergedPayload.servers != remotePayload.servers ||
                mergedPayload.tokens != remotePayload.tokens ||
                mergedPayload.credentials != remotePayload.credentials ||
                mergedPayload.playerPreferences != remotePayload.playerPreferences ||
                mergedPayload.interfacePreferences != remotePayload.interfacePreferences ||
                mergedPayload.networkPreferences != remotePayload.networkPreferences ||
                mergedPayload.downloadPreferences != remotePayload.downloadPreferences ||
                mergedPayload.seerrPreferences != remotePayload.seerrPreferences
            ) {
                finalVer = client.push(json.encodeToString(mergedPayload), "客户端双向合并同步").getOrThrow()
            }

            Result.success(
                OneYesSyncResult(
                    version = finalVer,
                    serverCount = mergedServers.size,
                    isFirstUpload = false,
                    message = "同步合并成功 (v$finalVer)，已同步 ${mergedServers.size} 个服务器"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pushToOneYes(
        client: OneYesClient,
        remark: String = "客户端手动推送覆盖"
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            client.ensureAccount().getOrThrow()
            val localPayload = getLocalConfigPayload(includeCredentials = true)
            val newVer = client.push(json.encodeToString(localPayload), remark).getOrThrow()
            Result.success(newVer)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pullFromOneYes(
        client: OneYesClient
    ): Result<Pair<ConfigBackupPayload?, Int>> = withContext(Dispatchers.IO) {
        try {
            client.ensureAccount().getOrThrow()
            val (remoteJson, ver) = client.pull().getOrThrow()
            if (remoteJson.isNullOrBlank()) {
                return@withContext Result.success(null to 0)
            }
            val payload = json.decodeFromString<ConfigBackupPayload>(remoteJson)
            applyBackup(payload).getOrThrow()
            Result.success(payload to ver)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Helper: Dump SharedPreferences with type tag
    private fun dumpPreferences(prefs: SharedPreferences): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for ((key, value) in prefs.all) {
            val serialized = when (value) {
                is Boolean -> "b:$value"
                is Int -> "i:$value"
                is Long -> "l:$value"
                is Float -> "f:$value"
                is String -> "s:$value"
                is Set<*> -> "set:" + value.filterIsInstance<String>().joinToString("\u0000")
                else -> null
            }
            if (serialized != null) {
                result[key] = serialized
            }
        }
        return result
    }

    // Helper: Restore SharedPreferences from type tag
    private fun restorePreferences(prefs: SharedPreferences, data: Map<String, String>) {
        if (data.isEmpty()) return
        val editor = prefs.edit()
        for ((key, raw) in data) {
            val colonIdx = raw.indexOf(':')
            if (colonIdx <= 0) continue
            val type = raw.substring(0, colonIdx)
            val value = raw.substring(colonIdx + 1)
            when (type) {
                "b" -> editor.putBoolean(key, value.toBooleanStrictOrNull() ?: false)
                "i" -> value.toIntOrNull()?.let { editor.putInt(key, it) }
                "l" -> value.toLongOrNull()?.let { editor.putLong(key, it) }
                "f" -> value.toFloatOrNull()?.let { editor.putFloat(key, it) }
                "s" -> editor.putString(key, value)
                "set" -> {
                    val set = if (value.isEmpty()) emptySet() else value.split("\u0000").toSet()
                    editor.putStringSet(key, set)
                }
            }
        }
        editor.apply()
    }

    // Helper: AES-256-GCM encryption with PBKDF2 key derivation
    private fun encryptAesGcm(
        plaintext: String,
        password: String
    ): Triple<String, String, String> {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val keyBytes = deriveKey(password, salt)
        val keySpec = SecretKeySpec(keyBytes, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Triple(
            Base64.encodeToString(ciphertext, Base64.NO_WRAP),
            Base64.encodeToString(salt, Base64.NO_WRAP),
            Base64.encodeToString(iv, Base64.NO_WRAP)
        )
    }

    // Helper: AES-256-GCM decryption with PBKDF2 key derivation
    private fun decryptAesGcm(
        ciphertextBase64: String,
        password: String,
        saltBase64: String,
        ivBase64: String
    ): String {
        val salt = Base64.decode(saltBase64, Base64.DEFAULT)
        val iv = Base64.decode(ivBase64, Base64.DEFAULT)
        val ciphertext = Base64.decode(ciphertextBase64, Base64.DEFAULT)
        val keyBytes = deriveKey(password, salt)
        val keySpec = SecretKeySpec(keyBytes, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
        val decryptedBytes = cipher.doFinal(ciphertext)
        return String(decryptedBytes, Charsets.UTF_8)
    }

    private fun deriveKey(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 100_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }
}

class PasswordRequiredException : Exception("此配置文件已加密，需要输入密码解密")
class DecryptionFailedException(message: String) : Exception(message)
