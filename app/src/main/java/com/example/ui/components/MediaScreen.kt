package com.example.ui.components

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MediaType
import com.example.data.TransferStatus
import com.example.data.extractDomain
import com.example.data.formatFileSize
import com.example.data.isSafeWebUrl
import com.example.data.local.MediaItemEntity
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TelegramCyan
import com.example.ui.theme.TelegramCyanBright
import com.example.ui.theme.TelegramCyanContainer
import com.example.ui.theme.TelegramCyanDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MediaScreen(
    items: List<MediaItemEntity>,
    totalCount: Int,
    selectedFilter: MediaType?,
    searchQuery: String,
    channelId: String,
    isSyncing: Boolean,
    syncMessage: String?,
    onBackToBrowser: () -> Unit,
    onSelectFilter: (MediaType?) -> Unit,
    onSearchChange: (String) -> Unit,
    onSyncChannel: () -> Unit,
    onPreviewItem: (MediaItemEntity) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onDeleteItem: (MediaItemEntity, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBackToBrowser)

    var pendingDelete by remember { mutableStateOf<MediaItemEntity?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .navigationBarsPadding(),
    ) {
        // Header Row: Channel subtitle + Sync button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Telegram Channel Media",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = if (channelId.isNotBlank()) "Channel $channelId · $totalCount saved" else "Configure Channel ID in Settings",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            Button(
                onClick = onSyncChannel,
                enabled = !isSyncing,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TelegramCyanContainer,
                    contentColor = TelegramCyanBright,
                ),
                border = BorderStroke(1.dp, TelegramCyan.copy(alpha = 0.4f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("sync_channel_button"),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = TelegramCyanBright,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = stringResource(R.string.cd_sync_channel),
                        modifier = Modifier.size(17.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isSyncing) "Syncing" else "Sync",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        // Sync diagnostic feedback banner
        if (!syncMessage.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, TelegramCyan.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp),
            ) {
                Text(
                    text = syncMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                )
            }
        }

        // Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Filter saved media by title or link…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(TelegramCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("media_search_input"),
                )
            }
            if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { onSearchChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                MediaFilterChip("All", selectedFilter == null) { onSelectFilter(null) }
            }
            items(MediaType.entries) { type ->
                MediaFilterChip(type.label, selectedFilter == type) { onSelectFilter(type) }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Media List or Empty State
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(id = R.drawable.img_media_empty),
                        contentDescription = "Empty Telegram media library illustration",
                        modifier = Modifier
                            .fillMaxWidth(0.78f)
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(20.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = if (totalCount == 0) "No media in Channel yet" else "No matching items",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (totalCount == 0) {
                            "Switch to Browser and tap Download or Download All to save web media directly to your Telegram Channel."
                        } else {
                            "Try clearing your filter or search query."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onBackToBrowser,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelegramCyan,
                            contentColor = TelegramCyanDark,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("empty_go_browser_button"),
                    ) {
                        Text("Open Browser", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    MediaItemCard(
                        item = item,
                        onClick = { onPreviewItem(item) },
                        onOpenSource = { onOpenInBrowser(item.pageUrl.ifBlank { item.sourceUrl }) },
                        onDelete = { pendingDelete = item },
                    )
                }
            }
        }
    }

    // Delete confirmation dialog
    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Remove Media Item?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = if (item.telegramMessageId != null) {
                        "Remove \"${item.title}\" from this list only, or also delete message #${item.telegramMessageId} from your Telegram Channel?"
                    } else {
                        "Remove \"${item.title}\" from your Media list?"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteItem(item, false)
                        pendingDelete = null
                    },
                ) { Text("Remove Locally", color = TelegramCyanBright) }
            },
            dismissButton = {
                Row {
                    if (item.telegramMessageId != null) {
                        TextButton(
                            onClick = {
                                onDeleteItem(item, true)
                                pendingDelete = null
                            },
                        ) { Text("Delete from Telegram", color = CoralError) }
                    }
                    TextButton(onClick = { pendingDelete = null }) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
        )
    }
}

@Composable
private fun MediaFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = TelegramCyanContainer,
            selectedLabelColor = TelegramCyanBright,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outline,
            selectedBorderColor = TelegramCyan.copy(alpha = 0.6f),
        ),
    )
}

@Composable
private fun MediaItemCard(
    item: MediaItemEntity,
    onClick: () -> Unit,
    onOpenSource: () -> Unit,
    onDelete: () -> Unit,
) {
    val isLinkOnly = item.status == TransferStatus.LINK_SENT.name || item.mediaType == MediaType.LINK.name
    val icon = when (item.mediaType) {
        MediaType.VIDEO.name -> Icons.Rounded.Movie
        MediaType.AUDIO.name -> Icons.Rounded.AudioFile
        MediaType.PHOTO.name -> Icons.Rounded.Image
        MediaType.LINK.name -> Icons.Rounded.Link
        else -> Icons.Rounded.Description
    }
    val formattedTime = remember(item.timestampMs) { formatTimestamp(item.timestampMs) }

    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("media_card_${item.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Thumbnail / Type tile
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(TelegramCyanContainer),
                contentAlignment = Alignment.Center,
            ) {
                val thumb = item.thumbnailUrl
                if (thumb.isNotBlank() && isSafeWebUrl(thumb)) {
                    AsyncImage(
                        model = thumb,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                    if (item.mediaType == MediaType.VIDEO.name) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play video",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = item.mediaType,
                        tint = TelegramCyanBright,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        color = if (isLinkOnly) AmberContainer else EmeraldContainer,
                        shape = RoundedCornerShape(5.dp),
                    ) {
                        Text(
                            text = item.mediaType,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLinkOnly) AmberAlert else EmeraldSignal,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (item.telegramMessageId != null) {
                        Text(
                            text = "#${item.telegramMessageId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (item.fileSizeBytes > 0L) {
                        Text(
                            text = "· ${formatFileSize(item.fileSizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "$formattedTime · ${if (item.sourceUrl.isNotBlank()) extractDomain(item.sourceUrl) else "Telegram Channel"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onOpenSource,
                enabled = isSafeWebUrl(item.pageUrl.ifBlank { item.sourceUrl }),
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInBrowser,
                    contentDescription = "Open source in browser",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete media item",
                    tint = CoralError.copy(alpha = 0.85f),
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
fun MediaPreviewDialog(
    item: MediaItemEntity,
    streamUrl: String?,
    isResolving: Boolean,
    errorText: String?,
    onDismiss: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
) {
    var playbackError by remember(streamUrl) { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 20.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${item.mediaType}${if (item.telegramMessageId != null) " · Msg #${item.telegramMessageId}" else ""}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TelegramCyanBright,
                        )
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Preview / Player surface (streams directly — zero local device storage!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 190.dp, max = 300.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ObsidianVoid)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        isResolving -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = TelegramCyan, strokeWidth = 2.5.dp)
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "Fetching stream URL from Telegram…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        item.mediaType == MediaType.PHOTO.name && !streamUrl.isNullOrBlank() -> {
                            AsyncImage(
                                model = streamUrl,
                                contentDescription = item.title,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 290.dp),
                                contentScale = ContentScale.Fit,
                            )
                        }
                        (item.mediaType == MediaType.VIDEO.name || item.mediaType == MediaType.AUDIO.name) &&
                            !streamUrl.isNullOrBlank() && playbackError == null -> {
                            StreamingVideoPlayer(
                                streamUrl = streamUrl,
                                onError = { playbackError = it },
                            )
                        }
                        else -> {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = if (playbackError != null) Icons.Rounded.ErrorOutline else Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = if (playbackError != null) AmberAlert else TelegramCyanBright,
                                    modifier = Modifier.size(34.dp),
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = playbackError ?: errorText ?: if (item.mediaType == MediaType.LINK.name) {
                                        "Saved link card in Telegram Channel."
                                    } else {
                                        "Preview unavailable for this document format."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                if (!errorText.isNullOrBlank() && playbackError == null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberAlert,
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Saved ${formatTimestamp(item.timestampMs)}" +
                        (if (item.fileSizeBytes > 0) " · ${formatFileSize(item.fileSizeBytes)}" else "") +
                        (if (item.channelId.isNotBlank()) " · ${item.channelId}" else ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.note.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val targetUrl = item.pageUrl.ifBlank { item.sourceUrl }
                    if (isSafeWebUrl(targetUrl)) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenInBrowser(targetUrl)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Source")
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelegramCyan,
                            contentColor = TelegramCyanDark,
                        ),
                    ) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingVideoPlayer(
    streamUrl: String,
    onError: (String) -> Unit,
) {
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    DisposableEffect(streamUrl) {
        onDispose {
            try {
                videoViewRef?.stopPlayback()
            } catch (_: Exception) {
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            VideoView(ctx).apply {
                val controller = MediaController(ctx)
                controller.setAnchorView(this)
                setMediaController(controller)
                setOnPreparedListener { mp ->
                    mp.isLooping = false
                    start()
                }
                setOnErrorListener { _, what, extra ->
                    onError("Could not stream media inline (code $what/$extra). Try opening source in Browser.")
                    true
                }
                setVideoURI(Uri.parse(streamUrl))
                videoViewRef = this
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
    )
}

private fun formatTimestamp(ms: Long): String {
    return try {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(ms))
    } catch (_: Exception) {
        ""
    }
}
