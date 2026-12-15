package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.engine.DiffAndPickedEngine
import com.example.domain.engine.InfSugMode
import com.example.domain.model.DiffOpKind
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.BorderMuted
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CobaltSoft
import com.example.ui.theme.CobaltSurface
import com.example.ui.theme.CrimsonAnti
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletSoft
import com.example.ui.theme.VioletSteer
import com.example.ui.theme.VioletSurface
import com.example.ui.viewmodel.OptiHauntUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InfluencesSheet(
    state: OptiHauntUiState,
    onClose: () -> Unit,
    onDraftChanged: (String) -> Unit,
    onPendingWhyChanged: (String) -> Unit,
    onApplyInstruction: () -> Unit,
    onToggleMark: (String, Int) -> Unit,
    onSetAiHelpMode: (InfSugMode) -> Unit,
    onSetAiHelpNote: (String) -> Unit,
    onRunAiHelp: (Boolean) -> Unit,
    onStopAiHelp: () -> Unit,
    onCopyAiHelpToDraft: () -> Unit
) {
    BackHandler { onClose() }

    var showHistoryTab by remember { mutableStateOf(false) }
    var showDiff by remember { mutableStateOf(true) }
    var compareAll by remember { mutableStateOf(false) }
    var historySearch by remember { mutableStateOf("") }

    Surface(
        color = ObsidianBg,
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfacePanel)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Bookmark, contentDescription = null, tint = AmberGold)
                    Spacer(Modifier.width(8.dp))
                    Text("Influences & AI Help", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = { showHistoryTab = false },
                        color = if (!showHistoryTab) CobaltSurface else SurfaceCard,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Edit & AI", fontSize = 11.sp, color = if (!showHistoryTab) CobaltSoft else TextSecondary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                    Surface(
                        onClick = { showHistoryTab = true },
                        color = if (showHistoryTab) CobaltSurface else SurfaceCard,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Icon(Icons.Default.History, contentDescription = null, tint = if (showHistoryTab) CobaltSoft else TextSecondary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("History (${state.instHistory.size})", fontSize = 11.sp, color = if (showHistoryTab) CobaltSoft else TextSecondary)
                        }
                    }
                    IconButton(onClick = onClose, modifier = Modifier.testTag("close_influences_panel")) {
                        Icon(Icons.Default.Close, contentDescription = "Close influences panel", tint = TextPrimary)
                    }
                }
            }
            HorizontalDivider(color = BorderSubtle)

            if (showHistoryTab) {
                Column(modifier = Modifier.weight(1f).fillMaxWidth().padding(12.dp)) {
                    OutlinedTextField(
                        value = historySearch,
                        onValueChange = { historySearch = it },
                        placeholder = { Text("Filter instruction history…", fontSize = 12.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CobaltSoft,
                            unfocusedBorderColor = BorderMuted,
                            focusedContainerColor = SurfaceCard,
                            unfocusedContainerColor = SurfaceCard,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    val versions = state.instHistory.keys.sortedDescending().filter { v ->
                        val text = state.instHistory[v].orEmpty()
                        historySearch.isBlank() || text.contains(historySearch, ignoreCase = true)
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(versions, key = { it }) { ver ->
                            val text = state.instHistory[ver].orEmpty()
                            val why = state.instWhy[ver].orEmpty()
                            val marks = state.instInfluences[ver].orEmpty()
                            Surface(
                                color = SurfaceCard,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("v$ver", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, color = CobaltSoft)
                                        TextButton(onClick = {
                                            onDraftChanged(text)
                                            showHistoryTab = false
                                        }) {
                                            Text("Restore to Draft", fontSize = 11.sp, color = AmberGold)
                                        }
                                    }
                                    if (showDiff) {
                                        DiffHighlightedText(draft = state.draftInstruction, target = text)
                                    } else {
                                        Text(text, fontSize = 12.sp, color = TextPrimary)
                                    }
                                    if (why.isNotBlank()) {
                                        Text("💭 $why", fontSize = 11.sp, color = VioletSoft)
                                    }
                                    if (marks.isNotEmpty()) {
                                        Text("${marks.count { !it.anti }} 🔖 · ${marks.count { it.anti }} 🚫 marks attached", fontSize = 10.sp, color = AmberGold)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    // Pending Marks Strip
                    item {
                        Text(
                            "PENDING MARKS FOR NEXT VERSION (${state.pendingMarks.size})",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = AmberGold
                        )
                        Spacer(Modifier.height(6.dp))
                        if (state.pendingMarks.isEmpty()) {
                            Text("Mark feed images with 🔖 Keeper or 🚫 Anti-influence so AI Help and your Tree record what drove your next rewrite.", fontSize = 12.sp, color = TextSecondary)
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.pendingMarks.forEach { m ->
                                    Surface(
                                        color = SurfaceCard,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth().border(1.dp, if (m.anti) CrimsonAnti else AmberGold, RoundedCornerShape(8.dp))
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                                            Text(if (m.anti) "🚫" else "🔖", fontSize = 14.sp)
                                            Spacer(Modifier.width(8.dp))
                                            Text(m.text, fontSize = 11.sp, color = TextPrimary, modifier = Modifier.weight(1f), maxLines = 2)
                                            if (!m.taskId.isNullOrBlank()) {
                                                IconButton(
                                                    onClick = { onToggleMark(m.taskId, if (m.anti) -1 else 1) },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Default.Close, contentDescription = "Unmark", tint = TextMuted, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Locked In-Use Instruction + Diff Toggle
                    if (state.started) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("IN-USE (v${state.instVersion})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = CobaltSoft)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        onClick = { showDiff = !showDiff },
                                        color = if (showDiff) EmeraldSurface else SurfaceCard,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                            Icon(Icons.Default.CompareArrows, contentDescription = null, tint = if (showDiff) EmeraldPrimary else TextSecondary, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("⇄ Diff", fontSize = 11.sp, color = if (showDiff) EmeraldPrimary else TextSecondary)
                                        }
                                    }
                                    if (state.instHistory.size > 1) {
                                        TextButton(onClick = { compareAll = !compareAll }) {
                                            Text(if (compareAll) "Hide all" else "Compare all", fontSize = 11.sp, color = CobaltSoft)
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Surface(
                                color = SurfaceCard,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().border(1.dp, CobaltSurface, RoundedCornerShape(10.dp))
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (showDiff && state.hasDraftChanges) {
                                        DiffHighlightedText(draft = state.draftInstruction, target = state.currentInstruction)
                                    } else {
                                        Text(state.currentInstruction, fontSize = 12.sp, color = TextPrimary)
                                    }
                                    val lockedWhy = state.instWhy[state.instVersion]
                                    if (!lockedWhy.isNullOrBlank()) {
                                        Text("💭 $lockedWhy", fontSize = 11.sp, color = VioletSoft)
                                    }
                                }
                            }
                        }
                    }

                    // Draft Instruction + Why Note
                    item {
                        Text("NEXT DRAFT", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = state.draftInstruction,
                            onValueChange = onDraftChanged,
                            maxLines = 5,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AmberGold,
                                unfocusedBorderColor = BorderMuted,
                                focusedContainerColor = SurfaceCard,
                                unfocusedContainerColor = SurfaceCard,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("inf_draft_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = state.pendingWhy,
                            onValueChange = onPendingWhyChanged,
                            label = { Text("💭 Why are you making this change? (optional)", fontSize = 11.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = VioletSteer,
                                unfocusedBorderColor = BorderMuted,
                                focusedContainerColor = SurfaceCard,
                                unfocusedContainerColor = SurfaceCard,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("inf_why_input")
                        )
                        if (state.hasDraftChanges) {
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    onApplyInstruction()
                                    onClose()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBg),
                                modifier = Modifier.fillMaxWidth().testTag("inf_apply_btn")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Apply as v${state.instVersion + 1}", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // ✨ AI Help Rewrite Card
                    item {
                        Surface(
                            color = SurfacePanel,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, VioletSteer.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = VioletSoft, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("✨ AI Help — Rewrite Instruction", fontWeight = FontWeight.Bold, color = VioletSoft, fontSize = 14.sp)
                                }

                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    InfSugMode.entries.forEach { m ->
                                        val selected = state.aiHelp.mode == m
                                        Surface(
                                            onClick = { onSetAiHelpMode(m) },
                                            color = if (selected) VioletSurface else SurfaceCard,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.border(1.dp, if (selected) VioletSteer else BorderSubtle, RoundedCornerShape(8.dp))
                                        ) {
                                            Text(m.label, fontSize = 11.sp, color = if (selected) VioletSoft else TextSecondary, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                                        }
                                    }
                                }
                                Text(state.aiHelp.mode.hint, fontSize = 11.sp, color = TextSecondary)

                                OutlinedTextField(
                                    value = state.aiHelp.userNote,
                                    onValueChange = onSetAiHelpNote,
                                    label = { Text("Optional guidance note for AI", fontSize = 11.sp) },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = VioletSteer,
                                        unfocusedBorderColor = BorderMuted,
                                        focusedContainerColor = SurfaceCard,
                                        unfocusedContainerColor = SurfaceCard,
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onRunAiHelp(false) },
                                        enabled = !state.aiHelp.isStreaming,
                                        colors = ButtonDefaults.buttonColors(containerColor = VioletSteer, contentColor = ObsidianBg),
                                        modifier = Modifier.testTag("ai_help_run_btn")
                                    ) {
                                        if (state.aiHelp.isStreaming) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ObsidianBg)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Writing…", fontSize = 12.sp)
                                        } else {
                                            Text("Suggest Rewrite", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (state.aiHelp.isStreaming) {
                                        Button(
                                            onClick = onStopAiHelp,
                                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceCard, contentColor = CrimsonAnti)
                                        ) {
                                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Stop", fontSize = 12.sp)
                                        }
                                    }
                                }

                                state.aiHelp.error?.let { err ->
                                    Text(err, fontSize = 11.sp, color = CrimsonAnti)
                                }

                                if (state.aiHelp.parsedSuggestion.isNotBlank()) {
                                    Surface(
                                        color = SurfaceCard,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().border(1.dp, EmeraldPrimary.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(state.aiHelp.parsedSuggestion, fontSize = 12.sp, color = TextPrimary)
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                if (state.aiHelp.looksCutOff) {
                                                    Button(
                                                        onClick = { onRunAiHelp(true) },
                                                        colors = ButtonDefaults.buttonColors(containerColor = AmberSurface, contentColor = AmberGold)
                                                    ) {
                                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Continue", fontSize = 11.sp)
                                                    }
                                                }
                                                Button(
                                                    onClick = onCopyAiHelpToDraft,
                                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSurface, contentColor = EmeraldPrimary),
                                                    modifier = Modifier.testTag("ai_help_copy_btn")
                                                ) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Copy to draft", fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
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
private fun DiffHighlightedText(draft: String, target: String) {
    val ops = remember(draft, target) { DiffAndPickedEngine.computeWordDiff(draft, target) }
    if (ops == null) {
        Text("$target (too long to diff)", fontSize = 12.sp, color = TextPrimary)
        return
    }
    if (ops.all { it.kind == DiffOpKind.EQ }) {
        Text("$target (no changes)", fontSize = 12.sp, color = TextSecondary)
        return
    }
    val annotated = buildAnnotatedString {
        ops.forEach { seg ->
            when (seg.kind) {
                DiffOpKind.EQ -> {
                    withStyle(SpanStyle(color = TextPrimary)) { append(seg.text) }
                }
                DiffOpKind.INS -> {
                    withStyle(SpanStyle(color = EmeraldPrimary, fontWeight = FontWeight.SemiBold, background = EmeraldSurface)) {
                        append(seg.text)
                    }
                }
                DiffOpKind.DEL -> {
                    withStyle(SpanStyle(color = CrimsonAnti, textDecoration = TextDecoration.LineThrough)) {
                        append(seg.text)
                    }
                }
            }
            append(seg.gap)
        }
    }
    Text(annotated, fontSize = 12.sp, lineHeight = 18.sp)
}
