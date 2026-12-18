package com.jellycine.app.ui.screens.detail

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jellycine.data.model.MediaSourceInfo
import java.util.Locale

@Composable
internal fun DownloadVersionPicker(
    versions: List<MediaSourceInfo>,
    onDismiss: () -> Unit,
    onSelected: (MediaSourceInfo) -> Unit
) {
    val context = LocalContext.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF10131A)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "Select Version",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Choose which version to download",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    modifier = Modifier.heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(versions) { index, source ->
                        val videoStream = source.mediaStreams
                            ?.firstOrNull { it.type.equals("Video", ignoreCase = true) }
                        val resolution = when {
                            videoStream?.height == null -> null
                            videoStream.height!! >= 2160 -> "4K"
                            videoStream.height!! >= 1440 -> "1440p"
                            videoStream.height!! >= 1080 -> "1080p"
                            videoStream.height!! >= 720 -> "720p"
                            else -> "SD"
                        }
                        val codec = videoStream?.codec?.uppercase(Locale.US)
                        val details = listOfNotNull(
                            resolution,
                            codec,
                            source.container?.uppercase(Locale.US),
                            source.bitrate?.let { "${it / 1_000_000} Mbps" },
                            source.size?.let { Formatter.formatShortFileSize(context, it) }
                        ).joinToString(" · ")
                        val title = source.name?.takeIf { it.isNotBlank() }
                            ?: source.path
                                ?.substringAfterLast('/')
                                ?.substringAfterLast('\\')
                                ?.takeIf { it.isNotBlank() }
                            ?: "Version ${index + 1}"

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelected(source) },
                            color = Color.White.copy(alpha = 0.06f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(
                                            Color(0xFF0080FF).copy(alpha = 0.16f),
                                            RoundedCornerShape(10.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.HighQuality,
                                        contentDescription = null,
                                        tint = Color(0xFF66B2FF),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = 12.dp)
                                ) {
                                    Text(
                                        text = title,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (details.isNotBlank()) {
                                        Text(
                                            text = details,
                                            color = Color.White.copy(alpha = 0.58f),
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(text = "Cancel", color = Color.White.copy(alpha = 0.72f))
                    }
                }
            }
        }
    }
}
