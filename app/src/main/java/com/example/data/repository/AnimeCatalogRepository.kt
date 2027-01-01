package com.example.data.repository

import android.util.Log
import com.example.data.model.AnimeItem
import com.example.data.model.EpisodeItem
import com.example.data.model.RecentEpisodeItem
import com.example.data.remote.AniListCatalogBundle
import com.example.data.remote.AniListClient
import com.example.data.remote.JikanClient
import com.example.data.remote.JikanClient.toDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private const val TAG = "AnimeCatalogRepo"

class AnimeCatalogRepository {
    private val jikan = JikanClient.service

    @Volatile
    private var cachedBundle: AniListCatalogBundle? = null

    suspend fun loadHomeBundle(forceRefresh: Boolean = false): Result<AniListCatalogBundle> {
        val current = cachedBundle
        if (!forceRefresh && current != null && current.hasAnyAnime()) {
            return Result.success(current)
        }

        // Primary: AniList GraphQL (fast single call, airing schedule + official streaming links)
        val aniListResult = try {
            val bundle = AniListClient.fetchHomeBundle()
            if (bundle.hasAnyAnime()) {
                cachedBundle = bundle
                return Result.success(bundle)
            }
            Result.failure<AniListCatalogBundle>(IllegalStateException("AniList returned empty catalog."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "AniList home bundle failed, falling back to Jikan v4", e)
            Result.failure(e)
        }

        // Secondary fallback: Jikan v4 REST API
        return try {
            val airing = runCatching { jikan.getSeasonNow(limit = 16).data.map { it.toDomain() } }
                .getOrDefault(emptyList())
                .distinctBy { it.malId }
            delay(350L)
            val topSeries = runCatching {
                jikan.getTopAnime(filter = "bypopularity", type = "tv", limit = 18).data.map { it.toDomain() }
            }.getOrDefault(emptyList()).distinctBy { it.malId }
            delay(350L)
            val topMovies = runCatching {
                jikan.getTopAnime(type = "movie", limit = 16).data.map { it.toDomain() }
            }.getOrDefault(emptyList()).distinctBy { it.malId }

            val fallbackBundle = AniListCatalogBundle(
                recentEpisodes = emptyList(),
                airingNow = airing,
                topSeries = topSeries,
                topMovies = topMovies
            )
            if (fallbackBundle.hasAnyAnime()) {
                cachedBundle = fallbackBundle
                Result.success(fallbackBundle)
            } else {
                val err = aniListResult.exceptionOrNull()
                    ?: IllegalStateException("Unable to load anime catalog from AniList or Jikan. Please check your internet connection.")
                Result.failure(err)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Jikan fallback failed", e)
            Result.failure(e)
        }
    }

    suspend fun search(query: String, typeFilter: String? = null): Result<List<AnimeItem>> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return Result.success(emptyList())

        // Try AniList first (returns real official streaming links)
        val aniListErr = try {
            val results = AniListClient.searchAnime(trimmed, typeFilter)
            if (results.isNotEmpty()) return Result.success(results)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "AniList search failed, falling back to Jikan", e)
            e
        }

        // Fallback to Jikan v4
        return try {
            val items = jikan.searchAnime(query = trimmed, type = typeFilter, limit = 20).data
                .map { it.toDomain() }
                .distinctBy { it.malId }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(aniListErr ?: e)
        }
    }

    suspend fun getAnimeDetail(malId: Int): Result<AnimeItem> {
        val aniListDetail = try {
            if (malId < 1_000_000) AniListClient.fetchAnimeByMalId(malId) else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "AniList detail failed for $malId", e)
            null
        }
        if (aniListDetail != null) return Result.success(aniListDetail)

        return try {
            val dto = jikan.getAnimeFull(malId).data
                ?: return Result.failure(IllegalStateException("Anime details unavailable."))
            Result.success(dto.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getEpisodes(malId: Int, fallbackCount: Int): List<EpisodeItem> {
        if (malId >= 1_000_000) {
            return buildSyntheticEpisodes(fallbackCount)
        }
        return try {
            val remote = jikan.getAnimeEpisodes(malId).data.map { it.toDomain() }
            if (remote.isNotEmpty()) remote else buildSyntheticEpisodes(fallbackCount)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            buildSyntheticEpisodes(fallbackCount)
        }
    }

    private fun buildSyntheticEpisodes(count: Int): List<EpisodeItem> {
        val safeCount = count.coerceIn(1, 24)
        return (1..safeCount).map { ep ->
            EpisodeItem(number = ep, title = "Episode $ep")
        }
    }

    private fun AniListCatalogBundle.hasAnyAnime(): Boolean =
        recentEpisodes.isNotEmpty() || airingNow.isNotEmpty() || topSeries.isNotEmpty() || topMovies.isNotEmpty()
}
