package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.domain.engine.DiffAndPickedEngine
import com.example.domain.engine.TreeEdge
import com.example.domain.model.FeedTile
import com.example.domain.model.PromptRecord
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CobaltAccent
import com.example.ui.theme.CobaltSoft
import com.example.ui.theme.CobaltSurface
import com.example.ui.theme.CrimsonAnti
import com.example.ui.theme.EmeraldPrimary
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
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TreeOverlayScreen(
    state: OptiHauntUiState,
    onClose: () -> Unit,
    onSetWholeSession: (Boolean) -> Unit,
    onToggleIsolate: () -> Unit,
    onSetZoom: (Int) -> Unit,
    onFocusVersion: (Int) -> Unit,
    onTogglePinLineage: (String?) -> Unit,
    onInspectTiles: (List<FeedTile>, Int) -> Unit
) {
    BackHandler { onClose() }

    val focusVer = state.treeUi.focusVersion.coerceIn(1, maxOf(1, state.instVersion))
    val sortedVersions = remember(state.instHistory, state.instVersion) {
        ((1..maxOf(1, state.instVersion)).toList()).distinct()
    }
    val tilesByPrompt = remember(state.feedTiles) { state.feedTiles.groupBy { it.promptId } }

    Surface(
        color = ObsidianBg,
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Studio Tree Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfacePanel)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AccountTree, contentDescription = null, tint = VioletSoft)
                    Spacer(Modifier.width(6.dp))
                    Text("Prompt Tree", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TreeModePill("Focused", !state.treeUi.wholeSessionMode) { onSetWholeSession(false) }
                    TreeModePill("Session Map", state.treeUi.wholeSessionMode) { onSetWholeSession(true) }
                    if (state.treeUi.wholeSessionMode) {
                        TreeModePill("⬡ Isolate", state.treeUi.isolateMode, AmberGold) { onToggleIsolate() }
                    }
                    IconButton(onClick = onClose, modifier = Modifier.testTag("close_tree_btn")) {
                        Icon(Icons.Default.Close, contentDescription = "Close tree", tint = TextPrimary)
                    }
                }
            }
            HorizontalDivider(color = BorderSubtle)

            if (!state.treeUi.wholeSessionMode) {
                FocusedTreeContent(
                    state = state,
                    focusVer = focusVer,
                    sortedVersions = sortedVersions,
                    tilesByPrompt = tilesByPrompt,
                    onFocusVersion = onFocusVersion,
                    onInspectTiles = onInspectTiles,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            } else {
                WholeSessionCanvasMap(
                    state = state,
                    sortedVersions = sortedVersions,
                    tilesByPrompt = tilesByPrompt,
                    onSetZoom = onSetZoom,
                    onTogglePinLineage = onTogglePinLineage,
                    onFocusVersion = { v ->
                        onFocusVersion(v)
                        onSetWholeSession(false)
                    },
                    onInspectTiles = onInspectTiles,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusedTreeContent(
    state: OptiHauntUiState,
    focusVer: Int,
    sortedVersions: List<Int>,
    tilesByPrompt: Map<String, List<FeedTile>>,
    onFocusVersion: (Int) -> Unit,
    onInspectTiles: (List<FeedTile>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val promptsForVer = remember(state.order, state.prompts, focusVer) {
        state.order.mapNotNull { state.prompts[it] }.filter { it.ver == focusVer }
    }
    val parentVers = state.instParents[focusVer].orEmpty()
    val childVers = sortedVersions.filter { v ->
        state.instParents[v]?.contains(focusVer) == true || v == focusVer + 1
    }.distinct().filter { it <= state.instVersion }
    val marks = state.instInfluences[focusVer].orEmpty()
    val steers = promptsForVer.mapNotNull { it.influenceText?.takeIf { s -> s.isNotBlank() } }.distinct()

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
    ) {
        // Version Stepper (▲ older / ▼ newer)
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = { if (focusVer > 1) onFocusVersion(focusVer - 1) },
                        color = SurfaceCard,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous version", tint = TextSecondary, modifier = Modifier.size(16.dp))
                            Text("Prev", fontSize = 11.sp, color = TextSecondary)
                        }
                    }
                    Surface(
                        onClick = { if (focusVer < state.instVersion) onFocusVersion(focusVer + 1) },
                        color = SurfaceCard,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next version", tint = TextSecondary, modifier = Modifier.size(16.dp))
                            Text("Next", fontSize = 11.sp, color = TextSecondary)
                        }
                    }
                }
                Text("v$focusVer of ${maxOf(1, state.instVersion)}", fontFamily = JetBrainsMonoFamily, color = CobaltSoft, fontSize = 12.sp)
            }
        }

        // Parents strip
        if (parentVers.isNotEmpty()) {
            item {
                Text("PARENTS OF v$focusVer", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = CobaltSoft)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    parentVers.forEach { pv ->
                        Surface(
                            onClick = { onFocusVersion(pv) },
                            color = CobaltSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.border(1.dp, CobaltAccent, RoundedCornerShape(8.dp))
                        ) {
                            Text("▲ v$pv", fontSize = 11.sp, color = CobaltSoft, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }
            }
        }

        // Active Version Card + Attached 🔖/🚫 Marks + Dotted 🧲 Steers
        item {
            Surface(
                color = SurfacePanel,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().border(1.5.dp, CobaltAccent, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("v$focusVer", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, color = CobaltSoft)
                    Text(state.instHistory[focusVer] ?: state.currentInstruction.ifBlank { "(empty)" }, fontSize = 13.sp, color = TextPrimary)
                    state.instWhy[focusVer]?.let { why ->
                        Text("💭 $why", fontSize = 11.sp, color = VioletSoft)
                    }
                    if (marks.isNotEmpty()) {
                        Text("${marks.count { !it.anti }} 🔖 keeper · ${marks.count { it.anti }} 🚫 anti-influence inputs", fontSize = 11.sp, color = AmberGold)
                    }
                    if (steers.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            steers.forEach { s ->
                                Surface(
                                    color = VioletSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.border(1.dp, VioletSteer, RoundedCornerShape(12.dp))
                                ) {
                                    Text("🧲 $s", fontSize = 11.sp, color = VioletSoft, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Prompts generated for this version + their images & 🔗 drewFrom mix-ins
        items(promptsForVer, key = { it.id }) { p ->
            val tiles = tilesByPrompt[p.id].orEmpty().filter { !it.isLoading && it.failedMessage == null }
            Surface(
                color = SurfaceCard,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, if (p.votes > 0) EmeraldPrimary.copy(alpha = 0.55f) else BorderSubtle, RoundedCornerShape(10.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (p.origin == "manual") Text("✏️", fontSize = 11.sp)
                            if (!p.influenceText.isNullOrBlank()) Text("🧲", fontSize = 11.sp)
                            if (p.votes > 0) Text("👍 ${p.votes}", fontSize = 11.sp, color = EmeraldPrimary, fontWeight = FontWeight.Bold)
                            if (p.drewFrom.isNotEmpty()) Text("🔗 ${p.drewFrom.size} inspired", fontSize = 10.sp, color = VioletSoft)
                        }
                        Text("${tiles.size} img", fontSize = 10.sp, color = TextMuted)
                    }
                    Text(p.text, fontSize = 12.sp, color = TextPrimary)
                    if (tiles.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            tiles.forEachIndexed { idx, tile ->
                                AsyncImage(
                                    model = tile.imagePath?.let(::File),
                                    contentDescription = tile.resolvedPrompt,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(if (tile.upvoted) 2.dp else 1.dp, if (tile.upvoted) EmeraldPrimary else BorderSubtle, RoundedCornerShape(8.dp))
                                        .clickable { onInspectTiles(tiles, idx) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Descendants strip
        if (childVers.isNotEmpty()) {
            item {
                Text("DESCENDANTS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    childVers.forEach { cv ->
                        Surface(
                            onClick = { onFocusVersion(cv) },
                            color = SurfaceCard,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.border(1.dp, EmeraldPrimary.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        ) {
                            Text("▼ v$cv", fontSize = 11.sp, color = EmeraldPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

private data class CanvasNodePos(
    val id: String,
    val kind: String,
    val x: Float,
    val y: Float,
    val label: String,
    val ver: Int,
    val tiles: List<FeedTile>,
    val upvoted: Boolean
)

@Composable
private fun WholeSessionCanvasMap(
    state: OptiHauntUiState,
    sortedVersions: List<Int>,
    tilesByPrompt: Map<String, List<FeedTile>>,
    onSetZoom: (Int) -> Unit,
    onTogglePinLineage: (String?) -> Unit,
    onFocusVersion: (Int) -> Unit,
    onInspectTiles: (List<FeedTile>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val zoomScale = state.treeUi.zoomPercent / 100f
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current

    // Build graph nodes & edges cleanly
    val graph = remember(sortedVersions, state.prompts, state.instParents, state.instInfluences, state.treeUi.isolateMode, state.treeUi.pinnedLineageKey, tilesByPrompt) {
        val nodes = LinkedHashMap<String, CanvasNodePos>()
        val nodeKinds = HashMap<String, String>()
        val edges = mutableListOf<TreeEdge>()
        var curY = 40f

        sortedVersions.forEachIndexed { idx, v ->
            val vKey = "v:$v"
            val pList = state.order.mapNotNull { state.prompts[it] }.filter { it.ver == v }
            nodeKinds[vKey] = "version"
            nodes[vKey] = CanvasNodePos(
                id = vKey, kind = "version", x = 36f, y = curY,
                label = "v$v: ${(state.instHistory[v] ?: state.currentInstruction).take(26)}",
                ver = v, tiles = emptyList(), upvoted = false
            )
            if (idx > 0) edges += TreeEdge("v:${sortedVersions[idx - 1]}", vKey, "spine")
            state.instParents[v].orEmpty().forEach { pv ->
                if (pv != v - 1) edges += TreeEdge("v:$pv", vKey, "parent")
            }

            // Prompts grid row beside vN
            var px = 260f
            pList.take(8).forEach { p ->
                val pTiles = tilesByPrompt[p.id].orEmpty().filter { !it.isLoading && it.failedMessage == null }
                nodeKinds[p.id] = "prompt"
                nodes[p.id] = CanvasNodePos(
                    id = p.id, kind = "prompt", x = px, y = curY,
                    label = p.text.take(28), ver = v, tiles = pTiles, upvoted = p.votes > 0
                )
                edges += TreeEdge(vKey, p.id, "spine")
                p.drewFrom.forEach { dId ->
                    edges += TreeEdge(dId, p.id, "drew")
                }
                if (!p.influenceText.isNullOrBlank()) {
                    val sKey = "s:${p.influenceText}"
                    if (!nodes.containsKey(sKey)) {
                        nodeKinds[sKey] = "steer"
                        nodes[sKey] = CanvasNodePos(
                            id = sKey, kind = "steer", x = px, y = curY - 48f,
                            label = "🧲 ${p.influenceText.take(18)}", ver = v, tiles = emptyList(), upvoted = false
                        )
                    }
                    edges += TreeEdge(sKey, p.id, "steer")
                }
                px += 160f
            }
            curY += 165f
        }

        val lineage = state.treeUi.pinnedLineageKey?.let { key ->
            DiffAndPickedEngine.mgtComputeLineage(key, nodeKinds, edges)
        }
        Triple(nodes, edges, lineage)
    }

    val (nodes, edges, lineage) = graph
    val isolate = state.treeUi.isolateMode && lineage != null

    Column(modifier = modifier) {
        // Zoom & Lineage hint toolbar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceCard)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            listOf(50, 75, 100, 150).forEach { pct ->
                TreeModePill("$pct%", state.treeUi.zoomPercent == pct) { onSetZoom(pct) }
            }
            Spacer(Modifier.weight(1f))
            if (state.treeUi.pinnedLineageKey != null) {
                Surface(
                    onClick = { onTogglePinLineage(null) },
                    color = VioletSurface,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Icon(Icons.Default.FilterCenterFocus, contentDescription = null, tint = VioletSoft, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear pin", fontSize = 10.sp, color = VioletSoft)
                    }
                }
            } else {
                Text("Tap node to trace lineage", fontSize = 10.sp, color = TextMuted)
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ObsidianBg)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        panOffset += dragAmount
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                edges.forEachIndexed { idx, edge ->
                    val a = nodes[edge.a] ?: return@forEachIndexed
                    val b = nodes[edge.b] ?: return@forEachIndexed
                    val activeLineage = lineage
                    if (isolate && activeLineage != null && idx !in activeLineage.highlightedEdges) return@forEachIndexed
                    if (edge.kind == "drew" && activeLineage == null) return@forEachIndexed

                    val baseAlpha = when {
                        lineage == null -> 0.55f
                        idx in lineage.highlightedEdges -> 0.95f
                        else -> 0.10f
                    }
                    val color = when (edge.kind) {
                        "spine" -> CobaltSoft
                        "parent" -> CobaltAccent
                        "inf" -> AmberGold
                        "anti" -> CrimsonAnti
                        "drew" -> VioletSoft
                        "steer" -> VioletSteer
                        else -> TextSecondary
                    }.copy(alpha = baseAlpha)

                    val ax = (a.x + 80f) * zoomScale * density.density + panOffset.x
                    val ay = (a.y + 32f) * zoomScale * density.density + panOffset.y
                    val bx = (b.x + 12f) * zoomScale * density.density + panOffset.x
                    val by = (b.y + 32f) * zoomScale * density.density + panOffset.y

                    val path = Path().apply {
                        moveTo(ax, ay)
                        val cx = (ax + bx) * 0.5f
                        cubicTo(cx, ay, cx, by, bx, by)
                    }
                    val effect = when (edge.kind) {
                        "inf", "steer" -> PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                        "anti", "drew" -> PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                        else -> null
                    }
                    drawPath(path, color = color, style = Stroke(width = 2.5f * zoomScale, pathEffect = effect))
                }
            }

            nodes.values.forEach { node ->
                val activeLineage = lineage
                if (isolate && activeLineage != null && !activeLineage.highlightedNodes.contains(node.id)) return@forEach
                val nodeAlpha = when {
                    lineage == null -> 1f
                    lineage.highlightedNodes.contains(node.id) -> 1f
                    else -> 0.20f
                }
                val nx = ((node.x * zoomScale * density.density) + panOffset.x).roundToInt()
                val ny = ((node.y * zoomScale * density.density) + panOffset.y).roundToInt()
                val cardW = (if (node.kind == "steer") 120f else 142f) * zoomScale

                Surface(
                    color = when (node.kind) {
                        "version" -> CobaltSurface
                        "steer" -> VioletSurface
                        else -> SurfaceCard
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .offset { IntOffset(nx, ny) }
                        .width(cardW.dp)
                        .alpha(nodeAlpha)
                        .border(
                            1.dp,
                            when {
                                node.upvoted -> EmeraldPrimary
                                node.kind == "version" -> CobaltAccent
                                node.kind == "steer" -> VioletSteer
                                else -> BorderSubtle
                            },
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onTogglePinLineage(node.id) }
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        Text(
                            node.label,
                            fontSize = (10f * zoomScale).coerceAtLeast(8f).sp,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (node.tiles.isNotEmpty() && state.treeUi.zoomPercent >= 75) {
                            Spacer(Modifier.height(4.dp))
                            val showCount = if (isolate) minOf(9, node.tiles.size) else minOf(2, node.tiles.size)
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                node.tiles.take(showCount).forEachIndexed { idx, tile ->
                                    AsyncImage(
                                        model = tile.imagePath?.let(::File),
                                        contentDescription = tile.resolvedPrompt,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size((28f * zoomScale).dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable { onInspectTiles(node.tiles, idx) }
                                    )
                                }
                            }
                        } else if (node.kind == "version") {
                            Spacer(Modifier.height(4.dp))
                            Surface(
                                onClick = { onFocusVersion(node.ver) },
                                color = CobaltSurface,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    "Focus ▶",
                                    fontSize = 10.sp,
                                    color = CobaltSoft,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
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
private fun TreeModePill(
    label: String,
    active: Boolean,
    accent: Color = VioletSoft,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (active) VioletSurface else SurfaceCard,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.border(1.dp, if (active) accent else BorderSubtle, RoundedCornerShape(8.dp))
    ) {
        Text(
            label,
            fontSize = 11.sp,
            color = if (active) accent else TextSecondary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}
