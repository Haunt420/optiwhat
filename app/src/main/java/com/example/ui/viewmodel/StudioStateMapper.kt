package com.example.ui.viewmodel

import com.example.domain.engine.CurlyEvaluator
import com.example.domain.engine.PromptEvolutionEngine
import com.example.domain.engine.StyleCatalog
import com.example.domain.model.FeedTile
import com.example.domain.model.PromptOrigin
import com.example.domain.model.PromptRecord
import com.example.domain.model.SessionDataSnapshot
import java.util.UUID

sealed interface PendingUndoAction {
    data class RestorePrompt(val prompt: PromptRecord, val index: Int) : PendingUndoAction
    data class RestoreDraft(val previousDraft: String) : PendingUndoAction
}

/**
 * Pure snapshot mappers and prompt queue helpers to keep OptiHauntViewModel lean and well under 500 lines.
 */
object StudioStateMapper {

    fun nextId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(10)}"

    fun toSnapshot(state: OptiHauntUiState, sessionName: String = state.lastSessionName): SessionDataSnapshot {
        // Re-queue active unresolved steer if a prompt batch is in flight
        val restoredQueue = if (!state.activeTextGenSteer.isNullOrBlank()) {
            listOf(state.activeTextGenSteer) + state.influenceQueue
        } else {
            state.influenceQueue
        }
        val cleanPrompts = state.prompts.mapValues { (_, p) -> p.copy(claimed = 0) }
        val cleanTiles = state.feedTiles.filter { !it.isLoading && it.failedMessage == null }
        return SessionDataSnapshot(
            sessionName = sessionName,
            instVersion = state.instVersion,
            freshBatchVersion = state.freshBatchVersion,
            currentInstruction = state.currentInstruction,
            pendingDraft = state.draftInstruction,
            pendingWhy = state.pendingWhy,
            instHistory = state.instHistory,
            instWhy = state.instWhy,
            instInfluences = state.instInfluences,
            pendingMarks = state.pendingMarks,
            instParents = state.instParents,
            prompts = cleanPrompts,
            order = state.order.filter { cleanPrompts.containsKey(it) },
            influenceQueue = restoredQueue,
            steerHistory = state.steerHistory,
            batchRule = state.batchRule,
            promptPrefix = state.promptPrefix,
            promptSuffix = state.promptSuffix,
            negativePrompt = state.negativePrompt,
            creativity = state.creativity.code,
            allowPromptMixing = state.allowPromptMixing,
            promoteUpvoted = state.promoteUpvoted,
            freshPromptsOnly = state.freshPromptsOnly,
            prioritizeSteered = state.prioritizeSteered,
            staleBridgeMode = state.staleBridgeMode.code,
            keepOnVersionChangeMode = state.keepOnVersionChangeMode.code,
            resolutionKey = state.resolution.key,
            guidanceScale = state.guidanceScale,
            numPromptBatchesGenerated = state.numPromptBatchesGenerated,
            styleState = state.styleState,
            feedTiles = cleanTiles
        )
    }

    fun fromSnapshot(snap: SessionDataSnapshot, base: OptiHauntUiState): OptiHauntUiState {
        val started = snap.instVersion > 0 && snap.currentInstruction.isNotBlank()
        val now = System.currentTimeMillis()
        val fixedPrompts = snap.prompts.mapValues { (_, p) ->
            p.copy(claimed = 0, readyAt = minOf(p.readyAt, now))
        }
        return base.copy(
            started = started,
            running = false, // Always load paused so user reviews state first
            pausedPrompts = false,
            pausedImages = false,
            instVersion = snap.instVersion,
            freshBatchVersion = snap.freshBatchVersion,
            currentInstruction = snap.currentInstruction,
            draftInstruction = snap.pendingDraft.ifBlank { snap.currentInstruction },
            pendingWhy = snap.pendingWhy,
            instHistory = snap.instHistory,
            instWhy = snap.instWhy,
            instInfluences = snap.instInfluences,
            pendingMarks = snap.pendingMarks,
            instParents = snap.instParents,
            prompts = fixedPrompts,
            order = snap.order.filter { fixedPrompts.containsKey(it) },
            influenceQueue = snap.influenceQueue,
            steerHistory = snap.steerHistory,
            activeTextGenSteer = null,
            batchRule = snap.batchRule,
            promptPrefix = snap.promptPrefix,
            promptSuffix = snap.promptSuffix,
            negativePrompt = snap.negativePrompt,
            creativity = com.example.domain.model.CreativityLevel.fromCode(snap.creativity),
            allowPromptMixing = snap.allowPromptMixing,
            promoteUpvoted = snap.promoteUpvoted,
            freshPromptsOnly = snap.freshPromptsOnly,
            prioritizeSteered = snap.prioritizeSteered,
            staleBridgeMode = com.example.domain.model.StaleBridgeMode.fromCode(snap.staleBridgeMode),
            keepOnVersionChangeMode = com.example.domain.model.KeepOnVersionChangeMode.fromCode(snap.keepOnVersionChangeMode),
            resolution = com.example.domain.model.ImageResolution.fromKey(snap.resolutionKey),
            guidanceScale = snap.guidanceScale,
            numPromptBatchesGenerated = snap.numPromptBatchesGenerated,
            styleState = snap.styleState,
            feedTiles = snap.feedTiles,
            seenTileIds = snap.feedTiles.map { it.taskId }.toSet(),
            lastSessionName = snap.sessionName,
            recoveryDismissed = true,
            treeUi = base.treeUi.copy(focusVersion = maxOf(1, snap.instVersion))
        )
    }

    fun composeDispatchPayload(
        prompt: PromptRecord,
        state: OptiHauntUiState
    ): Pair<String, com.example.domain.model.ResolvedStyleWrap> {
        val affixed = CurlyEvaluator.composeWithAffixes(
            rawPrompt = prompt.text,
            prefixRaw = state.promptPrefix,
            suffixRaw = state.promptSuffix
        )
        val wrapped = if (state.styleState.liveWrapEnabled) {
            StyleCatalog.applyStyleAndModifiers(
                rawPrompt = affixed,
                baseNegative = state.negativePrompt,
                styleState = state.styleState
            )
        } else {
            com.example.domain.model.ResolvedStyleWrap(
                positivePrompt = affixed,
                negativePrompt = state.negativePrompt,
                appliedStyleName = null,
                appliedMediumLabel = null
            )
        }
        return affixed to wrapped
    }

    fun applyInstructionVersionChange(
        state: OptiHauntUiState,
        nextText: String
    ): OptiHauntUiState {
        val clean = nextText.trim()
        val prevVer = state.instVersion
        val nextVer = prevVer + 1
        val history = state.instHistory.toMutableMap().apply { put(nextVer, clean) }
        val whyMap = state.instWhy.toMutableMap()
        if (state.pendingWhy.isNotBlank()) {
            whyMap[nextVer] = state.pendingWhy.trim()
        }
        val infMap = state.instInfluences.toMutableMap()
        if (state.pendingMarks.isNotEmpty()) {
            infMap[nextVer] = state.pendingMarks
        }
        val parentsMap = state.instParents.toMutableMap()
        val markSourceVers = state.pendingMarks.mapNotNull { m ->
            val fromTile = state.feedTiles.firstOrNull { it.taskId == m.taskId || it.cacheId == m.cacheId }?.ver
            m.ver ?: fromTile
        }
        val parentVers = (listOfNotNull(if (prevVer > 0) prevVer else null) + markSourceVers)
            .filter { it in 1 until nextVer }
            .distinct()
        if (parentVers.isNotEmpty()) parentsMap[nextVer] = parentVers

        val keepMode = state.keepOnVersionChangeMode.code
        val updatedPrompts = state.prompts.mapValues { (_, p) ->
            if (PromptEvolutionEngine.keepPromptOnVersionChange(p, keepMode)) {
                p.copy(ver = nextVer, stale = false, influenceInherited = p.influenced)
            } else {
                p.copy(stale = true)
            }
        }

        return state.copy(
            started = true,
            running = true,
            instVersion = nextVer,
            currentInstruction = clean,
            draftInstruction = clean,
            pendingWhy = "",
            pendingMarks = emptyList(),
            instHistory = history,
            instWhy = whyMap,
            instInfluences = infMap,
            instParents = parentsMap,
            prompts = updatedPrompts,
            treeUi = state.treeUi.copy(focusVersion = nextVer)
        )
    }

    fun appendNewPrompts(
        state: OptiHauntUiState,
        lines: List<String>,
        origin: PromptOrigin,
        verOverride: Int? = null,
        batchId: String? = null,
        promotedFromId: String? = null,
        drewFrom: List<String> = emptyList(),
        influenced: Boolean = false,
        influenceText: String? = null
    ): OptiHauntUiState {
        if (lines.isEmpty()) return state
        val now = System.currentTimeMillis()
        val targetVer = verOverride ?: maxOf(1, state.instVersion)
        val newMap = state.prompts.toMutableMap()
        val newOrder = state.order.toMutableList()

        val addedIds = mutableListOf<String>()
        val isManual = origin == PromptOrigin.MANUAL
        for (line in lines) {
            val id = nextId("p")
            newMap[id] = PromptRecord(
                id = id,
                text = line,
                ver = targetVer,
                used = 0,
                votes = 0,
                score = 0.0,
                stale = false,
                createdAt = now,
                readyAt = if (isManual) now else now + state.params.promptWaitMs,
                origin = origin.key,
                batchId = batchId,
                promotedFromId = promotedFromId,
                drewFrom = drewFrom,
                influenced = influenced,
                influenceText = influenceText,
                influenceInherited = false
            )
            addedIds += id
        }
        if (isManual) {
            newOrder.addAll(0, addedIds)
        } else {
            newOrder.addAll(addedIds)
        }

        // Enforce MAX_QUEUE cap by trimming oldest non-upvoted stale prompts first
        while (newOrder.size > 400) {
            val dropIdx = newOrder.indexOfFirst { id ->
                val p = newMap[id]
                p != null && p.stale && p.votes == 0 && p.claimed == 0
            }
            if (dropIdx >= 0) {
                val id = newOrder.removeAt(dropIdx)
                newMap.remove(id)
            } else break
        }

        return state.copy(prompts = newMap, order = newOrder)
    }
}
