package com.example.domain.engine

import com.example.domain.model.DiffOpKind
import com.example.domain.model.DiffSegment
import com.example.domain.model.DiffWordToken
import com.example.domain.model.InfluenceMarkRecord
import com.example.domain.model.PromptRecord
import com.example.domain.model.RollingTimingStats
import kotlin.math.max

data class PickedImageGroup(
    val key: String,
    val recs: List<InfluenceMarkRecord>,
    val hasInf: Boolean,
    val hasAnti: Boolean,
    val infVers: List<Int>,
    val antiVers: List<Int>,
    val infPending: Boolean,
    val antiPending: Boolean,
    val primaryText: String,
    val promptId: String?,
    val cacheId: String?,
    val taskId: String?,
    val latestAt: Long
)

data class TreeEdge(
    val a: String,
    val b: String,
    val kind: String // "spine", "parent", "inf", "anti", "drew", "steer"
)

data class LineageResult(
    val highlightedNodes: Set<String>,
    val highlightedEdges: Set<Int> // indices into edge list
)

/**
 * Ports:
 * 1. Exact word-level LCS diff (`infWordsOf` / `infLcsOps`, `INF_DIFF_CELL_CAP = 250000`).
 * 2. Union-Find Picked Mark grouping (`pkGroupMarks`).
 * 3. Prompt Generation Tree DAG Lineage walk (`mgtComputeLineage`).
 * 4. Rolling 20-min Pipeline timing averages with stale gap check (`TIMING_GAP_STALE_MULT = 4`, floor 60s).
 */
object DiffAndPickedEngine {

    const val INF_DIFF_CELL_CAP = 250_000
    const val TIMING_WINDOW_MS = 20L * 60L * 1000L
    const val TIMING_GAP_STALE_MULT = 4L
    const val TIMING_GAP_STALE_FLOOR_MS = 60_000L

    private val wordRegex = Regex("(\\S+)(\\s*)")
    private val keyCleanRegex = Regex("[^\\p{L}\\p{N}_]")

    fun infWordsOf(text: String): List<DiffWordToken> {
        val out = mutableListOf<DiffWordToken>()
        for (m in wordRegex.findAll(text)) {
            val raw = m.groupValues[1]
            val ws = m.groupValues[2]
            val cleaned = keyCleanRegex.replace(raw.lowercase(), "").ifEmpty { raw.lowercase() }
            val nl = ws.count { it == '\n' }
            val gap = when {
                nl > 1 -> "\n\n"
                nl == 1 -> "\n"
                else -> " "
            }
            out += DiffWordToken(raw = raw, key = cleaned, gap = gap)
        }
        return out
    }

    /**
     * Exact Optihaunt word-level LCS diff (`draft` -> `targetBox`):
     * returns null when `a.size * b.size > INF_DIFF_CELL_CAP` (too long to diff).
     */
    fun computeWordDiff(draftText: String, targetText: String): List<DiffSegment>? {
        val a = infWordsOf(draftText)
        val b = infWordsOf(targetText)
        val m = a.size
        val n = b.size
        if (m.toLong() * n.toLong() > INF_DIFF_CELL_CAP) return null

        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 1..m) {
            for (j in 1..n) {
                dp[i][j] = if (a[i - 1].key == b[j - 1].key) {
                    dp[i - 1][j - 1] + 1
                } else {
                    max(dp[i - 1][j], dp[i][j - 1])
                }
            }
        }

        val ops = ArrayDeque<DiffSegment>()
        var i = m
        var j = n
        while (i > 0 && j > 0) {
            when {
                a[i - 1].key == b[j - 1].key -> {
                    i--; j--
                    ops.addFirst(DiffSegment(DiffOpKind.EQ, b[j].raw, b[j].gap))
                }
                dp[i - 1][j] >= dp[i][j - 1] -> {
                    i--
                    ops.addFirst(DiffSegment(DiffOpKind.DEL, a[i].raw, " "))
                }
                else -> {
                    j--
                    ops.addFirst(DiffSegment(DiffOpKind.INS, b[j].raw, b[j].gap))
                }
            }
        }
        while (i > 0) {
            i--
            ops.addFirst(DiffSegment(DiffOpKind.DEL, a[i].raw, " "))
        }
        while (j > 0) {
            j--
            ops.addFirst(DiffSegment(DiffOpKind.INS, b[j].raw, b[j].gap))
        }
        return ops.toList()
    }

    /**
     * Exact Union-Find grouping of marked images sharing EITHER `taskId` OR `cacheId`.
     */
    fun pkGroupMarks(
        pending: List<InfluenceMarkRecord>,
        committed: Map<Int, List<InfluenceMarkRecord>>
    ): List<PickedImageGroup> {
        data class Entry(val r: InfluenceMarkRecord, val ver: Int?)
        val entries = mutableListOf<Entry>()
        committed.keys.sorted().forEach { v ->
            committed[v]?.forEach { r -> entries += Entry(r, v) }
        }
        pending.forEach { r -> entries += Entry(r, null) }
        if (entries.isEmpty()) return emptyList()

        val parent = IntArray(entries.size) { it }
        fun find(x: Int): Int {
            var cur = x
            while (parent[cur] != cur) {
                parent[cur] = parent[parent[cur]]
                cur = parent[cur]
            }
            return cur
        }
        fun union(a: Int, b: Int) {
            val ra = find(a); val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }

        val byTask = HashMap<String, Int>()
        val byCache = HashMap<String, Int>()
        entries.forEachIndexed { idx, e ->
            e.r.taskId?.takeIf { it.isNotBlank() }?.let { tid ->
                byTask[tid]?.let { union(it, idx) } ?: run { byTask[tid] = idx }
            }
            e.r.cacheId?.takeIf { it.isNotBlank() }?.let { cid ->
                byCache[cid]?.let { union(it, idx) } ?: run { byCache[cid] = idx }
            }
        }

        val grouped = LinkedHashMap<Int, MutableList<Entry>>()
        entries.forEachIndexed { idx, e ->
            grouped.getOrPut(find(idx)) { mutableListOf() }.add(e)
        }

        return grouped.values.map { list ->
            val recs = list.map { it.r }
            val infList = list.filter { !it.r.anti }
            val antiList = list.filter { it.r.anti }
            val first = recs.first()
            val key = first.taskId?.let { "t:$it" } ?: first.cacheId?.let { "c:$it" } ?: "m:${first.hashCode()}"
            PickedImageGroup(
                key = key,
                recs = recs,
                hasInf = infList.isNotEmpty(),
                hasAnti = antiList.isNotEmpty(),
                infVers = infList.mapNotNull { it.ver }.distinct().sorted(),
                antiVers = antiList.mapNotNull { it.ver }.distinct().sorted(),
                infPending = infList.any { it.ver == null },
                antiPending = antiList.any { it.ver == null },
                primaryText = recs.firstOrNull { it.text.isNotBlank() }?.text ?: "",
                promptId = recs.firstNotNullOfOrNull { it.promptId },
                cacheId = recs.firstNotNullOfOrNull { it.cacheId },
                taskId = recs.firstNotNullOfOrNull { it.taskId },
                latestAt = recs.maxOfOrNull { it.createdAt } ?: 0L
            )
        }
    }

    /**
     * Exact port of `mgtComputeLineage(startKey, nodes, edges)`:
     * - Upwards: transitively follow all edges except `drew`.
     * - Downwards: follow all edges except when hitting a `version` node (continues spine only).
     * - Steer nodes include their direct `steer` targets.
     * - `drew` edges get 1-step highlight off the highlighted node set.
     */
    fun mgtComputeLineage(
        startKey: String,
        nodeKinds: Map<String, String>, // id -> "version" | "prompt" | "steer"
        edges: List<TreeEdge>,
        promptsBySteerText: Map<String, List<PromptRecord>> = emptyMap()
    ): LineageResult {
        val causes = HashMap<String, MutableList<TreeEdge>>()
        val effects = HashMap<String, MutableList<TreeEdge>>()
        for (e in edges) {
            causes.getOrPut(e.b) { mutableListOf() }.add(e)
            effects.getOrPut(e.a) { mutableListOf() }.add(e)
        }

        val seeds = LinkedHashSet<String>()
        if (startKey.startsWith("s:")) {
            if (nodeKinds.containsKey(startKey)) seeds += startKey
            for (e in edges) {
                if (e.kind == "steer" && e.a == startKey && nodeKinds.containsKey(e.b)) {
                    seeds += e.b
                }
            }
            if (seeds.size <= 1) {
                val text = startKey.removePrefix("s:")
                promptsBySteerText[text]?.forEach { p ->
                    if (!p.influenceInherited && nodeKinds.containsKey(p.id)) {
                        seeds += p.id
                    }
                }
            }
        } else if (nodeKinds.containsKey(startKey)) {
            seeds += startKey
        }

        // Upward BFS (exclude drew)
        val upSeen = LinkedHashSet(seeds)
        val upStack = ArrayDeque(seeds)
        while (upStack.isNotEmpty()) {
            val cur = upStack.removeLast()
            for (e in causes[cur].orEmpty()) {
                if (e.kind == "drew" || !nodeKinds.containsKey(e.a) || upSeen.contains(e.a)) continue
                upSeen += e.a
                upStack.addLast(e.a)
            }
        }

        // Downward BFS (version nodes continue spine only, unless it's a seed version)
        val downSeen = LinkedHashSet(seeds)
        val downStack = ArrayDeque(seeds)
        while (downStack.isNotEmpty()) {
            val cur = downStack.removeLast()
            val isVersion = nodeKinds[cur] == "version"
            val restrictToSpine = isVersion && !seeds.contains(cur)
            for (e in effects[cur].orEmpty()) {
                if (e.kind == "drew" || !nodeKinds.containsKey(e.b) || downSeen.contains(e.b)) continue
                if (restrictToSpine && e.kind != "spine") continue
                downSeen += e.b
                downStack.addLast(e.b)
            }
        }

        val highlightedNodes = LinkedHashSet<String>().apply {
            addAll(upSeen)
            addAll(downSeen)
        }

        val highlightedEdges = HashSet<Int>()
        edges.forEachIndexed { idx, e ->
            if (e.kind == "drew") {
                if (highlightedNodes.contains(e.a) && highlightedNodes.contains(e.b)) {
                    highlightedEdges += idx
                }
            } else if (highlightedNodes.contains(e.a) && highlightedNodes.contains(e.b)) {
                highlightedEdges += idx
            }
        }

        // Reveal 1-hop `drew` parents onto highlighted prompt nodes
        edges.forEachIndexed { idx, e ->
            if (e.kind == "drew" && highlightedNodes.contains(e.b) && nodeKinds.containsKey(e.a)) {
                highlightedNodes += e.a
                highlightedEdges += idx
            }
        }

        return LineageResult(highlightedNodes = highlightedNodes, highlightedEdges = highlightedEdges)
    }

    /**
     * Exact rolling 20-min Pipeline stats tracker (`windowStat` & `timingGapIsStale`).
     */
    fun computeRollingStats(
        promptDurations: List<Pair<Long, Long>>, // Pair(timestampMs, durationMs)
        imageDurations: List<Pair<Long, Long>>,
        nowMs: Long = System.currentTimeMillis()
    ): RollingTimingStats {
        val cutoff = nowMs - TIMING_WINDOW_MS
        val recentPrompts = promptDurations.filter { it.first >= cutoff }
        val recentImages = imageDurations.filter { it.first >= cutoff }
        val avgPrompt = if (recentPrompts.isNotEmpty()) recentPrompts.map { it.second }.average().toLong() else null
        val avgImage = if (recentImages.isNotEmpty()) recentImages.map { it.second }.average().toLong() else null

        val lastActivityAt = maxOf(
            recentPrompts.maxOfOrNull { it.first } ?: 0L,
            recentImages.maxOfOrNull { it.first } ?: 0L
        )
        val expectedCadence = maxOf(avgPrompt ?: 0L, avgImage ?: 0L)
        val staleThreshold = maxOf(TIMING_GAP_STALE_FLOOR_MS, expectedCadence * TIMING_GAP_STALE_MULT)
        val gapIsStale = lastActivityAt > 0L && (nowMs - lastActivityAt) > staleThreshold

        return RollingTimingStats(
            avgPromptMs = avgPrompt,
            avgImageMs = avgImage,
            promptSampleCount = recentPrompts.size,
            imageSampleCount = recentImages.size,
            gapIsStale = gapIsStale
        )
    }
}
