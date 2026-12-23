package com.example.data

import android.content.Context
import com.example.data.local.MediaItemEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class TelegramUploadResult(
    val status: TransferStatus,
    val detail: String,
    val telegramMessageId: Long? = null,
    val telegramFileId: String = "",
    val fileSizeBytes: Long = 0L,
    val mimeType: String = "",
)

data class ChannelSyncResult(
    val items: List<MediaItemEntity>,
    val note: String,
    val error: String? = null,
)

class TelegramApiClient(private val context: Context) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun verifyConnection(config: TelegramConfig): ConnectionDiagnostic =
        withContext(Dispatchers.IO) {
            if (!config.hasToken) {
                return@withContext ConnectionDiagnostic(
                    isTesting = false,
                    botCheck = CheckStatus(false, "Bot Token", "Missing token. Enter it here or set TELEGRAM_BOT_TOKEN in Secrets."),
                    testedAtMs = System.currentTimeMillis(),
                )
            }

            val botCheck = try {
                val resp = apiGet(config.botToken, "getMe")
                if (resp.optBoolean("ok")) {
                    val bot = resp.optJSONObject("result")
                    val username = bot?.optString("username").orEmpty()
                    val name = bot?.optString("first_name").orEmpty()
                    CheckStatus(true, "Bot Connected", "$name (@$username)")
                } else {
                    CheckStatus(
                        false,
                        "Bot Auth Failed",
                        friendlyTelegramError(resp.optString("description"), resp.optInt("error_code"), config.botToken),
                    )
                }
            } catch (e: Exception) {
                CheckStatus(false, "Bot Unreachable", (e.message ?: "Network error").sanitizeTelegramToken(config.botToken))
            }

            val channelCheck = if (!config.hasChannel) {
                CheckStatus(false, "Channel ID", "No Channel ID set.")
            } else {
                try {
                    val encoded = URLEncoder.encode(config.channelId.trim(), "UTF-8")
                    val resp = apiGet(config.botToken, "getChat?chat_id=$encoded")
                    if (resp.optBoolean("ok")) {
                        val chat = resp.optJSONObject("result")
                        val title = chat?.optString("title").orEmpty().ifBlank { config.channelId }
                        val type = chat?.optString("type").orEmpty()
                        CheckStatus(true, "Channel Ready", "$title ($type)")
                    } else {
                        CheckStatus(
                            false,
                            "Channel Access Failed",
                            friendlyTelegramError(resp.optString("description"), resp.optInt("error_code"), config.botToken),
                        )
                    }
                } catch (e: Exception) {
                    CheckStatus(false, "Channel Error", (e.message ?: "Network error").sanitizeTelegramToken(config.botToken))
                }
            }

            val chatCheck = if (!config.hasChat) {
                CheckStatus(false, "Chat Log ID", "Optional — add your personal User/Group ID for status logs.")
            } else {
                try {
                    val resp = apiPostJson(
                        config.botToken,
                        "sendMessage",
                        JSONObject()
                            .put("chat_id", config.chatId.trim())
                            .put("text", "TeleBrowse connected. Status logs will appear here.")
                            .put("disable_notification", true),
                    )
                    if (resp.optBoolean("ok")) {
                        CheckStatus(true, "Chat Logs Active", "Test log delivered to ${config.chatId}")
                    } else {
                        CheckStatus(
                            false,
                            "Chat Log Failed",
                            friendlyTelegramError(resp.optString("description"), resp.optInt("error_code"), config.botToken),
                        )
                    }
                } catch (e: Exception) {
                    CheckStatus(false, "Chat Log Error", (e.message ?: "Network error").sanitizeTelegramToken(config.botToken))
                }
            }

            ConnectionDiagnostic(
                isTesting = false,
                botCheck = botCheck,
                channelCheck = channelCheck,
                chatCheck = chatCheck,
                testedAtMs = System.currentTimeMillis(),
            )
        }

    suspend fun sendMediaItem(
        config: TelegramConfig,
        item: DetectedMediaItem,
        cookieHeader: String?,
        userAgent: String?,
        onProgress: (TransferStatus, Float, String, Long, Long) -> Unit,
    ): TelegramUploadResult = withContext(Dispatchers.IO) {
        if (!config.isReadyForDownload) {
            return@withContext TelegramUploadResult(
                status = TransferStatus.FAILED,
                detail = "Configure Bot Token and Channel ID in Telegram Settings first.",
            )
        }

        val caption = buildCaption(item)

        // Check for DRM / MediaSource blob / unsupported streams first
        if (item.isDrmOrBlob || !isSafeWebUrl(item.url)) {
            val reason = item.restrictionReason.ifBlank {
                when {
                    item.url.startsWith("blob:") ->
                        "Stream uses a browser-only blob:/MSE buffer (often protected or segmented). Direct Bot API upload is blocked."
                    item.url.startsWith("data:") ->
                        "Inline data URI is not downloadable via remote URL."
                    else ->
                        "Protected or unsupported stream format."
                }
            }
            if (config.fallbackToLinkOnBlock && isSafeWebUrl(item.sourcePageUrl)) {
                onProgress(TransferStatus.UPLOADING, 0.7f, "Blocked stream — sending page link to Channel", 0L, -1L)
                val fallback = sendLinkMessage(
                    config = config,
                    title = item.title,
                    linkUrl = item.sourcePageUrl,
                    note = "Protected/DRM/blob media detected. Original page link saved instead.",
                )
                return@withContext if (fallback.status == TransferStatus.LINK_SENT) {
                    fallback.copy(detail = "$reason Page link saved to Channel.")
                } else {
                    TelegramUploadResult(TransferStatus.BLOCKED, reason)
                }
            }
            return@withContext TelegramUploadResult(TransferStatus.BLOCKED, reason)
        }

        // HLS / DASH playlists can't be uploaded as single mp4 files by Bot API directly
        val lowerUrl = item.url.lowercase()
        if (lowerUrl.contains(".m3u8") || lowerUrl.contains(".mpd")) {
            val reason = "Segmented stream (${if (lowerUrl.contains(".m3u8")) "HLS .m3u8" else "DASH .mpd"}) cannot be merged without a server."
            if (config.fallbackToLinkOnBlock) {
                onProgress(TransferStatus.UPLOADING, 0.75f, "Segmented stream — sending stream link to Channel", 0L, -1L)
                val fallback = sendLinkMessage(
                    config = config,
                    title = item.title,
                    linkUrl = item.url,
                    note = "$reason\nSource: ${item.sourcePageUrl}",
                )
                return@withContext if (fallback.status == TransferStatus.LINK_SENT) {
                    fallback.copy(detail = "$reason Stream link saved to Channel.")
                } else {
                    TelegramUploadResult(TransferStatus.BLOCKED, reason)
                }
            }
            return@withContext TelegramUploadResult(TransferStatus.BLOCKED, reason)
        }

        if (item.mediaType == MediaType.LINK) {
            onProgress(TransferStatus.UPLOADING, 0.5f, "Posting link card to Channel", 0L, -1L)
            return@withContext sendLinkMessage(
                config = config,
                title = item.title,
                linkUrl = item.url,
                note = "From: ${item.sourcePageTitle.ifBlank { extractDomain(item.sourcePageUrl) }}",
            )
        }

        // Stage 1: Ask Telegram Bot API to fetch the remote URL directly (zero local disk/gallery)
        onProgress(TransferStatus.UPLOADING, 0.25f, "Sending direct URL to Telegram Bot API…", 0L, -1L)
        val directResult = tryDirectTelegramUrlSend(config, item, caption)
        if (directResult.success) {
            onProgress(TransferStatus.SAVED, 1f, "Saved to Telegram Channel", directResult.fileSize, directResult.fileSize)
            return@withContext TelegramUploadResult(
                status = TransferStatus.SAVED,
                detail = "Saved directly via Telegram Bot API",
                telegramMessageId = directResult.messageId,
                telegramFileId = directResult.fileId,
                fileSizeBytes = directResult.fileSize,
                mimeType = directResult.mimeType,
            )
        }

        // Stage 2: Direct fetch in app memory/temporary cache stream -> multipart upload to Telegram
        // (Bypasses referrer/cookie checks that block Telegram's crawler, never saved to device gallery!)
        if (isDisallowedLocalHost(item.url)) {
            return@withContext TelegramUploadResult(
                status = TransferStatus.BLOCKED,
                detail = "Local/private network URL cannot be fetched.",
            )
        }

        onProgress(TransferStatus.FETCHING, 0.3f, "Telegram fetch failed — streaming directly to Bot API…", 0L, -1L)
        var tempFile: File? = null
        try {
            val reqBuilder = Request.Builder()
                .url(item.url)
                .header("User-Agent", userAgent?.takeIf { it.isNotBlank() } ?: DEFAULT_UA)
                .header("Accept", "*/*")
            if (isSafeWebUrl(item.sourcePageUrl)) {
                reqBuilder.header("Referer", item.sourcePageUrl)
                try {
                    val uri = URI(item.sourcePageUrl)
                    val origin = "${uri.scheme}://${uri.authority}"
                    reqBuilder.header("Origin", origin)
                } catch (_: Exception) {
                }
            }
            if (!cookieHeader.isNullOrBlank()) {
                reqBuilder.header("Cookie", cookieHeader)
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val corsHint = when (response.code) {
                        401, 403 -> "Website blocked cross-origin/direct fetch (HTTP ${response.code} — hotlink, auth, or CORS restriction)."
                        451 -> "Media unavailable due to legal/region restriction (HTTP 451)."
                        else -> "Remote server returned HTTP ${response.code}."
                    }
                    return@withContext handleBlockedFallback(config, item, corsHint)
                }

                val body = response.body ?: return@withContext handleBlockedFallback(
                    config,
                    item,
                    "Remote server returned an empty response body.",
                )

                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("text/html") && item.mediaType != MediaType.DOCUMENT) {
                    return@withContext handleBlockedFallback(
                        config,
                        item,
                        "Site returned an HTML gate/login page instead of raw media (cross-origin/session blocked).",
                    )
                }

                val contentLength = body.contentLength()
                if (contentLength > MAX_BOT_UPLOAD_BYTES) {
                    val reason = "File is ${formatFileSize(contentLength)} — exceeds Telegram Bot API's 50 MB direct upload limit."
                    return@withContext handleBlockedFallback(config, item, reason)
                }

                val fileName = deriveFileName(item, contentType)
                // Anonymous temporary stream cache file — deleted unconditionally in finally{}
                tempFile = File.createTempFile("tg_stream_", ".tmp", context.cacheDir)
                var copied = 0L
                val buf = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(tempFile!!).use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            copied += read
                            if (copied > MAX_BOT_UPLOAD_BYTES) {
                                return@withContext handleBlockedFallback(
                                    config,
                                    item,
                                    "Stream exceeded Telegram Bot API's 50 MB direct upload limit.",
                                )
                            }
                            output.write(buf, 0, read)
                            val frac = if (contentLength > 0) {
                                0.3f + 0.35f * (copied.toFloat() / contentLength.toFloat())
                            } else {
                                0.48f
                            }
                            onProgress(
                                TransferStatus.FETCHING,
                                frac.coerceIn(0.3f, 0.65f),
                                "Streaming ${formatFileSize(copied)}${if (contentLength > 0) " / ${formatFileSize(contentLength)}" else ""}",
                                copied,
                                contentLength,
                            )
                        }
                    }
                }

                if (copied == 0L) {
                    return@withContext handleBlockedFallback(config, item, "Fetched media stream was empty.")
                }

                onProgress(
                    TransferStatus.UPLOADING,
                    0.68f,
                    "Uploading ${formatFileSize(copied)} to Telegram Channel…",
                    copied,
                    copied,
                )

                val uploadResp = uploadMultipartFile(
                    config = config,
                    item = item,
                    file = tempFile!!,
                    fileName = fileName,
                    contentType = contentType.ifBlank { item.mimeType.ifBlank { "application/octet-stream" } },
                    caption = caption,
                    onUploadProgress = { uploaded, total ->
                        val frac = 0.68f + 0.30f * (uploaded.toFloat() / total.coerceAtLeast(1L).toFloat())
                        onProgress(
                            TransferStatus.UPLOADING,
                            frac.coerceIn(0.68f, 0.98f),
                            "Uploading ${formatFileSize(uploaded)} / ${formatFileSize(total)}",
                            uploaded,
                            total,
                        )
                    },
                )

                if (uploadResp.success) {
                    onProgress(TransferStatus.SAVED, 1f, "Saved to Telegram Channel", copied, copied)
                    return@withContext TelegramUploadResult(
                        status = TransferStatus.SAVED,
                        detail = "Streamed & saved to Telegram Channel (${formatFileSize(copied)})",
                        telegramMessageId = uploadResp.messageId,
                        telegramFileId = uploadResp.fileId,
                        fileSizeBytes = if (uploadResp.fileSize > 0) uploadResp.fileSize else copied,
                        mimeType = uploadResp.mimeType.ifBlank { contentType },
                    )
                } else {
                    val err = friendlyTelegramError(uploadResp.errorDescription, uploadResp.errorCode, config.botToken)
                    return@withContext TelegramUploadResult(
                        status = TransferStatus.FAILED,
                        detail = "Telegram upload failed: $err",
                    )
                }
            }
        } catch (e: Exception) {
            val cleanMsg = (e.message ?: "Network error").sanitizeTelegramToken(config.botToken)
            val reason = "Direct fetch blocked or failed ($cleanMsg). Direct Telegram error: ${directResult.errorDescription.sanitizeTelegramToken(config.botToken)}"
            return@withContext handleBlockedFallback(config, item, reason)
        } finally {
            try {
                tempFile?.delete()
            } catch (_: Exception) {
            }
        }
    }

    private fun handleBlockedFallback(
        config: TelegramConfig,
        item: DetectedMediaItem,
        reason: String,
    ): TelegramUploadResult {
        if (config.fallbackToLinkOnBlock && isSafeWebUrl(item.url)) {
            val linkResp = sendLinkMessageBlocking(
                config = config,
                title = item.title,
                linkUrl = item.url,
                note = "Direct upload blocked: $reason\nSource: ${item.sourcePageUrl}",
            )
            if (linkResp.status == TransferStatus.LINK_SENT) {
                return linkResp.copy(detail = "$reason Saved direct link to Channel.")
            }
        }
        return TelegramUploadResult(
            status = TransferStatus.BLOCKED,
            detail = reason,
        )
    }

    suspend fun sendLinkMessage(
        config: TelegramConfig,
        title: String,
        linkUrl: String,
        note: String = "",
    ): TelegramUploadResult = withContext(Dispatchers.IO) {
        sendLinkMessageBlocking(config, title, linkUrl, note)
    }

    private fun sendLinkMessageBlocking(
        config: TelegramConfig,
        title: String,
        linkUrl: String,
        note: String,
    ): TelegramUploadResult {
        return try {
            val text = buildString {
                append(title.take(200))
                append("\n")
                append(linkUrl)
                if (note.isNotBlank()) {
                    append("\n\n")
                    append(note.take(600))
                }
            }
            val resp = apiPostJson(
                config.botToken,
                "sendMessage",
                JSONObject()
                    .put("chat_id", config.channelId.trim())
                    .put("text", text)
                    .put("disable_web_page_preview", false),
            )
            if (resp.optBoolean("ok")) {
                val msgId = resp.optJSONObject("result")?.optLong("message_id")
                TelegramUploadResult(
                    status = TransferStatus.LINK_SENT,
                    detail = "Link posted to Telegram Channel",
                    telegramMessageId = msgId,
                )
            } else {
                TelegramUploadResult(
                    status = TransferStatus.FAILED,
                    detail = friendlyTelegramError(resp.optString("description"), resp.optInt("error_code"), config.botToken),
                )
            }
        } catch (e: Exception) {
            TelegramUploadResult(
                status = TransferStatus.FAILED,
                detail = (e.message ?: "Network error").sanitizeTelegramToken(config.botToken),
            )
        }
    }

    suspend fun sendStatusLog(config: TelegramConfig, text: String): Boolean =
        withContext(Dispatchers.IO) {
            if (!config.sendChatLogs || !config.hasToken || !config.hasChat) return@withContext false
            try {
                val resp = apiPostJson(
                    config.botToken,
                    "sendMessage",
                    JSONObject()
                        .put("chat_id", config.chatId.trim())
                        .put("text", text.sanitizeTelegramToken(config.botToken).take(3800))
                        .put("disable_notification", true),
                )
                resp.optBoolean("ok")
            } catch (_: Exception) {
                false
            }
        }

    suspend fun syncChannelPosts(config: TelegramConfig): ChannelSyncResult =
        withContext(Dispatchers.IO) {
            if (!config.isReadyForDownload) {
                return@withContext ChannelSyncResult(
                    items = emptyList(),
                    note = "",
                    error = "Configure Bot Token and Channel ID first.",
                )
            }
            try {
                val allowed = URLEncoder.encode("""["channel_post","edited_channel_post"]""", "UTF-8")
                val resp = apiGet(config.botToken, "getUpdates?limit=100&timeout=0&allowed_updates=$allowed")
                if (!resp.optBoolean("ok")) {
                    return@withContext ChannelSyncResult(
                        items = emptyList(),
                        note = "",
                        error = friendlyTelegramError(resp.optString("description"), resp.optInt("error_code"), config.botToken),
                    )
                }

                val results: JSONArray = resp.optJSONArray("result") ?: JSONArray()
                val normalizedTarget = config.channelId.trim()
                val parsed = mutableListOf<MediaItemEntity>()

                for (i in 0 until results.length()) {
                    val upd = results.optJSONObject(i) ?: continue
                    val post = upd.optJSONObject("channel_post") ?: upd.optJSONObject("edited_channel_post") ?: continue
                    val chat = post.optJSONObject("chat") ?: continue
                    val chatIdStr = chat.optLong("id").toString()
                    val chatUsername = chat.optString("username").takeIf { it.isNotBlank() }?.let { "@$it" }
                    if (chatIdStr != normalizedTarget && (chatUsername == null || !chatUsername.equals(normalizedTarget, ignoreCase = true))) {
                        continue
                    }

                    val entity = parseChannelPost(post, normalizedTarget)
                    if (entity != null) parsed.add(entity)
                }

                val note = if (parsed.isEmpty()) {
                    "No new unacknowledged channel posts found in getUpdates. Telegram Bot API only returns recent posts received while this bot is channel admin (and has no webhook)."
                } else {
                    "Synced ${parsed.size} post(s) from Telegram Channel."
                }
                ChannelSyncResult(items = parsed, note = note)
            } catch (e: Exception) {
                ChannelSyncResult(
                    items = emptyList(),
                    note = "",
                    error = (e.message ?: "Network error").sanitizeTelegramToken(config.botToken),
                )
            }
        }

    suspend fun resolveFileStreamUrl(config: TelegramConfig, fileId: String): Result<String> =
        withContext(Dispatchers.IO) {
            if (!config.hasToken || fileId.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Missing bot token or Telegram file ID"))
            }
            try {
                val encoded = URLEncoder.encode(fileId, "UTF-8")
                val resp = apiGet(config.botToken, "getFile?file_id=$encoded")
                if (resp.optBoolean("ok")) {
                    val path = resp.optJSONObject("result")?.optString("file_path").orEmpty()
                    if (path.isNotBlank()) {
                        Result.success("https://api.telegram.org/file/bot${config.botToken.trim()}/$path")
                    } else {
                        Result.failure(IllegalStateException("Telegram returned no file path"))
                    }
                } else {
                    Result.failure(
                        IllegalStateException(
                            friendlyTelegramError(resp.optString("description"), resp.optInt("error_code"), config.botToken),
                        ),
                    )
                }
            } catch (e: Exception) {
                Result.failure(IllegalStateException((e.message ?: "Network error").sanitizeTelegramToken(config.botToken)))
            }
        }

    suspend fun deleteChannelMessage(config: TelegramConfig, messageId: Long): Boolean =
        withContext(Dispatchers.IO) {
            if (!config.isReadyForDownload) return@withContext false
            try {
                val resp = apiPostJson(
                    config.botToken,
                    "deleteMessage",
                    JSONObject()
                        .put("chat_id", config.channelId.trim())
                        .put("message_id", messageId),
                )
                resp.optBoolean("ok")
            } catch (_: Exception) {
                false
            }
        }

    private fun parseChannelPost(post: JSONObject, channelId: String): MediaItemEntity? {
        val messageId = post.optLong("message_id", 0L).takeIf { it > 0L } ?: return null
        val timestampMs = post.optLong("date", System.currentTimeMillis() / 1000L) * 1000L
        val caption = post.optString("caption").orEmpty()
        val text = post.optString("text").orEmpty()

        val video = post.optJSONObject("video")
        if (video != null) {
            return MediaItemEntity(
                title = video.optString("file_name").ifBlank { caption.lineSequence().firstOrNull().orEmpty() }.ifBlank { "Telegram Video #$messageId" },
                mediaType = MediaType.VIDEO.name,
                sourceUrl = extractFirstUrl(caption),
                channelId = channelId,
                telegramMessageId = messageId,
                telegramFileId = video.optString("file_id"),
                mimeType = video.optString("mime_type", "video/mp4"),
                fileSizeBytes = video.optLong("file_size", 0L),
                caption = caption,
                status = TransferStatus.SAVED.name,
                timestampMs = timestampMs,
            )
        }

        val audio = post.optJSONObject("audio") ?: post.optJSONObject("voice")
        if (audio != null) {
            return MediaItemEntity(
                title = audio.optString("title").ifBlank { audio.optString("file_name") }.ifBlank { caption.lineSequence().firstOrNull().orEmpty() }.ifBlank { "Telegram Audio #$messageId" },
                mediaType = MediaType.AUDIO.name,
                sourceUrl = extractFirstUrl(caption),
                channelId = channelId,
                telegramMessageId = messageId,
                telegramFileId = audio.optString("file_id"),
                mimeType = audio.optString("mime_type", "audio/mpeg"),
                fileSizeBytes = audio.optLong("file_size", 0L),
                caption = caption,
                status = TransferStatus.SAVED.name,
                timestampMs = timestampMs,
            )
        }

        val photos = post.optJSONArray("photo")
        if (photos != null && photos.length() > 0) {
            val largest = photos.optJSONObject(photos.length() - 1)
            if (largest != null) {
                return MediaItemEntity(
                    title = caption.lineSequence().firstOrNull().orEmpty().ifBlank { "Telegram Photo #$messageId" },
                    mediaType = MediaType.PHOTO.name,
                    sourceUrl = extractFirstUrl(caption),
                    channelId = channelId,
                    telegramMessageId = messageId,
                    telegramFileId = largest.optString("file_id"),
                    mimeType = "image/jpeg",
                    fileSizeBytes = largest.optLong("file_size", 0L),
                    caption = caption,
                    status = TransferStatus.SAVED.name,
                    timestampMs = timestampMs,
                )
            }
        }

        val doc = post.optJSONObject("document")
        if (doc != null) {
            return MediaItemEntity(
                title = doc.optString("file_name").ifBlank { caption.lineSequence().firstOrNull().orEmpty() }.ifBlank { "Document #$messageId" },
                mediaType = MediaType.DOCUMENT.name,
                sourceUrl = extractFirstUrl(caption),
                channelId = channelId,
                telegramMessageId = messageId,
                telegramFileId = doc.optString("file_id"),
                mimeType = doc.optString("mime_type", "application/octet-stream"),
                fileSizeBytes = doc.optLong("file_size", 0L),
                caption = caption,
                status = TransferStatus.SAVED.name,
                timestampMs = timestampMs,
            )
        }

        if (text.isNotBlank()) {
            val url = extractFirstUrl(text)
            if (url.isNotBlank()) {
                return MediaItemEntity(
                    title = text.lineSequence().firstOrNull { !it.startsWith("http") }?.take(80).orEmpty().ifBlank { extractDomain(url) },
                    mediaType = MediaType.LINK.name,
                    sourceUrl = url,
                    channelId = channelId,
                    telegramMessageId = messageId,
                    caption = text,
                    status = TransferStatus.LINK_SENT.name,
                    timestampMs = timestampMs,
                )
            }
        }

        return null
    }

    private data class RawApiResult(
        val success: Boolean,
        val messageId: Long? = null,
        val fileId: String = "",
        val fileSize: Long = 0L,
        val mimeType: String = "",
        val errorCode: Int = 0,
        val errorDescription: String = "",
    )

    private fun tryDirectTelegramUrlSend(
        config: TelegramConfig,
        item: DetectedMediaItem,
        caption: String,
    ): RawApiResult {
        val (method, fieldName) = when (item.mediaType) {
            MediaType.VIDEO -> "sendVideo" to "video"
            MediaType.AUDIO -> "sendAudio" to "audio"
            MediaType.PHOTO -> "sendPhoto" to "photo"
            else -> "sendDocument" to "document"
        }
        return try {
            val payload = JSONObject()
                .put("chat_id", config.channelId.trim())
                .put(fieldName, item.url)
                .put("caption", caption)
            if (item.mediaType == MediaType.VIDEO) {
                payload.put("supports_streaming", true)
            }
            val resp = apiPostJson(config.botToken, method, payload)
            extractMediaApiResult(resp, item.mediaType)
        } catch (e: Exception) {
            RawApiResult(
                success = false,
                errorDescription = (e.message ?: "Network error").sanitizeTelegramToken(config.botToken),
            )
        }
    }

    private fun uploadMultipartFile(
        config: TelegramConfig,
        item: DetectedMediaItem,
        file: File,
        fileName: String,
        contentType: String,
        caption: String,
        onUploadProgress: (Long, Long) -> Unit,
    ): RawApiResult {
        val (method, fieldName) = when (item.mediaType) {
            MediaType.VIDEO -> "sendVideo" to "video"
            MediaType.AUDIO -> "sendAudio" to "audio"
            MediaType.PHOTO -> "sendPhoto" to "photo"
            else -> "sendDocument" to "document"
        }
        val mediaType = contentType.toMediaTypeOrNull() ?: "application/octet-stream".toMediaTypeOrNull()
        val total = file.length().coerceAtLeast(1L)
        val streamingBody = object : RequestBody() {
            override fun contentType() = mediaType
            override fun contentLength() = file.length()
            override fun writeTo(sink: BufferedSink) {
                var uploaded = 0L
                val buf = ByteArray(16 * 1024)
                FileInputStream(file).use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        sink.write(buf, 0, read)
                        uploaded += read
                        onUploadProgress(uploaded, total)
                    }
                }
            }
        }

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", config.channelId.trim())
            .addFormDataPart("caption", caption)
            .apply {
                if (item.mediaType == MediaType.VIDEO) {
                    addFormDataPart("supports_streaming", "true")
                }
            }
            .addFormDataPart(fieldName, fileName, streamingBody)
            .build()

        val req = Request.Builder()
            .url("https://api.telegram.org/bot${config.botToken.trim()}/$method")
            .post(multipart)
            .build()

        return client.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            val json = try {
                JSONObject(bodyStr)
            } catch (_: Exception) {
                JSONObject().put("ok", false).put("error_code", resp.code).put("description", "HTTP ${resp.code}")
            }
            extractMediaApiResult(json, item.mediaType)
        }
    }

    private fun extractMediaApiResult(resp: JSONObject, type: MediaType): RawApiResult {
        if (!resp.optBoolean("ok")) {
            return RawApiResult(
                success = false,
                errorCode = resp.optInt("error_code", 0),
                errorDescription = resp.optString("description", "Unknown Telegram error"),
            )
        }
        val result = resp.optJSONObject("result")
        val messageId = result?.optLong("message_id", 0L)?.takeIf { it > 0L }
        var fileId = ""
        var fileSize = 0L
        var mime = ""
        when (type) {
            MediaType.VIDEO -> {
                val obj = result?.optJSONObject("video") ?: result?.optJSONObject("document")
                fileId = obj?.optString("file_id").orEmpty()
                fileSize = obj?.optLong("file_size", 0L) ?: 0L
                mime = obj?.optString("mime_type").orEmpty()
            }
            MediaType.AUDIO -> {
                val obj = result?.optJSONObject("audio") ?: result?.optJSONObject("document")
                fileId = obj?.optString("file_id").orEmpty()
                fileSize = obj?.optLong("file_size", 0L) ?: 0L
                mime = obj?.optString("mime_type").orEmpty()
            }
            MediaType.PHOTO -> {
                val arr = result?.optJSONArray("photo")
                val obj = if (arr != null && arr.length() > 0) arr.optJSONObject(arr.length() - 1) else result?.optJSONObject("document")
                fileId = obj?.optString("file_id").orEmpty()
                fileSize = obj?.optLong("file_size", 0L) ?: 0L
                mime = "image/jpeg"
            }
            else -> {
                val obj = result?.optJSONObject("document")
                fileId = obj?.optString("file_id").orEmpty()
                fileSize = obj?.optLong("file_size", 0L) ?: 0L
                mime = obj?.optString("mime_type").orEmpty()
            }
        }
        return RawApiResult(
            success = true,
            messageId = messageId,
            fileId = fileId,
            fileSize = fileSize,
            mimeType = mime,
        )
    }

    private fun apiGet(token: String, endpointAndQuery: String): JSONObject {
        val req = Request.Builder()
            .url("https://api.telegram.org/bot${token.trim()}/$endpointAndQuery")
            .get()
            .build()
        return client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            try {
                JSONObject(raw)
            } catch (_: Exception) {
                JSONObject().put("ok", false).put("error_code", resp.code).put("description", "HTTP ${resp.code}")
            }
        }
    }

    private fun apiPostJson(token: String, method: String, json: JSONObject): JSONObject {
        val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
        val req = Request.Builder()
            .url("https://api.telegram.org/bot${token.trim()}/$method")
            .post(body)
            .build()
        return client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            try {
                JSONObject(raw)
            } catch (_: Exception) {
                JSONObject().put("ok", false).put("error_code", resp.code).put("description", "HTTP ${resp.code}")
            }
        }
    }

    private fun buildCaption(item: DetectedMediaItem): String {
        val source = item.sourcePageTitle.ifBlank { extractDomain(item.sourcePageUrl) }
        return buildString {
            append(item.title.take(180))
            if (source.isNotBlank()) {
                append("\n")
                append(source.take(120))
            }
            if (isSafeWebUrl(item.url)) {
                append("\n")
                append(item.url.take(400))
            }
        }.take(1000)
    }

    private fun deriveFileName(item: DetectedMediaItem, contentType: String): String {
        val fromUrl = item.url.substringBefore("?").substringAfterLast("/").take(64)
        if (fromUrl.contains(".") && fromUrl.length > 3) {
            return fromUrl.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
        }
        val base = item.title.replace(Regex("""[^A-Za-z0-9_-]"""), "_").take(40).ifBlank { "media" }
        val ext = when {
            contentType.contains("mp4") -> "mp4"
            contentType.contains("webm") -> "webm"
            contentType.contains("mpeg") || contentType.contains("mp3") -> "mp3"
            contentType.contains("ogg") -> "ogg"
            contentType.contains("png") -> "png"
            contentType.contains("webp") -> "webp"
            contentType.contains("jpeg") || contentType.contains("jpg") -> "jpg"
            contentType.contains("gif") -> "gif"
            contentType.contains("pdf") -> "pdf"
            item.mediaType == MediaType.VIDEO -> "mp4"
            item.mediaType == MediaType.AUDIO -> "mp3"
            item.mediaType == MediaType.PHOTO -> "jpg"
            else -> "bin"
        }
        return "$base.$ext"
    }

    private fun extractFirstUrl(text: String): String {
        val match = Regex("""https?://[^\s<>"]+""").find(text)
        return match?.value.orEmpty()
    }

    private fun isDisallowedLocalHost(url: String): Boolean {
        return try {
            val host = URI(url).host?.lowercase() ?: return true
            if (host == "localhost" || host.endsWith(".local") || host == "169.254.169.254") return true
            val addr = InetAddress.getByName(host)
            addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress
        } catch (_: Exception) {
            false
        }
    }

    private fun friendlyTelegramError(description: String, errorCode: Int, token: String): String {
        val clean = description.sanitizeTelegramToken(token)
        val lower = clean.lowercase()
        return when {
            errorCode == 401 || lower.contains("unauthorized") ->
                "Invalid Bot Token (HTTP 401). Double-check your token in Telegram Settings."
            lower.contains("bots can't send messages to bots") ->
                "Chat ID belongs to a bot. Bots cannot message themselves — use your personal Telegram User ID or group ID."
            lower.contains("chat not found") ->
                "Channel/Chat not found. Add the bot as an Admin of the Channel and verify the ID (channels start with -100)."
            lower.contains("not enough rights") || lower.contains("have no rights") ->
                "Bot lacks permission. Grant 'Post Messages' admin permission in the Telegram Channel."
            lower.contains("entity too large") || errorCode == 413 ->
                "File exceeds Telegram Bot API's 50 MB direct upload limit."
            else -> clean.ifBlank { "Telegram API error ($errorCode)" }
        }
    }

    companion object {
        private const val MAX_BOT_UPLOAD_BYTES = 50L * 1024L * 1024L
        private const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
    }
}
