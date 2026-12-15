package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.data.local.ExportableMediaItem
import com.example.data.local.SavedItemEntity
import com.example.domain.engine.DiffAndPickedEngine
import com.example.domain.engine.PromptEvolutionEngine
import com.example.domain.model.SessionDataSnapshot
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Modular archive, Saved Folders, Picked export, and Session Spin-Off/Backup handlers
 * extending OptiHauntViewModel cleanly.
 */

fun OptiHauntViewModel.saveSessionAs(name: String, existingId: String? = null) {
    viewModelScope.launch {
        val snap = StudioStateMapper.toSnapshot(_uiState.value, name)
        repo.saveNamedSession(name, snap, existingId)
        _uiState.update { it.copy(lastSessionName = snap.sessionName) }
        showToast("Saved session '${snap.sessionName}'")
    }
}

fun OptiHauntViewModel.loadSessionById(id: String) {
    viewModelScope.launch {
        val snap = repo.loadSession(id) ?: return@launch
        _uiState.update { st ->
            StudioStateMapper.fromSnapshot(snap, st).copy(activeModal = StudioModal.None)
        }
        showToast("Loaded '${snap.sessionName}' (paused)")
    }
}

fun OptiHauntViewModel.renameSessionById(id: String, newName: String) {
    viewModelScope.launch { repo.renameSession(id, newName) }
}

fun OptiHauntViewModel.deleteSessionById(id: String) {
    viewModelScope.launch { repo.deleteSession(id) }
}

fun OptiHauntViewModel.exportCurrentSessionJson(uri: Uri) {
    viewModelScope.launch {
        val snap = StudioStateMapper.toSnapshot(_uiState.value)
        val json = repo.mediaStorage.serializeSession(snap)
        repo.mediaStorage.exportBytesToUri(uri, json.toByteArray(Charsets.UTF_8))
            .onSuccess { showToast("Exported session JSON") }
            .onFailure { showToast("Export failed: ${it.message}", isError = true) }
    }
}

fun OptiHauntViewModel.importSessionJson(uri: Uri) {
    viewModelScope.launch {
        repo.mediaStorage.readTextFromUri(uri).onSuccess { json ->
            val snap = repo.mediaStorage.deserializeSession(json)
            if (snap == null) {
                showToast("Invalid OptiHaunt session JSON", isError = true)
            } else {
                _uiState.update { StudioStateMapper.fromSnapshot(snap, it).copy(activeModal = StudioModal.None) }
                showToast("Restored '${snap.sessionName}' (paused)")
            }
        }.onFailure {
            showToast("Failed to read file: ${it.message}", isError = true)
        }
    }
}

fun OptiHauntViewModel.spinOffSession(keepVersionsCount: Int, saveName: String) {
    viewModelScope.launch {
        val curSnap = StudioStateMapper.toSnapshot(_uiState.value)
        val trimmed = PromptEvolutionEngine.trimSessionData(curSnap, keepVersionsCount)
        val named = trimmed.copy(sessionName = saveName.trim().ifBlank { "${curSnap.sessionName} (Spin-off)" })
        repo.saveNamedSession(named.sessionName, named)
        _uiState.update { StudioStateMapper.fromSnapshot(named, it).copy(activeModal = StudioModal.None) }
        showToast("Spun off '${named.sessionName}'")
    }
}

fun OptiHauntViewModel.downloadTileImage(uri: Uri, filePath: String) {
    viewModelScope.launch {
        repo.mediaStorage.exportFileToUri(uri, filePath)
            .onSuccess { showToast("Image saved") }
            .onFailure { showToast("Download failed: ${it.message}", isError = true) }
    }
}

// ---------- PICKED TAB / EXPORT ----------

fun OptiHauntViewModel.setPickedTab(tab: PickedTab) = _uiState.update { it.copy(pickedTab = tab, pickedSelectedKeys = emptySet()) }
fun OptiHauntViewModel.setShowAntiInMarked(show: Boolean) = _uiState.update { it.copy(showAntiInMarked = show) }
fun OptiHauntViewModel.setPickedSortMode(mode: PickedSortMode) = _uiState.update { it.copy(pickedSortMode = mode) }

fun OptiHauntViewModel.togglePickedSelection(key: String) {
    _uiState.update { st ->
        val next = if (st.pickedSelectedKeys.contains(key)) st.pickedSelectedKeys - key else st.pickedSelectedKeys + key
        st.copy(pickedSelectedKeys = next)
    }
}

fun OptiHauntViewModel.selectAllPicked(keys: Set<String>) {
    _uiState.update { it.copy(pickedSelectedKeys = keys) }
}

fun OptiHauntViewModel.buildPickedExportItems(): List<ExportableMediaItem> {
    val st = _uiState.value
    val selected = st.pickedSelectedKeys
    val tileByTask = st.feedTiles.associateBy { it.taskId }
    val tileByCache = st.feedTiles.mapNotNull { t -> t.cacheId?.let { it to t } }.toMap()

    return if (st.pickedTab == PickedTab.UPVOTED) {
        st.feedTiles.filter { it.upvoted && (selected.isEmpty() || selected.contains(it.taskId)) }
            .map { t ->
                ExportableMediaItem(
                    id = t.taskId,
                    prompt = t.resolvedPrompt,
                    negativePrompt = t.negativePrompt,
                    seed = t.seed,
                    ver = t.ver,
                    styleLabel = t.styleLabel,
                    mediumLabel = t.mediumLabel,
                    isAnti = false,
                    upvoted = true,
                    influenceFor = emptyList(),
                    antiFor = emptyList(),
                    filePath = t.imagePath
                )
            }
    } else {
        val groups = DiffAndPickedEngine.pkGroupMarks(st.pendingMarks, st.instInfluences)
            .filter { st.showAntiInMarked || it.hasInf }
            .filter { selected.isEmpty() || selected.contains(it.key) }
        groups.map { g ->
            val tile = g.taskId?.let { tileByTask[it] } ?: g.cacheId?.let { tileByCache[it] }
            ExportableMediaItem(
                id = g.key,
                prompt = g.primaryText,
                negativePrompt = tile?.negativePrompt ?: "",
                seed = tile?.seed ?: -1L,
                ver = g.infVers.firstOrNull() ?: g.antiVers.firstOrNull() ?: st.instVersion,
                styleLabel = tile?.styleLabel,
                mediumLabel = tile?.mediumLabel,
                isAnti = !g.hasInf && g.hasAnti,
                upvoted = tile?.upvoted == true,
                influenceFor = g.infVers,
                antiFor = g.antiVers,
                filePath = tile?.imagePath
            )
        }
    }
}

fun OptiHauntViewModel.exportPickedZip(uri: Uri) {
    viewModelScope.launch {
        val items = buildPickedExportItems()
        if (items.isEmpty()) {
            showToast("Nothing selected to export", isError = true)
            return@launch
        }
        repo.mediaStorage.exportPickedZipToUri(uri, items)
            .onSuccess { count -> showToast("Exported ZIP (${items.size} items, $count images)") }
            .onFailure { showToast("ZIP export failed: ${it.message}", isError = true) }
    }
}

fun OptiHauntViewModel.exportPickedJson(uri: Uri) {
    viewModelScope.launch {
        val items = buildPickedExportItems()
        val json = repo.mediaStorage.buildPickedJson(items)
        repo.mediaStorage.exportBytesToUri(uri, json.toByteArray(Charsets.UTF_8))
            .onSuccess { showToast("Exported JSON (${items.size} prompts)") }
            .onFailure { showToast("JSON export failed: ${it.message}", isError = true) }
    }
}

fun OptiHauntViewModel.exportPickedTxt(uri: Uri) {
    viewModelScope.launch {
        val items = buildPickedExportItems()
        val txt = repo.mediaStorage.buildPickedTxt(items)
        repo.mediaStorage.exportBytesToUri(uri, txt.toByteArray(Charsets.UTF_8))
            .onSuccess { showToast("Exported TXT (${items.size} prompts)") }
            .onFailure { showToast("TXT export failed: ${it.message}", isError = true) }
    }
}

// ---------- CACHE & SAVED FOLDERS ----------

fun OptiHauntViewModel.toggleCacheItemPin(cacheId: String, pinned: Boolean) {
    viewModelScope.launch { repo.toggleCachePin(cacheId, pinned) }
}

fun OptiHauntViewModel.clearImageCache(includePinned: Boolean) {
    viewModelScope.launch {
        repo.clearCache(includePinned)
        showToast(if (includePinned) "Cleared all cached images" else "Cleared unpinned cache")
    }
}

fun OptiHauntViewModel.clearDeepArchive() {
    viewModelScope.launch {
        repo.clearDeepArchive()
        showToast("Cleared deep archive")
    }
}

fun OptiHauntViewModel.createSavedFolder(name: String) {
    viewModelScope.launch {
        val f = repo.createSavedFolder(name)
        showToast("Created folder '${f.name}'")
    }
}

fun OptiHauntViewModel.createSavedFolderAndSave(name: String, tile: com.example.domain.model.FeedTile) {
    viewModelScope.launch {
        val f = repo.createSavedFolder(name)
        val saved = repo.saveTileToFolder(f.folderId, tile)
        if (saved != null) {
            val now = System.currentTimeMillis()
            _uiState.update {
                it.copy(
                    savedBadgeWiggleToken = now,
                    activeModal = StudioModal.None
                )
            }
            showToast("Saved to '${f.name}'")
        }
    }
}

fun OptiHauntViewModel.renameSavedFolder(folderId: String, name: String) {
    viewModelScope.launch { repo.renameSavedFolder(folderId, name) }
}

fun OptiHauntViewModel.deleteSavedFolder(folderId: String) {
    viewModelScope.launch { repo.deleteSavedFolder(folderId) }
}

fun OptiHauntViewModel.updateSavedItem(item: SavedItemEntity) {
    viewModelScope.launch { repo.updateSavedItemMeta(item) }
}

fun OptiHauntViewModel.deleteSavedItem(item: SavedItemEntity) {
    viewModelScope.launch { repo.deleteSavedItem(item) }
}

fun OptiHauntViewModel.exportSavedFolderZip(uri: Uri, folderItems: List<SavedItemEntity>) {
    viewModelScope.launch {
        val exportables = folderItems.map { item ->
            ExportableMediaItem(
                id = item.itemId,
                prompt = item.promptText,
                negativePrompt = item.negativePrompt,
                seed = item.seed,
                ver = 1,
                styleLabel = item.styleLabel,
                mediumLabel = item.mediumLabel,
                isAnti = false,
                upvoted = item.rating >= 4,
                influenceFor = emptyList(),
                antiFor = emptyList(),
                filePath = item.filePath,
                rating = item.rating
            )
        }
        repo.mediaStorage.exportPickedZipToUri(uri, exportables)
            .onSuccess { count -> showToast("Exported folder ZIP ($count images)") }
            .onFailure { showToast("ZIP export failed: ${it.message}", isError = true) }
    }
}

fun OptiHauntViewModel.importSavedFolderZip(uri: Uri, folderId: String) {
    viewModelScope.launch {
        repo.importFolderZip(uri, folderId)
            .onSuccess { count -> showToast("Imported $count images into folder") }
            .onFailure { showToast("ZIP import failed: ${it.message}", isError = true) }
    }
}
