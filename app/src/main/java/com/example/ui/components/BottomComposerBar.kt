package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.BorderMuted
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CobaltSoft
import com.example.ui.theme.CobaltSurface
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.OptiHauntUiState

@Composable
fun BottomComposerBar(
    state: OptiHauntUiState,
    onDraftChanged: (String) -> Unit,
    onStartClicked: () -> Unit,
    onApplyInstruction: () -> Unit,
    onDiscardDraft: () -> Unit,
    onToggleExpanded: () -> Unit,
    onOpenInfluences: () -> Unit
) {
    Surface(
        color = SurfacePanel,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = BorderSubtle)

            // Header bar with version status, Influences count badge, and collapse toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (state.started) {
                        Surface(
                            color = CobaltSurface,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.border(1.dp, CobaltSoft.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                        ) {
                            Text(
                                "v${state.instVersion} · in use",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CobaltSoft,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    if (!state.composerExpanded) {
                        Text(
                            state.draftInstruction.ifBlank { "Tap to edit instruction…" },
                            fontSize = 12.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Text(
                            "Instruction · use {a|b} for variations",
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val markCount = state.totalPendingMarksCount
                    Surface(
                        onClick = onOpenInfluences,
                        color = if (markCount > 0) AmberSurface else SurfaceCard,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .border(1.dp, if (markCount > 0) AmberGold else BorderSubtle, RoundedCornerShape(8.dp))
                            .testTag("open_influences_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                Icons.Default.Bookmark,
                                contentDescription = stringResource(R.string.cd_open_influences),
                                tint = if (markCount > 0) AmberGold else TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (markCount > 0) "Influences ($markCount)" else "Influences & AI",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (markCount > 0) AmberGold else TextPrimary
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleExpanded,
                        modifier = Modifier.size(34.dp).testTag("toggle_composer_button")
                    ) {
                        Icon(
                            if (state.composerExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                            contentDescription = "Toggle composer",
                            tint = TextSecondary
                        )
                    }
                }
            }

            AnimatedVisibility(visible = state.composerExpanded) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                ) {
                    OutlinedTextField(
                        value = state.draftInstruction,
                        onValueChange = onDraftChanged,
                        placeholder = {
                            Text(
                                "Describe the kind of images you want… e.g. {rainy|sunlit} alley cats in {cyberpunk|noir} cinema",
                                fontSize = 13.sp,
                                color = TextMuted
                            )
                        },
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = if (state.hasDraftChanges) AmberGold else EmeraldPrimary,
                            unfocusedBorderColor = BorderMuted,
                            focusedContainerColor = SurfaceCard,
                            unfocusedContainerColor = SurfaceCard,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 54.dp, max = 128.dp)
                            .testTag("instruction_input")
                    )

                    if (!state.started) {
                        Button(
                            onClick = onStartClicked,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            modifier = Modifier.testTag("start_button")
                        ) {
                            Text("Start", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.cd_start_generation), modifier = Modifier.size(18.dp))
                        }
                    } else if (state.hasDraftChanges) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = onApplyInstruction,
                                colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBg),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("apply_instruction_button")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = stringResource(R.string.cd_apply_instruction), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Apply", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            Surface(
                                onClick = onDiscardDraft,
                                color = SurfaceCard,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                    .testTag("discard_instruction_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_discard_instruction), tint = TextSecondary, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Discard", fontSize = 11.sp, color = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
