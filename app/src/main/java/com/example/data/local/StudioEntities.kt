package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "session_snapshots")
data class SessionSnapshotEntity(
    @PrimaryKey val id: String, // "__autosave__" or unique session id
    val name: String,
    val instVersion: Int,
    val currentInstruction: String,
    val tileCount: Int,
    val upvotedCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val snapshotJson: String
)

@Entity(tableName = "image_cache")
data class ImageCacheEntity(
    @PrimaryKey val cacheId: String,
    val sessionId: String,
    val taskId: String,
    val promptId: String,
    val promptText: String,
    val promptTemplate: String,
    val negativePrompt: String,
    val seed: Long,
    val resolutionKey: String,
    val ver: Int,
    val styleLabel: String?,
    val mediumLabel: String?,
    val filePath: String,
    val upvoted: Boolean,
    val voteCount: Int,
    val starred: Boolean,
    val pinned: Boolean,
    val markState: Int,
    val influenced: Boolean,
    val influenceText: String?,
    val createdAt: Long,
    val lastSeenAt: Long
)

@Entity(tableName = "deep_archive")
data class DeepArchiveEntity(
    @PrimaryKey val cacheId: String,
    val sessionId: String,
    val taskId: String,
    val promptId: String,
    val promptText: String,
    val promptTemplate: String,
    val negativePrompt: String,
    val seed: Long,
    val resolutionKey: String,
    val ver: Int,
    val styleLabel: String?,
    val mediumLabel: String?,
    val filePath: String,
    val upvoted: Boolean,
    val voteCount: Int,
    val starred: Boolean,
    val markState: Int,
    val influenced: Boolean,
    val influenceText: String?,
    val createdAt: Long,
    val archivedAt: Long
)

@Entity(tableName = "saved_folders")
data class SavedFolderEntity(
    @PrimaryKey val folderId: String,
    val name: String,
    val createdAt: Long
)

@Entity(tableName = "saved_items")
data class SavedItemEntity(
    @PrimaryKey val itemId: String,
    val folderId: String,
    val cacheId: String?,
    val promptText: String,
    val promptTemplate: String,
    val negativePrompt: String,
    val seed: Long,
    val resolutionKey: String,
    val styleLabel: String?,
    val mediumLabel: String?,
    val rating: Int,
    val notes: String,
    val filePath: String,
    val createdAt: Long
)
