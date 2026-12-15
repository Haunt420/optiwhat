package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionSnapshotDao {
    @Query("SELECT * FROM session_snapshots WHERE id != '__autosave__' ORDER BY updatedAt DESC")
    fun observeNamedSessions(): Flow<List<SessionSnapshotEntity>>

    @Query("SELECT * FROM session_snapshots WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SessionSnapshotEntity?

    @Query("SELECT * FROM session_snapshots WHERE id = '__autosave__' LIMIT 1")
    fun observeAutosave(): Flow<SessionSnapshotEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SessionSnapshotEntity)

    @Query("DELETE FROM session_snapshots WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ImageCacheDao {
    @Query("SELECT * FROM image_cache ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ImageCacheEntity>>

    @Query("SELECT * FROM image_cache ORDER BY createdAt DESC")
    suspend fun getAll(): List<ImageCacheEntity>

    @Query("SELECT * FROM image_cache WHERE cacheId = :cacheId LIMIT 1")
    suspend fun getById(cacheId: String): ImageCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ImageCacheEntity)

    @Query("UPDATE image_cache SET upvoted = :upvoted, voteCount = :voteCount, starred = :starred, pinned = :pinned, markState = :markState WHERE cacheId = :cacheId")
    suspend fun updateFlags(cacheId: String, upvoted: Boolean, voteCount: Int, starred: Boolean, pinned: Boolean, markState: Int)

    @Query("DELETE FROM image_cache WHERE cacheId IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM image_cache WHERE pinned = 0")
    suspend fun clearUnpinned()

    @Query("DELETE FROM image_cache")
    suspend fun clearAll()
}

@Dao
interface DeepArchiveDao {
    @Query("SELECT * FROM deep_archive ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DeepArchiveEntity>>

    @Query("SELECT * FROM deep_archive ORDER BY createdAt DESC")
    suspend fun getAll(): List<DeepArchiveEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DeepArchiveEntity)

    @Query("DELETE FROM deep_archive WHERE cacheId IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM deep_archive")
    suspend fun clearAll()
}

@Dao
interface SavedGalleryDao {
    @Query("SELECT * FROM saved_folders ORDER BY createdAt ASC")
    fun observeFolders(): Flow<List<SavedFolderEntity>>

    @Query("SELECT * FROM saved_folders ORDER BY createdAt ASC")
    suspend fun getFolders(): List<SavedFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: SavedFolderEntity)

    @Query("DELETE FROM saved_folders WHERE folderId = :folderId")
    suspend fun deleteFolder(folderId: String)

    @Query("SELECT * FROM saved_items ORDER BY createdAt DESC")
    fun observeAllItems(): Flow<List<SavedItemEntity>>

    @Query("SELECT * FROM saved_items WHERE folderId = :folderId ORDER BY createdAt DESC")
    suspend fun getItemsInFolder(folderId: String): List<SavedItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: SavedItemEntity)

    @Query("DELETE FROM saved_items WHERE itemId = :itemId")
    suspend fun deleteItem(itemId: String)

    @Query("DELETE FROM saved_items WHERE folderId = :folderId")
    suspend fun deleteItemsInFolder(folderId: String)
}
