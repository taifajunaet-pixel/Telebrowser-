package com.example.data

import com.example.data.local.AppDatabase
import com.example.data.local.BookmarkEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.MediaItemEntity
import kotlinx.coroutines.flow.Flow

class TeleBrowseRepository(
    private val database: AppDatabase,
    val configStore: TelegramConfigStore,
    val telegramClient: TelegramApiClient,
) {
    val savedMedia: Flow<List<MediaItemEntity>> = database.mediaItemDao().observeAll()
    val savedMediaCount: Flow<Int> = database.mediaItemDao().observeCount()
    val bookmarks: Flow<List<BookmarkEntity>> = database.bookmarkDao().observeAll()
    val recentHistory: Flow<List<HistoryEntity>> = database.historyDao().observeRecent()

    suspend fun saveMediaRecord(item: MediaItemEntity): Long {
        val msgId = item.telegramMessageId
        if (msgId != null && item.channelId.isNotBlank()) {
            val existing = database.mediaItemDao().findByTelegramMessage(item.channelId, msgId)
            if (existing != null) return existing.id
        }
        return database.mediaItemDao().insert(item)
    }

    suspend fun mergeSyncedPosts(items: List<MediaItemEntity>): Int {
        if (items.isEmpty()) return 0
        val inserted = database.mediaItemDao().insertAllIgnore(items)
        return inserted.count { it > 0L }
    }

    suspend fun deleteLocalMedia(id: Long) {
        database.mediaItemDao().deleteById(id)
    }

    suspend fun deleteMediaAndTelegramMessage(
        config: TelegramConfig,
        item: MediaItemEntity,
        alsoDeleteFromTelegram: Boolean,
    ): Boolean {
        var telegramDeleted = false
        if (alsoDeleteFromTelegram && item.telegramMessageId != null) {
            telegramDeleted = telegramClient.deleteChannelMessage(config, item.telegramMessageId)
        }
        database.mediaItemDao().deleteById(item.id)
        return telegramDeleted
    }

    suspend fun toggleBookmark(url: String, title: String): Boolean {
        val trimmedUrl = url.trim()
        if (!isSafeWebUrl(trimmedUrl)) return false
        val existing = database.bookmarkDao().findByUrl(trimmedUrl)
        return if (existing != null) {
            database.bookmarkDao().deleteByUrl(trimmedUrl)
            false
        } else {
            database.bookmarkDao().upsert(
                BookmarkEntity(
                    title = title.ifBlank { extractDomain(trimmedUrl) }.take(80),
                    url = trimmedUrl,
                    domain = extractDomain(trimmedUrl),
                    category = "Saved",
                    isPinned = false,
                ),
            )
            true
        }
    }

    suspend fun addBookmark(title: String, url: String, category: String = "Saved") {
        val normalized = normalizeUrlOrSearch(url)
        if (!isSafeWebUrl(normalized)) return
        database.bookmarkDao().upsert(
            BookmarkEntity(
                title = title.ifBlank { extractDomain(normalized) }.take(80),
                url = normalized,
                domain = extractDomain(normalized),
                category = category.ifBlank { "Saved" },
                isPinned = false,
            ),
        )
    }

    suspend fun deleteBookmark(id: Long) {
        database.bookmarkDao().deleteById(id)
    }

    suspend fun recordVisit(url: String, title: String) {
        if (!isSafeWebUrl(url)) return
        val existing = database.historyDao().findByUrl(url)
        if (existing != null) {
            database.historyDao().upsert(
                existing.copy(
                    title = title.ifBlank { existing.title }.take(100),
                    visitCount = existing.visitCount + 1,
                    lastVisitedMs = System.currentTimeMillis(),
                ),
            )
        } else {
            database.historyDao().upsert(
                HistoryEntity(
                    title = title.ifBlank { extractDomain(url) }.take(100),
                    url = url,
                    domain = extractDomain(url),
                ),
            )
        }
    }

    companion object {
        fun normalizeUrlOrSearch(input: String, searchEngineUrl: String = "https://duckduckgo.com/?q="): String {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return ""
            val lower = trimmed.lowercase()
            if (lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("file:")) {
                return ""
            }
            if (lower.startsWith("http://") || lower.startsWith("https://")) {
                return trimmed
            }
            val looksLikeHost = !trimmed.contains(" ") &&
                trimmed.contains(".") &&
                !trimmed.startsWith(".") &&
                !trimmed.endsWith(".")
            return if (looksLikeHost) {
                "https://$trimmed"
            } else {
                searchEngineUrl + java.net.URLEncoder.encode(trimmed, "UTF-8")
            }
        }
    }
}
