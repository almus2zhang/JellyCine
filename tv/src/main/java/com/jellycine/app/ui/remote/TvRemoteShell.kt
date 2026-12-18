package com.jellycine.app.ui.remote

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jellycine.shared.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class TvQuickAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
fun TvRemoteShell(
    onNavigateHome: () -> Unit,
    onNavigateLibrary: () -> Unit,
    onNavigateLiveTv: () -> Unit,
    onNavigateSettings: () -> Unit,
    onToggleNoImageMode: () -> Unit,
    content: @Composable () -> Unit
) {
    var quickMenuVisible by remember { mutableStateOf(false) }
    var volumeVisible by remember { mutableStateOf(false) }
    val volumeState by TvRemoteBus.volumeState.collectAsState()

    LaunchedEffect(Unit) {
        TvRemoteBus.menu.collect { quickMenuVisible = true }
    }

    LaunchedEffect(Unit) {
        TvRemoteBus.settings.collect {
            quickMenuVisible = false
            onNavigateSettings()
        }
    }

    LaunchedEffect(Unit) {
        var hideJob: Job? = null
        TvRemoteBus.volume.collect {
            hideJob?.cancel()
            hideJob = launch {
                volumeVisible = true
                delay(1800L)
                volumeVisible = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        content()

        if (volumeVisible && volumeState != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = Color(0xEE141414),
                    shape = RoundedCornerShape(16.dp),
                    tonalElevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${volumeState!!.level} / ${volumeState!!.max}",
                                color = Color.White,
                                fontSize = 15.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { volumeState!!.level.toFloat() / volumeState!!.max.toFloat() },
                            modifier = Modifier
                                .width(180.dp)
                                .height(4.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.White.copy(alpha = 0.18f)
                        )
                    }
                }
            }
        }
    }

    if (quickMenuVisible) {
        TvQuickMenuDialog(
            actions = listOf(
                TvQuickAction(stringResource(R.string.home), Icons.Rounded.Home) {
                    quickMenuVisible = false
                    onNavigateHome()
                },
                TvQuickAction(stringResource(R.string.dashboard_discover), Icons.Rounded.Explore) {
                    quickMenuVisible = false
                    onNavigateLibrary()
                },
                TvQuickAction(stringResource(R.string.iptv_live_tv), Icons.Rounded.LiveTv) {
                    quickMenuVisible = false
                    onNavigateLiveTv()
                },
                TvQuickAction(stringResource(R.string.settings), Icons.Rounded.Settings) {
                    quickMenuVisible = false
                    onNavigateSettings()
                },
                TvQuickAction(stringResource(R.string.no_image_mode), Icons.Rounded.HideImage) {
                    onToggleNoImageMode()
                },
                TvQuickAction(stringResource(R.string.cancel), Icons.Rounded.Close) {
                    quickMenuVisible = false
                }
            ),
            onDismiss = { quickMenuVisible = false }
        )
    }
}

@Composable
private fun TvQuickMenuDialog(
    actions: List<TvQuickAction>,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = Color(0xFF141414),
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(0.42f)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.menu),
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                actions.forEachIndexed { index, action ->
                    Button(
                        onClick = action.onClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF242424),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(text = action.label, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}
