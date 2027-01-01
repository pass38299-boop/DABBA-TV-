package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.UserPreferences
import com.example.data.model.AiChatMessage
import com.example.data.model.AnimeItem
import com.example.data.model.DownloadRecord
import com.example.data.model.EpisodeItem
import com.example.data.model.SAMPLE_ANIME_STREAMS
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.WatchStatus
import com.example.data.model.WatchlistEntry
import com.example.data.repository.AiDiscoveryRepository
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.FirestoreRepository
import com.example.data.repository.OfflineDownloadManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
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
    private val uid: String,
    private val appContext: Context,
    private val firestoreRepo: FirestoreRepository,
    private val catalogRepo: AnimeCatalogRepository,
    private val aiRepo: AiDiscoveryRepository,
    private val downloadManager: OfflineDownloadManager,
    private val preferences: UserPreferences
) : ViewModel() {

    private fun flowError(fallback: String, error: Throwable): UiState.Error {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val root = fsError ?: error
        return UiState.Error(root.message ?: fallback)
    }

    val profileState: StateFlow<UiState<UserProfile?>> =
        firestoreRepo.observeProfile(uid)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error -> emit(flowError("Failed to load profile", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val watchlistState: StateFlow<UiState<List<WatchlistEntry>>> =
        firestoreRepo.observeWatchlist(uid)
            .map<List<WatchlistEntry>, UiState<List<WatchlistEntry>>> { UiState.Success(it) }
            .catch { error -> emit(flowError("Failed to load watchlist", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val historyState: StateFlow<UiState<List<WatchHistoryEntry>>> =
        firestoreRepo.observeHistory(uid)
            .map<List<WatchHistoryEntry>, UiState<List<WatchHistoryEntry>>> { UiState.Success(it) }
            .catch { error -> emit(flowError("Failed to load watch history", error)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val downloadsState: StateFlow<UiState<List<DownloadRecord>>> =
        firestoreRepo.observeDownloads(uid)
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

    private val _aiMessages = MutableStateFlow(
        listOf(
            AiChatMessage(
                id = "welcome",
                isUser = false,
                text = "Welcome to AniGlass AI. Ask me for any anime series, movie, hidden gem, or mood — I will analyze your watch history and find titles across the anime world with legal streaming notes."
            )
        )
    )
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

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

    init {
        initializeUserProfile()
        loadCatalog()
        refreshStorageUsage()
    }

    private fun initializeUserProfile() {
        val user = Firebase.auth.currentUser ?: return
        viewModelScope.launch {
            firestoreRepo.ensureProfileInitialized(
                displayName = user.displayName.orEmpty(),
                email = user.email.orEmpty(),
                photoUrl = user.photoUrl?.toString().orEmpty()
            )
        }
    }

    fun loadCatalog(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _catalogState.value = _catalogState.value.copy(isLoading = true, errorMessage = null)
            val airingRes = catalogRepo.getAiringNow(forceRefresh)
            val seriesRes = catalogRepo.getTopSeries(forceRefresh)
            val moviesRes = catalogRepo.getTopMovies(forceRefresh)

            val airing = airingRes.getOrDefault(emptyList())
            val series = seriesRes.getOrDefault(emptyList())
            val movies = moviesRes.getOrDefault(emptyList())

            val anyError = if (airing.isEmpty() && series.isEmpty() && movies.isEmpty()) {
                airingRes.exceptionOrNull()?.localizedMessage
                    ?: seriesRes.exceptionOrNull()?.localizedMessage
                    ?: "Unable to reach anime catalog right now. Check connection and retry."
            } else null

            val banner = if (airing.isNotEmpty()) {
                preferences.setLastEpisodeSyncMs(System.currentTimeMillis())
                "Auto-Sync Active: ${airing.size} currently airing series checked"
            } else null

            _catalogState.value = CatalogState(
                airingNow = airing,
                topSeries = series,
                topMovies = movies,
                isLoading = false,
                errorMessage = anyError,
                newEpisodeBanner = banner
            )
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

    private fun recordWatchProgress(
        anime: AnimeItem,
        episode: EpisodeItem,
        posSec: Int,
        durSec: Int
    ) {
        viewModelScope.launch {
            firestoreRepo.recordHistory(
                WatchHistoryEntry(
                    userId = uid,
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
                userId = uid,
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
            firestoreRepo.upsertWatchlist(entry)
                .onSuccess { showMessage("Saved to ${status.label}") }
                .onFailure { showMessage("Could not update watchlist: ${it.localizedMessage}") }
        }
    }

    fun removeFromWatchlist(malId: Int) {
        viewModelScope.launch {
            firestoreRepo.removeFromWatchlist(malId)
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
            firestoreRepo.upsertWatchlist(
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

            firestoreRepo.upsertDownload(
                DownloadRecord(
                    userId = uid,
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
                firestoreRepo.upsertDownload(
                    DownloadRecord(
                        userId = uid,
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
                firestoreRepo.upsertDownload(
                    DownloadRecord(
                        userId = uid,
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
            firestoreRepo.deleteDownload(record.malId, record.episodeNumber)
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
                    recommendations = resp.recommendations
                )
                _aiMessages.value = _aiMessages.value + aiMsg
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "AniGlass AI could not complete your request."
                _aiError.value = msg
            }
            _aiLoading.value = false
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
            firestoreRepo.updateProfile(displayName, bio, favoriteGenres, preferredQuality, autoEpisodeCheck)
                .onSuccess { showMessage("Profile saved") }
                .onFailure { showMessage("Failed to save profile: ${it.localizedMessage}") }
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDarkMode(enabled)
        }
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun clearMessage() {
        _snackbarMessage.value = null
    }
}
