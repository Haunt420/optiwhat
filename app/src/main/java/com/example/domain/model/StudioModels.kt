package com.example.domain.model

import com.squareup.moshi.JsonClass

/**
 * Exact tunable studio constants from perchance.org/optihaunt.
 */
@JsonClass(generateAdapter = true)
data class OptiHauntParams(
    val maxQueue: Int = 32,
    val parallel: Int = 5,
    val untMinStock: Int = 20,
    val genPromptsBatch: Int = 6,
    val leadCap: Int = 30,
    val explorationRate: Double = 0.50,
    val promptWaitMs: Long = 10_000L,
    val staleRecencyDecay: Double = 0.7,
    val minPromptsReady: Int = 6,
    val freshRetryMs: Long = 5_000L,
    val blurBufferMs: Long = 3_000L,
    val cacheTtlHours: Int = 72,
    val cacheMaxCount: Int = 500,
    val archivePinnedInsteadOfTrim: Boolean = true,
    val deepArchiveTtlDays: Int = 91,
    val deepArchiveMaxCount: Int = 5000,
    val deepArchiveSizePct: Int = 50
)

enum class ImageResolution(
    val key: String,
    val label: String,
    val dimensions: String,
    val aspectRatio: Float
) {
    SQUARE("square", "Square", "768x768", 1f),
    TURBO("turbo", "Turbo", "512x512", 1f),
    PORTRAIT("portrait", "Portrait", "512x768", 2f / 3f),
    LANDSCAPE("landscape", "Landscape", "768x512", 3f / 2f);

    companion object {
        fun fromKey(key: String?): ImageResolution =
            entries.firstOrNull { it.key == key } ?: SQUARE
    }
}

enum class CreativityLevel(val code: Int, val label: String, val subtitle: String) {
    FAITHFUL(0, "Faithful", "Strict literal match to your instruction"),
    BALANCED(1, "Balanced", "Keeps core subject intact, varies styling & mood"),
    CREATIVE(2, "Creative", "Uses instruction as a creative springboard");

    companion object {
        fun fromCode(code: Int): CreativityLevel = entries.firstOrNull { it.code == code } ?: FAITHFUL
    }
}

enum class StaleBridgeMode(val code: Int, val label: String) {
    OFF(0, "Off"),
    UNTIL_BATCH(1, "Until 1st batch"),
    UNTIL_UPVOTE(2, "Until upvote");

    companion object {
        fun fromCode(code: Int): StaleBridgeMode = entries.firstOrNull { it.code == code } ?: UNTIL_BATCH
    }
}

enum class KeepOnVersionChangeMode(val code: Int, val label: String) {
    OFF(0, "Off"),
    ALL_UNUSED(1, "Keep all unused"),
    YOURS_ONLY(2, "Keep yours (🧲 + ✏️)");

    companion object {
        fun fromCode(code: Int): KeepOnVersionChangeMode =
            entries.firstOrNull { it.code == code } ?: YOURS_ONLY
    }
}

enum class PromptOrigin(val key: String) {
    AI("ai"),
    MANUAL("manual"),
    SEED("seed");

    companion object {
        fun fromKey(key: String?): PromptOrigin = entries.firstOrNull { it.key == key } ?: AI
    }
}

@JsonClass(generateAdapter = true)
data class PromptRecord(
    val id: String,
    val text: String,
    val ver: Int,
    val used: Int = 0,
    val votes: Int = 0,
    val score: Double = 0.0,
    val stale: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val readyAt: Long = createdAt + 10_000L,
    val origin: String = PromptOrigin.AI.key,
    val batchId: String? = null,
    val promotedFromId: String? = null,
    val drewFrom: List<String> = emptyList(),
    val influenced: Boolean = false,
    val influenceText: String? = null,
    val influenceInherited: Boolean = false,
    val claimed: Int = 0
)

fun PromptRecord.effectiveUsed(): Int = used + claimed

@JsonClass(generateAdapter = true)
data class InfluenceMarkRecord(
    val taskId: String? = null,
    val cacheId: String? = null,
    val promptId: String? = null,
    val text: String = "",
    val anti: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val ver: Int? = null
)

@JsonClass(generateAdapter = true)
data class FeedTile(
    val taskId: String,
    val cacheId: String? = null,
    val promptId: String,
    val resolvedPrompt: String,
    val promptTemplate: String,
    val negativePrompt: String = "",
    val seed: Long = -1L,
    val resolutionKey: String = ImageResolution.SQUARE.key,
    val ver: Int,
    val styleLabel: String? = null,
    val mediumLabel: String? = null,
    val imagePath: String? = null,
    val upvoted: Boolean = false,
    val voteCount: Int = 0,
    val starred: Boolean = false,
    val pinned: Boolean = false,
    val influenced: Boolean = false,
    val influenceText: String? = null,
    val manualOrigin: Boolean = false,
    val markState: Int = 0, // 0 = none, 1 = 🔖 keeper, -1 = 🚫 anti-influence
    val isLoading: Boolean = true,
    val failedMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

@JsonClass(generateAdapter = true)
data class WorkerSlotStatus(
    val slotIndex: Int,
    val busy: Boolean = false,
    val promptId: String? = null,
    val promptSnippet: String = "",
    val startedAt: Long = 0L,
    val ver: Int = 0,
    val isSteered: Boolean = false,
    val isManual: Boolean = false
)

@JsonClass(generateAdapter = true)
data class SessionDataSnapshot(
    val sessionName: String = "Autosave",
    val instVersion: Int = 0,
    val freshBatchVersion: Int = 0,
    val currentInstruction: String = "",
    val pendingDraft: String = "",
    val pendingWhy: String = "",
    val instHistory: Map<Int, String> = emptyMap(),
    val instWhy: Map<Int, String> = emptyMap(),
    val instInfluences: Map<Int, List<InfluenceMarkRecord>> = emptyMap(),
    val pendingMarks: List<InfluenceMarkRecord> = emptyList(),
    val instParents: Map<Int, List<Int>> = emptyMap(),
    val prompts: Map<String, PromptRecord> = emptyMap(),
    val order: List<String> = emptyList(),
    val influenceQueue: List<String> = emptyList(),
    val steerHistory: List<String> = emptyList(),
    val batchRule: String = "",
    val promptPrefix: String = "",
    val promptSuffix: String = "",
    val negativePrompt: String = "",
    val creativity: Int = CreativityLevel.FAITHFUL.code,
    val allowPromptMixing: Boolean = false,
    val promoteUpvoted: Boolean = false,
    val freshPromptsOnly: Boolean = false,
    val prioritizeSteered: Boolean = true,
    val staleBridgeMode: Int = StaleBridgeMode.UNTIL_BATCH.code,
    val keepOnVersionChangeMode: Int = KeepOnVersionChangeMode.YOURS_ONLY.code,
    val resolutionKey: String = ImageResolution.SQUARE.key,
    val guidanceScale: Int = 7,
    val numPromptBatchesGenerated: Int = 0,
    val styleState: StyleSelectionState = StyleSelectionState(),
    val feedTiles: List<FeedTile> = emptyList()
)

data class QueueClearPlan(
    val totalRemovable: Int,
    val removableAfterSpared: Int,
    val sparedSteeredCount: Int,
    val sparedManualCount: Int,
    val targetIdsAll: Set<String>,
    val targetIdsKeepingYours: Set<String>
)

data class SpinOffPlan(
    val totalVersions: Int,
    val keepCount: Int,
    val cutoffVersion: Int?,
    val versions: List<Int>,
    val keptUpvoted: Int,
    val totalUpvoted: Int,
    val keptPrompts: Int,
    val totalPrompts: Int
)

data class DiffWordToken(
    val raw: String,
    val key: String,
    val gap: String
)

enum class DiffOpKind { EQ, INS, DEL }

data class DiffSegment(
    val kind: DiffOpKind,
    val text: String,
    val gap: String
)

data class RollingTimingStats(
    val avgPromptMs: Long?,
    val avgImageMs: Long?,
    val promptSampleCount: Int,
    val imageSampleCount: Int,
    val gapIsStale: Boolean
)
