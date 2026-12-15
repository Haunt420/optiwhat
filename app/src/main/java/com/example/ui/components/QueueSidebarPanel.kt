package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.PromptOrigin
import com.example.domain.model.PromptRecord
import com.example.domain.model.effectiveUsed
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.BorderMuted
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CobaltAccent
import com.example.ui.theme.CobaltSoft
import com.example.ui.theme.CobaltSurface
import com.example.ui.theme.CrimsonAnti
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CrimsonSurface
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.JetBrainsMonoFamily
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
import kotlinx.coroutines.delay
import kotlin.math.ceil

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QueueSidebarPanel(
    state: OptiHauntUiState,
    showCloseButton: Boolean,
    onCloseDrawer: () -> Unit,
    onAddManualPrompts: (String) -> Unit,
    onEditPromptText: (String, String) -> Unit,
    onDeletePrompt: (String) -> Unit,
    onPromptFocus: (String) -> Unit,
    onPromptBlur: () -> Unit,
    onRequestClearQueue: () -> Unit,
    onEnqueueSteer: (String) -> Unit,
    onMoveSteerChip: (Int, Int) -> Unit,
    onRemoveSteerChip: (Int) -> Unit,
    onBatchRuleChanged: (String) -> Unit,
    onPrefixChanged: (String) -> Unit,
    onSuffixChanged: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var manualDraft by remember { mutableStateOf("") }
    var steerDraft by remember { mutableStateOf("") }
    var showPipelinePopup by remember { mutableStateOf(false) }
    var flashDup by remember { mutableStateOf(false) }

    LaunchedEffect(state.duplicateSteerFlashToken) {
        if (state.duplicateSteerFlashToken > 0L) {
            flashDup = true
            delay(650L)
            flashDup = false
        }
    }
    val steerBorderColor by animateColorAsState(
        targetValue = if (flashDup) CrimsonDanger else BorderMuted,
        label = "steer_dup_flash"
    )

    val upcoming = remember(state.order, state.prompts, state.instVersion) {
        state.order.mapNotNull { state.prompts[it] }
            .filter { !it.stale && it.ver == state.instVersion && it.effectiveUsed() == 0 }
    }
    val busyWorkers = state.workerSlots.filter { it.busy }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(SurfacePanel)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // Header + Pipeline telemetry toggle
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Prompt Queue", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = { showPipelinePopup = !showPipelinePopup },
                    color = if (state.rollingStats.gapIsStale) AmberSurface else SurfaceCard,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .border(1.dp, if (state.rollingStats.gapIsStale) AmberGold else BorderSubtle, RoundedCornerShape(8.dp))
                        .testTag("pipeline_stats_button")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Icon(
                            Icons.Default.Speed,
                            contentDescription = "Pipeline telemetry",
                            tint = if (state.rollingStats.gapIsStale) AmberGold else CobaltSoft,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Pipeline ${busyWorkers.size}/${state.params.parallel}",
                            fontSize = 11.sp,
                            color = if (state.rollingStats.gapIsStale) AmberGold else TextSecondary
                        )
                    }
                }
            }
            if (showCloseButton) {
                IconButton(onClick = onCloseDrawer, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close drawer", tint = TextSecondary)
                }
            }
        }

        // Expandable ⚙️ Pipeline stats card
        AnimatedVisibility(visible = showPipelinePopup) {
            Surface(
                color = SurfaceCard,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .border(1.dp, BorderMuted, RoundedCornerShape(10.dp))
            ) {
                val rs = state.rollingStats
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Rolling 20-min Pipeline Stats", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AmberGold)
                    val pAvg = rs.avgPromptMs?.let { "${String.format("%.1f", it / 1000.0)}s (${rs.promptSampleCount})" } ?: "—"
                    val iAvg = rs.avgImageMs?.let { "${String.format("%.1f", it / 1000.0)}s (${rs.imageSampleCount})" } ?: "—"
                    Text("Avg prompt batch: $pAvg  •  Avg image: $iAvg", fontSize = 11.sp, color = TextPrimary)
                    if (rs.gapIsStale) {
                        Text("Cadence stalled (>4× average or >60s idle)", fontSize = 11.sp, color = CrimsonAnti)
                    }
                    if (!state.activeRolledBatchRule.isNullOrBlank()) {
                        Text("Active rolled rule: ${state.activeRolledBatchRule}", fontSize = 11.sp, color = VioletSoft)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 20.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            // Now Generating Slots
            if (busyWorkers.isNotEmpty() || state.isWritingPrompts) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("NOW GENERATING", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        if (state.isWritingPrompts) {
                            Surface(color = CobaltSurface, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = if (!state.activeTextGenSteer.isNullOrBlank())
                                        "✍️ Writing batch (🧲 ${state.activeTextGenSteer})…"
                                    else "✍️ Writing new prompt batch…",
                                    fontSize = 11.sp,
                                    color = CobaltSoft,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                        busyWorkers.forEach { slot ->
                            Surface(
                                color = SurfaceCard,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().border(1.dp, EmeraldPrimary.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("#${slot.slotIndex + 1}", fontSize = 10.sp, fontFamily = JetBrainsMonoFamily, color = EmeraldPrimary)
                                    Spacer(Modifier.width(6.dp))
                                    if (slot.isManual) Text("✏️ ", fontSize = 11.sp)
                                    if (slot.isSteered) Text("🧲 ", fontSize = 11.sp)
                                    Text(slot.promptSnippet, fontSize = 11.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            // Add manual prompt box (jumps queue)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("ADD PROMPT (✏️ JUMPS QUEUE)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = manualDraft,
                            onValueChange = { manualDraft = it },
                            placeholder = { Text("Type 1+ prompts (one per line)…", fontSize = 12.sp, color = TextMuted) },
                            maxLines = 3,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = BorderMuted,
                                focusedContainerColor = SurfaceCard,
                                unfocusedContainerColor = SurfaceCard,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier.weight(1f).testTag("sidebar_add_prompt_input")
                        )
                        Button(
                            onClick = {
                                if (manualDraft.isNotBlank()) {
                                    onAddManualPrompts(manualDraft)
                                    manualDraft = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSurface, contentColor = EmeraldPrimary),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier.testTag("sidebar_add_prompt_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Queue manual prompt", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Theme Steer Queue (🧲)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("THEME STEER (🧲 NEXT BATCH FIFO)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VioletSoft)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = steerDraft,
                            onValueChange = { steerDraft = it },
                            placeholder = { Text("Steer next batch theme…", fontSize = 12.sp, color = TextMuted) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = if (flashDup) CrimsonDanger else VioletSteer,
                                unfocusedBorderColor = steerBorderColor,
                                focusedContainerColor = SurfaceCard,
                                unfocusedContainerColor = SurfaceCard,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier.weight(1f).testTag("sidebar_steer_input")
                        )
                        Button(
                            onClick = {
                                if (steerDraft.isNotBlank()) {
                                    onEnqueueSteer(steerDraft)
                                    steerDraft = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = VioletSurface, contentColor = VioletSoft),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier.testTag("sidebar_steer_add_btn")
                        ) {
                            Text("🧲", fontSize = 14.sp)
                        }
                    }

                    if (state.influenceQueue.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.influenceQueue.forEachIndexed { idx, tag ->
                                Surface(
                                    color = VioletSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.border(1.dp, VioletSteer.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                    ) {
                                        Text("🧲 $tag", fontSize = 11.sp, color = VioletSoft)
                                        if (idx > 0) {
                                            IconButton(onClick = { onMoveSteerChip(idx, idx - 1) }, modifier = Modifier.size(20.dp)) {
                                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Move earlier", tint = VioletSoft, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                        if (idx < state.influenceQueue.lastIndex) {
                                            IconButton(onClick = { onMoveSteerChip(idx, idx + 1) }, modifier = Modifier.size(20.dp)) {
                                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Move later", tint = VioletSoft, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                        IconButton(onClick = { onRemoveSteerChip(idx) }, modifier = Modifier.size(20.dp)) {
                                            Icon(Icons.Default.Close, contentDescription = "Remove steer", tint = CrimsonSoftCompat(), modifier = Modifier.size(12.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Upcoming queue header
            item {
                HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "UPCOMING (${upcoming.size})",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextSecondary
                    )
                    if (upcoming.isNotEmpty()) {
                        Surface(
                            onClick = onRequestClearQueue,
                            color = CrimsonSurface,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .border(1.dp, CrimsonAnti.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                .testTag("clear_queue_button")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = CrimsonAnti, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear (−${upcoming.size})", fontSize = 10.sp, color = CrimsonAnti)
                            }
                        }
                    }
                }
            }

            // Editable Prompt Cards with Cobalt cooling countdown + Focus Pause
            items(items = upcoming, key = { it.id }) { prompt ->
                SidebarPromptCard(
                    prompt = prompt,
                    nowTickMs = state.nowTickMs,
                    isFocused = state.focusedPromptId == prompt.id,
                    onEdit = { onEditPromptText(prompt.id, it) },
                    onFocus = { onPromptFocus(prompt.id) },
                    onBlur = onPromptBlur,
                    onDelete = { onDeletePrompt(prompt.id) }
                )
            }

            // Batch Rule 📏, Prefix & Suffix
            item {
                HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("BATCH RULE 📏 & AFFIXES", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AmberGold)
                    CompactRuleField("Batch rule 📏 (e.g. {rainy|} lighting)", state.batchRule, onBatchRuleChanged, "sidebar_batch_rule")
                    CompactRuleField("Prompt prefix (prepended per image)", state.promptPrefix, onPrefixChanged, "sidebar_prefix")
                    CompactRuleField("Prompt suffix (appended per image)", state.promptSuffix, onSuffixChanged, "sidebar_suffix")
                }
            }
        }
    }
}

@Composable
private fun SidebarPromptCard(
    prompt: PromptRecord,
    nowTickMs: Long,
    isFocused: Boolean,
    onEdit: (String) -> Unit,
    onFocus: () -> Unit,
    onBlur: () -> Unit,
    onDelete: () -> Unit
) {
    DisposableEffect(prompt.id, isFocused) {
        onDispose {
            if (isFocused) onBlur()
        }
    }
    val remainingSec = if (!isFocused && prompt.readyAt > nowTickMs) {
        ceil((prompt.readyAt - nowTickMs) / 1000.0).toInt()
    } else 0
    val isCooling = remainingSec > 0
    val borderColor = when {
        isFocused -> AmberGold
        isCooling -> CobaltAccent
        prompt.influenced -> VioletSteer
        else -> BorderSubtle
    }

    Surface(
        color = SurfaceCard,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(if (isCooling || isFocused) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(10.dp))
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (prompt.origin == PromptOrigin.MANUAL.key) Text("✏️", fontSize = 11.sp)
                    if (prompt.influenced) Text("🧲", fontSize = 11.sp)
                    if (prompt.drewFrom.isNotEmpty()) Text("🔗${prompt.drewFrom.size}", fontSize = 10.sp, color = VioletSoft)
                    if (isFocused) {
                        Text("PAUSED", fontSize = 9.sp, fontFamily = JetBrainsMonoFamily, color = AmberGold, fontWeight = FontWeight.Bold)
                    } else if (isCooling) {
                        Text("${remainingSec}s cooling", fontSize = 9.sp, fontFamily = JetBrainsMonoFamily, color = CobaltSoft)
                    } else {
                        Text("ready", fontSize = 9.sp, fontFamily = JetBrainsMonoFamily, color = EmeraldPrimary)
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Remove prompt", tint = TextMuted, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            BasicTextField(
                value = prompt.text,
                onValueChange = onEdit,
                textStyle = TextStyle(color = TextPrimary, fontSize = 12.sp, lineHeight = 16.sp),
                cursorBrush = SolidColor(EmeraldPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { f ->
                        if (f.isFocused) onFocus() else if (isFocused) onBlur()
                    }
            )
        }
    }
}

@Composable
private fun CompactRuleField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    tag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AmberGold,
            unfocusedBorderColor = BorderMuted,
            focusedContainerColor = SurfaceCard,
            unfocusedContainerColor = SurfaceCard,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary
        ),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    )
}

@Composable
private fun CrimsonSoftCompat() = CrimsonAnti.copy(alpha = 0.85f)
