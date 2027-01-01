package com.example.data.remote

import com.example.data.model.AnimeItem
import com.example.data.model.EpisodeItem
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class JikanListResponse(
    val data: List<JikanAnimeDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class JikanSingleResponse(
    val data: JikanAnimeDto? = null
)

@JsonClass(generateAdapter = true)
data class JikanEpisodesResponse(
    val data: List<JikanEpisodeDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class JikanEpisodeDto(
    @Json(name = "mal_id") val malId: Int = 1,
    val title: String? = null,
    val aired: String? = null,
    val filler: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class JikanAnimeDto(
    @Json(name = "mal_id") val malId: Int,
    val url: String? = null,
    val title: String = "",
    @Json(name = "title_english") val titleEnglish: String? = null,
    val images: JikanImagesDto? = null,
    val trailer: JikanTrailerDto? = null,
    val synopsis: String? = null,
    val type: String? = null,
    val episodes: Int? = null,
    val score: Double? = null,
    val year: Int? = null,
    val status: String? = null,
    val rating: String? = null,
    val duration: String? = null,
    val genres: List<JikanNamedDto> = emptyList(),
    val studios: List<JikanNamedDto> = emptyList()
) {
    fun toDomain(): AnimeItem {
        val poster = images?.jpg?.largeImageUrl
            ?: images?.jpg?.imageUrl
            ?: images?.webp?.largeImageUrl
            ?: ""
        val banner = trailer?.images?.maximumImageUrl
            ?: trailer?.images?.largeImageUrl
            ?: poster
        return AnimeItem(
            malId = malId,
            title = title,
            titleEnglish = titleEnglish,
            imageUrl = poster,
            bannerUrl = banner,
            synopsis = synopsis?.trim().orEmpty().ifBlank { "Synopsis coming soon." },
            type = type ?: "TV",
            episodes = episodes,
            score = score,
            year = year,
            status = status ?: "Unknown",
            rating = rating,
            genres = genres.mapNotNull { it.name }.take(8),
            studio = studios.firstOrNull()?.name,
            trailerUrl = trailer?.url,
            officialUrl = url,
            durationText = duration
        )
    }
}

@JsonClass(generateAdapter = true)
data class JikanImagesDto(
    val jpg: JikanImageSetDto? = null,
    val webp: JikanImageSetDto? = null
)

@JsonClass(generateAdapter = true)
data class JikanImageSetDto(
    @Json(name = "image_url") val imageUrl: String? = null,
    @Json(name = "large_image_url") val largeImageUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class JikanTrailerDto(
    val url: String? = null,
    val images: JikanTrailerImagesDto? = null
)

@JsonClass(generateAdapter = true)
data class JikanTrailerImagesDto(
    @Json(name = "large_image_url") val largeImageUrl: String? = null,
    @Json(name = "maximum_image_url") val maximumImageUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class JikanNamedDto(
    val name: String? = null
)

interface JikanApiService {
    @GET("v4/top/anime")
    suspend fun getTopAnime(
        @Query("filter") filter: String? = null,
        @Query("type") type: String? = null,
        @Query("limit") limit: Int = 18,
        @Query("sfw") sfw: Boolean = true
    ): JikanListResponse

    @GET("v4/seasons/now")
    suspend fun getSeasonNow(
        @Query("limit") limit: Int = 18,
        @Query("sfw") sfw: Boolean = true
    ): JikanListResponse

    @GET("v4/anime")
    suspend fun searchAnime(
        @Query("q") query: String,
        @Query("type") type: String? = null,
        @Query("order_by") orderBy: String = "score",
        @Query("sort") sort: String = "desc",
        @Query("limit") limit: Int = 20,
        @Query("sfw") sfw: Boolean = true
    ): JikanListResponse

    @GET("v4/anime/{id}/full")
    suspend fun getAnimeFull(@Path("id") malId: Int): JikanSingleResponse

    @GET("v4/anime/{id}/episodes")
    suspend fun getAnimeEpisodes(
        @Path("id") malId: Int,
        @Query("page") page: Int = 1
    ): JikanEpisodesResponse
}

object JikanClient {
    private const val BASE_URL = "https://api.jikan.moe/"

    val service: JikanApiService by lazy {
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        val logger = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(logger)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(JikanApiService::class.java)
    }

    fun JikanEpisodeDto.toDomain(): EpisodeItem = EpisodeItem(
        number = malId,
        title = title?.takeIf { it.isNotBlank() } ?: "Episode $malId",
        aired = aired?.take(10),
        isFiller = filler == true
    )
}
