package com.example.data.local

import android.net.Uri
import com.example.domain.model.FeedTile
import com.example.domain.model.OptiHauntParams
import com.example.domain.model.SessionDataSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class StudioRepository(
    private val db: OptiHauntDatabase,
    val mediaStorage: LocalMediaStorage,
    val prefsStore: StudioPrefsStore
) {
    private val sessionDao = db.sessionDao()
    private val cacheDao = db.cacheDao()
    private val deepDao = db.deepArchiveDao()
    private val savedDao = db.savedGalleryDao()

    val namedSessionsFlow: Flow<List<SessionSnapshotEntity>> = sessionDao.observeNamedSessions()
    val autosaveFlow: Flow<SessionDataSnapshot?> = sessionDao.observeAutosave().map { entity ->
        entity?.let { mediaStorage.deserializeSession(it.snapshotJson) }
    }
    val cacheFlow: Flow<List<ImageCacheEntity>> = cacheDao.observeAll()
    val deepArchiveFlow: Flow<List<DeepArchiveEntity>> = deepDao.observeAll()
    val savedFoldersFlow: Flow<List<SavedFolderEntity>> = savedDao.observeFolders()
    val savedItemsFlow: Flow<List<SavedItemEntity>> = savedDao.observeAllItems()

    suspend fun ensureDefaultSavedFolder(): SavedFolderEntity {
        val existing = savedDao.getFolders()
        if (existing.isNotEmpty()) return existing.first()
        val def = SavedFolderEntity(
            folderId = "favorites",
            name = "Favorites",
            createdAt = System.currentTimeMillis()
        )
        savedDao.upsertFolder(def)
        return def
    }

    suspend fun saveAutosave(snapshot: SessionDataSnapshot) {
        val now = System.currentTimeMillis()
        val entity = SessionSnapshotEntity(
            id = "__autosave__",
            name = snapshot.sessionName.ifBlank { "Autosave" },
            instVersion = snapshot.instVersion,
            currentInstruction = snapshot.currentInstruction,
            tileCount = snapshot.feedTiles.size,
            upvotedCount = snapshot.feedTiles.count { it.upvoted },
            createdAt = now,
            updatedAt = now,
            snapshotJson = mediaStorage.serializeSession(snapshot)
        )
        sessionDao.upsert(entity)
    }

    suspend fun clearAutosave() {
        sessionDao.deleteById("__autosave__")
    }

    suspend fun saveNamedSession(name: String, snapshot: SessionDataSnapshot, existingId: String? = null): String {
        val now = System.currentTimeMillis()
        val id = existingId ?: "sess_${UUID.randomUUID().toString().take(8)}"
        val labeled = snapshot.copy(sessionName = name.trim().ifEmpty { "Session" })
        val entity = SessionSnapshotEntity(
            id = id,
            name = labeled.sessionName,
            instVersion = labeled.instVersion,
            currentInstruction = labeled.currentInstruction,
            tileCount = labeled.feedTiles.size,
            upvotedCount = labeled.feedTiles.count { it.upvoted },
            createdAt = now,
            updatedAt = now,
            snapshotJson = mediaStorage.serializeSession(labeled)
        )
        sessionDao.upsert(entity)
        return id
    }

    suspend fun loadSession(id: String): SessionDataSnapshot? {
        val entity = sessionDao.getById(id) ?: return null
        return mediaStorage.deserializeSession(entity.snapshotJson)
    }

    suspend fun renameSession(id: String, newName: String) {
        val entity = sessionDao.getById(id) ?: return
        val snap = mediaStorage.deserializeSession(entity.snapshotJson)
        val clean = newName.trim().ifEmpty { entity.name }
        val updatedJson = if (snap != null) mediaStorage.serializeSession(snap.copy(sessionName = clean)) else entity.snapshotJson
        sessionDao.upsert(entity.copy(name = clean, snapshotJson = updatedJson, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSession(id: String) {
        sessionDao.deleteById(id)
    }

    suspend fun cacheGeneratedImage(
        tile: FeedTile,
        imageBytes: ByteArray,
        params: OptiHauntParams
    ): ImageCacheEntity {
        val cacheId = tile.cacheId ?: "ic_${UUID.randomUUID().toString().take(12)}"
        val path = mediaStorage.writeOriginalCacheFile(cacheId, imageBytes)
        val entity = ImageCacheEntity(
            cacheId = cacheId,
            sessionId = "live",
            taskId = tile.taskId,
            promptId = tile.promptId,
            promptText = tile.resolvedPrompt,
            promptTemplate = tile.promptTemplate,
            negativePrompt = tile.negativePrompt,
            seed = tile.seed,
            resolutionKey = tile.resolutionKey,
            ver = tile.ver,
            styleLabel = tile.styleLabel,
            mediumLabel = tile.mediumLabel,
            filePath = path,
            upvoted = tile.upvoted,
            voteCount = tile.voteCount,
            starred = tile.starred,
            pinned = tile.pinned,
            markState = tile.markState,
            influenced = tile.influenced,
            influenceText = tile.influenceText,
            createdAt = tile.createdAt,
            lastSeenAt = System.currentTimeMillis()
        )
        cacheDao.upsert(entity)
        mediaStorage.pruneDualCache(cacheDao, deepDao, params)
        return entity
    }

    suspend fun updateCacheFlags(tile: FeedTile) {
        val cid = tile.cacheId ?: return
        cacheDao.updateFlags(
            cacheId = cid,
            upvoted = tile.upvoted,
            voteCount = tile.voteCount,
            starred = tile.starred,
            pinned = tile.pinned,
            markState = tile.markState
        )
    }

    suspend fun toggleCachePin(cacheId: String, pinned: Boolean) {
        val existing = cacheDao.getById(cacheId) ?: return
        cacheDao.upsert(existing.copy(pinned = pinned, lastSeenAt = System.currentTimeMillis()))
    }

    suspend fun clearCache(includePinned: Boolean) {
        val all = cacheDao.getAll()
        val toDelete = if (includePinned) all else all.filter { !it.pinned }
        toDelete.forEach { mediaStorage.deleteFileQuietly(it.filePath) }
        if (includePinned) cacheDao.clearAll() else cacheDao.clearUnpinned()
    }

    suspend fun clearDeepArchive() {
        deepDao.getAll().forEach { mediaStorage.deleteFileQuietly(it.filePath) }
        deepDao.clearAll()
    }

    suspend fun createSavedFolder(name: String): SavedFolderEntity {
        val folder = SavedFolderEntity(
            folderId = "fld_${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifEmpty { "Folder" },
            createdAt = System.currentTimeMillis()
        )
        savedDao.upsertFolder(folder)
        return folder
    }

    suspend fun renameSavedFolder(folderId: String, newName: String) {
        val f = savedDao.getFolders().firstOrNull { it.folderId == folderId } ?: return
        savedDao.upsertFolder(f.copy(name = newName.trim().ifEmpty { f.name }))
    }

    suspend fun deleteSavedFolder(folderId: String) {
        savedDao.getItemsInFolder(folderId).forEach { mediaStorage.deleteFileQuietly(it.filePath) }
        savedDao.deleteItemsInFolder(folderId)
        savedDao.deleteFolder(folderId)
    }

    suspend fun saveTileToFolder(folderId: String, tile: FeedTile): SavedItemEntity? {
        val srcPath = tile.imagePath ?: return null
        val itemId = "sav_${UUID.randomUUID().toString().take(10)}"
        val destPath = mediaStorage.copyToSavedFolder(folderId, itemId, srcPath) ?: return null
        val item = SavedItemEntity(
            itemId = itemId,
            folderId = folderId,
            cacheId = tile.cacheId,
            promptText = tile.resolvedPrompt,
            promptTemplate = tile.promptTemplate,
            negativePrompt = tile.negativePrompt,
            seed = tile.seed,
            resolutionKey = tile.resolutionKey,
            styleLabel = tile.styleLabel,
            mediumLabel = tile.mediumLabel,
            rating = if (tile.starred) 5 else if (tile.upvoted) 4 else 0,
            notes = "",
            filePath = destPath,
            createdAt = System.currentTimeMillis()
        )
        savedDao.upsertItem(item)
        return item
    }

    suspend fun updateSavedItemMeta(item: SavedItemEntity) {
        savedDao.upsertItem(item)
    }

    suspend fun deleteSavedItem(item: SavedItemEntity) {
        mediaStorage.deleteFileQuietly(item.filePath)
        savedDao.deleteItem(item.itemId)
    }

    suspend fun importFolderZip(uri: Uri, folderId: String): Result<Int> {
        return mediaStorage.importSavedFolderZip(uri, folderId).map { items ->
            items.forEach { savedDao.upsertItem(it) }
            items.size
        }
    }

    suspend fun pruneCacheWithParams(params: OptiHauntParams) {
        mediaStorage.pruneDualCache(cacheDao, deepDao, params)
    }
}
