package com.jellycine.app.ui.remote

import android.content.Context
import com.jellycine.data.network.NetworkModule
import com.jellycine.data.repository.AuthRepositoryProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private data class RemoteConnection(val baseUrl: String, val token: String)

class TvEmbyRemoteControlClient(
    context: Context,
    private val onPlayRequest: (TvRemotePlayRequest) -> Unit,
    private val onPlaybackCommand: (TvRemotePlaybackCommand) -> Unit
) {
    private val appContext = context.applicationContext
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .pingInterval(30, TimeUnit.SECONDS)
        .build()
    private var scope: CoroutineScope? = null
    private var webSocket: WebSocket? = null
    private var candidateIndex = 0

    fun start() {
        if (scope != null) return
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { activeScope ->
            activeScope.launch {
                while (isActive) {
                    val connection = resolveConnection()
                    if (connection == null) {
                        delay(5_000L)
                        continue
                    }

                    val urls = buildWebSocketUrls(connection.baseUrl, connection.token)
                    val url = urls[candidateIndex % urls.size]
                    val request = Request.Builder().url(url).build()
                    val disconnected = CompletableDeferred<Unit>()
                    val listener = object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            sendIdentity(webSocket)
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            handleMessage(text)
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            this@TvEmbyRemoteControlClient.webSocket = null
                            disconnected.complete(Unit)
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            this@TvEmbyRemoteControlClient.webSocket = null
                            disconnected.complete(Unit)
                        }
                    }

                    webSocket = client.newWebSocket(request, listener)
                    val shouldReconnect = withTimeoutOrNull(60_000L) {
                        disconnected.await()
                        false
                    } ?: true
                    if (shouldReconnect) {
                        webSocket?.close(1000, "reconnect")
                    }
                    webSocket = null
                    candidateIndex++
                    delay(2_000L)
                }
            }
        }
    }

    fun stop() {
        scope?.cancel()
        scope = null
        webSocket?.cancel()
        webSocket = null
    }

    private suspend fun resolveConnection(): RemoteConnection? = withContext(Dispatchers.IO) {
        runCatching {
            val repository = AuthRepositoryProvider.getInstance(appContext)
            if (!repository.isAuthenticated.first()) return@withContext null
            val baseUrl = repository.getServerUrl().first()?.takeIf { it.isNotBlank() }
                ?: return@withContext null
            val token = repository.getAccessToken().first()?.takeIf { it.isNotBlank() }
                ?: return@withContext null
            RemoteConnection(baseUrl, token)
        }.getOrNull()
    }

    private fun buildWebSocketUrls(baseUrl: String, token: String): List<String> {
        val trimmed = baseUrl.trimEnd('/')
        val encodedToken = URLEncoder.encode(token, "UTF-8")
        val deviceId = URLEncoder.encode(NetworkModule.getClientDeviceId(), "UTF-8")
        val query = "api_key=$encodedToken&deviceId=$deviceId"

        fun toWsUrl(httpUrl: String): String = httpUrl.replaceFirst("^https://".toRegex(), "wss://")
            .replaceFirst("^http://".toRegex(), "ws://")

        return if (trimmed.endsWith("/emby", ignoreCase = true)) {
            listOf(
                toWsUrl("$trimmed/embywebsocket?$query"),
                toWsUrl("${trimmed.dropLast(5)}/embywebsocket?$query")
            )
        } else {
            listOf(
                toWsUrl("$trimmed/embywebsocket?$query"),
                toWsUrl("$trimmed/emby/embywebsocket?$query")
            )
        }
    }

    private fun sendIdentity(webSocket: WebSocket) {
        val args = JSONObject()
            .put("Client", "JellyCine TV")
            .put("DeviceName", "Android TV")
            .put("DeviceId", NetworkModule.getClientDeviceId())
            .put("Version", "1.3.9")
        webSocket.send(JSONObject().put("MessageType", "Identity").put("Args", args.toString()).toString())
    }

    private fun handleMessage(text: String) {
        runCatching {
            val messages = JSONArray(text)
            for (index in 0 until messages.length()) {
                val message = messages.optJSONObject(index) ?: continue
                val type = message.optString("MessageType")
                val args = when (val raw = message.opt("Args")) {
                    is JSONObject -> raw
                    is String -> runCatching { JSONObject(raw) }.getOrNull()
                    else -> null
                } ?: continue

                when (type) {
                    "Play" -> {
                        val itemIds = args.optJSONArray("ItemIds")
                            ?.let { array ->
                                (0 until array.length()).mapNotNull { i ->
                                    array.optString(i).takeIf { it.isNotBlank() }
                                }
                            }
                            .orEmpty()
                        val startMs = args.optLong("StartPositionTicks", 0L) / 10_000L
                        itemIds.firstOrNull()?.let { itemId ->
                            onPlayRequest(TvRemotePlayRequest(itemId, startMs))
                        }
                    }

                    "Playstate" -> {
                        when (args.optString("Command")) {
                            "Pause" -> onPlaybackCommand(TvRemotePlaybackCommand.Pause)
                            "Unpause" -> onPlaybackCommand(TvRemotePlaybackCommand.Resume)
                            "Stop" -> onPlaybackCommand(TvRemotePlaybackCommand.Stop)
                            "Seek" -> onPlaybackCommand(
                                TvRemotePlaybackCommand.Seek(args.optLong("SeekPositionTicks", 0L) / 10_000L)
                            )
                        }
                    }
                }
            }
        }
    }
}
