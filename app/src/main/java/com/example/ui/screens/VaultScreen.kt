package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.DownloadRecord
import com.example.data.model.UiState
import com.example.data.model.WatchStatus
import com.example.data.model.WatchlistEntry
import com.example.ui.components.GlassBadge
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonPink
import com.example.ui.theme.ObsidianVoid

private enum class VaultTab(val label: String) {
    WATCHLIST("Watchlist"),
    OFFLINE("Offline Downloads")
}

@Composable
fun VaultScreen(
    watchlistState: UiState<List<WatchlistEntry>>,
    downloadsState: UiState<List<DownloadRecord>>,
    downloadProgressMap: Map<String, Int>,
    usedStorageBytes: Long,
    historyCount: Int = 0,
    onOpenWatchlistItem: (WatchlistEntry) -> Unit,
    onIncrementEpisode: (WatchlistEntry) -> Unit,
    onRemoveWatchlist: (Int) -> Unit,
    onPlayDownload: (DownloadRecord) -> Unit,
    onDeleteDownload: (DownloadRecord) -> Unit
) {
    var selectedSection by remember { mutableStateOf(VaultTab.WATCHLIST) }
    var statusFilter by remember { mutableStateOf<WatchStatus?>(null) }

    val watchlistCount = (watchlistState as? UiState.Success)?.data?.size ?: 0
    val downloadsCount = (downloadsState as? UiState.Success)?.data?.size ?: 0
    val activityPoints = watchlistCount * 5 + historyCount * 10 + downloadsCount * 15

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("vault_screen")
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vault",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Saved watchlist & offline viewing library",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                GlassBadge(text = "$activityPoints PTS", accent = NeonPink)
            }
            Spacer(modifier = Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VaultTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedSection == tab,
                        onClick = { selectedSection = tab },
                        label = { Text(tab.label, fontWeight = FontWeight.SemiBold) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan,
                            selectedLabelColor = ObsidianVoid
                        ),
                        modifier = Modifier.testTag("vault_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }

        if (selectedSection == VaultTab.WATCHLIST) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("All") },
                        shape = CircleShape
                    )
                }
                items(WatchStatus.entries) { status ->
                    FilterChip(
                        selected = statusFilter == status,
                        onClick = { statusFilter = status },
                        label = { Text(status.label) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AuroraViolet,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                        )
                    )
                }
            }

            when (watchlistState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricCyan)
                }
                is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(watchlistState.message, color = MaterialTheme.colorScheme.error)
                }
                is UiState.Success -> {
                    val filtered = watchlistState.data.filter {
                        statusFilter == null || it.status == statusFilter?.key
                    }
                    if (filtered.isEmpty()) {
                        EmptyVaultPlaceholder(
                            icon = Icons.Rounded.Bookmark,
                            title = "Your watchlist is empty",
                            subtitle = "Save anime series or movies from Home, Search, or AI Discovery to keep them saved on this device."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 112.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filtered, key = { it.malId }) { entry ->
                                WatchlistCard(
                                    entry = entry,
                                    onOpen = { onOpenWatchlistItem(entry) },
                                    onIncrement = { onIncrementEpisode(entry) },
                                    onRemove = { onRemoveWatchlist(entry.malId) }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Storage usage card
            LiquidGlassCard(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(NeonEmerald.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Storage, contentDescription = null, tint = NeonEmerald)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Offline Storage Used",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = formatBytes(usedStorageBytes),
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonEmerald
                        )
                    }
                }
            }

            when (downloadsState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricCyan)
                }
                is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(downloadsState.message, color = MaterialTheme.colorScheme.error)
                }
                is UiState.Success -> {
                    if (downloadsState.data.isEmpty()) {
                        EmptyVaultPlaceholder(
                            icon = Icons.Rounded.DownloadDone,
                            title = "No offline episodes yet",
                            subtitle = "Open any anime episode and tap Download to watch smoothly without internet."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 112.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(downloadsState.data, key = { "${it.malId}_${it.episodeNumber}" }) { rec ->
                                val livePct = downloadProgressMap["${rec.malId}_ep${rec.episodeNumber}"] ?: rec.progressPercent
                                DownloadCard(
                                    record = rec,
                                    progressPercent = livePct,
                                    onPlay = { onPlayDownload(rec) },
                                    onDelete = { onDeleteDownload(rec) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchlistCard(
    entry: WatchlistEntry,
    onOpen: () -> Unit,
    onIncrement: () -> Unit,
    onRemove: () -> Unit
) {
    val statusObj = WatchStatus.fromKey(entry.status)
    LiquidGlassCard(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = entry.imageUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 64.dp, height = 88.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                GlassBadge(text = statusObj.label, accent = ElectricCyan)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Ep ${entry.episodesWatched}" + if (entry.episodesTotal > 0) " / ${entry.episodesTotal}" else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (entry.episodesTotal > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (entry.episodesWatched.toFloat() / entry.episodesTotal.toFloat()).coerceIn(0.03f, 1f) },
                        color = ElectricCyan,
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                    )
                }
            }
            IconButton(onClick = onIncrement) {
                Icon(Icons.Rounded.Add, contentDescription = "Increment watched episode", tint = NeonEmerald)
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove from watchlist", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun DownloadCard(
    record: DownloadRecord,
    progressPercent: Int,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    LiquidGlassCard(onClick = onPlay, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = record.imageUrl,
                contentDescription = record.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 60.dp, height = 82.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Episode ${record.episodeNumber} • ${record.quality}",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (record.downloadState == "DOWNLOADING" && progressPercent < 100) {
                    LinearProgressIndicator(
                        progress = { (progressPercent / 100f).coerceIn(0f, 1f) },
                        color = ElectricCyan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Downloading $progressPercent%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "${record.downloadState} • ${formatBytes(record.fileSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (record.downloadState == "COMPLETED") NeonEmerald else MaterialTheme.colorScheme.error
                    )
                }
            }
            IconButton(onClick = onPlay, enabled = record.downloadState == "COMPLETED") {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play offline", tint = ElectricCyan)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete download", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun EmptyVaultPlaceholder(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ElectricCyan.copy(alpha = 0.7f),
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) String.format("%.2f GB", mb / 1024.0) else String.format("%.1f MB", mb)
}
