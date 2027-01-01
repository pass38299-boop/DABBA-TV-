package com.example.data.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.util.concurrent.TimeUnit

data class OfficialYouTubeChannel(
    val id: String,
    val name: String,
    val regionTag: String
)

data class OfficialYouTubeEpisode(
    val videoId: String,
    val title: String,
    val channelName: String,
    val publishedIso: String,
    val thumbnailUrl: String,
    val tag: String,
    val isFullEpisode: Boolean
) {
    val watchUrl: String get() = "https://www.youtube.com/watch?v=$videoId"
}

object OfficialYouTubeFeed {
    private const val TAG = "OfficialYouTubeFeed"

    val OFFICIAL_CHANNELS = listOf(
        OfficialYouTubeChannel(
            id = "UCGbshtvS9t-8CW11W7TooQg",
            name = "Muse Asia",
            regionTag = "EN Sub"
        ),
        OfficialYouTubeChannel(
            id = "UCYYhAzgWuxPauRXdPpLAX3Q",
            name = "Muse India",
            regionTag = "Multi-Dub"
        ),
        OfficialYouTubeChannel(
            id = "UC0wNSTMWIL3qaorLx0jie6A",
            name = "Ani-One Asia",
            regionTag = "Asia Sub"
        )
    )

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchLatestOfficialEpisodes(): List<OfficialYouTubeEpisode> = withContext(Dispatchers.IO) {
        coroutineScope {
            val allLists = OFFICIAL_CHANNELS.map { channel ->
                async { fetchChannelFeed(channel) }
            }.awaitAll()

            allLists
                .flatten()
                .distinctBy { it.videoId }
                .sortedWith(
                    compareByDescending<OfficialYouTubeEpisode> { it.isFullEpisode }
                        .thenByDescending { it.publishedIso }
                )
        }
    }

    private fun fetchChannelFeed(channel: OfficialYouTubeChannel): List<OfficialYouTubeEpisode> {
        val url = "https://www.youtube.com/feeds/videos.xml?channel_id=${channel.id}"
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "DABBA-TV-Android/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Feed failed for ${channel.name}: HTTP ${response.code}")
                    return emptyList()
                }
                val xml = response.body?.string().orEmpty()
                if (xml.isBlank()) return emptyList()
                parseAtomFeed(xml, channel)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to fetch feed for ${channel.name}", e)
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
                            val isEpisode = isFullEpisodeTitle(lower)
                            results.add(
                                OfficialYouTubeEpisode(
                                    videoId = videoId,
                                    title = cleanTitle(title),
                                    channelName = channel.name,
                                    publishedIso = published,
                                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                                    tag = detectBadgeTag(lower, channel.regionTag),
                                    isFullEpisode = isEpisode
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

    private fun isFullEpisodeTitle(lower: String): Boolean {
        return lower.contains("episode") ||
            lower.contains("ep ") ||
            lower.contains("marathon") ||
            Regex("#\\d+").containsMatchIn(lower) ||
            Regex("第\\d+話").containsMatchIn(lower)
    }

    private fun detectBadgeTag(lower: String, defaultTag: String): String {
        return when {
            lower.contains("hindi dub") -> "Hindi Dub"
            lower.contains("telugu dub") -> "Telugu Dub"
            lower.contains("tamil dub") -> "Tamil Dub"
            lower.contains("marathon") -> "Marathon"
            lower.contains("en sub") || lower.contains("english sub") -> "EN Sub"
            lower.contains("pv") || lower.contains("trailer") || lower.contains("預告") -> "Trailer"
            lower.contains("episode") || Regex("#\\d+").containsMatchIn(lower) -> "Free EP"
            else -> defaultTag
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
        maxCount: Int = 6
    ): List<OfficialYouTubeEpisode> {
        val tokens = animeTitle.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 4 && it !in setOf("season", "part", "movie", "anime", "series", "with", "from", "that", "this") }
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
}
