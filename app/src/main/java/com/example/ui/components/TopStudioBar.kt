package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.engine.StyleCatalog
import com.example.domain.model.CreativityLevel
import com.example.domain.model.ImageMedium
import com.example.domain.model.ImageResolution
import com.example.domain.model.KeepOnVersionChangeMode
import com.example.domain.model.StaleBridgeMode
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CobaltAccent
import com.example.ui.theme.CobaltSoft
import com.example.ui.theme.CobaltSurface
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletSoft
import com.example.ui.theme.VioletSteer
import com.example.ui.theme.VioletSurface
import com.example.ui.viewmodel.OptiHauntUiState
import com.example.ui.viewmodel.StudioModal
import kotlinx.coroutines.delay

@Composable
fun TopStudioBar(
    state: OptiHauntUiState,
    isTabletSplit: Boolean,
    onAdjustColumns: (Int) -> Unit,
    onSelectResolution: (ImageResolution) -> Unit,
    onToggleQueueDrawer: () -> Unit,
    onOpenModal: (StudioModal) -> Unit,
    onTogglePauseAll: () -> Unit,
    onTogglePausePrompts: () -> Unit,
    onTogglePauseImages: () -> Unit,
    onSetCreativity: (CreativityLevel) -> Unit,
    onToggleMixing: (Boolean) -> Unit,
    onTogglePromote: (Boolean) -> Unit,
    onToggleFreshOnly: (Boolean) -> Unit,
    onTogglePrioritizeSteered: (Boolean) -> Unit,
    onSetStaleBridge: (StaleBridgeMode) -> Unit,
    onSetKeepUnused: (KeepOnVersionChangeMode) -> Unit,
    onClearSteerHistory: () -> Unit,
    onOpenVerification: () -> Unit,
    onSavedButtonPositioned: (Offset) -> Unit
) {
    var showResMenu by remember { mutableStateOf(false) }
    var showStrategyMenu by remember { mutableStateOf(false) }
    var showToolsMenu by remember { mutableStateOf(false) }
    var showPauseSplitMenu by remember { mutableStateOf(false) }

    // 700ms Saved button wiggle animation when an image finishes flying to Saved
    var wiggleTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.savedBadgeWiggleToken) {
        if (state.savedBadgeWiggleToken > 0L) {
            delay(560L)
            wiggleTarget = 1f
            delay(360L)
            wiggleTarget = 0f
        }
    }
    val savedRotation by animateFloatAsState(
        targetValue = if (wiggleTarget > 0f) 1f else 0f,
        animationSpec = keyframes {
            durationMillis = 360
            0f at 0
            -6f at 70
            6f at 150
            -4f at 230
            4f at 300
            0f at 360
        },
        label = "saved_wiggle"
    )

    Surface(
        color = SurfacePanel,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                // Queue drawer button (prominent on phones, secondary shortcut on tablets)
                val readyCount = state.untestedCurrentCount
                StudioPillButton(
                    icon = Icons.Default.FormatListBulleted,
                    label = if (isTabletSplit) "Prompts ($readyCount)" else "Queue ($readyCount)",
                    accent = CobaltSoft,
                    container = CobaltSurface,
                    contentDescription = stringResource(R.string.cd_nav_prompts),
                    testTag = "top_queue_button",
                    onClick = {
                        if (isTabletSplit) onOpenModal(StudioModal.PromptsManager)
                        else onToggleQueueDrawer()
                    }
                )

                // Photo vs Art & Style Modifier button (replaces removed public Gallery/Comments)
                val activePreset = StyleCatalog.presetById(state.styleState.presetId)
                val medPrefix = when (state.styleState.medium) {
                    ImageMedium.PHOTO -> "Photo"
                    ImageMedium.ART -> "Art"
                    ImageMedium.AUTO -> "Style"
                }
                val styleText = if (activePreset.id == "no_style") medPrefix else "$medPrefix · ${activePreset.name}"
                val styleActive = state.styleState.medium != ImageMedium.AUTO || activePreset.id != "no_style" || state.styleState.selectedModifierIds.isNotEmpty()
                StudioPillButton(
                    icon = Icons.Default.Palette,
                    label = styleText,
                    accent = if (styleActive) AmberGold else TextPrimary,
                    container = if (styleActive) AmberSurface else SurfaceCard,
                    contentDescription = stringResource(R.string.cd_nav_style),
                    testTag = "top_style_button",
                    onClick = { onOpenModal(StudioModal.StyleStudio) }
                )

                // Saved Folders button (with parabolic animation target)
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { coords ->
                            val b = coords.boundsInRoot()
                            onSavedButtonPositioned(Offset(b.center.x, b.center.y))
                        }
                        .graphicsLayer {
                            rotationZ = savedRotation
                            val sc = if (wiggleTarget > 0f) 1.08f else 1f
                            scaleX = sc
                            scaleY = sc
                        }
                ) {
                    StudioPillButton(
                        icon = Icons.Default.CollectionsBookmark,
                        label = "Saved",
                        accent = TextPrimary,
                        container = SurfaceCard,
                        contentDescription = stringResource(R.string.cd_nav_saved),
                        testTag = "top_saved_button",
                        onClick = { onOpenModal(StudioModal.SavedGallery()) }
                    )
                }

                // Image Cache
                StudioPillButton(
                    icon = Icons.Default.PhotoLibrary,
                    label = "Cache",
                    accent = TextPrimary,
                    container = SurfaceCard,
                    contentDescription = stringResource(R.string.cd_nav_cache),
                    testTag = "top_cache_button",
                    onClick = { onOpenModal(StudioModal.ImageCache()) }
                )

                // Picked (Upvoted & Marked export)
                val upCount = state.feedTiles.count { it.upvoted }
                StudioPillButton(
                    icon = Icons.Default.Inventory2,
                    label = if (upCount > 0) "Picked ($upCount)" else "Picked",
                    accent = if (upCount > 0) EmeraldPrimary else TextPrimary,
                    container = if (upCount > 0) EmeraldSurface else SurfaceCard,
                    contentDescription = stringResource(R.string.cd_nav_picked),
                    testTag = "top_picked_button",
                    onClick = { onOpenModal(StudioModal.PickedBrowser()) }
                )

                // Prompt Generation Tree
                StudioPillButton(
                    icon = Icons.Default.AccountTree,
                    label = "Tree",
                    accent = VioletSoft,
                    container = VioletSurface,
                    contentDescription = stringResource(R.string.cd_nav_tree),
                    testTag = "top_tree_button",
                    onClick = {
                        onOpenModal(StudioModal.PromptTree(focusVersion = maxOf(1, state.instVersion)))
                    }
                )

                // Resolution picker
                Box {
                    StudioPillButton(
                        icon = null,
                        label = "${state.resolution.label} ▾",
                        accent = TextSecondary,
                        container = SurfaceCard,
                        contentDescription = "Select image resolution",
                        testTag = "top_resolution_button",
                        onClick = { showResMenu = true }
                    )
                    DropdownMenu(
                        expanded = showResMenu,
                        onDismissRequest = { showResMenu = false },
                        containerColor = SurfaceElevated
                    ) {
                        ImageResolution.entries.forEach { res ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "${res.label} (${res.dimensions})",
                                        color = if (res == state.resolution) EmeraldPrimary else TextPrimary
                                    )
                                },
                                onClick = {
                                    onSelectResolution(res)
                                    showResMenu = false
                                }
                            )
                        }
                    }
                }

                // Tile size − / +
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceCard)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                ) {
                    IconButton(
                        onClick = { onAdjustColumns(1) },
                        modifier = Modifier.size(36.dp).testTag("top_tile_smaller")
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Smaller tiles", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { onAdjustColumns(-1) },
                        modifier = Modifier.size(36.dp).testTag("top_tile_larger")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Larger tiles", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }

                // Strategy popover
                Box {
                    StudioPillButton(
                        icon = Icons.Default.Science,
                        label = "Strategy ▾",
                        accent = TextPrimary,
                        container = SurfaceCard,
                        contentDescription = "Evolution strategy options",
                        testTag = "top_strategy_button",
                        onClick = { showStrategyMenu = true }
                    )
                    DropdownMenu(
                        expanded = showStrategyMenu,
                        onDismissRequest = { showStrategyMenu = false },
                        containerColor = SurfaceElevated,
                        modifier = Modifier.width(290.dp)
                    ) {
                        Text(
                            "Evolution Strategy",
                            style = MaterialTheme.typography.titleSmall,
                            color = EmeraldPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            CreativityLevel.entries.forEach { lvl ->
                                val selected = state.creativity == lvl
                                Surface(
                                    onClick = { onSetCreativity(lvl) },
                                    color = if (selected) EmeraldSurface else SurfaceCard,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .border(1.dp, if (selected) EmeraldPrimary else BorderSubtle, RoundedCornerShape(8.dp))
                                ) {
                                    Text(
                                        lvl.label,
                                        fontSize = 11.sp,
                                        color = if (selected) EmeraldPrimary else TextSecondary,
                                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        StrategySwitchRow("Allow prompt mixing 🔗", state.allowPromptMixing, onToggleMixing)
                        StrategySwitchRow("Promote upvoted winners", state.promoteUpvoted, onTogglePromote)
                        StrategySwitchRow("Fresh prompts only ⏳", state.freshPromptsOnly, onToggleFreshOnly)
                        StrategySwitchRow("Send 🧲 steered first", state.prioritizeSteered, onTogglePrioritizeSteered)

                        HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                        Text("Stale bridge", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.padding(horizontal = 14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                            StaleBridgeMode.entries.forEach { m ->
                                val sel = state.staleBridgeMode == m
                                Surface(
                                    onClick = { onSetStaleBridge(m) },
                                    color = if (sel) CobaltSurface else SurfaceCard,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).border(1.dp, if (sel) CobaltAccent else BorderSubtle, RoundedCornerShape(8.dp))
                                ) {
                                    Text(m.label, fontSize = 10.sp, color = if (sel) CobaltSoft else TextSecondary, modifier = Modifier.padding(6.dp), maxLines = 1)
                                }
                            }
                        }

                        Text("Keep unused on Apply", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                            KeepOnVersionChangeMode.entries.forEach { m ->
                                val sel = state.keepOnVersionChangeMode == m
                                Surface(
                                    onClick = { onSetKeepUnused(m) },
                                    color = if (sel) VioletSurface else SurfaceCard,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).border(1.dp, if (sel) VioletSteer else BorderSubtle, RoundedCornerShape(8.dp))
                                ) {
                                    Text(m.label, fontSize = 10.sp, color = if (sel) VioletSoft else TextSecondary, modifier = Modifier.padding(6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                // Tools popover
                Box {
                    StudioPillButton(
                        icon = Icons.Default.Build,
                        label = "Tools ▾",
                        accent = TextSecondary,
                        container = SurfaceCard,
                        contentDescription = "Session tools",
                        testTag = "top_tools_button",
                        onClick = { showToolsMenu = true }
                    )
                    DropdownMenu(
                        expanded = showToolsMenu,
                        onDismissRequest = { showToolsMenu = false },
                        containerColor = SurfaceElevated
                    ) {
                        DropdownMenuItem(
                            text = { Text("↪ Spin off trimmed session", color = TextPrimary) },
                            onClick = {
                                showToolsMenu = false
                                onOpenModal(StudioModal.SpinOffModal)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("📜 Bulk manage prompt queue", color = TextPrimary) },
                            onClick = {
                                showToolsMenu = false
                                onOpenModal(StudioModal.PromptsManager)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("🧹 Clear steer history (${state.steerHistory.size})", color = TextPrimary) },
                            onClick = {
                                showToolsMenu = false
                                onClearSteerHistory()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("🛡 Verify Perchance / Check Bridge", color = TextPrimary) },
                            onClick = {
                                showToolsMenu = false
                                onOpenVerification()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("🪵 Debug Logs (/git/logs/)", color = AmberGold) },
                            onClick = {
                                showToolsMenu = false
                                onOpenModal(StudioModal.DebugLogs)
                            }
                        )
                    }
                }

                // Split Pause / Play button
                if (state.started) {
                    Box {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (state.running) EmeraldSurface else AmberSurface)
                                .border(1.dp, if (state.running) EmeraldDeep else AmberGold, RoundedCornerShape(10.dp))
                        ) {
                            Surface(
                                onClick = onTogglePauseAll,
                                color = Color.Transparent,
                                modifier = Modifier.testTag("top_pause_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.running) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = stringResource(R.string.cd_pause_toggle),
                                        tint = if (state.running) EmeraldPrimary else AmberGold,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        if (state.running) "Pause" else "Resume",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (state.running) EmeraldPrimary else AmberGold
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showPauseSplitMenu = true },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Pause half", tint = TextSecondary)
                            }
                        }
                        DropdownMenu(
                            expanded = showPauseSplitMenu,
                            onDismissRequest = { showPauseSplitMenu = false },
                            containerColor = SurfaceElevated
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(if (state.pausedPrompts) "▶ Resume writing prompts" else "⏸ Pause writing prompts", color = TextPrimary)
                                },
                                onClick = {
                                    onTogglePausePrompts()
                                    showPauseSplitMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(if (state.pausedImages) "▶ Resume drawing images" else "⏸ Pause drawing images", color = TextPrimary)
                                },
                                onClick = {
                                    onTogglePauseImages()
                                    showPauseSplitMenu = false
                                }
                            )
                        }
                    }
                }

                // Sessions button
                StudioPillButton(
                    icon = Icons.Default.FolderOpen,
                    label = state.lastSessionName.take(12),
                    accent = TextPrimary,
                    container = SurfaceCard,
                    contentDescription = stringResource(R.string.cd_session_menu),
                    testTag = "top_sessions_button",
                    onClick = { onOpenModal(StudioModal.SessionManager) }
                )

                // Settings & Help
                IconButton(
                    onClick = { onOpenModal(StudioModal.SettingsModal) },
                    modifier = Modifier.size(40.dp).testTag("top_settings_button")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.cd_nav_settings), tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { onOpenModal(StudioModal.HelpModal) },
                    modifier = Modifier.size(40.dp).testTag("top_help_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = stringResource(R.string.cd_nav_help), tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
            }
            HorizontalDivider(color = BorderSubtle)
        }
    }
}

@Composable
private fun StudioPillButton(
    icon: ImageVector?,
    label: String,
    accent: Color,
    container: Color,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = container,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .height(36.dp)
            .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = contentDescription, tint = accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StrategySwitchRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 3.dp)
    ) {
        Text(label, fontSize = 12.sp, color = TextPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}
