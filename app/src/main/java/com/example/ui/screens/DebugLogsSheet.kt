package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CobaltSoft
import com.example.ui.theme.CobaltSurface
import com.example.ui.theme.CrimsonAnti
import com.example.ui.theme.CrimsonSurface
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletSoft
import com.example.util.AppDebugLogger
import com.example.util.DebugLogEntry

private enum class LogFilterMode(val label: String) {
    ALL("All"),
    ERRORS("Warn & Error"),
    BRIDGE("WebView & JS"),
    MEMORY("Memory")
}

@Composable
fun DebugLogsSheet(
    logs: List<DebugLogEntry>,
    hasSharedAccess: Boolean,
    sharedSyncStatus: String,
    lastExitForensics: String?,
    imageBridgeStatus: String,
    onClose: () -> Unit,
    onGrantFolderAccess: () -> Unit,
    onSyncNow: () -> Unit,
    onCopyAll: () -> Unit,
    onExportFile: () -> Unit,
    onRecordSnapshot: () -> Unit,
    onClearLogs: () -> Unit
) {
    BackHandler { onClose() }
    var filter by remember { mutableStateOf(LogFilterMode.ALL) }

    val filteredLogs = remember(logs, filter) {
        val base = when (filter) {
            LogFilterMode.ALL -> logs
            LogFilterMode.ERRORS -> logs.filter { it.level in setOf("W", "E", "F") }
            LogFilterMode.BRIDGE -> logs.filter { it.level == "B" || it.tag.startsWith("JS/") || it.tag.startsWith("Web") || it.tag.contains("Bridge") || it.tag.contains("Verify") }
            LogFilterMode.MEMORY -> logs.filter { it.level == "M" || it.tag == "Memory" || it.tag == "ExitForensics" }
        }
        base.asReversed()
    }

    Surface(
        color = ObsidianBg,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            ModalHeaderBar(
                title = "Debug Logs & Crash Forensics",
                onClose = onClose,
                closeTag = "debug_logs_close_btn"
            )

            // Target directory & permission banner
            Surface(
                color = if (hasSharedAccess) EmeraldSurface else AmberSurface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .border(1.dp, if (hasSharedAccess) EmeraldPrimary else AmberGold, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = if (hasSharedAccess) EmeraldPrimary else AmberGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (hasSharedAccess) {
                                "Saving live to ${AppDebugLogger.TARGET_SHARED_LOGS_DIR}/"
                            } else {
                                "Permission needed for ${AppDebugLogger.TARGET_SHARED_LOGS_DIR}/"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    Text(
                        text = "$sharedSyncStatus\nPrivate mirror: ${AppDebugLogger.internalLogsPath()}/${AppDebugLogger.currentSessionFileName()}",
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFamily,
                        color = TextSecondary
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        if (!hasSharedAccess) {
                            Button(
                                onClick = onGrantFolderAccess,
                                colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBg),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("debug_logs_grant_btn")
                            ) {
                                Text("Grant /git/logs/ Access", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        OutlinedButton(
                            onClick = onSyncNow,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("debug_logs_sync_btn")
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync Now", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = onRecordSnapshot,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("debug_logs_snapshot_btn")
                        ) {
                            Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Snapshot State", fontSize = 11.sp)
                        }
                    }
                }
            }

            // Previous Crash / Exit Forensics Card (if available)
            if (!lastExitForensics.isNullOrBlank()) {
                Surface(
                    color = CrimsonSurface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .border(1.dp, CrimsonAnti.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.BugReport, contentDescription = null, tint = CrimsonAnti, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Previous Process Exit / Crash Info", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CrimsonAnti)
                        }
                        Text(
                            text = lastExitForensics.trim().take(650),
                            fontSize = 10.sp,
                            fontFamily = JetBrainsMonoFamily,
                            color = TextPrimary,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Action bar + Filter chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Button(
                    onClick = onCopyAll,
                    colors = ButtonDefaults.buttonColors(containerColor = CobaltSurface, contentColor = CobaltSoft),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("debug_logs_copy_btn")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy Report", fontSize = 11.sp)
                }
                Button(
                    onClick = onExportFile,
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceElevated, contentColor = TextPrimary),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("debug_logs_export_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save .log File", fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = onClearLogs,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("debug_logs_clear_btn")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = CrimsonAnti, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear", color = CrimsonAnti, fontSize = 11.sp)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp)
            ) {
                LogFilterMode.entries.forEach { mode ->
                    FilterChip(
                        selected = filter == mode,
                        onClick = { filter = mode },
                        label = { Text("${mode.label}", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldSurface,
                            selectedLabelColor = EmeraldPrimary
                        )
                    )
                }
                if (imageBridgeStatus.isNotBlank()) {
                    Text(
                        text = "Bridge: $imageBridgeStatus",
                        fontSize = 11.sp,
                        color = VioletSoft,
                        modifier = Modifier.align(Alignment.CenterVertically).padding(start = 4.dp)
                    )
                }
            }

            HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(top = 4.dp))

            if (filteredLogs.isEmpty()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Text("No log entries match this filter yet.", color = TextMuted, fontSize = 12.sp)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    items(filteredLogs, key = { it.id }) { entry ->
                        val lvlColor = when (entry.level) {
                            "E", "F" -> CrimsonAnti
                            "W" -> AmberGold
                            "B" -> CobaltSoft
                            "M" -> VioletSoft
                            else -> EmeraldPrimary
                        }
                        Surface(
                            color = SurfaceCard,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                Text(
                                    text = "${entry.formattedTime.takeLast(12)} [${entry.level}/${entry.tag}] (${entry.threadName})",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = lvlColor
                                )
                                Text(
                                    text = entry.message,
                                    fontSize = 11.sp,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = TextPrimary,
                                    lineHeight = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
