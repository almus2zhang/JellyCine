package com.jellycine.app.ui.screens.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.jellycine.shared.R
import com.jellycine.data.model.AudioTranscodeMode
import com.jellycine.player.core.AudioTrackInfo
import com.jellycine.player.core.SubtitleTrackInfo
import com.jellycine.player.preferences.PlayerPreferences

@Composable
fun PlaybackSpeedSelectionDialog(
    isVisible: Boolean,
    currentSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    if (!isVisible) return

    val speedOptions = PlayerPreferences.PLAYBACK_SPEED_OPTIONS
    TrackSelectionDialog(
        title = "倍速播放",
        helperText = "选择视频播放速度",
        itemCountLabel = "档位",
        icon = Icons.Outlined.Speed,
        accentColor = Color(0xFF00A9D6),
        tracks = speedOptions,
        currentTrack = speedOptions.minByOrNull { kotlin.math.abs(it - currentSpeed) } ?: 1.0f,
        onTrackSelected = { key ->
            key.toFloatOrNull()?.let(onSpeedSelected)
        },
        onDismiss = onDismiss,
        trackKey = { speed -> speed.toString() },
        isTrackSelected = { speed, selected ->
            selected != null && kotlin.math.abs(speed - selected) < 0.001f
        },
        trackDisplayInfo = { speed ->
            TrackDisplayInfo(
                title = PlayerPreferences.formatPlaybackSpeed(speed),
                subtitle = when {
                    kotlin.math.abs(speed - 1.0f) < 0.001f -> "正常速度"
                    speed < 1.0f -> "慢速播放"
                    else -> "加速播放"
                },
                description = ""
            )
        }
    )
}

@Composable
fun SkipIntroDialog(
    isVisible: Boolean,
    currentSkipSeconds: Int,
    currentSkipOutroSeconds: Int = 0,
    currentPositionMs: Long,
    durationMs: Long = 0L,
    serverIntroEndMs: Long?,
    onSetSkipIntroSeconds: (Int) -> Unit,
    onSetSkipOutroSeconds: (Int) -> Unit = {},
    onSkipIntroNow: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    if (!isVisible) return

    val introAccent = Color(0xFF10B981)
    val outroAccent = Color(0xFF38BDF8)
    val effectiveSkipTargetMs = when {
        currentSkipSeconds > 0 -> currentSkipSeconds * 1000L
        serverIntroEndMs != null && serverIntroEndMs > 0L -> serverIntroEndMs
        else -> 0L
    }
    val canSkipNow = effectiveSkipTargetMs > currentPositionMs + 1000L
    val currentPosSec = (currentPositionMs / 1000L).toInt().coerceAtLeast(0)
    val remainingMs = if (durationMs > 0L) (durationMs - currentPositionMs).coerceAtLeast(0L) else 0L
    val remainingSec = (remainingMs / 1000L).toInt().coerceAtLeast(0)

    fun formatClockMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        HideSystemBarsForDialogWindow()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.64f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints {
                val isLandscape = maxWidth > maxHeight
                val dialogWidthFraction = if (isLandscape) 0.72f else 0.94f
                val dialogMaxWidth: Dp = if (isLandscape) 480.dp else 460.dp

                Surface(
                    modifier = Modifier
                        .fillMaxWidth(dialogWidthFraction)
                        .widthIn(max = dialogMaxWidth)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    shape = RoundedCornerShape(22.dp),
                    tonalElevation = 12.dp,
                    shadowElevation = 22.dp,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = introAccent.copy(alpha = 0.25f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DialogHeader(
                            title = "片头设置",
                            helperText = if (serverIntroEndMs != null && serverIntroEndMs > 0L) {
                                "自动模式将使用 Emby 标记（片头 ${PlayerPreferences.formatSkipIntroDuration((serverIntroEndMs / 1000L).toInt())}）"
                            } else {
                                "自定义时长按剧集保存，设为「自动」则使用服务端检测"
                            },
                            itemCountLabel = "",
                            icon = Icons.Filled.FastForward,
                            accentColor = introAccent,
                            trackCount = 0,
                            onClose = onDismiss
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))

                        // Top bar: [设为片头]  当前时间 / 剩余时间  [设为片尾]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = {
                                    onSetSkipIntroSeconds(
                                        currentPosSec.coerceIn(0, PlayerPreferences.MAX_CUSTOM_SKIP_INTRO_SECONDS)
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = introAccent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, introAccent.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "设为片头",
                                    color = introAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .padding(vertical = 7.dp, horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${formatClockMs(currentPositionMs)} / ${if (durationMs > 0L) formatClockMs(remainingMs) else "--:--"}",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }

                            Surface(
                                onClick = {
                                    if (durationMs > 0L) {
                                        onSetSkipOutroSeconds(
                                            remainingSec.coerceIn(0, PlayerPreferences.MAX_CUSTOM_SKIP_OUTRO_SECONDS)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = outroAccent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, outroAccent.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "设为片尾",
                                    color = outroAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }

                        // Row 1: Intro adjustment (30, 15, 5, 1)
                        SkipDurationAdjustRow(
                            label = "片头",
                            seconds = currentSkipSeconds,
                            maxSeconds = PlayerPreferences.MAX_CUSTOM_SKIP_INTRO_SECONDS,
                            accentColor = introAccent,
                            onValueChange = onSetSkipIntroSeconds
                        )

                        // Row 2: Outro adjustment (remaining time: 30, 15, 5, 1)
                        SkipDurationAdjustRow(
                            label = "片尾(剩余)",
                            seconds = currentSkipOutroSeconds,
                            maxSeconds = PlayerPreferences.MAX_CUSTOM_SKIP_OUTRO_SECONDS,
                            accentColor = outroAccent,
                            onValueChange = onSetSkipOutroSeconds
                        )

                        if (canSkipNow) {
                            Surface(
                                onClick = {
                                    onSkipIntroNow(effectiveSkipTargetMs)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = introAccent,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FastForward,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "立即跳过片头（跳至 ${PlayerPreferences.formatSkipIntroDuration((effectiveSkipTargetMs / 1000L).toInt())}）",
                                        color = Color.Black,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SkipDurationAdjustRow(
    label: String,
    seconds: Int,
    maxSeconds: Int,
    accentColor: Color,
    onValueChange: (Int) -> Unit
) {
    val isAuto = seconds <= 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = PlayerPreferences.formatSkipIntroDuration(seconds),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isAuto) MaterialTheme.colorScheme.onSurfaceVariant else accentColor
                )
            }

            Surface(
                onClick = { onValueChange(0) },
                shape = RoundedCornerShape(999.dp),
                color = if (isAuto) accentColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
            ) {
                Text(
                    text = "自动",
                    fontSize = 11.sp,
                    fontWeight = if (isAuto) FontWeight.Bold else FontWeight.Medium,
                    color = if (isAuto) Color.Black else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }

        val steps = listOf(-30, -15, -5, -1, 1, 5, 15, 30)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            steps.forEach { delta ->
                val text = if (delta > 0) "+$delta" else "$delta"
                Surface(
                    onClick = { onValueChange((seconds + delta).coerceIn(0, maxSeconds)) },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = text,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AudioTrackSelectionDialog(
    isVisible: Boolean,
    audioTracks: List<AudioTrackInfo>,
    currentAudioTrack: AudioTrackInfo?,
    onTrackSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (!isVisible) return

    TrackSelectionDialog(
        title = stringResource(R.string.player_dialog_audio_title),
        helperText = stringResource(R.string.player_dialog_audio_summary),
        itemCountLabel = stringResource(R.string.player_dialog_tracks_count),
        icon = Icons.Rounded.GraphicEq,
        accentColor = Color(0xFF00A9D6),
        tracks = audioTracks,
        currentTrack = currentAudioTrack,
        onTrackSelected = onTrackSelected,
        onDismiss = onDismiss,
        trackKey = { track -> track.id },
        isTrackSelected = { track, selected -> track.id == selected?.id },
        trackDisplayInfo = { track ->
            TrackDisplayInfo(
                title = track.label.takeIf { it.isNotBlank() }.orEmpty(),
                subtitle = buildAudioTrackSubtitle(track),
                description = buildAudioTrackDescription(track)
            )
        }
    )
}

@Composable
fun SubtitleTrackSelectionDialog(
    isVisible: Boolean,
    subtitleTracks: List<SubtitleTrackInfo>,
    currentSubtitleTrack: SubtitleTrackInfo?,
    currentSecondarySubtitleTrack: SubtitleTrackInfo? = null,
    onTrackSelected: (String) -> Unit,
    onSecondaryTrackSelected: (String) -> Unit = {},
    onOpenSubtitleSettings: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    if (!isVisible) return

    val subtitleAccentColor = Color(0xFFFF6B3B)
    var selectedTab by remember { mutableStateOf(0) }

    val activeCurrentTrack = if (selectedTab == 0) {
        currentSubtitleTrack
    } else {
        currentSecondarySubtitleTrack ?: subtitleTracks.firstOrNull { it.id == "off" || it.streamIndex == -1 }
    }

    TrackSelectionDialog(
        title = stringResource(R.string.player_dialog_subtitles_title),
        helperText = stringResource(R.string.player_dialog_subtitles_summary),
        itemCountLabel = stringResource(R.string.player_dialog_tracks_count),
        icon = Icons.Rounded.ClosedCaption,
        accentColor = subtitleAccentColor,
        tracks = subtitleTracks,
        currentTrack = activeCurrentTrack,
        onTrackSelected = { trackId ->
            if (selectedTab == 0) {
                onTrackSelected(trackId)
            } else {
                onSecondaryTrackSelected(trackId)
            }
        },
        onDismiss = onDismiss,
        trackKey = { track -> track.id },
        isTrackSelected = { track, selected -> track.id == selected?.id },
        trackDisplayInfo = { track ->
            TrackDisplayInfo(
                title = track.label.takeIf { it.isNotBlank() }.orEmpty(),
                subtitle = buildSubtitleTrackSubtitle(track),
                description = buildSubtitleTrackDescription(track)
            )
        },
        headerExtraContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabs = listOf("主字幕", "第二字幕 / 弹幕")
                    tabs.forEachIndexed { index, tabTitle ->
                        val isTabActive = selectedTab == index
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (isTabActive) subtitleAccentColor else Color.Transparent
                                )
                                .clickable { selectedTab = index }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tabTitle,
                                fontSize = 13.sp,
                                fontWeight = if (isTabActive) FontWeight.Bold else FontWeight.Medium,
                                color = if (isTabActive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (selectedTab == 1) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = subtitleAccentColor.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, subtitleAccentColor.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = "💡 第二字幕与主字幕同时呈现，支持 ASS 弹幕横向滚动或双语字幕",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }

                if (onOpenSubtitleSettings != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(subtitleAccentColor.copy(alpha = 0.12f))
                            .border(1.dp, subtitleAccentColor.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                            .clickable { onOpenSubtitleSettings() }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Subtitles,
                                contentDescription = null,
                                tint = subtitleAccentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "字幕样式与位置设置",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "设置 >",
                            fontSize = 12.sp,
                            color = subtitleAccentColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    )
}

@Composable
fun SubtitleSettingsDialog(
    isVisible: Boolean,
    subtitleDelay: Double = 0.0,
    fontSizeScale: Int = 10,
    textColor: String = "White",
    bottomPositionPercent: Int = 6,
    onAdjustSubtitleDelay: ((Double) -> Unit)? = null,
    onResetSubtitleDelay: (() -> Unit)? = null,
    onUpdateSubtitleStyle: ((fontSizeScale: Int?, textColor: String?, positionPercent: Int?) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    if (!isVisible) return

    val subtitleAccentColor = Color(0xFFFF6B3B)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        HideSystemBarsForDialogWindow()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.64f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints {
                val isLandscape = maxWidth > maxHeight
                val dialogWidthFraction = if (isLandscape) 0.62f else 0.88f
                val dialogMaxWidth: Dp = if (isLandscape) 420.dp else 460.dp

                Surface(
                    modifier = Modifier
                        .fillMaxWidth(dialogWidthFraction)
                        .widthIn(max = dialogMaxWidth)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    shape = RoundedCornerShape(24.dp),
                    tonalElevation = 12.dp,
                    shadowElevation = 22.dp,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = subtitleAccentColor.copy(alpha = 0.25f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DialogHeader(
                            title = "字幕样式与设置",
                            helperText = "调节字幕位置、大小、颜色及同步延迟",
                            itemCountLabel = "",
                            icon = Icons.Outlined.Subtitles,
                            accentColor = subtitleAccentColor,
                            trackCount = 0,
                            onClose = onDismiss
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))

                        if (onAdjustSubtitleDelay != null) {
                            SubtitleDelaySection(
                                subtitleDelay = subtitleDelay,
                                onAdjustSubtitleDelay = onAdjustSubtitleDelay,
                                onResetSubtitleDelay = onResetSubtitleDelay,
                                accentColor = subtitleAccentColor
                            )
                        }

                        if (onUpdateSubtitleStyle != null) {
                            SubtitleStyleSection(
                                fontSizeScale = fontSizeScale,
                                textColor = textColor,
                                bottomPositionPercent = bottomPositionPercent,
                                onUpdateSubtitleStyle = onUpdateSubtitleStyle,
                                accentColor = subtitleAccentColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StreamingQualitySelectionDialog(
    isVisible: Boolean,
    qualityOptions: List<String>,
    currentQuality: String,
    onQualitySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (!isVisible) return

    val options = qualityOptions.map { quality ->
        StreamingQualityOption(
            id = quality,
            label = quality,
            description = if (quality.equals(PlayerPreferences.STREAMING_QUALITY_ORIGINAL, ignoreCase = true)) {
                stringResource(R.string.player_dialog_streaming_quality_original_summary)
            } else {
                ""
            }
        )
    }
    val selectedOption = options.firstOrNull { it.id == currentQuality }

    TrackSelectionDialog(
        title = stringResource(R.string.player_dialog_streaming_quality_title),
        helperText = stringResource(R.string.player_dialog_streaming_quality_summary),
        itemCountLabel = stringResource(R.string.player_dialog_streaming_quality_count),
        icon = Icons.Rounded.Tune,
        accentColor = Color(0xFF3B82F6),
        tracks = options,
        currentTrack = selectedOption,
        onTrackSelected = onQualitySelected,
        onDismiss = onDismiss,
        trackKey = { option -> option.id },
        isTrackSelected = { option, selected -> option.id == selected?.id },
        trackDisplayInfo = { option ->
            TrackDisplayInfo(
                title = option.label,
                subtitle = option.description,
                description = ""
            )
        }
    )
}

@Composable
fun AudioTranscodingModeDialog(
    isVisible: Boolean,
    currentMode: AudioTranscodeMode,
    onModeSelected: (AudioTranscodeMode) -> Unit,
    onDismiss: () -> Unit
) {
    if (!isVisible) return

    val options = AudioTranscodeMode.entries.map { mode ->
        AudioTranscodingModeOption(
            id = mode.preferenceValue,
            mode = mode,
            label = mode.displayName,
            description = when (mode) {
                AudioTranscodeMode.AUTO -> stringResource(R.string.player_dialog_audio_mode_auto_summary)
                AudioTranscodeMode.STEREO -> stringResource(R.string.player_dialog_audio_mode_stereo_summary)
                AudioTranscodeMode.SURROUND_5_1 -> stringResource(R.string.player_dialog_audio_mode_surround_summary)
                AudioTranscodeMode.PASSTHROUGH -> stringResource(R.string.player_dialog_audio_mode_passthrough_summary)
            },
            channelSummary = when (mode.maxAudioChannels) {
                "2" -> stringResource(R.string.player_dialog_audio_mode_channels_2)
                "6" -> stringResource(R.string.player_dialog_audio_mode_channels_6)
                "8" -> stringResource(R.string.player_dialog_audio_mode_channels_8)
                else -> ""
            }
        )
    }
    val selectedOption = options.firstOrNull { it.mode == currentMode }

    TrackSelectionDialog(
        title = stringResource(R.string.player_dialog_audio_transcoding_title),
        helperText = stringResource(R.string.player_dialog_audio_transcoding_summary),
        itemCountLabel = stringResource(R.string.player_dialog_audio_transcoding_count),
        icon = Icons.Rounded.GraphicEq,
        accentColor = Color(0xFF0EA5E9),
        tracks = options,
        currentTrack = selectedOption,
        onTrackSelected = { selectedId ->
            options.firstOrNull { it.id == selectedId }?.mode?.let(onModeSelected)
        },
        onDismiss = onDismiss,
        trackKey = { option -> option.id },
        isTrackSelected = { option, selected -> option.id == selected?.id },
        trackDisplayInfo = { option ->
            TrackDisplayInfo(
                title = option.label,
                subtitle = option.description,
                description = option.channelSummary
            )
        }
    )
}

@Composable
private fun <T> TrackSelectionDialog(
    title: String,
    helperText: String,
    itemCountLabel: String,
    icon: ImageVector,
    accentColor: Color,
    tracks: List<T>,
    currentTrack: T?,
    onTrackSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    trackKey: (T) -> String,
    isTrackSelected: (T, T?) -> Boolean,
    trackDisplayInfo: (T) -> TrackDisplayInfo,
    headerExtraContent: (@Composable () -> Unit)? = null
) where T : Any {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        HideSystemBarsForDialogWindow()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.64f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints {
                val isLandscape = maxWidth > maxHeight
                val dialogWidthFraction = if (isLandscape) 0.65f else 0.86f
                val dialogMaxWidth: Dp = if (isLandscape) 440.dp else 460.dp
                val listMaxHeight: Dp = if (isLandscape) {
                    if (headerExtraContent != null) 190.dp else 250.dp
                } else {
                    340.dp
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth(dialogWidthFraction)
                        .widthIn(max = dialogMaxWidth)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    shape = RoundedCornerShape(24.dp),
                    tonalElevation = 12.dp,
                    shadowElevation = 22.dp,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = accentColor.copy(alpha = 0.25f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DialogHeader(
                            title = title,
                            helperText = helperText,
                            itemCountLabel = itemCountLabel,
                            icon = icon,
                            accentColor = accentColor,
                            trackCount = tracks.size,
                            onClose = onDismiss
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))

                        if (headerExtraContent != null) {
                            headerExtraContent()
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                        }

                        if (tracks.isEmpty()) {
                            EmptyState()
                        } else {
                            LazyColumn(
                                modifier = Modifier.heightIn(max = listMaxHeight),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(
                                    items = tracks,
                                    key = { _, track ->
                                        trackKey(track)
                                    }
                                ) { index, track ->
                                    val displayInfo = trackDisplayInfo(track)
                                    val isSelected = isTrackSelected(track, currentTrack)
                                    val trackId = trackKey(track)

                                    TrackRow(
                                        indexLabel = (index + 1).toString(),
                                        title = displayInfo.title,
                                        subtitle = displayInfo.subtitle,
                                        description = displayInfo.description,
                                        isSelected = isSelected,
                                        accentColor = accentColor,
                                        onSelected = { onTrackSelected(trackId) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HideSystemBarsForDialogWindow() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        window?.let { dialogWindow ->
            val controller = WindowCompat.getInsetsController(dialogWindow, dialogWindow.decorView)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onDispose { }
    }
}

@Composable
private fun DialogHeader(
    title: String,
    helperText: String,
    itemCountLabel: String,
    icon: ImageVector,
    accentColor: Color,
    trackCount: Int,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        color = accentColor.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = accentColor.copy(alpha = 0.34f),
                        shape = RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val helperLine = if (helperText.isBlank()) {
                    "$trackCount $itemCountLabel"
                } else {
                    "$trackCount $itemCountLabel - $helperText"
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = helperLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TrackRow(
    indexLabel: String,
    title: String,
    subtitle: String,
    description: String,
    isSelected: Boolean,
    accentColor: Color,
    onSelected: () -> Unit
) {
    val containerColor = if (isSelected) {
        accentColor.copy(alpha = 0.11f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.46f)
    }

    val borderColor = if (isSelected) {
        accentColor.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onSelected),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)
                )
            ) {
                Text(
                    text = indexLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (title.isNotEmpty()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (description.isNotEmpty()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            SelectionIndicator(
                isSelected = isSelected,
                accentColor = accentColor
            )
        }
    }
}

@Composable
private fun SelectionIndicator(
    isSelected: Boolean,
    accentColor: Color
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .background(
                color = if (isSelected) accentColor else Color.Transparent,
                shape = CircleShape
            )
            .border(
                width = 1.5.dp,
                color = if (isSelected) accentColor else MaterialTheme.colorScheme.outline,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = Color.White,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun EmptyState() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
        )
    ) {
        Text(
            text = stringResource(R.string.player_dialog_no_tracks_available),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp)
        )
    }
}

private data class TrackDisplayInfo(
    val title: String,
    val subtitle: String,
    val description: String = ""
)

private data class StreamingQualityOption(
    val id: String,
    val label: String,
    val description: String
)

private data class AudioTranscodingModeOption(
    val id: String,
    val mode: AudioTranscodeMode,
    val label: String,
    val description: String,
    val channelSummary: String
)

private fun buildAudioTrackSubtitle(track: AudioTrackInfo): String {
    return buildList {
        track.language?.takeIf { it.isNotEmpty() && !it.equals("und", ignoreCase = true) }?.let {
            add(it.uppercase())
        }

        track.codec?.takeIf { it.isNotEmpty() }?.let { codec ->
            val codecName = when (codec.lowercase()) {
                "aac" -> "AAC"
                "mp3" -> "MP3"
                "ac3" -> "Dolby Digital"
                "eac3" -> "Dolby Digital Plus"
                "truehd" -> "Dolby TrueHD"
                "dts" -> "DTS"
                "dtshd" -> "DTS-HD"
                "flac" -> "FLAC"
                "opus" -> "Opus"
                "vorbis" -> "Vorbis"
                else -> codec.uppercase()
            }
            add(codecName)
        }

        if (track.channelCount > 0) {
            val channelText = when (track.channelCount) {
                1 -> "Mono"
                2 -> "Stereo"
                6 -> "5.1"
                8 -> "7.1"
                else -> "${track.channelCount}ch"
            }
            add(channelText)
        }
    }.joinToString(" | ")
}

private fun buildAudioTrackDescription(track: AudioTrackInfo): String {
    return buildList {
        track.codec?.lowercase()?.let { codec ->
            when {
                codec.contains("truehd") -> add("Lossless Audio")
                codec.contains("flac") -> add("Lossless Audio")
                codec.contains("dts") -> add("High Quality Audio")
                codec.contains("eac3") -> add("Enhanced Audio")
                codec.contains("ac3") -> add("Standard Audio")
                codec.contains("aac") -> add("Compressed Audio")
                codec.contains("mp3") -> add("Basic Audio")
            }
        }

        if (track.channelCount >= 6) {
            add("Surround Sound")
        }
    }.joinToString(" | ")
}

private fun buildSubtitleTrackSubtitle(track: SubtitleTrackInfo): String {
    return buildList {
        if (track.isDanmaku) add("弹幕")
        track.language?.takeIf {
            it.isNotEmpty() &&
                !it.equals("und", ignoreCase = true)
        }?.let {
            add(it.uppercase())
        }
        if (track.isForced) add("FORCED")
        if (track.isDefault) add("DEFAULT")
    }.joinToString(" | ")
}

private fun buildSubtitleTrackDescription(track: SubtitleTrackInfo): String {
    return buildList {
        if (track.isDanmaku) add("ASS 弹幕格式字幕")
        if (track.isForced) add("Forced subtitles")
        if (track.isDefault) add("Default track")
    }.joinToString(" | ")
}

@Composable
private fun SubtitleDelaySection(
    subtitleDelay: Double,
    onAdjustSubtitleDelay: ((Double) -> Unit)?,
    onResetSubtitleDelay: (() -> Unit)?,
    accentColor: Color
) {
    val hasOffset = kotlin.math.abs(subtitleDelay) >= 0.05
    val directionLabel = when {
        subtitleDelay > 0.04 -> stringResource(R.string.player_dialog_subtitles_delay_later)
        subtitleDelay < -0.04 -> stringResource(R.string.player_dialog_subtitles_delay_earlier)
        else -> ""
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = accentColor
                    )
                    Text(
                        text = stringResource(R.string.player_dialog_subtitles_delay_title),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (hasOffset) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(
                        1.dp,
                        if (hasOffset) accentColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
                    ),
                    modifier = Modifier.clickable(enabled = hasOffset) {
                        onResetSubtitleDelay?.invoke()
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (hasOffset) {
                                String.format(Locale.US, "%+.1fs", subtitleDelay)
                            } else {
                                "0.0s"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (hasOffset) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (directionLabel.isNotEmpty()) {
                            Text(
                                text = directionLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal,
                                color = accentColor.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DelayStepButton(
                    label = "-0.5s",
                    accentColor = accentColor,
                    isHighlight = false,
                    onClick = { onAdjustSubtitleDelay?.invoke(-0.5) },
                    modifier = Modifier.weight(1f)
                )
                DelayStepButton(
                    label = "-0.1s",
                    accentColor = accentColor,
                    isHighlight = false,
                    onClick = { onAdjustSubtitleDelay?.invoke(-0.1) },
                    modifier = Modifier.weight(1f)
                )
                DelayStepButton(
                    label = stringResource(R.string.player_dialog_subtitles_delay_reset),
                    accentColor = accentColor,
                    isHighlight = hasOffset,
                    onClick = { onResetSubtitleDelay?.invoke() },
                    modifier = Modifier.weight(1.1f)
                )
                DelayStepButton(
                    label = "+0.1s",
                    accentColor = accentColor,
                    isHighlight = false,
                    onClick = { onAdjustSubtitleDelay?.invoke(0.1) },
                    modifier = Modifier.weight(1f)
                )
                DelayStepButton(
                    label = "+0.5s",
                    accentColor = accentColor,
                    isHighlight = false,
                    onClick = { onAdjustSubtitleDelay?.invoke(0.5) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DelayStepButton(
    label: String,
    accentColor: Color,
    isHighlight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor = if (isHighlight) {
        accentColor.copy(alpha = 0.18f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }
    val borderColor = if (isHighlight) {
        accentColor.copy(alpha = 0.5f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
    }
    val textColor = if (isHighlight) {
        accentColor
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SubtitleStyleSection(
    fontSizeScale: Int,
    textColor: String,
    bottomPositionPercent: Int,
    onUpdateSubtitleStyle: (fontSizeScale: Int?, textColor: String?, positionPercent: Int?) -> Unit,
    accentColor: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = accentColor
                )
                Text(
                    text = "字幕样式与位置",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "字号",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(28.dp)
                )
                val sizes = listOf(
                    "小" to 8,
                    "标准" to 10,
                    "大" to 13,
                    "特大" to 16
                )
                sizes.forEach { (label, scale) ->
                    val isSelected = fontSizeScale == scale
                    StyleChip(
                        label = label,
                        isSelected = isSelected,
                        accentColor = accentColor,
                        onClick = { onUpdateSubtitleStyle(scale, null, null) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "颜色",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(28.dp)
                )
                val colors = listOf(
                    Triple("白色", PlayerPreferences.SUBTITLE_TEXT_COLOR_WHITE, Color(0xFFFFFFFF)),
                    Triple("黄色", PlayerPreferences.SUBTITLE_TEXT_COLOR_YELLOW, Color(0xFFFFEB3B)),
                    Triple("浅蓝", PlayerPreferences.SUBTITLE_TEXT_COLOR_CYAN, Color(0xFF00E5FF)),
                    Triple("浅绿", PlayerPreferences.SUBTITLE_TEXT_COLOR_GREEN, Color(0xFF69F0AE))
                )
                colors.forEach { (label, colorKey, dotColor) ->
                    val isSelected = textColor.equals(colorKey, ignoreCase = true)
                    ColorChip(
                        label = label,
                        dotColor = dotColor,
                        isSelected = isSelected,
                        accentColor = accentColor,
                        onClick = { onUpdateSubtitleStyle(null, colorKey, null) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "位置",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(28.dp)
                )
                val positions = listOf(
                    "靠底" to 3,
                    "默认" to 6,
                    "稍高" to 12,
                    "居中" to 22
                )
                positions.forEach { (label, pos) ->
                    val isSelected = bottomPositionPercent == pos
                    StyleChip(
                        label = label,
                        isSelected = isSelected,
                        accentColor = accentColor,
                        onClick = { onUpdateSubtitleStyle(null, null, pos) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StyleChip(
    label: String,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor = if (isSelected) {
        accentColor.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val borderColor = if (isSelected) {
        accentColor.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
    }
    val textColor = if (isSelected) {
        accentColor
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ColorChip(
    label: String,
    dotColor: Color,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor = if (isSelected) {
        accentColor.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val borderColor = if (isSelected) {
        accentColor.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
    }
    val textColor = if (isSelected) {
        accentColor
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(dotColor, CircleShape)
                    .border(0.5.dp, Color.Black.copy(alpha = 0.3f), CircleShape)
            )
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1
            )
        }
    }
}

