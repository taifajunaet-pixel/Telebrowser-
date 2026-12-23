package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CheckStatus
import com.example.data.ConnectionDiagnostic
import com.example.data.DetectedMediaItem
import com.example.data.MediaType
import com.example.data.TelegramConfig
import com.example.data.TransferJob
import com.example.data.TransferStatus
import com.example.data.extractDomain
import com.example.data.local.BookmarkEntity
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.TelegramCyan
import com.example.ui.theme.TelegramCyanBright
import com.example.ui.theme.TelegramCyanContainer
import com.example.ui.theme.TelegramCyanDark

@Composable
fun TelegramSettingsDrawer(
    visible: Boolean,
    config: TelegramConfig,
    isUsingEnvToken: Boolean,
    diagnostic: ConnectionDiagnostic,
    onDismiss: () -> Unit,
    onSave: (TelegramConfig) -> Unit,
    onTestConnection: (TelegramConfig) -> Unit,
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .clickable(onClick = onDismiss),
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(initialOffsetX = { it }),
            exit = slideOutHorizontally(targetOffsetX = { it }),
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            var token by remember(config, visible) { mutableStateOf(config.botToken) }
            var channelId by remember(config, visible) { mutableStateOf(config.channelId) }
            var chatId by remember(config, visible) { mutableStateOf(config.chatId) }
            var sendLogs by remember(config, visible) { mutableStateOf(config.sendChatLogs) }
            var fallbackLink by remember(config, visible) { mutableStateOf(config.fallbackToLinkOnBlock) }
            var tokenVisible by remember { mutableStateOf(false) }

            val draft = TelegramConfig(
                botToken = token,
                channelId = channelId,
                chatId = chatId,
                sendChatLogs = sendLogs,
                fallbackToLinkOnBlock = fallbackLink,
            )

            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.88f)
                    .widthIn(max = 380.dp)
                    .testTag("settings_drawer"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Telegram Settings",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Direct Bot API · No external server",
                                style = MaterialTheme.typography.labelSmall,
                                color = TelegramCyanBright,
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_settings_drawer"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_close),
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val fieldColors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TelegramCyan,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            cursorColor = TelegramCyan,
                            focusedLabelColor = TelegramCyanBright,
                        )

                        OutlinedTextField(
                            value = token,
                            onValueChange = { token = it },
                            label = { Text("Bot Token") },
                            placeholder = { Text("123456:ABC-DEF…") },
                            supportingText = {
                                Text(
                                    if (isUsingEnvToken && token == config.botToken) {
                                        "Loaded from TELEGRAM_BOT_TOKEN secret"
                                    } else {
                                        "Stored locally on device or via AI Studio Secrets"
                                    },
                                )
                            },
                            visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { tokenVisible = !tokenVisible }) {
                                    Icon(
                                        imageVector = if (tokenVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = stringResource(R.string.cd_toggle_token_visibility),
                                    )
                                }
                            },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_bot_token"),
                        )

                        OutlinedTextField(
                            value = channelId,
                            onValueChange = { channelId = it },
                            label = { Text("Channel ID (Downloads)") },
                            placeholder = { Text("-1003612328716") },
                            supportingText = {
                                Text("Add your bot as Admin with Post Messages permission.")
                            },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_channel_id"),
                        )

                        OutlinedTextField(
                            value = chatId,
                            onValueChange = { chatId = it },
                            label = { Text("Chat ID (Status Logs)") },
                            placeholder = { Text("Your user or group chat ID") },
                            supportingText = {
                                Text("Tip: Bots cannot message themselves. Use your personal Telegram User ID or group ID.")
                            },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_chat_id"),
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Send status logs to Chat ID", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Logs SAVED / BLOCKED / FAILED confirmations.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = sendLogs,
                                onCheckedChange = { sendLogs = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = TelegramCyanDark,
                                    checkedTrackColor = TelegramCyan,
                                ),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Fallback to link on CORS/DRM", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Posts the URL to Channel if direct upload is blocked.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = fallbackLink,
                                onCheckedChange = { fallbackLink = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = TelegramCyanDark,
                                    checkedTrackColor = TelegramCyan,
                                ),
                            )
                        }

                        // Connection Diagnostics
                        if (diagnostic.isTesting || diagnostic.botCheck != null || diagnostic.channelCheck != null || diagnostic.chatCheck != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (diagnostic.isTesting) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                color = TelegramCyan,
                                                strokeWidth = 2.dp,
                                            )
                                            Text("Testing Telegram Bot API…", style = MaterialTheme.typography.bodySmall)
                                        }
                                    } else {
                                        diagnostic.botCheck?.let { DiagnosticRow(it) }
                                        diagnostic.channelCheck?.let { DiagnosticRow(it) }
                                        diagnostic.chatCheck?.let { DiagnosticRow(it) }
                                    }
                                }
                            }
                        }

                        // Note about 50MB Bot API limit
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Telegram Bot API limit: direct uploads up to 50 MB. Larger files, DRM streams, and CORS-blocked hosts report status clearly and optionally post a link message.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onTestConnection(draft) },
                            enabled = !diagnostic.isTesting,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("test_connection_button"),
                        ) {
                            Text("Test", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = {
                                onSave(draft)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TelegramCyan,
                                contentColor = TelegramCyanDark,
                            ),
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 48.dp)
                                .testTag("save_settings_button"),
                        ) {
                            Text("Save Settings", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(status: CheckStatus) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (status.ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = if (status.ok) EmeraldSignal else AmberAlert,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(16.dp),
        )
        Column {
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelMedium,
                color = if (status.ok) EmeraldSignal else AmberAlert,
            )
            Text(
                text = status.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun QueueStatusStrip(
    jobs: List<TransferJob>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (jobs.isEmpty()) return
    val active = jobs.firstOrNull {
        it.status == TransferStatus.FETCHING || it.status == TransferStatus.UPLOADING || it.status == TransferStatus.QUEUED
    }
    val completed = jobs.count { it.status == TransferStatus.SAVED || it.status == TransferStatus.LINK_SENT }
    val blocked = jobs.count { it.status == TransferStatus.BLOCKED || it.status == TransferStatus.FAILED }

    Surface(
        onClick = onClick,
        color = when {
            active != null -> TelegramCyanContainer
            blocked > 0 && completed == 0 -> CoralContainer
            blocked > 0 -> AmberContainer
            else -> EmeraldContainer
        },
        modifier = modifier
            .fillMaxWidth()
            .testTag("queue_status_strip"),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when {
                    active != null -> CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        color = TelegramCyanBright,
                        strokeWidth = 2.dp,
                    )
                    blocked > 0 -> Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = if (completed == 0) CoralError else AmberAlert,
                        modifier = Modifier.size(16.dp),
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = EmeraldSignal,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = if (active != null) {
                        "${active.status.label}: ${active.item.title}"
                    } else {
                        "Telegram Queue: $completed sent" + (if (blocked > 0) " · $blocked blocked/failed" else "")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Details",
                    style = MaterialTheme.typography.labelSmall,
                    color = TelegramCyanBright,
                )
            }
            if (active != null) {
                LinearProgressIndicator(
                    progress = { active.progress.coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = TelegramCyanBright,
                    trackColor = Color.Transparent,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferQueueSheet(
    jobs: List<TransferJob>,
    onRetry: (TransferJob) -> Unit,
    onClearFinished: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Telegram Transfer Queue", style = MaterialTheme.typography.titleLarge)
                if (jobs.any { it.status != TransferStatus.QUEUED && it.status != TransferStatus.FETCHING && it.status != TransferStatus.UPLOADING }) {
                    TextButton(onClick = onClearFinished) {
                        Text("Clear done", color = TelegramCyanBright)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (jobs.isEmpty()) {
                Text(
                    text = "No transfers queued yet. Tap Download or Download All on any webpage.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(jobs, key = { it.id }) { job ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = job.item.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${job.item.mediaType.label} · ${job.status.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when (job.status) {
                                                TransferStatus.SAVED -> EmeraldSignal
                                                TransferStatus.LINK_SENT, TransferStatus.BLOCKED -> AmberAlert
                                                TransferStatus.FAILED -> CoralError
                                                else -> TelegramCyanBright
                                            },
                                        )
                                    }
                                    if (job.status == TransferStatus.FAILED || job.status == TransferStatus.BLOCKED) {
                                        IconButton(onClick = { onRetry(job) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = "Retry transfer",
                                                tint = TelegramCyanBright,
                                            )
                                        }
                                    }
                                }
                                if (job.detail.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = job.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (job.status == TransferStatus.FETCHING || job.status == TransferStatus.UPLOADING) {
                                    Spacer(Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { job.progress.coerceIn(0.05f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp)),
                                        color = TelegramCyan,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetectedMediaSheet(
    items: List<DetectedMediaItem>,
    onSendSingle: (DetectedMediaItem) -> Unit,
    onSendAll: () -> Unit,
    onSendPageLink: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Detected Media (${items.size})", style = MaterialTheme.typography.titleLarge)
                if (items.isNotEmpty()) {
                    Button(
                        onClick = onSendAll,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelegramCyan,
                            contentColor = TelegramCyanDark,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Send All", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (items.isEmpty()) {
                Text(
                    text = "No videos, audio, images, or downloadable files were detected on this page yet. Start playing a video or save the page link instead.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onSendPageLink()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Send Page Link to Telegram Channel")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(items, key = { it.url }) { item ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (item.isPlaying) TelegramCyan.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = when (item.mediaType) {
                                        MediaType.VIDEO -> Icons.Rounded.Movie
                                        MediaType.AUDIO -> Icons.Rounded.AudioFile
                                        MediaType.PHOTO -> Icons.Rounded.Image
                                        MediaType.LINK -> Icons.Rounded.Link
                                        MediaType.DOCUMENT -> Icons.Rounded.Description
                                    },
                                    contentDescription = item.mediaType.label,
                                    tint = if (item.isDrmOrBlob) AmberAlert else TelegramCyanBright,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = buildString {
                                            append(item.mediaType.label)
                                            if (item.isPlaying) append(" · PLAYING")
                                            if (item.isDrmOrBlob) append(" · CORS/DRM/BLOB")
                                            append(" · ")
                                            append(extractDomain(item.url))
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isDrmOrBlob) AmberAlert else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { onSendSingle(item) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = "Send to Telegram Channel",
                                        tint = TelegramCyanBright,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksSheet(
    bookmarks: List<BookmarkEntity>,
    currentUrl: String,
    currentTitle: String,
    onOpenUrl: (String) -> Unit,
    onAddBookmark: (String, String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var titleInput by remember { mutableStateOf(currentTitle.takeIf { currentUrl.isNotBlank() }.orEmpty()) }
    var urlInput by remember { mutableStateOf(currentUrl) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            Text("Bookmarks", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.weight(0.9f),
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("URL") },
                    singleLine = true,
                    modifier = Modifier.weight(1.3f),
                )
                IconButton(
                    onClick = {
                        if (urlInput.isNotBlank()) {
                            onAddBookmark(titleInput, urlInput)
                            titleInput = ""
                            urlInput = ""
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add bookmark",
                        tint = TelegramCyanBright,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(bookmarks, key = { it.id }) { bm ->
                    Surface(
                        onClick = { onOpenUrl(bm.url) },
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = TelegramCyanBright,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bm.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(bm.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Delete bookmark",
                                    tint = CoralError.copy(alpha = 0.8f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
