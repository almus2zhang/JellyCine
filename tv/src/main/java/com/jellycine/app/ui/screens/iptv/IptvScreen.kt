package com.jellycine.app.ui.screens.iptv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import coil3.compose.AsyncImage
import com.jellycine.app.ui.screens.player.PlayerScreen
import com.jellycine.data.iptv.IptvChannel
import com.jellycine.data.iptv.IptvChannelEpg
import com.jellycine.data.iptv.IptvPlaylistData
import com.jellycine.data.iptv.IptvProgram
import com.jellycine.data.iptv.IptvRepository
import com.jellycine.shared.preferences.Preferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TvIptvCardColor = Color(0xFF0E1218)
private val TvIptvBorderColor = Color.White.copy(alpha = 0.08f)
private val TvIptvAccent = Color(0xFF22D3EE)

@UnstableApi
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IptvScreen(
    onBackPressed: () -> Unit = {},
    showBackButton: Boolean = true
) {
    val context = LocalContext.current
    val preferences = remember { Preferences(context) }
    val scope = rememberCoroutineScope()

    val noImageMode by preferences.NoImageModeEnabled().collectAsState(
        initial = preferences.isNoImageModeEnabled()
    )
    var m3uUrl by remember { mutableStateOf(preferences.getIptvM3uUrl()) }
    var epgOverrideUrl by remember { mutableStateOf(preferences.getIptvEpgUrl()) }
    var favoriteUrls by remember { mutableStateOf(preferences.getIptvFavoriteChannels()) }

    var playlistData by remember { mutableStateOf<IptvPlaylistData?>(null) }
    var epgMap by remember { mutableStateOf<Map<String, List<IptvProgram>>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var selectedGroup by remember { mutableStateOf("全部") }
    var showConfigDialog by remember { mutableStateOf(false) }

    var activePlayingChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var previewChannelId by remember { mutableStateOf<String?>(null) }

    fun loadData(forceRefresh: Boolean) {
        val targetUrl = m3uUrl.trim()
        if (targetUrl.isBlank()) {
            playlistData = null
            epgMap = emptyMap()
            errorMessage = null
            isLoading = false
            return
        }
        scope.launch {
            isLoading = true
            errorMessage = null
            val result = IptvRepository.loadPlaylist(targetUrl, forceRefresh = forceRefresh)
            isLoading = false
            result.fold(
                onSuccess = { data ->
                    playlistData = data
                    val targetEpgUrl = epgOverrideUrl.trim().ifBlank { data.epgUrlFromM3u.orEmpty() }
                    if (targetEpgUrl.isNotBlank()) {
                        launch {
                            IptvRepository.loadEpg(targetEpgUrl, forceRefresh = forceRefresh)
                                .onSuccess { parsedEpg ->
                                    epgMap = parsedEpg
                                }
                        }
                    }
                },
                onFailure = { error ->
                    errorMessage = error.message ?: "加载直播列表失败"
                }
            )
        }
    }

    LaunchedEffect(m3uUrl) {
        if (m3uUrl.isNotBlank()) {
            loadData(forceRefresh = false)
        }
    }

    val allChannels = playlistData?.channels.orEmpty()

    LaunchedEffect(allChannels) {
        if (activePlayingChannel == null && allChannels.isNotEmpty()) {
            val lastChannelId = preferences.getIptvLastChannelId()
            allChannels.firstOrNull { it.id == lastChannelId }?.let { activePlayingChannel = it }
        }
    }

    LaunchedEffect(activePlayingChannel?.id) {
        previewChannelId = null
        activePlayingChannel?.id?.takeIf { it.isNotBlank() }?.let { channelId ->
            preferences.setIptvLastChannelId(channelId)
        }
    }

    val groupTabs = remember(playlistData, favoriteUrls) {
        buildList {
            add("全部")
            if (favoriteUrls.isNotEmpty()) add("收藏")
            playlistData?.groups?.forEach { add(it) }
        }
    }

    val filteredChannels = remember(allChannels, selectedGroup, favoriteUrls) {
        when (selectedGroup) {
            "全部" -> allChannels
            "收藏" -> allChannels.filter { it.url in favoriteUrls }
            else -> allChannels.filter { it.group == selectedGroup }
        }
    }

    if (activePlayingChannel != null) {
        val currentChannel = activePlayingChannel!!
        val activeList = if (filteredChannels.any { it.id == currentChannel.id }) filteredChannels else allChannels
        val currentIdx = activeList.indexOfFirst { it.id == currentChannel.id }
        val prevChannel = if (activeList.isNotEmpty()) {
            if (currentIdx > 0) activeList[currentIdx - 1] else activeList.last()
        } else null
        val nextChannel = if (activeList.isNotEmpty()) {
            if (currentIdx >= 0 && currentIdx < activeList.lastIndex) activeList[currentIdx + 1] else activeList.first()
        } else null
        val channelEpg = remember(currentChannel, epgMap) {
            IptvRepository.resolveChannelEpg(currentChannel, epgMap)
        }
        val playerTitle = channelEpg.current?.let { "${currentChannel.name} · ${it.title}" } ?: currentChannel.name

        BackHandler {
            activePlayingChannel = null
        }

        PlayerScreen(
            mediaId = "iptv:${currentChannel.url}",
            remoteMediaUrl = currentChannel.url,
            remoteMediaTitle = playerTitle,
            onBackPressed = { activePlayingChannel = null },
            previousEpisodeId = prevChannel?.id,
            onWatchPreviousEpisode = prevChannel?.let { prev -> { _ -> activePlayingChannel = prev } },
            onPreviewPreviousEpisode = prevChannel?.let { prev -> { _ -> previewChannelId = prev.id } },
            nextEpisodeId = nextChannel?.id,
            onWatchNextEpisode = nextChannel?.let { next -> { _ -> activePlayingChannel = next } },
            onPreviewNextEpisode = nextChannel?.let { next -> { _ -> previewChannelId = next.id } },
            liveChannelDrawerContent = { onDismiss ->
                TvIptvLiveChannelDrawer(
                    channels = allChannels,
                    groups = groupTabs,
                    initialGroup = selectedGroup,
                    activeChannel = currentChannel,
                    previewChannel = previewChannelId
                        ?.let { id -> allChannels.firstOrNull { it.id == id } }
                        ?: currentChannel,
                    favoriteUrls = favoriteUrls,
                    epgMap = epgMap,
                    onSelectChannel = { selected ->
                        previewChannelId = null
                        activePlayingChannel = selected
                        onDismiss()
                    },
                    onDismiss = {
                        previewChannelId = null
                        onDismiss()
                    }
                )
            }
        )
        return
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "电视直播 (IPTV)",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 20.sp
                        )
                        if (allChannels.isNotEmpty()) {
                            Text(
                                text = "${filteredChannels.size} / ${allChannels.size} 个频道 · 播放时按上下键换台，左右键选台",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 12.sp
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(onClick = onBackPressed) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回",
                                tint = Color.White
                            )
                        }
                    }
                },
                actions = {
                    if (m3uUrl.isNotBlank()) {
                        IconButton(onClick = { loadData(forceRefresh = true) }) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "刷新列表",
                                tint = Color.White
                            )
                        }
                    }
                    IconButton(onClick = { showConfigDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "配置直播源",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp)
        ) {
            if (m3uUrl.isBlank()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = TvIptvCardColor),
                        border = BorderStroke(1.dp, TvIptvBorderColor),
                        modifier = Modifier.width(520.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Surface(
                                modifier = Modifier.size(60.dp),
                                shape = CircleShape,
                                color = TvIptvAccent.copy(alpha = 0.14f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.LiveTv,
                                        contentDescription = null,
                                        tint = TvIptvAccent,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Text(
                                text = "尚未配置 IPTV 直播源",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Text(
                                text = "支持 rtp2httpd 地址（如 http://192.168.10.111:5140 或 /playlist.m3u）及标准 M3U + XMLTV EPG，直连秒开；播放时按遥控器上下键快速换台。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = { showConfigDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TvIptvAccent,
                                    contentColor = Color.Black
                                )
                            ) {
                                Text("配置直播源", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else {
                if (groupTabs.size > 1) {
                    LazyRow(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(groupTabs, key = { it }) { group ->
                            val selected = selectedGroup == group
                            FilterChip(
                                selected = selected,
                                onClick = { selectedGroup = group },
                                label = {
                                    Text(
                                        text = group,
                                        fontSize = 14.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TvIptvAccent.copy(alpha = 0.2f),
                                    selectedLabelColor = TvIptvAccent,
                                    containerColor = TvIptvCardColor,
                                    labelColor = Color.White.copy(alpha = 0.85f)
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = TvIptvBorderColor,
                                    selectedBorderColor = TvIptvAccent.copy(alpha = 0.6f)
                                )
                            )
                        }
                    }
                }

                when {
                    isLoading && allChannels.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = TvIptvAccent)
                                Text(
                                    text = "正在加载频道列表...",
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }

                    !errorMessage.isNullOrBlank() && allChannels.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(
                                    text = errorMessage ?: "加载失败",
                                    color = Color(0xFFFF8989),
                                    fontSize = 15.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    OutlinedButton(
                                        onClick = { showConfigDialog = true },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                    ) {
                                        Text("修改配置")
                                    }
                                    Button(
                                        onClick = { loadData(forceRefresh = true) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = TvIptvAccent,
                                            contentColor = Color.Black
                                        )
                                    ) {
                                        Text("重试")
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(filteredChannels, key = { _, ch -> ch.id }) { _, channel ->
                                val epg = remember(channel, epgMap) {
                                    IptvRepository.resolveChannelEpg(channel, epgMap)
                                }
                                val isFav = channel.url in favoriteUrls
                                TvIptvChannelCard(
                                    channel = channel,
                                    epg = epg,
                                    isFavorite = isFav,
                                    noImageMode = noImageMode,
                                    onClick = { activePlayingChannel = channel },
                                    onToggleFavorite = {
                                        val updated = if (isFav) {
                                            favoriteUrls - channel.url
                                        } else {
                                            favoriteUrls + channel.url
                                        }
                                        favoriteUrls = updated
                                        preferences.setIptvFavoriteChannels(updated)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfigDialog) {
        TvIptvConfigDialog(
            initialM3uUrl = m3uUrl,
            initialEpgUrl = epgOverrideUrl,
            onDismiss = { showConfigDialog = false },
            onSave = { newM3u, newEpg ->
                val normalized = IptvRepository.normalizePlaylistUrl(newM3u)
                m3uUrl = normalized
                epgOverrideUrl = newEpg.trim()
                preferences.setIptvM3uUrl(normalized)
                preferences.setIptvEpgUrl(epgOverrideUrl)
                IptvRepository.clearCache()
                showConfigDialog = false
                if (normalized.isNotBlank()) {
                    loadData(forceRefresh = true)
                }
            }
        )
    }
}

@Composable
private fun TvIptvChannelCard(
    channel: IptvChannel,
    epg: IptvChannelEpg,
    isFavorite: Boolean,
    noImageMode: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.DirectionCenter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .focusable()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (isFocused) Color(0xFF15202E) else TvIptvCardColor,
        border = BorderStroke(
            width = if (isFocused) 2.dp else 1.dp,
            color = if (isFocused) TvIptvAccent else TvIptvBorderColor
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF151C26)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (!noImageMode && !channel.logoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = channel.logoUrl,
                            contentDescription = channel.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.LiveTv,
                            contentDescription = null,
                            tint = TvIptvAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = channel.name,
                        color = if (isFocused) TvIptvAccent else Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.White.copy(alpha = 0.08f)
                    ) {
                        Text(
                            text = channel.group,
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                val currentProg = epg.current
                val nextProg = epg.next
                if (currentProg != null) {
                    val nowMs = System.currentTimeMillis()
                    val total = (currentProg.endMs - currentProg.startMs).coerceAtLeast(1L)
                    val progress = ((nowMs - currentProg.startMs).toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    Text(
                        text = "${formatTvEpgTime(currentProg.startMs)} ${currentProg.title}",
                        color = TvIptvAccent.copy(alpha = 0.9f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    LinearProgressIndicator(
                        progress = { progress },
                        color = TvIptvAccent,
                        trackColor = Color.White.copy(alpha = 0.1f),
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(3.dp)
                            .clip(CircleShape)
                    )
                } else if (nextProg != null) {
                    Text(
                        text = "稍后 ${formatTvEpgTime(nextProg.startMs)} ${nextProg.title}",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "收藏频道",
                    tint = if (isFavorite) Color(0xFFFF6B81) else Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp)
                )
            }

            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "播放",
                tint = if (isFocused) TvIptvAccent else Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun TvIptvLiveChannelDrawer(
    channels: List<IptvChannel>,
    groups: List<String>,
    initialGroup: String,
    activeChannel: IptvChannel,
    previewChannel: IptvChannel,
    favoriteUrls: Set<String>,
    epgMap: Map<String, List<IptvProgram>>,
    onSelectChannel: (IptvChannel) -> Unit,
    onDismiss: () -> Unit
) {
    var drawerGroup by remember(initialGroup) { mutableStateOf(initialGroup) }
    val drawerChannels = remember(channels, drawerGroup, favoriteUrls) {
        when (drawerGroup) {
            "全部" -> channels
            "收藏" -> channels.filter { it.url in favoriteUrls }
            else -> channels.filter { it.group == drawerGroup }
        }
    }
    val initialFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val activeIndex = drawerChannels.indexOfFirst { it.id == previewChannel.id }
        .takeIf { it >= 0 }
        ?: drawerChannels.indexOfFirst { it.id == activeChannel.id }.takeIf { it >= 0 }
        ?: 0

    LaunchedEffect(drawerGroup, activeIndex) {
        if (drawerChannels.isEmpty()) return@LaunchedEffect
        runCatching { listState.scrollToItem(activeIndex) }
        delay(80L)
        runCatching { initialFocusRequester.requestFocus() }
    }

    Surface(
        modifier = Modifier
            .width(340.dp)
            .fillMaxHeight(),
        color = Color(0xB30B0F15),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "频道列表 (${drawerChannels.size})",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            if (groups.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    items(groups, key = { it }) { group ->
                        val selected = drawerGroup == group
                        FilterChip(
                            selected = selected,
                            onClick = { drawerGroup = group },
                            label = {
                                Text(
                                    text = group,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TvIptvAccent.copy(alpha = 0.22f),
                                selectedLabelColor = TvIptvAccent,
                                containerColor = Color(0xFF141A22),
                                labelColor = Color.White.copy(alpha = 0.85f)
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = Color.White.copy(alpha = 0.1f),
                                selectedBorderColor = TvIptvAccent.copy(alpha = 0.6f)
                            )
                        )
                    }
                }
            }

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(drawerChannels, key = { _, ch -> ch.id }) { index, channel ->
                    val isPlaying = channel.id == activeChannel.id
                    var isFocused by remember { mutableStateOf(false) }
                    val epg = remember(channel, epgMap) {
                        IptvRepository.resolveChannelEpg(channel, epgMap)
                    }
                    val isPreview = channel.id == previewChannel.id && !isPlaying
                    val itemModifier = if (isPreview ||
                        (!isPreview && (isPlaying ||
                            (index == 0 && drawerChannels.none { it.id == activeChannel.id })))
                    ) {
                        Modifier.focusRequester(initialFocusRequester)
                    } else {
                        Modifier
                    }

                    Surface(
                        modifier = itemModifier
                            .fillMaxWidth()
                            .onFocusChanged { isFocused = it.isFocused }
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    (event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.DirectionCenter)
                                ) {
                                    onSelectChannel(channel)
                                    true
                                } else {
                                    false
                                }
                            }
                            .focusable()
                            .clickable { onSelectChannel(channel) },
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isFocused -> Color(0xFF1A2838)
                            isPlaying -> TvIptvAccent.copy(alpha = 0.16f)
                            else -> Color(0xFF121720)
                        },
                        border = BorderStroke(
                            width = if (isFocused) 2.dp else 1.dp,
                            color = when {
                                isFocused -> TvIptvAccent
                                isPlaying -> TvIptvAccent.copy(alpha = 0.55f)
                                else -> Color.White.copy(alpha = 0.08f)
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = channel.name,
                                    color = if (isPlaying || isFocused) TvIptvAccent else Color.White,
                                    fontWeight = if (isPlaying || isFocused) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isPlaying) {
                                    Text(
                                        text = "播放中",
                                        color = TvIptvAccent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                } else if (isPreview) {
                                    Text(
                                        text = "待切换",
                                        color = Color(0xFFFFB020),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            epg.current?.let { prog ->
                                Text(
                                    text = "${formatTvEpgTime(prog.startMs)} ${prog.title}",
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvIptvConfigDialog(
    initialM3uUrl: String,
    initialEpgUrl: String,
    onDismiss: () -> Unit,
    onSave: (m3uUrl: String, epgUrl: String) -> Unit
) {
    var m3uInput by remember { mutableStateOf(initialM3uUrl) }
    var epgInput by remember { mutableStateOf(initialEpgUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF10151D),
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = {
            Text(
                text = "配置 IPTV / rtp2httpd 源",
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "可直接填写 rtp2httpd 地址（如 http://192.168.10.111:5140 或 /playlist.m3u），会自动解析分组与内嵌的 EPG 节目单。",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = m3uInput,
                    onValueChange = { m3uInput = it },
                    label = { Text("M3U / rtp2httpd 地址") },
                    placeholder = { Text("http://192.168.10.111:5140/playlist.m3u") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = TvIptvAccent,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                        focusedLabelColor = TvIptvAccent,
                        unfocusedLabelColor = Color.White.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = epgInput,
                    onValueChange = { epgInput = it },
                    label = { Text("EPG 地址（可选，留空自动使用 M3U 内置）") },
                    placeholder = { Text("http://192.168.10.111:5140/epg.xml") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = TvIptvAccent,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                        focusedLabelColor = TvIptvAccent,
                        unfocusedLabelColor = Color.White.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(m3uInput, epgInput) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = TvIptvAccent,
                    contentColor = Color.Black
                )
            ) {
                Text("保存并加载", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = Color.White.copy(alpha = 0.75f))
            }
        }
    )
}

private fun formatTvEpgTime(timeMs: Long): String {
    return runCatching {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timeMs))
    }.getOrDefault("")
}
