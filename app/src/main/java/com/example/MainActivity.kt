package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.UserPreferences
import com.example.data.model.AnimeItem
import com.example.data.model.EpisodeItem
import com.example.data.model.SAMPLE_ANIME_STREAMS
import com.example.data.model.UiState
import com.example.data.repository.AiDiscoveryRepository
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.LocalDataRepository
import com.example.data.repository.OfflineDownloadManager
import com.example.firebase.configureAppCheck
import com.example.notifications.EpisodeAlertWorker
import com.example.ui.components.AniTab
import com.example.ui.components.CastDeviceSheet
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassBottomBar
import com.example.ui.screens.AiDiscoveryScreen
import com.example.ui.screens.AnimeDetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.screens.YouTubePlayerScreen
import com.example.ui.theme.AniGlassTheme
import com.example.ui.viewmodel.AniGlassViewModel
import kotlinx.coroutines.flow.MutableStateFlow

data class NotificationTarget(
    val malId: Int,
    val title: String,
    val imageUrl: String
)

class MainActivity : ComponentActivity() {
    private val pendingDeepLink = MutableStateFlow<NotificationTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // MUST run before Compose UI, ViewModels, or any Firebase operation
        configureAppCheck(this, intent)
        extractDeepLink(intent)

        enableEdgeToEdge()
        setContent {
            val prefs = remember { UserPreferences(applicationContext) }
            val isDarkMode by prefs.isDarkMode.collectAsStateWithLifecycle(initialValue = true)
            val deepLink by pendingDeepLink.collectAsStateWithLifecycle()
            AniGlassTheme(darkTheme = isDarkMode) {
                AniGlassRoot(
                    prefs = prefs,
                    isDarkMode = isDarkMode,
                    deepLink = deepLink,
                    onConsumeDeepLink = { pendingDeepLink.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)
    }

    private fun extractDeepLink(intent: Intent?) {
        val malId = intent?.getIntExtra(EpisodeAlertWorker.EXTRA_OPEN_MAL_ID, -1) ?: -1
        if (malId > 0) {
            val title = intent?.getStringExtra(EpisodeAlertWorker.EXTRA_OPEN_TITLE).orEmpty().ifBlank { "Anime #$malId" }
            val imageUrl = intent?.getStringExtra(EpisodeAlertWorker.EXTRA_OPEN_IMAGE).orEmpty()
            pendingDeepLink.value = NotificationTarget(malId = malId, title = title, imageUrl = imageUrl)
            intent?.removeExtra(EpisodeAlertWorker.EXTRA_OPEN_MAL_ID)
        }
    }
}

@Composable
private fun AniGlassRoot(
    prefs: UserPreferences,
    isDarkMode: Boolean,
    deepLink: NotificationTarget?,
    onConsumeDeepLink: () -> Unit
) {
    var showSplash by remember { mutableStateOf(true) }

    if (showSplash && deepLink == null) {
        SplashScreen(onFinished = { showSplash = false })
    } else {
        DabbaTvApp(
            prefs = prefs,
            isDarkMode = isDarkMode,
            deepLink = deepLink,
            onConsumeDeepLink = onConsumeDeepLink
        )
    }
}

@Composable
private fun DabbaTvApp(
    prefs: UserPreferences,
    isDarkMode: Boolean,
    deepLink: NotificationTarget?,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext

    val viewModel: AniGlassViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                AniGlassViewModel(
                    appContext = appContext,
                    localRepo = LocalDataRepository(appContext),
                    catalogRepo = AnimeCatalogRepository(),
                    aiRepo = AiDiscoveryRepository(),
                    downloadManager = OfflineDownloadManager(appContext),
                    preferences = prefs
                )
            }
        }
    )

    val catalog by viewModel.catalogState.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    val downloadsState by viewModel.downloadsState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchTypeFilter by viewModel.searchTypeFilter.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val selectedAnime by viewModel.selectedAnime.collectAsStateWithLifecycle()
    val selectedEpisodes by viewModel.selectedEpisodes.collectAsStateWithLifecycle()
    val episodesLoading by viewModel.episodesLoading.collectAsStateWithLifecycle()
    val activePlayer by viewModel.activePlayer.collectAsStateWithLifecycle()
    val activeYouTubePlayer by viewModel.activeYouTubePlayer.collectAsStateWithLifecycle()
    val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
    val aiLoading by viewModel.aiLoading.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgressMap.collectAsStateWithLifecycle()
    val usedStorageBytes by viewModel.usedStorageBytes.collectAsStateWithLifecycle()
    val alertsEnabled by viewModel.alertsEnabled.collectAsStateWithLifecycle()
    val preferredProviders by viewModel.preferredProviders.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AniTab.HOME) }
    var showCastSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(alertsEnabled) {
        if (alertsEnabled) {
            EpisodeAlertWorker.schedulePeriodic(appContext)
        } else {
            EpisodeAlertWorker.cancelPeriodic(appContext)
        }
    }

    LaunchedEffect(deepLink) {
        if (deepLink != null) {
            viewModel.openAnimeByMalId(deepLink.malId, deepLink.title, deepLink.imageUrl)
            onConsumeDeepLink()
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val historyList = (historyState as? UiState.Success)?.data.orEmpty()
    val watchlistList = (watchlistState as? UiState.Success)?.data.orEmpty()
    val watchlistMalIds = remember(watchlistList) { watchlistList.map { it.malId }.toSet() }
    val downloadsList = (downloadsState as? UiState.Success)?.data.orEmpty()
    val userProfile = (profileState as? UiState.Success)?.data

    // Fullscreen Players take priority when active
    if (activeYouTubePlayer != null) {
        YouTubePlayerScreen(
            target = activeYouTubePlayer!!,
            onClose = { viewModel.closeYouTubePlayer() }
        )
    } else if (activePlayer != null) {
        VideoPlayerScreen(
            target = activePlayer!!,
            onClose = { pos, dur -> viewModel.closePlayer(pos, dur) },
            onOpenCast = { showCastSheet = true }
        )
    } else if (selectedAnime != null) {
        val anime = selectedAnime!!
        AnimeDetailScreen(
            anime = anime,
            episodes = selectedEpisodes,
            episodesLoading = episodesLoading,
            watchlistEntry = watchlistList.firstOrNull { it.malId == anime.malId },
            downloads = downloadsList,
            downloadProgressMap = downloadProgressMap,
            preferredProviderKeys = preferredProviders,
            officialEpisodes = catalog.officialEpisodes,
            onBack = { viewModel.clearSelectedAnime() },
            onPlayEpisode = { ep -> viewModel.startPlayback(anime, ep) },
            onPlayOfficialEpisode = { ytEp -> viewModel.playOfficialEpisodeInApp(ytEp) },
            onPlayTrailerInApp = { viewModel.playTrailerInApp(anime) },
            onExternalWatch = { ep, sourceLabel ->
                viewModel.recordExternalWatch(anime, ep, sourceLabel)
            },
            onDownloadEpisode = { ep -> viewModel.downloadEpisodeOffline(anime, ep) },
            onSetWatchStatus = { st -> viewModel.saveToWatchlist(anime, st) },
            onOpenCast = { showCastSheet = true }
        )
    } else {
        LiquidGlassBackground {
            Box(modifier = Modifier.fillMaxSize()) {
                when (currentTab) {
                    AniTab.HOME -> HomeScreen(
                        catalog = catalog,
                        history = historyList,
                        watchlistMalIds = watchlistMalIds,
                        onAnimeClick = { viewModel.selectAnime(it) },
                        onHistoryClick = { hist ->
                            val ytTag = hist.genres.firstOrNull { it.startsWith("YT_VIDEO:") }
                            if (ytTag != null) {
                                val vid = ytTag.removePrefix("YT_VIDEO:")
                                val channel = hist.genres.getOrNull(1) ?: "Official Free"
                                viewModel.playOfficialEpisodeInApp(
                                    com.example.data.remote.OfficialYouTubeEpisode(
                                        videoId = vid,
                                        title = hist.title,
                                        channelName = channel,
                                        publishedIso = "",
                                        thumbnailUrl = hist.imageUrl,
                                        tag = "Free EP",
                                        isFullEpisode = true
                                    )
                                )
                            } else {
                                viewModel.openAnimeByMalId(hist.malId, hist.title, hist.imageUrl)
                            }
                        },
                        onPlayOfficialEpisode = { ytEp -> viewModel.playOfficialEpisodeInApp(ytEp) },
                        onWatchNowHero = { hero ->
                            val match = com.example.data.remote.OfficialYouTubeFeed
                                .findMatchingEpisodes(hero.bestTitle, catalog.officialEpisodes)
                                .firstOrNull()
                            when {
                                match != null -> viewModel.playOfficialEpisodeInApp(match)
                                com.example.data.remote.OfficialYouTubeFeed.extractYouTubeVideoId(hero.trailerUrl) != null ->
                                    viewModel.playTrailerInApp(hero)
                                else -> viewModel.startPlayback(hero, EpisodeItem(1, "Episode 1"))
                            }
                        },
                        onSaveHero = { hero, status -> viewModel.saveToWatchlist(hero, status) },
                        onOpenCast = { showCastSheet = true },
                        onOpenAi = { currentTab = AniTab.AI },
                        onOpenOpenStreams = {
                            val openShowcase = AnimeItem(
                                malId = 999901,
                                title = "Open-License Showcase",
                                imageUrl = catalog.topMovies.firstOrNull()?.imageUrl.orEmpty(),
                                synopsis = "Open-license & public-domain HD animation demos ready for built-in Media3 ExoPlayer and offline Vault playback.",
                                type = "Open",
                                episodes = SAMPLE_ANIME_STREAMS.size,
                                score = null,
                                year = 2025,
                                status = "Available",
                                rating = "Open",
                                genres = listOf("Open-License", "Public Domain")
                            )
                            viewModel.startPlayback(
                                openShowcase,
                                EpisodeItem(1, "Open-License HD Stream 1")
                            )
                        },
                        onRefresh = { viewModel.loadCatalog(forceRefresh = true) }
                    )

                    AniTab.SEARCH -> SearchScreen(
                        query = searchQuery,
                        typeFilter = searchTypeFilter,
                        resultsState = searchResults,
                        fallbackCatalog = (catalog.topSeries + catalog.topMovies).distinctBy { it.malId },
                        onQueryChange = { viewModel.updateSearchQuery(it) },
                        onTypeFilterChange = { viewModel.updateSearchTypeFilter(it) },
                        onSubmitSearch = { viewModel.submitSearchNow(it) },
                        onAnimeClick = { viewModel.selectAnime(it) }
                    )

                    AniTab.AI -> AiDiscoveryScreen(
                        messages = aiMessages,
                        isLoading = aiLoading,
                        errorMessage = aiError,
                        onSendPrompt = { viewModel.sendAiPrompt(it) },
                        onFindAnimeTitle = { viewModel.openAnimeByTitle(it) },
                        onSearchLiveCatalog = {
                            val q = viewModel.getLastAiQuery().ifBlank { "action" }
                            viewModel.clearAiError()
                            currentTab = AniTab.SEARCH
                            viewModel.submitSearchNow(q)
                        },
                        onDismissError = { viewModel.clearAiError() }
                    )

                    AniTab.VAULT -> VaultScreen(
                        watchlistState = watchlistState,
                        downloadsState = downloadsState,
                        downloadProgressMap = downloadProgressMap,
                        usedStorageBytes = usedStorageBytes,
                        onOpenWatchlistItem = { entry ->
                            viewModel.openAnimeByMalId(entry.malId, entry.title, entry.imageUrl)
                        },
                        onIncrementEpisode = { viewModel.incrementEpisodeWatched(it) },
                        onRemoveWatchlist = { viewModel.removeFromWatchlist(it) },
                        onPlayDownload = { viewModel.playOfflineDownload(it) },
                        onDeleteDownload = { viewModel.deleteOfflineDownload(it) }
                    )

                    AniTab.PROFILE -> ProfileScreen(
                        profile = userProfile,
                        watchlistCount = watchlistList.size,
                        historyCount = historyList.size,
                        downloadCount = downloadsList.size,
                        isDarkMode = isDarkMode,
                        alertsEnabled = alertsEnabled,
                        preferredProviderKeys = preferredProviders,
                        onToggleDarkMode = { viewModel.setDarkMode(it) },
                        onToggleAlerts = { viewModel.setAlertsEnabled(it) },
                        onTogglePreferredProvider = { viewModel.togglePreferredProvider(it) },
                        onCheckEpisodesNow = { viewModel.checkNewEpisodesNow() },
                        onSaveProfile = { name, bio, genres, quality, autoSync ->
                            viewModel.updateProfile(name, bio, genres, quality, autoSync)
                        }
                    )
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 104.dp, start = 16.dp, end = 16.dp)
                )

                LiquidGlassBottomBar(
                    selectedTab = currentTab,
                    onSelectTab = { currentTab = it },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }

    if (showCastSheet) {
        CastDeviceSheet(
            onDismiss = { showCastSheet = false },
            onDeviceSelected = { name -> viewModel.showMessage("Casting route set to $name") }
        )
    }
}
