package com.jellycine.app.ui.screens.detail
import com.jellycine.app.shortcut.DesktopShortcutManager

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jellycine.shared.R
import com.jellycine.shared.preferences.Preferences
import com.jellycine.shared.util.image.JellyfinPosterImage
import com.jellycine.shared.util.image.imageTagFor
import com.jellycine.data.model.BaseItemDto
import com.jellycine.data.model.DownloadStatus
import com.jellycine.data.model.ItemDownloadState
import com.jellycine.data.model.MediaSourceInfo
import com.jellycine.data.model.MediaStream
import com.jellycine.data.model.MediaUrl
import com.jellycine.data.model.SeerrRequestState
import com.jellycine.data.model.UserItemDataDto
import com.jellycine.data.repository.AuthRepositoryProvider
import com.jellycine.data.repository.MediaRepositoryProvider
import com.jellycine.detail.CodecUtils
import com.jellycine.shared.ui.components.common.activeDetailMediaSources
import com.jellycine.shared.ui.components.common.buildInlineText
import com.jellycine.shared.ui.components.common.buildLocalVersionEntries
import com.jellycine.shared.ui.components.common.OverviewSection
import com.jellycine.shared.ui.components.common.SeerrRequestButtonRow
import android.widget.Toast
import com.jellycine.shared.ui.components.common.DeleteActionButton
import com.jellycine.shared.ui.components.common.WatchedActionButton
import com.jellycine.shared.ui.components.common.selectedVideoOption
import com.jellycine.app.ui.components.common.BackButton
import com.jellycine.app.ui.components.common.CompactTopChip
import com.jellycine.app.ui.components.common.CompactTopLogo
import com.jellycine.app.ui.components.common.canResumeDownloads
import com.jellycine.app.ui.components.common.compactHeaderLogo
import com.jellycine.app.ui.components.common.hasActiveDownloads
import com.jellycine.app.ui.components.common.pausableItemIds
import com.jellycine.app.ui.components.common.isPausedDownloadState
import com.jellycine.app.ui.components.common.rememberDownloadPanelProgress
import com.jellycine.app.ui.components.common.rememberDownloadPanelState
import com.jellycine.app.cast.CastController
import com.jellycine.app.download.DownloadRepositoryProvider
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.player.preferences.TranscodeProfile
import com.jellycine.shared.playback.UserDataRefreshEvent
import com.jellycine.shared.playback.UserDataRefreshSignals
import com.jellycine.app.ui.components.common.DetailBackdropHero
import com.jellycine.app.ui.components.common.DetailBackdropHeroStyle
import com.jellycine.app.ui.components.common.DetailHeroCastButtonOverlay
import com.jellycine.app.ui.components.common.ScreenCastButton
import com.jellycine.app.ui.components.common.containerHeightDp
import com.jellycine.app.ui.components.common.containerWidthDp
import com.jellycine.app.ui.components.common.detailActionWidth
import com.jellycine.app.ui.components.common.isTabletDetailLayout
import com.jellycine.app.ui.components.common.isTabletLayout
import com.jellycine.app.ui.components.common.rememberCompactProgress
import java.util.Locale
import kotlinx.coroutines.launch


@Composable
fun DetailContent(
    item: BaseItemDto,
    isLoading: Boolean = false,
    forceMergeVersions: Boolean = false,
    trackSelectionSyncVersion: Int = 0,
    onBackPressed: () -> Unit = {},
    onPlayClick: (Int?, Int?) -> Unit = { _, _ -> },
    onRemoteTrailerClick: (String, String?) -> Unit = { _, _ -> },
    onPreferredStreamIndexesChanged: (Int?, Int?) -> Unit = { _, _ -> },
    onSimilarItemClick: (String) -> Unit = {},
    onVersionItemSelected: (String) -> Unit = {},
    onPreferredMediaSourceIdChanged: (String?) -> Unit = {},
    onPersonClick: (String) -> Unit = {},
    onCastButtonClick: () -> Unit = {},
    onSeriesOverviewClick: (String) -> Unit = {},
    onSeasonClick: (String, String, String?, String?, String?) -> Unit = { _, _, _, _, _ -> }
) {
    val context = LocalContext.current
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }
    val authRepository = remember { AuthRepositoryProvider.getInstance(context) }
    val seerrRepository = rememberSeerrRepository(context)
    val downloadRepository = remember { DownloadRepositoryProvider.getInstance(context) }
    val playerPreferences = remember { PlayerPreferences(context) }
    val preferences = remember { Preferences(context) }
    val coroutineScope = rememberCoroutineScope()
    val castPlaybackState by CastController.playbackState.collectAsState()
    val userDataRefreshEvent by UserDataRefreshSignals.refreshEvent.collectAsState()
    val activeServerId by authRepository.getActiveServerId()
        .collectAsState(initial = authRepository.getActiveSessionSnapshot().activeServerId)
    val screenWidthDp = containerWidthDp()
    val screenHeightDp = containerHeightDp()
    val isWidescreenLayout = isTabletLayout(screenWidthDp)
    val useTabletBackdropLayout = isTabletDetailLayout(
        screenWidthDp = screenWidthDp,
        screenHeightDp = screenHeightDp
    )
    val isSeerDetail = item.isSeerDetailItem()
    val seerrConnected = remember(activeServerId) {
        !activeServerId.isNullOrBlank() &&
            seerrRepository.getSavedConnectionInfo(activeServerId)?.isVerified == true
    }
    val mergeVersionsEnabled by preferences.MergeVersionsEnabled()
        .collectAsState(initial = preferences.isMergeVersionsEnabled())
    val noImageModeSetting by preferences.NoImageModeEnabled()
        .collectAsState(initial = preferences.isNoImageModeEnabled())
    // 无图模式下允许临时查看本条目图片：只影响当前详情页，不写入全局设置，
    // 返回列表后仍然保持无图模式。
    var imagePreviewEnabled by remember(item.id) { mutableStateOf(false) }
    val noImageMode = noImageModeSetting && !imagePreviewEnabled
    val shouldMergeVersions = forceMergeVersions || mergeVersionsEnabled
    val metadataScrollState = rememberScrollState()
    val detailListState = rememberLazyListState()
    val isEpisode = item.type == "Episode"
    val overviewInteractionSource = remember { MutableInteractionSource() }
    var showSendToDesktopDialog by remember { mutableStateOf(false) }
    val overviewModifier = item.seriesId?.takeIf {
        isEpisode && it.isNotBlank()
    }?.let { seriesId ->
        Modifier.clickable(
            interactionSource = overviewInteractionSource,
            indication = null
        ) {
            onSeriesOverviewClick(seriesId)
        }
    } ?: Modifier
    val episodeHeaderText = remember(
        item.type,
        item.parentIndexNumber,
        item.indexNumber,
        item.name
    ) {
        episodeHeaderText(item)
    }
    var heroImageCandidates by remember { mutableStateOf<List<String>>(emptyList()) }
    var heroImageIndex by remember(item.id) { mutableStateOf(0) }
    val backdropImageUrl = heroImageCandidates.getOrNull(heroImageIndex)
    var logoImageUrl by remember { mutableStateOf<String?>(null) }
    var logoResolved by remember { mutableStateOf(false) }
    var logoLookup by remember { mutableStateOf(true) }
    var logoLoadError by remember { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var isDeletingMedia by remember { mutableStateOf(false) }
    val canDeleteMedia = item.canDelete == true
    val activeMediaSources = remember(item.id, item.mediaSources) {
        item.activeDetailMediaSources()
    }
    val effectiveMediaStreams = remember(item.mediaStreams, activeMediaSources) {
        val fromSources = activeMediaSources.flatMap { it.mediaStreams.orEmpty() }
        if (fromSources.isNotEmpty()) fromSources else item.mediaStreams.orEmpty()
    }
    val savedAudioOption = remember(item.id, effectiveMediaStreams, trackSelectionSyncVersion) {
        val currentItemId = item.id ?: return@remember null
        AudioStreamIndex(
            streams = effectiveMediaStreams,
            streamIndex = playerPreferences.getPreferredAudioStreamIndex(currentItemId)
        )
    }
    val savedSubtitleOption = remember(item.id, effectiveMediaStreams, trackSelectionSyncVersion) {
        val currentItemId = item.id ?: return@remember null
        SubtitleStreamIndex(
            streams = effectiveMediaStreams,
            streamIndex = playerPreferences.getPreferredSubtitleStreamIndex(currentItemId)
        )
    }
    val initialVideoOption = remember(item.id, effectiveMediaStreams) {
        buildVideoOptions(effectiveMediaStreams).firstOrNull().orEmpty()
    }
    val initialAudioOption = remember(item.id, effectiveMediaStreams, savedAudioOption) {
        savedAudioOption ?: buildAudioOptions(effectiveMediaStreams).firstOrNull().orEmpty()
    }
    val initialSubtitleOption = remember(item.id, effectiveMediaStreams, savedSubtitleOption) {
        savedSubtitleOption ?: buildDefaultSubtitleOption(effectiveMediaStreams)
    }
    var selectedVideo by rememberSaveable(item.id) { mutableStateOf(initialVideoOption) }
    var selectedAudio by rememberSaveable(item.id, trackSelectionSyncVersion) {
        mutableStateOf(
            initialAudioOption
        )
    }
    var selectedSubtitle by rememberSaveable(item.id, trackSelectionSyncVersion) {
        mutableStateOf(
            initialSubtitleOption
        )
    }
    val runtimeTicks = item.runTimeTicks
    val playbackPositionTicks = item.userData?.playbackPositionTicks ?: 0L
    val isPartiallyWatched =
        runtimeTicks != null && playbackPositionTicks > 0L && playbackPositionTicks < runtimeTicks
    val playButtonText = if (isPartiallyWatched) {
        val remainingTicks = (runtimeTicks - playbackPositionTicks).coerceAtLeast(0L)
        "${CodecUtils.formatRuntime(remainingTicks)} left"
    } else {
        "Play"
    }
    val resumeProgress = if (runtimeTicks != null && runtimeTicks > 0) {
        (playbackPositionTicks.toFloat() / runtimeTicks.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val logoFallbackTitle = if (isEpisode) {
        item.seriesName?.takeIf { it.isNotBlank() }
            ?: item.name?.takeIf { it.isNotBlank() }
            ?: "Unknown"
    } else {
        item.name?.takeIf { it.isNotBlank() } ?: "Unknown"
    }
    val reserveLogoSpace = isLoading || (!logoImageUrl.isNullOrBlank() && !logoLoadError) || logoLookup
    val showTitleFallback = !isLoading && !logoLookup && (logoImageUrl.isNullOrBlank() || logoLoadError)
    val genresText = remember(item.genres) {
        item.genres?.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }
    val descriptionTagline = remember(item.taglines) {
        item.taglines?.firstOrNull { !it.isNullOrBlank() }
    }
    val directors = remember(item.people, isSeerDetail) {
        val directorPeople = item.people?.filter { person ->
            person.isCreditType("Director")
        }.orEmpty()
        if (directorPeople.isNotEmpty() || !isSeerDetail) {
            directorPeople
        } else {
            item.people?.filter { person ->
                person.isCreditType("Creator")
            }.orEmpty()
        }
    }
    val directorCreditLabel = remember(directors) {
        if (directors.any { person -> person.isCreditType("Director") }) {
            "Director:"
        } else {
            "Creator:"
        }
    }
    val hasDescriptionContent = !item.overview.isNullOrBlank() || !descriptionTagline.isNullOrBlank()
    val canDownloadItem = item.id != null && item.canDownload != false && !isSeerDetail
    val pausedDownloadMessage = stringResource(R.string.downloads_status_paused)
    val itemDownloadStateFlow = if (isSeerDetail) null else item.id?.let { downloadRepository.observeItemDownload(it) }
    val itemDownloadState by (itemDownloadStateFlow?.collectAsState()
        ?: remember(item.id) { mutableStateOf(ItemDownloadState()) })
    val isPausedDownload = isPausedDownloadState(itemDownloadState, pausedDownloadMessage)
    val hasActiveDownload = itemDownloadState.status == DownloadStatus.DOWNLOADING ||
            itemDownloadState.status == DownloadStatus.QUEUED
    val isSyncTranscodingAllowed = remember {
        mediaRepository.getPersistedHomeSnapshot()?.isSyncTranscodingAllowed ?: true
    }
    var showDownloadQualityPicker by remember(item.id) { mutableStateOf(false) }
    var showDownloadVersionPicker by remember(item.id) { mutableStateOf(false) }
    var selectedDownloadVersion by remember(item.id) { mutableStateOf<MediaSourceInfo?>(null) }
    var pendingSeriesEpisodes by remember(item.id) { mutableStateOf<List<BaseItemDto>?>(null) }
    var downloadErrorDialogMessage by remember(item.id) { mutableStateOf<String?>(null) }
    val downloadVersions = remember(item.id, item.mediaSources) {
        item.activeDetailMediaSources()
    }

    fun startDownload(version: MediaSourceInfo?) {
        selectedDownloadVersion = version
        if (isSyncTranscodingAllowed) {
            showDownloadQualityPicker = true
        } else {
            coroutineScope.launch {
                downloadRepository.enqueueItemDownload(
                    item = item,
                    quality = TranscodeProfile("Original", null, null),
                    audioStreamIndex = null,
                    mediaSourceId = version?.id
                ).onFailure { throwable ->
                    downloadErrorDialogMessage = downloadFailure(rawMessage = throwable.message)
                }
            }
        }
    }
    var downloadActionMenu by remember(
        item.id,
        itemDownloadState.status,
        itemDownloadState.message
    ) {
        mutableStateOf(false)
    }
    var previousDownloadStatus by remember(item.id) { mutableStateOf(itemDownloadState.status) }
    var seriesQueueInProgress by remember(item.id) { mutableStateOf(false) }
    var seriesStorageSelectionDialogState by remember(item.id) {
        mutableStateOf<SeriesSeasonSelectionDialogState?>(
            null
        )
    }
    val trackedDownloads by downloadRepository.observeTrackedDownloads()
        .collectAsState(initial = emptyList())
    var isFavorite by remember(item.id, item.userData?.isFavorite) {
        mutableStateOf(item.userData?.isFavorite == true)
    }
    var isWatched by remember(
        item.id,
        item.type,
        item.userData?.played,
        item.userData?.unplayedItemCount
    ) {
        mutableStateOf(
            if (item.type == "Series") {
                item.userData?.unplayedItemCount?.let { it == 0 }
                    ?: (item.userData?.played == true)
            } else {
                item.userData?.played == true
            }
        )
    }
    var moreFromSeasonEpisodes by remember(item.id, item.seriesId, item.seasonId) {
        mutableStateOf<List<BaseItemDto>>(emptyList())
    }
    var boxSetItems by remember(item.id) { mutableStateOf<List<BaseItemDto>>(emptyList()) }
    var localVersions by remember { mutableStateOf<List<BaseItemDto>>(emptyList()) }
    val seerrRequestState = seerrRequestState(
        item = item,
        isSeerDetail = isSeerDetail,
        activeServerId = activeServerId,
        seerrRepository = seerrRepository,
        coroutineScope = coroutineScope
    )
    val seriesDownloadEntries = remember(item.id, item.type, trackedDownloads) {
        val seriesId = item.id
        if (isSeerDetail || item.type != "Series" || seriesId.isNullOrBlank()) {
            emptyList()
        } else {
            trackedDownloads.filter { it.item?.seriesId == seriesId }
        }
    }
    val seriesDownload = rememberDownloadPanelState(entries = seriesDownloadEntries)
    val hasActiveSeriesDownloads = seriesDownload.hasActiveDownloads
    val canResumeSeriesDownloads = seriesDownload.canResumeDownloads
    var seriesDownloadActionMenu by remember(
        item.id,
        seriesDownload.status,
        seriesDownload.activeItemIds.size,
        seriesDownload.pausedItemIds.size
    ) { mutableStateOf(false) }

    fun toggleFavorite() {
        if (isSeerDetail) return
        val currentItemId = item.id ?: return
        val targetState = !isFavorite
        coroutineScope.launch {
            val result = mediaRepository.setFavoriteStatus(
                itemId = currentItemId,
                isFavorite = targetState
            )
            if (result.isSuccess) {
                isFavorite = targetState
            }
        }
    }

    fun toggleWatched() {
        if (isSeerDetail) return
        val currentItemId = item.id ?: return
        val targetState = !isWatched
        coroutineScope.launch {
            val result = if (item.type == "Series") {
                mediaRepository.setSeriesPlayedStatus(
                    seriesId = currentItemId,
                    isPlayed = targetState
                )
            } else {
                mediaRepository.setPlayedStatus(
                    itemId = currentItemId,
                    isPlayed = targetState
                )
            }
            if (result.isSuccess) {
                isWatched = targetState
                UserDataRefreshSignals.notifyUserDataChanged(
                    itemId = currentItemId,
                    played = targetState
                )
            }
        }
    }

    val selectedRemoteTrailer = remember(item.remoteTrailers) {
        item.remoteTrailers
            .orEmpty()
            .filter { trailer -> !trailer.url.isNullOrBlank() }
            .maxByOrNull { trailer ->
                val label = listOfNotNull(trailer.name, trailer.url)
                    .joinToString(separator = " ")
                    .lowercase(Locale.US)
                when {
                    "official trailer" in label -> 3
                    "trailer" in label -> 2
                    "official" in label -> 1
                    else -> 0
                }
            }
    }

    fun playTrailer() {
        selectedRemoteTrailer?.let { remoteTrailer ->
            onRemoteTrailerClick(
                remoteTrailer.url.orEmpty(),
                remoteTrailer.name?.takeIf { it.isNotBlank() } ?: item.name
            )
        }
    }

    val animatedDownloadProgress by animateFloatAsState(
        targetValue = when (itemDownloadState.status) {
            DownloadStatus.QUEUED -> itemDownloadState.progress.coerceIn(0f, 0.99f)
            DownloadStatus.DOWNLOADING -> itemDownloadState.progress.coerceIn(0f, 0.99f)
            DownloadStatus.COMPLETED -> 1f
            else -> 0f
        },
        animationSpec = tween(durationMillis = 350),
        label = "detail_download_progress"
    )
    val animatedSeriesDownloadProgress = rememberDownloadPanelProgress(
        panelState = seriesDownload,
        label = "series_download_progress"
    )
    val layout = detailScreenLayoutSpec(
        isWidescreenLayout = isWidescreenLayout,
        useTabletBackdropLayout = useTabletBackdropLayout,
        screenWidthDp = screenWidthDp,
        screenHeightDp = screenHeightDp,
        isNoImageMode = noImageMode
    )
    val detailActionButtonHeight = if (useTabletBackdropLayout) 40.dp else 46.dp
    val contentFadeStart = if (useTabletBackdropLayout && layout.backdropHeight.value > 0f) {
        (
            ((layout.contentTopPadding + layout.logoContainerHeight) - 56.dp).value /
                layout.backdropHeight.value
            ).coerceIn(0f, 1f)
    } else {
        null
    }
    val detailLogoCompactProgress = rememberCompactProgress(
        state = detailListState,
        compactDistance = if (useTabletBackdropLayout) 260.dp else 190.dp
    )
    val onBackdropLoadError: (Boolean) -> Unit = { hasError ->
        if (
            hasError &&
            backdropImageUrl == heroImageCandidates.getOrNull(heroImageIndex) &&
            heroImageIndex < heroImageCandidates.lastIndex
        ) {
            heroImageIndex += 1
        }
    }
    LaunchedEffect(itemDownloadState.status) {
        if (
            previousDownloadStatus != DownloadStatus.FAILED &&
            itemDownloadState.status == DownloadStatus.FAILED
        ) {
            downloadErrorDialogMessage = downloadFailure(state = itemDownloadState)
        }
        previousDownloadStatus = itemDownloadState.status
    }

    LaunchedEffect(item.id) {
        if (item.id == null) {
            return@LaunchedEffect
        }
        heroImageCandidates = heroImageCandidates(
            item = item,
            mediaRepository = mediaRepository
        )
        heroImageIndex = 0
    }

    LaunchedEffect(item.id, activeServerId) {
        if (item.id == null) {
            logoLookup = false
            return@LaunchedEffect
        }
        if (logoResolved) {
            logoLookup = false
            return@LaunchedEffect
        }

        logoLookup = true
        logoLoadError = false
        try {
            val nextLogoImageUrl = detailLogoImage(
                item = item,
                activeServerId = activeServerId,
                isSeerDetail = isSeerDetail,
                mediaRepository = mediaRepository,
                seerrRepository = seerrRepository
            )
            if (nextLogoImageUrl != logoImageUrl) {
                logoImageUrl = nextLogoImageUrl
            }
            logoResolved = true
        } finally {
            logoLookup = false
        }
    }

    val hasTrailer = selectedRemoteTrailer != null
    val seerrRequestBusyLabel = stringResource(
        if (seerrRequestState.optionsLoading) {
            R.string.detail_seerr_loading_options
        } else {
            R.string.detail_seerr_requesting
        }
    )

    LaunchedEffect(
        item.id,
        item.type,
        item.seriesId,
        item.seasonId,
        item.parentIndexNumber,
        userDataRefreshEvent
    ) {
        if (!isEpisode) {
            moreFromSeasonEpisodes = emptyList()
            return@LaunchedEffect
        }

        val seriesId = item.seriesId?.takeIf { it.isNotBlank() }
        if (seriesId.isNullOrBlank()) {
            moreFromSeasonEpisodes = emptyList()
            return@LaunchedEffect
        }

        moreFromSeasonEpisodes = moreFromSeasonEpisodes.withUserDataRefresh(userDataRefreshEvent)

        val seasonId = item.seasonId?.takeIf { it.isNotBlank() }
        val result = if (seasonId != null) {
            mediaRepository.getEpisodes(seriesId = seriesId, seasonId = seasonId)
        } else {
            mediaRepository.getEpisodes(seriesId = seriesId)
        }

        moreFromSeasonEpisodes = result
            .getOrNull()
            .orEmpty()
            .filter { episode ->
                when {
                    seasonId != null -> episode.seasonId == seasonId
                    item.parentIndexNumber != null -> episode.parentIndexNumber == item.parentIndexNumber
                    else -> true
                }
            }
            .filter { episode ->
                val episodeId = episode.id
                !episodeId.isNullOrBlank() && episodeId != item.id
            }
            .sortedWith(
                compareBy<BaseItemDto>(
                    { it.indexNumber ?: Int.MAX_VALUE },
                    { it.name.orEmpty() },
                    { it.id.orEmpty() }
                )
            )
            .withUserDataRefresh(userDataRefreshEvent)
    }

    LaunchedEffect(item.id, item.type) {
        if (item.type != "BoxSet") {
            boxSetItems = emptyList()
            return@LaunchedEffect
        }
        val boxSetId = item.id?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val result = mediaRepository.getUserItems(
            parentId = boxSetId,
            sortBy = "SortName",
            sortOrder = "Ascending",
            fields = "CommunityRating,ProductionYear,OfficialRating,Overview,Genres,People"
        )
        boxSetItems = result.getOrNull()?.items.orEmpty()
    }

    LaunchedEffect(item.id, item.type, isSeerDetail, shouldMergeVersions) {
        val supportsLocalVersions = item.type.equals("Movie", ignoreCase = true) ||
            item.type.equals("Episode", ignoreCase = true)
        if (
            !shouldMergeVersions ||
            isSeerDetail ||
            !supportsLocalVersions ||
            item.id.isNullOrBlank()
        ) {
            localVersions = emptyList()
            return@LaunchedEffect
        }

        mediaRepository.getLocalVersions(item)
            .getOrNull()
            ?.filter { version -> !version.id.isNullOrBlank() }
            ?.let { versions ->
                val hasCurrentVersionList = localVersions.any { version -> version.id == item.id }
                if (versions.size > 1 || !hasCurrentVersionList) {
                    localVersions = versions
                }
            }
    }

    val moreFromSeasonTitle = remember(item.seasonName, item.parentIndexNumber) {
        val seasonLabel = item.parentIndexNumber?.let { "Season $it" }
            ?: item.seasonName?.takeIf { it.isNotBlank() }
            ?: "Season"
        "More from $seasonLabel"
    }

    val baseVideoOptions = remember(effectiveMediaStreams) { buildVideoOptions(effectiveMediaStreams) }
    val videoFallbackLabel = stringResource(R.string.detail_video_fallback)
    val smallFileSizeLabel = stringResource(R.string.detail_file_size_under_1_mb)
    val localVersionEntries = remember(localVersions, item.id, videoFallbackLabel, smallFileSizeLabel) {
        buildLocalVersionEntries(
            localVersions = localVersions,
            currentItemId = item.id,
            videoFallbackLabel = videoFallbackLabel,
            smallFileSizeLabel = smallFileSizeLabel
        )
    }
    val localVersionOptions = localVersionEntries.map { (label, _) -> label }
    val videoOptions = localVersionOptions.ifEmpty { baseVideoOptions }
    val displayedSelectedVideo = selectedVideoOption(
        localVersionEntries = localVersionEntries,
        currentItemId = item.id,
        selectedVideo = selectedVideo,
        videoOptions = videoOptions,
        baseVideoOptions = baseVideoOptions
    )
    val audioOptions = remember(effectiveMediaStreams) { buildAudioOptions(effectiveMediaStreams) }
    val subtitleOptions =
        remember(effectiveMediaStreams) { buildSubtitleOptions(effectiveMediaStreams) }
    val defaultSubtitleOption =
        remember(effectiveMediaStreams) { buildDefaultSubtitleOption(effectiveMediaStreams) }
    val codecBadges = CodecBadges(
        streams = effectiveMediaStreams,
        selectedVideo = displayedSelectedVideo,
        selectedAudio = selectedAudio
    )
    val alternateVersionRequestState = versionRequestState(
        item = item,
        isSeerDetail = isSeerDetail,
        activeServerId = activeServerId,
        seerrRepository = seerrRepository,
        requestOptions = seerrRequestState.requestOptions
    )
    val videoInlineMetaText = remember(
        activeMediaSources,
        effectiveMediaStreams,
        localVersionOptions
    ) {
        if (localVersionOptions.isNotEmpty()) {
            null
        } else {
            buildInlineText(
                mediaSources = activeMediaSources,
                streams = effectiveMediaStreams,
                smallFileSizeLabel = smallFileSizeLabel
            )
        }
    }
    fun persistTrackSelection(audioOption: String, subtitleOption: String): Pair<Int?, Int?> {
        val audioStreamIndex = AudioStreamIndex(
            streams = effectiveMediaStreams,
            selectedOption = audioOption
        )
        val subtitleStreamIndex = SubtitleStreamIndex(
            streams = effectiveMediaStreams,
            selectedOption = subtitleOption
        )
        item.id?.let { currentItemId ->
            playerPreferences.setPreferredAudioStreamIndex(currentItemId, audioStreamIndex)
            playerPreferences.setPreferredSubtitleStreamIndex(currentItemId, subtitleStreamIndex)
        }
        onPreferredStreamIndexesChanged(audioStreamIndex, subtitleStreamIndex)
        return audioStreamIndex to subtitleStreamIndex
    }

    // 版本标签 -> 该版本真正对应的媒体源（与标签取值用的是同一份来源，避免取到服务器默认源）
    val versionMediaSourceId: (String) -> String? = { option ->
        localVersionEntries
            .firstOrNull { (label, _) -> label == option }
            ?.second
            ?.activeDetailMediaSources()
            ?.firstOrNull()
            ?.id
            ?.takeIf { it.isNotBlank() }
    }

    val onVideoOptionSelected: (String) -> Unit = { option ->
        val selectedVersion = localVersionEntries.firstOrNull { (label, _) -> label == option }?.second
        val selectedVersionId = selectedVersion?.id
        selectedVideo = option
        onPreferredMediaSourceIdChanged(versionMediaSourceId(option))
        if (selectedVersionId != null && selectedVersionId != item.id) {
            onVersionItemSelected(selectedVersionId)
        }
    }
    val onAudioOptionSelected: (String) -> Unit = { option ->
        selectedAudio = option
        persistTrackSelection(
            audioOption = option,
            subtitleOption = selectedSubtitle
        )
    }
    val onSubtitleOptionSelected: (String) -> Unit = { option ->
        selectedSubtitle = option
        persistTrackSelection(
            audioOption = selectedAudio,
            subtitleOption = option
        )
    }

    LaunchedEffect(displayedSelectedVideo, audioOptions, subtitleOptions, defaultSubtitleOption) {
        if (selectedVideo != displayedSelectedVideo) selectedVideo = displayedSelectedVideo
        if (selectedAudio !in audioOptions) {
            selectedAudio = audioOptions.firstOrNull().orEmpty()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!noImageMode && useTabletBackdropLayout) {
            DetailBackdropHero(
                imageUrl = backdropImageUrl,
                contentDescription = item.name,
                heroHeight = layout.backdropHeight,
                style = DetailBackdropHeroStyle.TabletBackdrop,
                bottomFadeHeight = 0.dp,
                contentFadeStartFraction = contentFadeStart,
                onErrorStateChange = onBackdropLoadError
            ) {
                if (!isSeerDetail) {
                    DetailHeroCastButtonOverlay(
                        showWatchedButton = true,
                        isWatched = isWatched,
                        onWatchedClick = ::toggleWatched,
                        onCastButtonClick = onCastButtonClick,
                        canDelete = canDeleteMedia,
                        onDeleteClick = { showDeleteConfirmation = true }
                    )
                }
            }
        }

        LazyColumn(
            state = detailListState,
            modifier = Modifier
                .fillMaxSize()
                .background(if (!noImageMode && useTabletBackdropLayout) Color.Transparent else Color.Black),
            verticalArrangement = Arrangement.spacedBy(0.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {

            if (!noImageMode && !useTabletBackdropLayout) {
                item {
                    DetailBackdropHero(
                        imageUrl = backdropImageUrl,
                        contentDescription = item.name,
                        heroHeight = layout.heroHeight,
                        bottomFadeHeight = 156.dp,
                        overlayGradient = heroOverlayGradient,
                        bottomFadeGradient = heroBottomFadeGradient,
                        onErrorStateChange = onBackdropLoadError
                    ) {
                        if (!isSeerDetail) {
                            DetailHeroCastButtonOverlay(
                                showWatchedButton = true,
                                isWatched = isWatched,
                                onWatchedClick = ::toggleWatched,
                                onCastButtonClick = onCastButtonClick,
                                canDelete = canDeleteMedia,
                                onDeleteClick = { showDeleteConfirmation = true }
                            )
                        }
                    }
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = layout.horizontalPadding)
                        .padding(top = layout.contentTopPadding)
                        .offset(y = layout.headerOffset)
                ) {
                    Column(
                        modifier = if (layout.contentMaxWidth != null) {
                            Modifier
                                .fillMaxWidth()
                                .widthIn(max = layout.contentMaxWidth)
                        } else {
                            Modifier.fillMaxWidth()
                        }
                    ) {
                        if (noImageMode) {
                            Text(
                                text = logoFallbackTitle,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                lineHeight = 28.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(overviewModifier)
                                    .padding(bottom = 6.dp)
                            )
                        } else if (reserveLogoSpace || showTitleFallback) {
                            Box(
                                modifier = Modifier
                                    .height(layout.logoContainerHeight)
                                    .fillMaxWidth()
                                    .then(overviewModifier)
                            ) {
                                if (!logoImageUrl.isNullOrBlank() && !logoLoadError) {
                                    JellyfinPosterImage(
                                        imageUrl = logoImageUrl,
                                        contentDescription = item.name,
                                        modifier = Modifier
                                            .fillMaxWidth(0.94f)
                                            .height(layout.logoContainerHeight)
                                            .align(Alignment.CenterStart)
                                            .compactHeaderLogo(detailLogoCompactProgress),
                                        context = context,
                                        contentScale = ContentScale.Fit,
                                        alignment = Alignment.CenterStart,
                                        onErrorStateChange = { hasError ->
                                            logoLoadError = hasError
                                        }
                                    )
                                } else if (showTitleFallback) {
                                    Text(
                                        text = logoFallbackTitle,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        lineHeight = 30.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .offset(y = (-2).dp)
                                    )
                                }
                            }
                        }

                        if (isEpisode) {
                            episodeHeaderText?.let { header ->
                                Text(
                                    text = header,
                                    fontSize = 14.sp,
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = overviewModifier
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isWidescreenLayout) {
                                        Modifier.horizontalScroll(metadataScrollState)
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            item.communityRating?.let { rating ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = "Rating",
                                        tint = Color(0xFFFF4D4F),
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.1f", rating),
                                        fontSize = 14.sp,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }

                            item.productionYear?.let { year ->
                                Text(
                                    text = year.toString(),
                                    fontSize = 14.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }

                            item.runTimeTicks?.let { ticks ->
                                Text(
                                    text = CodecUtils.formatRuntime(ticks),
                                    fontSize = 14.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }

                            val officialRatingLabel =
                                item.officialRating?.takeIf { it.isNotBlank() } ?: "NR"
                            Surface(
                                color = Color.Transparent,
                                shape = RoundedCornerShape(5.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = officialRatingLabel,
                                    fontSize = 13.sp,
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    maxLines = 1
                                )
                            }

                            if (alternateVersionRequestState.visible) {
                                CompactSeerrRequestButton(
                                    state = alternateVersionRequestState,
                                    isBusy = seerrRequestState.isBusy &&
                                        seerrRequestState.prefer4KRequest &&
                                        seerrRequestState.preferredRequest ==
                                        alternateVersionRequestState.targetIs4K,
                                    onClick = {
                                        seerrRequestState.onLoadQualityRequestOptions(
                                            alternateVersionRequestState.targetIs4K
                                        )
                                    }
                                )
                            }

                            if (isWidescreenLayout && !genresText.isNullOrBlank()) {
                                Text(
                                    text = genresText,
                                    fontSize = 14.sp,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (!isWidescreenLayout && !genresText.isNullOrBlank()) {
                            Text(
                                text = genresText,
                                fontSize = 14.sp,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp)
                            )
                        }

                        if (castPlaybackState.isConnected && !isSeerDetail) {
                            Surface(
                                color = Color(0xFF173025),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Cast,
                                        contentDescription = null,
                                        tint = Color(0xFFA7FFD7),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (castPlaybackState.isCastingMedia) {
                                            "Casting to ${castPlaybackState.deviceName?.takeIf { it.isNotBlank() } ?: "device"}"
                                        } else {
                                            "Connected to ${castPlaybackState.deviceName?.takeIf { it.isNotBlank() } ?: "device"}"
                                        },
                                        fontSize = 12.sp,
                                        color = Color(0xFFE6FFF3),
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (codecBadges.hasAnyBadges) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                            ) {
                                if (codecBadges.has4K) {
                                    item {
                                        CapabilityBadge(text = "4K")
                                    }
                                }

                                if (codecBadges.hdrBadgeText.isNotBlank()) {
                                    item {
                                        val isDolbyVision = codecBadges.hdrBadgeText.startsWith("Dolby Vision", ignoreCase = true)
                                        CapabilityBadge(
                                            text = codecBadges.hdrBadgeText,
                                            icon = if (isDolbyVision) null else Icons.Rounded.HdrOn,
                                            customIcon = if (isDolbyVision) R.drawable.ic_dolby_logo else null,
                                            iconTintUnspecified = isDolbyVision
                                        )
                                    }
                                }

                                if (codecBadges.hasSpatialAudio) {
                                    item {
                                        CapabilityBadge(
                                            text = "Spatial Audio",
                                            customIcon = R.drawable.ic_spatial_audio,
                                            customIconTint = Color(0xFF8DFFB3)
                                        )
                                    }
                                }

                                if (codecBadges.dolbyAudioBadgeText.isNotBlank()) {
                                    item {
                                        CapabilityBadge(
                                            text = codecBadges.dolbyAudioBadgeText,
                                            customIcon = if (codecBadges.hasDolbyAtmos) R.drawable.ic_dolby_atmos else R.drawable.ic_dolby_logo,
                                            iconTintUnspecified = true
                                        )
                                    }
                                }

                                if (codecBadges.audioChannelBadgeText.isNotBlank()) {
                                    item {
                                        CapabilityBadge(
                                            text = codecBadges.audioChannelBadgeText
                                        )
                                    }
                                }
                            }
                        }

                        if (isWidescreenLayout && hasDescriptionContent) {
                            OverviewSection(
                                overview = item.overview,
                                tagline = descriptionTagline,
                                modifier = Modifier.padding(top = 14.dp)
                            )
                        }

                        if (isWidescreenLayout && isSeerDetail && seerrConnected) {
                            SeerrRequestButtonRow(
                                requestState = seerrRequestState.requestState,
                                isBusy = seerrRequestState.isBusy,
                                busyLabel = seerrRequestBusyLabel,
                                onRequestClick = { seerrRequestState.onLoadRequestOptions(null) },
                                buttonHeight = detailActionButtonHeight,
                                hasTrailer = hasTrailer,
                                onTrailerClick = ::playTrailer,
                                modifier = Modifier
                                    .fillMaxWidth(
                                        detailActionWidth(
                                            screenWidthDp,
                                            useTabletLayout = useTabletBackdropLayout
                                        )
                                    )
                                    .padding(top = if (hasDescriptionContent) 12.dp else 14.dp)
                            )
                        }

                        if (!noImageMode && isWidescreenLayout) {
                            DirectorCreditRow(
                                label = directorCreditLabel,
                                directors = directors,
                                onPersonClick = onPersonClick
                            )
                        }

                        Spacer(modifier = Modifier.height(layout.logoBottomSpacing))

                        TrackSection(
                            isWidescreenLayout = isWidescreenLayout,
                            displayedSelectedVideo = displayedSelectedVideo,
                            videoOptions = videoOptions,
                            videoInlineMetaText = videoInlineMetaText,
                            selectedAudio = selectedAudio,
                            audioOptions = audioOptions,
                            selectedSubtitle = selectedSubtitle,
                            subtitleOptions = subtitleOptions,
                            onVideoOptionSelected = onVideoOptionSelected,
                            onAudioOptionSelected = onAudioOptionSelected,
                            onSubtitleOptionSelected = onSubtitleOptionSelected
                        )

                        if (item.type != "Series" && item.type != "BoxSet" && !isSeerDetail) {
                            ActionSection(
                                screenWidthDp = screenWidthDp,
                                useTabletLayout = useTabletBackdropLayout,
                                buttonHeight = detailActionButtonHeight,
                                playButtonText = playButtonText,
                                isPartiallyWatched = isPartiallyWatched,
                                resumeProgress = resumeProgress,
                                canDownloadItem = canDownloadItem,
                                itemDownloadState = itemDownloadState,
                                isPausedDownload = isPausedDownload,
                                hasActiveDownload = hasActiveDownload,
                                downloadActionMenu = downloadActionMenu,
                                downloadProgress = animatedDownloadProgress,
                                isFavorite = isFavorite,
                                hasTrailer = hasTrailer,
                                onPlayClick = {
                                    // 播放前把「当前展示的版本」对应媒体源带上，
                                    // 否则默认版本会被服务器的默认源（如 4K）覆盖
                                    onPreferredMediaSourceIdChanged(
                                        versionMediaSourceId(displayedSelectedVideo)
                                    )
                                    val (selectedAudioStreamIndex, selectedSubtitleStreamIndex) =
                                        persistTrackSelection(
                                            audioOption = selectedAudio,
                                            subtitleOption = selectedSubtitle
                                        )
                                    onPlayClick(
                                        selectedAudioStreamIndex,
                                        selectedSubtitleStreamIndex
                                    )
                                },
                                onTrailerClick = ::playTrailer,
                                onDownloadClick = {
                                    if (downloadVersions.size > 1 && pendingSeriesEpisodes == null) {
                                        showDownloadVersionPicker = true
                                    } else {
                                        startDownload(downloadVersions.singleOrNull())
                                    }
                                },
                                onDownloadMenuChange = { expanded ->
                                    downloadActionMenu = expanded
                                },
                                onPauseResumeDownload = {
                                    downloadActionMenu = false
                                    item.id?.let { itemId ->
                                        if (isPausedDownload) {
                                            downloadRepository.resumeDownload(itemId)
                                        } else {
                                            downloadRepository.pauseDownload(itemId)
                                        }
                                    }
                                },
                                onCancelDownload = {
                                    downloadActionMenu = false
                                    item.id?.let(downloadRepository::cancelDownload)
                                },
                                onFavoriteClick = ::toggleFavorite,
                                onSendToDesktopClick = {
                                    showSendToDesktopDialog = true
                                }
                            )
                        }

                        if (!isWidescreenLayout && hasDescriptionContent) {
                            OverviewSection(
                                overview = item.overview,
                                tagline = descriptionTagline,
                                modifier = Modifier.padding(top = 18.dp)
                            )
                        }

                        if (!isWidescreenLayout && isSeerDetail && seerrConnected) {
                            SeerrRequestButtonRow(
                                requestState = seerrRequestState.requestState,
                                isBusy = seerrRequestState.isBusy,
                                busyLabel = seerrRequestBusyLabel,
                                onRequestClick = { seerrRequestState.onLoadRequestOptions(null) },
                                buttonHeight = detailActionButtonHeight,
                                hasTrailer = hasTrailer,
                                onTrailerClick = ::playTrailer,
                                modifier = Modifier
                                    .fillMaxWidth(
                                        detailActionWidth(
                                            screenWidthDp,
                                            useTabletLayout = useTabletBackdropLayout
                                        )
                                    )
                                    .padding(top = if (hasDescriptionContent) 14.dp else 18.dp)
                            )
                        }

                        if (!noImageMode && !isWidescreenLayout) {
                            DirectorCreditRow(
                                label = directorCreditLabel,
                                directors = directors,
                                onPersonClick = onPersonClick
                            )
                        }

                        if (!noImageMode && (item.type == "Series" || isEpisode) && !item.people.isNullOrEmpty()) {
                            BoxSetCastRow(
                                people = item.people!!.filter { !it.name.isNullOrBlank() },
                                mediaRepository = mediaRepository,
                                onPersonClick = onPersonClick
                            )
                        }

                        if (isEpisode) {
                            MoreFromSeasonSection(
                                episodes = moreFromSeasonEpisodes,
                                mediaRepository = mediaRepository,
                                title = moreFromSeasonTitle,
                                onEpisodeClick = onSimilarItemClick,
                                noImageMode = noImageMode
                            )
                        }

                        if (!noImageMode && item.type == "BoxSet" && boxSetItems.isNotEmpty()) {
                            val boxSetCast = remember(boxSetItems) {
                                boxSetItems.flatMap { it.people.orEmpty() }
                                    .filter { it.type == "Actor" && !it.id.isNullOrBlank() }
                                    .distinctBy { it.id }
                            }
                            if (boxSetCast.isNotEmpty()) {
                                BoxSetCastRow(
                                    people = boxSetCast,
                                    mediaRepository = mediaRepository,
                                    onPersonClick = onPersonClick
                                )
                            }
                        }

                        if (item.type == "BoxSet" && boxSetItems.isNotEmpty()) {
                            BoxSetItemsSection(
                                items = boxSetItems,
                                mediaRepository = mediaRepository,
                                onItemClick = onSimilarItemClick,
                                noImageMode = noImageMode
                            )
                        }

                        if (item.type == "Series" && !isSeerDetail) {
                            SeriesActionSection(
                                screenWidthDp = screenWidthDp,
                                useTabletLayout = useTabletBackdropLayout,
                                buttonHeight = detailActionButtonHeight,
                                seriesDownload = seriesDownload,
                                seriesQueueInProgress = seriesQueueInProgress,
                                seriesDownloadProgress = animatedSeriesDownloadProgress,
                                seriesDownloadActionMenu = seriesDownloadActionMenu,
                                canResumeSeriesDownloads = canResumeSeriesDownloads,
                                hasActiveSeriesDownloads = hasActiveSeriesDownloads,
                                isFavorite = isFavorite,
                                hasTrailer = hasTrailer,
                                onTrailerClick = ::playTrailer,
                                onSeriesDownloadClick = {
                                    coroutineScope.launch {
                                        val seriesId = item.id
                                        if (seriesId.isNullOrBlank()) {
                                            return@launch
                                        }
                                        seriesQueueInProgress = true
                                        try {
                                            val estimateResult =
                                                downloadRepository.buildSeriesDownloadEstimate(
                                                    seriesId
                                                )
                                            estimateResult.fold(
                                                onSuccess = { estimate ->
                                                    seriesStorageSelectionDialogState =
                                                        SeriesSeasonSelectionDialogState
                                                            .fromEstimate(estimate)
                                                },
                                                onFailure = { throwable ->
                                                    downloadErrorDialogMessage =
                                                        downloadFailure(
                                                            rawMessage = throwable.message
                                                        )
                                                }
                                            )
                                        } finally {
                                            seriesQueueInProgress = false
                                        }
                                    }
                                },
                                onSeriesDownloadMenuChange = { expanded ->
                                    seriesDownloadActionMenu = expanded
                                },
                                onPauseResumeSeriesDownloads = {
                                    seriesDownloadActionMenu = false
                                    if (canResumeSeriesDownloads) {
                                        seriesDownload.pausedItemIds.forEach(
                                            downloadRepository::resumeDownload
                                        )
                                    } else {
                                        seriesDownload.pausableItemIds.forEach(
                                            downloadRepository::pauseDownload
                                        )
                                    }
                                },
                                onCancelSeriesDownloads = {
                                    seriesDownloadActionMenu = false
                                    seriesDownload.activeItemIds.forEach(
                                        downloadRepository::cancelDownload
                                    )
                                },
                                onFavoriteClick = ::toggleFavorite,
                                onSendToDesktopClick = {
                                    showSendToDesktopDialog = true
                                }
                            )

                            item.id?.let { seriesId ->
                                SeasonsSection(
                                    series = item,
                                    seriesId = seriesId,
                                    mediaRepository = mediaRepository,
                                    seerrRepository = seerrRepository,
                                    activeServerId = activeServerId,
                                    refreshKey = seerrRequestState.seasonRefreshKey,
                                    loadingSeasonNumber = seerrRequestState.pendingSeasonRequestNumber
                                        ?.takeIf { seerrRequestState.isBusy },
                                    onSeasonRequest = { seasonNumber ->
                                        seerrRequestState.onLoadRequestOptions(seasonNumber)
                                    },
                                    onSeasonClick = { seriesId, seasonId, seasonName ->
                                        onSeasonClick(
                                            seriesId,
                                            seasonId,
                                            seasonName,
                                            backdropImageUrl,
                                            logoImageUrl?.takeIf { !logoLoadError }
                                        )
                                    }
                                )
                            }
                        }

                        if (!noImageMode && !item.people.isNullOrEmpty() && item.type != "BoxSet" && item.type != "Series" && !isEpisode) {
                            BoxSetCastRow(
                                people = item.people!!.filter { !it.name.isNullOrBlank() },
                                mediaRepository = mediaRepository,
                                onPersonClick = onPersonClick
                            )
                        }

                        if (!noImageMode) {
                            TrailersExtrasSection(
                                item = item,
                                isSeerDetail = isSeerDetail,
                                mediaRepository = mediaRepository,
                                onExtraClick = onRemoteTrailerClick
                            )

                            Recommendations(
                                item = item,
                                directors = directors,
                                isSeerDetail = isSeerDetail,
                                activeServerId = activeServerId,
                                mediaRepository = mediaRepository,
                                seerrRepository = seerrRepository,
                                onItemClick = onSimilarItemClick
                            )
                        }
                    }
                }
            }
        }

        BackButton(
            onClick = onBackPressed,
            modifier = Modifier.align(Alignment.TopStart)
        )

        if (!noImageMode && !logoImageUrl.isNullOrBlank() && !logoLoadError) {
            CompactTopLogo(
                imageUrl = logoImageUrl.orEmpty(),
                contentDescription = item.name,
                progress = detailLogoCompactProgress,
                isTablet = isWidescreenLayout,
                onClick = {
                    coroutineScope.launch {
                        detailListState.animateScrollToItem(0)
                    }
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 48.dp)
            )
        }

        if (!isSeerDetail) {
            DetailActionsOverlay(
                progress = if (noImageMode) 1f else detailLogoCompactProgress,
                isWatched = isWatched,
                onWatchedClick = ::toggleWatched,
                onCastButtonClick = onCastButtonClick,
                canDelete = canDeleteMedia,
                onDeleteClick = { showDeleteConfirmation = true },
                showImagePreviewToggle = noImageModeSetting,
                isImagePreviewEnabled = imagePreviewEnabled,
                onToggleImagePreview = { imagePreviewEnabled = !imagePreviewEnabled },
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }
    }

    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = {
                if (!isDeletingMedia) showDeleteConfirmation = false
            },
            title = {
                Text(
                    text = stringResource(R.string.media_delete_title),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.media_delete_confirm_message,
                        item.name ?: ""
                    ),
                    color = Color.White.copy(alpha = 0.8f)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (!isDeletingMedia) {
                            isDeletingMedia = true
                            coroutineScope.launch {
                                val itemId = item.id ?: return@launch
                                val result = mediaRepository.deleteItem(itemId)
                                isDeletingMedia = false
                                showDeleteConfirmation = false
                                if (result.isSuccess) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.media_delete_success),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    UserDataRefreshSignals.notifyUserDataChanged(itemId)
                                    onBackPressed()
                                } else {
                                    val err = result.exceptionOrNull()?.message
                                        ?: context.getString(R.string.media_delete_failed)
                                    Toast.makeText(
                                        context,
                                        err,
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = Color(0xFFEF4444)
                    )
                ) {
                    if (isDeletingMedia) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFFEF4444)
                        )
                    } else {
                        Text(stringResource(R.string.media_delete_confirm_button))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirmation = false },
                    enabled = !isDeletingMedia,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = Color.White.copy(alpha = 0.7f)
                    )
                ) {
                    Text(stringResource(R.string.media_delete_cancel_button))
                }
            },
            containerColor = Color(0xFF1E1E22),
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (showSendToDesktopDialog) {
        AlertDialog(
            onDismissRequest = { showSendToDesktopDialog = false },
            title = {
                Text(
                    text = "发送到手机桌面",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "选择桌面展示方式：",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // 选项 1：桌面小组件 (推荐)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showSendToDesktopDialog = false
                                coroutineScope.launch {
                                    com.jellycine.app.widget.MediaCompactWidgetProvider.addMediaAndPinWidget(
                                        context = context,
                                        item = item,
                                        mediaRepository = mediaRepository,
                                        showToast = true
                                    )
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Widgets,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "桌面小组件",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = "推荐",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "小海报点击直接播放，显示 SxxExx 及实时进度条，支持添加多个剧集",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // 选项 2：常规桌面快捷方式图标
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showSendToDesktopDialog = false
                                coroutineScope.launch {
                                    DesktopShortcutManager.createMediaShortcut(
                                        context = context,
                                        item = item,
                                        mediaRepository = mediaRepository,
                                        showToast = true
                                    )
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Smartphone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "常规桌面图标",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "在桌面生成单图标快捷方式",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSendToDesktopDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    Dialogs(
        seriesStorageSelectionDialogState = seriesStorageSelectionDialogState,
        downloadErrorDialogMessage = downloadErrorDialogMessage,
        seerrRequestState = seerrRequestState,
        itemName = item.name?.takeIf { it.isNotBlank() } ?: "Unknown",
        backdropImageUrl = backdropImageUrl ?: item.backdropImageUrl ?: item.imageUrl,
        onDismissSeriesSelection = {
            seriesStorageSelectionDialogState = null
        },
        onConfirmSeriesSelection = { selectedIds ->
            seriesStorageSelectionDialogState?.let { dialogState ->
                val selectedEpisodes = selectedIds
                    .flatMap { seasonId -> dialogState.episodesBySeasonId[seasonId].orEmpty() }
                    .distinctBy { it.id }
                seriesStorageSelectionDialogState = null
                selectedDownloadVersion = null
                if (isSyncTranscodingAllowed) {
                    pendingSeriesEpisodes = selectedEpisodes
                    showDownloadQualityPicker = true
                } else {
                    coroutineScope.launch {
                        seriesQueueInProgress = true
                        try {
                            downloadRepository.enqueueEpisodeDownloads(
                                selectedEpisodes, TranscodeProfile("Original", null, null), null
                            ).onFailure { throwable ->
                                downloadErrorDialogMessage =
                                    downloadFailure(rawMessage = throwable.message)
                            }
                        } finally {
                            seriesQueueInProgress = false
                        }
                    }
                }
            }
        },
        onDismissDownloadError = {
            downloadErrorDialogMessage = null
        }
    )

    if (showDownloadVersionPicker) {
        DownloadVersionPicker(
            versions = downloadVersions,
            onDismiss = { showDownloadVersionPicker = false },
            onSelected = { version ->
                showDownloadVersionPicker = false
                startDownload(version)
            }
        )
    }

    if (showDownloadQualityPicker) {
        val versionStreams = selectedDownloadVersion?.mediaStreams ?: effectiveMediaStreams
        val videoStream = remember(item.id, versionStreams) {
            versionStreams
                .firstOrNull { it.type.equals("Video", ignoreCase = true) }
        }
        val primarySource = remember(item.id, selectedDownloadVersion, item.mediaSources) {
            selectedDownloadVersion ?: item.mediaSources?.firstOrNull()
        }
        val audioStreams = remember(item.id, versionStreams) {
            versionStreams.filter { it.type.equals("Audio", ignoreCase = true) }
        }
        DownloadQualityPicker(
            runtimeTicks = item.runTimeTicks,
            sourceHeight = videoStream?.height,
            sourceBitrate = primarySource?.bitrate ?: videoStream?.bitRate,
            sourceFileSize = primarySource?.size,
            audioStreams = audioStreams,
            onDismiss = {
                showDownloadQualityPicker = false
                pendingSeriesEpisodes = null
                selectedDownloadVersion = null
            },
            onSelected = { selection ->
                showDownloadQualityPicker = false
                val episodes = pendingSeriesEpisodes
                pendingSeriesEpisodes = null
                val mediaSourceId = selectedDownloadVersion?.id
                coroutineScope.launch {
                    if (episodes != null) {
                        seriesQueueInProgress = true
                        try {
                            downloadRepository.enqueueEpisodeDownloads(
                                episodes, selection.quality, selection.audioStreamIndex
                            ).onFailure { throwable ->
                                downloadErrorDialogMessage =
                                    downloadFailure(rawMessage = throwable.message)
                            }
                        } finally {
                            seriesQueueInProgress = false
                        }
                    } else {
                        downloadRepository.enqueueItemDownload(
                            item = item,
                            quality = selection.quality,
                            audioStreamIndex = selection.audioStreamIndex,
                            mediaSourceId = mediaSourceId
                        ).onFailure { throwable ->
                            downloadErrorDialogMessage =
                                downloadFailure(rawMessage = throwable.message)
                        }
                    }
                    selectedDownloadVersion = null
                }
            }
        )
    }

}

@Composable
private fun DetailActionsOverlay(
    progress: Float,
    isWatched: Boolean,
    onWatchedClick: () -> Unit,
    onCastButtonClick: () -> Unit,
    canDelete: Boolean = false,
    onDeleteClick: () -> Unit = {},
    showImagePreviewToggle: Boolean = false,
    isImagePreviewEnabled: Boolean = false,
    onToggleImagePreview: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    CompactTopChip(
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 10.dp, end = 14.dp),
        progress = progress,
        height = 40.dp,
        shape = RoundedCornerShape(20.dp),
        containerColor = Color.Black.copy(alpha = 0.42f)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            if (showImagePreviewToggle) {
                ImagePreviewToggleButton(
                    isPreviewEnabled = isImagePreviewEnabled,
                    onClick = onToggleImagePreview,
                    size = 30.dp
                )
            }
            WatchedActionButton(
                isWatched = isWatched,
                onClick = onWatchedClick,
                size = 30.dp
            )
            if (canDelete) {
                DeleteActionButton(
                    onClick = onDeleteClick,
                    size = 30.dp
                )
            }
            ScreenCastButton(
                onConnectedClick = onCastButtonClick,
                size = 30.dp
            )
        }
    }
}

/**
 * 无图模式下的临时预览开关：只让当前详情页显示图片，不修改全局无图设置。
 */
@Composable
private fun ImagePreviewToggleButton(
    isPreviewEnabled: Boolean,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 30.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isPreviewEnabled) Icons.Rounded.HideImage else Icons.Rounded.Image,
            contentDescription = if (isPreviewEnabled) {
                stringResource(R.string.detail_image_preview_hide)
            } else {
                stringResource(R.string.detail_image_preview_show)
            },
            tint = if (isPreviewEnabled) MaterialTheme.colorScheme.primary else Color.White,
            modifier = Modifier.size(18.dp)
        )
    }
}

private fun List<BaseItemDto>.withUserDataRefresh(
    event: UserDataRefreshEvent?
): List<BaseItemDto> {
    val itemId = event?.itemId?.takeIf { it.isNotBlank() } ?: return this
    val played = event.played ?: return this

    return map { episode ->
        if (episode.id != itemId) {
            episode
        } else {
            episode.copy(
                userData = (episode.userData ?: UserItemDataDto(itemId = itemId)).copy(
                    played = played,
                    playbackPositionTicks = 0L
                )
            )
        }
    }
}

@Composable
internal fun CompactSeerrRequestButton(
    state: SeerrVersions,
    isBusy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRequested = state.requestState == SeerrRequestState.REQUESTED
    val contentDescription = if (state.targetIs4K) {
        stringResource(R.string.detail_seerr_request_4k)
    } else {
        stringResource(R.string.detail_seerr_request_1080p)
    }
    val enabled = !isBusy && !isRequested
    val accentColor = if (state.targetIs4K) Color(0xFF9B7CFF) else Color(0xFF22D3EE)

    Surface(
        modifier = modifier
            .size(28.dp)
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(7.dp),
        color = if (isRequested) {
            Color(0xFF1F1F24)
        } else {
            accentColor.copy(alpha = 0.18f)
        },
        border = BorderStroke(
            1.dp,
            if (isRequested) {
                Color.White.copy(alpha = 0.18f)
            } else {
                accentColor.copy(alpha = 0.55f)
            }
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            when {
                isBusy -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = accentColor
                    )
                }

                isRequested -> {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = stringResource(R.string.detail_seerr_requested),
                        tint = Color(0xFF9CDCFE),
                        modifier = Modifier.size(16.dp)
                    )
                }

                else -> {
                    Icon(
                        imageVector = Icons.Rounded.AddCircle,
                        contentDescription = contentDescription,
                        tint = accentColor,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun Dialogs(
    seriesStorageSelectionDialogState: SeriesSeasonSelectionDialogState?,
    downloadErrorDialogMessage: String?,
    seerrRequestState: SeerrRequestUiState,
    itemName: String,
    backdropImageUrl: String?,
    onDismissSeriesSelection: () -> Unit,
    onConfirmSeriesSelection: (Set<String>) -> Unit,
    onDismissDownloadError: () -> Unit
) {
    seriesStorageSelectionDialogState?.let { dialogState ->
        DownloadDialog(
            title = "Choose Seasons",
            subtitle = "Pick seasons to download. Selected total must fit available storage.",
            availableBytes = dialogState.availableBytes,
            options = dialogState.options,
            initialSelection = dialogState.options.map { it.id }.toSet(),
            confirmLabel = "Download Seasons",
            onDismiss = onDismissSeriesSelection,
            onConfirm = onConfirmSeriesSelection
        )
    }

    downloadErrorDialogMessage?.let { message ->
        FailureDialog(
            message = message,
            onDismiss = onDismissDownloadError
        )
    }

    SeerrRequestDialogs(
        state = seerrRequestState,
        itemName = itemName,
        backdropImageUrl = backdropImageUrl
    )
}