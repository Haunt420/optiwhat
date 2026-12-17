package com.example.ui.viewmodel

import androidx.compose.ui.geometry.Offset
import com.example.domain.engine.InfSugMode
import com.example.domain.model.CreativityLevel
import com.example.domain.model.FeedTile
import com.example.domain.model.ImageResolution
import com.example.domain.model.InfluenceMarkRecord
import com.example.domain.model.KeepOnVersionChangeMode
import com.example.domain.model.OptiHauntParams
import com.example.domain.model.PromptRecord
import com.example.domain.model.RollingTimingStats
import com.example.domain.model.SessionDataSnapshot
import com.example.domain.model.StaleBridgeMode
import com.example.domain.model.StyleSelectionState
import com.example.domain.model.WorkerSlotStatus

enum class CacheTab { RECENT, DEEP_ARCHIVE }
enum class PickedTab { UPVOTED, MARKED }
enum class PickedSortMode(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    MOST_UPVOTED("Most upvoted"),
    BY_VERSION("By version")
}

sealed interface StudioModal {
    data object None : StudioModal
    data object PromptsManager : StudioModal
    data object StyleStudio : StudioModal
    data class SavedGallery(val folderId: String? = null) : StudioModal
    data class ImageCache(val tab: CacheTab = CacheTab.RECENT) : StudioModal
    data class PickedBrowser(val tab: PickedTab = PickedTab.UPVOTED) : StudioModal
    data class PromptTree(
        val focusVersion: Int? = null,
        val focusPromptId: String? = null
    ) : StudioModal
    data object InfluencesPanel : StudioModal
    data object SessionManager : StudioModal
    data object SpinOffModal : StudioModal
    data object SettingsModal : StudioModal
    data object HelpModal : StudioModal
    data object DebugLogs : StudioModal
    data class Lightbox(val tiles: List<FeedTile>, val index: Int) : StudioModal
    data class SaveToFolderPicker(val tile: FeedTile) : StudioModal
    data object ClearQueueConfirm : StudioModal
}

data class StudioToastState(
    val id: Long,
    val message: String,
    val undoLabel: String? = null,
    val isError: Boolean = false
)

data class AiHelpUiState(
    val isStreaming: Boolean = false,
    val mode: InfSugMode = InfSugMode.KEEP,
    val userNote: String = "",
    val rawReply: String = "",
    val parsedSuggestion: String = "",
    val looksCutOff: Boolean = false,
    val closedCleanly: Boolean = false,
    val error: String? = null
)

data class TreeUiState(
    val wholeSessionMode: Boolean = false,
    val isolateMode: Boolean = false,
    val zoomPercent: Int = 100,
    val focusVersion: Int = 1,
    val focusPromptId: String? = null,
    val pinnedLineageKey: String? = null
)

data class FlySavedEvent(
    val token: Long,
    val startOffset: Offset,
    val imagePath: String
)

data class OptiHauntUiState(
    val params: OptiHauntParams = OptiHauntParams(),
    val started: Boolean = false,
    val running: Boolean = false,
    val pausedPrompts: Boolean = false,
    val pausedImages: Boolean = false,
    val instVersion: Int = 0,
    val freshBatchVersion: Int = 0,
    val currentInstruction: String = "",
    val draftInstruction: String = "",
    val pendingWhy: String = "",
    val instHistory: Map<Int, String> = emptyMap(),
    val instWhy: Map<Int, String> = emptyMap(),
    val instInfluences: Map<Int, List<InfluenceMarkRecord>> = emptyMap(),
    val pendingMarks: List<InfluenceMarkRecord> = emptyList(),
    val instParents: Map<Int, List<Int>> = emptyMap(),
    val prompts: Map<String, PromptRecord> = emptyMap(),
    val order: List<String> = emptyList(),
    val focusedPromptId: String? = null,
    val nowTickMs: Long = System.currentTimeMillis(),
    val influenceQueue: List<String> = emptyList(),
    val steerHistory: List<String> = emptyList(),
    val activeTextGenSteer: String? = null,
    val duplicateSteerFlashToken: Long = 0L,
    val batchRule: String = "",
    val activeRolledBatchRule: String = "",
    val promptPrefix: String = "",
    val promptSuffix: String = "",
    val negativePrompt: String = "",
    val creativity: CreativityLevel = CreativityLevel.FAITHFUL,
    val allowPromptMixing: Boolean = false,
    val promoteUpvoted: Boolean = false,
    val freshPromptsOnly: Boolean = false,
    val prioritizeSteered: Boolean = true,
    val staleBridgeMode: StaleBridgeMode = StaleBridgeMode.UNTIL_BATCH,
    val keepOnVersionChangeMode: KeepOnVersionChangeMode = KeepOnVersionChangeMode.YOURS_ONLY,
    val resolution: ImageResolution = ImageResolution.SQUARE,
    val guidanceScale: Int = 7,
    val numPromptBatchesGenerated: Int = 0,
    val styleState: StyleSelectionState = StyleSelectionState(),
    val feedTiles: List<FeedTile> = emptyList(),
    val workerSlots: List<WorkerSlotStatus> = (0 until OptiHauntParams().parallel).map { WorkerSlotStatus(it) },
    val isWritingPrompts: Boolean = false,
    val rollingStats: RollingTimingStats = RollingTimingStats(null, null, 0, 0, false),
    val leadPausedDueToCap: Boolean = false,
    val seenTileIds: Set<String> = emptySet(),
    val feedScrolledDown: Boolean = false,
    val showPromptPeekAlways: Boolean = false,
    val tileColumnsCompact: Int = 2,
    val tileColumnsExpanded: Int = 4,
    val composerExpanded: Boolean = true,
    val queueDrawerOpen: Boolean = false,
    val activeModal: StudioModal = StudioModal.None,
    val recoverySnapshot: SessionDataSnapshot? = null,
    val recoveryDismissed: Boolean = false,
    val toast: StudioToastState? = null,
    val aiHelp: AiHelpUiState = AiHelpUiState(),
    val treeUi: TreeUiState = TreeUiState(),
    val pickedTab: PickedTab = PickedTab.UPVOTED,
    val showAntiInMarked: Boolean = false,
    val pickedSortMode: PickedSortMode = PickedSortMode.NEWEST,
    val pickedSelectedKeys: Set<String> = emptySet(),
    val flySavedEvent: FlySavedEvent? = null,
    val savedBadgeWiggleToken: Long = 0L,
    val lastSessionName: String = "Autosave",
    val autosavedAtMs: Long = 0L
) {
    val hasDraftChanges: Boolean
        get() = started && draftInstruction.trim() != currentInstruction.trim()

    val untestedCurrentCount: Int
        get() = prompts.values.count { !it.stale && it.ver == instVersion && it.used == 0 && it.claimed == 0 }

    val activeBusyWorkers: Int
        get() = workerSlots.count { it.busy }

    val unseenFinishedCount: Int
        get() = feedTiles.count { !it.isLoading && it.failedMessage == null && !seenTileIds.contains(it.taskId) }

    val totalPendingMarksCount: Int
        get() = pendingMarks.size
}
