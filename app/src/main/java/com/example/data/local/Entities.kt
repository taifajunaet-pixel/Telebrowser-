package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "media_items",
    indices = [
        Index(value = ["channelId", "telegramMessageId"], unique = true),
        Index(value = ["sourceUrl"]),
    ],
)
data class MediaItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val mediaType: String,
    val sourceUrl: String,
    val pageTitle: String = "",
    val pageUrl: String = "",
    val channelId: String = "",
    val telegramMessageId: Long? = null,
    val telegramFileId: String = "",
    val mimeType: String = "",
    val fileSizeBytes: Long = 0L,
    val thumbnailUrl: String = "",
    val caption: String = "",
    val status: String = "SAVED",
    val note: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "bookmarks",
    indices = [Index(value = ["url"], unique = true)],
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val domain: String,
    val category: String = "General",
    val isPinned: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "browser_history",
    indices = [Index(value = ["url"], unique = true)],
)
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val domain: String,
    val visitCount: Int = 1,
    val lastVisitedMs: Long = System.currentTimeMillis(),
)
