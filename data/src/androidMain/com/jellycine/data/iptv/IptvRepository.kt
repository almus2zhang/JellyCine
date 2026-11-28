package com.jellycine.data.iptv

import android.content.Context
import android.net.Uri
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class IptvChannel(
    val id: String,
    val name: String,
    val url: String,
    val group: String,
    val logoUrl: String? = null,
    val tvgId: String? = null,
    val tvgName: String? = null
)

data class IptvProgram(
    val channelId: String,
    val title: String,
    val startMs: Long,
    val endMs: Long
)

data class IptvChannelEpg(
    val current: IptvProgram? = null,
    val next: IptvProgram? = null
)

data class IptvPlaylistData(
    val normalizedUrl: String,
    val channels: List<IptvChannel>,
    val groups: List<String>,
    val epgUrlFromM3u: String? = null
)

object IptvRepository {
    private val httpClient: OkHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var cachedPlaylist: IptvPlaylistData? = null

    @Volatile
    private var cachedEpgMap: Map<String, List<IptvProgram>> = emptyMap()

    @Volatile
    private var cachedEpgUrl: String? = null

    fun normalizePlaylistUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }

        val parsed = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return withScheme
        val path = parsed.path.orEmpty()
        return when {
            path.isEmpty() || path == "/" -> withScheme.trimEnd('/') + "/playlist.m3u"
            path.equals("/player", ignoreCase = true) ||
                path.equals("/player/", ignoreCase = true) ||
                path.equals("/status", ignoreCase = true) ||
                path.equals("/status/", ignoreCase = true) -> {
                parsed.buildUpon().path("/playlist.m3u").clearQuery().build().toString()
            }
            else -> withScheme
        }
    }

    suspend fun loadPlaylist(
        rawUrl: String,
        forceRefresh: Boolean = false
    ): Result<IptvPlaylistData> = withContext(Dispatchers.IO) {
        val url = normalizePlaylistUrl(rawUrl)
        if (url.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("请先配置 IPTV / rtp2httpd 订阅地址"))
        }

        val existing = cachedPlaylist
        if (!forceRefresh && existing != null && existing.normalizedUrl == url) {
            return@withContext Result.success(existing)
        }

        try {
            val request = Request.Builder()
                .url(url)
                .addHeader("Cache-Control", "no-cache")
                .build()
            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                return@withContext Result.failure(Exception("HTTP ${response.code}"))
            }
            val body = response.body.string()
            val parsed = parseM3u(url, body)
            cachedPlaylist = parsed
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun loadEpg(
        epgUrl: String,
        forceRefresh: Boolean = false
    ): Result<Map<String, List<IptvProgram>>> = withContext(Dispatchers.IO) {
        val trimmed = epgUrl.trim()
        if (trimmed.isBlank()) return@withContext Result.success(emptyMap())
        if (!forceRefresh && cachedEpgUrl == trimmed && cachedEpgMap.isNotEmpty()) {
            return@withContext Result.success(cachedEpgMap)
        }

        try {
            val request = Request.Builder()
                .url(trimmed)
                .addHeader("Cache-Control", "no-cache")
                .build()
            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                return@withContext Result.failure(Exception("EPG HTTP ${response.code}"))
            }
            val parsed = response.body.byteStream().use { stream ->
                parseXmlTv(stream)
            }
            cachedEpgUrl = trimmed
            cachedEpgMap = parsed
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun resolveChannelEpg(
        channel: IptvChannel,
        epgMap: Map<String, List<IptvProgram>>,
        nowMs: Long = System.currentTimeMillis()
    ): IptvChannelEpg {
        if (epgMap.isEmpty()) return IptvChannelEpg()
        val programs = listOfNotNull(
            channel.tvgId?.takeIf { it.isNotBlank() }?.let { epgMap[it] },
            channel.tvgName?.takeIf { it.isNotBlank() }?.let { epgMap[it] },
            epgMap[channel.name]
        ).firstOrNull() ?: return IptvChannelEpg()

        val currentIndex = programs.indexOfFirst { nowMs >= it.startMs && nowMs < it.endMs }
        if (currentIndex >= 0) {
            return IptvChannelEpg(
                current = programs[currentIndex],
                next = programs.getOrNull(currentIndex + 1)
            )
        }
        val upcoming = programs.firstOrNull { it.startMs > nowMs }
        return IptvChannelEpg(current = null, next = upcoming)
    }

    fun clearCache() {
        cachedPlaylist = null
        cachedEpgMap = emptyMap()
        cachedEpgUrl = null
    }

    private fun parseM3u(sourceUrl: String, content: String): IptvPlaylistData {
        val channels = mutableListOf<IptvChannel>()
        val groupsSet = linkedSetOf<String>()
        var epgUrl: String? = null

        var pendingName: String? = null
        var pendingGroup: String? = null
        var pendingLogo: String? = null
        var pendingTvgId: String? = null
        var pendingTvgName: String? = null

        val lines = content.lineSequence()
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("#EXTM3U", ignoreCase = true)) {
                epgUrl = extractAttribute(line, "x-tvg-url")
                    ?: extractAttribute(line, "url-tvg")
                continue
            }

            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                pendingTvgId = extractAttribute(line, "tvg-id")
                pendingTvgName = extractAttribute(line, "tvg-name")
                pendingLogo = extractAttribute(line, "tvg-logo")
                pendingGroup = extractAttribute(line, "group-title")
                pendingName = line.substringAfterLast(",", "").trim()
                continue
            }

            if (line.startsWith("#EXTGRP:", ignoreCase = true)) {
                val grp = line.substringAfter(":", "").trim()
                if (grp.isNotBlank()) pendingGroup = grp
                continue
            }

            if (line.startsWith("#")) continue

            val streamUrl = line
            val groupName = pendingGroup?.takeIf { it.isNotBlank() } ?: "默认分组"
            val channelName = pendingName?.takeIf { it.isNotBlank() }
                ?: pendingTvgName?.takeIf { it.isNotBlank() }
                ?: streamUrl.substringAfterLast("/").substringBefore("?").ifBlank { "未知频道" }

            groupsSet.add(groupName)
            channels.add(
                IptvChannel(
                    id = "${channels.size}:$streamUrl",
                    name = channelName,
                    url = streamUrl,
                    group = groupName,
                    logoUrl = pendingLogo?.takeIf { it.isNotBlank() },
                    tvgId = pendingTvgId?.takeIf { it.isNotBlank() },
                    tvgName = pendingTvgName?.takeIf { it.isNotBlank() }
                )
            )

            pendingName = null
            pendingGroup = null
            pendingLogo = null
            pendingTvgId = null
            pendingTvgName = null
        }

        return IptvPlaylistData(
            normalizedUrl = sourceUrl,
            channels = channels,
            groups = groupsSet.toList(),
            epgUrlFromM3u = epgUrl
        )
    }

    private fun extractAttribute(line: String, key: String): String? {
        val regex = Regex("""$key\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
        return regex.find(line)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun parseXmlTv(inputStream: InputStream): Map<String, List<IptvProgram>> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(inputStream, "UTF-8")

        val nowMs = System.currentTimeMillis()
        val windowStart = nowMs - 2 * 3600_000L
        val windowEnd = nowMs + 18 * 3600_000L

        val channelDisplayNames = mutableMapOf<String, String>()
        val resultMap = mutableMapOf<String, MutableList<IptvProgram>>()

        val dateFormatWithTz = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
        val dateFormatNoTz = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }

        fun parseXmlTvTime(raw: String?): Long {
            if (raw.isNullOrBlank()) return 0L
            val trimmed = raw.trim()
            return runCatching {
                if (trimmed.length > 14 && (trimmed.contains('+') || trimmed.contains('-'))) {
                    dateFormatWithTz.parse(trimmed)?.time ?: 0L
                } else {
                    dateFormatNoTz.parse(trimmed.take(14))?.time ?: 0L
                }
            }.getOrDefault(0L)
        }

        var currentChannelTagId: String? = null
        var currentProgChannel: String? = null
        var currentProgStart = 0L
        var currentProgEnd = 0L
        var currentProgTitle: String? = null
        var inChannel = false
        var inProgramme = false

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "channel" -> {
                            inChannel = true
                            currentChannelTagId = parser.getAttributeValue(null, "id")
                        }
                        "display-name" -> {
                            if (inChannel && !currentChannelTagId.isNullOrBlank()) {
                                val displayName = runCatching { parser.nextText().trim() }.getOrNull()
                                if (!displayName.isNullOrBlank()) {
                                    channelDisplayNames[currentChannelTagId!!] = displayName
                                }
                            }
                        }
                        "programme" -> {
                            inProgramme = true
                            currentProgChannel = parser.getAttributeValue(null, "channel")
                            currentProgStart = parseXmlTvTime(parser.getAttributeValue(null, "start"))
                            currentProgEnd = parseXmlTvTime(parser.getAttributeValue(null, "stop"))
                            currentProgTitle = null
                        }
                        "title" -> {
                            if (inProgramme) {
                                currentProgTitle = runCatching { parser.nextText().trim() }.getOrNull()
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "channel" -> {
                            inChannel = false
                            currentChannelTagId = null
                        }
                        "programme" -> {
                            val ch = currentProgChannel
                            val title = currentProgTitle
                            if (inProgramme && !ch.isNullOrBlank() && !title.isNullOrBlank() &&
                                currentProgEnd >= windowStart && currentProgStart <= windowEnd
                            ) {
                                val prog = IptvProgram(
                                    channelId = ch,
                                    title = title,
                                    startMs = currentProgStart,
                                    endMs = currentProgEnd
                                )
                                resultMap.getOrPut(ch) { mutableListOf() }.add(prog)
                                channelDisplayNames[ch]?.let { dName ->
                                    if (dName != ch) {
                                        resultMap.getOrPut(dName) { mutableListOf() }.add(prog)
                                    }
                                }
                            }
                            inProgramme = false
                            currentProgChannel = null
                            currentProgTitle = null
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        resultMap.values.forEach { list -> list.sortBy { it.startMs } }
        return resultMap
    }
}
