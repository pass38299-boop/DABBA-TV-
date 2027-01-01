package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// ---------------- FIRESTORE MODELS ----------------

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val bio: String = "",
    val favoriteGenres: List<String> = emptyList(),
    val preferredQuality: String = "1080p HD",
    val autoEpisodeCheck: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WatchlistEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val malId: Int = 0,
    val title: String = "",
    val imageUrl: String = "",
    val mediaType: String = "TV",
    val status: String = "WATCHING",
    val score: Double = 0.0,
    val episodesTotal: Int = 0,
    val episodesWatched: Int = 0,
    val genres: List<String> = emptyList(),
    val airingStatus: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class WatchStatus(val key: String, val label: String) {
    WATCHING("WATCHING", "Watching"),
    PLAN_TO_WATCH("PLAN_TO_WATCH", "Plan to Watch"),
    COMPLETED("COMPLETED", "Completed"),
    FAVORITE("FAVORITE", "Favorites");

    companion object {
        fun fromKey(raw: String): WatchStatus =
            entries.firstOrNull { it.key == raw } ?: WATCHING
    }
}

@Keep
@IgnoreExtraProperties
data class WatchHistoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val malId: Int = 0,
    val title: String = "",
    val imageUrl: String = "",
    val episodeNumber: Int = 1,
    val episodeTitle: String = "",
    val positionSeconds: Int = 0,
    val durationSeconds: Int = 0,
    val genres: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DownloadRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val malId: Int = 0,
    val title: String = "",
    val episodeNumber: Int = 1,
    val imageUrl: String = "",
    val quality: String = "1080p HD",
    val localFilePath: String = "",
    val fileSizeBytes: Long = 0L,
    val downloadState: String = "COMPLETED",
    val progressPercent: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// ---------------- CATALOG & UI DOMAIN MODELS ----------------

data class AnimeItem(
    val malId: Int,
    val title: String,
    val titleEnglish: String? = null,
    val imageUrl: String,
    val bannerUrl: String? = null,
    val synopsis: String,
    val type: String,
    val episodes: Int?,
    val score: Double?,
    val year: Int?,
    val status: String,
    val rating: String?,
    val genres: List<String>,
    val studio: String? = null,
    val trailerUrl: String? = null,
    val officialUrl: String? = null,
    val durationText: String? = null
) {
    val bestTitle: String get() = titleEnglish?.takeIf { it.isNotBlank() } ?: title
    val displayScore: String get() = score?.let { String.format("%.1f", it) } ?: "N/A"
}

data class EpisodeItem(
    val number: Int,
    val title: String,
    val aired: String? = null,
    val isFiller: Boolean = false,
    val previewStreamUrl: String = SAMPLE_ANIME_STREAMS[(number - 1).mod(SAMPLE_ANIME_STREAMS.size)]
)

// Public domain / open-license HD sample MP4 streams for smooth Media3 ExoPlayer playback demos
val SAMPLE_ANIME_STREAMS = listOf(
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4"
)

data class AiDiscoveryItem(
    val title: String,
    val mediaType: String,
    val year: Int,
    val genres: List<String>,
    val whyMatch: String,
    val streamingInfo: String,
    val ratingEstimate: String
)

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val recommendations: List<AiDiscoveryItem> = emptyList()
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class CastDeviceInfo(
    val id: String,
    val name: String,
    val description: String,
    val isSelected: Boolean,
    val isDefault: Boolean
)
