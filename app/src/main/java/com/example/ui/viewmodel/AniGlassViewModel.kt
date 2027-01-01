package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.UserPreferences
import com.example.data.model.AiChatMessage
import com.example.data.model.AiDiscoveryItem
import com.example.data.model.AnimeItem
import com.example.data.model.DownloadRecord
import com.example.data.model.EpisodeItem
import com.example.data.model.FreeProvider
import com.example.data.model.RecentEpisodeItem
import com.example.data.model.SAMPLE_ANIME_STREAMS
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.WatchStatus
import com.example.data.model.WatchlistEntry
import com.example.data.remote.OfficialYouTubeEpisode
import com.example.data.remote.OfficialYouTubeFeed
import com.example.data.repository.AiDiscoveryRepository
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.LocalDataRepository
import com.example.data.repository.OfflineDownloadManager
import com.example.notifications.EpisodeAlertWorker
import com.example.ui.screens.YouTubePlayerTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class CatalogState(
    val recentEpisodes: List<RecentEpisodeItem> = emptyList(),
    val officialEpisodes: List<OfficialYouTubeEpisode> = emptyList(),
    val airingNow: List<AnimeItem> = emptyList(),
    val topSeries: List<AnimeItem> = emptyList(),
    val topMovies: List<AnimeItem> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val newEpisodeBanner: String? = null
)

data class PlayerTarget(
    val anime: AnimeItem,
    val episode: EpisodeItem,
    val streamUrl: String,
    val isOfflineFile: Boolean,
    val resumeSeconds: Int = 0
)

class AniGlassViewModel(
    private val appContext: Context,
    private val localRepo: LocalDataRepository,
    private val catalogRepo: AnimeCatalogRepository,
    private val aiRepo: AiDiscoveryRepository,
    private val downloadManager: OfflineDownloadManager,
    private val preferences: UserPreferences
) : ViewModel() {

    private fun flowError(fallback: String, error: Throwable): UiState.Error {
        if (error is CancellationException) throw error
        return UiState.Error(error.message ?: fallback)
    }

    val profileState: StateFlow<UiState<UserProfile?>> =
        localRepo.observeProfile()
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error -> emit(flowError("Failed to load profile", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val watchlistState: StateFlow<UiState<List<WatchlistEntry>>> =
        localRepo.observeWatchlist()
            .map<List<WatchlistEntry>, UiState<List<WatchlistEntry>>> { UiState.Success(it) }
            .catch { error -> emit(flowError("Failed to load watchlist", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val historyState: StateFlow<UiState<List<WatchHistoryEntry>>> =
        localRepo.observeHistory()
            .map<List<WatchHistoryEntry>, UiState<List<WatchHistoryEntry>>> { UiState.Success(it) }
            .catch { error -> emit(flowError("Failed to load watch history", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val downloadsState: StateFlow<UiState<List<DownloadRecord>>> =
        localRepo.observeDownloads()
            .map<List<DownloadRecord>, UiState<List<DownloadRecord>>> { UiState.Success(it) }
            .catch { error -> emit(flowError("Failed to load downloads", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _catalogState = MutableStateFlow(CatalogState())
    val catalogState: StateFlow<CatalogState> = _catalogState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchTypeFilter = MutableStateFlow<String?>(null)
    val searchTypeFilter: StateFlow<String?> = _searchTypeFilter.asStateFlow()

    private val _searchResults = MutableStateFlow<UiState<List<AnimeItem>>>(UiState.Success(emptyList()))
    val searchResults: StateFlow<UiState<List<AnimeItem>>> = _searchResults.asStateFlow()

    private val _selectedAnime = MutableStateFlow<AnimeItem?>(null)
    val selectedAnime: StateFlow<AnimeItem?> = _selectedAnime.asStateFlow()

    private val _selectedEpisodes = MutableStateFlow<List<EpisodeItem>>(emptyList())
    val selectedEpisodes: StateFlow<List<EpisodeItem>> = _selectedEpisodes.asStateFlow()

    private val _episodesLoading = MutableStateFlow(false)
    val episodesLoading: StateFlow<Boolean> = _episodesLoading.asStateFlow()

    private val _activePlayer = MutableStateFlow<PlayerTarget?>(null)
    val activePlayer: StateFlow<PlayerTarget?> = _activePlayer.asStateFlow()

    private val _activeYouTubePlayer = MutableStateFlow<YouTubePlayerTarget?>(null)
    val activeYouTubePlayer: StateFlow<YouTubePlayerTarget?> = _activeYouTubePlayer.asStateFlow()

    private val _aiMessages = MutableStateFlow(
        listOf(
            AiChatMessage(
                id = "welcome",
                isUser = false,
                text = "Welcome to DABBA TV AI. Ask for any anime series, movie, genre, or free platform (Muse Asia, Ani-One, Crunchyroll, Tubi, RetroCrush). I use Gemini AI when available and automatically fall back to live catalog search so discovery always works.",
                sourceLabel = "Gemini AI",
                isFallback = false
            )
        )
    )
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

    val alertsEnabled: StateFlow<Boolean> = preferences.alertsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val preferredProviders: StateFlow<Set<String>> = preferences.preferredProviders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserPreferences.DEFAULT_PROVIDERS)

    private val _aiLoading = MutableStateFlow(false)
    val aiLoading: StateFlow<Boolean> = _aiLoading.asStateFlow()

    private val _aiStreamProgress = MutableStateFlow(0)
    val aiStreamProgress: StateFlow<Int> = _aiStreamProgress.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _downloadProgressMap = MutableStateFlow<Map<String, Int>>(emptyMap())
    val downloadProgressMap: StateFlow<Map<String, Int>> = _downloadProgressMap.asStateFlow()

    private val _usedStorageBytes = MutableStateFlow(0L)
    val usedStorageBytes: StateFlow<Long> = _usedStorageBytes.asStateFlow()

    private var searchJob: Job? = null

    private var lastAiQueryText: String = ""

    init {
        loadCatalog()
        startAutoEpisodeSync()
        refreshStorageUsage()
    }

    private fun startAutoEpisodeSync() {
        viewModelScope.launch {
            while (true) {
                delay(15L * 60L * 1000L)
                loadCatalog(forceRefresh = true)
            }
        }
    }

    fun getLastAiQuery(): String = lastAiQueryText

    fun loadCatalog(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _catalogState.value = _catalogState.value.copy(isLoading = true, errorMessage = null)
            // Fetch live official free YouTube episodes concurrently (Muse Asia, Muse India, Ani-One Asia)
            launch {
                val officialFeed = OfficialYouTubeFeed.fetchLatestOfficialEpisodes()
                if (officialFeed.isNotEmpty()) {
                    _catalogState.value = _catalogState.value.copy(
                        officialEpisodes = officialFeed
                    )
                }
            }
            catalogRepo.loadHomeBundle(forceRefresh)
                .onSuccess { bundle ->
                    val countLabel = if (bundle.recentEpisodes.isNotEmpty()) {
                        "Auto-Sync Active: ${bundle.recentEpisodes.size} new eps + ${_catalogState.value.officialEpisodes.size} free in-app"
                    } else {
                        "Auto-Sync Active: ${bundle.airingNow.size} airing series loaded"
                    }
                    preferences.setLastEpisodeSyncMs(System.currentTimeMillis())
                    _catalogState.value = _catalogState.value.copy(
                        recentEpisodes = bundle.recentEpisodes,
                        airingNow = bundle.airingNow,
                        topSeries = bundle.topSeries,
                        topMovies = bundle.topMovies,
                        isLoading = false,
                        errorMessage = null,
                        newEpisodeBanner = countLabel
                    )
                }
                .onFailure { err ->
                    _catalogState.value = _catalogState.value.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage
                            ?: "Unable to reach anime catalog right now. Check connection and retry."
                    )
                }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _searchResults.value = UiState.Success(emptyList())
            return
        }
        searchJob = viewModelScope.launch {
            delay(450L)
            executeSearch(query, _searchTypeFilter.value)
        }
    }

    fun updateSearchTypeFilter(typeFilter: String?) {
        _searchTypeFilter.value = typeFilter
        val q = _searchQuery.value
        if (q.trim().length >= 2) {
            searchJob?.cancel()
            searchJob = viewModelScope.launch {
                executeSearch(q, typeFilter)
            }
        }
    }

    fun submitSearchNow(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            executeSearch(query, _searchTypeFilter.value)
        }
    }

    private suspend fun executeSearch(query: String, typeFilter: String?) {
        _searchResults.value = UiState.Loading
        catalogRepo.search(query, typeFilter)
            .onSuccess { list ->
                _searchResults.value = UiState.Success(list)
            }
            .onFailure { err ->
                _searchResults.value = UiState.Error(err.localizedMessage ?: "Search failed")
            }
    }

    fun openAnimeByTitle(title: String) {
        viewModelScope.launch {
            showMessage("Finding \"$title\"...")
            catalogRepo.search(title)
                .onSuccess { list ->
                    val match = list.firstOrNull()
                    if (match != null) {
                        selectAnime(match)
                    } else {
                        showMessage("Could not find catalog details for $title.")
                    }
                }
                .onFailure {
                    showMessage("Search unavailable for $title.")
                }
        }
    }

    fun selectAnime(anime: AnimeItem) {
        _selectedAnime.value = anime
        _episodesLoading.value = true
        _selectedEpisodes.value = emptyList()
        viewModelScope.launch {
            val detail = catalogRepo.getAnimeDetail(anime.malId).getOrNull() ?: anime
            _selectedAnime.value = detail
            val eps = catalogRepo.getEpisodes(detail.malId, detail.episodes ?: 12)
            _selectedEpisodes.value = eps
            _episodesLoading.value = false
        }
    }

    fun openAnimeByMalId(malId: Int, fallbackTitle: String, fallbackImage: String) {
        val placeholder = AnimeItem(
            malId = malId,
            title = fallbackTitle,
            imageUrl = fallbackImage,
            synopsis = "Loading full details...",
            type = "TV",
            episodes = null,
            score = null,
            year = null,
            status = "Airing",
            rating = null,
            genres = emptyList()
        )
        selectAnime(placeholder)
    }

    fun clearSelectedAnime() {
        _selectedAnime.value = null
        _selectedEpisodes.value = emptyList()
    }

    fun startPlayback(anime: AnimeItem, episode: EpisodeItem, resumeSeconds: Int = 0) {
        val dlList = (downloadsState.value as? UiState.Success)?.data.orEmpty()
        val existingDl = dlList.firstOrNull {
            it.malId == anime.malId &&
                it.episodeNumber == episode.number &&
                it.downloadState == "COMPLETED" &&
                downloadManager.localFileExists(it.localFilePath)
        }
        val targetUrl = if (existingDl != null) {
            Uri.fromFile(File(existingDl.localFilePath)).toString()
        } else {
            episode.previewStreamUrl
        }
        _activePlayer.value = PlayerTarget(
            anime = anime,
            episode = episode,
            streamUrl = targetUrl,
            isOfflineFile = existingDl != null,
            resumeSeconds = resumeSeconds
        )
        recordWatchProgress(anime, episode, resumeSeconds, 0)
    }

    fun playOfflineDownload(record: DownloadRecord) {
        if (!downloadManager.localFileExists(record.localFilePath)) {
            showMessage("Offline file missing on device. Re-download to watch offline.")
            return
        }
        val anime = AnimeItem(
            malId = record.malId,
            title = record.title,
            imageUrl = record.imageUrl,
            synopsis = "Offline downloaded episode (${record.quality}).",
            type = "TV",
            episodes = record.episodeNumber,
            score = null,
            year = null,
            status = "Offline",
            rating = null,
            genres = emptyList()
        )
        val ep = EpisodeItem(
            number = record.episodeNumber,
            title = "Episode ${record.episodeNumber} (Offline)"
        )
        _activePlayer.value = PlayerTarget(
            anime = anime,
            episode = ep,
            streamUrl = Uri.fromFile(File(record.localFilePath)).toString(),
            isOfflineFile = true
        )
    }

    fun closePlayer(lastPositionSeconds: Int = 0, totalDurationSeconds: Int = 0) {
        val target = _activePlayer.value
        if (target != null && lastPositionSeconds > 0) {
            recordWatchProgress(target.anime, target.episode, lastPositionSeconds, totalDurationSeconds)
        }
        _activePlayer.value = null
    }

    fun playOfficialEpisodeInApp(episode: OfficialYouTubeEpisode) {
        _activeYouTubePlayer.value = YouTubePlayerTarget(
            videoId = episode.videoId,
            title = episode.title,
            subtitle = episode.channelName,
            badge = episode.tag,
            watchUrl = episode.watchUrl
        )
        viewModelScope.launch {
            localRepo.recordHistory(
                WatchHistoryEntry(
                    malId = kotlin.math.abs(episode.videoId.hashCode()),
                    title = episode.title,
                    imageUrl = episode.thumbnailUrl,
                    episodeNumber = 1,
                    episodeTitle = "${episode.channelName} • ${episode.tag}",
                    positionSeconds = 60,
                    durationSeconds = 1440,
                    genres = listOf("YT_VIDEO:${episode.videoId}", episode.channelName)
                )
            )
        }
    }

    fun playTrailerInApp(anime: AnimeItem) {
        val videoId = OfficialYouTubeFeed.extractYouTubeVideoId(anime.trailerUrl)
        if (videoId == null) {
            showMessage("No embeddable official trailer available for ${anime.bestTitle}.")
            return
        }
        _activeYouTubePlayer.value = YouTubePlayerTarget(
            videoId = videoId,
            title = anime.bestTitle,
            subtitle = "Official Trailer",
            badge = "In-App HD",
            watchUrl = anime.trailerUrl ?: "https://www.youtube.com/watch?v=$videoId"
        )
    }

    fun closeYouTubePlayer() {
        _activeYouTubePlayer.value = null
    }

    fun recordExternalWatch(anime: AnimeItem, episode: EpisodeItem, sourceLabel: String) {
        recordWatchProgress(anime, episode, posSec = 60, durSec = 1440)
        showMessage("Opening ${anime.bestTitle} on $sourceLabel")
    }

    private fun recordWatchProgress(
        anime: AnimeItem,
        episode: EpisodeItem,
        posSec: Int,
        durSec: Int
    ) {
        viewModelScope.launch {
            localRepo.recordHistory(
                WatchHistoryEntry(
                    malId = anime.malId,
                    title = anime.bestTitle,
                    imageUrl = anime.imageUrl,
                    episodeNumber = episode.number,
                    episodeTitle = episode.title,
                    positionSeconds = posSec.coerceAtLeast(0),
                    durationSeconds = durSec.coerceAtLeast(0),
                    genres = anime.genres
                )
            )
        }
    }

    fun saveToWatchlist(anime: AnimeItem, status: WatchStatus) {
        viewModelScope.launch {
            val existing = (watchlistState.value as? UiState.Success)?.data
                ?.firstOrNull { it.malId == anime.malId }
            val entry = WatchlistEntry(
                malId = anime.malId,
                title = anime.bestTitle,
                imageUrl = anime.imageUrl,
                mediaType = anime.type,
                status = status.key,
                score = anime.score ?: 0.0,
                episodesTotal = anime.episodes ?: 0,
                episodesWatched = existing?.episodesWatched ?: if (status == WatchStatus.COMPLETED) (anime.episodes ?: 1) else 0,
                genres = anime.genres,
                airingStatus = anime.status
            )
            localRepo.upsertWatchlist(entry)
                .onSuccess { showMessage("Saved to ${status.label}") }
                .onFailure { showMessage("Could not update watchlist: ${it.localizedMessage}") }
        }
    }

    fun removeFromWatchlist(malId: Int) {
        viewModelScope.launch {
            localRepo.removeFromWatchlist(malId)
                .onSuccess { showMessage("Removed from watchlist") }
                .onFailure { showMessage("Could not remove item") }
        }
    }

    fun incrementEpisodeWatched(entry: WatchlistEntry) {
        val next = (entry.episodesWatched + 1).let {
            if (entry.episodesTotal > 0) it.coerceAtMost(entry.episodesTotal) else it
        }
        val nextStatus = if (entry.episodesTotal > 0 && next >= entry.episodesTotal) {
            WatchStatus.COMPLETED.key
        } else entry.status
        viewModelScope.launch {
            localRepo.upsertWatchlist(
                entry.copy(episodesWatched = next, status = nextStatus)
            )
        }
    }

    fun downloadEpisodeOffline(anime: AnimeItem, episode: EpisodeItem, quality: String = "720p") {
        val key = "${anime.malId}_ep${episode.number}"
        if (_downloadProgressMap.value.containsKey(key)) {
            showMessage("Download already in progress")
            return
        }
        viewModelScope.launch {
            val safeQuality = if (quality in listOf("1080p HD", "720p", "480p")) quality else "720p"
            val targetPath = downloadManager.getTargetFile(anime.malId, episode.number).absolutePath
            _downloadProgressMap.value = _downloadProgressMap.value + (key to 1)
            showMessage("Downloading ${anime.bestTitle} Ep ${episode.number} for offline playback...")

            localRepo.upsertDownload(
                DownloadRecord(
                    malId = anime.malId,
                    title = anime.bestTitle,
                    episodeNumber = episode.number,
                    imageUrl = anime.imageUrl,
                    quality = safeQuality,
                    localFilePath = targetPath,
                    fileSizeBytes = 0L,
                    downloadState = "DOWNLOADING",
                    progressPercent = 1
                )
            )

            // Download the open-license HD sample stream for smooth offline ExoPlayer verification
            val url = SAMPLE_ANIME_STREAMS[(episode.number - 1).mod(SAMPLE_ANIME_STREAMS.size)]
            val result = downloadManager.downloadEpisode(url, anime.malId, episode.number) { pct, _ ->
                _downloadProgressMap.value = _downloadProgressMap.value + (key to pct)
            }

            _downloadProgressMap.value = _downloadProgressMap.value - key

            result.onSuccess { (path, sizeBytes) ->
                localRepo.upsertDownload(
                    DownloadRecord(
                        malId = anime.malId,
                        title = anime.bestTitle,
                        episodeNumber = episode.number,
                        imageUrl = anime.imageUrl,
                        quality = safeQuality,
                        localFilePath = path,
                        fileSizeBytes = sizeBytes,
                        downloadState = "COMPLETED",
                        progressPercent = 100
                    )
                )
                refreshStorageUsage()
                showMessage("Offline ready: ${anime.bestTitle} Ep ${episode.number}")
            }.onFailure { err ->
                Log.e("OfflineDownload", "Failed download", err)
                localRepo.upsertDownload(
                    DownloadRecord(
                        malId = anime.malId,
                        title = anime.bestTitle,
                        episodeNumber = episode.number,
                        imageUrl = anime.imageUrl,
                        quality = safeQuality,
                        localFilePath = targetPath,
                        fileSizeBytes = 0L,
                        downloadState = "FAILED",
                        progressPercent = 0
                    )
                )
                showMessage("Download failed: ${err.localizedMessage ?: "Network error"}")
            }
        }
    }

    fun deleteOfflineDownload(record: DownloadRecord) {
        viewModelScope.launch {
            downloadManager.deleteFile(record.localFilePath)
            localRepo.deleteDownload(record.malId, record.episodeNumber)
            refreshStorageUsage()
            showMessage("Removed offline copy")
        }
    }

    fun refreshStorageUsage() {
        _usedStorageBytes.value = downloadManager.totalUsedBytes()
    }

    fun sendAiPrompt(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank() || _aiLoading.value) return
        lastAiQueryText = trimmed

        val userMsg = AiChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = trimmed
        )
        _aiMessages.value = _aiMessages.value + userMsg
        _aiLoading.value = true
        _aiError.value = null
        _aiStreamProgress.value = 0

        val historyTitles = (historyState.value as? UiState.Success)?.data?.map { it.title }.orEmpty()
        val watchlistTitles = (watchlistState.value as? UiState.Success)?.data?.map { it.title }.orEmpty()
        val favGenres = (profileState.value as? UiState.Success)?.data?.favoriteGenres.orEmpty()

        viewModelScope.launch {
            aiRepo.discoverAnime(
                userQuery = trimmed,
                historyTitles = historyTitles,
                watchlistTitles = watchlistTitles,
                favoriteGenres = favGenres,
                onStreamingPreview = { chars -> _aiStreamProgress.value = chars }
            ).onSuccess { resp ->
                val aiMsg = AiChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text = resp.summary,
                    recommendations = resp.recommendations,
                    sourceLabel = "Gemini AI",
                    isFallback = false
                )
                _aiMessages.value = _aiMessages.value + aiMsg
            }.onFailure { err ->
                Log.w("DabbaTvAI", "Cloud Gemini AI unavailable, using live catalog fallback", err)
                runLiveCatalogAiFallback(
                    rawQuery = trimmed,
                    preferredProviderKeys = preferredProviders.value,
                    geminiFailureReason = err.localizedMessage
                )
            }
            _aiLoading.value = false
        }
    }

    private suspend fun runLiveCatalogAiFallback(
        rawQuery: String,
        preferredProviderKeys: Set<String>,
        geminiFailureReason: String?
    ) {
        val lower = rawQuery.lowercase()
        val isLatestRequest = listOf("latest", "new", "airing", "today", "recent", "just aired", "episode")
            .any { lower.contains(it) }
        val typeFilter = when {
            lower.contains("movie") || lower.contains("film") -> "movie"
            lower.contains("series") || lower.contains("show") || lower.contains("tv") -> "tv"
            else -> null
        }

        val platformHint = when {
            lower.contains("muse") -> "Muse Asia"
            lower.contains("ani-one") || lower.contains("anione") -> "Ani-One Asia"
            lower.contains("retrocrush") || lower.contains("retro") -> "RetroCrush"
            lower.contains("tubi") -> "Tubi"
            lower.contains("crunchyroll") -> "Crunchyroll"
            else -> null
        }

        val stopWords = setOf(
            "find", "me", "show", "free", "anime", "series", "movies", "movie", "on", "in",
            "watch", "best", "top", "good", "recommend", "based", "my", "history", "with",
            "great", "like", "latest", "new", "aired", "episodes", "episode", "today",
            "muse", "asia", "ani", "one", "anione", "tubi", "retrocrush", "crunchyroll",
            "youtube", "streaming", "streams", "catalog", "platform", "platforms", "the", "a", "for", "and", "to", "of"
        )
        val cleanedKeywords = lower
            .replace(Regex("[^a-z0-9\\s-]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 && it !in stopWords }
            .take(3)
            .joinToString(" ")

        val fallbackItemsResult: Result<List<AnimeItem>> = when {
            isLatestRequest && cleanedKeywords.isBlank() -> {
                catalogRepo.loadHomeBundle(forceRefresh = true).map { bundle ->
                    (bundle.recentEpisodes.map { it.anime } + bundle.airingNow)
                        .distinctBy { it.malId }
                        .take(6)
                }
            }
            cleanedKeywords.isBlank() -> {
                val bundle = catalogRepo.loadHomeBundle(forceRefresh = false).getOrNull()
                if (bundle != null) {
                    val pool = when (typeFilter) {
                        "movie" -> bundle.topMovies
                        "tv" -> bundle.airingNow + bundle.topSeries
                        else -> bundle.airingNow + bundle.topSeries + bundle.topMovies
                    }.distinctBy { it.malId }.take(6)
                    Result.success(pool)
                } else {
                    catalogRepo.search("action", typeFilter)
                }
            }
            else -> catalogRepo.search(cleanedKeywords, typeFilter)
        }

        fallbackItemsResult.onSuccess { items ->
            val topItems = items.take(6)
            val providerSummary = FreeProvider.externalCatalogProviders
                .filter { preferredProviderKeys.contains(it.key) }
                .ifEmpty { FreeProvider.externalCatalogProviders }
                .joinToString(" • ") { it.shortLabel }

            val recommendations = topItems.map { anime ->
                val directSites = anime.streamingLinks.map { it.site }.distinct().take(3)
                val streamLine = buildString {
                    if (directSites.isNotEmpty()) {
                        append("Official: ${directSites.joinToString(", ")}")
                    } else if (platformHint != null) {
                        append("Search free on $platformHint + $providerSummary")
                    } else {
                        append("Free search: $providerSummary")
                    }
                }
                val matchReason = anime.synopsis
                    .takeIf { it.isNotBlank() && !it.startsWith("Loading", ignoreCase = true) }
                    ?.take(140)
                    ?.let { if (it.length >= 140) "$it..." else it }
                    ?: "Matched live catalog query${if (platformHint != null) " for $platformHint" else ""}."

                AiDiscoveryItem(
                    title = anime.bestTitle,
                    mediaType = anime.type,
                    year = anime.year ?: 0,
                    genres = anime.genres.take(3),
                    whyMatch = matchReason,
                    streamingInfo = streamLine,
                    ratingEstimate = anime.displayScore
                )
            }

            val reasonNote = if (!geminiFailureReason.isNullOrBlank() &&
                geminiFailureReason.contains("Firebase", ignoreCase = true)
            ) {
                "Cloud Gemini AI isn't active on this build"
            } else {
                "Cloud Gemini AI is temporarily unavailable"
            }

            val summaryText = if (recommendations.isNotEmpty()) {
                val scope = when {
                    isLatestRequest && cleanedKeywords.isBlank() -> "newly aired & trending anime"
                    cleanedKeywords.isNotBlank() -> "\"$cleanedKeywords\""
                    typeFilter == "movie" -> "top anime movies"
                    else -> "popular anime right now"
                }
                "$reasonNote — switched automatically to Live Catalog Discovery for $scope. Tap any card to view details or launch free official sources directly."
            } else {
                "$reasonNote and no live catalog titles matched \"$rawQuery\". Try a shorter title, genre, or quick prompt above."
            }

            _aiMessages.value = _aiMessages.value + AiChatMessage(
                id = UUID.randomUUID().toString(),
                isUser = false,
                text = summaryText,
                recommendations = recommendations,
                sourceLabel = "Live Catalog",
                isFallback = true
            )
        }.onFailure { netErr ->
            _aiError.value = "Both Gemini AI and Live Catalog are unreachable right now (${netErr.localizedMessage ?: "check internet"})."
        }
    }

    fun clearAiError() {
        _aiError.value = null
    }

    fun updateProfile(
        displayName: String,
        bio: String,
        favoriteGenres: List<String>,
        preferredQuality: String,
        autoEpisodeCheck: Boolean
    ) {
        viewModelScope.launch {
            localRepo.updateProfile(displayName, bio, favoriteGenres, preferredQuality, autoEpisodeCheck)
                .onSuccess { showMessage("Profile saved") }
                .onFailure { showMessage("Failed to save profile: ${it.localizedMessage}") }
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDarkMode(enabled)
        }
    }

    fun setAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAlertsEnabled(enabled)
            if (enabled) {
                EpisodeAlertWorker.schedulePeriodic(appContext)
                showMessage("New episode alerts enabled")
            } else {
                EpisodeAlertWorker.cancelPeriodic(appContext)
                showMessage("New episode alerts paused")
            }
        }
    }

    fun togglePreferredProvider(providerKey: String) {
        viewModelScope.launch {
            preferences.togglePreferredProvider(providerKey)
        }
    }

    fun checkNewEpisodesNow() {
        EpisodeAlertWorker.runCheckNow(appContext)
        loadCatalog(forceRefresh = true)
        showMessage("Checking newly aired episodes...")
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun clearMessage() {
        _snackbarMessage.value = null
    }
}
