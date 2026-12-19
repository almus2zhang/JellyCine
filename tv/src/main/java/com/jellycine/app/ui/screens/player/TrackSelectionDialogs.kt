package com.jellycine.app.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    TvSidePanel(
        title = "倍速播放",
        icon = Icons.Outlined.Speed,
        accentColor = Color(0xFF00A9D6),
        trackCount = speedOptions.size,
        onDismiss = onDismiss
    ) {
        itemsIndexed(speedOptions) { index, speed ->
            val isSelected = kotlin.math.abs(speed - currentSpeed) < 0.001f
            TvTrackItem(
                title = PlayerPreferences.formatPlaybackSpeed(speed),
                subtitle = when {
                    kotlin.math.abs(speed - 1.0f) < 0.001f -> "正常速度"
                    speed < 1.0f -> "慢速播放"
                    else -> "加速播放"
                },
                description = "",
                isSelected = isSelected,
                accentColor = Color(0xFF00A9D6),
                requestFocus = isSelected || index == 0,
                onSelect = { onSpeedSelected(speed) }
            )
        }
    }
}

@Composable
fun SkipIntroSelectionDialog(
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
    val currentPosSec = (currentPositionMs / 1000L).toInt()
        .coerceIn(0, PlayerPreferences.MAX_CUSTOM_SKIP_INTRO_SECONDS)
    val remainingMs = if (durationMs > 0L) (durationMs - currentPositionMs).coerceAtLeast(0L) else 0L
    val remainingSec = (remainingMs / 1000L).toInt()
        .coerceIn(0, PlayerPreferences.MAX_CUSTOM_SKIP_OUTRO_SECONDS)

    fun formatClockMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            String.format(java.util.Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
        }
    }

    TvSidePanel(
        title = "片头设置",
        icon = Icons.Filled.FastForward,
        accentColor = introAccent,
        trackCount = 0,
        onDismiss = onDismiss
    ) {
        item(key = "time_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "当前 / 剩余",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp
                )
                Text(
                    text = "${formatClockMs(currentPositionMs)} / ${if (durationMs > 0L) formatClockMs(remainingMs) else "--:--"}",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        item(key = "set_intro_outro_quick") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvCompactChipButton(
                    text = "设为片头",
                    accentColor = introAccent,
                    isHighlighted = true,
                    requestFocus = true,
                    modifier = Modifier.weight(1f),
                    onClick = { onSetSkipIntroSeconds(currentPosSec) }
                )
                TvCompactChipButton(
                    text = "设为片尾",
                    accentColor = outroAccent,
                    isHighlighted = true,
                    modifier = Modifier.weight(1f),
                    onClick = { if (durationMs > 0L) onSetSkipOutroSeconds(remainingSec) }
                )
            }
        }
        item(key = "intro_adjust_row") {
            TvSkipAdjustSection(
                label = "片头",
                seconds = currentSkipSeconds,
                maxSeconds = PlayerPreferences.MAX_CUSTOM_SKIP_INTRO_SECONDS,
                accentColor = introAccent,
                onValueChange = onSetSkipIntroSeconds
            )
        }
        item(key = "outro_adjust_row") {
            TvSkipAdjustSection(
                label = "片尾(剩余)",
                seconds = currentSkipOutroSeconds,
                maxSeconds = PlayerPreferences.MAX_CUSTOM_SKIP_OUTRO_SECONDS,
                accentColor = outroAccent,
                onValueChange = onSetSkipOutroSeconds
            )
        }
        if (canSkipNow) {
            item(key = "skip_now") {
                TvTrackItem(
                    title = "立即跳过片头",
                    subtitle = "跳至 ${PlayerPreferences.formatSkipIntroDuration((effectiveSkipTargetMs / 1000L).toInt())}",
                    description = "",
                    isSelected = false,
                    accentColor = introAccent,
                    requestFocus = false,
                    onSelect = {
                        onSkipIntroNow(effectiveSkipTargetMs)
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
private fun TvSkipAdjustSection(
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
            .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = PlayerPreferences.formatSkipIntroDuration(seconds),
                    color = if (isAuto) Color.White.copy(alpha = 0.65f) else accentColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            TvCompactChipButton(
                text = "自动",
                accentColor = accentColor,
                isHighlighted = isAuto,
                onClick = { onValueChange(0) }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(-30, -15, -5, -1).forEach { delta ->
                TvCompactChipButton(
                    text = "$delta",
                    accentColor = accentColor,
                    modifier = Modifier.weight(1f),
                    onClick = { onValueChange((seconds + delta).coerceIn(0, maxSeconds)) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(1, 5, 15, 30).forEach { delta ->
                TvCompactChipButton(
                    text = "+$delta",
                    accentColor = accentColor,
                    modifier = Modifier.weight(1f),
                    onClick = { onValueChange((seconds + delta).coerceIn(0, maxSeconds)) }
                )
            }
        }
    }
}

@Composable
private fun TvCompactChipButton(
    text: String,
    accentColor: Color,
    isHighlighted: Boolean = false,
    requestFocus: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .focusRequester(focusRequester)
            .onFocusChanged { isFocused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> {
                            onClick()
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .focusable()
            .background(
                color = when {
                    isFocused -> accentColor
                    isHighlighted -> accentColor.copy(alpha = 0.25f)
                    else -> Color.White.copy(alpha = 0.12f)
                },
                shape = RoundedCornerShape(8.dp)
            )
            .then(
                if (isFocused) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(8.dp))
                else Modifier
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (isFocused) Color.Black else Color.White,
            fontSize = 12.sp,
            fontWeight = if (isFocused || isHighlighted) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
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

    TvSidePanel(
        title = stringResource(R.string.player_dialog_audio_title),
        icon = Icons.Rounded.GraphicEq,
        accentColor = Color(0xFF00A9D6),
        trackCount = audioTracks.size,
        onDismiss = onDismiss
    ) {
        itemsIndexed(audioTracks, key = { _, t -> t.id }) { index, track ->
            val isSelected = track.id == currentAudioTrack?.id
            TvTrackItem(
                title = track.label.takeIf { it.isNotBlank() } ?: "Track ${index + 1}",
                subtitle = buildAudioTrackSubtitle(track),
                description = buildAudioTrackDescription(track),
                isSelected = isSelected,
                accentColor = Color(0xFF00A9D6),
                requestFocus = isSelected || (currentAudioTrack == null && index == 0),
                onSelect = { onTrackSelected(track.id) }
            )
        }
    }
}

@Composable
fun SubtitleTrackSelectionDialog(
    isVisible: Boolean,
    subtitleTracks: List<SubtitleTrackInfo>,
    currentSubtitleTrack: SubtitleTrackInfo?,
    onTrackSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (!isVisible) return

    TvSidePanel(
        title = stringResource(R.string.player_dialog_subtitles_title),
        icon = Icons.Rounded.ClosedCaption,
        accentColor = Color(0xFFFF6B3B),
        trackCount = subtitleTracks.size,
        onDismiss = onDismiss
    ) {
        itemsIndexed(subtitleTracks, key = { _, t -> t.id }) { index, track ->
            val isSelected = track.id == currentSubtitleTrack?.id
            TvTrackItem(
                title = track.label.takeIf { it.isNotBlank() } ?: "Track ${index + 1}",
                subtitle = buildSubtitleTrackSubtitle(track),
                description = buildSubtitleTrackDescription(track),
                isSelected = isSelected,
                accentColor = Color(0xFFFF6B3B),
                requestFocus = isSelected || (currentSubtitleTrack == null && index == 0),
                onSelect = { onTrackSelected(track.id) }
            )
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

    TvSidePanel(
        title = stringResource(R.string.player_dialog_streaming_quality_title),
        icon = Icons.Rounded.Tune,
        accentColor = Color(0xFF3B82F6),
        trackCount = qualityOptions.size,
        onDismiss = onDismiss
    ) {
        itemsIndexed(qualityOptions) { index, quality ->
            val isSelected = quality == currentQuality
            TvTrackItem(
                title = quality,
                subtitle = if (quality.equals(PlayerPreferences.STREAMING_QUALITY_ORIGINAL, ignoreCase = true)) {
                    stringResource(R.string.player_dialog_streaming_quality_original_summary)
                } else "",
                description = "",
                isSelected = isSelected,
                accentColor = Color(0xFF3B82F6),
                requestFocus = isSelected || index == 0,
                onSelect = { onQualitySelected(quality) }
            )
        }
    }
}

@Composable
fun AudioTranscodingModeDialog(
    isVisible: Boolean,
    currentMode: AudioTranscodeMode,
    onModeSelected: (AudioTranscodeMode) -> Unit,
    onDismiss: () -> Unit
) {
    if (!isVisible) return

    val modes = AudioTranscodeMode.entries

    TvSidePanel(
        title = stringResource(R.string.player_dialog_audio_transcoding_title),
        icon = Icons.Rounded.GraphicEq,
        accentColor = Color(0xFF0EA5E9),
        trackCount = modes.size,
        onDismiss = onDismiss
    ) {
        itemsIndexed(modes.toList()) { _, mode ->
            val isSelected = mode == currentMode
            TvTrackItem(
                title = mode.displayName,
                subtitle = when (mode) {
                    AudioTranscodeMode.AUTO -> stringResource(R.string.player_dialog_audio_mode_auto_summary)
                    AudioTranscodeMode.STEREO -> stringResource(R.string.player_dialog_audio_mode_stereo_summary)
                    AudioTranscodeMode.SURROUND_5_1 -> stringResource(R.string.player_dialog_audio_mode_surround_summary)
                    AudioTranscodeMode.PASSTHROUGH -> stringResource(R.string.player_dialog_audio_mode_passthrough_summary)
                },
                description = when (mode.maxAudioChannels) {
                    "2" -> stringResource(R.string.player_dialog_audio_mode_channels_2)
                    "6" -> stringResource(R.string.player_dialog_audio_mode_channels_6)
                    "8" -> stringResource(R.string.player_dialog_audio_mode_channels_8)
                    else -> ""
                },
                isSelected = isSelected,
                accentColor = Color(0xFF0EA5E9),
                requestFocus = isSelected,
                onSelect = { onModeSelected(mode) }
            )
        }
    }
}

@Composable
private fun TvSidePanel(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    trackCount: Int,
    onDismiss: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.7f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(320.dp)
                .align(Alignment.CenterEnd)
                .background(
                    Color.Black,
                    RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 20.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .background(accentColor.copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$trackCount available",
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.08f))
                )

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                                onDismiss()
                                true
                            } else false
                        },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
private fun TvTrackItem(
    title: String,
    subtitle: String,
    description: String,
    isSelected: Boolean,
    accentColor: Color,
    requestFocus: Boolean,
    onSelect: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    if (requestFocus) {
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }
    }

    val bgColor = when {
        isFocused -> Color.White.copy(alpha = 0.12f)
        isSelected -> accentColor.copy(alpha = 0.08f)
        else -> Color.Transparent
    }
    val borderColor = when {
        isFocused -> Color.White.copy(alpha = 0.6f)
        isSelected -> accentColor.copy(alpha = 0.5f)
        else -> Color.White.copy(alpha = 0.06f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { isFocused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> {
                            onSelect()
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .focusable()
            .background(bgColor, RoundedCornerShape(10.dp))
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (description.isNotEmpty()) {
                Text(
                    text = description,
                    color = Color.White.copy(alpha = 0.4f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .background(accentColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

private fun buildAudioTrackSubtitle(track: AudioTrackInfo): String {
    return buildList {
        track.language?.takeIf { it.isNotEmpty() && !it.equals("und", ignoreCase = true) }?.let {
            add(it.uppercase())
        }
        track.codec?.takeIf { it.isNotEmpty() }?.let { codec ->
            add(when (codec.lowercase()) {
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
            })
        }
        if (track.channelCount > 0) {
            add(when (track.channelCount) {
                1 -> "Mono"
                2 -> "Stereo"
                6 -> "5.1"
                8 -> "7.1"
                else -> "${track.channelCount}ch"
            })
        }
    }.joinToString(" • ")
}

private fun buildAudioTrackDescription(track: AudioTrackInfo): String {
    return buildList {
        track.codec?.lowercase()?.let { codec ->
            when {
                codec.contains("truehd") || codec.contains("flac") -> add("Lossless")
                codec.contains("dts") -> add("High Quality")
                codec.contains("eac3") -> add("Enhanced")
            }
        }
        if (track.channelCount >= 6) add("Surround")
    }.joinToString(" • ")
}

private fun buildSubtitleTrackSubtitle(track: SubtitleTrackInfo): String {
    return buildList {
        track.language?.takeIf {
            it.isNotEmpty() && !it.equals("und", ignoreCase = true)
        }?.let { add(it.uppercase()) }
        if (track.isForced) add("FORCED")
        if (track.isDefault) add("DEFAULT")
    }.joinToString(" • ")
}

private fun buildSubtitleTrackDescription(track: SubtitleTrackInfo): String {
    return buildList {
        if (track.isForced) add("Forced subtitles")
        if (track.isDefault) add("Default track")
    }.joinToString(" • ")
}
