package com.jellycine.app.ui.screens.dashboard.settings

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jellycine.app.backup.ConfigComparisonData
import com.jellycine.app.backup.PreferenceComparisonItem
import com.jellycine.app.backup.ServerComparisonItem
import com.jellycine.app.backup.ServerComparisonStatus
import com.jellycine.shared.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OneYesComparisonDialog(
    comparisonData: ConfigComparisonData,
    onDismiss: () -> Unit,
    onApply: (
        selectedServerIds: Set<String>,
        selectedPreferenceKeys: Set<String>,
        applyActiveServer: Boolean,
        pushAfterImport: Boolean
    ) -> Unit
) {
    // Initial smart selection: pre-select cloud-only and different servers, and changed preferences
    var selectedServerIds by remember {
        val nonIdentical = comparisonData.serverItems
            .filter { it.status != ServerComparisonStatus.IDENTICAL }
            .map { it.server.id }
            .toSet()
        mutableStateOf(
            if (nonIdentical.isNotEmpty()) nonIdentical
            else comparisonData.serverItems.map { it.server.id }.toSet()
        )
    }

    var selectedPreferenceKeys by remember {
        val diffPrefs = comparisonData.preferenceItems
            .filter { it.hasDiff && it.cloudCount > 0 }
            .map { it.key }
            .toSet()
        mutableStateOf(diffPrefs)
    }

    var applyActiveServer by remember {
        mutableStateOf(!comparisonData.remotePayload.activeServerId.isNullOrBlank())
    }

    var pushAfterImport by remember { mutableStateOf(false) }
    var isApplying by remember { mutableStateOf(false) }

    val dateFormatted = remember(comparisonData.remotePayload.createdAt) {
        if (comparisonData.remotePayload.createdAt > 0) {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(comparisonData.remotePayload.createdAt))
        } else {
            "未知时间"
        }
    }

    val totalCloudServers = comparisonData.serverItems.size
    val totalCloudPrefs = comparisonData.preferenceItems.count { it.cloudCount > 0 }

    val isAllSelected = selectedServerIds.size == totalCloudServers &&
        selectedPreferenceKeys.size == totalCloudPrefs

    val isDiffOnlySelected = remember(selectedServerIds, selectedPreferenceKeys) {
        val diffServerIds = comparisonData.serverItems
            .filter { it.status != ServerComparisonStatus.IDENTICAL }
            .map { it.server.id }
            .toSet()
        val diffPrefKeys = comparisonData.preferenceItems
            .filter { it.hasDiff && it.cloudCount > 0 }
            .map { it.key }
            .toSet()
        selectedServerIds == diffServerIds && selectedPreferenceKeys == diffPrefKeys
    }

    Dialog(
        onDismissRequest = { if (!isApplying) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CompareArrows,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.oneyes_compare_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "云端版本: v${comparisonData.remoteVersion} · 导出时间: $dateFormatted",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        enabled = !isApplying
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                // Quick Selection Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = isAllSelected,
                        onClick = {
                            selectedServerIds = comparisonData.serverItems.map { it.server.id }.toSet()
                            selectedPreferenceKeys = comparisonData.preferenceItems.filter { it.cloudCount > 0 }.map { it.key }.toSet()
                            applyActiveServer = !comparisonData.remotePayload.activeServerId.isNullOrBlank()
                        },
                        label = { Text(stringResource(R.string.oneyes_select_all), fontSize = 12.sp) },
                        leadingIcon = if (isAllSelected) {
                            { Icon(Icons.Rounded.Done, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        } else null
                    )

                    FilterChip(
                        selected = isDiffOnlySelected,
                        onClick = {
                            selectedServerIds = comparisonData.serverItems
                                .filter { it.status != ServerComparisonStatus.IDENTICAL }
                                .map { it.server.id }
                                .toSet()
                            selectedPreferenceKeys = comparisonData.preferenceItems
                                .filter { it.hasDiff && it.cloudCount > 0 }
                                .map { it.key }
                                .toSet()
                        },
                        label = { Text(stringResource(R.string.oneyes_select_diff), fontSize = 12.sp) },
                        leadingIcon = if (isDiffOnlySelected) {
                            { Icon(Icons.Rounded.Done, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        } else null
                    )

                    FilterChip(
                        selected = selectedServerIds.isEmpty() && selectedPreferenceKeys.isEmpty(),
                        onClick = {
                            selectedServerIds = emptySet()
                            selectedPreferenceKeys = emptySet()
                            applyActiveServer = false
                        },
                        label = { Text(stringResource(R.string.oneyes_select_none), fontSize = 12.sp) }
                    )
                }

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Section 1: Cloud Servers
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${stringResource(R.string.oneyes_section_servers)} (${selectedServerIds.size}/${totalCloudServers})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (comparisonData.serverItems.isEmpty()) {
                            Text(
                                text = "云端无服务器配置记录",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            comparisonData.serverItems.forEach { item ->
                                val isChecked = item.server.id in selectedServerIds
                                ServerCard(
                                    item = item,
                                    isChecked = isChecked,
                                    onToggle = {
                                        selectedServerIds = if (isChecked) {
                                            selectedServerIds - item.server.id
                                        } else {
                                            selectedServerIds + item.server.id
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Section 2: Local Only Servers
                    if (comparisonData.localOnlyServers.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.PhoneAndroid,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${stringResource(R.string.oneyes_section_local_servers)} (${comparisonData.localOnlyServers.size} 个)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    comparisonData.localOnlyServers.forEach { ls ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "• ${ls.displayName} (${ls.username})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = stringResource(R.string.oneyes_status_local_only),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Section 3: Preference Modules
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${stringResource(R.string.oneyes_section_prefs)} (${selectedPreferenceKeys.size}/$totalCloudPrefs)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        comparisonData.preferenceItems.forEach { prefItem ->
                            val isChecked = prefItem.key in selectedPreferenceKeys
                            val isCloudConfigured = prefItem.cloudCount > 0

                            PreferenceModuleCard(
                                item = prefItem,
                                isChecked = isChecked,
                                isEnabled = isCloudConfigured,
                                onToggle = {
                                    if (isCloudConfigured) {
                                        selectedPreferenceKeys = if (isChecked) {
                                            selectedPreferenceKeys - prefItem.key
                                        } else {
                                            selectedPreferenceKeys + prefItem.key
                                        }
                                    }
                                }
                            )
                        }
                    }

                    // Section 4: Active Server Toggle
                    val remoteActiveId = comparisonData.remotePayload.activeServerId
                    val activeServerName = comparisonData.remotePayload.servers
                        .firstOrNull { it.id == remoteActiveId }?.displayName

                    if (!remoteActiveId.isNullOrBlank() && activeServerName != null) {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { applyActiveServer = !applyActiveServer }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = applyActiveServer,
                                    onCheckedChange = { applyActiveServer = it }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.oneyes_section_active_server),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "设为默认登录服务器: $activeServerName",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Section 5: Push After Import Option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { pushAfterImport = !pushAfterImport }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = pushAfterImport,
                            onCheckedChange = { pushAfterImport = it }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.oneyes_sync_push_after_import),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                // Bottom Action Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "已选: ${selectedServerIds.size} 个服务器 · ${selectedPreferenceKeys.size} 项模块",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                enabled = !isApplying
                            ) {
                                Text(stringResource(R.string.cancel))
                            }

                            Button(
                                onClick = {
                                    isApplying = true
                                    onApply(selectedServerIds, selectedPreferenceKeys, applyActiveServer, pushAfterImport)
                                },
                                enabled = !isApplying && (selectedServerIds.isNotEmpty() || selectedPreferenceKeys.isNotEmpty()),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (isApplying) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                } else {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(
                                    text = stringResource(R.string.oneyes_compare_apply_btn),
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

@Composable
private fun ServerCard(
    item: ServerComparisonItem,
    isChecked: Boolean,
    onToggle: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isChecked) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            }
        ),
        border = if (isChecked) {
            androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        } else null
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Checkbox(
                        checked = isChecked,
                        onCheckedChange = { onToggle() }
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = item.server.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.server.username.isNotBlank()) {
                                Text(
                                    text = "(${item.server.username})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = item.server.serverUrl.ifBlank { item.server.sourceUrl.orEmpty() },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                StatusBadge(status = item.status)
            }

            if (item.status == ServerComparisonStatus.DIFFERENT && item.diffDetails.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    item.diffDetails.forEach { diff ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .background(Color(0xFFF59E0B), CircleShape)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = diff,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(status: ServerComparisonStatus) {
    val (bgColor, borderColor, textColor, textRes) = when (status) {
        ServerComparisonStatus.CLOUD_ONLY -> Quadruple(
            Color(0xFF064E3B).copy(alpha = 0.8f),
            Color(0xFF059669),
            Color(0xFF34D399),
            R.string.oneyes_status_cloud_only
        )
        ServerComparisonStatus.DIFFERENT -> Quadruple(
            Color(0xFF78350F).copy(alpha = 0.8f),
            Color(0xFFD97706),
            Color(0xFFFBBF24),
            R.string.oneyes_status_different
        )
        ServerComparisonStatus.IDENTICAL -> Quadruple(
            Color(0xFF374151).copy(alpha = 0.6f),
            Color(0xFF4B5563),
            Color(0xFF9CA3AF),
            R.string.oneyes_status_identical
        )
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .border(0.5.dp, borderColor, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = stringResource(textRes),
            fontSize = 11.sp,
            color = textColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun PreferenceModuleCard(
    item: PreferenceComparisonItem,
    isChecked: Boolean,
    isEnabled: Boolean,
    onToggle: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = isEnabled, onClick = onToggle),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isChecked) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            }
        ),
        border = if (isChecked) {
            androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        } else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isChecked,
                onCheckedChange = { if (isEnabled) onToggle() },
                enabled = isEnabled
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Text(
                    text = item.diffSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (item.cloudCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (item.hasDiff) Color(0xFF78350F).copy(alpha = 0.8f) else Color(0xFF374151).copy(alpha = 0.6f)
                        )
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (item.hasDiff) stringResource(R.string.oneyes_status_different) else stringResource(R.string.oneyes_status_identical),
                        fontSize = 10.sp,
                        color = if (item.hasDiff) Color(0xFFFBBF24) else Color(0xFF9CA3AF),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
