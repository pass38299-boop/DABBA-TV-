package com.example.data.remote

import android.content.Context
import android.util.Log
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.StringReader
import java.util.concurrent.TimeUnit

enum class MediaCategory(val key: String, val label: String) {
    ALL("ALL", "All"),
    ANIME("ANIME", "Anime"),
    ANIME_MOVIE("ANIME_MOVIE", "Anime Movies"),
    HOLLYWOOD("HOLLYWOOD", "Hollywood"),
    BOLLYWOOD("BOLLYWOOD", "Bollywood"),
    TOLLYWOOD("TOLLYWOOD", "Tollywood"),
    MOLLYWOOD("MOLLYWOOD", "Mollywood");

    companion object {
        fun fromKey(key: String): MediaCategory = entries.firstOrNull { it.key == key } ?: ALL
    }
}

enum class LanguageTag(val key: String, val label: String) {
    ALL("ALL", "All Languages"),
    EN_SUB("EN_SUB", "EN Sub"),
    EN_DUB("EN_DUB", "EN Dub"),
    HINDI("HINDI", "Hindi"),
    TELUGU("TELUGU", "Telugu"),
    TAMIL("TAMIL", "Tamil"),
    MALAYALAM("MALAYALAM", "Malayalam"),
    MARATHON("MARATHON", "Marathon");

    companion object {
        fun fromKey(key: String): LanguageTag = entries.firstOrNull { it.key == key } ?: ALL
    }
}

data class OfficialYouTubeChannel(
    val id: String,
    val name: String,
    val defaultCategory: MediaCategory,
    val defaultLanguage: LanguageTag,
    val regionTag: String
)

@JsonClass(generateAdapter = true)
data class OfficialYouTubeEpisode(
    val videoId: String,
    val title: String,
    val channelName: String,
    val publishedIso: String,
    val thumbnailUrl: String,
    val tag: String,
    val isFullEpisode: Boolean,
    val categoryKey: String = MediaCategory.ANIME.key,
    val languageKey: String = LanguageTag.EN_SUB.key
) {
    val watchUrl: String get() = "https://www.youtube.com/watch?v=$videoId"
    val category: MediaCategory get() = MediaCategory.fromKey(categoryKey)
    val language: LanguageTag get() = LanguageTag.fromKey(languageKey)
}

object OfficialYouTubeFeed {
    private const val TAG = "OfficialYouTubeFeed"
    private const val CACHE_FILE_NAME = "dabba_tv_inapp_feed.json"

    val OFFICIAL_CHANNELS = listOf(
        // Official Free Anime (Sub & Multi-Dub)
        OfficialYouTubeChannel(
            id = "UCGbshtvS9t-8CW11W7TooQg",
            name = "Muse Asia",
            defaultCategory = MediaCategory.ANIME,
            defaultLanguage = LanguageTag.EN_SUB,
            regionTag = "EN Sub"
        ),
        OfficialYouTubeChannel(
            id = "UCYYhAzgWuxPauRXdPpLAX3Q",
            name = "Muse India",
            defaultCategory = MediaCategory.ANIME,
            defaultLanguage = LanguageTag.HINDI,
            regionTag = "Hindi / Multi-Dub"
        ),
        OfficialYouTubeChannel(
            id = "UC0wNSTMWIL3qaorLx0jie6A",
            name = "Ani-One Asia",
            defaultCategory = MediaCategory.ANIME,
            defaultLanguage = LanguageTag.EN_SUB,
            regionTag = "Asia Sub"
        ),
        OfficialYouTubeChannel(
            id = "UC6sKhWSlPSWIh6e4ukisDHQ",
            name = "Muse Philippines",
            defaultCategory = MediaCategory.ANIME,
            defaultLanguage = LanguageTag.EN_SUB,
            regionTag = "EN Sub"
        ),
        OfficialYouTubeChannel(
            id = "UCxxnxya_32jcKj4yN1_kD7A",
            name = "Muse Indonesia",
            defaultCategory = MediaCategory.ANIME,
            defaultLanguage = LanguageTag.EN_SUB,
            regionTag = "Sub"
        ),
        OfficialYouTubeChannel(
            id = "UCupvZG-5ko_eiXAupbDfxWw",
            name = "GundamInfo",
            defaultCategory = MediaCategory.ANIME,
            defaultLanguage = LanguageTag.EN_SUB,
            regionTag = "Official Anime"
        ),
        OfficialYouTubeChannel(
            id = "UCVi2lI40LetxLBKn-rtWC3A",
            name = "Crunchyroll Dubs",
            defaultCategory = MediaCategory.ANIME,
            defaultLanguage = LanguageTag.EN_DUB,
            regionTag = "EN Dub"
        ),

        // Official Free Hollywood Movies
        OfficialYouTubeChannel(
            id = "UCVFYikepF-avelvuIaQ_lHA",
            name = "Popcornflix",
            defaultCategory = MediaCategory.HOLLYWOOD,
            defaultLanguage = LanguageTag.EN_DUB,
            regionTag = "Hollywood"
        ),
        OfficialYouTubeChannel(
            id = "UC8IHAQMuiJdY6ALuhG7iU8Q",
            name = "FilmRise Movies",
            defaultCategory = MediaCategory.HOLLYWOOD,
            defaultLanguage = LanguageTag.EN_DUB,
            regionTag = "Hollywood"
        ),
        OfficialYouTubeChannel(
            id = "UCGBzBkV-MinlBvHBzZawfLQ",
            name = "Movie Central",
            defaultCategory = MediaCategory.HOLLYWOOD,
            defaultLanguage = LanguageTag.EN_DUB,
            regionTag = "Hollywood"
        ),

        // Official Free Bollywood Movies
        OfficialYouTubeChannel(
            id = "UCyoXW-Dse7fURq30EWl_CUA",
            name = "Goldmines",
            defaultCategory = MediaCategory.BOLLYWOOD,
            defaultLanguage = LanguageTag.HINDI,
            regionTag = "Hindi"
        ),
        OfficialYouTubeChannel(
            id = "UCBOmfqgTZi7yDp4-3Lr_3lA",
            name = "Shemaroo Movies",
            defaultCategory = MediaCategory.BOLLYWOOD,
            defaultLanguage = LanguageTag.HINDI,
            regionTag = "Bollywood"
        ),
        OfficialYouTubeChannel(
            id = "UCEKWXRsfUHkan-D_ljU8Asw",
            name = "Rajshri",
            defaultCategory = MediaCategory.BOLLYWOOD,
            defaultLanguage = LanguageTag.HINDI,
            regionTag = "Bollywood"
        ),
        OfficialYouTubeChannel(
            id = "UCmL1WlDI8UkXDXCXcBQN9CA",
            name = "Ultra Bollywood",
            defaultCategory = MediaCategory.BOLLYWOOD,
            defaultLanguage = LanguageTag.HINDI,
            regionTag = "Bollywood"
        ),

        // Official Free Tollywood Movies (Telugu)
        OfficialYouTubeChannel(
            id = "UCX_uPA_dGf7wXjuMEaSKLJA",
            name = "Aditya Movies",
            defaultCategory = MediaCategory.TOLLYWOOD,
            defaultLanguage = LanguageTag.TELUGU,
            regionTag = "Telugu"
        ),
        OfficialYouTubeChannel(
            id = "UCiJfiEg1FImWsVuEu0L8X6Q",
            name = "Geetha Arts",
            defaultCategory = MediaCategory.TOLLYWOOD,
            defaultLanguage = LanguageTag.TELUGU,
            regionTag = "Telugu"
        ),

        // Official Free Mollywood Movies (Malayalam)
        OfficialYouTubeChannel(
            id = "UCN8O3J_z9fdoF1xrYK89uOQ",
            name = "Matinee Now",
            defaultCategory = MediaCategory.MOLLYWOOD,
            defaultLanguage = LanguageTag.MALAYALAM,
            regionTag = "Malayalam"
        ),
        OfficialYouTubeChannel(
            id = "UCKAN892rlYqn1GY038fUEvg",
            name = "Amrita Movies",
            defaultCategory = MediaCategory.MOLLYWOOD,
            defaultLanguage = LanguageTag.MALAYALAM,
            regionTag = "Malayalam"
        ),
        OfficialYouTubeChannel(
            id = "UCq6f9bBWaWTHl0FhH167RgA",
            name = "Goodwill Entertainments",
            defaultCategory = MediaCategory.MOLLYWOOD,
            defaultLanguage = LanguageTag.MALAYALAM,
            regionTag = "Malayalam"
        )
    )

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val listAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, OfficialYouTubeEpisode::class.java)
        moshi.adapter<List<OfficialYouTubeEpisode>>(type)
    }

    suspend fun loadCachedEpisodes(context: Context): List<OfficialYouTubeEpisode> =
        withContext(Dispatchers.IO) {
            try {
                val file = File(context.applicationContext.filesDir, CACHE_FILE_NAME)
                if (!file.exists()) return@withContext emptyList()
                listAdapter.fromJson(file.readText(Charsets.UTF_8)).orEmpty()
            } catch (e: Exception) {
                Log.w(TAG, "Unable to read cached feed", e)
                emptyList()
            }
        }

    private suspend fun saveCachedEpisodes(context: Context, items: List<OfficialYouTubeEpisode>) =
        withContext(Dispatchers.IO) {
            try {
                val file = File(context.applicationContext.filesDir, CACHE_FILE_NAME)
                val tmp = File(file.parentFile, "$CACHE_FILE_NAME.tmp")
                tmp.writeText(listAdapter.toJson(items), Charsets.UTF_8)
                if (!tmp.renameTo(file)) {
                    file.writeText(listAdapter.toJson(items), Charsets.UTF_8)
                    tmp.delete()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to save cached feed", e)
            }
        }

    suspend fun fetchLatestOfficialEpisodes(context: Context? = null): List<OfficialYouTubeEpisode> =
        withContext(Dispatchers.IO) {
            val semaphore = Semaphore(permits = 4)
            val fresh = coroutineScope {
                OFFICIAL_CHANNELS.map { channel ->
                    async {
                        semaphore.withPermit {
                            fetchChannelFeed(channel)
                        }
                    }
                }.awaitAll()
            }
                .flatten()
                .distinctBy { it.videoId }
                .sortedWith(
                    compareByDescending<OfficialYouTubeEpisode> { it.isFullEpisode }
                        .thenByDescending { it.publishedIso }
                )

            if (fresh.isNotEmpty() && context != null) {
                // Merge fresh items with existing cached items (capped at 360) so older episodes stay playable!
                val existing = loadCachedEpisodes(context)
                val merged = (fresh + existing)
                    .distinctBy { it.videoId }
                    .sortedWith(
                        compareByDescending<OfficialYouTubeEpisode> { it.isFullEpisode }
                            .thenByDescending { it.publishedIso }
                    )
                    .take(360)
                saveCachedEpisodes(context, merged)
                merged
            } else if (fresh.isEmpty() && context != null) {
                loadCachedEpisodes(context)
            } else {
                fresh
            }
        }

    private fun fetchChannelFeed(channel: OfficialYouTubeChannel): List<OfficialYouTubeEpisode> {
        val url = "https://www.youtube.com/feeds/videos.xml?channel_id=${channel.id}"
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "DABBA-TV-Android/2.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Feed skipped for ${channel.name}: HTTP ${response.code}")
                    return emptyList()
                }
                val xml = response.body?.string().orEmpty()
                if (xml.isBlank()) return emptyList()
                parseAtomFeed(xml, channel)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Feed error for ${channel.name}", e)
            emptyList()
        }
    }

    private fun parseAtomFeed(
        xml: String,
        channel: OfficialYouTubeChannel
    ): List<OfficialYouTubeEpisode> {
        val results = mutableListOf<OfficialYouTubeEpisode>()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var insideEntry = false
        var currentTag = ""
        var videoId = ""
        var title = ""
        var published = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name ?: ""
                    if (name == "entry") {
                        insideEntry = true
                        videoId = ""
                        title = ""
                        published = ""
                    }
                    currentTag = name
                }
                XmlPullParser.TEXT -> {
                    if (insideEntry) {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            when (currentTag) {
                                "yt:videoId" -> videoId = text
                                "title" -> if (title.isBlank()) title = text
                                "published" -> published = text
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "entry" && insideEntry) {
                        insideEntry = false
                        val lower = title.lowercase()
                        val isShort = lower.contains("#shorts") || lower.contains("shorts")
                        if (videoId.isNotBlank() && title.isNotBlank() && !isShort) {
                            val isEpisodeOrMovie = isFullPlayableTitle(lower, channel.defaultCategory)
                            val category = detectCategory(lower, channel.defaultCategory)
                            val lang = detectLanguage(lower, channel.defaultLanguage)
                            results.add(
                                OfficialYouTubeEpisode(
                                    videoId = videoId,
                                    title = cleanTitle(title),
                                    channelName = channel.name,
                                    publishedIso = published,
                                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                                    tag = detectBadgeTag(lower, category, lang, channel.regionTag),
                                    isFullEpisode = isEpisodeOrMovie,
                                    categoryKey = category.key,
                                    languageKey = lang.key
                                )
                            )
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return results
    }

    private fun isFullPlayableTitle(lower: String, defaultCat: MediaCategory): Boolean {
        if (defaultCat != MediaCategory.ANIME && defaultCat != MediaCategory.ANIME_MOVIE) {
            return lower.contains("full movie") ||
                lower.contains("movie") ||
                lower.contains("film") ||
                lower.contains("full hindi") ||
                lower.contains("full telugu") ||
                lower.contains("full malayalam")
        }
        return lower.contains("episode") ||
            lower.contains("ep ") ||
            lower.contains("marathon") ||
            lower.contains("full movie") ||
            lower.contains("the movie") ||
            Regex("#\\d+").containsMatchIn(lower) ||
            Regex("第\\d+話").containsMatchIn(lower)
    }

    private fun detectCategory(lower: String, defaultCat: MediaCategory): MediaCategory {
        if (defaultCat == MediaCategory.ANIME) {
            if (lower.contains("full movie") || lower.contains("the movie") || lower.contains("film")) {
                return MediaCategory.ANIME_MOVIE
            }
        }
        return when {
            lower.contains("malayalam") -> MediaCategory.MOLLYWOOD
            lower.contains("telugu full movie") -> MediaCategory.TOLLYWOOD
            else -> defaultCat
        }
    }

    private fun detectLanguage(lower: String, defaultLang: LanguageTag): LanguageTag {
        return when {
            lower.contains("hindi dub") || lower.contains("in hindi") || lower.contains("hindi movie") -> LanguageTag.HINDI
            lower.contains("telugu dub") || lower.contains("telugu movie") -> LanguageTag.TELUGU
            lower.contains("tamil dub") || lower.contains("tamil movie") -> LanguageTag.TAMIL
            lower.contains("malayalam") -> LanguageTag.MALAYALAM
            lower.contains("marathon") -> LanguageTag.MARATHON
            lower.contains("english dub") || lower.contains("en dub") -> LanguageTag.EN_DUB
            lower.contains("english sub") || lower.contains("en sub") -> LanguageTag.EN_SUB
            else -> defaultLang
        }
    }

    private fun detectBadgeTag(
        lower: String,
        category: MediaCategory,
        language: LanguageTag,
        regionTag: String
    ): String {
        return when {
            language == LanguageTag.MARATHON -> "Marathon"
            lower.contains("hindi dub") -> "Hindi Dub"
            lower.contains("telugu dub") -> "Telugu Dub"
            lower.contains("tamil dub") -> "Tamil Dub"
            lower.contains("english dub") || lower.contains("en dub") -> "EN Dub"
            lower.contains("english sub") || lower.contains("en sub") -> "EN Sub"
            lower.contains("full movie") -> "Full Movie"
            lower.contains("pv") || lower.contains("trailer") || lower.contains("teaser") || lower.contains("預告") -> "Trailer"
            category == MediaCategory.ANIME_MOVIE -> "Anime Movie"
            category == MediaCategory.HOLLYWOOD -> "Hollywood"
            category == MediaCategory.BOLLYWOOD -> "Bollywood"
            category == MediaCategory.TOLLYWOOD -> "Tollywood"
            category == MediaCategory.MOLLYWOOD -> "Mollywood"
            lower.contains("episode") || Regex("#\\d+").containsMatchIn(lower) -> "Free EP"
            else -> regionTag
        }
    }

    private fun cleanTitle(raw: String): String {
        return raw.replace("🔴", "").trim()
    }

    fun extractYouTubeVideoId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val trimmed = url.trim()
        val patterns = listOf(
            Regex("""[?&]v=([A-Za-z0-9_-]{11})"""),
            Regex("""youtu\.be/([A-Za-z0-9_-]{11})"""),
            Regex("""youtube\.com/embed/([A-Za-z0-9_-]{11})"""),
            Regex("""youtube-nocookie\.com/embed/([A-Za-z0-9_-]{11})""")
        )
        for (pattern in patterns) {
            val match = pattern.find(trimmed)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    fun findMatchingEpisodes(
        animeTitle: String,
        feed: List<OfficialYouTubeEpisode>,
        maxCount: Int = 8
    ): List<OfficialYouTubeEpisode> {
        val tokens = animeTitle.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter {
                it.length >= 4 && it !in setOf(
                    "season", "part", "movie", "anime", "series", "with", "from", "that", "this", "full"
                )
            }
        if (tokens.isEmpty()) return emptyList()

        return feed.mapNotNull { ep ->
            val epLower = ep.title.lowercase()
            val hits = tokens.count { epLower.contains(it) }
            val threshold = if (tokens.size == 1) 1 else 2
            if (hits >= threshold) hits to ep else null
        }
            .sortedWith(
                compareByDescending<Pair<Int, OfficialYouTubeEpisode>> { it.first }
                    .thenByDescending { it.second.isFullEpisode }
            )
            .map { it.second }
            .take(maxCount)
    }

    fun filterLibrary(
        feed: List<OfficialYouTubeEpisode>,
        query: String = "",
        category: MediaCategory = MediaCategory.ALL,
        language: LanguageTag = LanguageTag.ALL
    ): List<OfficialYouTubeEpisode> {
        val trimmed = query.trim().lowercase()
        return feed.filter { item ->
            val matchesCat = category == MediaCategory.ALL || item.category == category
            val matchesLang = language == LanguageTag.ALL ||
                item.language == language ||
                (language == LanguageTag.MARATHON && item.title.contains("marathon", ignoreCase = true)) ||
                (language == LanguageTag.EN_SUB && item.tag.contains("sub", ignoreCase = true)) ||
                (language == LanguageTag.HINDI && (item.title.contains("hindi", ignoreCase = true) || item.category == MediaCategory.BOLLYWOOD)) ||
                (language == LanguageTag.TELUGU && (item.title.contains("telugu", ignoreCase = true) || item.category == MediaCategory.TOLLYWOOD)) ||
                (language == LanguageTag.TAMIL && item.title.contains("tamil", ignoreCase = true)) ||
                (language == LanguageTag.MALAYALAM && (item.title.contains("malayalam", ignoreCase = true) || item.category == MediaCategory.MOLLYWOOD))
            val matchesQuery = trimmed.isBlank() ||
                item.title.lowercase().contains(trimmed) ||
                item.channelName.lowercase().contains(trimmed) ||
                item.tag.lowercase().contains(trimmed) ||
                item.category.label.lowercase().contains(trimmed)
            matchesCat && matchesLang && matchesQuery
        }
    }
}
