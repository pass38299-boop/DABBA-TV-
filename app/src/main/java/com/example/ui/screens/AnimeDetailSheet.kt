package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AnimeItem
import com.example.data.model.DownloadRecord
import com.example.data.model.EpisodeItem
import com.example.data.model.FreeSourceResolver
import com.example.data.model.WatchStatus
import com.example.data.model.WatchlistEntry
import com.example.data.remote.OfficialYouTubeEpisode
import com.example.data.remote.OfficialYouTubeFeed
import com.example.ui.components.GlassBadge
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SolarAmber

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimeDetailScreen(
    anime: AnimeItem,
    episodes: List<EpisodeItem>,
    episodesLoading: Boolean,
    watchlistEntry: WatchlistEntry?,
    downloads: List<DownloadRecord>,
    downloadProgressMap: Map<String, Int>,
    preferredProviderKeys: Set<String>,
    officialEpisodes: List<OfficialYouTubeEpisode>,
    onBack: () -> Unit,
    onPlayEpisode: (EpisodeItem) -> Unit,
    onPlayOfficialEpisode: (OfficialYouTubeEpisode) -> Unit,
    onPlayTrailerInApp: () -> Unit,
    onExternalWatch: (EpisodeItem, String) -> Unit,
    onDownloadEpisode: (EpisodeItem) -> Unit,
    onSetWatchStatus: (WatchStatus) -> Unit,
    onOpenCast: () -> Unit
) {
    val context = LocalContext.current
    val resolvedSources = remember(anime, preferredProviderKeys) {
        FreeSourceResolver.resolveSources(
            anime = anime,
            preferredProviderKeys = preferredProviderKeys
        )
    }
    val matchingOfficialEpisodes = remember(anime.bestTitle, officialEpisodes) {
        OfficialYouTubeFeed.findMatchingEpisodes(anime.bestTitle, officialEpisodes)
    }
    val hasInAppTrailer = remember(anime.trailerUrl) {
        OfficialYouTubeFeed.extractYouTubeVideoId(anime.trailerUrl) != null
    }
    BackHandler { onBack() }

    LiquidGlassBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("anime_detail_screen"),
            contentPadding = PaddingValues(bottom = 48.dp)
        ) {
            // Hero Poster Header
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                ) {
                    AsyncImage(
                        model = anime.imageUrl,
                        contentDescription = anime.bestTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        ObsidianVoid.copy(alpha = 0.55f),
                                        Color.Transparent,
                                        ObsidianVoid.copy(alpha = 0.85f),
                                        MaterialTheme.colorScheme.background
                                    )
                                )
                            )
                    )

                    // Top controls
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ObsidianVoid.copy(alpha = 0.55f))
                                .testTag("detail_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }
                        IconButton(
                            onClick = onOpenCast,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ObsidianVoid.copy(alpha = 0.55f))
                                .testTag("detail_cast_button")
                        ) {
                            Icon(Icons.Rounded.Cast, contentDescription = "Cast", tint = Color.White)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassBadge(text = anime.type, accent = ElectricCyan)
                            if (anime.score != null) {
                                GlassBadge(text = "★ ${anime.displayScore}", accent = SolarAmber)
                            }
                            if (anime.year != null) {
                                GlassBadge(text = "${anime.year}", accent = AuroraViolet)
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = anime.bestTitle,
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        val metaLine = buildList {
                            anime.studio?.let { add(it) }
                            anime.episodes?.let { add("$it eps") }
                            add(anime.status)
                        }.joinToString(" • ")
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Action Controls
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val primarySource = resolvedSources.firstOrNull()
                        Button(
                            onClick = {
                                val firstEp = episodes.firstOrNull() ?: EpisodeItem(1, "Episode 1")
                                if (primarySource != null) {
                                    onExternalWatch(firstEp, primarySource.label)
                                    FreeSourceResolver.openExternalSource(context, primarySource.url)
                                } else {
                                    onPlayEpisode(firstEp)
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("detail_watch_free_button")
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = primarySource?.let { "Watch on ${it.label}" } ?: "Watch Now",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val firstEp = episodes.firstOrNull() ?: EpisodeItem(1, "Episode 1")
                                onPlayEpisode(firstEp)
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("detail_play_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sample")
                        }
                    }
                    if (!anime.trailerUrl.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                if (hasInAppTrailer) {
                                    onPlayTrailerInApp()
                                } else {
                                    FreeSourceResolver.openExternalSource(context, anime.trailerUrl)
                                }
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("detail_trailer_in_app_button")
                        ) {
                            Icon(
                                imageVector = if (hasInAppTrailer) Icons.Rounded.PlayArrow else Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (hasInAppTrailer) "Watch Official Trailer In-App" else "Watch Official Trailer")
                        }
                    }

                    if (matchingOfficialEpisodes.isNotEmpty()) {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GlassBadge(text = "PLAYS IN APP", accent = NeonEmerald)
                                    Text(
                                        text = "Matching Official Free Episodes",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                matchingOfficialEpisodes.forEach { ytEp ->
                                    OutlinedButton(
                                        onClick = { onPlayOfficialEpisode(ytEp) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("detail_yt_ep_${ytEp.videoId}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Play ${ytEp.title} in app",
                                            tint = NeonEmerald,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "${ytEp.channelName}: ${ytEp.title}",
                                            maxLines = 1,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Watchlist Status Chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WatchStatus.entries.forEach { st ->
                            val isSelected = watchlistEntry?.status == st.key
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSetWatchStatus(st) },
                                label = { Text(st.label) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AuroraViolet,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.testTag("detail_status_${st.key.lowercase()}")
                            )
                        }
                    }

                    // Official & Free Streaming Sources
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Free Official Streaming Sources", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Direct handoff to licensed free tiers & official YouTube channels. Your preferred platforms appear first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                resolvedSources.forEach { source ->
                                    OutlinedButton(
                                        onClick = {
                                            val firstEp = episodes.firstOrNull() ?: EpisodeItem(1, "Episode 1")
                                            onExternalWatch(firstEp, source.label)
                                            FreeSourceResolver.openExternalSource(context, source.url)
                                        },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("detail_source_${source.providerKey.lowercase()}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.OpenInNew,
                                            contentDescription = "Open ${anime.bestTitle} on ${source.label}",
                                            tint = if (source.isDirectOfficial) NeonEmerald else ElectricCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("${source.label} • ${source.badge}")
                                    }
                                }
                            }
                        }
                    }

                    // Synopsis
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Synopsis", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = anime.synopsis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (anime.genres.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    anime.genres.forEach { genre ->
                                        GlassBadge(text = genre, accent = ElectricCyan)
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "Episodes",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            if (episodesLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = ElectricCyan)
                    }
                }
            } else {
                items(episodes, key = { it.number }) { ep ->
                    val dlKey = "${anime.malId}_ep${ep.number}"
                    val activePct = downloadProgressMap[dlKey]
                    val completedDl = downloads.firstOrNull {
                        it.malId == anime.malId && it.episodeNumber == ep.number && it.downloadState == "COMPLETED"
                    }

                    LiquidGlassCard(
                        onClick = { onPlayEpisode(ep) },
                        modifier = Modifier
                            .padding(horizontal = 20.dp, vertical = 6.dp)
                            .fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ElectricCyan.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = ep.number.toString(),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = ElectricCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ep.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val sub = buildList {
                                        ep.aired?.let { add(it) }
                                        if (ep.isFiller) add("Filler")
                                        if (completedDl != null) add("Offline Ready")
                                    }.joinToString(" • ").ifBlank { "HD Stream & Offline Sample" }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (completedDl != null) NeonEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val epSources = FreeSourceResolver.resolveSources(
                                            anime = anime,
                                            episodeNumber = ep.number,
                                            preferredProviderKeys = preferredProviderKeys
                                        )
                                        val target = epSources.firstOrNull()
                                        if (target != null) {
                                            onExternalWatch(ep, target.label)
                                            FreeSourceResolver.openExternalSource(context, target.url)
                                        } else {
                                            onPlayEpisode(ep)
                                        }
                                    },
                                    modifier = Modifier.testTag("episode_open_free_${ep.number}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInNew,
                                        contentDescription = "Watch episode ${ep.number} free on official source",
                                        tint = NeonEmerald
                                    )
                                }
                                IconButton(onClick = { onPlayEpisode(ep) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play open sample for episode ${ep.number}", tint = ElectricCyan)
                                }
                                IconButton(onClick = { onDownloadEpisode(ep) }) {
                                    Icon(
                                        imageVector = if (completedDl != null) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                        contentDescription = "Download episode ${ep.number}",
                                        tint = if (completedDl != null) NeonEmerald else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            if (activePct != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { (activePct / 100f).coerceIn(0f, 1f) },
                                    color = ElectricCyan,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
