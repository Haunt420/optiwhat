package com.example.domain.engine

import com.example.domain.model.FeedTile
import com.example.domain.model.KeepOnVersionChangeMode
import com.example.domain.model.OptiHauntParams
import com.example.domain.model.PromptOrigin
import com.example.domain.model.PromptRecord
import com.example.domain.model.QueueClearPlan
import com.example.domain.model.SessionDataSnapshot
import com.example.domain.model.SpinOffPlan
import com.example.domain.model.StaleBridgeMode
import com.example.domain.model.effectiveUsed
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * Exact port of OptiHaunt's random selection, weighted exploitation vs exploration,
 * stale recency decay, bridging heuristics, queue clear plan, and spin-off slicing.
 */
object PromptEvolutionEngine {

    fun isDrawablePrompt(
        p: PromptRecord,
        instVersion: Int,
        freshPromptsOnly: Boolean
    ): Boolean {
        return !p.stale && p.ver == instVersion && (!freshPromptsOnly || p.effectiveUsed() == 0)
    }

    fun getUntestedPrompts(
        prompts: Collection<PromptRecord>,
        instVersion: Int
    ): List<PromptRecord> = prompts.filter { it.effectiveUsed() == 0 && !it.stale && it.ver == instVersion }

    fun recomputeScore(p: PromptRecord): PromptRecord =
        p.copy(score = if (p.used > 0) p.votes.toDouble() / p.used.toDouble() else 0.0)

    /**
     * Exact linear score-weighted random pick (`weightedPickByScore`).
     */
    fun weightedPickByScore(
        arr: List<PromptRecord>,
        random: Random = Random.Default
    ): PromptRecord? {
        if (arr.isEmpty()) return null
        val weights = arr.map { max(0.0, it.score) }
        val sum = weights.sum()
        if (sum <= 0.0) return arr[random.nextInt(arr.size)]
        val r = random.nextDouble() * sum
        var cumulative = 0.0
        for (i in arr.indices) {
            cumulative += weights[i]
            if (r <= cumulative) return arr[i]
        }
        return arr.last()
    }

    /**
     * Quadratic score bias (`pickBestWeighted`: (score + 0.05)^2).
     */
    fun pickBestWeighted(
        arr: List<PromptRecord>,
        random: Random = Random.Default
    ): PromptRecord? {
        if (arr.isEmpty()) return null
        val weights = arr.map { (max(0.0, it.score) + 0.05).pow(2.0) }
        val sum = weights.sum()
        if (sum <= 0.0) return arr[random.nextInt(arr.size)]
        val r = random.nextDouble() * sum
        var cumulative = 0.0
        for (i in arr.indices) {
            cumulative += weights[i]
            if (r <= cumulative) return arr[i]
        }
        return arr.last()
    }

    /**
     * Exact `staleWeight(p)`: score * (STALE_RECENCY_DECAY ^ age) * (1 + ln(1 + votes)).
     */
    fun staleWeight(
        p: PromptRecord,
        instVersion: Int,
        staleRecencyDecay: Double
    ): Double {
        val age = max(0, instVersion - p.ver)
        val recency = staleRecencyDecay.pow(age.toDouble())
        val confidence = 1.0 + ln1p(max(0, p.votes).toDouble())
        return max(0.0, p.score) * recency * confidence
    }

    fun weightedPickStale(
        arr: List<PromptRecord>,
        instVersion: Int,
        staleRecencyDecay: Double,
        random: Random = Random.Default
    ): PromptRecord? {
        if (arr.isEmpty()) return null
        val weights = arr.map { staleWeight(it, instVersion, staleRecencyDecay) }
        val sum = weights.sum()
        if (sum <= 0.0) return arr[random.nextInt(arr.size)]
        val r = random.nextDouble() * sum
        var cumulative = 0.0
        for (i in arr.indices) {
            cumulative += weights[i]
            if (r <= cumulative) return arr[i]
        }
        return arr.last()
    }

    /**
     * Exact port of `choosePromptForTask()`:
     * 1. Cooldown (`now >= readyAt`) & non-focused check.
     * 2. Manual queue-jump (`origin == manual && effUsed == 0`).
     * 3. Steered queue-jump (`prioritizeSteered && p.influenced && claimed == 0`).
     * 4. Exploitation `(1 - EXPLORATION_RATE)` over top-12 scored unclaimed tested prompts.
     * 5. Exploration random pick over untested zero-claim prompts.
     * 6. Fallback quadratic weighted pick over unclaimed (or all available).
     */
    fun choosePromptForTask(
        orderedPrompts: List<PromptRecord>,
        instVersion: Int,
        freshPromptsOnly: Boolean,
        prioritizeSteered: Boolean,
        focusedPromptId: String?,
        params: OptiHauntParams,
        nowMs: Long = System.currentTimeMillis(),
        random: Random = Random.Default
    ): PromptRecord? {
        val drawable = orderedPrompts.filter { isDrawablePrompt(it, instVersion, freshPromptsOnly) }
        var available = drawable.filter { nowMs >= it.readyAt && it.id != focusedPromptId }
        if (available.isEmpty()) return null

        val manual = available.filter { it.origin == PromptOrigin.MANUAL.key && it.effectiveUsed() == 0 }
        if (manual.isNotEmpty()) {
            available = manual
        } else if (prioritizeSteered) {
            val steered = available.filter { it.influenced && it.claimed == 0 }
            if (steered.isNotEmpty()) available = steered
        }

        val scoredAvailable = available.filter { it.score > 0.0 && it.used > 0 && it.claimed == 0 }
        val untestedZeroClaim = available.filter { it.effectiveUsed() == 0 }

        if (scoredAvailable.isNotEmpty() && random.nextDouble() < (1.0 - params.explorationRate)) {
            val topPool = scoredAvailable.sortedByDescending { it.score }.take(12)
            val pick = weightedPickByScore(topPool, random) ?: topPool.firstOrNull()
            if (pick != null) return pick
        }

        if (untestedZeroClaim.isNotEmpty()) {
            return untestedZeroClaim[random.nextInt(untestedZeroClaim.size)]
        }

        val unclaimed = available.filter { it.claimed == 0 }
        return pickBestWeighted(if (unclaimed.isNotEmpty()) unclaimed else available, random)
    }

    fun hasCurrentPoolWarmOrCooling(
        orderedPrompts: List<PromptRecord>,
        instVersion: Int,
        freshPromptsOnly: Boolean
    ): Boolean = orderedPrompts.any { isDrawablePrompt(it, instVersion, freshPromptsOnly) }

    fun isBridgeActive(
        staleBridgeMode: Int,
        freshBatchVersion: Int,
        instVersion: Int,
        orderedPrompts: List<PromptRecord>
    ): Boolean {
        return when (staleBridgeMode) {
            StaleBridgeMode.OFF.code -> false
            StaleBridgeMode.UNTIL_BATCH.code -> freshBatchVersion != instVersion
            StaleBridgeMode.UNTIL_UPVOTE.code -> {
                val hasCurrentUpvote = orderedPrompts.any {
                    !it.stale && it.ver == instVersion && it.votes > 0
                }
                !hasCurrentUpvote
            }
            else -> false
        }
    }

    fun chooseBridgePrompt(
        orderedPrompts: List<PromptRecord>,
        instVersion: Int,
        staleRecencyDecay: Double,
        focusedPromptId: String?,
        random: Random = Random.Default
    ): PromptRecord? {
        val staleScored = orderedPrompts.filter {
            it.stale && it.votes > 0 && it.score > 0.0 && it.claimed == 0 && it.id != focusedPromptId
        }
        val pool = if (staleScored.isNotEmpty()) staleScored else orderedPrompts.filter {
            it.stale && it.votes > 0 && it.score > 0.0 && it.id != focusedPromptId
        }
        if (pool.isNotEmpty()) {
            return weightedPickStale(pool, instVersion, staleRecencyDecay, random)
        }
        // Fallback to any stale tested prompt if no scored stale prompts exist yet
        val anyStale = orderedPrompts.filter { it.stale && it.claimed == 0 && it.id != focusedPromptId }
        return if (anyStale.isNotEmpty()) anyStale[random.nextInt(anyStale.size)] else null
    }

    fun promptSpared(p: PromptRecord, keepSteered: Boolean, keepManual: Boolean): Boolean =
        (keepSteered && p.influenced) || (keepManual && p.origin == PromptOrigin.MANUAL.key)

    fun keepPromptOnVersionChange(p: PromptRecord, mode: Int): Boolean {
        if (p.effectiveUsed() != 0) return false
        return when (mode) {
            KeepOnVersionChangeMode.ALL_UNUSED.code -> true
            KeepOnVersionChangeMode.YOURS_ONLY.code -> promptSpared(p, keepSteered = true, keepManual = true)
            else -> false
        }
    }

    fun computeQueueClearPlan(prompts: List<PromptRecord>, instVersion: Int): QueueClearPlan {
        val untested = getUntestedPrompts(prompts, instVersion)
        val sparedSteered = untested.count { it.influenced }
        val sparedManual = untested.count { it.origin == PromptOrigin.MANUAL.key && !it.influenced }
        val allIds = untested.map { it.id }.toSet()
        val nonSparedIds = untested.filterNot {
            promptSpared(it, keepSteered = true, keepManual = true)
        }.map { it.id }.toSet()

        return QueueClearPlan(
            totalRemovable = allIds.size,
            removableAfterSpared = nonSparedIds.size,
            sparedSteeredCount = sparedSteered,
            sparedManualCount = sparedManual,
            targetIdsAll = allIds,
            targetIdsKeepingYours = nonSparedIds
        )
    }

    fun computeSpinOffPlan(
        prompts: Map<String, PromptRecord>,
        feedTiles: List<FeedTile>,
        keepN: Int
    ): SpinOffPlan {
        val vers = prompts.values.map { it.ver }.distinct().sorted()
        val m = vers.size
        val keep = if (m == 0) 0 else max(1, min(keepN, m))
        val cutoff = if (m == 0) null else vers[m - keep]

        val upvotedTiles = feedTiles.filter { it.upvoted }
        val keptUpvoted = if (cutoff == null) 0 else upvotedTiles.count { tile ->
            val p = prompts[tile.promptId]
            p != null && p.ver >= cutoff
        }
        val keptPrompts = if (cutoff == null) 0 else prompts.values.count { it.ver >= cutoff }

        return SpinOffPlan(
            totalVersions = m,
            keepCount = keep,
            cutoffVersion = cutoff,
            versions = vers,
            keptUpvoted = keptUpvoted,
            totalUpvoted = upvotedTiles.size,
            keptPrompts = keptPrompts,
            totalPrompts = prompts.size
        )
    }

    /**
     * Exact session spin-off trimming: keeps last `keepN` active prompt versions,
     * preserving compatible prompts, upvoted tiles, history, why notes, and marks.
     */
    fun trimSessionData(snapshot: SessionDataSnapshot, keepN: Int): SessionDataSnapshot {
        val plan = computeSpinOffPlan(snapshot.prompts, snapshot.feedTiles, keepN)
        val cutoff = plan.cutoffVersion ?: return snapshot

        val keptPrompts = snapshot.prompts.filterValues { it.ver >= cutoff }
        val keptOrder = snapshot.order.filter { keptPrompts.containsKey(it) }
        val keptHistory = snapshot.instHistory.filterKeys { it >= cutoff }
        val keptWhy = snapshot.instWhy.filterKeys { it >= cutoff }
        val keptInfluences = snapshot.instInfluences.filterKeys { it >= cutoff }
        val keptParents = snapshot.instParents.filterKeys { it >= cutoff }
            .mapValues { (_, parents) -> parents.filter { it >= cutoff } }
        val keptTiles = snapshot.feedTiles.filter { tile ->
            keptPrompts.containsKey(tile.promptId) && tile.ver >= cutoff
        }

        return snapshot.copy(
            sessionName = "${snapshot.sessionName} (Spin-off)",
            prompts = keptPrompts,
            order = keptOrder,
            instHistory = keptHistory,
            instWhy = keptWhy,
            instInfluences = keptInfluences,
            instParents = keptParents,
            feedTiles = keptTiles,
            influenceQueue = emptyList(),
            freshBatchVersion = if (snapshot.freshBatchVersion >= cutoff) snapshot.freshBatchVersion else 0
        )
    }
}
