package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AnimeItem
import com.example.data.model.FreeProvider
import com.example.data.model.FreeSourceResolver
import com.example.data.model.RecentEpisodeItem
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.WatchStatus
import com.example.data.remote.OfficialYouTubeEpisode
import com.example.ui.components.GlassBadge
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SolarAmber
import com.example.ui.viewmodel.CatalogState

@Composable
fun HomeScreen(
    catalog: CatalogState,
    history: List<WatchHistoryEntry>,
    watchlistMalIds: Set<Int>,
    onAnimeClick: (AnimeItem) -> Unit,
    onHistoryClick: (WatchHistoryEntry) -> Unit,
    onPlayOfficialEpisode: (OfficialYouTubeEpisode) -> Unit,
    onWatchNowHero: (AnimeItem) -> Unit,
    onSaveHero: (AnimeItem, WatchStatus) -> Unit,
    onOpenCast: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenOpenStreams: () -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    val prioritizedRecent = remember(catalog.recentEpisodes, watchlistMalIds) {
        catalog.recentEpisodes.sortedByDescending { it.anime.malId in watchlistMalIds }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Top Brand & Cast Bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Brush.linearGradient(listOf(ElectricCyan, AuroraViolet))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = ObsidianVoid,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DABBA TV",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "by Vamsi",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }

                IconButton(
                    onClick = onOpenAi,
                    modifier = Modifier.testTag("home_ai_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Open AI Discovery",
                        tint = AuroraViolet
                    )
                }
                IconButton(
                    onClick = onOpenCast,
                    modifier = Modifier.testTag("home_cast_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cast,
                        contentDescription = "Cast to TV",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("home_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh anime catalog",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        // Auto-sync live airing pill
        if (catalog.newEpisodeBanner != null) {
            item {
                LiquidGlassCard(
                    shape = CircleShape,
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            tint = NeonEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = catalog.newEpisodeBanner,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        val hasAnyAnime = catalog.recentEpisodes.isNotEmpty() ||
            catalog.officialEpisodes.isNotEmpty() ||
            catalog.airingNow.isNotEmpty() ||
            catalog.topSeries.isNotEmpty() ||
            catalog.topMovies.isNotEmpty()

        if (catalog.isLoading && !hasAnyAnime) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = ElectricCyan)
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Syncing live anime catalog...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else if (catalog.errorMessage != null && !hasAnyAnime) {
            item {
                LiquidGlassCard(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Catalog Unavailable",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = catalog.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onRefresh,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid)
                        ) {
                            Text("Retry")
                        }
                    }
                }
            }
        } else {
            // Featured Hero Banner
            val hero = catalog.airingNow.firstOrNull()
                ?: catalog.recentEpisodes.firstOrNull()?.anime
                ?: catalog.topSeries.firstOrNull()
                ?: catalog.topMovies.firstOrNull()
            if (hero != null) {
                item {
                    HeroBannerCard(
                        anime = hero,
                        onOpen = { onAnimeClick(hero) },
                        onWatchNow = { onWatchNowHero(hero) },
                        onSave = { onSaveHero(hero, WatchStatus.PLAN_TO_WATCH) }
                    )
                }
            }

            // Watch Free Inside App — Live official episodes from Muse Asia, Muse India & Ani-One Asia
            if (catalog.officialEpisodes.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Watch Free Inside App",
                        subtitle = "Plays live • Muse & Ani-One"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(catalog.officialEpisodes, key = { "yt_${it.videoId}" }) { ep ->
                            OfficialEpisodeCard(
                                episode = ep,
                                onClick = { onPlayOfficialEpisode(ep) }
                            )
                        }
                    }
                }
            }

            // Free Official Platforms Quick Launch
            item {
                SectionHeader(title = "Free Official Platforms", subtitle = "Direct legal streams")
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(FreeProvider.entries, key = { "prov_${it.key}" }) { provider ->
                        LiquidGlassCard(
                            shape = CircleShape,
                            onClick = {
                                if (provider == FreeProvider.OPEN_LICENSE) {
                                    onOpenOpenStreams()
                                } else {
                                    FreeSourceResolver.openExternalSource(context, provider.homeUrl)
                                }
                            },
                            modifier = Modifier.testTag("home_provider_${provider.key.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (provider == FreeProvider.OPEN_LICENSE) {
                                        Icons.Rounded.PlayArrow
                                    } else {
                                        Icons.Rounded.OpenInNew
                                    },
                                    contentDescription = "Open ${provider.label}",
                                    tint = if (provider == FreeProvider.OPEN_LICENSE) NeonEmerald else ElectricCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = provider.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Just Aired Episodes (Auto-Synced from AniList, watchlist matches first)
            if (prioritizedRecent.isNotEmpty()) {
                item {
                    SectionHeader(title = "Just Aired Episodes", subtitle = "Auto-synced live schedule")
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(prioritizedRecent, key = { "rec_${it.id}" }) { ep ->
                            RecentEpisodeCard(
                                item = ep,
                                isWatchlistMatch = ep.anime.malId in watchlistMalIds,
                                onClick = { onAnimeClick(ep.anime) }
                            )
                        }
                    }
                }
            }

            // Continue Watching from Local History
            if (history.isNotEmpty()) {
                item {
                    SectionHeader(title = "Continue Watching", subtitle = "Saved on device")
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(history, key = { it.malId }) { entry ->
                            ContinueWatchingCard(entry = entry, onClick = { onHistoryClick(entry) })
                        }
                    }
                }
            }

            // Airing Now Carousel
            if (catalog.airingNow.isNotEmpty()) {
                item {
                    SectionHeader(title = "Airing This Season", subtitle = "Auto-updated episodes")
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(catalog.airingNow, key = { "air_${it.malId}" }) { anime ->
                            AnimePosterCard(anime = anime, onClick = { onAnimeClick(anime) })
                        }
                    }
                }
            }

            // Top Anime Movies Carousel
            if (catalog.topMovies.isNotEmpty()) {
                item {
                    SectionHeader(title = "Top Anime Movies", subtitle = "Cinematic features")
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(catalog.topMovies, key = { "mov_${it.malId}" }) { anime ->
                            AnimePosterCard(anime = anime, onClick = { onAnimeClick(anime) })
                        }
                    }
                }
            }

            // Most Popular Series
            if (catalog.topSeries.isNotEmpty()) {
                item {
                    SectionHeader(title = "Popular Series", subtitle = "Global fan favorites")
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(catalog.topSeries, key = { "top_${it.malId}" }) { anime ->
                            AnimePosterCard(anime = anime, onClick = { onAnimeClick(anime) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroBannerCard(
    anime: AnimeItem,
    onOpen: () -> Unit,
    onWatchNow: () -> Unit,
    onSave: () -> Unit
) {
    Box(
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .height(340.dp)
            .clip(RoundedCornerShape(30.dp))
            .border(
                width = 1.2.dp,
                brush = Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.45f), ElectricCyan.copy(alpha = 0.35f), AuroraViolet.copy(alpha = 0.35f))
                ),
                shape = RoundedCornerShape(30.dp)
            )
            .clickable { onOpen() }
            .testTag("hero_banner_card")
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
                            Color.Transparent,
                            ObsidianVoid.copy(alpha = 0.45f),
                            ObsidianVoid.copy(alpha = 0.94f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassBadge(text = "Featured", accent = ElectricCyan)
                if (anime.score != null) {
                    GlassBadge(text = "★ ${anime.displayScore}", accent = SolarAmber)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = anime.bestTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = anime.genres.take(3).joinToString(" • ").ifBlank { anime.type },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onWatchNow,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianVoid
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("hero_watch_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Watch Ep 1", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onSave,
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("hero_save_button")
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Watchlist", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan
        )
    }
}

@Composable
fun AnimePosterCard(
    anime: AnimeItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(142.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .testTag("anime_card_${anime.malId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.70f)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(
                    width = 0.8.dp,
                    color = Color.White.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(20.dp)
                )
        ) {
            AsyncImage(
                model = anime.imageUrl,
                contentDescription = anime.bestTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (anime.score != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(ObsidianVoid.copy(alpha = 0.78f))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = SolarAmber,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = anime.displayScore,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ElectricCyan.copy(alpha = 0.88f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = anime.type,
                    style = MaterialTheme.typography.labelSmall,
                    color = ObsidianVoid,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = anime.bestTitle,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = anime.episodes?.let { "$it Episodes" } ?: (anime.year?.toString() ?: anime.status),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun ContinueWatchingCard(
    entry: WatchHistoryEntry,
    onClick: () -> Unit
) {
    val progress = if (entry.durationSeconds > 0) {
        (entry.positionSeconds.toFloat() / entry.durationSeconds.toFloat()).coerceIn(0.05f, 1f)
    } else 0.15f

    LiquidGlassCard(
        shape = RoundedCornerShape(20.dp),
        onClick = onClick,
        modifier = Modifier.width(236.dp)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = entry.imageUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 58.dp, height = 78.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Episode ${entry.episodeNumber}",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan
                )
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = ElectricCyan,
                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                )
            }
        }
    }
}

@Composable
private fun RecentEpisodeCard(
    item: RecentEpisodeItem,
    isWatchlistMatch: Boolean,
    onClick: () -> Unit
) {
    val nowSec = System.currentTimeMillis() / 1000L
    val diffMinutes = ((nowSec - item.airingAtSeconds) / 60L).coerceAtLeast(1L)
    val timeLabel = when {
        diffMinutes < 60L -> "${diffMinutes}m ago"
        diffMinutes < 1440L -> "${diffMinutes / 60L}h ago"
        else -> "${diffMinutes / 1440L}d ago"
    }

    LiquidGlassCard(
        modifier = Modifier
            .width(244.dp)
            .testTag("recent_episode_${item.anime.malId}_${item.episode}"),
        onClick = onClick,
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = item.anime.imageUrl,
                contentDescription = item.anime.bestTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(56.dp)
                    .height(78.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassBadge(text = "EP ${item.episode} • $timeLabel", accent = NeonEmerald)
                }
                if (isWatchlistMatch) {
                    Spacer(modifier = Modifier.height(4.dp))
                    GlassBadge(text = "WATCHLIST", accent = SolarAmber)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.anime.bestTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.anime.streamingLinks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.anime.streamingLinks.first().site,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun OfficialEpisodeCard(
    episode: OfficialYouTubeEpisode,
    onClick: () -> Unit
) {
    LiquidGlassCard(
        modifier = Modifier
            .width(248.dp)
            .testTag("official_episode_${episode.videoId}"),
        onClick = onClick,
        shape = RoundedCornerShape(20.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(138.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = episode.thumbnailUrl,
                    contentDescription = episode.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    ObsidianVoid.copy(alpha = 0.65f)
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(ElectricCyan.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play ${episode.title} in app",
                        tint = ObsidianVoid,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassBadge(
                        text = episode.tag,
                        accent = if (episode.isFullEpisode) NeonEmerald else AuroraViolet
                    )
                }
            }
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${episode.channelName} • Play in App",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

