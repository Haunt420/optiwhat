package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.data.local.SessionSnapshotEntity
import com.example.data.perchance.VerificationChallengeState
import com.example.domain.engine.PromptEvolutionEngine
import com.example.domain.model.PromptOrigin
import com.example.domain.model.effectiveUsed
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.BorderMuted
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CobaltSoft
import com.example.ui.theme.CobaltSurface
import com.example.ui.theme.CrimsonAnti
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletSoft
import com.example.ui.theme.VioletSteer
import com.example.ui.theme.VioletSurface
import com.example.ui.viewmodel.OptiHauntUiState
import com.example.ui.viewmodel.StudioStateMapper
import kotlin.math.roundToInt

@Composable
fun PromptsManagerSheet(
    state: OptiHauntUiState,
    onClose: () -> Unit,
    onAddManualPrompts: (String) -> Unit,
    onEditPrompt: (String, String) -> Unit,
    onDeletePrompt: (String) -> Unit,
    onPromptFocus: (String) -> Unit,
    onPromptBlur: () -> Unit
) {
    BackHandler { onClose() }
    var bulkText by remember { mutableStateOf("") }
    val queued = remember(state.order, state.prompts, state.instVersion) {
        state.order.mapNotNull { state.prompts[it] }
            .filter { !it.stale && it.ver == state.instVersion && it.effectiveUsed() == 0 }
    }

    Surface(color = ObsidianBg, modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ModalHeaderBar(title = "Bulk Prompt Queue (${queued.size})", onClose = onClose, closeTag = "prompts_mgr_close")

            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = bulkText,
                    onValueChange = { bulkText = it },
                    label = { Text("Paste 1+ prompts (16:9, 3-D, {a|b} safe; blank lines or --- to separate)") },
                    minLines = 3,
                    maxLines = 5,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldPrimary,
                        unfocusedBorderColor = BorderMuted,
                        focusedContainerColor = SurfaceCard,
                        unfocusedContainerColor = SurfaceCard,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("bulk_prompts_input")
                )
                Button(
                    onClick = {
                        if (bulkText.isNotBlank()) {
                            onAddManualPrompts(bulkText)
                            bulkText = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg),
                    modifier = Modifier.fillMaxWidth().testTag("bulk_prompts_add_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Queue Prompts to Front", fontWeight = FontWeight.Bold)
                }
            }

            HorizontalDivider(color = BorderSubtle)

            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(queued, key = { it.id }) { p ->
                    Surface(
                        color = SurfaceCard,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, if (p.influenced) VioletSteer else BorderSubtle, RoundedCornerShape(10.dp))
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (p.origin == PromptOrigin.MANUAL.key) Text("✏️ Manual", fontSize = 10.sp, color = AmberGold)
                                    if (p.influenced) Text("🧲 ${p.influenceText ?: "Steered"}", fontSize = 10.sp, color = VioletSoft)
                                }
                                OutlinedTextField(
                                    value = p.text,
                                    onValueChange = { onEditPrompt(p.id, it) },
                                    maxLines = 3,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = AmberGold,
                                        unfocusedBorderColor = BorderSubtle,
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            IconButton(onClick = { onDeletePrompt(p.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove prompt", tint = CrimsonAnti)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SessionManagerSheet(
    state: OptiHauntUiState,
    sessions: List<SessionSnapshotEntity>,
    onClose: () -> Unit,
    onSaveSessionAs: (String) -> Unit,
    onLoadSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit
) {
    BackHandler { onClose() }
    var saveName by remember(state.lastSessionName) {
        mutableStateOf(if (state.lastSessionName == "Autosave") "" else state.lastSessionName)
    }

    Surface(color = ObsidianBg, modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ModalHeaderBar(title = "Local Sessions (Private)", onClose = onClose, closeTag = "sessions_close_btn")

            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = saveName,
                        onValueChange = { saveName = it },
                        placeholder = { Text("Session name…") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = BorderMuted,
                            focusedContainerColor = SurfaceCard,
                            unfocusedContainerColor = SurfaceCard,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.weight(1f).testTag("session_name_input")
                    )
                    Button(
                        onClick = { onSaveSessionAs(saveName.ifBlank { "Session v${state.instVersion}" }) },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg),
                        modifier = Modifier.testTag("session_save_btn")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f).testTag("session_export_json_btn")) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = onImportJson, modifier = Modifier.weight(1f).testTag("session_import_json_btn")) {
                        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore JSON", fontSize = 12.sp)
                    }
                }
            }

            HorizontalDivider(color = BorderSubtle)

            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (sessions.isEmpty()) {
                    item {
                        Text("No named sessions saved yet. Autosave runs continuously in private storage.", color = TextMuted, modifier = Modifier.padding(12.dp))
                    }
                }
                items(sessions, key = { it.id }) { s ->
                    Surface(
                        color = SurfaceCard,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.name, fontWeight = FontWeight.Bold, color = TextPrimary)
                                Text(
                                    "v${s.instVersion} · ${s.tileCount} tiles · ${s.upvotedCount} upvoted",
                                    fontSize = 11.sp,
                                    color = CobaltSoft
                                )
                                Text(
                                    s.currentInstruction,
                                    fontSize = 11.sp,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { onLoadSession(s.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = CobaltSurface, contentColor = CobaltSoft),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("Load", fontSize = 12.sp) }
                            IconButton(onClick = { onDeleteSession(s.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete session", tint = CrimsonAnti)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpinOffDialog(
    state: OptiHauntUiState,
    onConfirm: (Int, String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    val snap = remember(state) { StudioStateMapper.toSnapshot(state) }
    val totalV = maxOf(1, state.instVersion)
    var keepCount by remember(totalV) { mutableFloatStateOf(minOf(3, totalV).toFloat()) }
    var saveName by remember(state.lastSessionName) { mutableStateOf("${state.lastSessionName} Spin-off") }

    val plan = remember(snap, keepCount) {
        PromptEvolutionEngine.computeSpinOffPlan(snap.prompts, snap.feedTiles, keepCount.roundToInt())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = { Text("↪ Spin off trimmed session", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Keep last ${plan.keepCount} of ${plan.totalVersions} versions" +
                        (plan.cutoffVersion?.let { " (from v$it onward)" } ?: ""),
                    fontSize = 13.sp,
                    color = AmberGold
                )
                if (totalV > 1) {
                    Slider(
                        value = keepCount,
                        onValueChange = { keepCount = it },
                        valueRange = 1f..totalV.toFloat(),
                        steps = maxOf(0, totalV - 2),
                        colors = SliderDefaults.colors(thumbColor = EmeraldPrimary, activeTrackColor = EmeraldPrimary)
                    )
                }
                Text(
                    "Keeps ${plan.keptUpvoted}/${plan.totalUpvoted} upvoted images and ${plan.keptPrompts}/${plan.totalPrompts} prompts.",
                    fontSize = 12.sp,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = saveName,
                    onValueChange = { saveName = it },
                    label = { Text("Spin-off session name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("spinoff_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(plan.keepCount, saveName) },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg),
                modifier = Modifier.testTag("spinoff_confirm_btn")
            ) { Text("Create Spin-off") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) } }
    )
}

@Composable
fun SettingsSheet(
    state: OptiHauntUiState,
    onClose: () -> Unit,
    onSetNegativePrompt: (String) -> Unit,
    onSetGuidanceScale: (Int) -> Unit,
    onSetAlwaysPeek: (Boolean) -> Unit,
    onSaveRetention: (Int, Int, Boolean, Int, Int, Int, Int) -> Unit,
    onOpenDebugLogs: () -> Unit = {}
) {
    BackHandler { onClose() }
    var negDraft by remember(state.negativePrompt) { mutableStateOf(state.negativePrompt) }
    var guidance by remember(state.guidanceScale) { mutableFloatStateOf(state.guidanceScale.toFloat()) }
    var ttlHours by remember(state.params.cacheTtlHours) { mutableFloatStateOf(state.params.cacheTtlHours.toFloat()) }
    var cacheMax by remember(state.params.cacheMaxCount) { mutableFloatStateOf(state.params.cacheMaxCount.toFloat()) }
    var archivePinned by remember(state.params.archivePinnedInsteadOfTrim) { mutableStateOf(state.params.archivePinnedInsteadOfTrim) }
    var deepDays by remember(state.params.deepArchiveTtlDays) { mutableFloatStateOf(state.params.deepArchiveTtlDays.toFloat()) }
    var deepMax by remember(state.params.deepArchiveMaxCount) { mutableFloatStateOf(state.params.deepArchiveMaxCount.toFloat()) }
    var deepPct by remember(state.params.deepArchiveSizePct) { mutableFloatStateOf(state.params.deepArchiveSizePct.toFloat()) }
    var minReady by remember(state.params.minPromptsReady) { mutableFloatStateOf(state.params.minPromptsReady.toFloat()) }

    Surface(color = ObsidianBg, modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ModalHeaderBar(title = "Darkroom Settings", onClose = onClose, closeTag = "settings_close_btn")

            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                item {
                    Text("GENERATION", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = negDraft,
                        onValueChange = {
                            negDraft = it
                            onSetNegativePrompt(it)
                        },
                        label = { Text("Default negative prompt") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("settings_negative_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Guidance scale: ${guidance.roundToInt()}", fontSize = 13.sp, color = TextPrimary)
                    Slider(
                        value = guidance,
                        onValueChange = {
                            guidance = it
                            onSetGuidanceScale(it.roundToInt())
                        },
                        valueRange = 1f..20f,
                        steps = 18
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Always show prompt peek overlay", color = TextPrimary, fontSize = 13.sp)
                        Switch(checked = state.showPromptPeekAlways, onCheckedChange = onSetAlwaysPeek)
                    }
                }

                item {
                    HorizontalDivider(color = BorderSubtle)
                    Spacer(Modifier.height(6.dp))
                    Text("QUEUE & DUAL IMAGE CACHE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CobaltSoft)
                    Spacer(Modifier.height(6.dp))
                    SettingSlider("Prompt batch buffer target", minReady, 2f..20f) { minReady = it }
                    SettingSlider("Recent Cache TTL (hours)", ttlHours, 6f..168f) { ttlHours = it }
                    SettingSlider("Recent Cache max count", cacheMax, 50f..1500f) { cacheMax = it }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Move pinned to Deep WebP Archive instead of trimming", color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Switch(checked = archivePinned, onCheckedChange = { archivePinned = it })
                    }
                    SettingSlider("Deep Archive TTL (days)", deepDays, 7f..365f) { deepDays = it }
                    SettingSlider("Deep Archive max count", deepMax, 200f..10000f) { deepMax = it }
                    SettingSlider("Deep Archive WebP scale (%)", deepPct, 25f..100f) { deepPct = it }

                    Button(
                        onClick = {
                            onSaveRetention(
                                ttlHours.roundToInt(),
                                cacheMax.roundToInt(),
                                archivePinned,
                                deepDays.roundToInt(),
                                deepMax.roundToInt(),
                                deepPct.roundToInt(),
                                minReady.roundToInt()
                            )
                            onClose()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("settings_apply_btn")
                    ) { Text("Apply & Prune Cache", fontWeight = FontWeight.Bold) }

                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = BorderSubtle)
                    Spacer(Modifier.height(8.dp))
                    Text("DIAGNOSTICS & CRASH LOGS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AmberGold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onOpenDebugLogs,
                        modifier = Modifier.fillMaxWidth().testTag("settings_open_logs_btn")
                    ) {
                        Text("View Debug Logs (/storage/emulated/0/git/logs/)", color = AmberGold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text("$label: ${value.roundToInt()}", fontSize = 12.sp, color = TextSecondary)
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
fun HelpGuideSheet(onClose: () -> Unit) {
    BackHandler { onClose() }
    Surface(color = ObsidianBg, modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ModalHeaderBar(title = "OptiHaunt Darkroom Guide", onClose = onClose, closeTag = "help_close_btn")
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    HelpCard("1. Private Local Generation Loop", "Enter an image instruction below using optional {a|b} variation blocks, then tap Start. Perchance AI writes batches of concrete prompts into the Queue while parallel workers render images into the feed.")
                }
                item {
                    HelpCard("2. Photo vs Art & Style Studio (🎨)", "Switch between Auto, 📷 Photo, and 🎨 Art directly above the feed or open the Style Studio to select presets, Random Style rolls, Shot/Color/Effect modifiers, companion negative prompts, and brainstorming bias.")
                }
                item {
                    HelpCard("3. Upvotes & Weighted Evolution", "Tap any image to upvote it. Scored prompts gain weighted selection odds, can be promoted into future prompt batches, and appear in Picked for ZIP/JSON/TXT export.")
                }
                item {
                    HelpCard("4. Queue, Theme Steer (🧲) & Batch Rules (📏)", "Paste or edit upcoming prompts (editing pauses the 10s cooling timer), enqueue FIFO Theme Steer tags for upcoming batches, or set a Batch Rule / Prefix / Suffix applied per image.")
                }
                item {
                    HelpCard("5. Influences, ✨ AI Help & Tree", "Mark images with 🔖 Keeper or 🚫 Anti-influence, compare edits with word Diff, run ✨ AI Help to rewrite your draft, and trace prompt lineage & 1-hop source inspirations in the 🌳 Tree.")
                }
                item {
                    HelpCard("6. Strictly Private Local Storage", "All sessions, Saved folders, Recent Cache, and Deep WebP Archive stay strictly on your device with optional SAF ZIP and JSON backup.")
                }
            }
        }
    }
}

@Composable
private fun HelpCard(title: String, body: String) {
    Surface(color = SurfaceCard, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AmberGold)
            Text(body, fontSize = 12.sp, color = TextSecondary, lineHeight = 17.sp)
        }
    }
}

@Composable
fun ClearQueueConfirmDialog(
    state: OptiHauntUiState,
    onKeepYours: () -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    val plan = remember(state.order, state.prompts, state.instVersion) {
        PromptEvolutionEngine.computeQueueClearPlan(
            state.order.mapNotNull { state.prompts[it] },
            state.instVersion
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = { Text("Clear Prompt Queue?", color = TextPrimary) },
        text = {
            Text(
                "Remove unused queued prompts for v${state.instVersion}? You have ${plan.sparedSteeredCount} steered (🧲) and ${plan.sparedManualCount} manual (✏️) prompts.",
                color = TextSecondary,
                fontSize = 13.sp
            )
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onClearAll) { Text("Clear all (${plan.totalRemovable})", color = CrimsonAnti) }
                Button(
                    onClick = onKeepYours,
                    colors = ButtonDefaults.buttonColors(containerColor = VioletSurface, contentColor = VioletSoft)
                ) { Text("Keep 🧲 + ✏️ (${plan.removableAfterSpared})") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) } }
    )
}

@Composable
fun VerificationOverlayHeader(
    verificationState: VerificationChallengeState,
    imageBridgeStatus: String,
    onReload: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = EmeraldPrimary)
            Spacer(Modifier.width(8.dp))
            Text(
                "Perchance Verification",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onReload,
                modifier = Modifier.testTag("verify_reload_btn")
            ) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Reload verification frames",
                    tint = CobaltSoft,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Reload", color = CobaltSoft, fontSize = 12.sp)
            }
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.testTag("verify_done_btn")
            ) {
                Text("Done", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
        val subtitle = buildString {
            append(verificationState.reason.ifBlank { "Complete verification below to continue generation." })
            if (imageBridgeStatus.isNotBlank()) {
                append(" · Status: ")
                append(imageBridgeStatus)
            }
        }
        Text(subtitle, fontSize = 12.sp, color = TextSecondary)
    }
}
