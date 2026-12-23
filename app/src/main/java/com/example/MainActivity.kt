package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ActiveScreen
import com.example.ui.TeleBrowseViewModel
import com.example.ui.components.AddressBarSection
import com.example.ui.components.BookmarksSheet
import com.example.ui.components.BottomBrowserDock
import com.example.ui.components.BrowserHomeView
import com.example.ui.components.DetectedMediaSheet
import com.example.ui.components.MediaPreviewDialog
import com.example.ui.components.MediaScreen
import com.example.ui.components.PersistentBrowserWebView
import com.example.ui.components.QueueStatusStrip
import com.example.ui.components.TelegramSettingsDrawer
import com.example.ui.components.TopBrowserBar
import com.example.ui.components.TransferQueueSheet
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TelegramCyanBright
import com.example.ui.theme.TeleBrowseTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#101620")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#101620")),
        )
        setContent {
            TeleBrowseTheme {
                TeleBrowseApp()
            }
        }
    }
}

@Composable
fun TeleBrowseApp(viewModel: TeleBrowseViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savedMedia by viewModel.savedMedia.collectAsStateWithLifecycle()
    val filteredMedia by viewModel.filteredMedia.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbars.collect { msg ->
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short,
            )
        }
    }

    // Handle system back inside browser history when viewing a webpage
    BackHandler(enabled = state.activeScreen == ActiveScreen.BROWSER && !state.isHomeVisible && !state.isSettingsDrawerOpen) {
        viewModel.goBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Persistent Top Bar: Download | Download All | Three-Dot Menu (⋮)
            TopBrowserBar(
                activeScreen = state.activeScreen,
                isTelegramReady = state.telegramConfig.isReadyForDownload,
                detectedCount = state.detectedMedia.size,
                savedMediaCount = savedMedia.size,
                activeQueueCount = state.activeJobCount,
                onDownloadClick = viewModel::requestDownloadActive,
                onDownloadAllClick = viewModel::requestDownloadAll,
                onSelectScreen = viewModel::selectScreen,
                onOpenBookmarks = { viewModel.openBookmarksSheet(true) },
                onOpenQueue = { viewModel.expandQueueSheet(true) },
                onOpenSettings = { viewModel.openSettingsDrawer(true) },
            )

            // Live compact queue progress strip
            QueueStatusStrip(
                jobs = state.transferJobs,
                onClick = { viewModel.expandQueueSheet(true) },
            )

            // Address / Search Bar shown in Browser view
            if (state.activeScreen == ActiveScreen.BROWSER) {
                AddressBarSection(
                    addressInput = state.addressInput,
                    currentUrl = state.currentUrl,
                    isHomeVisible = state.isHomeVisible,
                    isLoading = state.isLoading,
                    loadProgress = state.loadProgress,
                    isBookmarked = state.isCurrentBookmarked,
                    bookmarks = bookmarks,
                    history = recentHistory,
                    onAddressChange = viewModel::onAddressInputChange,
                    onSubmitAddress = viewModel::submitAddress,
                    onToggleBookmark = viewModel::toggleCurrentBookmark,
                    onReloadOrStop = viewModel::reloadOrStop,
                )
            }

            // Main Content Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
            ) {
                // Keep WebView alive across Browser/Media switches so playback/state isn't lost
                PersistentBrowserWebView(
                    isVisible = state.activeScreen == ActiveScreen.BROWSER && !state.isHomeVisible,
                    commands = viewModel.commands,
                    onUserAgentReady = viewModel::onWebViewUserAgent,
                    onPageStarted = viewModel::onPageStarted,
                    onPageProgress = viewModel::onPageProgress,
                    onPageFinished = viewModel::onPageFinished,
                    onNetworkMediaSniffed = viewModel::onNetworkMediaSniffed,
                    onDownloadIntercepted = viewModel::onWebViewDownloadIntercepted,
                    onInspectionResult = viewModel::onPageInspectionResult,
                )

                if (state.activeScreen == ActiveScreen.BROWSER && state.isHomeVisible) {
                    BrowserHomeView(
                        bookmarks = bookmarks,
                        recentMedia = savedMedia,
                        isTelegramReady = state.telegramConfig.isReadyForDownload,
                        channelId = state.telegramConfig.channelId,
                        activeSearchEngine = state.quickSearchEngine,
                        onSelectSearchEngine = viewModel::setQuickSearchEngine,
                        onOpenUrl = viewModel::navigateToUrl,
                        onOpenSettings = { viewModel.openSettingsDrawer(true) },
                        onOpenMedia = { viewModel.selectScreen(ActiveScreen.MEDIA) },
                        onOpenBookmarks = { viewModel.openBookmarksSheet(true) },
                    )
                }

                if (state.activeScreen == ActiveScreen.MEDIA) {
                    MediaScreen(
                        items = filteredMedia,
                        totalCount = savedMedia.size,
                        selectedFilter = state.mediaFilter,
                        searchQuery = state.mediaSearchQuery,
                        channelId = state.telegramConfig.channelId,
                        isSyncing = state.isSyncingChannel,
                        syncMessage = state.syncMessage,
                        onBackToBrowser = { viewModel.selectScreen(ActiveScreen.BROWSER) },
                        onSelectFilter = viewModel::setMediaFilter,
                        onSearchChange = viewModel::setMediaSearchQuery,
                        onSyncChannel = viewModel::syncFromTelegramChannel,
                        onPreviewItem = viewModel::openMediaPreview,
                        onOpenInBrowser = viewModel::navigateToUrl,
                        onDeleteItem = viewModel::deleteMediaItem,
                    )
                }
            }

            // Bottom Navigation Dock for Browser view
            if (state.activeScreen == ActiveScreen.BROWSER) {
                BottomBrowserDock(
                    canGoBack = state.canGoBack,
                    canGoForward = state.canGoForward,
                    isHomeVisible = state.isHomeVisible,
                    detectedCount = state.detectedMedia.size,
                    onBack = viewModel::goBack,
                    onForward = viewModel::goForward,
                    onHome = viewModel::goHome,
                    onOpenDetected = { viewModel.openDetectedSheet(true) },
                    onOpenSettings = { viewModel.openSettingsDrawer(true) },
                )
            }
        }

        // Snackbar Host floating cleanly above bottom bar
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 68.dp, start = 16.dp, end = 16.dp),
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                actionColor = TelegramCyanBright,
                shape = RoundedCornerShape(14.dp),
            )
        }

        // Minimal slide-over Telegram Settings Drawer
        TelegramSettingsDrawer(
            visible = state.isSettingsDrawerOpen,
            config = state.telegramConfig,
            isUsingEnvToken = state.isUsingEnvToken,
            diagnostic = state.diagnostic,
            onDismiss = { viewModel.openSettingsDrawer(false) },
            onSave = viewModel::saveTelegramConfig,
            onTestConnection = viewModel::testTelegramConnection,
        )
    }

    // Transfer Queue Modal Sheet
    if (state.isQueueExpanded) {
        TransferQueueSheet(
            jobs = state.transferJobs,
            onRetry = viewModel::retryJob,
            onClearFinished = viewModel::clearFinishedJobs,
            onDismiss = { viewModel.expandQueueSheet(false) },
        )
    }

    // Detected Media Selection Sheet
    if (state.isDetectedSheetOpen) {
        DetectedMediaSheet(
            items = state.detectedMedia,
            onSendSingle = viewModel::sendSingleDetected,
            onSendAll = viewModel::sendAllDetected,
            onSendPageLink = viewModel::sendCurrentPageLink,
            onDismiss = { viewModel.openDetectedSheet(false) },
        )
    }

    // Bookmarks Management Sheet
    if (state.isBookmarksSheetOpen) {
        BookmarksSheet(
            bookmarks = bookmarks,
            currentUrl = if (state.isHomeVisible) "" else state.currentUrl,
            currentTitle = if (state.isHomeVisible) "" else state.pageTitle,
            onOpenUrl = viewModel::navigateToUrl,
            onAddBookmark = viewModel::addBookmark,
            onDeleteBookmark = viewModel::deleteBookmark,
            onDismiss = { viewModel.openBookmarksSheet(false) },
        )
    }

    // Media Preview & Streaming Player Dialog
    state.previewMedia?.let { previewItem ->
        MediaPreviewDialog(
            item = previewItem,
            streamUrl = state.resolvedPreviewUrl,
            isResolving = state.isResolvingPreview,
            errorText = state.previewError,
            onDismiss = viewModel::closeMediaPreview,
            onOpenInBrowser = viewModel::navigateToUrl,
        )
    }
}
