package com.jellycine.app.ui.screens.player

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.jellycine.player.preferences.PlayerPreferences
import androidx.lifecycle.Lifecycle
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.common.util.UnstableApi
import com.jellycine.app.player.mpv.MpvPlayerController
import kotlin.math.roundToInt

@UnstableApi
@Composable
fun VideoSurface(
    player: ExoPlayer?,
    mpvPlayer: MpvPlayerController? = null,
    lifecycle: Lifecycle.Event,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
    isHdr: Boolean = false,
    onVolumeChange: (Float) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    getCurrentVolumeLevel: () -> Float,
    getCurrentBrightnessLevel: () -> Float,
    onSeek: (Long) -> Unit,
    onToggleControls: () -> Unit,
    onTogglePlayPause: () -> Unit = {},
    onZoomChange: (Boolean) -> Unit = {},
    onTransform: (scaleMultiplier: Float, deltaX: Float, deltaY: Float) -> Unit = { _, _, _ -> },
    onTransformEnd: () -> Unit = {},
    onResetTransform: () -> Unit = {},
    getCurrentPosition: () -> Long = { 0L },
    getDuration: () -> Long = { 0L },
    onSlideSeek: (targetPositionMs: Long, deltaMs: Long, currentPositionMs: Long, durationMs: Long) -> Unit = { _, _, _, _ -> },
    onSlideSeekEnd: (targetPositionMs: Long) -> Unit = {},
    onSlideSeekCancel: () -> Unit = {},
    onLongPressSpeedStart: (speed: Float) -> Unit = {},
    onLongPressSpeedEnd: () -> Unit = {},
    onSurfaceViewAvailable: (SurfaceView) -> Unit = {},
    subtitleConfigVersion: Int = 0,
    pauseOnBackground: Boolean = true,
    isLiveStream: Boolean = false,
    onSwipeRight: () -> Unit = {},
    onSwipeLeft: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val animatedScale by animateFloatAsState(
        targetValue = scale,
        animationSpec = if (scale == 1f && offsetX == 0f && offsetY == 0f) tween(durationMillis = 250) else snap(),
        label = "video_scale"
    )
    val animatedOffsetX by animateFloatAsState(
        targetValue = offsetX,
        animationSpec = if (scale == 1f && offsetX == 0f && offsetY == 0f) tween(durationMillis = 250) else snap(),
        label = "video_offset_x"
    )
    val animatedOffsetY by animateFloatAsState(
        targetValue = offsetY,
        animationSpec = if (scale == 1f && offsetX == 0f && offsetY == 0f) tween(durationMillis = 250) else snap(),
        label = "video_offset_y"
    )
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val surfaceModifier = Modifier.fillMaxSize()

    Box(
        modifier = modifier.background(Color.Black)
    ) {
        if (mpvPlayer != null) {
            MpvVideoSurface(
                player = mpvPlayer,
                lifecycle = lifecycle,
                scale = animatedScale,
                offsetX = animatedOffsetX,
                offsetY = animatedOffsetY,
                resizeMode = resizeMode,
                audioManager = audioManager,
                isHdr = isHdr,
                onToggleControls = onToggleControls,
                onSeek = onSeek,
                onVolumeChange = onVolumeChange,
                onBrightnessChange = onBrightnessChange,
                getCurrentVolumeLevel = getCurrentVolumeLevel,
                getCurrentBrightnessLevel = getCurrentBrightnessLevel,
                onZoomChange = onZoomChange,
                onTransform = onTransform,
                onTransformEnd = onTransformEnd,
                onResetTransform = onResetTransform,
                onTogglePlayPause = onTogglePlayPause,
                getCurrentPosition = getCurrentPosition,
                getDuration = getDuration,
                onSlideSeek = onSlideSeek,
                onSlideSeekEnd = onSlideSeekEnd,
                onSlideSeekCancel = onSlideSeekCancel,
                onLongPressSpeedStart = onLongPressSpeedStart,
                onLongPressSpeedEnd = onLongPressSpeedEnd,
                onSurfaceViewAvailable = onSurfaceViewAvailable,
                subtitleConfigVersion = subtitleConfigVersion,
                pauseOnBackground = pauseOnBackground,
                isLiveStream = isLiveStream,
                onSwipeRight = onSwipeRight,
                onSwipeLeft = onSwipeLeft,
                modifier = surfaceModifier
            )
        } else if (player != null) {
            ExoPlayerView(
                player = player,
                lifecycle = lifecycle,
                scale = animatedScale,
                offsetX = animatedOffsetX,
                offsetY = animatedOffsetY,
                resizeMode = resizeMode,
                audioManager = audioManager,
                onToggleControls = onToggleControls,
                onSeek = onSeek,
                onVolumeChange = onVolumeChange,
                onBrightnessChange = onBrightnessChange,
                getCurrentVolumeLevel = getCurrentVolumeLevel,
                getCurrentBrightnessLevel = getCurrentBrightnessLevel,
                onZoomChange = onZoomChange,
                onTransform = onTransform,
                onTransformEnd = onTransformEnd,
                onResetTransform = onResetTransform,
                onTogglePlayPause = onTogglePlayPause,
                getCurrentPosition = getCurrentPosition,
                getDuration = getDuration,
                onSlideSeek = onSlideSeek,
                onSlideSeekEnd = onSlideSeekEnd,
                onSlideSeekCancel = onSlideSeekCancel,
                onLongPressSpeedStart = onLongPressSpeedStart,
                onLongPressSpeedEnd = onLongPressSpeedEnd,
                onSurfaceViewAvailable = onSurfaceViewAvailable,
                subtitleConfigVersion = subtitleConfigVersion,
                modifier = surfaceModifier
            )
        }
    }
}

@SuppressLint("ClickableViewAccessibility")
@UnstableApi
@Composable
private fun ExoPlayerView(
    player: ExoPlayer?,
    lifecycle: Lifecycle.Event,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    resizeMode: Int,
    audioManager: AudioManager,
    onToggleControls: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    getCurrentVolumeLevel: () -> Float,
    getCurrentBrightnessLevel: () -> Float,
    onZoomChange: (Boolean) -> Unit,
    onTransform: (scaleMultiplier: Float, deltaX: Float, deltaY: Float) -> Unit,
    onTransformEnd: () -> Unit,
    onResetTransform: () -> Unit,
    onTogglePlayPause: () -> Unit,
    getCurrentPosition: () -> Long = { 0L },
    getDuration: () -> Long = { 0L },
    onSlideSeek: (targetPositionMs: Long, deltaMs: Long, currentPositionMs: Long, durationMs: Long) -> Unit = { _, _, _, _ -> },
    onSlideSeekEnd: (targetPositionMs: Long) -> Unit = {},
    onSlideSeekCancel: () -> Unit = {},
    onLongPressSpeedStart: (speed: Float) -> Unit = {},
    onLongPressSpeedEnd: () -> Unit = {},
    onSurfaceViewAvailable: (SurfaceView) -> Unit = {},
    subtitleConfigVersion: Int = 0,
    modifier: Modifier
) {
    val context = LocalContext.current
    val playerPreferences = remember { PlayerPreferences(context) }

    AndroidView(
        factory = { viewContext ->
            PlayerView(viewContext).apply {
                keepScreenOn = true
                useController = false
                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                setKeepContentOnPlayerReset(true)
                this.resizeMode = resizeMode
                setBackgroundColor(android.graphics.Color.BLACK)
                setPadding(0, 0, 0, 0)
                clipChildren = false
                clipToPadding = false
                layoutParams = android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                )
                setDefaultArtwork(null)

                val helper = GestureHelper(
                    context = viewContext,
                    touchView = this,
                    audioManager = audioManager,
                    onShowControls = onToggleControls,
                    onSeek = onSeek,
                    onVolumeChange = onVolumeChange,
                    onBrightnessChange = onBrightnessChange,
                    getCurrentVolumeLevel = getCurrentVolumeLevel,
                    getCurrentBrightnessLevel = getCurrentBrightnessLevel,
                    onZoomChange = onZoomChange,
                    onTogglePlayPause = onTogglePlayPause,
                    getPlayer = { this.player },
                    onTransform = onTransform,
                    onTransformEnd = onTransformEnd,
                    onResetTransform = onResetTransform,
                    getCurrentPosition = { if (player != null) player.currentPosition else getCurrentPosition() },
                    getDuration = { if (player != null && player.duration > 0L) player.duration else getDuration() },
                    onSlideSeek = onSlideSeek,
                    onSlideSeekEnd = onSlideSeekEnd,
                    onSlideSeekCancel = onSlideSeekCancel,
                    onLongPressSpeedStart = onLongPressSpeedStart,
                    onLongPressSpeedEnd = onLongPressSpeedEnd
                )
                setOnTouchListener { _, event -> helper.handleTouchEvent(event) }
            }
        },
        update = { playerView ->
            (playerView.videoSurfaceView as? SurfaceView)?.let(onSurfaceViewAvailable)
            playerView.player = player
            playerView.resizeMode = resizeMode
            if (subtitleConfigVersion >= 0) {
                playerView.applySubtitlePreferences(playerPreferences)
            }

            val contentFrame = playerView.findViewById<View>(androidx.media3.ui.R.id.exo_content_frame)
                ?: (playerView.videoSurfaceView?.parent as? View)
                ?: playerView.videoSurfaceView
            contentFrame?.let { frame ->
                (frame.parent as? ViewGroup)?.clipChildren = false
                frame.scaleX = scale
                frame.scaleY = scale
                frame.translationX = offsetX
                frame.translationY = offsetY
            }

            val activity = playerView.context as? android.app.Activity
            val isInPip = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                activity?.isInPictureInPictureMode == true
            } else false

            when (lifecycle) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (!isInPip) {
                        playerView.onPause()
                        playerView.player?.pause()
                    }
                }
                Lifecycle.Event.ON_RESUME -> playerView.onResume()
                Lifecycle.Event.ON_STOP -> {
                    if (!isInPip) {
                        playerView.player?.pause()
                    }
                }
                else -> Unit
            }
        },
        modifier = modifier
    )
}

@UnstableApi
private fun PlayerView.applySubtitlePreferences(playerPreferences: PlayerPreferences) {
    val preserveStyles = playerPreferences.isPreserveSubtitleStylesEnabled()
    subtitleView?.apply {
        setApplyEmbeddedStyles(true)
        setApplyEmbeddedFontSizes(preserveStyles)
        val scaleFactor = (playerPreferences.getSubtitleFontSizeScale() * 0.1f).coerceIn(0.4f, 2.0f)
        setFractionalTextSize(0.0533f * scaleFactor)
        setStyle(
            CaptionStyleCompat(
                subtitleTextColorArgb(
                    playerPreferences.getSubtitleTextColor(),
                    playerPreferences.getSubtitleTextOpacityPercent()
                ),
                subtitleBackgroundColorArgb(playerPreferences.getSubtitleBackgroundColor()),
                android.graphics.Color.TRANSPARENT,
                subtitleEdgeType(playerPreferences.getSubtitleEdgeType()),
                subtitleEdgeColor(
                    playerPreferences.getSubtitleEdgeType(),
                    playerPreferences.getSubtitleTextColor()
                ),
                null
            )
        )
        setBottomPaddingFraction(
            playerPreferences.getSubtitlePosition().coerceIn(0, 50) / 100f
        )

        if (height > 0) {
            val topPaddingPx = (
                height * (playerPreferences.getSubtitleTopEdgePositionPercent().coerceIn(0, 50) / 100f)
                ).roundToInt()
            if (paddingTop != topPaddingPx) {
                setPadding(paddingLeft, topPaddingPx, paddingRight, paddingBottom)
            }
        }
    }
}

private fun subtitleTextSizeFraction(size: String): Float {
    return when (size) {
        PlayerPreferences.SUBTITLE_TEXT_SIZE_SMALL -> 0.04f
        PlayerPreferences.SUBTITLE_TEXT_SIZE_LARGE -> 0.065f
        PlayerPreferences.SUBTITLE_TEXT_SIZE_EXTRA_LARGE -> 0.08f
        else -> 0.0533f // Normal
    }
}

private fun subtitleTextColorArgb(color: String, opacityPercent: Int): Int {
    val baseColor = when (color) {
        PlayerPreferences.SUBTITLE_TEXT_COLOR_YELLOW -> android.graphics.Color.YELLOW
        PlayerPreferences.SUBTITLE_TEXT_COLOR_GREEN -> android.graphics.Color.GREEN
        PlayerPreferences.SUBTITLE_TEXT_COLOR_CYAN -> android.graphics.Color.CYAN
        PlayerPreferences.SUBTITLE_TEXT_COLOR_BLACK -> android.graphics.Color.BLACK
        else -> android.graphics.Color.WHITE
    }
    return applyAlphaToColor(baseColor, opacityPercent)
}

private fun subtitleBackgroundColorArgb(color: String): Int {
    return when (color) {
        PlayerPreferences.SUBTITLE_BACKGROUND_BLACK -> android.graphics.Color.BLACK
        PlayerPreferences.SUBTITLE_BACKGROUND_WHITE -> android.graphics.Color.WHITE
        else -> android.graphics.Color.TRANSPARENT
    }
}

private fun subtitleEdgeType(edgeType: String): Int {
    return when (edgeType) {
        PlayerPreferences.SUBTITLE_EDGE_TYPE_OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
        PlayerPreferences.SUBTITLE_EDGE_TYPE_DROP_SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        PlayerPreferences.SUBTITLE_EDGE_TYPE_RAISED -> CaptionStyleCompat.EDGE_TYPE_RAISED
        PlayerPreferences.SUBTITLE_EDGE_TYPE_DEPRESSED -> CaptionStyleCompat.EDGE_TYPE_DEPRESSED
        else -> CaptionStyleCompat.EDGE_TYPE_NONE
    }
}

private fun subtitleEdgeColor(edgeType: String, textColor: String): Int {
    if (edgeType == PlayerPreferences.SUBTITLE_EDGE_TYPE_NONE) {
        return android.graphics.Color.TRANSPARENT
    }
    return if (textColor == PlayerPreferences.SUBTITLE_TEXT_COLOR_BLACK) {
        android.graphics.Color.WHITE
    } else {
        android.graphics.Color.BLACK
    }
}

private fun applyAlphaToColor(color: Int, opacityPercent: Int): Int {
    val alpha = ((opacityPercent.coerceIn(0, 100) / 100f) * 255f).roundToInt().coerceIn(0, 255)
    return android.graphics.Color.argb(
        alpha,
        android.graphics.Color.red(color),
        android.graphics.Color.green(color),
        android.graphics.Color.blue(color)
    )
}