package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.OptiHauntApp
import com.example.data.local.DeepArchiveEntity
import com.example.data.local.ImageCacheEntity
import com.example.data.local.SavedFolderEntity
import com.example.data.local.SavedItemEntity
import com.example.data.local.SessionSnapshotEntity
import com.example.data.perchance.VerificationChallengeState
import com.example.domain.engine.BrainstormPromptBuilder
import com.example.domain.engine.CurlyEvaluator
import com.example.domain.engine.DiffAndPickedEngine
import com.example.domain.engine.InfSugMode
import com.example.domain.engine.PromptEvolutionEngine
import com.example.domain.engine.StyleCatalog
import com.example.domain.model.CreativityLevel
import com.example.domain.model.FeedTile
import com.example.domain.model.ImageMedium
import com.example.domain.model.ImageResolution
import com.example.domain.model.InfluenceMarkRecord
import com.example.domain.model.KeepOnVersionChangeMode
import com.example.domain.model.PromptOrigin
import com.example.domain.model.StaleBridgeMode
import com.example.domain.model.WorkerSlotStatus
import com.example.util.AppDebugLogger
import com.example.util.DebugLogEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max

class OptiHauntViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as OptiHauntApp
    internal val repo = app.repository
    internal val bridge = app.perchanceBridge

    internal val _uiState = MutableStateFlow(OptiHauntUiState())
    val uiState: StateFlow<OptiHauntUiState> = _uiState.asStateFlow()

    val cacheItems: StateFlow<List<ImageCacheEntity>> = repo.cacheFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val deepArchiveItems: StateFlow<List<DeepArchiveEntity>> = repo.deepArchiveFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedFolders: StateFlow<List<SavedFolderEntity>> = repo.savedFoldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedItems: StateFlow<List<SavedItemEntity>> = repo.savedItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val namedSessions: StateFlow<List<SessionSnapshotEntity>> = repo.namedSessionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val verificationState: StateFlow<VerificationChallengeState> = bridge.verificationState
    val imageBridgeStatus: StateFlow<String> = bridge.imageStatus
    val debugLogs: StateFlow<List<DebugLogEntry>> = AppDebugLogger.logsFlow
    val hasSharedLogsAccess: StateFlow<Boolean> = AppDebugLogger.hasSharedAccessFlow
    val sharedLogsStatus: StateFlow<String> = AppDebugLogger.sharedSyncStatusFlow
    val lastExitForensics: StateFlow<String?> = AppDebugLogger.lastExitReportFlow

    private val promptTimingSamples = mutableListOf<Pair<Long, Long>>()
    private val imageTimingSamples = mutableListOf<Pair<Long, Long>>()

    private var brainstormJob: Job? = null
    private var aiHelpJob: Job? = null
    private var autosaveJob: Job? = null
    private var toastJob: Job? = null
    private var focusStartedAtMs: Long = 0L
    private var pendingUndo: PendingUndoAction? = null
    private var lastFreshRetryAtMs: Long = 0L
    private var lastBrainstormFailAtMs: Long = 0L
    private var lastImageFailToastAtMs: Long = 0L
    private var lastImageLaunchAtMs: Long = 0L
    private var hasWarmedImagePipeline: Boolean = false

    init {
        AppDebugLogger.liveDiagnosticsProvider = {
            val st = _uiState.value
            val busySlots = st.workerSlots.filter { it.busy }.joinToString { "#${it.slotIndex}:${it.promptId}" }
            "started=${st.started} running=${st.running} pausedP=${st.pausedPrompts} pausedI=${st.pausedImages} " +
                "ver=${st.instVersion} prompts=${st.prompts.size} ready=${st.untestedCurrentCount} " +
                "tiles=${st.feedTiles.size} warmed=$hasWarmedImagePipeline busy=[$busySlots] " +
                "modal=${st.activeModal.javaClass.simpleName} | ${bridge.diagnosticsSummary()}"
        }
        viewModelScope.launch {
            repo.ensureDefaultSavedFolder()
            val autosave = repo.autosaveFlow.first()
            if (autosave != null && autosave.currentInstruction.isNotBlank()) {
                _uiState.update { it.copy(recoverySnapshot = autosave) }
            }
        }
        viewModelScope.launch {
            repo.prefsStore.prefsFlow.collect { prefs ->
                _uiState.update {
                    it.copy(
                        params = prefs.params,
                        tileColumnsCompact = prefs.tileColumnsCompact,
                        tileColumnsExpanded = prefs.tileColumnsExpanded,
                        showPromptPeekAlways = prefs.showPromptPeekAlways,
                        aiHelp = it.aiHelp.copy(mode = prefs.infSugMode)
                    )
                }
            }
        }
        startTickAndSchedulerLoop()
    }

    fun attachBridgeHost(container: ViewGroup) = bridge.attachHostContainer(container)
    fun detachBridgeHost(container: ViewGroup) = bridge.detachHostContainer(container)
    fun dismissVerification() = bridge.dismissVerificationManually()
    fun openVerificationInspect() = bridge.openManualVerification()
    fun reloadVerificationBridge() = bridge.reloadVerificationFrames()

    fun syncDebugLogsToSharedDir(showToastOnResult: Boolean = false): Boolean {
        val ok = AppDebugLogger.refreshStorageAccessAndSync()
        if (showToastOnResult) {
            showToast(
                if (ok) "Synced logs to ${AppDebugLogger.TARGET_SHARED_LOGS_DIR}/"
                else "Grant All Files Access to save into ${AppDebugLogger.TARGET_SHARED_LOGS_DIR}/",
                isError = !ok
            )
        }
        return ok
    }

    fun clearDebugLogs() {
        AppDebugLogger.clearLogs()
        showToast("Debug log buffer cleared")
    }

    fun recordMemoryAndBridgeSnapshot(reason: String = "manual_snapshot") {
        AppDebugLogger.memSnapshot(reason)
        AppDebugLogger.i("Snapshot", AppDebugLogger.liveDiagnosticsProvider?.invoke().orEmpty())
        syncDebugLogsToSharedDir(showToastOnResult = false)
    }

    fun buildShareableDebugReport(): String = AppDebugLogger.buildShareableReport()

    fun exportDebugReportToUri(uri: Uri) {
        viewModelScope.launch {
            val bytes = AppDebugLogger.buildShareableReport().toByteArray(Charsets.UTF_8)
            repo.mediaStorage.exportBytesToUri(uri, bytes)
                .onSuccess { showToast("Saved debug log report") }
                .onFailure { showToast("Export failed: ${it.message}", isError = true) }
        }
    }

    private fun startTickAndSchedulerLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val now = System.currentTimeMillis()
                val stats = DiffAndPickedEngine.computeRollingStats(
                    promptTimingSamples,
                    imageTimingSamples,
                    now
                )
                _uiState.update { st ->
                    val unseen = st.feedTiles.count { !it.isLoading && it.failedMessage == null && !st.seenTileIds.contains(it.taskId) }
                    st.copy(
                        nowTickMs = now,
                        rollingStats = stats,
                        leadPausedDueToCap = unseen >= st.params.leadCap
                    )
                }
                stepScheduler(now)
            }
        }
    }

    private fun stepScheduler(now: Long) {
        val st = _uiState.value
        if (!st.started || !st.running) return

        // 1. Prompt Brainstorming check (with failure backoff so offline state doesn't spam retries every 1s)
        val minTarget = max(st.params.untMinStock, st.params.minPromptsReady + st.params.parallel)
        if (!st.pausedPrompts &&
            !st.isWritingPrompts &&
            st.untestedCurrentCount < minTarget &&
            (now - lastBrainstormFailAtMs) >= 6_000L
        ) {
            triggerBrainstormBatch()
        }

        // 2. Parallel Image Dispatch with cold-start 1-at-a-time warmup & stagger
        if (st.pausedImages || st.leadPausedDueToCap) return
        if (verificationState.value.active || bridge.isRendererCoolingDown()) return

        val busyCount = st.workerSlots.count { it.busy }
        val maxConcurrent = if (hasWarmedImagePipeline) st.params.parallel.coerceAtLeast(1) else 1
        if (busyCount >= maxConcurrent) return
        if (busyCount > 0 && (now - lastImageLaunchAtMs) < 1_200L) return

        val freeSlots = st.workerSlots.filter { !it.busy }
        if (freeSlots.isEmpty()) return

        val slot = freeSlots.first()
        val latest = _uiState.value
        if (!latest.running || latest.pausedImages || latest.leadPausedDueToCap) return
        val ordered = latest.order.mapNotNull { latest.prompts[it] }
        var picked = PromptEvolutionEngine.choosePromptForTask(
            orderedPrompts = ordered,
            instVersion = latest.instVersion,
            freshPromptsOnly = latest.freshPromptsOnly,
            prioritizeSteered = latest.prioritizeSteered,
            focusedPromptId = latest.focusedPromptId,
            params = latest.params,
            nowMs = now
        )

        if (picked == null) {
            val hasPool = PromptEvolutionEngine.hasCurrentPoolWarmOrCooling(
                orderedPrompts = ordered,
                instVersion = latest.instVersion,
                freshPromptsOnly = latest.freshPromptsOnly
            )
            if (!hasPool && PromptEvolutionEngine.isBridgeActive(
                    staleBridgeMode = latest.staleBridgeMode.code,
                    freshBatchVersion = latest.freshBatchVersion,
                    instVersion = latest.instVersion,
                    orderedPrompts = ordered
                )
            ) {
                picked = PromptEvolutionEngine.chooseBridgePrompt(
                    orderedPrompts = ordered,
                    instVersion = latest.instVersion,
                    staleRecencyDecay = latest.params.staleRecencyDecay,
                    focusedPromptId = latest.focusedPromptId
                )
            } else if (latest.freshPromptsOnly &&
                !latest.pausedPrompts &&
                !latest.isWritingPrompts &&
                (now - lastFreshRetryAtMs) > latest.params.freshRetryMs
            ) {
                lastFreshRetryAtMs = now
                triggerBrainstormBatch()
            }
        }

        if (picked != null) {
            lastImageLaunchAtMs = now
            launchImageWorker(slot.slotIndex, picked.id)
        }
    }

    private fun triggerBrainstormBatch() {
        if (brainstormJob?.isActive == true) return
        val snapshotState = _uiState.value
        val snapshotVersion = snapshotState.instVersion
        val instText = snapshotState.currentInstruction.trim()
        if (instText.isEmpty()) return

        val queueBeforeShift = snapshotState.influenceQueue
        val consumedSteer = queueBeforeShift.firstOrNull()
        val remainingQueue = if (consumedSteer != null) queueBeforeShift.drop(1) else queueBeforeShift

        val request = BrainstormPromptBuilder.buildBatchPrompt(
            instruction = instText,
            instVersion = snapshotVersion,
            allPrompts = snapshotState.order.mapNotNull { snapshotState.prompts[it] },
            creativityCode = snapshotState.creativity.code,
            allowPromptMixing = snapshotState.allowPromptMixing,
            promoteUpvoted = snapshotState.promoteUpvoted,
            numBatchesGenerated = snapshotState.numPromptBatchesGenerated,
            nextSteer = consumedSteer,
            batchRuleSource = snapshotState.batchRule,
            styleState = snapshotState.styleState,
            params = snapshotState.params
        )

        _uiState.update {
            it.copy(
                isWritingPrompts = true,
                influenceQueue = remainingQueue,
                activeTextGenSteer = consumedSteer,
                activeRolledBatchRule = request.rolledBatchRule
            )
        }
        AppDebugLogger.i("Brainstorm", "start batch v$snapshotVersion steer=${consumedSteer ?: "none"} instLen=${instText.length}")

        brainstormJob = viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            var shouldRestoreSteer = false
            try {
                val result = bridge.generateTextOnce(request.llmInstruction)
                val elapsed = System.currentTimeMillis() - startedAt

                result.onSuccess { raw ->
                    val parsed = CurlyEvaluator.parseAiPromptLines(raw)
                    if (parsed.isEmpty() || _uiState.value.instVersion != snapshotVersion) {
                        AppDebugLogger.w("Brainstorm", "empty or stale batch parsed=${parsed.size} elapsed=${elapsed}ms")
                        if (parsed.isEmpty() && _uiState.value.instVersion == snapshotVersion) {
                            lastBrainstormFailAtMs = System.currentTimeMillis()
                            showToast("AI returned no prompt lines; retrying shortly", isError = true)
                        }
                        shouldRestoreSteer = true
                    } else {
                        promptTimingSamples += System.currentTimeMillis() to elapsed
                        val batchId = StudioStateMapper.nextId("b")
                        AppDebugLogger.i("Brainstorm", "batch OK count=${parsed.size} elapsed=${elapsed}ms batchId=$batchId")
                        _uiState.update { st ->
                            val withPrompts = StudioStateMapper.appendNewPrompts(
                                state = st,
                                lines = parsed,
                                origin = PromptOrigin.AI,
                                verOverride = snapshotVersion,
                                batchId = batchId,
                                promotedFromId = request.promotedFromId,
                                drewFrom = request.drewFromIds,
                                influenced = consumedSteer != null,
                                influenceText = consumedSteer
                            )
                            withPrompts.copy(
                                isWritingPrompts = false,
                                activeTextGenSteer = null,
                                freshBatchVersion = snapshotVersion,
                                numPromptBatchesGenerated = st.numPromptBatchesGenerated + 1
                            )
                        }
                        scheduleAutosave()
                    }
                }.onFailure { err ->
                    AppDebugLogger.e("Brainstorm", "batch failed after ${elapsed}ms: ${err.message}", err)
                    lastBrainstormFailAtMs = System.currentTimeMillis()
                    shouldRestoreSteer = true
                    showToast("Prompt write failed: ${err.message ?: "error"}", isError = true)
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                shouldRestoreSteer = true
                throw ce
            } catch (t: Throwable) {
                AppDebugLogger.e("Brainstorm", "batch throwable: ${t.message}", t)
                lastBrainstormFailAtMs = System.currentTimeMillis()
                shouldRestoreSteer = true
                showToast("Prompt write failed: ${t.message ?: "error"}", isError = true)
            } finally {
                if (shouldRestoreSteer) {
                    _uiState.update { st ->
                        val restored = if (!consumedSteer.isNullOrBlank()) {
                            listOf(consumedSteer) + st.influenceQueue
                        } else st.influenceQueue
                        st.copy(
                            isWritingPrompts = false,
                            activeTextGenSteer = null,
                            influenceQueue = restored
                        )
                    }
                }
            }
        }
    }

    private fun launchImageWorker(slotIndex: Int, promptId: String) {
        val current = _uiState.value
        val prompt = current.prompts[promptId] ?: return
        val taskId = StudioStateMapper.nextId("t")
        val (_, wrapped) = StudioStateMapper.composeDispatchPayload(prompt, current)
        val resolution = current.resolution
        val guidance = current.guidanceScale
        val workerStartedAt = System.currentTimeMillis()

        val loadingTile = FeedTile(
            taskId = taskId,
            promptId = prompt.id,
            resolvedPrompt = wrapped.positivePrompt,
            promptTemplate = prompt.text,
            negativePrompt = wrapped.negativePrompt,
            resolutionKey = resolution.key,
            ver = prompt.ver,
            styleLabel = wrapped.appliedStyleName,
            mediumLabel = wrapped.appliedMediumLabel,
            influenced = prompt.influenced,
            influenceText = prompt.influenceText,
            manualOrigin = prompt.origin == PromptOrigin.MANUAL.key,
            isLoading = true,
            createdAt = workerStartedAt
        )

        _uiState.update { st ->
            val updatedPrompts = st.prompts.toMutableMap().apply {
                this[promptId] = prompt.copy(claimed = prompt.claimed + 1)
            }
            val updatedSlots = st.workerSlots.map { slot ->
                if (slot.slotIndex == slotIndex) {
                    WorkerSlotStatus(
                        slotIndex = slotIndex,
                        busy = true,
                        promptId = promptId,
                        promptSnippet = wrapped.positivePrompt.take(54),
                        startedAt = workerStartedAt,
                        ver = prompt.ver,
                        isSteered = prompt.influenced,
                        isManual = prompt.origin == PromptOrigin.MANUAL.key
                    )
                } else slot
            }
            st.copy(
                prompts = updatedPrompts,
                workerSlots = updatedSlots,
                feedTiles = listOf(loadingTile) + st.feedTiles
            )
        }

        AppDebugLogger.i(
            "Worker",
            "launch slot=$slotIndex task=$taskId prompt=$promptId res=${resolution.dimensions} warmed=$hasWarmedImagePipeline"
        )
        AppDebugLogger.memSnapshot("worker_launch_$slotIndex")

        viewModelScope.launch {
            try {
                val genResult = bridge.generateImage(
                    prompt = wrapped.positivePrompt,
                    negativePrompt = wrapped.negativePrompt,
                    resolution = resolution.dimensions,
                    guidanceScale = guidance,
                    seed = -1L
                )
                val completedAt = System.currentTimeMillis()

                genResult.onSuccess { imgRes ->
                    hasWarmedImagePipeline = true
                    imageTimingSamples += completedAt to (completedAt - workerStartedAt)
                    if (imageTimingSamples.size > 200) {
                        imageTimingSamples.removeAt(0)
                    }
                    val cachedEntity = repo.cacheGeneratedImage(
                        tile = loadingTile.copy(
                            seed = imgRes.seed,
                            isLoading = false,
                            completedAt = completedAt
                        ),
                        imageBytes = imgRes.imageBytes,
                        params = _uiState.value.params
                    )
                    AppDebugLogger.i(
                        "Worker",
                        "image OK slot=$slotIndex task=$taskId bytes=${imgRes.imageBytes.size} elapsed=${completedAt - workerStartedAt}ms cache=${cachedEntity.cacheId}"
                    )
                    AppDebugLogger.memSnapshot("worker_done_$slotIndex")
                    _uiState.update { st ->
                        val curPrompt = st.prompts[promptId]
                        val nextPrompts = st.prompts.toMutableMap()
                        if (curPrompt != null) {
                            val updatedUsed = curPrompt.used + 1
                            val nextScore = if (updatedUsed > 0) curPrompt.votes.toDouble() / updatedUsed else 0.0
                            // Exact rule: retire transient `influenced = false` on first successful image while preserving influenceText
                            nextPrompts[promptId] = curPrompt.copy(
                                used = updatedUsed,
                                claimed = max(0, curPrompt.claimed - 1),
                                score = nextScore,
                                influenced = false
                            )
                        }
                        val nextTiles = st.feedTiles.map { t ->
                            if (t.taskId == taskId) {
                                t.copy(
                                    cacheId = cachedEntity.cacheId,
                                    imagePath = cachedEntity.filePath,
                                    seed = imgRes.seed,
                                    isLoading = false,
                                    completedAt = completedAt
                                )
                            } else t
                        }
                        val autoSeen = if (!st.feedScrolledDown) st.seenTileIds + taskId else st.seenTileIds
                        val nextSlots = st.workerSlots.map {
                            if (it.slotIndex == slotIndex) WorkerSlotStatus(slotIndex) else it
                        }
                        st.copy(
                            prompts = nextPrompts,
                            feedTiles = nextTiles,
                            seenTileIds = autoSeen,
                            workerSlots = nextSlots
                        )
                    }
                    scheduleAutosave()
                }.onFailure { err ->
                    AppDebugLogger.w(
                        "Worker",
                        "image FAIL slot=$slotIndex task=$taskId elapsed=${completedAt - workerStartedAt}ms msg=${err.message}"
                    )
                    // Brief cooldown if a worker fails rapidly so transient errors don't drain the queue instantly
                    if (completedAt - workerStartedAt < 2_000L) {
                        delay(2_000L)
                    }
                    val failNow = System.currentTimeMillis()
                    if (failNow - lastImageFailToastAtMs >= 12_000L) {
                        lastImageFailToastAtMs = failNow
                        showToast("Image failed: ${err.message ?: "error"}", isError = true)
                    }
                    releaseFailedWorkerSlot(slotIndex, promptId, taskId, err.message ?: "Generation failed")
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                AppDebugLogger.w("Worker", "image CANCELLED slot=$slotIndex task=$taskId")
                releaseFailedWorkerSlot(slotIndex, promptId, taskId, "Cancelled")
                throw ce
            } catch (t: Throwable) {
                AppDebugLogger.e("Worker", "image EXCEPTION slot=$slotIndex task=$taskId: ${t.message}", t)
                val failNow = System.currentTimeMillis()
                if (failNow - lastImageFailToastAtMs >= 12_000L) {
                    lastImageFailToastAtMs = failNow
                    showToast("Image worker error: ${t.message ?: "error"}", isError = true)
                }
                releaseFailedWorkerSlot(slotIndex, promptId, taskId, t.message ?: "Worker error")
            }
        }
    }

    private fun releaseFailedWorkerSlot(slotIndex: Int, promptId: String, taskId: String, reason: String) {
        _uiState.update { st ->
            val curPrompt = st.prompts[promptId]
            val nextPrompts = st.prompts.toMutableMap()
            if (curPrompt != null) {
                // Release claim without incrementing used so failed manual/steered prompt retries cleanly
                nextPrompts[promptId] = curPrompt.copy(claimed = max(0, curPrompt.claimed - 1))
            }
            val nextTiles = st.feedTiles.map { t ->
                if (t.taskId == taskId) {
                    t.copy(isLoading = false, failedMessage = reason)
                } else t
            }
            val nextSlots = st.workerSlots.map {
                if (it.slotIndex == slotIndex) WorkerSlotStatus(slotIndex) else it
            }
            st.copy(prompts = nextPrompts, feedTiles = nextTiles, workerSlots = nextSlots)
        }
    }

    // ---------- COMPOSER & INSTRUCTION LIFECYCLE ----------

    fun onDraftChanged(text: String) {
        _uiState.update { st ->
            if (!st.started) st.copy(draftInstruction = text, currentInstruction = text)
            else st.copy(draftInstruction = text)
        }
    }

    fun onPendingWhyChanged(text: String) {
        _uiState.update { it.copy(pendingWhy = text) }
    }

    fun onStartClicked() {
        val text = _uiState.value.draftInstruction.trim()
        if (text.isEmpty()) {
            showToast("Enter an image instruction first", isError = true)
            return
        }
        if (!CurlyEvaluator.isValidCurlyBlocks(text)) {
            showToast("Unbalanced curly braces {a|b} in instruction", isError = true)
            return
        }
        AppDebugLogger.i("Composer", "onStartClicked instLen=${text.length}")
        _uiState.update { st ->
            StudioStateMapper.applyInstructionVersionChange(st, text)
        }
        scheduleAutosave()
        stepScheduler(System.currentTimeMillis())
    }

    fun onApplyInstruction() {
        val st = _uiState.value
        val next = st.draftInstruction.trim()
        if (next.isEmpty()) return
        if (!CurlyEvaluator.isValidCurlyBlocks(next)) {
            showToast("Check unbalanced {a|b} braces before applying", isError = true)
            return
        }
        _uiState.update { cur ->
            StudioStateMapper.applyInstructionVersionChange(cur, next)
        }
        val newVer = _uiState.value.instVersion
        AppDebugLogger.i("Composer", "onApplyInstruction v$newVer instLen=${next.length}")
        showToast("Applied instruction v$newVer")
        scheduleAutosave()
        stepScheduler(System.currentTimeMillis())
    }

    fun onDiscardDraft() {
        _uiState.update { it.copy(draftInstruction = it.currentInstruction, pendingWhy = "") }
    }

    fun toggleComposerExpanded() {
        _uiState.update { it.copy(composerExpanded = !it.composerExpanded) }
    }

    fun recoverAutosave() {
        val snap = _uiState.value.recoverySnapshot ?: return
        _uiState.update { st -> StudioStateMapper.fromSnapshot(snap, st).copy(recoverySnapshot = null) }
        showToast("Recovered previous session (paused)")
    }

    fun dismissRecovery() {
        _uiState.update { it.copy(recoveryDismissed = true, recoverySnapshot = null) }
        viewModelScope.launch { repo.clearAutosave() }
    }

    // ---------- QUEUE, STEER & PROMPTS ----------

    fun onAddManualPrompts(rawInput: String) {
        val lines = CurlyEvaluator.parseTypedPrompts(rawInput)
        if (lines.isEmpty()) return
        _uiState.update { st ->
            val base = if (!st.started) {
                val seedInst = st.draftInstruction.ifBlank { lines.first() }
                StudioStateMapper.applyInstructionVersionChange(st, seedInst)
            } else st
            StudioStateMapper.appendNewPrompts(base, lines, PromptOrigin.MANUAL)
        }
        showToast("Added ${lines.size} prompt${if (lines.size == 1) "" else "s"} to front of queue")
        scheduleAutosave()
    }

    fun onEditPromptText(promptId: String, newText: String) {
        _uiState.update { st ->
            val p = st.prompts[promptId] ?: return@update st
            st.copy(prompts = st.prompts + (promptId to p.copy(text = newText)))
        }
    }

    fun onSidebarPromptFocus(promptId: String) {
        focusStartedAtMs = System.currentTimeMillis()
        _uiState.update { it.copy(focusedPromptId = promptId) }
    }

    fun onSidebarPromptBlur() {
        val now = System.currentTimeMillis()
        val startedAt = focusStartedAtMs
        val pausedDelta = if (startedAt > 0L) now - startedAt else 0L
        focusStartedAtMs = 0L
        _uiState.update { st ->
            val buffer = st.params.blurBufferMs
            val shifted = st.prompts.mapValues { (_, p) ->
                if (startedAt > 0L && p.readyAt > startedAt) {
                    p.copy(readyAt = max(p.readyAt + pausedDelta, now + buffer))
                } else p
            }
            st.copy(focusedPromptId = null, prompts = shifted)
        }
        scheduleAutosave()
    }

    fun onDeletePrompt(promptId: String) {
        val st = _uiState.value
        val existing = st.prompts[promptId] ?: return
        val idx = st.order.indexOf(promptId)
        pendingUndo = PendingUndoAction.RestorePrompt(existing, max(0, idx))
        _uiState.update { cur ->
            cur.copy(
                prompts = cur.prompts - promptId,
                order = cur.order.filterNot { it == promptId }
            )
        }
        showToast("Prompt removed", undoLabel = "Undo")
        scheduleAutosave()
    }

    fun onEnqueueSteer(rawTag: String) {
        val clean = rawTag.trim()
        if (clean.isEmpty()) return
        val cur = _uiState.value
        val duplicate = cur.influenceQueue.any { it.equals(clean, ignoreCase = true) } ||
            cur.activeTextGenSteer?.equals(clean, ignoreCase = true) == true
        if (duplicate) {
            _uiState.update { it.copy(duplicateSteerFlashToken = System.currentTimeMillis()) }
            showToast("Steer already queued", isError = true)
            return
        }
        _uiState.update { st ->
            val hist = (listOf(clean) + st.steerHistory.filterNot { it.equals(clean, ignoreCase = true) }).take(30)
            st.copy(influenceQueue = st.influenceQueue + clean, steerHistory = hist)
        }
        scheduleAutosave()
    }

    fun onMoveSteerChip(fromIdx: Int, toIdx: Int) {
        _uiState.update { st ->
            if (fromIdx !in st.influenceQueue.indices || toIdx !in st.influenceQueue.indices) return@update st
            val list = st.influenceQueue.toMutableList()
            val item = list.removeAt(fromIdx)
            list.add(toIdx, item)
            st.copy(influenceQueue = list)
        }
    }

    fun onRemoveSteerChip(index: Int) {
        _uiState.update { st ->
            if (index !in st.influenceQueue.indices) return@update st
            st.copy(influenceQueue = st.influenceQueue.toMutableList().apply { removeAt(index) })
        }
        scheduleAutosave()
    }

    fun onClearSteerHistory() {
        _uiState.update { it.copy(steerHistory = emptyList()) }
        showToast("Cleared theme steer history")
        scheduleAutosave()
    }

    fun onBatchRuleChanged(rule: String) {
        _uiState.update { it.copy(batchRule = rule, activeRolledBatchRule = "") }
        scheduleAutosave()
    }

    fun onPrefixChanged(prefix: String) {
        _uiState.update { it.copy(promptPrefix = prefix) }
        scheduleAutosave()
    }

    fun onSuffixChanged(suffix: String) {
        _uiState.update { it.copy(promptSuffix = suffix) }
        scheduleAutosave()
    }

    fun requestClearQueue() {
        val st = _uiState.value
        val plan = PromptEvolutionEngine.computeQueueClearPlan(
            st.order.mapNotNull { st.prompts[it] },
            st.instVersion
        )
        if (plan.totalRemovable == 0) {
            showToast("No unused prompts to clear")
            return
        }
        if (plan.sparedSteeredCount == 0 && plan.sparedManualCount == 0) {
            confirmClearQueue(keepYours = false)
        } else {
            _uiState.update { it.copy(activeModal = StudioModal.ClearQueueConfirm) }
        }
    }

    fun confirmClearQueue(keepYours: Boolean) {
        _uiState.update { st ->
            val plan = PromptEvolutionEngine.computeQueueClearPlan(
                st.order.mapNotNull { st.prompts[it] },
                st.instVersion
            )
            val dropIds = if (keepYours) plan.targetIdsKeepingYours else plan.targetIdsAll
            st.copy(
                prompts = st.prompts - dropIds,
                order = st.order.filterNot { dropIds.contains(it) },
                activeModal = if (st.activeModal == StudioModal.ClearQueueConfirm) StudioModal.None else st.activeModal
            )
        }
        scheduleAutosave()
    }

    // ---------- PHOTO VS ART & STYLE STUDIO ----------

    fun setImageMedium(medium: ImageMedium) {
        _uiState.update { st ->
            val curPreset = StyleCatalog.presetById(st.styleState.presetId)
            val nextPresetId = if (medium != ImageMedium.AUTO &&
                curPreset.medium != ImageMedium.AUTO &&
                curPreset.medium != medium
            ) {
                "no_style"
            } else st.styleState.presetId
            st.copy(styleState = st.styleState.copy(mediumKey = medium.key, presetId = nextPresetId))
        }
        scheduleAutosave()
    }

    fun selectStylePreset(presetId: String) {
        _uiState.update { st ->
            val preset = StyleCatalog.presetById(presetId)
            val nextMed = if (preset.medium != ImageMedium.AUTO) preset.medium.key else st.styleState.mediumKey
            st.copy(styleState = st.styleState.copy(presetId = presetId, mediumKey = nextMed))
        }
        scheduleAutosave()
    }

    fun toggleStyleModifier(modId: String) {
        _uiState.update { st ->
            val cur = st.styleState.selectedModifierIds
            val next = if (cur.contains(modId)) cur - modId else cur + modId
            st.copy(styleState = st.styleState.copy(selectedModifierIds = next))
        }
        scheduleAutosave()
    }

    fun setStyleCustomNegative(neg: String) {
        _uiState.update { it.copy(styleState = it.styleState.copy(customNegativeTags = neg)) }
    }

    fun setStyleLiveWrap(enabled: Boolean) {
        _uiState.update { it.copy(styleState = it.styleState.copy(liveWrapEnabled = enabled)) }
        scheduleAutosave()
    }

    fun setStyleBiasBrainstorming(enabled: Boolean) {
        _uiState.update { it.copy(styleState = it.styleState.copy(biasBrainstorming = enabled)) }
        scheduleAutosave()
    }

    fun resetStyleStudio() {
        _uiState.update {
            it.copy(
                styleState = it.styleState.copy(
                    mediumKey = ImageMedium.AUTO.key,
                    presetId = "no_style",
                    selectedModifierIds = emptyList(),
                    customNegativeTags = ""
                )
            )
        }
        scheduleAutosave()
    }

    fun bakeStyleToDraft() {
        val st = _uiState.value
        val prev = st.draftInstruction
        val sampleSubject = st.draftInstruction.trim().ifEmpty { st.currentInstruction.trim().ifEmpty { "scene" } }
        val wrapped = StyleCatalog.applyStyleAndModifiers(sampleSubject, "", st.styleState)
        pendingUndo = PendingUndoAction.RestoreDraft(prev)
        _uiState.update { it.copy(draftInstruction = wrapped.positivePrompt) }
        showToast("Baked style into instruction draft", undoLabel = "Undo")
    }

    fun bakeStyleAsManualPrompt() {
        val st = _uiState.value
        val subject = st.draftInstruction.trim().ifEmpty { st.currentInstruction.trim().ifEmpty { "scene" } }
        val wrapped = StyleCatalog.applyStyleAndModifiers(subject, "", st.styleState)
        onAddManualPrompts(wrapped.positivePrompt)
    }

    // ---------- FEED TILE INTERACTIONS ----------

    fun onToggleUpvote(taskId: String) {
        var updatedTile: FeedTile? = null
        _uiState.update { st ->
            val target = st.feedTiles.firstOrNull { it.taskId == taskId } ?: return@update st
            val nextUp = !target.upvoted
            val nextVotes = if (nextUp) target.voteCount + 1 else max(0, target.voteCount - 1)
            val tile2 = target.copy(upvoted = nextUp, voteCount = nextVotes)
            updatedTile = tile2

            val nextPrompts = st.prompts.toMutableMap()
            st.prompts[target.promptId]?.let { p ->
                val pVotes = max(0, p.votes + if (nextUp) 1 else -1)
                nextPrompts[target.promptId] = p.copy(
                    votes = pVotes,
                    score = if (p.used > 0) pVotes.toDouble() / p.used else 0.0
                )
            }
            st.copy(
                feedTiles = st.feedTiles.map { if (it.taskId == taskId) tile2 else it },
                prompts = nextPrompts,
                seenTileIds = st.seenTileIds + taskId
            )
        }
        updatedTile?.let { tile -> viewModelScope.launch { repo.updateCacheFlags(tile) } }
        scheduleAutosave()
    }

    fun onToggleStar(taskId: String) {
        var updatedTile: FeedTile? = null
        _uiState.update { st ->
            val nextTiles = st.feedTiles.map { t ->
                if (t.taskId == taskId) t.copy(starred = !t.starred).also { updatedTile = it } else t
            }
            st.copy(feedTiles = nextTiles)
        }
        updatedTile?.let { viewModelScope.launch { repo.updateCacheFlags(it) } }
    }

    fun onTogglePin(taskId: String) {
        var updatedTile: FeedTile? = null
        _uiState.update { st ->
            val nextTiles = st.feedTiles.map { t ->
                if (t.taskId == taskId) t.copy(pinned = !t.pinned).also { updatedTile = it } else t
            }
            st.copy(feedTiles = nextTiles)
        }
        updatedTile?.let { viewModelScope.launch { repo.updateCacheFlags(it) } }
    }

    fun onToggleMark(taskId: String, targetMarkState: Int) {
        var updatedTile: FeedTile? = null
        _uiState.update { st ->
            val tile = st.feedTiles.firstOrNull { it.taskId == taskId } ?: return@update st
            val nextState = if (tile.markState == targetMarkState) 0 else targetMarkState
            val tile2 = tile.copy(markState = nextState)
            updatedTile = tile2

            val filteredMarks = st.pendingMarks.filterNot {
                it.taskId == taskId || (tile.cacheId != null && it.cacheId == tile.cacheId)
            }
            val nextMarks = if (nextState != 0) {
                filteredMarks + InfluenceMarkRecord(
                    taskId = tile.taskId,
                    cacheId = tile.cacheId,
                    promptId = tile.promptId,
                    text = tile.resolvedPrompt,
                    anti = nextState == -1,
                    ver = tile.ver
                )
            } else filteredMarks

            st.copy(
                feedTiles = st.feedTiles.map { if (it.taskId == taskId) tile2 else it },
                pendingMarks = nextMarks
            )
        }
        updatedTile?.let { viewModelScope.launch { repo.updateCacheFlags(it) } }
        scheduleAutosave()
    }

    fun triggerSaveTileWithFly(tile: FeedTile, startOffset: Offset, folderId: String? = null) {
        viewModelScope.launch {
            val targetFolder = folderId ?: repo.ensureDefaultSavedFolder().folderId
            val saved = repo.saveTileToFolder(targetFolder, tile)
            if (saved != null) {
                val now = System.currentTimeMillis()
                _uiState.update {
                    it.copy(
                        flySavedEvent = FlySavedEvent(now, startOffset, saved.filePath),
                        savedBadgeWiggleToken = now
                    )
                }
            }
        }
    }

    fun clearFlyEvent() {
        _uiState.update { it.copy(flySavedEvent = null) }
    }

    fun onFeedScrollStateChanged(scrolledDown: Boolean) {
        _uiState.update { st ->
            if (!scrolledDown) {
                val allFinished = st.feedTiles.filter { !it.isLoading && it.failedMessage == null }.map { it.taskId }
                st.copy(feedScrolledDown = false, seenTileIds = st.seenTileIds + allFinished)
            } else {
                st.copy(feedScrolledDown = true)
            }
        }
    }

    fun markAllFinishedSeen() {
        _uiState.update { st ->
            val allFinished = st.feedTiles.filter { !it.isLoading && it.failedMessage == null }.map { it.taskId }
            st.copy(seenTileIds = st.seenTileIds + allFinished, feedScrolledDown = false)
        }
    }

    // ---------- STRATEGY, SETTINGS & CONTROLS ----------

    fun setCreativity(level: CreativityLevel) = _uiState.update { it.copy(creativity = level) }
    fun setAllowPromptMixing(enabled: Boolean) = _uiState.update { it.copy(allowPromptMixing = enabled) }
    fun setPromoteUpvoted(enabled: Boolean) = _uiState.update { it.copy(promoteUpvoted = enabled) }
    fun setFreshPromptsOnly(enabled: Boolean) = _uiState.update { it.copy(freshPromptsOnly = enabled) }
    fun setPrioritizeSteered(enabled: Boolean) = _uiState.update { it.copy(prioritizeSteered = enabled) }
    fun setStaleBridgeMode(mode: StaleBridgeMode) = _uiState.update { it.copy(staleBridgeMode = mode) }
    fun setKeepOnVersionChangeMode(mode: KeepOnVersionChangeMode) = _uiState.update { it.copy(keepOnVersionChangeMode = mode) }
    fun setResolution(res: ImageResolution) = _uiState.update { it.copy(resolution = res) }
    fun setGuidanceScale(scale: Int) = _uiState.update { it.copy(guidanceScale = scale.coerceIn(1, 30)) }
    fun setNegativePrompt(neg: String) = _uiState.update { it.copy(negativePrompt = neg) }

    fun adjustTileColumns(isExpanded: Boolean, delta: Int) {
        viewModelScope.launch { repo.prefsStore.updateTileColumns(isExpanded, delta) }
    }

    fun setShowPromptPeekAlways(always: Boolean) {
        viewModelScope.launch { repo.prefsStore.setShowPromptPeek(always) }
    }

    fun updateRetentionSettings(
        cacheTtlHours: Int,
        cacheMaxCount: Int,
        archivePinned: Boolean,
        deepTtlDays: Int,
        deepMaxCount: Int,
        deepSizePct: Int,
        minPromptsReady: Int
    ) {
        viewModelScope.launch {
            repo.prefsStore.updateCacheParams(
                cacheTtlHours, cacheMaxCount, archivePinned, deepTtlDays, deepMaxCount, deepSizePct, minPromptsReady
            )
            repo.pruneCacheWithParams(_uiState.value.params)
        }
    }

    fun togglePauseAll() {
        _uiState.update { st ->
            if (!st.started) return@update st
            val nextRun = !st.running
            st.copy(
                running = nextRun,
                pausedPrompts = if (nextRun) false else st.pausedPrompts,
                pausedImages = if (nextRun) false else st.pausedImages
            )
        }
    }

    fun togglePausePrompts() = _uiState.update { it.copy(pausedPrompts = !it.pausedPrompts) }
    fun togglePauseImages() = _uiState.update { it.copy(pausedImages = !it.pausedImages) }
    fun toggleQueueDrawer(open: Boolean) = _uiState.update { it.copy(queueDrawerOpen = open) }
    fun openModal(modal: StudioModal) = _uiState.update { it.copy(activeModal = modal) }
    fun closeModal() = _uiState.update { it.copy(activeModal = StudioModal.None) }

    // ---------- INFLUENCES & ✨ AI HELP ----------

    fun setAiHelpMode(mode: InfSugMode) {
        _uiState.update { it.copy(aiHelp = it.aiHelp.copy(mode = mode)) }
        viewModelScope.launch { repo.prefsStore.setInfSugMode(mode) }
    }

    fun setAiHelpNote(note: String) {
        _uiState.update { it.copy(aiHelp = it.aiHelp.copy(userNote = note)) }
    }

    fun runAiHelpRewrite(isContinue: Boolean = false) {
        aiHelpJob?.cancel()
        val st = _uiState.value
        val curReply = if (isContinue) st.aiHelp.rawReply else ""
        val built = BrainstormPromptBuilder.infSugBuildRequest(
            locked = st.currentInstruction,
            draft = st.draftInstruction,
            marks = st.pendingMarks,
            note = st.aiHelp.userNote,
            cap = BrainstormPromptBuilder.INF_SUG_MAX_MARKS,
            mode = st.aiHelp.mode
        )
        val startWith = if (isContinue && curReply.isNotEmpty()) curReply else "${BrainstormPromptBuilder.INF_SUG_OPEN}\n"
        val promptToSend = if (isContinue) {
            "${built.text}\n\nContinue cleanly where the draft stopped and close with ${BrainstormPromptBuilder.INF_SUG_CLOSE}."
        } else built.text

        _uiState.update {
            it.copy(
                aiHelp = it.aiHelp.copy(
                    isStreaming = true,
                    error = null,
                    rawReply = startWith,
                    parsedSuggestion = if (isContinue) it.aiHelp.parsedSuggestion else ""
                )
            )
        }

        aiHelpJob = viewModelScope.launch {
            try {
                var completedNormally = false
                bridge.streamText(promptToSend, startWith = startWith).collect { chunk ->
                    if (chunk.error != null) {
                        _uiState.update { cur ->
                            cur.copy(
                                aiHelp = cur.aiHelp.copy(
                                    isStreaming = false,
                                    error = chunk.error
                                )
                            )
                        }
                        completedNormally = true
                        return@collect
                    }
                    val joined = BrainstormPromptBuilder.infSugJoinReply(startWith, chunk.fullText, null)
                    val parsed = BrainstormPromptBuilder.infSugParseReply(joined, streaming = !chunk.isFinished)
                    if (chunk.isFinished) {
                        val cutOff = BrainstormPromptBuilder.infSugLooksCutOff(parsed.text, parsed.closed)
                        _uiState.update { cur ->
                            cur.copy(
                                aiHelp = cur.aiHelp.copy(
                                    isStreaming = false,
                                    rawReply = joined,
                                    parsedSuggestion = parsed.text,
                                    looksCutOff = cutOff,
                                    closedCleanly = parsed.closed
                                )
                            )
                        }
                        completedNormally = true
                    } else {
                        _uiState.update { cur ->
                            cur.copy(
                                aiHelp = cur.aiHelp.copy(
                                    isStreaming = true,
                                    rawReply = joined,
                                    parsedSuggestion = parsed.text
                                )
                            )
                        }
                    }
                }
                if (!completedNormally) {
                    _uiState.update { cur ->
                        if (cur.aiHelp.isStreaming) {
                            cur.copy(aiHelp = cur.aiHelp.copy(isStreaming = false))
                        } else cur
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                _uiState.update { cur ->
                    cur.copy(aiHelp = cur.aiHelp.copy(isStreaming = false))
                }
                throw ce
            } catch (t: Throwable) {
                _uiState.update { cur ->
                    cur.copy(
                        aiHelp = cur.aiHelp.copy(
                            isStreaming = false,
                            error = t.message ?: "AI help failed"
                        )
                    )
                }
            }
        }
    }

    fun stopAiHelpStream() {
        aiHelpJob?.cancel()
        _uiState.update { it.copy(aiHelp = it.aiHelp.copy(isStreaming = false)) }
    }

    fun copyAiHelpToDraft() {
        val st = _uiState.value
        val suggestion = st.aiHelp.parsedSuggestion.trim()
        if (suggestion.isEmpty()) return
        pendingUndo = PendingUndoAction.RestoreDraft(st.draftInstruction)
        _uiState.update { it.copy(draftInstruction = suggestion) }
        showToast("Copied AI suggestion to draft", undoLabel = "Undo")
    }

    // ---------- TREE CONTROLS ----------

    fun setTreeWholeSession(whole: Boolean) =
        _uiState.update { it.copy(treeUi = it.treeUi.copy(wholeSessionMode = whole)) }

    fun toggleTreeIsolate() =
        _uiState.update { it.copy(treeUi = it.treeUi.copy(isolateMode = !it.treeUi.isolateMode)) }

    fun setTreeZoom(percent: Int) =
        _uiState.update { it.copy(treeUi = it.treeUi.copy(zoomPercent = percent.coerceIn(50, 150))) }

    fun focusTreeVersion(ver: Int) =
        _uiState.update { it.copy(treeUi = it.treeUi.copy(focusVersion = ver, focusPromptId = null)) }

    fun focusTreePrompt(promptId: String?) =
        _uiState.update { it.copy(treeUi = it.treeUi.copy(focusPromptId = promptId)) }

    fun togglePinTreeLineage(key: String?) =
        _uiState.update {
            val next = if (it.treeUi.pinnedLineageKey == key) null else key
            it.copy(treeUi = it.treeUi.copy(pinnedLineageKey = next))
        }

    // ---------- UNDO, TOAST & AUTOSAVE ----------

    fun triggerUndo() {
        val action = pendingUndo ?: return
        pendingUndo = null
        when (action) {
            is PendingUndoAction.RestorePrompt -> _uiState.update { st ->
                val newOrder = st.order.toMutableList()
                val idx = action.index.coerceIn(0, newOrder.size)
                newOrder.add(idx, action.prompt.id)
                st.copy(prompts = st.prompts + (action.prompt.id to action.prompt), order = newOrder, toast = null)
            }
            is PendingUndoAction.RestoreDraft -> _uiState.update {
                it.copy(draftInstruction = action.previousDraft, toast = null)
            }
        }
    }

    internal fun showToast(message: String, undoLabel: String? = null, isError: Boolean = false) {
        toastJob?.cancel()
        val id = System.currentTimeMillis()
        _uiState.update { it.copy(toast = StudioToastState(id, message, undoLabel, isError)) }
        toastJob = viewModelScope.launch {
            delay(4200L)
            _uiState.update { cur -> if (cur.toast?.id == id) cur.copy(toast = null) else cur }
        }
    }

    fun dismissToast() = _uiState.update { it.copy(toast = null) }

    internal fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(1500L)
            runCatching {
                val snap = StudioStateMapper.toSnapshot(_uiState.value)
                repo.saveAutosave(snap)
            }.onSuccess {
                _uiState.update { it.copy(autosavedAtMs = System.currentTimeMillis()) }
            }
        }
    }
}
