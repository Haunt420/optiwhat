package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.domain.engine.StyleCatalog
import com.example.domain.model.FeedTile
import com.example.domain.model.ImageMedium
import com.example.domain.model.ImageResolution
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CobaltSoft
import com.example.ui.theme.CobaltSurface
import com.example.ui.theme.CrimsonAnti
import com.example.ui.theme.CrimsonSurface
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletSoft
import com.example.ui.theme.VioletSteer
import com.example.ui.viewmodel.FlySavedEvent
import com.example.ui.viewmodel.OptiHauntUiState
import com.example.ui.viewmodel.StudioModal
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@Composable
fun FeedGridSection(
    state: OptiHauntUiState,
    columns: Int,
    savedTargetOffset: Offset,
    imageBridgeStatus: String,
    onRecoverAutosave: () -> Unit,
    onDismissRecovery: () -> Unit,
    onSelectMedium: (ImageMedium) -> Unit,
    onOpenStyleStudio: () -> Unit,
    onOpenVerification: () -> Unit,
    onToggleUpvote: (String) -> Unit,
    onToggleStar: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onToggleMark: (String, Int) -> Unit,
    onSaveTile: (FeedTile, Offset) -> Unit,
    onOpenLightbox: (List<FeedTile>, Int) -> Unit,
    onFeedScrolledChanged: (Boolean) -> Unit,
    onMarkAllSeen: () -> Unit,
    onClearFlyEvent: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val scrolledDown by remember {
        derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 80 }
    }

    LaunchedEffect(scrolledDown) {
        onFeedScrolledChanged(scrolledDown)
    }

    Box(modifier = modifier.fillMaxSize().background(ObsidianBg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Optional Autosave Recovery Banner
            AnimatedVisibility(visible = state.recoverySnapshot != null && !state.recoveryDismissed) {
                val snap = state.recoverySnapshot
                if (snap != null) {
                    Surface(
                        color = CobaltSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .border(1.dp, CobaltSoft.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Recover interrupted session (v${snap.instVersion} · ${snap.feedTiles.size} images)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary
                                )
                                Text(
                                    snap.currentInstruction.take(70),
                                    fontSize = 11.sp,
                                    color = CobaltSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = onDismissRecovery) { Text("Dismiss", color = TextSecondary, fontSize = 12.sp) }
                            Button(
                                onClick = onRecoverAutosave,
                                colors = ButtonDefaults.buttonColors(containerColor = CobaltSoft, contentColor = ObsidianBg),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("recover_session_button")
                            ) { Text("Resume", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }

            // Quick Photo vs Art & Style Ribbon
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfacePanel.copy(alpha = 0.85f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                ImageMedium.entries.forEach { med ->
                    val selected = state.styleState.medium == med
                    Surface(
                        onClick = { onSelectMedium(med) },
                        color = if (selected) EmeraldSurface else SurfaceCard,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .border(1.dp, if (selected) EmeraldPrimary else BorderSubtle, RoundedCornerShape(16.dp))
                            .testTag("quick_medium_${med.key}")
                    ) {
                        Text(
                            text = when (med) {
                                ImageMedium.AUTO -> "Auto"
                                ImageMedium.PHOTO -> "📷 Photo"
                                ImageMedium.ART -> "🎨 Art"
                            },
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) EmeraldPrimary else TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                val preset = StyleCatalog.presetById(state.styleState.presetId)
                val modCount = state.styleState.selectedModifierIds.size
                Surface(
                    onClick = onOpenStyleStudio,
                    color = AmberSurface.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, AmberGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .testTag("quick_style_customize")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = AmberGold, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = buildString {
                                append(if (preset.id == "no_style") "Choose Style…" else preset.name)
                                if (modCount > 0) append(" +$modCount")
                            },
                            fontSize = 11.sp,
                            color = AmberGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (state.feedTiles.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(28.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "OptiHaunt Darkroom Ready",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Enter an instruction below, optionally pick Photo or Art style above, and tap Start ▶ to stream parallel prompt variations.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    state = gridState,
                    contentPadding = PaddingValues(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    itemsIndexed(
                        items = state.feedTiles,
                        key = { _, t -> t.taskId }
                    ) { index, tile ->
                        FeedImageCard(
                            tile = tile,
                            alwaysShowPrompt = state.showPromptPeekAlways,
                            onUpvote = { onToggleUpvote(tile.taskId) },
                            onStar = { onToggleStar(tile.taskId) },
                            onPin = { onTogglePin(tile.taskId) },
                            onMark = { mark -> onToggleMark(tile.taskId, mark) },
                            onSave = { offset -> onSaveTile(tile, offset) },
                            onInspect = { onOpenLightbox(state.feedTiles, index) }
                        )
                    }
                }
            }
        }

        // Floating ↓ Newest / Loading / Cooling status pill
        val coolingRemainSec = remember(state.prompts, state.instVersion, state.nowTickMs, state.started, state.running, state.pausedImages, state.activeBusyWorkers) {
            if (!state.started || !state.running || state.pausedImages || state.activeBusyWorkers > 0) 0
            else {
                val earliest = state.prompts.values
                    .filter { !it.stale && it.ver == state.instVersion && it.readyAt > state.nowTickMs }
                    .minOfOrNull { it.readyAt }
                if (earliest != null) (((earliest - state.nowTickMs) + 999L) / 1000L).toInt().coerceAtLeast(1) else 0
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        ) {
            if (state.activeBusyWorkers > 0 || state.isWritingPrompts || coolingRemainSec > 0) {
                Surface(
                    color = SurfaceElevated.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.border(1.dp, BorderSubtle, RoundedCornerShape(20.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 2.dp,
                            color = EmeraldPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                        val statusMsg = when {
                            state.activeBusyWorkers > 0 && imageBridgeStatus.isNotBlank() ->
                                "Generating ${state.activeBusyWorkers}/${state.params.parallel} · $imageBridgeStatus"
                            state.activeBusyWorkers > 0 ->
                                "Generating ${state.activeBusyWorkers}/${state.params.parallel}"
                            state.isWritingPrompts -> "Writing prompts…"
                            else -> "Starting images in ${coolingRemainSec}s…"
                        }
                        Text(
                            text = statusMsg,
                            fontSize = 11.sp,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (state.activeBusyWorkers > 0) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Verify",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AmberGold,
                                modifier = Modifier
                                    .clickable { onOpenVerification() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .testTag("feed_verify_bridge_btn")
                            )
                        }
                    }
                }
            }
            if (scrolledDown || state.unseenFinishedCount > 0 || state.leadPausedDueToCap) {
                Surface(
                    onClick = {
                        onMarkAllSeen()
                        scope.launch { gridState.animateScrollToItem(0) }
                    },
                    color = if (state.leadPausedDueToCap) AmberSurface else CobaltSurface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .border(1.dp, if (state.leadPausedDueToCap) AmberGold else CobaltSoft, RoundedCornerShape(20.dp))
                        .testTag("feed_newest_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.Default.ArrowDownward,
                            contentDescription = "Jump to newest",
                            tint = if (state.leadPausedDueToCap) AmberGold else CobaltSoft,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        val label = when {
                            state.leadPausedDueToCap -> "↓ ${state.unseenFinishedCount} new · lead cap paused"
                            state.unseenFinishedCount > 0 -> "↓ ${state.unseenFinishedCount} new"
                            else -> "Newest"
                        }
                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    }
                }
            }
        }

        // 700ms Parabolic Fly-to-Saved Animation Overlay
        state.flySavedEvent?.let { evt ->
            FlyToSavedOverlay(
                event = evt,
                target = savedTargetOffset,
                onFinished = onClearFlyEvent
            )
        }
    }
}

@Composable
private fun FeedImageCard(
    tile: FeedTile,
    alwaysShowPrompt: Boolean,
    onUpvote: () -> Unit,
    onStar: () -> Unit,
    onPin: () -> Unit,
    onMark: (Int) -> Unit,
    onSave: (Offset) -> Unit,
    onInspect: () -> Unit
) {
    var localPeek by remember(tile.taskId) { mutableStateOf(false) }
    var saveBtnCenter by remember { mutableStateOf(Offset.Zero) }
    val aspect = ImageResolution.fromKey(tile.resolutionKey).aspectRatio

    val borderColor = when {
        tile.upvoted -> EmeraldPrimary
        tile.markState == 1 -> AmberGold
        tile.markState == -1 -> CrimsonAnti
        else -> BorderSubtle
    }
    val baseModifier = Modifier
        .fillMaxWidth()
        .let { m ->
            if (tile.upvoted) {
                m.shadow(12.dp, RoundedCornerShape(12.dp), ambientColor = EmeraldPrimary, spotColor = EmeraldPrimary)
            } else m
        }

    Column(
        modifier = baseModifier
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceCard)
            .border(if (tile.upvoted) 2.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
            .testTag("feed_tile_${tile.taskId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clickable(enabled = !tile.isLoading && tile.failedMessage == null) { onUpvote() }
        ) {
            if (tile.isLoading) {
                PulseLoadingPlaceholder(tile = tile)
            } else if (tile.failedMessage != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().background(CrimsonSurface).padding(10.dp)
                ) {
                    Text(
                        "Failed: ${tile.failedMessage}",
                        fontSize = 11.sp,
                        color = CrimsonAnti,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                AsyncImage(
                    model = tile.imagePath?.let(::File),
                    contentDescription = tile.resolvedPrompt,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Top badges: style / medium / version / steer
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
            ) {
                MicroBadge("v${tile.ver}", CobaltSurface, CobaltSoft)
                if (tile.influenced) MicroBadge("🧲", VioletSteer.copy(alpha = 0.85f), ObsidianBg)
                if (tile.manualOrigin) MicroBadge("✏️", SurfaceElevated, AmberGold)
                tile.styleLabel?.let { stName ->
                    val prefix = if (tile.mediumLabel == "Photo") "📷 " else "🎨 "
                    MicroBadge(prefix + stName, SurfaceElevated.copy(alpha = 0.9f), TextPrimary)
                }
            }

            // Upvote badge
            if (tile.upvoted || tile.voteCount > 0) {
                Surface(
                    color = EmeraldPrimary,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Icon(Icons.Default.ThumbUp, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(11.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("${tile.voteCount}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ObsidianBg)
                    }
                }
            }

            // Prompt Peek Overlay
            if ((alwaysShowPrompt || localPeek) && !tile.isLoading) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, ObsidianBg.copy(alpha = 0.92f))
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        tile.resolvedPrompt,
                        fontSize = 11.sp,
                        color = TextPrimary,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Bottom flag/action bar (🔍 🖼️ 🔖 🚫 ⭐ 📌 ❓)
        if (!tile.isLoading && tile.failedMessage == null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfacePanel)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                TileMiniBtn(Icons.Default.ZoomIn, "Lightbox", TextSecondary, onInspect)
                TileMiniBtn(
                    icon = Icons.Default.CollectionsBookmark,
                    cd = "Save to folder",
                    tint = TextPrimary,
                    modifier = Modifier.onGloballyPositioned {
                        val b = it.boundsInRoot()
                        saveBtnCenter = Offset(b.center.x, b.center.y)
                    },
                    onClick = { onSave(saveBtnCenter) }
                )
                TileMiniBtn(
                    Icons.Default.Bookmark,
                    "Mark keeper",
                    if (tile.markState == 1) AmberGold else TextMuted,
                    onClick = { onMark(1) }
                )
                TileMiniBtn(
                    Icons.Default.Block,
                    "Mark anti-influence",
                    if (tile.markState == -1) CrimsonAnti else TextMuted,
                    onClick = { onMark(-1) }
                )
                TileMiniBtn(
                    Icons.Default.Star,
                    "Star",
                    if (tile.starred) AmberGold else TextMuted,
                    onClick = onStar
                )
                TileMiniBtn(
                    Icons.Default.PushPin,
                    "Pin in cache",
                    if (tile.pinned) VioletSoft else TextMuted,
                    onClick = onPin
                )
                TileMiniBtn(
                    Icons.Default.HelpOutline,
                    "Toggle prompt peek",
                    if (localPeek) CobaltSoft else TextMuted,
                    onClick = { localPeek = !localPeek }
                )
            }
        }
    }
}

@Composable
private fun TileMiniBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    cd: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(onClick = onClick, modifier = modifier.size(34.dp)) {
        Icon(icon, contentDescription = cd, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun MicroBadge(text: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun PulseLoadingPlaceholder(tile: FeedTile) {
    val inf = rememberInfiniteTransition(label = "pulse")
    val alpha by inf.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulseAlpha"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceElevated.copy(alpha = alpha))
            .padding(12.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = if (tile.influenced) VioletSteer else EmeraldPrimary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                tile.resolvedPrompt,
                fontSize = 11.sp,
                color = TextSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FlyToSavedOverlay(
    event: FlySavedEvent,
    target: Offset,
    onFinished: () -> Unit
) {
    val t = remember(event.token) { Animatable(0f) }
    LaunchedEffect(event.token) {
        t.animateTo(1f, animationSpec = tween(durationMillis = 700))
        onFinished()
    }
    val p = t.value
    val start = event.startOffset
    val dest = if (target == Offset.Zero) Offset(start.x, 80f) else target
    // Parabolic curve lifting upward cleanly mid-flight
    val mid = Offset((start.x + dest.x) * 0.5f, minOf(start.y, dest.y) - 120f)
    val inv = 1f - p
    val curX = inv * inv * start.x + 2f * inv * p * mid.x + p * p * dest.x
    val curY = inv * inv * start.y + 2f * inv * p * mid.y + p * p * dest.y

    val sizePx = (72f * (1f - 0.55f * p)).dp
    AsyncImage(
        model = File(event.imagePath),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .offset { IntOffset((curX - 36).roundToInt(), (curY - 36).roundToInt()) }
            .size(sizePx)
            .alpha(1f - p * 0.35f)
            .clip(RoundedCornerShape(10.dp))
            .border(2.dp, EmeraldPrimary, RoundedCornerShape(10.dp))
    )
}
