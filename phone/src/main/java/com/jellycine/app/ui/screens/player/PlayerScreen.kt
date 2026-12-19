package com.jellycine.app.ui.screens.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import com.jellycine.shared.R
import com.jellycine.app.ui.screens.player.PlayerViewModel
import com.jellycine.data.model.AudioTranscodeMode
import com.jellycine.data.model.BaseItemDto
import com.jellycine.player.core.SkippableSegmentAction
import com.jellycine.player.core.SkippableSegmentType
import com.jellycine.player.core.findActiveSkippableSegment
import com.jellycine.player.discord.NowPlayingInfo
import com.jellycine.player.preferences.PlayerPreferences
import com.jellycine.app.discord.DiscordRpcEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.jellycine.data.repository.MediaRepositoryProvider
import com.jellycine.data.repository.EpisodeNavigationIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Player state data class to group related states
 */
data class PlayerUiState(
    val controlsVisible: Boolean = true,
    val currentPosition: Long = 0L,
    val bufferedPosition: Long = 0L,
    val cacheSpeed: Long = 0L,
    val isPlaying: Boolean = false,
    val volumeLevel: Float? = null,
    val brightnessLevel: Float? = null,
    val seekPosition: String? = null,
    val seekSide: SeekSide = SeekSide.CENTER,
    val zoomIndicatorScale: Float? = null,
    val videoScale: Float = 1f,
    val videoOffsetX: Float = 0f,
    val videoOffsetY: Float = 0f,
    val slideSeekState: SlideSeekState? = null,
    val longPressSpeed: Float? = null
)

/**
 * Player Screen with proper immersive mode and gestures
 */
@UnstableApi
@Composable
fun PlayerScreen(
    mediaId: String,
    initialItemDetails: BaseItemDto? = null,
    remoteMediaUrl: String? = null,
    remoteMediaTitle: String? = null,
    preferredAudioStreamIndex: Int? = null,
    preferredSubtitleStreamIndex: Int? = null,
    preferredMediaSourceId: String? = null,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel(),
    onPreferredStreamIndexesChanged: (Int?, Int?) -> Unit = { _, _ -> },
    onBackPressed: (() -> Unit)? = null,
    onPlaybackCompleted: ((String) -> Unit)? = null,
    previousEpisodeId: String? = null,
    onWatchPreviousEpisode: ((String) -> Unit)? = null,
    nextEpisodeId: String? = null,
    onWatchNextEpisode: ((String) -> Unit)? = null,
    liveChannelDrawerContent: (@Composable (onDismiss: () -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val currentView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Consolidated UI state
    var uiState by remember { mutableStateOf(PlayerUiState()) }
    var lifecycle by remember { mutableStateOf(Lifecycle.Event.ON_CREATE) }
    var autoHideKey by remember { mutableStateOf(0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var dismissedCreditsPrompt by remember(mediaId) { mutableStateOf(false) }
    val isLiveStream = mediaId.startsWith("iptv:")
    var showLiveChannelDrawer by remember { mutableStateOf(false) }

    BackHandler(enabled = showLiveChannelDrawer) {
        showLiveChannelDrawer = false
    }

    val hideSystemBars: () -> Unit = {
        (context as? Activity)?.let { act ->
            val windowInsetsController = WindowCompat.getInsetsController(act.window, act.window.decorView)
            windowInsetsController?.apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
        Unit
    }

    // Helper function to reset auto-hide timer
    val resetAutoHideTimer = {
        autoHideKey++
        hideSystemBars()
    }

    val toggleOrientation = {
        (context as? Activity)?.let { act ->
            val isLandscape = act.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                act.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE ||
                act.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            if (isLandscape) {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                Toast.makeText(
                    context,
                    context.getString(R.string.player_orientation_switched_portrait),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                Toast.makeText(
                    context,
                    context.getString(R.string.player_orientation_switched_landscape),
                    Toast.LENGTH_SHORT
                ).show()
            }
            hideSystemBars()
        }
        Unit
    }

    val toggleAutoRotation = {
        (context as? Activity)?.let { act ->
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            Toast.makeText(
                context,
                context.getString(R.string.player_orientation_switched_sensor),
                Toast.LENGTH_SHORT
            ).show()
            hideSystemBars()
        }
        Unit
    }

    // Dialog states
    var showAudioTrackDialog by remember { mutableStateOf(false) }
    var showSubtitleTrackDialog by remember { mutableStateOf(false) }
    var showSubtitleSettingsDialog by remember { mutableStateOf(false) }
    var showStreamingQualityDialog by remember { mutableStateOf(false) }
    var showAudioTranscodingDialog by remember { mutableStateOf(false) }
    var pendingStreamingQualitySelection by remember { mutableStateOf<String?>(null) }
    var showMediaInfo by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSkipIntroDialog by remember { mutableStateOf(false) }
    var pendingSkipToast by remember { mutableStateOf<Pair<Long, String>?>(null) }
    LaunchedEffect(pendingSkipToast) {
        val message = pendingSkipToast?.second ?: return@LaunchedEffect
        delay(3000L)
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var isDeletingMedia by remember { mutableStateOf(false) }
    var mediaInfoSnapshot by remember { mutableStateOf<MediaMetadataInfo?>(null) }
    LaunchedEffect(showMediaInfo, viewModel) {
        if (showMediaInfo) {
            while (isActive) {
                mediaInfoSnapshot = viewModel.getMediaMetadataInfo()
                delay(1000)
            }
        } else {
            mediaInfoSnapshot = null
        }
    }

    // Player state from ViewModel
    val playerState by viewModel.playerState.collectAsState()

    val playerView = LocalView.current
    val activity = context as? Activity

    // Handle PiP actions from system overlay
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                when (intent?.getStringExtra(EXTRA_PIP_CONTROL)) {
                    PIP_ACTION_REWIND -> viewModel.seekBackward()
                    PIP_ACTION_PLAY_PAUSE -> viewModel.togglePlayPause()
                    PIP_ACTION_FORWARD -> viewModel.seekForward()
                }
            }
        }
        val filter = IntentFilter(ACTION_PIP_CONTROL)
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val updatePipParams = { isPlaying: Boolean ->
        activity?.let { act ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val hasPipFeature = act.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
                if (hasPipFeature) {
                    val rect = Rect()
                    playerView.getGlobalVisibleRect(rect)
                    val params = buildPipParams(act, viewModel, isPlaying, rect)
                    if (params != null) {
                        try {
                            act.setPictureInPictureParams(params)
                        } catch (e: Exception) {
                            // ignore
                        }
                    }
                }
            }
        }
        Unit
    }

    // Keep PiP actions and state updated whenever play/pause state changes
    LaunchedEffect(playerState.isPlaying) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            updatePipParams(playerState.isPlaying)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.let { act ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        act.setPictureInPictureParams(
                            PictureInPictureParams.Builder().setAutoEnterEnabled(false).build()
                        )
                    } catch (e: Exception) {
                        // ignore
                    }
                }
            }
        }
    }

    val enterPip = {
        activity?.let { act ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val hasPipFeature = act.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
                if (hasPipFeature) {
                    val rect = Rect()
                    playerView.getGlobalVisibleRect(rect)
                    val params = buildPipParams(act, viewModel, viewModel.isPlayingNow(), rect)
                    if (params != null) {
                        try {
                            act.enterPictureInPictureMode(params)
                        } catch (e: Exception) {
                            Toast.makeText(context, context.getString(R.string.player_pip_unsupported), Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    Toast.makeText(context, context.getString(R.string.player_pip_unsupported), Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(context, context.getString(R.string.player_pip_unsupported), Toast.LENGTH_SHORT).show()
            }
        }
        Unit
    }
    val preferredStreamIndexes by viewModel.preferredStreamIndexes.collectAsState()
    val sourceVideoHeight = viewModel.getSourceVideoHeight()
    val availableStreamingQualityOptions = remember(
        sourceVideoHeight,
        playerState.isVideoTranscodingAllowed
    ) {
        if (playerState.isVideoTranscodingAllowed) {
            PlayerPreferences.getStreamingQualityOptions(sourceVideoHeight)
        } else {
            listOf(PlayerPreferences.STREAMING_QUALITY_ORIGINAL)
        }
    }

    // System managers
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val playerPreferences = remember { PlayerPreferences(context) }
    val useDeviceVolumeInPlayer = remember { playerPreferences.isUseDeviceVolumeInPlayerEnabled() }
    val useDeviceBrightnessInPlayer = remember { playerPreferences.isUseDeviceBrightnessInPlayerEnabled() }

    // Store original values to restore on exit
    val originalVolume = remember { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }

    // Player-level brightness and volume (persistent)
    var playerBrightness by remember(useDeviceBrightnessInPlayer) {
        mutableStateOf(
            if (useDeviceBrightnessInPlayer) {
                readCurrentDeviceBrightness(context)
            } else {
                playerPreferences.getPlayerBrightness()
            }
        )
    }
    var playerVolume by remember(useDeviceVolumeInPlayer) {
        mutableStateOf(
            if (useDeviceVolumeInPlayer) {
                readCurrentDeviceVolume(audioManager)
            } else {
                playerPreferences.getPlayerVolume()
            }
        )
    }
    var currentStreamingQuality by remember { mutableStateOf(playerPreferences.getStreamingQuality()) }
    val skipIntroEnabled = remember { playerPreferences.isSkipIntroEnabled() }
    var currentAudioTranscodeMode by remember {
        mutableStateOf(playerPreferences.getAudioTranscodeMode())
    }
    val seekBackwardSeconds = playerPreferences.getSeekBackwardIntervalSeconds()
    val seekForwardSeconds = playerPreferences.getSeekForwardIntervalSeconds()
    val chapterMarkersEnabled = playerPreferences.areChapterMarkersEnabled()

    // Track initialized media so this screen can switch to a new episode in-place.
    val mediaRepository = remember { MediaRepositoryProvider.getInstance(context) }
    var currentPlayingMediaId by remember(mediaId) { mutableStateOf(mediaId) }
    var autoEpisodeNavIds by remember(currentPlayingMediaId) { mutableStateOf<EpisodeNavigationIds?>(null) }

    LaunchedEffect(currentPlayingMediaId, previousEpisodeId, nextEpisodeId) {
        if (previousEpisodeId.isNullOrBlank() || nextEpisodeId.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                try {
                    val navIds = mediaRepository.getEpisodeNavigationIds(currentPlayingMediaId)
                    autoEpisodeNavIds = navIds
                } catch (e: Exception) {
                    android.util.Log.w("PlayerScreen", "Failed to fetch episode nav ids: ${e.message}")
                }
            }
        }
    }

    val effectivePreviousEpisodeId = previousEpisodeId?.takeIf { it.isNotBlank() } ?: autoEpisodeNavIds?.previousEpisodeId
    val effectiveNextEpisodeId = nextEpisodeId?.takeIf { it.isNotBlank() } ?: autoEpisodeNavIds?.nextEpisodeId

    val effectiveOnWatchPreviousEpisode: () -> Unit = {
        val prevId = effectivePreviousEpisodeId
        if (!prevId.isNullOrBlank()) {
            if (onWatchPreviousEpisode != null) {
                onWatchPreviousEpisode.invoke(prevId)
            } else {
                currentPlayingMediaId = prevId
            }
        }
    }

    val effectiveOnWatchNextEpisode: () -> Unit = {
        val nxtId = effectiveNextEpisodeId
        if (!nxtId.isNullOrBlank()) {
            if (onWatchNextEpisode != null) {
                onWatchNextEpisode.invoke(nxtId)
            } else {
                currentPlayingMediaId = nxtId
            }
        }
    }

    val canWatchPreviousEpisode = !effectivePreviousEpisodeId.isNullOrBlank()
    val canWatchNextEpisode = !effectiveNextEpisodeId.isNullOrBlank()

    val effectiveOnPlaybackCompleted: ((String) -> Unit) = { completedId ->
        if (onPlaybackCompleted != null) {
            onPlaybackCompleted.invoke(completedId)
        } else if (!effectiveNextEpisodeId.isNullOrBlank()) {
            effectiveOnWatchNextEpisode()
        }
    }

    var initializedMediaId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val activity = context as? Activity
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            viewModel.releasePlayer()
        }
    }

    PlayerScreenEffects(
        context = context,
        currentView = currentView,
        lifecycleOwner = lifecycleOwner,
        mediaId = currentPlayingMediaId,
        initialItemDetails = if (currentPlayingMediaId == mediaId) initialItemDetails else null,
        remoteMediaUrl = remoteMediaUrl,
        remoteMediaTitle = remoteMediaTitle,
        preferredAudioStreamIndex = preferredAudioStreamIndex,
        preferredSubtitleStreamIndex = preferredSubtitleStreamIndex,
        preferredMediaSourceId = preferredMediaSourceId,
        viewModel = viewModel,
        onPlaybackCompleted = effectiveOnPlaybackCompleted,
        preferredStreamIndexes = preferredStreamIndexes,
        playerState = playerState,
        useDeviceVolumeInPlayer = useDeviceVolumeInPlayer,
        audioManager = audioManager,
        originalVolume = originalVolume,
        playerBrightness = playerBrightness,
        playerVolume = playerVolume,
        showAudioTrackDialog = showAudioTrackDialog,
        showSubtitleTrackDialog = showSubtitleTrackDialog,
        showStreamingQualityDialog = showStreamingQualityDialog,
        showAudioTranscodingDialog = showAudioTranscodingDialog,
        showMediaInfo = showMediaInfo,
        showSpeedDialog = showSpeedDialog,
        showSkipIntroDialog = showSkipIntroDialog,
        autoHideKey = autoHideKey,
        isScrubbing = isScrubbing,
        hideSystemBars = hideSystemBars,
        uiStateProvider = { uiState },
        onUiStateChange = { uiState = it },
        initializedMediaIdProvider = { initializedMediaId },
        onInitializedMediaIdChange = { initializedMediaId = it },
        onLifecycleChange = { lifecycle = it },
        onCurrentAudioTranscodeModeChange = { currentAudioTranscodeMode = it },
        onPreferredStreamIndexesChanged = onPreferredStreamIndexesChanged
    )

    // Discord Rich Presence
    DiscordRpcEffect(
        playerState = viewModel.playerState,
        mediaId = mediaId,
        seriesName = initialItemDetails?.seriesName,
        year = initialItemDetails?.productionYear,
        mediaType = when {
            initialItemDetails?.type.equals("Episode", ignoreCase = true) -> NowPlayingInfo.MediaType.EPISODE
            initialItemDetails?.type.equals("Audio", ignoreCase = true) -> NowPlayingInfo.MediaType.MUSIC
            else -> NowPlayingInfo.MediaType.MOVIE
        },
        imageUrlProvider = { viewModel.discordPosterUrl }
    )

    val hasPlaybackSettings = playerState.isVideoTranscodingAllowed ||
        playerState.isAudioTranscodingAllowed
    val playbackDuration = viewModel.getDuration()
    var autoSkippedIntroMediaId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(
        currentPlayingMediaId,
        playerState.hasStartedPlayback,
        playerState.customSkipIntroSeconds,
        playerState.introStartMs,
        playerState.introEndMs,
        skipIntroEnabled,
        playbackDuration,
        uiState.currentPosition
    ) {
        if (isLiveStream || !playerState.hasStartedPlayback || autoSkippedIntroMediaId == currentPlayingMediaId) {
            return@LaunchedEffect
        }
        val skipSec = playerState.customSkipIntroSeconds
        val currentPos = uiState.currentPosition
        if (skipSec > 0) {
            val targetMs = skipSec * 1000L
            val canJump = playbackDuration <= 0L || targetMs < playbackDuration - 10_000L
            if (canJump && currentPos in 0L until targetMs && currentPos < 15_000L) {
                autoSkippedIntroMediaId = currentPlayingMediaId
                viewModel.seekTo(targetMs)
                Toast.makeText(
                    context,
                    "已自动跳过片头 ${PlayerPreferences.formatSkipIntroDuration(skipSec)}",
                    Toast.LENGTH_SHORT
                ).show()
            } else if (currentPos >= targetMs) {
                autoSkippedIntroMediaId = currentPlayingMediaId
            }
        } else if (skipIntroEnabled) {
            val serverStart = playerState.introStartMs
            val serverEnd = playerState.introEndMs
            if (serverStart != null && serverEnd != null && serverEnd > serverStart) {
                val canJump = playbackDuration <= 0L || serverEnd < playbackDuration - 10_000L
                if (canJump && currentPos in serverStart until serverEnd && currentPos < serverStart + 10_000L) {
                    autoSkippedIntroMediaId = currentPlayingMediaId
                    viewModel.seekTo(serverEnd)
                    Toast.makeText(
                        context,
                        "已自动跳过片头",
                        Toast.LENGTH_SHORT
                    ).show()
                } else if (currentPos >= serverEnd) {
                    autoSkippedIntroMediaId = currentPlayingMediaId
                }
            }
        }
    }

    val activeSkippableSegment = remember(
        skipIntroEnabled,
        playerState.isLocked,
        playerState.customSkipIntroSeconds,
        playerState.recapStartMs,
        playerState.recapEndMs,
        playerState.introStartMs,
        playerState.introEndMs,
        playerState.creditsStartMs,
        playerState.creditsEndMs,
        playerState.previewStartMs,
        playerState.previewEndMs,
        playbackDuration,
        uiState.currentPosition
    ) {
        if (playerState.isLocked) {
            null
        } else {
            val serverSegment = if (skipIntroEnabled) {
                playerState.findActiveSkippableSegment(
                    positionMs = uiState.currentPosition,
                    durationMs = playbackDuration
                )
            } else {
                null
            }
            if (serverSegment != null) {
                serverSegment
            } else if (!isLiveStream && playerState.customSkipIntroSeconds > 0) {
                val targetMs = playerState.customSkipIntroSeconds * 1000L
                val canJump = playbackDuration <= 0L || targetMs < playbackDuration - 10_000L
                if (canJump && uiState.currentPosition in 0L until targetMs) {
                    SkippableSegmentAction(
                        type = SkippableSegmentType.INTRO,
                        startMs = 0L,
                        endMs = targetMs,
                        seekToMs = targetMs
                    )
                } else {
                    null
                }
            } else {
                null
            }
        }
    }
    val activeCreditsSegment = remember(
        activeSkippableSegment,
        canWatchNextEpisode,
        isLiveStream,
        playerState.isLocked,
        playerState.hasStartedPlayback,
        playerState.creditsStartMs,
        playerState.customSkipOutroSeconds,
        playbackDuration,
        uiState.currentPosition
    ) {
        if (!playerState.hasStartedPlayback || isLiveStream || playerState.isLocked) {
            null
        } else if (playerState.customSkipOutroSeconds > 0 && playbackDuration > 60_000L) {
            val customOutroMs = playerState.customSkipOutroSeconds * 1000L
            val outroStartMs = (playbackDuration - customOutroMs)
                .coerceAtLeast((playbackDuration * 0.5).toLong())
            if (uiState.currentPosition >= outroStartMs && uiState.currentPosition < playbackDuration) {
                SkippableSegmentAction(
                    type = SkippableSegmentType.CREDITS,
                    startMs = outroStartMs,
                    endMs = playbackDuration,
                    seekToMs = playbackDuration
                )
            } else {
                null
            }
        } else {
            val explicitCredits = activeSkippableSegment?.takeIf {
                it.type == SkippableSegmentType.CREDITS
            }
            val hasValidServerCredits = playerState.creditsStartMs != null &&
                playbackDuration > 60_000L &&
                playerState.creditsStartMs!! >= (playbackDuration * 0.65).toLong()
            if (explicitCredits != null) {
                explicitCredits
            } else if (
                canWatchNextEpisode &&
                !hasValidServerCredits &&
                playbackDuration > 120_000L &&
                uiState.currentPosition >= playbackDuration - 30_000L
            ) {
                SkippableSegmentAction(
                    type = SkippableSegmentType.CREDITS,
                    startMs = playbackDuration - 30_000L,
                    endMs = playbackDuration,
                    seekToMs = playbackDuration
                )
            } else {
                null
            }
        }
    }
    // canWatchPreviousEpisode & canWatchNextEpisode are calculated above from effective episode IDs

    LaunchedEffect(activeCreditsSegment?.startMs, activeCreditsSegment?.endMs) {
        if (activeCreditsSegment == null) {
            dismissedCreditsPrompt = false
        }
    }

    LaunchedEffect(
        initializedMediaId,
        effectiveNextEpisodeId,
        activeCreditsSegment != null,
        canWatchNextEpisode,
        dismissedCreditsPrompt,
        preferredStreamIndexes.audioStreamIndex,
        preferredStreamIndexes.subtitleStreamIndex
    ) {
        viewModel.updateNextEpisodeCache(
            context = context,
            nextEpisodeId = effectiveNextEpisodeId.takeIf {
                initializedMediaId == currentPlayingMediaId &&
                    activeCreditsSegment != null &&
                    canWatchNextEpisode &&
                    !dismissedCreditsPrompt
            },
            preferredAudioStreamIndex = preferredStreamIndexes.audioStreamIndex,
            preferredSubtitleStreamIndex = preferredStreamIndexes.subtitleStreamIndex
        )
    }

    val applyPlaybackSettingsSelection: (String, AudioTranscodeMode) -> Unit = applyPlaybackSettingsSelection@{ quality, audioMode ->
        val selectedQuality = quality.trim()
        val qualityChanged = selectedQuality.isNotEmpty() && selectedQuality != currentStreamingQuality
        val audioModeChanged = audioMode != currentAudioTranscodeMode

        pendingStreamingQualitySelection = null
        showStreamingQualityDialog = false
        showAudioTranscodingDialog = false

        if (selectedQuality.isEmpty()) return@applyPlaybackSettingsSelection

        playerPreferences.setStreamingQuality(selectedQuality)
        currentStreamingQuality = playerPreferences.getStreamingQuality()
        playerPreferences.setAudioTranscodeMode(audioMode)
        currentAudioTranscodeMode = playerPreferences.getAudioTranscodeMode()

        if (!qualityChanged && !audioModeChanged) {
            return@applyPlaybackSettingsSelection
        }

        val resumePositionMs = viewModel.getCurrentPosition()
        val shouldResumePlaying = viewModel.isPlayingNow()
        val preferredAudio = preferredStreamIndexes.audioStreamIndex
        val preferredSubtitle = preferredStreamIndexes.subtitleStreamIndex

        uiState = uiState.copy(controlsVisible = true)
        viewModel.releasePlayer()
        initializedMediaId = null
        viewModel.initializePlayer(
            context = context,
            mediaId = currentPlayingMediaId,
            initialItemDetails = if (currentPlayingMediaId == mediaId) initialItemDetails else null,
            preferredAudioStreamIndex = preferredAudio,
            preferredSubtitleStreamIndex = preferredSubtitle,
            preferredMediaSourceId = preferredMediaSourceId,
            initialSeekPositionMs = resumePositionMs,
            startPlayback = shouldResumePlaying
        )
        initializedMediaId = currentPlayingMediaId
    }

    val applyStreamingQualitySelection: (String) -> Unit = { selectedQuality ->
        if (!playerState.isVideoTranscodingAllowed) {
            pendingStreamingQualitySelection = null
            showAudioTranscodingDialog = false
            showStreamingQualityDialog = false
        } else {
            val selection = selectedQuality.trim()
            if (selection.isEmpty()) {
                pendingStreamingQualitySelection = null
                showAudioTranscodingDialog = false
                showStreamingQualityDialog = false
            } else {
                val needsAudioPrompt = playerState.isAudioTranscodingAllowed

                if (needsAudioPrompt) {
                    pendingStreamingQualitySelection = selection
                    showStreamingQualityDialog = false
                    showAudioTranscodingDialog = true
                } else {
                    applyPlaybackSettingsSelection(selection, currentAudioTranscodeMode)
                }
            }
        }
    }

    LaunchedEffect(
        playerState.isVideoTranscodingAllowed,
        playerState.isAudioTranscodingAllowed
    ) {
        if (!playerState.isVideoTranscodingAllowed) {
            pendingStreamingQualitySelection = null
            showAudioTranscodingDialog = false
            showStreamingQualityDialog = false
        }
        if (!playerState.isAudioTranscodingAllowed) {
            pendingStreamingQualitySelection = null
            showAudioTranscodingDialog = false
        }
    }

    // Back handler
    BackHandler {
        viewModel.releasePlayer()
        onBackPressed?.invoke()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusable()
    ) {
        VideoSurface(
            player = viewModel.exoPlayer,
            mpvPlayer = viewModel.mpvPlayer,
            lifecycle = lifecycle,
            scale = playerState.videoScale,
            offsetX = playerState.videoOffsetX,
            offsetY = playerState.videoOffsetY,
            resizeMode = viewModel.getCurrentResizeMode(),
            isHdr = playerState.isHdrEnabled,
            pauseOnBackground = !isLiveStream,
            isLiveStream = isLiveStream,
            onSwipeRight = {
                if (liveChannelDrawerContent != null && !playerState.isLocked) {
                    showLiveChannelDrawer = true
                }
            },
            onSwipeLeft = {
                showLiveChannelDrawer = false
            },
            onVolumeChange = { level ->
                if (!playerState.isLocked) {
                    playerVolume = level.coerceIn(0f, 1f)
                    if (!useDeviceVolumeInPlayer) {
                        playerPreferences.setPlayerVolume(playerVolume)
                    }

                    // Apply volume to system
                    val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    val newVolume = (playerVolume * maxVolume).toInt().coerceIn(0, maxVolume)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVolume, 0)

                    uiState = uiState.copy(volumeLevel = playerVolume)
                }
            },
            onBrightnessChange = { delta ->
                if (!playerState.isLocked) {
                    val activity = context as? Activity
                    activity?.let { act ->
                        val newPlayerBrightness = (playerBrightness + delta).coerceIn(0.01f, 1f)
                        playerBrightness = newPlayerBrightness
                        if (!useDeviceBrightnessInPlayer) {
                            playerPreferences.setPlayerBrightness(newPlayerBrightness)
                        }

                        val layoutParams = act.window.attributes
                        layoutParams.screenBrightness = newPlayerBrightness
                        act.window.attributes = layoutParams

                        uiState = uiState.copy(brightnessLevel = newPlayerBrightness)
                    }
                }
            },
            getCurrentVolumeLevel = { playerVolume },
            getCurrentBrightnessLevel = { playerBrightness },
            onSeek = { delta ->
                if (!playerState.isLocked) {
                    viewModel.seekBy(delta)

                    // Show seek indicator
                    val isForward = delta > 0
                    val seconds = kotlin.math.abs(delta) / 1000
                    val seekText = if (isForward) "+${seconds}s" else "-${seconds}s"
                    val side = if (isForward) SeekSide.RIGHT else SeekSide.LEFT

                    uiState = uiState.copy(seekPosition = seekText, seekSide = side)
                }
            },
            onToggleControls = {
                resetAutoHideTimer()
                uiState = uiState.copy(controlsVisible = !uiState.controlsVisible)
            },
            onTogglePlayPause = viewModel::togglePlayPause,
            onZoomChange = { isZooming ->
                viewModel.handlePinchZoom(isZooming)
            },
            onTransform = { scaleMultiplier, deltaX, deltaY ->
                viewModel.updateVideoTransform(scaleMultiplier, deltaX, deltaY)
                uiState = uiState.copy(zoomIndicatorScale = viewModel.playerState.value.videoScale)
            },
            onTransformEnd = {
                viewModel.onTransformEnd()
                uiState = uiState.copy(zoomIndicatorScale = null)
            },
            onResetTransform = {
                viewModel.resetVideoTransform()
                uiState = uiState.copy(zoomIndicatorScale = null)
            },
            getCurrentPosition = { viewModel.getCurrentPosition() },
            getDuration = { viewModel.getDuration() },
            onSlideSeek = { target, delta, current, duration ->
                if (!playerState.isLocked) {
                    uiState = uiState.copy(
                        slideSeekState = SlideSeekState(
                            targetPositionMs = target,
                            deltaMs = delta,
                            currentPositionMs = current,
                            durationMs = duration
                        )
                    )
                }
            },
            onSlideSeekEnd = { target ->
                if (!playerState.isLocked) {
                    viewModel.seekTo(target)
                }
                uiState = uiState.copy(slideSeekState = null)
            },
            onSlideSeekCancel = {
                uiState = uiState.copy(slideSeekState = null)
            },
            onLongPressSpeedStart = { speed ->
                if (!playerState.isLocked) {
                    viewModel.startLongPressSpeed(speed)
                    uiState = uiState.copy(longPressSpeed = speed, controlsVisible = false)
                }
            },
            onLongPressSpeedEnd = {
                viewModel.endLongPressSpeed()
                uiState = uiState.copy(longPressSpeed = null)
            },
            onSurfaceViewAvailable = viewModel::setSurfaceView,
            subtitleConfigVersion = playerState.subtitleConfigVersion,
            modifier = Modifier.fillMaxSize()
        )

        PlayerOverlayHost(
            uiState = uiState,
            playerState = playerState,
            currentStreamingQuality = currentStreamingQuality,
            hasPlaybackSettings = hasPlaybackSettings,
            chapterMarkersEnabled = chapterMarkersEnabled,
            seekBackwardSeconds = seekBackwardSeconds,
            seekForwardSeconds = seekForwardSeconds,
            activeSkippableSegment = activeSkippableSegment,
            activeCreditsSegment = activeCreditsSegment,
            dismissedCreditsPrompt = dismissedCreditsPrompt,
            canWatchPreviousEpisode = canWatchPreviousEpisode,
            canWatchNextEpisode = canWatchNextEpisode,
            viewModel = viewModel,
            onBackPressed = onBackPressed,
            resetAutoHideTimer = resetAutoHideTimer,
            onScrubbingChange = { isScrubbing = it },
            onWatchCredits = {
                dismissedCreditsPrompt = true
                uiState = uiState.copy(controlsVisible = false)
            },
            onWatchPreviousEpisode = effectiveOnWatchPreviousEpisode,
            onWatchNextEpisode = effectiveOnWatchNextEpisode,
            onShowMediaInfo = { showMediaInfo = true },
            onShowStreamingQualityDialog = { showStreamingQualityDialog = true },
            onShowAudioTranscodingDialog = {
                pendingStreamingQualitySelection = null
                showAudioTranscodingDialog = true
            },
            onShowAudioTrackDialog = { showAudioTrackDialog = true },
            onShowSubtitleTrackDialog = { showSubtitleTrackDialog = true },
            onShowSubtitleSettingsDialog = { showSubtitleSettingsDialog = true },
            onToggleOrientation = toggleOrientation,
            onToggleAutoRotation = toggleAutoRotation,
            onEnterPip = enterPip,
            onDeleteMedia = { showDeleteConfirmation = true },
            isLiveStream = isLiveStream,
            onPlaybackSpeedSelected = { speed ->
                viewModel.setPlaybackSpeed(speed)
                showSpeedDialog = false
                resetAutoHideTimer()
                Toast.makeText(
                    context,
                    "播放速度：${PlayerPreferences.formatPlaybackSpeed(speed)}",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onSpeedMenuVisibilityChange = { visible ->
                showSpeedDialog = visible
            },
            onShowSkipIntroDialog = { showSkipIntroDialog = true }
        )

        PlayerDialogsHost(
            playerState = playerState,
            showAudioTrackDialog = showAudioTrackDialog,
            showSubtitleTrackDialog = showSubtitleTrackDialog,
            showSubtitleSettingsDialog = showSubtitleSettingsDialog,
            showStreamingQualityDialog = showStreamingQualityDialog,
            showAudioTranscodingDialog = showAudioTranscodingDialog,
            showMediaInfo = showMediaInfo,
            showSpeedDialog = showSpeedDialog,
            showSkipIntroDialog = showSkipIntroDialog,
            currentPositionMs = uiState.currentPosition,
            durationMs = playbackDuration,
            availableStreamingQualityOptions = availableStreamingQualityOptions,
            currentStreamingQuality = currentStreamingQuality,
            currentAudioTranscodeMode = currentAudioTranscodeMode,
            mediaInfoSnapshot = mediaInfoSnapshot,
            onAudioTrackSelected = { trackId ->
                viewModel.selectAudioTrack(trackId)
                showAudioTrackDialog = false
            },
            onSubtitleTrackSelected = { trackId ->
                viewModel.selectSubtitleTrack(trackId)
                showSubtitleTrackDialog = false
            },
            onSecondarySubtitleTrackSelected = { trackId ->
                viewModel.selectSecondarySubtitleTrack(trackId)
                showSubtitleTrackDialog = false
            },
            onAdjustSubtitleDelay = { delta ->
                viewModel.adjustSubtitleDelay(delta)
            },
            onResetSubtitleDelay = {
                viewModel.resetSubtitleDelay()
            },
            onUpdateSubtitleStyle = viewModel::updateSubtitleStyle,
            onStreamingQualitySelected = applyStreamingQualitySelection,
            onAudioTranscodingSelected = { selectedMode ->
                val targetQuality = pendingStreamingQualitySelection ?: currentStreamingQuality
                applyPlaybackSettingsSelection(targetQuality, selectedMode)
            },
            onPlaybackSpeedSelected = { speed ->
                viewModel.setPlaybackSpeed(speed)
                showSpeedDialog = false
                resetAutoHideTimer()
                Toast.makeText(
                    context,
                    "播放速度：${PlayerPreferences.formatPlaybackSpeed(speed)}",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onSetCustomSkipIntroSeconds = { seconds ->
                viewModel.setCustomSkipIntroSeconds(context, seconds)
                resetAutoHideTimer()
                val msg = if (seconds > 0) {
                    "片头已设为 ${PlayerPreferences.formatSkipIntroDuration(seconds)}"
                } else {
                    "片头已设为自动"
                }
                pendingSkipToast = System.nanoTime() to msg
            },
            onSetCustomSkipOutroSeconds = { seconds ->
                viewModel.setCustomSkipOutroSeconds(context, seconds)
                resetAutoHideTimer()
                val msg = if (seconds > 0) {
                    "片尾已设为剩余 ${PlayerPreferences.formatSkipIntroDuration(seconds)}"
                } else {
                    "片尾已设为自动"
                }
                pendingSkipToast = System.nanoTime() to msg
            },
            onSkipIntroNow = { targetMs ->
                viewModel.seekTo(targetMs)
                resetAutoHideTimer()
            },
            onDismissAudioTrackDialog = { showAudioTrackDialog = false },
            onDismissSubtitleTrackDialog = { showSubtitleTrackDialog = false },
            onDismissSubtitleSettingsDialog = { showSubtitleSettingsDialog = false },
            onOpenSubtitleSettings = {
                showSubtitleTrackDialog = false
                showSubtitleSettingsDialog = true
            },
            onDismissStreamingQualityDialog = { showStreamingQualityDialog = false },
            onDismissAudioTranscodingDialog = {
                pendingStreamingQualitySelection = null
                showAudioTranscodingDialog = false
            },
            onDismissMediaInfo = { showMediaInfo = false },
            onDismissSpeedDialog = { showSpeedDialog = false },
            onDismissSkipIntroDialog = { showSkipIntroDialog = false }
        )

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
                            playerState.mediaTitle
                        ),
                        color = Color.White.copy(alpha = 0.8f)
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (!isDeletingMedia) {
                                isDeletingMedia = true
                                viewModel.deleteCurrentMedia(
                                    onSuccess = {
                                        isDeletingMedia = false
                                        showDeleteConfirmation = false
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.media_delete_success),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        viewModel.releasePlayer()
                                        onBackPressed?.invoke()
                                    },
                                    onError = { errorMsg ->
                                        isDeletingMedia = false
                                        Toast.makeText(
                                            context,
                                            errorMsg,
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                )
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

        if (liveChannelDrawerContent != null) {
            if (showLiveChannelDrawer) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { showLiveChannelDrawer = false }
                        )
                )
            }
            AnimatedVisibility(
                visible = showLiveChannelDrawer,
                enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                liveChannelDrawerContent {
                    showLiveChannelDrawer = false
                }
            }
        }
    }
}

private fun readCurrentDeviceVolume(audioManager: AudioManager): Float {
    val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    if (maxVolume <= 0) return 0f
    return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
}

private fun readCurrentDeviceBrightness(context: Context): Float {
    return runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            .toFloat()
            .div(255f)
            .coerceIn(0.01f, 1f)
    }.getOrDefault(PlayerPreferences(context).getPlayerBrightness())
}

@Composable
fun SpatialAudioInfoDialog(
    spatialInfo: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Spatial Audio Status",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        text = {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Text(
                    text = spatialInfo,
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss
            ) {
                Text("OK")
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
fun HdrFormatInfoDialog(
    hdrInfo: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "HDR Format & Fallback Status",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        text = {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Text(
                    text = hdrInfo,
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss
            ) {
                Text("OK")
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp)
    )
}

@Preview(
    name = "Player Screen - Controls Visible",
    showBackground = true,
    widthDp = 800,
    heightDp = 450
)
@Composable
fun PlayerScreenPreview() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Mock video surface
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.material3.Text(
                text = "Video Content",
                color = Color.White.copy(alpha = 0.3f),
                style = androidx.compose.material3.MaterialTheme.typography.headlineMedium
            )
        }

        // Show controls overlay
        ControlsOverlay(
            title = "Sample Movie Title",
            chapterMarkers = emptyList(),
            isPlaying = true,
            currentPosition = 45000L, // 45 seconds
            duration = 7200000L, // 2 hours
            onBackClick = { },
            onPlayPause = { },
            onSeek = { },
            isLocked = false,
            onToggleLock = { },
            onShowAudioTrackSelection = { },
            onShowSubtitleTrackSelection = { },
            onCycleAspectRatio = { },
            onSeekBackward = { },
            onSeekForward = { },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Preview(
    name = "Player Screen - Gesture Indicators",
    showBackground = true,
    widthDp = 800,
    heightDp = 450
)
@Composable
fun PlayerScreenGesturePreview() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Mock video surface
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Gray),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Video Surface",
                color = Color.White,
                fontSize = 24.sp
            )
        }

        // Gesture indicators preview
        GestureIndicators(
            volumeLevel = 0.7f, // 70% volume
            brightnessLevel = 0.5f, // 50% brightness
            seekPosition = "+10s"
        )

        // Loading indicator preview
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.3f)),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 3.dp,
                modifier = Modifier.size(48.dp)
            )
        }
    }
}

@Preview(
    name = "Player Screen - Controls Hidden",
    showBackground = true,
    widthDp = 800,
    heightDp = 450
)
@Composable
fun PlayerScreenPreviewHidden() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.material3.Text(
                text = "Video Content",
                color = Color.White.copy(alpha = 0.3f),
                style = androidx.compose.material3.MaterialTheme.typography.headlineMedium
            )
        }
    }
}

private const val ACTION_PIP_CONTROL = "com.jellycine.app.PIP_CONTROL"
private const val EXTRA_PIP_CONTROL = "extra_pip_control"
private const val PIP_ACTION_REWIND = "rewind"
private const val PIP_ACTION_PLAY_PAUSE = "play_pause"
private const val PIP_ACTION_FORWARD = "forward"

private fun buildPipParams(
    activity: Activity,
    viewModel: PlayerViewModel,
    isPlaying: Boolean,
    sourceRect: Rect? = null
): PictureInPictureParams? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
    val hasPip = activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    if (!hasPip) return null

    val rawRatio = viewModel.getVideoAspectRatio() ?: (16f / 9f)
    val clampedRatio = rawRatio.coerceIn(1f / 2.38f, 2.38f)
    val rational = Rational((clampedRatio * 1000).toInt(), 1000)

    val rewindIntent = PendingIntent.getBroadcast(
        activity,
        1,
        Intent(ACTION_PIP_CONTROL)
            .putExtra(EXTRA_PIP_CONTROL, PIP_ACTION_REWIND)
            .setPackage(activity.packageName),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val playPauseIntent = PendingIntent.getBroadcast(
        activity,
        2,
        Intent(ACTION_PIP_CONTROL)
            .putExtra(EXTRA_PIP_CONTROL, PIP_ACTION_PLAY_PAUSE)
            .setPackage(activity.packageName),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val forwardIntent = PendingIntent.getBroadcast(
        activity,
        3,
        Intent(ACTION_PIP_CONTROL)
            .putExtra(EXTRA_PIP_CONTROL, PIP_ACTION_FORWARD)
            .setPackage(activity.packageName),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val playPauseIcon = if (isPlaying) {
        Icon.createWithResource(activity, R.drawable.ic_pip_pause)
    } else {
        Icon.createWithResource(activity, R.drawable.ic_pip_play)
    }
    val playPauseTitle = if (isPlaying) {
        activity.getString(R.string.player_pip_pause)
    } else {
        activity.getString(R.string.player_pip_play)
    }

    val actions = listOf(
        RemoteAction(
            Icon.createWithResource(activity, R.drawable.ic_pip_rewind),
            activity.getString(R.string.player_pip_rewind),
            activity.getString(R.string.player_pip_rewind),
            rewindIntent
        ),
        RemoteAction(
            playPauseIcon,
            playPauseTitle,
            playPauseTitle,
            playPauseIntent
        ),
        RemoteAction(
            Icon.createWithResource(activity, R.drawable.ic_pip_forward),
            activity.getString(R.string.player_pip_forward),
            activity.getString(R.string.player_pip_forward),
            forwardIntent
        )
    )

    val builder = PictureInPictureParams.Builder()
        .setAspectRatio(rational)
        .setActions(actions)

    if (sourceRect != null && !sourceRect.isEmpty) {
        builder.setSourceRectHint(sourceRect)
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(false)
    }

    return builder.build()
}