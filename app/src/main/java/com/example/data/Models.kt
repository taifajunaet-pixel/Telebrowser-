package com.example.data

enum class ActiveScreen {
    BROWSER,
    MEDIA,
}

enum class MediaType(val label: String) {
    VIDEO("VIDEO"),
    AUDIO("AUDIO"),
    PHOTO("PHOTO"),
    DOCUMENT("DOCUMENT"),
    LINK("LINK"),
}

enum class TransferStatus(val label: String) {
    QUEUED("Queued"),
    FETCHING("Fetching"),
    UPLOADING("Sending to Telegram"),
    SAVED("Saved"),
    LINK_SENT("Link Sent"),
    BLOCKED("Blocked (CORS/DRM)"),
    FAILED("Failed"),
}

data class DetectedMediaItem(
    val url: String,
    val title: String,
    val mediaType: MediaType,
    val mimeType: String = "",
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val isDrmOrBlob: Boolean = false,
    val restrictionReason: String = "",
    val sourcePageUrl: String = "",
    val sourcePageTitle: String = "",
    val thumbnailUrl: String = "",
    val detectedAtMs: Long = System.currentTimeMillis(),
)

data class TransferJob(
    val id: String,
    val item: DetectedMediaItem,
    val status: TransferStatus = TransferStatus.QUEUED,
    val progress: Float = 0f,
    val detail: String = "",
    val telegramMessageId: Long? = null,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = -1L,
    val startedAtMs: Long = System.currentTimeMillis(),
)

data class TelegramConfig(
    val botToken: String = "",
    val channelId: String = "-1003612328716",
    val chatId: String = "",
    val sendChatLogs: Boolean = true,
    val fallbackToLinkOnBlock: Boolean = true,
) {
    val hasToken: Boolean get() = botToken.isNotBlank()
    val hasChannel: Boolean get() = channelId.isNotBlank()
    val hasChat: Boolean get() = chatId.isNotBlank()
    val isReadyForDownload: Boolean get() = hasToken && hasChannel
}

data class CheckStatus(
    val ok: Boolean,
    val label: String,
    val detail: String,
)

data class ConnectionDiagnostic(
    val isTesting: Boolean = false,
    val botCheck: CheckStatus? = null,
    val channelCheck: CheckStatus? = null,
    val chatCheck: CheckStatus? = null,
    val testedAtMs: Long = 0L,
)

fun String.sanitizeTelegramToken(token: String): String {
    if (token.isBlank()) return this
    return this.replace(token, "[REDACTED_TOKEN]")
        .replace(Regex("""bot\d+:[A-Za-z0-9_-]{20,}"""), "bot[REDACTED_TOKEN]")
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "Unknown size"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(java.util.Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(java.util.Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}

fun extractDomain(url: String): String {
    return try {
        val uri = java.net.URI(url)
        uri.host?.removePrefix("www.") ?: url.take(32)
    } catch (_: Exception) {
        url.removePrefix("https://").removePrefix("http://").substringBefore("/").take(32)
    }
}

fun isSafeWebUrl(url: String): Boolean {
    val lower = url.trim().lowercase()
    return lower.startsWith("https://") || lower.startsWith("http://")
}
