package com.example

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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.UserPreferences
import com.example.data.model.EpisodeItem
import com.example.data.model.UiState
import com.example.data.repository.AiDiscoveryRepository
import com.example.data.repository.AnimeCatalogRepository
import com.example.data.repository.FirestoreRepository
import com.example.data.repository.OfflineDownloadManager
import com.example.firebase.configureAppCheck
import com.example.firebase.signOutUser
import com.example.ui.components.AniTab
import com.example.ui.components.CastDeviceSheet
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassBottomBar
import com.example.ui.screens.AiDiscoveryScreen
import com.example.ui.screens.AnimeDetailScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.theme.AniGlassTheme
import com.example.ui.viewmodel.AniGlassViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // MUST run before Compose UI, ViewModels, or any Firebase operation
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val prefs = remember { UserPreferences(applicationContext) }
            val isDarkMode by prefs.isDarkMode.collectAsStateWithLifecycle(initialValue = true)
            AniGlassTheme(darkTheme = isDarkMode) {
                AniGlassRoot(
                    prefs = prefs,
                    isDarkMode = isDarkMode
                )
            }
        }
    }
}

@Composable
private fun AniGlassRoot(
    prefs: UserPreferences,
    isDarkMode: Boolean
) {
    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    when {
        showSplash -> SplashScreen(onFinished = { showSplash = false })
        currentUser == null -> AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
        else -> {
            val uid = currentUser!!.uid
            val email = currentUser!!.email.orEmpty()
            val name = currentUser!!.displayName.orEmpty()
            val photo = currentUser!!.photoUrl?.toString().orEmpty()
            key(uid) {
                AuthenticatedAniGlassApp(
                    uid = uid,
                    authDisplayName = name,
                    authEmail = email,
                    authPhotoUrl = photo,
                    prefs = prefs,
                    isDarkMode = isDarkMode
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedAniGlassApp(
    uid: String,
    authDisplayName: String,
    authEmail: String,
    authPhotoUrl: String,
    prefs: UserPreferences,
    isDarkMode: Boolean
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: AniGlassViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                AniGlassViewModel(
                    uid = uid,
                    appContext = appContext,
                    firestoreRepo = FirestoreRepository(appContext),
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
    val aiMessages by viewModel.aiMessages.collectAsStateWithLifecycle()
    val aiLoading by viewModel.aiLoading.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgressMap.collectAsStateWithLifecycle()
    val usedStorageBytes by viewModel.usedStorageBytes.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AniTab.HOME) }
    var showCastSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val historyList = (historyState as? UiState.Success)?.data.orEmpty()
    val watchlistList = (watchlistState as? UiState.Success)?.data.orEmpty()
    val downloadsList = (downloadsState as? UiState.Success)?.data.orEmpty()
    val userProfile = (profileState as? UiState.Success)?.data

    // Fullscreen Video Player takes priority when active
    if (activePlayer != null) {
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
            onBack = { viewModel.clearSelectedAnime() },
            onPlayEpisode = { ep -> viewModel.startPlayback(anime, ep) },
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
                        onAnimeClick = { viewModel.selectAnime(it) },
                        onHistoryClick = { hist ->
                            viewModel.openAnimeByMalId(hist.malId, hist.title, hist.imageUrl)
                        },
                        onWatchNowHero = { hero ->
                            viewModel.startPlayback(hero, EpisodeItem(1, "Episode 1"))
                        },
                        onSaveHero = { hero, status -> viewModel.saveToWatchlist(hero, status) },
                        onOpenCast = { showCastSheet = true },
                        onOpenAi = { currentTab = AniTab.AI },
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
                        authDisplayName = authDisplayName,
                        authEmail = authEmail,
                        authPhotoUrl = authPhotoUrl,
                        watchlistCount = watchlistList.size,
                        historyCount = historyList.size,
                        downloadCount = downloadsList.size,
                        isDarkMode = isDarkMode,
                        onToggleDarkMode = { viewModel.setDarkMode(it) },
                        onSaveProfile = { name, bio, genres, quality, autoSync ->
                            viewModel.updateProfile(name, bio, genres, quality, autoSync)
                        },
                        onSignOut = {
                            signOutUser(credentialManager, scope)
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
