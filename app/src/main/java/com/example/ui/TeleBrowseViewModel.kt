package com.example.ui

import android.app.Application
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActiveScreen
import com.example.data.ConnectionDiagnostic
import com.example.data.DetectedMediaItem
import com.example.data.MediaType
import com.example.data.TeleBrowseRepository
import com.example.data.TelegramApiClient
import com.example.data.TelegramConfig
import com.example.data.TelegramConfigStore
import com.example.data.TransferJob
import com.example.data.TransferStatus
import com.example.data.extractDomain
import com.example.data.isSafeWebUrl
import com.example.data.local.AppDatabase
import com.example.data.local.BookmarkEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.MediaItemEntity
import com.example.data.sanitizeTelegramToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.UUID

data class BrowserUiState(
    val activeScreen: ActiveScreen = ActiveScreen.BROWSER,
    val isHomeVisible: Boolean = true,
    val currentUrl: String = "",
    val addressInput: String = "",
    val pageTitle: String = "TeleBrowse",
    val isLoading: Boolean = false,
    val loadProgress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isCurrentBookmarked: Boolean = false,
    val detectedMedia: List<DetectedMediaItem> = emptyList(),
    val transferJobs: List<TransferJob> = emptyList(),
    val isQueueExpanded: Boolean = false,
    val isDetectedSheetOpen: Boolean = false,
    val isBookmarksSheetOpen: Boolean = false,
    val isSettingsDrawerOpen: Boolean = false,
    val telegramConfig: TelegramConfig = TelegramConfig(),
    val isUsingEnvToken: Boolean = false,
    val diagnostic: ConnectionDiagnostic = ConnectionDiagnostic(),
    val mediaFilter: MediaType? = null,
    val mediaSearchQuery: String = "",
    val isSyncingChannel: Boolean = false,
    val syncMessage: String? = null,
    val previewMedia: MediaItemEntity? = null,
    val resolvedPreviewUrl: String? = null,
    val isResolvingPreview: Boolean = false,
    val previewError: String? = null,
    val quickSearchEngine: String = "https://duckduckgo.com/?q=",
    val webUserAgent: String = "",
) {
    val activeJobCount: Int
        get() = transferJobs.count {
            it.status == TransferStatus.QUEUED ||
                it.status == TransferStatus.FETCHING ||
                it.status == TransferStatus.UPLOADING
        }
    val completedJobCount: Int
        get() = transferJobs.count {
            it.status == TransferStatus.SAVED || it.status == TransferStatus.LINK_SENT
        }
    val failedOrBlockedCount: Int
        get() = transferJobs.count {
            it.status == TransferStatus.BLOCKED || it.status == TransferStatus.FAILED
        }
}

sealed class BrowserCommand {
    data class LoadUrl(val url: String) : BrowserCommand()
    data object GoBack : BrowserCommand()
    data object GoForward : BrowserCommand()
    data object Reload : BrowserCommand()
    data object Stop : BrowserCommand()
    data class InspectPage(val action: InspectPurpose) : BrowserCommand()
}

enum class InspectPurpose {
    PASSIVE,
    DOWNLOAD_ACTIVE,
    DOWNLOAD_ALL,
}

class TeleBrowseViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val configStore = TelegramConfigStore(application)
    private val telegramClient = TelegramApiClient(application)
    private val repository = TeleBrowseRepository(database, configStore, telegramClient)

    private val _uiState = MutableStateFlow(
        BrowserUiState(
            telegramConfig = configStore.load(),
            isUsingEnvToken = configStore.isUsingEnvToken(),
        ),
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    val savedMedia: StateFlow<List<MediaItemEntity>> = repository.savedMedia
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredMedia: StateFlow<List<MediaItemEntity>> = combine(
        savedMedia,
        _uiState,
    ) { items, state ->
        val query = state.mediaSearchQuery.trim().lowercase()
        items.filter { item ->
            val typeOk = state.mediaFilter == null || item.mediaType == state.mediaFilter.name
            val queryOk = query.isEmpty() ||
                item.title.lowercase().contains(query) ||
                item.sourceUrl.lowercase().contains(query) ||
                item.caption.lowercase().contains(query)
            typeOk && queryOk
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarks: StateFlow<List<BookmarkEntity>> = repository.bookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentHistory: StateFlow<List<HistoryEntity>> = repository.recentHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _commands = MutableSharedFlow<BrowserCommand>(extraBufferCapacity = 16)
    val commands = _commands.asSharedFlow()

    private val _snackbars = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbars = _snackbars.asSharedFlow()

    // Passive network-sniffed media URLs per page session
    private val sniffedMediaMap = linkedMapOf<String, DetectedMediaItem>()
    private var lastDomMedia: List<DetectedMediaItem> = emptyList()
    private var queueWorkerJob: Job? = null

    init {
        viewModelScope.launch {
            bookmarks.collect { list ->
                val url = _uiState.value.currentUrl
                _uiState.update { it.copy(isCurrentBookmarked = url.isNotBlank() && list.any { b -> b.url == url }) }
            }
        }
    }

    fun selectScreen(screen: ActiveScreen) {
        _uiState.update { it.copy(activeScreen = screen) }
    }

    fun openSettingsDrawer(open: Boolean) {
        _uiState.update { it.copy(isSettingsDrawerOpen = open) }
    }

    fun openBookmarksSheet(open: Boolean) {
        _uiState.update { it.copy(isBookmarksSheetOpen = open) }
    }

    fun openDetectedSheet(open: Boolean) {
        _uiState.update { it.copy(isDetectedSheetOpen = open) }
    }

    fun expandQueueSheet(expanded: Boolean) {
        _uiState.update { it.copy(isQueueExpanded = expanded) }
    }

    fun setQuickSearchEngine(urlPrefix: String) {
        _uiState.update { it.copy(quickSearchEngine = urlPrefix) }
    }

    fun onAddressInputChange(text: String) {
        _uiState.update { it.copy(addressInput = text) }
    }

    fun submitAddress(rawInput: String? = null) {
        val text = (rawInput ?: _uiState.value.addressInput).trim()
        if (text.isEmpty()) return
        val target = TeleBrowseRepository.normalizeUrlOrSearch(text, _uiState.value.quickSearchEngine)
        if (target.isEmpty()) {
            emitSnackbar("Blocked unsupported URL scheme.")
            return
        }
        navigateToUrl(target)
    }

    fun navigateToUrl(url: String) {
        if (!isSafeWebUrl(url)) {
            emitSnackbar("Only http:// and https:// links are supported.")
            return
        }
        sniffedMediaMap.clear()
        lastDomMedia = emptyList()
        _uiState.update {
            it.copy(
                activeScreen = ActiveScreen.BROWSER,
                isHomeVisible = false,
                currentUrl = url,
                addressInput = url,
                detectedMedia = emptyList(),
                isBookmarksSheetOpen = false,
            )
        }
        _commands.tryEmit(BrowserCommand.LoadUrl(url))
    }

    fun goHome() {
        _uiState.update {
            it.copy(
                activeScreen = ActiveScreen.BROWSER,
                isHomeVisible = true,
                addressInput = "",
                isLoading = false,
                loadProgress = 0,
            )
        }
    }

    fun goBack() {
        if (_uiState.value.isHomeVisible) return
        if (_uiState.value.canGoBack) {
            _commands.tryEmit(BrowserCommand.GoBack)
        } else {
            goHome()
        }
    }

    fun goForward() {
        if (_uiState.value.isHomeVisible && _uiState.value.currentUrl.isNotBlank()) {
            _uiState.update { it.copy(isHomeVisible = false, addressInput = it.currentUrl) }
        } else {
            _commands.tryEmit(BrowserCommand.GoForward)
        }
    }

    fun reloadOrStop() {
        if (_uiState.value.isHomeVisible) return
        if (_uiState.value.isLoading) {
            _commands.tryEmit(BrowserCommand.Stop)
        } else {
            _commands.tryEmit(BrowserCommand.Reload)
        }
    }

    fun onPageStarted(url: String, canGoBack: Boolean, canGoForward: Boolean) {
        if (url != _uiState.value.currentUrl) {
            sniffedMediaMap.clear()
            lastDomMedia = emptyList()
        }
        _uiState.update {
            it.copy(
                currentUrl = url,
                addressInput = url,
                isLoading = true,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                isCurrentBookmarked = bookmarks.value.any { b -> b.url == url },
            )
        }
    }

    fun onPageProgress(progress: Int) {
        _uiState.update { it.copy(loadProgress = progress, isLoading = progress < 100) }
    }

    fun onPageFinished(url: String, title: String, canGoBack: Boolean, canGoForward: Boolean) {
        val cleanTitle = title.ifBlank { extractDomain(url) }
        _uiState.update {
            it.copy(
                currentUrl = url,
                addressInput = url,
                pageTitle = cleanTitle,
                isLoading = false,
                loadProgress = 100,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                isCurrentBookmarked = bookmarks.value.any { b -> b.url == url },
            )
        }
        viewModelScope.launch {
            repository.recordVisit(url, cleanTitle)
        }
        _commands.tryEmit(BrowserCommand.InspectPage(InspectPurpose.PASSIVE))
    }

    fun onWebViewUserAgent(ua: String) {
        if (ua.isNotBlank()) _uiState.update { it.copy(webUserAgent = ua) }
    }

    fun onNetworkMediaSniffed(url: String, mediaType: MediaType, mimeType: String) {
        if (!isSafeWebUrl(url)) return
        if (sniffedMediaMap.containsKey(url)) return
        val fileName = url.substringBefore("?").substringAfterLast("/").take(72).ifBlank { mediaType.label }
        val item = DetectedMediaItem(
            url = url,
            title = fileName,
            mediaType = mediaType,
            mimeType = mimeType,
            isActive = mediaType == MediaType.VIDEO || mediaType == MediaType.AUDIO,
            sourcePageUrl = _uiState.value.currentUrl,
            sourcePageTitle = _uiState.value.pageTitle,
        )
        sniffedMediaMap[url] = item
        publishCombinedMedia()
    }

    fun onWebViewDownloadIntercepted(url: String, userAgent: String, contentDisposition: String, mimeType: String) {
        if (!isSafeWebUrl(url)) {
            emitSnackbar("Blocked non-web download scheme.")
            return
        }
        val mediaType = when {
            mimeType.startsWith("video/") -> MediaType.VIDEO
            mimeType.startsWith("audio/") -> MediaType.AUDIO
            mimeType.startsWith("image/") -> MediaType.PHOTO
            else -> MediaType.DOCUMENT
        }
        val fileName = extractDispositionFileName(contentDisposition)
            .ifBlank { url.substringBefore("?").substringAfterLast("/") }
            .ifBlank { "Captured file" }

        val item = DetectedMediaItem(
            url = url,
            title = fileName,
            mediaType = mediaType,
            mimeType = mimeType,
            isActive = true,
            sourcePageUrl = _uiState.value.currentUrl,
            sourcePageTitle = _uiState.value.pageTitle,
        )
        emitSnackbar("Local download blocked — routing '$fileName' to Telegram Channel")
        if (!_uiState.value.telegramConfig.isReadyForDownload) {
            _uiState.update { it.copy(isSettingsDrawerOpen = true) }
            emitSnackbar("Set your Bot Token & Channel ID to send '$fileName'")
            return
        }
        enqueueItems(listOf(item))
    }

    fun requestDownloadActive() {
        val state = _uiState.value
        if (state.isHomeVisible || state.currentUrl.isBlank()) {
            emitSnackbar("Open a webpage first to capture active media.")
            return
        }
        if (!state.telegramConfig.isReadyForDownload) {
            _uiState.update { it.copy(isSettingsDrawerOpen = true) }
            emitSnackbar("Configure Bot Token & Channel ID in Telegram Settings.")
            return
        }
        _commands.tryEmit(BrowserCommand.InspectPage(InspectPurpose.DOWNLOAD_ACTIVE))
    }

    fun requestDownloadAll() {
        val state = _uiState.value
        if (state.isHomeVisible || state.currentUrl.isBlank()) {
            emitSnackbar("Open a webpage first to scan for media and links.")
            return
        }
        if (!state.telegramConfig.isReadyForDownload) {
            _uiState.update { it.copy(isSettingsDrawerOpen = true) }
            emitSnackbar("Configure Bot Token & Channel ID in Telegram Settings.")
            return
        }
        _commands.tryEmit(BrowserCommand.InspectPage(InspectPurpose.DOWNLOAD_ALL))
    }

    fun onPageInspectionResult(rawJson: String, purpose: InspectPurpose) {
        val parsed = parseInspectionJson(rawJson)
        lastDomMedia = parsed
        val combined = publishCombinedMedia()

        when (purpose) {
            InspectPurpose.PASSIVE -> Unit
            InspectPurpose.DOWNLOAD_ACTIVE -> handleActiveDownloadSelection(combined)
            InspectPurpose.DOWNLOAD_ALL -> {
                if (combined.isEmpty()) {
                    emitSnackbar("No downloadable media or links detected on this page.")
                } else {
                    enqueueItems(combined)
                    emitSnackbar("Queued ${combined.size} item(s) for Telegram Channel.")
                }
            }
        }
    }

    private fun handleActiveDownloadSelection(items: List<DetectedMediaItem>) {
        if (items.isEmpty()) {
            emitSnackbar("No active media detected on this page. Start playback or check CORS/DRM.")
            return
        }
        val target = items.firstOrNull { it.isPlaying }
            ?: items.firstOrNull { it.isActive && (it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.AUDIO) }
            ?: items.firstOrNull { it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.AUDIO }
            ?: items.singleOrNull()

        if (target != null) {
            if (target.isDrmOrBlob) {
                emitSnackbar(
                    target.restrictionReason.ifBlank {
                        "Active stream is DRM/blob protected — attempting fallback link send."
                    },
                )
            }
            enqueueItems(listOf(target))
        } else {
            _uiState.update { it.copy(isDetectedSheetOpen = true) }
            emitSnackbar("Multiple items found — pick the active media to send.")
        }
    }

    fun sendSingleDetected(item: DetectedMediaItem) {
        if (!_uiState.value.telegramConfig.isReadyForDownload) {
            _uiState.update { it.copy(isSettingsDrawerOpen = true, isDetectedSheetOpen = false) }
            emitSnackbar("Configure Bot Token & Channel ID first.")
            return
        }
        _uiState.update { it.copy(isDetectedSheetOpen = false) }
        enqueueItems(listOf(item))
    }

    fun sendAllDetected() {
        val items = _uiState.value.detectedMedia
        if (items.isEmpty()) return
        if (!_uiState.value.telegramConfig.isReadyForDownload) {
            _uiState.update { it.copy(isSettingsDrawerOpen = true, isDetectedSheetOpen = false) }
            emitSnackbar("Configure Bot Token & Channel ID first.")
            return
        }
        _uiState.update { it.copy(isDetectedSheetOpen = false) }
        enqueueItems(items)
        emitSnackbar("Queued ${items.size} item(s) for Telegram Channel.")
    }

    fun sendCurrentPageLink() {
        val state = _uiState.value
        if (!isSafeWebUrl(state.currentUrl)) return
        if (!state.telegramConfig.isReadyForDownload) {
            _uiState.update { it.copy(isSettingsDrawerOpen = true) }
            return
        }
        enqueueItems(
            listOf(
                DetectedMediaItem(
                    url = state.currentUrl,
                    title = state.pageTitle.ifBlank { extractDomain(state.currentUrl) },
                    mediaType = MediaType.LINK,
                    sourcePageUrl = state.currentUrl,
                    sourcePageTitle = state.pageTitle,
                ),
            ),
        )
    }

    fun enqueueItems(items: List<DetectedMediaItem>) {
        if (items.isEmpty()) return
        val existingUrls = _uiState.value.transferJobs
            .filter {
                it.status == TransferStatus.QUEUED ||
                    it.status == TransferStatus.FETCHING ||
                    it.status == TransferStatus.UPLOADING
            }
            .map { it.item.url }
            .toSet()

        val newJobs = items
            .distinctBy { it.url }
            .filterNot { it.url in existingUrls }
            .map {
                TransferJob(
                    id = UUID.randomUUID().toString(),
                    item = it,
                    status = TransferStatus.QUEUED,
                    progress = 0f,
                    detail = "Waiting in queue…",
                )
            }

        if (newJobs.isEmpty()) {
            emitSnackbar("Those items are already in the active Telegram queue.")
            return
        }

        _uiState.update { it.copy(transferJobs = newJobs + it.transferJobs) }
        startQueueWorkerIfNeeded()
    }

    fun retryJob(job: TransferJob) {
        _uiState.update { state ->
            state.copy(
                transferJobs = state.transferJobs.map {
                    if (it.id == job.id) {
                        it.copy(status = TransferStatus.QUEUED, progress = 0f, detail = "Retrying…")
                    } else {
                        it
                    }
                },
            )
        }
        startQueueWorkerIfNeeded()
    }

    fun clearFinishedJobs() {
        _uiState.update { state ->
            state.copy(
                transferJobs = state.transferJobs.filter {
                    it.status == TransferStatus.QUEUED ||
                        it.status == TransferStatus.FETCHING ||
                        it.status == TransferStatus.UPLOADING
                },
            )
        }
    }

    private fun startQueueWorkerIfNeeded() {
        if (queueWorkerJob?.isActive == true) return
        queueWorkerJob = viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                val nextJob = _uiState.value.transferJobs.lastOrNull { it.status == TransferStatus.QUEUED } ?: break
                val config = _uiState.value.telegramConfig
                val ua = _uiState.value.webUserAgent
                val cookies = try {
                    CookieManager.getInstance().getCookie(nextJob.item.url)
                        ?: CookieManager.getInstance().getCookie(nextJob.item.sourcePageUrl)
                } catch (_: Exception) {
                    null
                }

                val result = telegramClient.sendMediaItem(
                    config = config,
                    item = nextJob.item,
                    cookieHeader = cookies,
                    userAgent = ua,
                ) { status, progress, detail, transferred, total ->
                    updateJob(nextJob.id) {
                        it.copy(
                            status = status,
                            progress = progress,
                            detail = detail,
                            bytesTransferred = transferred,
                            totalBytes = total,
                        )
                    }
                }

                updateJob(nextJob.id) {
                    it.copy(
                        status = result.status,
                        progress = if (result.status == TransferStatus.SAVED || result.status == TransferStatus.LINK_SENT) 1f else 0f,
                        detail = result.detail,
                        telegramMessageId = result.telegramMessageId,
                    )
                }

                if (result.status == TransferStatus.SAVED || result.status == TransferStatus.LINK_SENT) {
                    repository.saveMediaRecord(
                        MediaItemEntity(
                            title = nextJob.item.title,
                            mediaType = if (result.status == TransferStatus.LINK_SENT) MediaType.LINK.name else nextJob.item.mediaType.name,
                            sourceUrl = nextJob.item.url,
                            pageTitle = nextJob.item.sourcePageTitle,
                            pageUrl = nextJob.item.sourcePageUrl,
                            channelId = config.channelId.trim(),
                            telegramMessageId = result.telegramMessageId,
                            telegramFileId = result.telegramFileId,
                            mimeType = result.mimeType.ifBlank { nextJob.item.mimeType },
                            fileSizeBytes = result.fileSizeBytes,
                            thumbnailUrl = nextJob.item.thumbnailUrl,
                            caption = nextJob.item.title,
                            status = result.status.name,
                            note = result.detail,
                            timestampMs = System.currentTimeMillis(),
                        ),
                    )
                }

                // Send concise status confirmation log to Chat ID (if enabled & configured)
                if (config.sendChatLogs && config.hasChat) {
                    val badge = when (result.status) {
                        TransferStatus.SAVED -> "SAVED"
                        TransferStatus.LINK_SENT -> "LINK"
                        TransferStatus.BLOCKED -> "BLOCKED"
                        else -> "FAILED"
                    }
                    val logText = "[$badge] ${nextJob.item.mediaType.label}: ${nextJob.item.title.take(100)}\n" +
                        "Channel: ${config.channelId}\n" +
                        result.detail.take(260)
                    telegramClient.sendStatusLog(config, logText)
                }
            }
        }
    }

    private fun updateJob(id: String, transform: (TransferJob) -> TransferJob) {
        _uiState.update { state ->
            state.copy(
                transferJobs = state.transferJobs.map { if (it.id == id) transform(it) else it },
            )
        }
    }

    fun toggleCurrentBookmark() {
        val state = _uiState.value
        if (state.isHomeVisible || !isSafeWebUrl(state.currentUrl)) return
        viewModelScope.launch {
            val added = repository.toggleBookmark(state.currentUrl, state.pageTitle)
            emitSnackbar(if (added) "Bookmark added." else "Bookmark removed.")
        }
    }

    fun addBookmark(title: String, url: String) {
        viewModelScope.launch {
            repository.addBookmark(title, url)
            emitSnackbar("Bookmark saved.")
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch {
            repository.deleteBookmark(id)
        }
    }

    fun saveTelegramConfig(newConfig: TelegramConfig) {
        val cleaned = newConfig.copy(
            botToken = newConfig.botToken.trim(),
            channelId = newConfig.channelId.trim(),
            chatId = newConfig.chatId.trim(),
        )
        configStore.save(cleaned)
        _uiState.update {
            it.copy(
                telegramConfig = cleaned,
                isUsingEnvToken = configStore.isUsingEnvToken(),
            )
        }
        emitSnackbar("Telegram settings saved.")
    }

    fun testTelegramConnection(draftConfig: TelegramConfig) {
        _uiState.update { it.copy(diagnostic = ConnectionDiagnostic(isTesting = true)) }
        viewModelScope.launch {
            val result = telegramClient.verifyConnection(
                draftConfig.copy(
                    botToken = draftConfig.botToken.trim(),
                    channelId = draftConfig.channelId.trim(),
                    chatId = draftConfig.chatId.trim(),
                ),
            )
            _uiState.update { it.copy(diagnostic = result) }
        }
    }

    fun setMediaFilter(type: MediaType?) {
        _uiState.update { it.copy(mediaFilter = type) }
    }

    fun setMediaSearchQuery(query: String) {
        _uiState.update { it.copy(mediaSearchQuery = query) }
    }

    fun syncFromTelegramChannel() {
        val config = _uiState.value.telegramConfig
        if (!config.isReadyForDownload) {
            _uiState.update { it.copy(isSettingsDrawerOpen = true) }
            emitSnackbar("Configure Bot Token & Channel ID before syncing.")
            return
        }
        _uiState.update { it.copy(isSyncingChannel = true, syncMessage = null) }
        viewModelScope.launch {
            val res = telegramClient.syncChannelPosts(config)
            if (res.error != null) {
                _uiState.update { it.copy(isSyncingChannel = false, syncMessage = res.error) }
            } else {
                val added = repository.mergeSyncedPosts(res.items)
                val message = if (added > 0) "Added $added new post(s) from Telegram Channel." else res.note
                _uiState.update { it.copy(isSyncingChannel = false, syncMessage = message) }
            }
        }
    }

    fun openMediaPreview(item: MediaItemEntity) {
        _uiState.update {
            it.copy(
                previewMedia = item,
                resolvedPreviewUrl = null,
                isResolvingPreview = false,
                previewError = null,
            )
        }
        val config = _uiState.value.telegramConfig
        if (item.telegramFileId.isNotBlank() && config.hasToken &&
            (item.mediaType == MediaType.VIDEO.name || item.mediaType == MediaType.AUDIO.name || item.mediaType == MediaType.PHOTO.name)
        ) {
            _uiState.update { it.copy(isResolvingPreview = true) }
            viewModelScope.launch {
                val result = telegramClient.resolveFileStreamUrl(config, item.telegramFileId)
                result.onSuccess { streamUrl ->
                    _uiState.update {
                        it.copy(resolvedPreviewUrl = streamUrl, isResolvingPreview = false, previewError = null)
                    }
                }.onFailure { err ->
                    val fallback = item.sourceUrl.takeIf { isSafeWebUrl(it) }
                    _uiState.update {
                        it.copy(
                            resolvedPreviewUrl = fallback,
                            isResolvingPreview = false,
                            previewError = if (fallback != null) {
                                "Using original source URL (${(err.message ?: "Telegram file unavailable").sanitizeTelegramToken(config.botToken)})."
                            } else {
                                (err.message ?: "Could not load stream").sanitizeTelegramToken(config.botToken)
                            },
                        )
                    }
                }
            }
        } else if (isSafeWebUrl(item.sourceUrl)) {
            _uiState.update { it.copy(resolvedPreviewUrl = item.sourceUrl) }
        }
    }

    fun closeMediaPreview() {
        _uiState.update {
            it.copy(
                previewMedia = null,
                resolvedPreviewUrl = null,
                isResolvingPreview = false,
                previewError = null,
            )
        }
    }

    fun deleteMediaItem(item: MediaItemEntity, alsoDeleteFromTelegram: Boolean) {
        viewModelScope.launch {
            val tgDeleted = repository.deleteMediaAndTelegramMessage(
                config = _uiState.value.telegramConfig,
                item = item,
                alsoDeleteFromTelegram = alsoDeleteFromTelegram,
            )
            if (_uiState.value.previewMedia?.id == item.id) closeMediaPreview()
            emitSnackbar(
                if (alsoDeleteFromTelegram && tgDeleted) "Removed from library and Telegram Channel."
                else if (alsoDeleteFromTelegram) "Removed locally (Telegram message could not be deleted)."
                else "Removed from Media view.",
            )
        }
    }

    private fun publishCombinedMedia(): List<DetectedMediaItem> {
        val merged = linkedMapOf<String, DetectedMediaItem>()
        for (item in lastDomMedia) {
            merged[item.url] = item
        }
        for ((url, item) in sniffedMediaMap) {
            if (!merged.containsKey(url)) {
                merged[url] = item
            }
        }
        val list = merged.values.sortedWith(
            compareByDescending<DetectedMediaItem> { it.isPlaying }
                .thenByDescending { it.isActive }
                .thenBy {
                    when (it.mediaType) {
                        MediaType.VIDEO -> 0
                        MediaType.AUDIO -> 1
                        MediaType.DOCUMENT -> 2
                        MediaType.PHOTO -> 3
                        MediaType.LINK -> 4
                    }
                },
        )
        _uiState.update { it.copy(detectedMedia = list) }
        return list
    }

    private fun parseInspectionJson(raw: String): List<DetectedMediaItem> {
        val cleaned = raw.trim()
        if (cleaned.isEmpty() || cleaned == "null") return emptyList()
        val unquoted = if (cleaned.startsWith("\"") && cleaned.endsWith("\"")) {
            try {
                org.json.JSONTokener(cleaned).nextValue().toString()
            } catch (_: Exception) {
                return emptyList()
            }
        } else {
            cleaned
        }
        return try {
            val arr = JSONArray(unquoted)
            val list = mutableListOf<DetectedMediaItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                if (url.isBlank()) continue
                val typeStr = obj.optString("mediaType", "DOCUMENT").uppercase()
                val mediaType = try {
                    MediaType.valueOf(typeStr)
                } catch (_: Exception) {
                    MediaType.DOCUMENT
                }
                list.add(
                    DetectedMediaItem(
                        url = url,
                        title = obj.optString("title").ifBlank { url.substringBefore("?").substringAfterLast("/").take(60) },
                        mediaType = mediaType,
                        mimeType = obj.optString("mimeType"),
                        isActive = obj.optBoolean("isActive"),
                        isPlaying = obj.optBoolean("isPlaying"),
                        isDrmOrBlob = obj.optBoolean("isDrmOrBlob"),
                        restrictionReason = obj.optString("reason"),
                        sourcePageUrl = obj.optString("pageUrl").ifBlank { _uiState.value.currentUrl },
                        sourcePageTitle = obj.optString("pageTitle").ifBlank { _uiState.value.pageTitle },
                        thumbnailUrl = obj.optString("thumb"),
                    ),
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun extractDispositionFileName(disposition: String): String {
        val match = Regex("""filename\*?=(?:UTF-8'')?["']?([^"';]+)""", RegexOption.IGNORE_CASE).find(disposition)
        return match?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun emitSnackbar(message: String) {
        _snackbars.tryEmit(message)
    }
}
