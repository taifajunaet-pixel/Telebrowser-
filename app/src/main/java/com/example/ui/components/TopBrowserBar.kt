package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ActiveScreen
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.TelegramCyan
import com.example.ui.theme.TelegramCyanBright
import com.example.ui.theme.TelegramCyanContainer
import com.example.ui.theme.TelegramCyanDark

@Composable
fun TopBrowserBar(
    activeScreen: ActiveScreen,
    isTelegramReady: Boolean,
    detectedCount: Int,
    savedMediaCount: Int,
    activeQueueCount: Int,
    onDownloadClick: () -> Unit,
    onDownloadAllClick: () -> Unit,
    onSelectScreen: (ActiveScreen) -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val statusDotColor by animateColorAsState(
        targetValue = if (isTelegramReady) EmeraldSignal else AmberAlert,
        label = "tg_status_dot",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        ) {
            val showBrandText = maxWidth >= 410.dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Compact brand badge + live Telegram status dot
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(TelegramCyanContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = "TeleBrowse",
                            tint = TelegramCyanBright,
                            modifier = Modifier.size(16.dp),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusDotColor),
                        )
                    }
                    if (showBrandText) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (activeScreen == ActiveScreen.BROWSER) "TeleBrowse" else "Media",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Button 1: Download (active/playing media only)
                FilledTonalButton(
                    onClick = onDownloadClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("download_active_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = TelegramCyanContainer,
                        contentColor = TelegramCyanBright,
                    ),
                    border = BorderStroke(1.dp, TelegramCyan.copy(alpha = 0.38f)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = stringResource(R.string.cd_download_active),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_download),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                // Button 2: Download All (queues all detected media/links)
                Button(
                    onClick = onDownloadAllClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("download_all_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TelegramCyan,
                        contentColor = TelegramCyanDark,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDownload,
                        contentDescription = stringResource(R.string.cd_download_all),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (detectedCount > 0) "Download All ($detectedCount)" else "Download All",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                // Three-Dot Menu (⋮)
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("more_menu_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_menu),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)),
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.menu_browser),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (activeScreen == ActiveScreen.BROWSER) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = null,
                                    tint = if (activeScreen == ActiveScreen.BROWSER) TelegramCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            trailingIcon = {
                                if (activeScreen == ActiveScreen.BROWSER) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = TelegramCyan,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                            onClick = {
                                menuExpanded = false
                                onSelectScreen(ActiveScreen.BROWSER)
                            },
                            modifier = Modifier.testTag("menu_item_browser"),
                        )
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.menu_media),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (activeScreen == ActiveScreen.MEDIA) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                    if (savedMediaCount > 0) {
                                        Surface(
                                            color = TelegramCyanContainer,
                                            shape = RoundedCornerShape(6.dp),
                                        ) {
                                            Text(
                                                text = savedMediaCount.toString(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TelegramCyanBright,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.PermMedia,
                                    contentDescription = null,
                                    tint = if (activeScreen == ActiveScreen.MEDIA) TelegramCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            trailingIcon = {
                                if (activeScreen == ActiveScreen.MEDIA) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = TelegramCyan,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                            onClick = {
                                menuExpanded = false
                                onSelectScreen(ActiveScreen.MEDIA)
                            },
                            modifier = Modifier.testTag("menu_item_media"),
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outline,
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_bookmarks), style = MaterialTheme.typography.bodyMedium) },
                            leadingIcon = { Icon(Icons.Rounded.Bookmark, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                menuExpanded = false
                                onOpenBookmarks()
                            },
                            modifier = Modifier.testTag("menu_item_bookmarks"),
                        )
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(stringResource(R.string.menu_queue), style = MaterialTheme.typography.bodyMedium)
                                    if (activeQueueCount > 0) {
                                        Surface(
                                            color = TelegramCyanContainer,
                                            shape = RoundedCornerShape(6.dp),
                                        ) {
                                            Text(
                                                text = "$activeQueueCount live",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TelegramCyanBright,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                            },
                            leadingIcon = { Icon(Icons.Rounded.Queue, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                menuExpanded = false
                                onOpenQueue()
                            },
                            modifier = Modifier.testTag("menu_item_queue"),
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_settings), style = MaterialTheme.typography.bodyMedium) },
                            leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                menuExpanded = false
                                onOpenSettings()
                            },
                            modifier = Modifier.testTag("menu_item_settings"),
                        )
                    }
                }
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outline),
    )
}
