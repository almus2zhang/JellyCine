@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.jellycine.app.ui.screens.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.jellycine.app.shortcut.DesktopShortcutManager
import com.jellycine.data.repository.MediaRepositoryProvider
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import coil3.SingletonImageLoader
import com.jellycine.shared.R
import com.jellycine.data.model.AudioTranscodeMode
import com.jellycine.data.model.BaseItemDto
import com.jellycine.player.core.PlayerConstants.CONTROLS_AUTO_HIDE_DELAY
import com.jellycine.player.core.PlayerConstants.GESTURE_INDICATOR_HIDE_DELAY
import com.jellycine.player.core.PlayerConstants.NEXT_EPISODE_AUTOPLAY_DELAY
import com.jellycine.player.core.PlayerConstants.NEXT_EPISODE_PROGRESS_UPDATE_DELAY
import com.jellycine.player.core.PlayerState
import com.jellycine.player.core.SkippableSegmentAction
import com.jellycine.player.core.SkippableSegmentType
import com.jellycine.player.preferences.PlayerPreferences
import kotlinx.coroutines.delay

private const val PLAYER_POSITION_UPDATE_MS = 250L

private fun trimImageMemoryCacheForPlayback(context: Context) {
    runCatching {
        SingletonImageLoader.get(context).memoryCache?.clear()
    }
}

@Composable
internal fun PlayerScreenEffects(
    context: Context,
    currentView: View,
    lifecycleOwner: LifecycleOwner,
    mediaId: String,
    initialItemDetails: BaseItemDto?,
    remoteMediaUrl: String?,
    remoteMediaTitle: String?,
    preferredAudioStreamIndex: Int?,
    preferredSubtitleStreamIndex: Int?,
    preferredMediaSourceId: String? = null,
    viewModel: PlayerViewModel,
    onPlaybackCompleted: ((String) -> Unit)?,
    preferredStreamIndexes: PreferredStreamIndexes,
    playerState: PlayerState,
    useDeviceVolumeInPlayer: Boolean,
    audioManager: AudioManager,
    originalVolume: Int,
    playerBrightness: Float,
    playerVolume: Float,
    showAudioTrackDialog: Boolean,
    showSubtitleTrackDialog: Boolean,
    showStreamingQualityDialog: Boolean,
    showAudioTranscodingDialog: Boolean,
    showMediaInfo: Boolean,
    showSpeedDialog: Boolean = false,
    showSkipIntroDialog: Boolean = false,
    autoHideKey: Int,
    isScrubbing: Boolean,
    hideSystemBars: () -> Unit,
    uiStateProvider: () -> PlayerUiState,
    onUiStateChange: (PlayerUiState) -> Unit,
    initializedMediaIdProvider: () -> String?,
    onInitializedMediaIdChange: (String?) -> Unit,
    onLifecycleChange: (Lifecycle.Event) -> Unit,
    onCurrentAudioTranscodeModeChange: (AudioTranscodeMode) -> Unit,
    onPreferredStreamIndexesChanged: (Int?, Int?) -> Unit
) {
    DisposableEffect(Unit) {
        currentView.keepScreenOn = true
        val activity = context as? Activity
        val originalRequestedOrientation = activity?.requestedOrientation
        activity?.let { act ->
            val isVerticalVideo = initialItemDetails?.let { item ->
                val hasPortraitStream = item.mediaStreams?.any { stream ->
                    stream.type.equals("Video", ignoreCase = true) &&
                        (stream.height ?: 0) > (stream.width ?: 0) &&
                        (stream.width ?: 0) > 0
                } == true
                val isPortraitRatio = item.aspectRatio?.let { ratio ->
                    val parts = ratio.split(':')
                    if (parts.size == 2) {
                        val w = parts[0].trim().toFloatOrNull() ?: 0f
                        val h = parts[1].trim().toFloatOrNull() ?: 0f
                        h > w && w > 0f
                    } else {
                        val r = ratio.toFloatOrNull() ?: 0f
                        r in 0.01f..0.99f
                    }
                } == true
                hasPortraitStream || isPortraitRatio
            } ?: false

            act.requestedOrientation = if (isVerticalVideo) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            hideSystemBars()
        }

        onDispose {
            currentView.keepScreenOn = false
            activity?.let { act ->
                act.requestedOrientation =
                    originalRequestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (!useDeviceVolumeInPlayer) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, originalVolume, 0)
                }
                val layoutParams = act.window.attributes
                layoutParams.screenBrightness = -1f
                WindowCompat.getInsetsController(act.window, act.window.decorView).apply {
                    show(WindowInsetsCompat.Type.systemBars())
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
    }

    LaunchedEffect(playerState.isPlaying, playerState.playWhenReady) {
        val activity = context as? Activity
        val shouldKeepScreenOn = playerState.isPlaying || playerState.playWhenReady
        if (shouldKeepScreenOn) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            currentView.keepScreenOn = true
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val activity = context as? Activity
            val isInPip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                activity?.isInPictureInPictureMode == true
            } else false

            val isLive = mediaId.startsWith("iptv:")
            if (!isLive && !isInPip && (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP)) {
                viewModel.pause()
            }
            if (isLive && event == Lifecycle.Event.ON_RESUME) {
                viewModel.ensureLiveStreamResumed(
                    context = context,
                    remoteUrl = remoteMediaUrl,
                    title = remoteMediaTitle
                )
            }
            onLifecycleChange(event)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val hdrPassthrough = remember { !PlayerPreferences(context).getMpvHdrToSdrTonemapping() }
    DisposableEffect(viewModel.mpvPlayer, playerState.isHdrEnabled, hdrPassthrough) {
        val activity = context as? Activity
        val shouldUseHdrColorMode = viewModel.mpvPlayer != null && playerState.isHdrEnabled && hdrPassthrough
        val originalColorMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activity?.window?.colorMode
        } else {
            null
        }

        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            activity != null &&
            shouldUseHdrColorMode
        ) {
            activity.window.colorMode = ActivityInfo.COLOR_MODE_HDR
            if (Build.VERSION.SDK_INT >= 34) {
                activity.window.setDesiredHdrHeadroom(4.0f)
            }
        }

        onDispose {
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                activity != null &&
                originalColorMode != null
            ) {
                activity.window.colorMode = originalColorMode
                if (Build.VERSION.SDK_INT >= 34) {
                    activity.window.setDesiredHdrHeadroom(1.0f)
                }
            }
        }
    }

    val initializationKey = remoteMediaUrl
        ?.takeIf { it.isNotBlank() }
        ?.let { "remote:$it" }
        ?: mediaId

    LaunchedEffect(initializationKey) {
        if (initializedMediaIdProvider() == initializationKey) return@LaunchedEffect

        try {
            trimImageMemoryCacheForPlayback(context)
            if (initializedMediaIdProvider() != null) {
                viewModel.releasePlayer()
            }
            onUiStateChange(uiStateProvider().copy(currentPosition = 0L, isPlaying = false))
            if (!remoteMediaUrl.isNullOrBlank()) {
                viewModel.initializeRemotePlayer(
                    context = context,
                    mediaId = initializationKey,
                    remoteUrl = remoteMediaUrl,
                    title = remoteMediaTitle,
                    isLiveStream = mediaId.startsWith("iptv:")
                )
            } else {
                viewModel.initializePlayer(
                    context = context,
                    mediaId = mediaId,
                    initialItemDetails = initialItemDetails,
                    preferredAudioStreamIndex = preferredAudioStreamIndex,
                    preferredSubtitleStreamIndex = preferredSubtitleStreamIndex,
                    preferredMediaSourceId = preferredMediaSourceId
                )
            }
            onInitializedMediaIdChange(initializationKey)
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(viewModel, onPlaybackCompleted) {
        viewModel.playbackCompletedEvents.collect { completedMediaId ->
            onPlaybackCompleted?.invoke(completedMediaId)
        }
    }

    LaunchedEffect(viewModel.exoPlayer, viewModel.mpvPlayer) {
        while (true) {
            val currentPosition = viewModel.getCurrentPosition()
            val bufferedPosition = viewModel.getBufferedPosition()
            val cacheSpeed = viewModel.getCacheSpeed()
            val isPlayingNow = viewModel.isPlayingNow()
            val uiState = uiStateProvider()
            if (uiState.currentPosition != currentPosition ||
                uiState.bufferedPosition != bufferedPosition ||
                uiState.cacheSpeed != cacheSpeed ||
                uiState.isPlaying != isPlayingNow
            ) {
                onUiStateChange(
                    uiState.copy(
                        currentPosition = currentPosition,
                        bufferedPosition = bufferedPosition,
                        cacheSpeed = cacheSpeed,
                        isPlaying = isPlayingNow
                    )
                )
            }
            delay(PLAYER_POSITION_UPDATE_MS)
        }
    }

    LaunchedEffect(
        initializedMediaIdProvider(),
        preferredStreamIndexes.audioStreamIndex,
        preferredStreamIndexes.subtitleStreamIndex
    ) {
        if (initializedMediaIdProvider() == initializationKey && remoteMediaUrl.isNullOrBlank()) {
            onPreferredStreamIndexesChanged(
                preferredStreamIndexes.audioStreamIndex,
                preferredStreamIndexes.subtitleStreamIndex
            )
        }
    }

    LaunchedEffect(playerState.currentAudioTranscodeMode) {
        onCurrentAudioTranscodeModeChange(playerState.currentAudioTranscodeMode)
    }

    LaunchedEffect(Unit) {
        val activity = context as? Activity
        activity?.let { act ->
            val layoutParams = act.window.attributes
            layoutParams.screenBrightness = playerBrightness
            act.window.attributes = layoutParams
        }

        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val initialVolume = (playerVolume * maxVolume).toInt().coerceIn(0, maxVolume)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, initialVolume, 0)
    }

    LaunchedEffect(uiStateProvider().volumeLevel) {
        if (uiStateProvider().volumeLevel != null) {
            delay(CONTROLS_AUTO_HIDE_DELAY)
            onUiStateChange(uiStateProvider().copy(volumeLevel = null))
        }
    }

    LaunchedEffect(uiStateProvider().brightnessLevel) {
        if (uiStateProvider().brightnessLevel != null) {
            delay(CONTROLS_AUTO_HIDE_DELAY)
            onUiStateChange(uiStateProvider().copy(brightnessLevel = null))
        }
    }

    LaunchedEffect(uiStateProvider().seekPosition) {
        if (uiStateProvider().seekPosition != null) {
            delay(GESTURE_INDICATOR_HIDE_DELAY)
            onUiStateChange(uiStateProvider().copy(seekPosition = null))
        }
    }

    LaunchedEffect(
        uiStateProvider().controlsVisible,
        showAudioTrackDialog,
        showSubtitleTrackDialog,
        showStreamingQualityDialog,
        showAudioTranscodingDialog,
        showMediaInfo,
        showSpeedDialog,
        showSkipIntroDialog
    ) {
        if (
            uiStateProvider().controlsVisible ||
            showAudioTrackDialog ||
            showSubtitleTrackDialog ||
            showStreamingQualityDialog ||
            showAudioTranscodingDialog ||
            showMediaInfo ||
            showSpeedDialog ||
            showSkipIntroDialog
        ) {
            hideSystemBars()
        }
    }

    LaunchedEffect(
        uiStateProvider().controlsVisible,
        playerState.hasStartedPlayback,
        autoHideKey,
        isScrubbing,
        showSpeedDialog
    ) {
        if (uiStateProvider().controlsVisible && playerState.hasStartedPlayback && !isScrubbing && !showSpeedDialog) {
            delay(3000L)
            onUiStateChange(uiStateProvider().copy(controlsVisible = false))
        }
    }
}

@Composable
internal fun BoxScope.PlayerOverlayHost(
    uiState: PlayerUiState,
    playerState: PlayerState,
    currentStreamingQuality: String,
    hasPlaybackSettings: Boolean,
    chapterMarkersEnabled: Boolean,
    seekBackwardSeconds: Int,
    seekForwardSeconds: Int,
    activeSkippableSegment: SkippableSegmentAction?,
    activeCreditsSegment: SkippableSegmentAction?,
    dismissedCreditsPrompt: Boolean,
    canWatchPreviousEpisode: Boolean,
    canWatchNextEpisode: Boolean,
    viewModel: PlayerViewModel,
    onBackPressed: (() -> Unit)?,
    resetAutoHideTimer: () -> Unit,
    onScrubbingChange: (Boolean) -> Unit,
    onWatchCredits: () -> Unit,
    onWatchPreviousEpisode: () -> Unit,
    onWatchNextEpisode: () -> Unit,
    onShowMediaInfo: () -> Unit,
    onShowStreamingQualityDialog: () -> Unit,
    onShowAudioTranscodingDialog: () -> Unit,
    onShowAudioTrackDialog: () -> Unit,
    onShowSubtitleTrackDialog: () -> Unit,
    onShowSubtitleSettingsDialog: () -> Unit = {},
    onToggleOrientation: () -> Unit = {},
    onToggleAutoRotation: (() -> Unit)? = null,
    onEnterPip: () -> Unit = {},
    onDeleteMedia: () -> Unit = {},
    isLiveStream: Boolean = false,
    onPlaybackSpeedSelected: (Float) -> Unit = {},
    onSpeedMenuVisibilityChange: (Boolean) -> Unit = {},
    onShowSkipIntroDialog: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? Activity
    var isInPipMode by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                activity?.isInPictureInPictureMode == true
            } else false
        )
    }

    DisposableEffect(activity) {
        val componentActivity = activity as? androidx.activity.ComponentActivity
        val listener = androidx.core.util.Consumer<androidx.core.app.PictureInPictureModeChangedInfo> { info ->
            isInPipMode = info.isInPictureInPictureMode
        }
        componentActivity?.addOnPictureInPictureModeChangedListener(listener)
        onDispose {
            componentActivity?.removeOnPictureInPictureModeChangedListener(listener)
        }
    }

    var nextEpisodeButtonProgress by remember(
        activeCreditsSegment?.startMs,
        activeCreditsSegment?.endMs,
        canWatchNextEpisode,
        dismissedCreditsPrompt
    ) {
        mutableFloatStateOf(0f)
    }

    LaunchedEffect(
        activeCreditsSegment?.startMs,
        activeCreditsSegment?.endMs,
        canWatchNextEpisode,
        dismissedCreditsPrompt
    ) {
        nextEpisodeButtonProgress = 0f

        if (activeCreditsSegment == null || !canWatchNextEpisode || dismissedCreditsPrompt) {
            return@LaunchedEffect
        }

        var elapsedMs = 0L
        while (elapsedMs < NEXT_EPISODE_AUTOPLAY_DELAY) {
            nextEpisodeButtonProgress =
                elapsedMs.toFloat() / NEXT_EPISODE_AUTOPLAY_DELAY.toFloat()
            delay(NEXT_EPISODE_PROGRESS_UPDATE_DELAY)
            elapsedMs += NEXT_EPISODE_PROGRESS_UPDATE_DELAY
        }

        nextEpisodeButtonProgress = 1f
        onWatchNextEpisode()
    }

    val shortcutScope = rememberCoroutineScope()
    val shortcutMediaRepo = remember { MediaRepositoryProvider.getInstance(context) }

    if (uiState.controlsVisible && !isInPipMode) {
        val currentItemDetails = viewModel.getCurrentItemDetails()
        val sendToDesktopAction: (() -> Unit)? = if (currentItemDetails != null) {
            {
                resetAutoHideTimer()
                shortcutScope.launch {
                    DesktopShortcutManager.createMediaShortcut(
                        context = context,
                        item = currentItemDetails,
                        mediaRepository = shortcutMediaRepo,
                        showToast = true
                    )
                }
            }
        } else null

        val toggleAutoRotationAction: (() -> Unit)? = if (onToggleAutoRotation != null) {
            {
                resetAutoHideTimer()
                onToggleAutoRotation()
            }
        } else null

        ControlsOverlay(
            onSendToDesktop = sendToDesktopAction,
            title = playerState.mediaTitle,
            mediaLogoUrl = playerState.mediaLogoUrl,
            seasonEpisodeLabel = playerState.seasonEpisodeLabel,
            chapterMarkers = if (chapterMarkersEnabled) playerState.chapterMarkers else emptyList(),
            isPlaying = playerState.playWhenReady,
            currentPosition = uiState.currentPosition,
            bufferedPosition = uiState.bufferedPosition,
            cacheSpeed = uiState.cacheSpeed,
            duration = viewModel.getDuration(),
            onBackClick = {
                viewModel.releasePlayer()
                onBackPressed?.invoke()
            },
            onPlayPause = {
                resetAutoHideTimer()
                if (playerState.playWhenReady) {
                    viewModel.pause()
                } else {
                    viewModel.play()
                }
            },
            onSeek = { progress ->
                resetAutoHideTimer()
                viewModel.seekToProgress(progress)
            },
            onScrubStateChange = { scrubbing ->
                onScrubbingChange(scrubbing)
                resetAutoHideTimer()
            },
            spatializationResult = playerState.spatializationResult,
            isSpatialAudioEnabled = playerState.isSpatialAudioEnabled,
            isHdrEnabled = playerState.isHdrEnabled,
            hdrFormat = playerState.hdrFormat,
            onShowMediaInfo = {
                resetAutoHideTimer()
                onShowMediaInfo()
            },
            isLocked = playerState.isLocked,
            onToggleLock = {
                resetAutoHideTimer()
                viewModel.toggleLock()
            },
            currentStreamingQuality = currentStreamingQuality,
            showPlaybackSettingsButton = hasPlaybackSettings,
            onShowPlaybackSettings = {
                resetAutoHideTimer()
                if (playerState.isVideoTranscodingAllowed) {
                    onShowStreamingQualityDialog()
                } else if (playerState.isAudioTranscodingAllowed) {
                    onShowAudioTranscodingDialog()
                }
            },
            onShowAudioTrackSelection = {
                resetAutoHideTimer()
                onShowAudioTrackDialog()
            },
            onShowSubtitleTrackSelection = {
                resetAutoHideTimer()
                onShowSubtitleTrackDialog()
            },
            onShowSubtitleSettings = {
                resetAutoHideTimer()
                onShowSubtitleSettingsDialog()
            },
            onCycleAspectRatio = {
                resetAutoHideTimer()
                val metrics = context.resources.displayMetrics
                viewModel.cycleAspectRatio(
                    screenWidth = metrics.widthPixels.toFloat(),
                    screenHeight = metrics.heightPixels.toFloat(),
                    onToast = { modeName ->
                        android.widget.Toast.makeText(context, modeName, android.widget.Toast.LENGTH_SHORT).show()
                    }
                )
            },
            onSeekBackward = {
                resetAutoHideTimer()
                viewModel.seekBackward()
            },
            onSeekForward = {
                resetAutoHideTimer()
                viewModel.seekForward()
            },
            canPlayPreviousEpisode = canWatchPreviousEpisode,
            canPlayNextEpisode = canWatchNextEpisode,
            onPlayPreviousEpisode = {
                resetAutoHideTimer()
                onWatchPreviousEpisode()
            },
            onPlayNextEpisode = {
                resetAutoHideTimer()
                onWatchNextEpisode()
            },
            seekBackwardSeconds = seekBackwardSeconds,
            seekForwardSeconds = seekForwardSeconds,
            onToggleOrientation = {
                resetAutoHideTimer()
                onToggleOrientation()
            },
            onToggleAutoRotation = toggleAutoRotationAction,
            onEnterPip = {
                resetAutoHideTimer()
                onEnterPip()
            },
            canDeleteMedia = playerState.canDelete,
            onDeleteMedia = {
                resetAutoHideTimer()
                onDeleteMedia()
            },
            playbackSpeed = playerState.playbackSpeed,
            showSpeedButton = !isLiveStream,
            onPlaybackSpeedSelected = { speed ->
                resetAutoHideTimer()
                onPlaybackSpeedSelected(speed)
            },
            onSpeedMenuVisibilityChange = { visible ->
                if (visible) resetAutoHideTimer()
                onSpeedMenuVisibilityChange(visible)
            },
            customSkipIntroSeconds = playerState.customSkipIntroSeconds,
            showSkipIntroButton = !isLiveStream,
            onShowSkipIntroSettings = {
                resetAutoHideTimer()
                onShowSkipIntroDialog()
            },
            modifier = Modifier.fillMaxSize()
        )
    }

    AnimatedVisibility(
        visible = activeSkippableSegment != null &&
            activeSkippableSegment.type != SkippableSegmentType.CREDITS &&
            !isInPipMode,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 24.dp, bottom = if (uiState.controlsVisible) 108.dp else 28.dp)
    ) {
        FilledTonalButton(
            onClick = {
                resetAutoHideTimer()
                activeSkippableSegment?.seekToMs?.let(viewModel::seekTo)
            },
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = Color.Black.copy(alpha = 0.52f),
                contentColor = Color.White
            ),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
            elevation = ButtonDefaults.filledTonalButtonElevation(
                defaultElevation = 0.dp,
                pressedElevation = 1.dp
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = stringResource(
                    when (activeSkippableSegment?.type) {
                        SkippableSegmentType.RECAP -> R.string.player_skip_recap
                        SkippableSegmentType.PREVIEW -> R.string.player_skip_preview
                        else -> R.string.player_skip_intro
                    }
                ),
                fontSize = 14.sp
            )
        }
    }

    AnimatedVisibility(
        visible = activeCreditsSegment != null &&
            canWatchNextEpisode &&
            !dismissedCreditsPrompt &&
            !isInPipMode,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 24.dp, bottom = if (uiState.controlsVisible) 108.dp else 28.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = {
                    resetAutoHideTimer()
                    onWatchCredits()
                },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.44f),
                    contentColor = Color.White
                ),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    text = stringResource(R.string.player_watch_credits),
                    fontSize = 14.sp
                )
            }

            if (canWatchNextEpisode) {
                NextEpisodeProgressPill(
                    label = stringResource(R.string.player_watch_next_episode),
                    progressFraction = nextEpisodeButtonProgress,
                    onClick = {
                        resetAutoHideTimer()
                        onWatchNextEpisode()
                    }
                )
            }
        }
    }

    if (!isInPipMode) {
        GestureIndicators(
            volumeLevel = uiState.volumeLevel,
            brightnessLevel = uiState.brightnessLevel,
            seekPosition = uiState.seekPosition,
            seekSide = uiState.seekSide,
            zoomScale = uiState.zoomIndicatorScale,
            slideSeekState = uiState.slideSeekState,
            longPressSpeed = uiState.longPressSpeed
        )
    }

    val isTransformed = playerState.videoScale != 1f ||
        playerState.videoOffsetX != 0f ||
        playerState.videoOffsetY != 0f

    var showZoomBadgeTemporary by remember { mutableStateOf(false) }

    LaunchedEffect(
        playerState.videoScale,
        playerState.videoOffsetX,
        playerState.videoOffsetY
    ) {
        if (isTransformed) {
            showZoomBadgeTemporary = true
            delay(3000L)
            showZoomBadgeTemporary = false
        } else {
            showZoomBadgeTemporary = false
        }
    }

    val zoomBadgeVisible = !isInPipMode && isTransformed && (uiState.controlsVisible || showZoomBadgeTemporary)

    AnimatedVisibility(
        visible = zoomBadgeVisible,
        enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(
                top = if (uiState.controlsVisible) 68.dp else 20.dp,
                end = 20.dp
            )
    ) {
        Surface(
            onClick = { viewModel.resetVideoTransform() },
            shape = RoundedCornerShape(20.dp),
            color = Color.Black.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ZoomOutMap,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${(playerState.videoScale * 100).roundToInt()}% ${stringResource(R.string.player_reset_zoom)}",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    if (playerState.isLoading && !isInPipMode) {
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

@Composable
private fun NextEpisodeProgressPill(
    label: String,
    progressFraction: Float,
    onClick: () -> Unit
) {
    val clampedProgress = progressFraction.coerceIn(0f, 1f)
    val pillShape = RoundedCornerShape(999.dp)

    Box(
        modifier = Modifier
            .clip(pillShape)
            .drawBehind {
                drawRect(color = Color.Black.copy(alpha = 0.44f))
                if (clampedProgress > 0f) {
                    drawRect(
                        color = Color.White,
                        size = Size(size.width * clampedProgress, size.height)
                    )
                }
            }
            .clickable(onClick = onClick)
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.12f),
                shape = pillShape
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            modifier = Modifier.drawWithContent {
                val progressEdge = (size.width * clampedProgress).coerceIn(0f, size.width)
                clipRect(left = progressEdge) {
                    this@drawWithContent.drawContent()
                }
            },
            color = Color.White
        )

        Text(
            text = label,
            fontSize = 14.sp,
            modifier = Modifier.drawWithContent {
                val progressEdge = (size.width * clampedProgress).coerceIn(0f, size.width)
                val overlapPx = 1.dp.toPx()
                clipRect(right = (progressEdge + overlapPx).coerceAtMost(size.width)) {
                    this@drawWithContent.drawContent()
                }
            },
            color = Color.Black
        )
    }
}

@Composable
internal fun PlayerDialogsHost(
    playerState: PlayerState,
    showAudioTrackDialog: Boolean,
    showSubtitleTrackDialog: Boolean,
    showSubtitleSettingsDialog: Boolean = false,
    showStreamingQualityDialog: Boolean,
    showAudioTranscodingDialog: Boolean,
    showMediaInfo: Boolean,
    showSpeedDialog: Boolean = false,
    showSkipIntroDialog: Boolean = false,
    currentPositionMs: Long = 0L,
    durationMs: Long = 0L,
    availableStreamingQualityOptions: List<String>,
    currentStreamingQuality: String,
    currentAudioTranscodeMode: AudioTranscodeMode,
    mediaInfoSnapshot: MediaMetadataInfo?,
    onAudioTrackSelected: (String) -> Unit,
    onSubtitleTrackSelected: (String) -> Unit,
    onSecondarySubtitleTrackSelected: (String) -> Unit = {},
    onAdjustSubtitleDelay: (Double) -> Unit = {},
    onResetSubtitleDelay: () -> Unit = {},
    onUpdateSubtitleStyle: (fontSizeScale: Int?, textColor: String?, positionPercent: Int?) -> Unit = { _, _, _ -> },
    onStreamingQualitySelected: (String) -> Unit,
    onAudioTranscodingSelected: (AudioTranscodeMode) -> Unit,
    onPlaybackSpeedSelected: (Float) -> Unit = {},
    onSetCustomSkipIntroSeconds: (Int) -> Unit = {},
    onSetCustomSkipOutroSeconds: (Int) -> Unit = {},
    onSkipIntroNow: (Long) -> Unit = {},
    onDismissAudioTrackDialog: () -> Unit,
    onDismissSubtitleTrackDialog: () -> Unit,
    onDismissSubtitleSettingsDialog: () -> Unit = {},
    onOpenSubtitleSettings: () -> Unit = {},
    onDismissStreamingQualityDialog: () -> Unit,
    onDismissAudioTranscodingDialog: () -> Unit,
    onDismissMediaInfo: () -> Unit,
    onDismissSpeedDialog: () -> Unit = {},
    onDismissSkipIntroDialog: () -> Unit = {}
) {
    AudioTrackSelectionDialog(
        isVisible = showAudioTrackDialog,
        audioTracks = playerState.availableAudioTracks,
        currentAudioTrack = playerState.currentAudioTrack,
        onTrackSelected = onAudioTrackSelected,
        onDismiss = onDismissAudioTrackDialog
    )

    SubtitleTrackSelectionDialog(
        isVisible = showSubtitleTrackDialog,
        subtitleTracks = playerState.availableSubtitleTracks,
        currentSubtitleTrack = playerState.currentSubtitleTrack,
        currentSecondarySubtitleTrack = playerState.currentSecondarySubtitleTrack,
        onTrackSelected = onSubtitleTrackSelected,
        onSecondaryTrackSelected = onSecondarySubtitleTrackSelected,
        onOpenSubtitleSettings = onOpenSubtitleSettings,
        onDismiss = onDismissSubtitleTrackDialog
    )

    SubtitleSettingsDialog(
        isVisible = showSubtitleSettingsDialog,
        subtitleDelay = playerState.subtitleDelay,
        fontSizeScale = playerState.subtitleFontSizeScale,
        textColor = playerState.subtitleTextColor,
        bottomPositionPercent = playerState.subtitleBottomPositionPercent,
        onAdjustSubtitleDelay = onAdjustSubtitleDelay,
        onResetSubtitleDelay = onResetSubtitleDelay,
        onUpdateSubtitleStyle = onUpdateSubtitleStyle,
        onDismiss = onDismissSubtitleSettingsDialog
    )

    StreamingQualitySelectionDialog(
        isVisible = showStreamingQualityDialog && playerState.isVideoTranscodingAllowed,
        qualityOptions = availableStreamingQualityOptions,
        currentQuality = currentStreamingQuality,
        onQualitySelected = onStreamingQualitySelected,
        onDismiss = onDismissStreamingQualityDialog
    )

    AudioTranscodingModeDialog(
        isVisible = showAudioTranscodingDialog && playerState.isAudioTranscodingAllowed,
        currentMode = currentAudioTranscodeMode,
        onModeSelected = onAudioTranscodingSelected,
        onDismiss = onDismissAudioTranscodingDialog
    )

    if (showMediaInfo) {
        mediaInfoSnapshot?.let { mediaInfo ->
            MediaInfoDialog(
                mediaInfo = mediaInfo,
                onDismiss = onDismissMediaInfo
            )
        }
    }

    SkipIntroDialog(
        isVisible = showSkipIntroDialog,
        currentSkipSeconds = playerState.customSkipIntroSeconds,
        currentSkipOutroSeconds = playerState.customSkipOutroSeconds,
        currentPositionMs = currentPositionMs,
        durationMs = durationMs,
        serverIntroEndMs = playerState.introEndMs,
        onSetSkipIntroSeconds = onSetCustomSkipIntroSeconds,
        onSetSkipOutroSeconds = onSetCustomSkipOutroSeconds,
        onSkipIntroNow = onSkipIntroNow,
        onDismiss = onDismissSkipIntroDialog
    )
}