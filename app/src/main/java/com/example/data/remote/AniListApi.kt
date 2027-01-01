package com.example.data.remote

import android.text.Html
import com.example.data.model.AnimeItem
import com.example.data.model.RecentEpisodeItem
import com.example.data.model.StreamingLink
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AniListCatalogBundle(
    val recentEpisodes: List<RecentEpisodeItem>,
    val airingNow: List<AnimeItem>,
    val topSeries: List<AnimeItem>,
    val topMovies: List<AnimeItem>
)

object AniListClient {
    private const val ENDPOINT = "https://graphql.anilist.co"
    private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private const val MEDIA_FIELDS = """
        id
        idMal
        title { romaji english userPreferred }
        coverImage { extraLarge large }
        bannerImage
        description(asHtml: false)
        format
        episodes
        averageScore
        seasonYear
        status
        genres
        duration
        studios(isMain: true) { nodes { name } }
        trailer { id site }
        siteUrl
        externalLinks { site url type }
    """

    suspend fun fetchHomeBundle(): AniListCatalogBundle = withContext(Dispatchers.IO) {
        val nowSec = System.currentTimeMillis() / 1000L
        val threeDaysAgoSec = nowSec - (72L * 3600L)
        val query = """
            query (${'$'}minTime: Int, ${'$'}maxTime: Int) {
              recent: Page(page: 1, perPage: 16) {
                airingSchedules(airingAt_greater: ${'$'}minTime, airingAt_lesser: ${'$'}maxTime, sort: [TIME_DESC]) {
                  id
                  episode
                  airingAt
                  media { $MEDIA_FIELDS }
                }
              }
              airing: Page(page: 1, perPage: 18) {
                media(type: ANIME, status: RELEASING, sort: [TRENDING_DESC, POPULARITY_DESC], isAdult: false) {
                  $MEDIA_FIELDS
                }
              }
              topSeries: Page(page: 1, perPage: 18) {
                media(type: ANIME, format_in: [TV, TV_SHORT, ONA], sort: [POPULARITY_DESC], isAdult: false) {
                  $MEDIA_FIELDS
                }
              }
              topMovies: Page(page: 1, perPage: 16) {
                media(type: ANIME, format: MOVIE, sort: [SCORE_DESC, POPULARITY_DESC], isAdult: false) {
                  $MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()

        val variables = JSONObject()
            .put("minTime", threeDaysAgoSec.toInt())
            .put("maxTime", nowSec.toInt())

        val data = executeGraphQl(query, variables)
        val recentArr = data.optJSONObject("recent")?.optJSONArray("airingSchedules") ?: JSONArray()
        val recent = mutableListOf<RecentEpisodeItem>()
        for (i in 0 until recentArr.length()) {
            val row = recentArr.optJSONObject(i) ?: continue
            val mediaObj = row.optJSONObject("media") ?: continue
            val anime = parseMedia(mediaObj) ?: continue
            recent += RecentEpisodeItem(
                id = "${row.optInt("id", i)}",
                episode = row.optInt("episode", 1),
                airingAtSeconds = row.optLong("airingAt", nowSec),
                anime = anime
            )
        }

        val airing = parseMediaList(data.optJSONObject("airing")?.optJSONArray("media"))
        val topSeries = parseMediaList(data.optJSONObject("topSeries")?.optJSONArray("media"))
        val topMovies = parseMediaList(data.optJSONObject("topMovies")?.optJSONArray("media"))

        AniListCatalogBundle(
            recentEpisodes = recent.distinctBy { "${it.anime.malId}_${it.episode}" },
            airingNow = airing.distinctBy { it.malId },
            topSeries = topSeries.distinctBy { it.malId },
            topMovies = topMovies.distinctBy { it.malId }
        )
    }

    suspend fun searchAnime(queryText: String, typeFilter: String? = null): List<AnimeItem> =
        withContext(Dispatchers.IO) {
            val formatClause = when (typeFilter?.lowercase()) {
                "movie" -> ", format: MOVIE"
                "tv" -> ", format_in: [TV, TV_SHORT]"
                "ova" -> ", format_in: [OVA, SPECIAL]"
                else -> ""
            }
            val query = """
                query (${'$'}search: String) {
                  Page(page: 1, perPage: 20) {
                    media(type: ANIME, search: ${'$'}search, sort: [SEARCH_MATCH, POPULARITY_DESC], isAdult: false$formatClause) {
                      $MEDIA_FIELDS
                    }
                  }
                }
            """.trimIndent()
            val data = executeGraphQl(query, JSONObject().put("search", queryText.trim()))
            parseMediaList(data.optJSONObject("Page")?.optJSONArray("media"))
                .distinctBy { it.malId }
        }

    suspend fun fetchAnimeByMalId(malId: Int): AnimeItem? = withContext(Dispatchers.IO) {
        val query = """
            query (${'$'}idMal: Int) {
              Media(idMal: ${'$'}idMal, type: ANIME) {
                $MEDIA_FIELDS
              }
            }
        """.trimIndent()
        val data = executeGraphQl(query, JSONObject().put("idMal", malId))
        val obj = data.optJSONObject("Media") ?: return@withContext null
        parseMedia(obj)
    }

    private fun executeGraphQl(query: String, variables: JSONObject): JSONObject {
        val payload = JSONObject()
            .put("query", query)
            .put("variables", variables)
            .toString()
            .toRequestBody(JSON_TYPE)

        val request = Request.Builder()
            .url(ENDPOINT)
            .post(payload)
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("AniList HTTP ${response.code}")
            }
            val root = JSONObject(body)
            return root.optJSONObject("data")
                ?: throw IllegalStateException("AniList returned empty data")
        }
    }

    private fun parseMediaList(arr: JSONArray?): List<AnimeItem> {
        if (arr == null) return emptyList()
        val out = mutableListOf<AnimeItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseMedia(obj)?.let(out::add)
        }
        return out
    }

    private fun parseMedia(obj: JSONObject): AnimeItem? {
        val aniId = obj.optInt("id", 0)
        val malId = obj.optInt("idMal", 0).takeIf { it > 0 } ?: (1_000_000 + aniId)
        val titleObj = obj.optJSONObject("title")
        val romaji = titleObj?.optString("romaji").orEmpty()
        val english = titleObj?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
        val userPref = titleObj?.optString("userPreferred").orEmpty()
        val title = romaji.ifBlank { english.orEmpty() }.ifBlank { userPref }.ifBlank { return null }

        val coverObj = obj.optJSONObject("coverImage")
        val imageUrl = coverObj?.optString("extraLarge")?.takeIf { it.isNotBlank() && it != "null" }
            ?: coverObj?.optString("large")?.takeIf { it.isNotBlank() && it != "null" }
            ?: ""
        val bannerUrl = obj.optString("bannerImage").takeIf { it.isNotBlank() && it != "null" } ?: imageUrl

        val rawDesc = obj.optString("description").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val cleanDesc = Html.fromHtml(rawDesc, Html.FROM_HTML_MODE_LEGACY)
            .toString()
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { "Official synopsis updating soon." }

        val format = when (obj.optString("format").uppercase()) {
            "TV_SHORT" -> "TV"
            "MOVIE" -> "Movie"
            "OVA" -> "OVA"
            "ONA" -> "ONA"
            "SPECIAL" -> "Special"
            else -> "TV"
        }

        val episodes = if (obj.isNull("episodes")) null else obj.optInt("episodes").takeIf { it > 0 }
        val score = if (obj.isNull("averageScore")) null else obj.optInt("averageScore").takeIf { it > 0 }?.div(10.0)
        val year = if (obj.isNull("seasonYear")) null else obj.optInt("seasonYear").takeIf { it > 0 }
        val status = when (obj.optString("status").uppercase()) {
            "RELEASING" -> "Currently Airing"
            "FINISHED" -> "Finished Airing"
            "NOT_YET_RELEASED" -> "Upcoming"
            "HIATUS" -> "On Hiatus"
            else -> "Unknown"
        }

        val genresArr = obj.optJSONArray("genres")
        val genres = buildList {
            if (genresArr != null) {
                for (g in 0 until genresArr.length()) {
                    genresArr.optString(g)?.takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }.take(8)

        val studio = obj.optJSONObject("studios")
            ?.optJSONArray("nodes")
            ?.optJSONObject(0)
            ?.optString("name")
            ?.takeIf { it.isNotBlank() && it != "null" }

        val trailerObj = obj.optJSONObject("trailer")
        val trailerUrl = if (trailerObj?.optString("site")?.equals("youtube", ignoreCase = true) == true) {
            trailerObj.optString("id")?.takeIf { it.isNotBlank() && it != "null" }?.let {
                "https://www.youtube.com/watch?v=$it"
            }
        } else null

        val linksArr = obj.optJSONArray("externalLinks")
        val streamingLinks = buildList {
            if (linksArr != null) {
                for (idx in 0 until linksArr.length()) {
                    val lk = linksArr.optJSONObject(idx) ?: continue
                    val linkType = lk.optString("type").uppercase()
                    val url = lk.optString("url").takeIf { it.startsWith("https://") } ?: continue
                    val site = lk.optString("site").ifBlank { "Official" }
                    if (linkType == "STREAMING") {
                        add(StreamingLink(site = site, url = url))
                    }
                }
            }
        }.distinctBy { it.site }.take(6)

        val durationMin = if (obj.isNull("duration")) null else obj.optInt("duration").takeIf { it > 0 }

        return AnimeItem(
            malId = malId,
            title = title,
            titleEnglish = english,
            imageUrl = imageUrl,
            bannerUrl = bannerUrl,
            synopsis = cleanDesc,
            type = format,
            episodes = episodes,
            score = score,
            year = year,
            status = status,
            rating = null,
            genres = genres,
            studio = studio,
            trailerUrl = trailerUrl,
            officialUrl = obj.optString("siteUrl").takeIf { it.startsWith("https://") },
            durationText = durationMin?.let { "$it min" },
            streamingLinks = streamingLinks
        )
    }
}
