package com.jellycine.app.ui.screens.dashboard.media

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Star
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import coil3.compose.AsyncImage
import coil3.request.*
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.annotation.StringRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jellycine.shared.R
import com.jellycine.app.ui.screens.dashboard.home.LibraryItemCard
import com.jellycine.app.ui.remote.TvRemoteBus
import com.jellycine.app.ui.components.common.NoImageBannerFolderCard
import com.jellycine.app.ui.components.common.NoImageBannerItemCard
import com.jellycine.app.ui.components.common.SkeletonBannerCard
import com.jellycine.detail.CodecCapabilityManager
import com.jellycine.detail.CodecUtils
import com.jellycine.shared.preferences.Preferences
import com.jellycine.shared.ui.components.common.FilterChip as MediaFilterChip
import com.jellycine.shared.ui.components.common.PosterCountBadge
import com.jellycine.shared.ui.components.common.WatchedIndicatorBadge
import com.jellycine.shared.playback.UserDataRefreshSignals
import com.jellycine.shared.util.image.DisableEmbyPosterEnhancers
import com.jellycine.shared.util.image.WarmImageUrl
import com.jellycine.data.repository.MediaRepository
import com.jellycine.data.repository.MediaRepositoryProvider
import com.jellycine.data.model.BaseItemDto
import com.jellycine.data.model.MediaStream
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ViewAllScreen(
    contentType: ContentType,
    parentId: String? = null,
    title: String = "",
    genreId: String? = null,
    onItemClick: (BaseItemDto) -> Unit,
    viewModel: ViewAllViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val userDataRefreshEvent by UserDataRefreshSignals.refreshEvent.collectAsState()

    val context = LocalContext.current
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }
    val preferences = remember { Preferences(context) }
    val noImageMode by preferences.NoImageModeEnabled()
        .collectAsStateWithLifecycle(initialValue = preferences.isNoImageModeEnabled())
    val displayStyle by preferences.ViewAllDisplayStyle()
        .collectAsStateWithLifecycle(initialValue = preferences.getViewAllDisplayStyle())
    val useBannerStyle = displayStyle == Preferences.VIEW_ALL_STYLE_BANNER && !noImageMode
    val gridColumns = when (displayStyle) {
        Preferences.VIEW_ALL_STYLE_MEDIUM -> 4
        Preferences.VIEW_ALL_STYLE_SMALL -> 5
        else -> 3
    }

    var showSortSheet by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val bannerListState = rememberLazyListState()
    val resolvedTitle = title.takeIf { it.isNotBlank() } ?: stringResource(R.string.view_all_title)
    val isWatchedViewAll = parentId == WATCHED_VIEW_ALL_PARENT_ID
    val isWatchedEpisodeViewAll = isWatchedViewAll && contentType == ContentType.EPISODES
    val isMovieOrSeriesContent = contentType == ContentType.MOVIES ||
        contentType == ContentType.SERIES ||
        contentType == ContentType.MOVIES_GENRE ||
        contentType == ContentType.TVSHOWS_GENRE

    DisposableEffect(Unit) {
        val unregister = TvRemoteBus.registerSettingsHandler {
            if (!isWatchedEpisodeViewAll) {
                showSortSheet = true
            }
        }
        onDispose { unregister() }
    }
    val filterSignature = remember(
        uiState.sortBy,
        uiState.sortOrder,
        uiState.selectedGenres
    ) {
        listOf(
            uiState.sortBy,
            uiState.sortOrder,
            uiState.selectedGenres.toList().sorted().joinToString("|")
        ).joinToString("::")
    }
    var lastAppliedFilterSignature by rememberSaveable(contentType, parentId, genreId) {
        mutableStateOf(filterSignature)
    }
    val genreIncludeItemTypes = remember(contentType, isWatchedViewAll) {
        if (isWatchedViewAll) {
            null
        } else when (contentType) {
            ContentType.MOVIES, ContentType.MOVIES_GENRE -> "Movie"
            ContentType.SERIES, ContentType.TVSHOWS_GENRE -> "Series"
            ContentType.ALL -> "Movie,Series"
            ContentType.EPISODES -> null
        }
    }
    var serverGenres by rememberSaveable(contentType, parentId, genreId) {
        mutableStateOf(emptyList<String>())
    }
    LaunchedEffect(contentType, parentId, genreId, genreIncludeItemTypes) {
        if (genreIncludeItemTypes == null) {
            serverGenres = emptyList()
        } else {
            mediaRepository.getFilteredGenres(
                parentId = parentId,
                includeItemTypes = genreIncludeItemTypes
            ).fold(
                onSuccess = { genres ->
                    serverGenres = genres.mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) }
                },
                onFailure = {
                    serverGenres = emptyList()
                }
            )
        }
    }
    val availableGenres = remember(serverGenres, uiState.selectedGenres) {
        serverGenres
            .plus(uiState.selectedGenres)
            .distinct()
            .sorted()
    }
    val displayItems = remember(items, uiState.selectedGenres) {
        val filteredItems = if (uiState.selectedGenres.size > 1) {
            items.filter { item ->
                val itemGenres = item.genres.orEmpty().toSet()
                uiState.selectedGenres.all { genre -> itemGenres.contains(genre) }
            }
        } else {
            items
        }
        filteredItems.distinctBy(::viewAllItemKey)
    }
    val headerTotalCount = uiState.totalItems

    // Load initial data
    LaunchedEffect(contentType, parentId, genreId) {
        viewModel.ensureItemsLoaded(contentType, parentId, genreId)
    }

    LaunchedEffect(userDataRefreshEvent, contentType, parentId, genreId) {
        if (userDataRefreshEvent == null || !contentType.includesSeriesItems()) {
            return@LaunchedEffect
        }
        viewModel.loadItems(contentType, parentId, refresh = true, genreId = genreId)
    }

    LaunchedEffect(filterSignature) {
        if (lastAppliedFilterSignature != filterSignature) {
            gridState.scrollToItem(0)
            lastAppliedFilterSignature = filterSignature
        }
    }

    LaunchedEffect(
        gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index,
        items.size
    ) {
        val lastVisibleIndex = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        val loadMore = when {
            items.isEmpty() -> true
            else -> lastVisibleIndex >= displayItems.size - 5
        }

        if (loadMore && uiState.hasMorePages && !uiState.isLoading) {
            viewModel.loadMoreItems(contentType, parentId, genreId)
        }
    }

    LaunchedEffect(
        noImageMode,
        bannerListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index,
        items.size
    ) {
        if (!noImageMode && !useBannerStyle) return@LaunchedEffect
        val lastVisibleIndex = bannerListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (lastVisibleIndex >= displayItems.size - 5 && uiState.hasMorePages && !uiState.isLoading) {
            viewModel.loadMoreItems(contentType, parentId, genreId)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
                color = Color.Black
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = resolvedTitle,
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (headerTotalCount > 0) {
                            Text(
                                text = stringResource(R.string.view_all_count, displayItems.size, headerTotalCount),
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                when {
                    uiState.isLoading && items.isEmpty() -> {
                        if (noImageMode || useBannerStyle) {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    top = 16.dp,
                                    end = 16.dp,
                                    bottom = 120.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(12) {
                                    SkeletonBannerCard()
                                }
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(gridColumns),
                                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(15) {
                                    SkeletonPosterCard()
                                }
                            }
                        }
                    }
                    
                    uiState.error != null && items.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(32.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.view_all_error_title),
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = uiState.error ?: stringResource(R.string.view_all_error_message),
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                                Button(
                                    onClick = { viewModel.loadItems(contentType, parentId, refresh = true, genreId = genreId) },
                                    modifier = Modifier.padding(top = 24.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF0080FF)
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        stringResource(R.string.try_again),
                                        color = Color.White,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                    
                    displayItems.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = stringResource(R.string.view_all_empty_title),
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = stringResource(R.string.view_all_empty_message),
                                    color = Color.White.copy(alpha = 0.6f),
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                    
                    else -> {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (noImageMode) {
                                LazyColumn(
                                    state = bannerListState,
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        top = 16.dp,
                                        end = 16.dp,
                                        bottom = 120.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(
                                        items = displayItems,
                                        key = ::viewAllItemKey
                                    ) { item ->
                                        val displayName = if (item.type == "Episode" && !item.seriesName.isNullOrBlank()) {
                                            item.seriesName!!
                                        } else {
                                            item.name ?: stringResource(R.string.search_result_unknown_title)
                                        }
                                        val isFolder = item.type.equals("Folder", ignoreCase = true) ||
                                            item.type.equals("CollectionFolder", ignoreCase = true)
                                        if (isFolder) {
                                            NoImageBannerFolderCard(
                                                item = item,
                                                displayName = displayName,
                                                itemCount = item.childCount ?: item.recursiveItemCount,
                                                onClick = { onItemClick(item) }
                                            )
                                        } else {
                                            NoImageBannerItemCard(
                                                item = item,
                                                displayName = displayName,
                                                onClick = { onItemClick(item) }
                                            )
                                        }
                                    }
                                    if (uiState.isLoading && displayItems.isNotEmpty()) {
                                        item {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(16.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                CircularProgressIndicator(
                                                    color = Color(0xFF0080FF),
                                                    modifier = Modifier.size(24.dp),
                                                    strokeWidth = 3.dp
                                                )
                                            }
                                        }
                                    }
                                }
                            } else if (useBannerStyle) {
                                LazyColumn(
                                    state = bannerListState,
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        top = 16.dp,
                                        end = 16.dp,
                                        bottom = 120.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(
                                        items = displayItems,
                                        key = ::viewAllItemKey
                                    ) { item ->
                                        if (isMovieOrSeriesContent && !isWatchedViewAll) {
                                            MediaInfoBannerCard(
                                                item = item,
                                                mediaRepository = mediaRepository,
                                                onClick = { onItemClick(item) }
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier.fillMaxWidth(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                LibraryItemCard(
                                                    item = item,
                                                    mediaRepository = mediaRepository,
                                                    useLandscapeLayout = true,
                                                    onClick = { onItemClick(item) }
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(gridColumns),
                                    state = gridState,
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        top = 16.dp,
                                        end = 16.dp,
                                        bottom = 120.dp
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(
                                        items = displayItems,
                                        key = ::viewAllItemKey
                                    ) { item ->
                                        if (isWatchedEpisodeViewAll) {
                                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                                LibraryItemCard(
                                                    item = item,
                                                    mediaRepository = mediaRepository,
                                                    disableImageEnhancers = true,
                                                    watchedFeedStyle = true,
                                                    onClick = { onItemClick(item) }
                                                )
                                            }
                                        } else {
                                            PosterCard(
                                                item = item,
                                                mediaRepository = mediaRepository,
                                                watchedViewAll = isWatchedViewAll,
                                                expandToBackdrop = isMovieOrSeriesContent,
                                                onClick = { onItemClick(item) }
                                            )
                                        }
                                    }

                                    if (uiState.hasMorePages) {
                                        item(span = { GridItemSpan(maxLineSpan) }) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(24.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (uiState.isLoading) {
                                                    CircularProgressIndicator(
                                                        color = Color(0xFF0080FF),
                                                        modifier = Modifier.size(28.dp),
                                                        strokeWidth = 3.dp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            androidx.compose.animation.AnimatedVisibility(
                                visible = uiState.isLoading && displayItems.isNotEmpty(),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 8.dp),
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                Surface(
                                    color = Color(0xCC111111),
                                    shape = RoundedCornerShape(999.dp),
                                    tonalElevation = 2.dp
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = Color(0xFF0080FF),
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = stringResource(R.string.loading),
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!isWatchedEpisodeViewAll) {
            SortFAB(
                onClick = { showSortSheet = true },
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }

        if (showSortSheet && !isWatchedEpisodeViewAll) {
            SortBottomSheet(
                currentSortBy = uiState.sortBy,
                currentSortOrder = uiState.sortOrder,
                currentDisplayStyle = displayStyle,
                onDisplayStyleSelected = { style -> preferences.setViewAllDisplayStyle(style) },
                availableGenres = availableGenres,
                selectedGenres = uiState.selectedGenres,
                onSortSelected = { sortBy, sortOrder ->
                    viewModel.setSort(sortBy, sortOrder, contentType, parentId, genreId)
                },
                onGenreToggle = { genre ->
                    viewModel.toggleGenreFilter(genre, contentType, parentId, genreId)
                },
                onClearFilters = { viewModel.clearFilters(contentType, parentId, genreId) },
                onDismiss = { showSortSheet = false }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecentlyAddedCard(
    item: BaseItemDto,
    mediaRepository: MediaRepository,
    onClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val disablePosterEnhancers = DisableEmbyPosterEnhancers()
    var imageUrl by remember(item.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(item.id, disablePosterEnhancers) {
        val itemId = item.id
        if (itemId != null) {
            try {
                val actualItemId = if (item.type == "Episode" && !item.seriesId.isNullOrBlank()) {
                    item.seriesId ?: itemId
                } else {
                    itemId
                }

                val url = mediaRepository.getImageUrl(
                    itemId = actualItemId,
                    width = 200,
                    height = 300,
                    quality = 90,
                    enableImageEnhancers = !disablePosterEnhancers
                ).first()
                imageUrl = url
            } catch (e: Exception) {
            }
        }
    }

    Card(
        modifier = Modifier
            .width(120.dp)
            .height(180.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        onClick = onClick
    ) {
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Color.Gray.copy(alpha = 0.3f),
                        RoundedCornerShape(8.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.name?.take(2)?.uppercase() ?: stringResource(R.string.view_all_unknown_initial),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.8f)
                            )
                        )
                    )
                    .padding(8.dp)
            ) {
                Text(
                    text = item.name ?: stringResource(R.string.search_result_unknown_title),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PosterCard(
    item: BaseItemDto,
    mediaRepository: MediaRepository,
    watchedViewAll: Boolean = false,
    expandToBackdrop: Boolean = false,
    onClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val disablePosterEnhancers = DisableEmbyPosterEnhancers()
    var imageUrl by remember(item.id, watchedViewAll) { mutableStateOf<String?>(null) }
    var backdropUrl by remember(item.id) { mutableStateOf<String?>(null) }
    var isLoading by remember(item.id, watchedViewAll) { mutableStateOf(true) }
    var isFocused by remember(item.id) { mutableStateOf(false) }
    var fetchedStreams by remember(item.id) { mutableStateOf<List<MediaStream>?>(null) }
    var fetchedHeight by remember(item.id) { mutableStateOf<Int?>(null) }

    LaunchedEffect(item.id, disablePosterEnhancers, watchedViewAll) {
        val itemId = item.id
        if (itemId != null) {
            try {
                val actualItemId = if (item.type == "Episode" && !item.seriesId.isNullOrBlank()) {
                    item.seriesId ?: itemId
                } else {
                    itemId
                }

                val url = mediaRepository.getImageUrl(
                    itemId = actualItemId,
                    width = 300,
                    height = 450,
                    quality = 90,
                    enableImageEnhancers = !disablePosterEnhancers && !watchedViewAll
                ).first()
                imageUrl = url
                isLoading = false
            } catch (e: Exception) {
                imageUrl = null
                isLoading = false
            }
        }
    }

    LaunchedEffect(item.id, isFocused, expandToBackdrop) {
        if (!expandToBackdrop || !isFocused || backdropUrl != null) return@LaunchedEffect
        val itemId = item.id ?: return@LaunchedEffect
        backdropUrl = runCatching {
            mediaRepository.getImageUrl(
                itemId = itemId,
                imageType = "Backdrop",
                width = 960,
                height = 540,
                quality = 90
            ).first()
        }.getOrNull()
    }

    LaunchedEffect(item.id, isFocused, expandToBackdrop) {
        if (!expandToBackdrop || !isFocused || fetchedStreams != null) return@LaunchedEffect
        val itemId = item.id ?: return@LaunchedEffect
        runCatching {
            val details = mediaRepository.getItemById(itemId).getOrNull()
            var streams = details?.mediaStreams.orEmpty()
            var height = details?.height
            if (streams.isEmpty() && details?.type == "Series") {
                val firstEpisodeId = mediaRepository.getEpisodes(seriesId = itemId)
                    .getOrNull()
                    ?.firstOrNull()
                    ?.id
                if (!firstEpisodeId.isNullOrBlank()) {
                    val episodeDetails = mediaRepository.getItemById(firstEpisodeId).getOrNull()
                    streams = episodeDetails?.mediaStreams.orEmpty()
                    height = episodeDetails?.height ?: height
                }
            }
            fetchedStreams = streams
            fetchedHeight = height
        }
    }

    val displayName = if (item.type == "Episode" && !item.seriesName.isNullOrBlank()) {
        item.seriesName!!
    } else {
        item.name ?: stringResource(R.string.search_result_unknown_title)
    }

    val streams = fetchedStreams ?: item.mediaStreams
    val videoStream = streams?.firstOrNull { it.type.equals("Video", ignoreCase = true) }
    val audioStream = streams?.firstOrNull { it.type.equals("Audio", ignoreCase = true) }
    val fileName = extractMediaFileName(item.path)
    val fileQualityBadge = detectFileResolution(fileName)
    val fileHdrBadge = detectFileHdr(fileName)
    val fileVideoCodecBadge = detectFileVideoCodec(fileName)
    val fileSpatialBadge = detectFileSpatialAudio(fileName)
    val fileAudioCodecBadge = detectFileAudioCodec(fileName)
    val effectiveHeight = videoStream?.height ?: fetchedHeight ?: item.height
    val effectiveWidth = videoStream?.width ?: item.width
    val qualityBadge = when {
        effectiveHeight == null -> fileQualityBadge
        effectiveHeight >= 2160 -> "4K"
        effectiveHeight >= 1440 -> "1440p"
        effectiveHeight >= 1080 -> "1080p"
        effectiveHeight >= 720 -> "720p"
        effectiveWidth != null && effectiveWidth >= 1280 -> "720p"
        else -> "SD"
    }
    val hdrBadge = videoStream?.let { stream ->
        when {
            CodecCapabilityManager.isDolbyVision(stream) -> "DV"
            CodecCapabilityManager.detectHDRFormat(stream).contains("HDR10+", ignoreCase = true) -> "HDR10+"
            CodecCapabilityManager.detectHDRFormat(stream).contains("HDR", ignoreCase = true) -> "HDR"
            else -> null
        }
    } ?: fileHdrBadge
    val videoCodecBadge = videoStream?.codec?.let { codec ->
        when (codec.uppercase()) {
            "HEVC", "H265", "H.265" -> "265"
            "H264", "AVC", "H.264" -> "264"
            "AV1" -> "AV1"
            "VP9" -> "VP9"
            else -> codec.uppercase()
        }
    } ?: fileVideoCodecBadge
    val spatialBadge = audioStream?.let { stream ->
        val spatial = CodecCapabilityManager.detectSpatialAudio(
            codec = stream.codec.orEmpty(),
            channels = stream.channels ?: 0,
            channelLayout = stream.channelLayout,
            title = stream.title,
            profile = stream.profile
        )
        when {
            spatial.contains("Atmos", ignoreCase = true) -> "ATMOS"
            spatial.contains("DTS:X", ignoreCase = true) -> "DTS-X"
            spatial.contains("Dolby", ignoreCase = true) -> "DOLBY"
            else -> null
        }
    } ?: fileSpatialBadge
    val audioCodecBadge = audioStream?.codec?.let { codec ->
        when (codec.uppercase()) {
            "EAC3", "E-AC-3", "EC-3" -> "DDP"
            "AC3", "AC-3" -> "DD"
            "TRUEHD" -> "TRUEHD"
            "DTSHD" -> "DTS-HD"
            "DTS" -> "DTS"
            else -> codec.uppercase()
        }
    } ?: fileAudioCodecBadge
    val containerBadge = CodecUtils.getContainerFormat(item)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val baseWidth = maxWidth
        val expanded = expandToBackdrop && isFocused
        val cardWidth = baseWidth
        val cardHeight = baseWidth * 1.5f

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            WarmImageUrl(imageUrl = imageUrl, allowRgb565 = true)

            Card(
                modifier = Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .onFocusChanged { isFocused = it.isFocused }
                    .graphicsLayer {
                        val scale = if (isFocused && !expandToBackdrop) 1.07f else 1f
                        scaleX = scale
                        scaleY = scale
                    }
                    .border(
                        width = if (isFocused) 2.5.dp else 0.dp,
                        color = if (isFocused) Color.White else Color.Transparent,
                        shape = RoundedCornerShape(16.dp)
                    ),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.Transparent
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            onClick = onClick
        ) {
            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF141414))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1.15f)
                            .background(Color(0xFF1E1E1E)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!backdropUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(backdropUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = displayName,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                                placeholder = null,
                                error = null,
                                fallback = null
                            )
                        } else {
                            Text(
                                text = displayName.take(2).uppercase(),
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = displayName,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            TechBadge(
                                value = qualityBadge,
                                icon = Icons.Rounded.HighQuality,
                                accent = Color(0xFFFFC857)
                            )
                            TechBadge(
                                value = hdrBadge,
                                icon = Icons.Rounded.Star,
                                accent = if (hdrBadge == "DV") Color(0xFFB388FF) else Color(0xFFFF9F43)
                            )
                            TechBadge(
                                value = videoCodecBadge,
                                icon = Icons.Rounded.Movie,
                                accent = Color(0xFF5DD39E)
                            )
                            TechBadge(
                                value = spatialBadge,
                                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                accent = Color(0xFFFF6B81)
                            )
                            TechBadge(
                                value = audioCodecBadge,
                                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                accent = Color(0xFF64B5F6)
                            )
                            TechBadge(
                                value = containerBadge,
                                icon = null,
                                accent = Color.White.copy(alpha = 0.75f)
                            )
                        }
                        item.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                            Text(
                                text = overview,
                                color = Color.White.copy(alpha = 0.86f),
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize()
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(imageUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = displayName,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        placeholder = null,
                        error = null,
                        fallback = null
                    )

                    if (imageUrl == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFF1A1A2E),
                                            Color(0xFF16213E)
                                        )
                                    ),
                                    shape = RoundedCornerShape(16.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    color = Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = displayName.take(2).uppercase(),
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    val itemCount = when {
                        item.type == "Series" -> {
                            when {
                                item.userData?.unplayedItemCount != null -> item.userData?.unplayedItemCount
                                item.episodeCount != null && item.episodeCount!! > 0 -> item.episodeCount
                                item.recursiveItemCount != null && item.recursiveItemCount!! > 0 -> item.recursiveItemCount
                                item.childCount != null && item.childCount!! > 0 -> item.childCount
                                else -> null
                            }
                        }
                        else -> null
                    }

                    val isFullyWatched = item.type == "Series" &&
                        item.userData?.unplayedItemCount == 0

                    itemCount?.takeIf { it > 0 && !watchedViewAll }?.let { count ->
                        PosterCountBadge(
                            count = count,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 4.dp)
                        )
                    }

                    if (!watchedViewAll && (isFullyWatched || (itemCount == null && item.userData?.played == true))) {
                        WatchedIndicatorBadge(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = displayName,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            lineHeight = 16.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        )

        item.productionYear?.let { year ->
            Text(
                text = year.toString(),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        }
    }
}

@Composable
private fun SkeletonPosterCard() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.05f),
                            Color.White.copy(alpha = 0.02f)
                        )
                    ),
                    shape = RoundedCornerShape(16.dp)
                )
        )

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .height(13.dp)
                .background(
                    color = Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(6.dp)
                )
        )

        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth(0.4f)
                .height(11.dp)
                .background(
                    color = Color.White.copy(alpha = 0.05f),
                    shape = RoundedCornerShape(5.dp)
                )
        )
    }
}

@Composable
private fun SortFAB(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier
            .navigationBarsPadding()
            .padding(end = 20.dp, bottom = 20.dp)
            .size(56.dp),
        containerColor = Color(0xFF1A1A1A),
        contentColor = Color.White,
        elevation = FloatingActionButtonDefaults.elevation(
            defaultElevation = 8.dp,
            pressedElevation = 12.dp
        )
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.Sort,
            contentDescription = stringResource(R.string.view_all_sort),
            modifier = Modifier.size(24.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SortBottomSheet(
    currentSortBy: String,
    currentSortOrder: String,
    currentDisplayStyle: String,
    onDisplayStyleSelected: (String) -> Unit,
    availableGenres: List<String>,
    selectedGenres: Set<String>,
    onSortSelected: (String, String) -> Unit,
    onGenreToggle: (String) -> Unit,
    onClearFilters: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0F0F0F),
        scrimColor = Color.Black.copy(alpha = 0.7f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = Color.White.copy(alpha = 0.4f)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 24.dp)
            ) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    color = Color(0xFF0080FF).copy(alpha = 0.15f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = null,
                            tint = Color(0xFF0080FF),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                Text(
                    text = stringResource(R.string.view_all_sort_and_filter),
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            val sortOptions = listOf(
                SortOption("DateCreated", "Descending"),
                SortOption("SortName", "Ascending"),
                SortOption("SortName", "Descending"),
                SortOption("ProductionYear", "Descending"),
                SortOption("ProductionYear", "Ascending"),
                SortOption("CommunityRating", "Descending"),
                SortOption("CommunityRating", "Ascending")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                sortOptions.forEach { option ->
                    MediaFilterChip(
                        label = stringResource(sortOptionLabelRes(option.sortBy, option.sortOrder)),
                        isSelected = currentSortBy == option.sortBy && currentSortOrder == option.sortOrder,
                        onClick = { onSortSelected(option.sortBy, option.sortOrder) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.view_all_display_style),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val styleOptions = listOf(
                    Preferences.VIEW_ALL_STYLE_LARGE to R.string.view_all_display_style_large,
                    Preferences.VIEW_ALL_STYLE_MEDIUM to R.string.view_all_display_style_medium,
                    Preferences.VIEW_ALL_STYLE_SMALL to R.string.view_all_display_style_small,
                    Preferences.VIEW_ALL_STYLE_BANNER to R.string.view_all_display_style_banner
                )
                styleOptions.forEach { (style, labelRes) ->
                    MediaFilterChip(
                        label = stringResource(labelRes),
                        isSelected = currentDisplayStyle == style,
                        onClick = { onDisplayStyleSelected(style) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(36.dp),
                        color = Color(0xFFFF9F43).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.LocalOffer,
                                contentDescription = null,
                                tint = Color(0xFFFF9F43),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = stringResource(R.string.view_all_genres),
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (selectedGenres.isNotEmpty()) {
                    TextButton(onClick = onClearFilters) {
                        Text(
                            text = stringResource(R.string.view_all_clear_filters),
                            color = Color(0xFF3AA0FF)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (availableGenres.isEmpty()) {
                Text(
                    text = stringResource(R.string.view_all_no_genres),
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 14.sp
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    availableGenres.forEach { genre ->
                        MediaFilterChip(
                            label = genre,
                            isSelected = selectedGenres.contains(genre),
                            onClick = { onGenreToggle(genre) }
                        )
                    }
                }
            }
        }
    }
}

private data class SortOption(
    val sortBy: String,
    val sortOrder: String
)

@Composable
private fun MediaInfoBannerCard(
    item: BaseItemDto,
    mediaRepository: MediaRepository,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val unknownTitle = stringResource(R.string.search_result_unknown_title)
    var posterUrl by remember(item.id) { mutableStateOf<String?>(null) }
    var isFocused by remember(item.id) { mutableStateOf(false) }

    LaunchedEffect(item.id) {
        posterUrl = item.id?.let { id ->
            runCatching {
                mediaRepository.getImageUrl(
                    itemId = id,
                    imageType = "Primary",
                    width = 320,
                    height = 480,
                    quality = 90
                ).first()
            }.getOrNull()
        }
    }

    val metaParts = buildList {
        item.productionYear?.let { add(it.toString()) }
        CodecUtils.formatRuntime(item.runTimeTicks).takeIf { it.isNotBlank() }?.let { add(it) }
        item.communityRating?.let { add("$it ★") }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .graphicsLayer {
                val scale = if (isFocused) 1.02f else 1f
                scaleX = scale
                scaleY = scale
            }
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(14.dp)
            ),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141414)),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1E1E1E)),
                contentAlignment = Alignment.Center
            ) {
                if (!posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(posterUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = item.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        placeholder = null,
                        error = null,
                        fallback = null
                    )
                } else {
                    Text(
                        text = item.name?.take(2)?.uppercase() ?: "?",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.name ?: unknownTitle,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString("  •  "),
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    item.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                        Text(
                            text = overview,
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MediaInfoBadge("视频", CodecUtils.getVideoCodecInfo(item))
                    MediaInfoBadge("分辨率", CodecUtils.getResolutionInfo(item))
                    MediaInfoBadge("格式", CodecUtils.getContainerFormat(item))
                    MediaInfoBadge("音频", CodecUtils.getAudioCodecInfo(item))
                }
            }
        }
    }
}

@Composable
private fun TechBadge(
    value: String?,
    icon: ImageVector?,
    accent: Color
) {
    val text = value?.takeIf { it.isNotBlank() } ?: return
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(10.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
            }
            Text(
                text = text.uppercase(),
                color = accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MediaInfoBadge(label: String, value: String?) {
    val text = value?.takeIf { it.isNotBlank() } ?: return
    Surface(
        color = Color.White.copy(alpha = 0.07f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text(
                text = "$label ",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 11.sp
            )
            Text(
                text = text,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun extractMediaFileName(path: String?): String? {
    val value = path?.trim()?.takeIf { it.isNotBlank() } ?: return null
    return value.substringAfterLast('/').substringAfterLast('\\')
        .substringBeforeLast('.')
        .takeIf { it.isNotBlank() }
}

private fun detectFileResolution(fileName: String?): String? {
    val name = fileName ?: return null
    val match = Regex("""(?i)(?:^|[.\s_\-])(2160p|4k|1440p|1080p|720p|576p|480p)(?:[.\s_\-]|$)""")
        .find(name)
        ?.groupValues
        ?.getOrNull(1)
        ?: return null
    return when (match.lowercase()) {
        "2160p", "4k" -> "4K"
        else -> match.lowercase()
    }
}

private fun detectFileHdr(fileName: String?): String? {
    val name = fileName ?: return null
    return when {
        Regex("""(?i)(dolby[.\s_\-]?vision|dovi|\bdv\b)""").containsMatchIn(name) -> "DV"
        Regex("""(?i)hdr10\+""").containsMatchIn(name) -> "HDR10+"
        Regex("""(?i)hdr""").containsMatchIn(name) -> "HDR"
        else -> null
    }
}

private fun detectFileVideoCodec(fileName: String?): String? {
    val name = fileName ?: return null
    return when {
        Regex("""(?i)(x265|h\.?265|hevc)""").containsMatchIn(name) -> "265"
        Regex("""(?i)(x264|h\.?264|avc)""").containsMatchIn(name) -> "264"
        Regex("""(?i)av1""").containsMatchIn(name) -> "AV1"
        Regex("""(?i)vp9""").containsMatchIn(name) -> "VP9"
        else -> null
    }
}

private fun detectFileSpatialAudio(fileName: String?): String? {
    val name = fileName ?: return null
    return when {
        Regex("""(?i)atmos""").containsMatchIn(name) -> "ATMOS"
        Regex("""(?i)dts[.\s_\-]?x""").containsMatchIn(name) -> "DTS-X"
        Regex("""(?i)dolby""").containsMatchIn(name) &&
            !Regex("""(?i)vision""").containsMatchIn(name) -> "DOLBY"
        else -> null
    }
}

private fun detectFileAudioCodec(fileName: String?): String? {
    val name = fileName ?: return null
    return when {
        Regex("""(?i)truehd""").containsMatchIn(name) -> "TRUEHD"
        Regex("""(?i)dts[.\s_\-]?hd""").containsMatchIn(name) -> "DTS-HD"
        Regex("""(?i)\bdts\b""").containsMatchIn(name) -> "DTS"
        Regex("""(?i)(ddp|eac3|e-ac-3|dd\+)""").containsMatchIn(name) -> "DDP"
        Regex("""(?i)\bdd\b""").containsMatchIn(name) -> "DD"
        Regex("""(?i)\baac\b""").containsMatchIn(name) -> "AAC"
        Regex("""(?i)\bflac\b""").containsMatchIn(name) -> "FLAC"
        else -> null
    }
}

private fun viewAllItemKey(item: BaseItemDto): String {
    return item.id ?: "${item.name}_${item.type}_${item.seriesId}_${item.indexNumber ?: 0}"
}

private fun ContentType.includesSeriesItems(): Boolean {
    return this == ContentType.SERIES ||
        this == ContentType.TVSHOWS_GENRE ||
        this == ContentType.ALL
}

@StringRes
private fun sortOptionLabelRes(sortBy: String, sortOrder: String): Int {
    return when (sortBy to sortOrder) {
        "DateCreated" to "Descending" -> R.string.view_all_sort_recently_added
        "SortName" to "Ascending" -> R.string.view_all_sort_name_az
        "SortName" to "Descending" -> R.string.view_all_sort_name_za
        "ProductionYear" to "Descending" -> R.string.view_all_sort_year_newest
        "ProductionYear" to "Ascending" -> R.string.view_all_sort_year_oldest
        "CommunityRating" to "Descending" -> R.string.view_all_sort_rating_high
        "CommunityRating" to "Ascending" -> R.string.view_all_sort_rating_low
        else -> R.string.view_all_sort_recently_added
    }
}