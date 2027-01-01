package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.DownloadRecord
import com.example.data.model.UserProfile
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.WatchStatus
import com.example.data.model.WatchlistEntry
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

@JsonClass(generateAdapter = true)
data class LocalStoreSnapshot(
    val profile: UserProfile = UserProfile(),
    val watchlist: List<WatchlistEntry> = emptyList(),
    val history: List<WatchHistoryEntry> = emptyList(),
    val downloads: List<DownloadRecord> = emptyList()
)

class LocalDataRepository(context: Context) {

    private val appContext = context.applicationContext
    private val storeFile = File(appContext.filesDir, "dabba_tv_store.json")
    private val mutex = Mutex()

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val adapter = moshi.adapter(LocalStoreSnapshot::class.java)

    private val initialSnapshot: LocalStoreSnapshot = loadSnapshotSync()

    private val _profile = MutableStateFlow<UserProfile?>(initialSnapshot.profile)
    private val _watchlist = MutableStateFlow(initialSnapshot.watchlist)
    private val _history = MutableStateFlow(initialSnapshot.history)
    private val _downloads = MutableStateFlow(initialSnapshot.downloads)

    fun observeProfile(): Flow<UserProfile?> = _profile.asStateFlow()
    fun observeWatchlist(): Flow<List<WatchlistEntry>> = _watchlist.asStateFlow()
    fun observeHistory(): Flow<List<WatchHistoryEntry>> = _history.asStateFlow()
    fun observeDownloads(): Flow<List<DownloadRecord>> = _downloads.asStateFlow()

    private fun loadSnapshotSync(): LocalStoreSnapshot {
        return try {
            if (!storeFile.exists()) {
                val now = System.currentTimeMillis()
                LocalStoreSnapshot(profile = UserProfile(createdAtMs = now, updatedAtMs = now))
            } else {
                adapter.fromJson(storeFile.readText(Charsets.UTF_8)) ?: LocalStoreSnapshot()
            }
        } catch (e: Exception) {
            Log.w("LocalDataRepository", "Failed to read local store, starting fresh", e)
            LocalStoreSnapshot()
        }
    }

    private suspend fun persistCurrent() = withContext(Dispatchers.IO) {
        val snapshot = LocalStoreSnapshot(
            profile = _profile.value ?: UserProfile(),
            watchlist = _watchlist.value,
            history = _history.value,
            downloads = _downloads.value
        )
        val tmpFile = File(storeFile.parentFile, "${storeFile.name}.tmp")
        tmpFile.writeText(adapter.toJson(snapshot), Charsets.UTF_8)
        if (!tmpFile.renameTo(storeFile)) {
            storeFile.writeText(adapter.toJson(snapshot), Charsets.UTF_8)
            tmpFile.delete()
        }
    }

    suspend fun updateProfile(
        displayName: String,
        bio: String,
        favoriteGenres: List<String>,
        preferredQuality: String,
        autoEpisodeCheck: Boolean
    ): Result<Unit> = runCatching {
        mutex.withLock {
            val now = System.currentTimeMillis()
            val safeQuality = if (preferredQuality in listOf("4K HDR", "1080p HD", "720p Data Saver")) {
                preferredQuality
            } else "1080p HD"
            val current = _profile.value ?: UserProfile(createdAtMs = now)
            _profile.value = current.copy(
                displayName = displayName.trim().ifBlank { "Anime Fan" }.take(80),
                bio = bio.trim().take(240),
                favoriteGenres = favoriteGenres.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(10),
                preferredQuality = safeQuality,
                autoEpisodeCheck = autoEpisodeCheck,
                updatedAtMs = now
            )
            persistCurrent()
        }
    }

    suspend fun upsertWatchlist(entry: WatchlistEntry): Result<Unit> = runCatching {
        mutex.withLock {
            val now = System.currentTimeMillis()
            val existing = _watchlist.value.firstOrNull { it.malId == entry.malId }
            val normalized = entry.copy(
                id = entry.malId.toString(),
                userId = "local",
                title = entry.title.trim().take(200).ifBlank { "Untitled" },
                imageUrl = entry.imageUrl.take(500),
                mediaType = entry.mediaType.take(40),
                status = WatchStatus.fromKey(entry.status).key,
                score = entry.score.coerceIn(0.0, 10.0),
                episodesTotal = entry.episodesTotal.coerceIn(0, 5000),
                episodesWatched = entry.episodesWatched.coerceIn(0, 5000),
                genres = entry.genres.take(12),
                airingStatus = entry.airingStatus.take(60),
                createdAtMs = existing?.createdAtMs?.takeIf { it > 0L } ?: now,
                updatedAtMs = now
            )
            _watchlist.value = (_watchlist.value.filterNot { it.malId == normalized.malId } + normalized)
                .sortedByDescending { it.updatedAtMs }
            persistCurrent()
        }
    }

    suspend fun removeFromWatchlist(malId: Int): Result<Unit> = runCatching {
        mutex.withLock {
            _watchlist.value = _watchlist.value.filterNot { it.malId == malId }
            persistCurrent()
        }
    }

    suspend fun recordHistory(entry: WatchHistoryEntry): Result<Unit> = runCatching {
        mutex.withLock {
            val now = System.currentTimeMillis()
            val existing = _history.value.firstOrNull { it.malId == entry.malId }
            val normalized = entry.copy(
                id = entry.malId.toString(),
                userId = "local",
                title = entry.title.trim().take(200).ifBlank { "Untitled" },
                imageUrl = entry.imageUrl.take(500),
                episodeNumber = entry.episodeNumber.coerceIn(1, 5000),
                episodeTitle = entry.episodeTitle.take(200),
                positionSeconds = entry.positionSeconds.coerceIn(0, 86400),
                durationSeconds = entry.durationSeconds.coerceIn(0, 86400),
                genres = entry.genres.take(12),
                createdAtMs = existing?.createdAtMs?.takeIf { it > 0L } ?: now,
                updatedAtMs = now
            )
            _history.value = (_history.value.filterNot { it.malId == normalized.malId } + normalized)
                .sortedByDescending { it.updatedAtMs }
            persistCurrent()
        }
    }

    suspend fun upsertDownload(record: DownloadRecord): Result<Unit> = runCatching {
        mutex.withLock {
            val now = System.currentTimeMillis()
            val docId = "${record.malId}_ep${record.episodeNumber}"
            val existing = _downloads.value.firstOrNull { it.id == docId }
            val safeQuality = if (record.quality in listOf("1080p HD", "720p", "480p")) record.quality else "1080p HD"
            val safeState = if (record.downloadState in listOf("DOWNLOADING", "COMPLETED", "FAILED")) record.downloadState else "DOWNLOADING"
            val normalized = record.copy(
                id = docId,
                userId = "local",
                title = record.title.trim().take(200).ifBlank { "Untitled" },
                imageUrl = record.imageUrl.take(500),
                quality = safeQuality,
                localFilePath = record.localFilePath.take(500).ifBlank { "pending" },
                fileSizeBytes = record.fileSizeBytes.coerceIn(0L, 10737418240L),
                downloadState = safeState,
                progressPercent = record.progressPercent.coerceIn(0, 100),
                createdAtMs = existing?.createdAtMs?.takeIf { it > 0L } ?: now,
                updatedAtMs = now
            )
            _downloads.value = (_downloads.value.filterNot { it.id == docId } + normalized)
                .sortedByDescending { it.updatedAtMs }
            persistCurrent()
        }
    }

    suspend fun deleteDownload(malId: Int, episodeNumber: Int): Result<Unit> = runCatching {
        mutex.withLock {
            val docId = "${malId}_ep$episodeNumber"
            _downloads.value = _downloads.value.filterNot { it.id == docId }
            persistCurrent()
        }
    }
}
