package com.example.data.repository

import com.example.data.model.AnimeItem
import com.example.data.model.EpisodeItem
import com.example.data.remote.JikanClient
import com.example.data.remote.JikanClient.toDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

class AnimeCatalogRepository {
    private val api = JikanClient.service

    @Volatile
    private var cachedAiring: List<AnimeItem> = emptyList()

    @Volatile
    private var cachedMovies: List<AnimeItem> = emptyList()

    @Volatile
    private var cachedTop: List<AnimeItem> = emptyList()

    suspend fun getAiringNow(forceRefresh: Boolean = false): Result<List<AnimeItem>> {
        if (!forceRefresh && cachedAiring.isNotEmpty()) return Result.success(cachedAiring)
        return try {
            val items = api.getSeasonNow(limit = 16).data.map { it.toDomain() }
                .distinctBy { it.malId }
            cachedAiring = items
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getTopSeries(forceRefresh: Boolean = false): Result<List<AnimeItem>> {
        if (!forceRefresh && cachedTop.isNotEmpty()) return Result.success(cachedTop)
        return try {
            delay(350L) // Respect Jikan public API rate limit (3 req/sec)
            val items = api.getTopAnime(filter = "bypopularity", type = "tv", limit = 18).data
                .map { it.toDomain() }
                .distinctBy { it.malId }
            cachedTop = items
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getTopMovies(forceRefresh: Boolean = false): Result<List<AnimeItem>> {
        if (!forceRefresh && cachedMovies.isNotEmpty()) return Result.success(cachedMovies)
        return try {
            delay(650L) // Respect Jikan public API rate limit
            val items = api.getTopAnime(type = "movie", limit = 16).data
                .map { it.toDomain() }
                .distinctBy { it.malId }
            cachedMovies = items
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun search(query: String, typeFilter: String? = null): Result<List<AnimeItem>> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return Result.success(emptyList())
        return try {
            val items = api.searchAnime(query = trimmed, type = typeFilter, limit = 20).data
                .map { it.toDomain() }
                .distinctBy { it.malId }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getAnimeDetail(malId: Int): Result<AnimeItem> {
        return try {
            val dto = api.getAnimeFull(malId).data
                ?: return Result.failure(IllegalStateException("Anime details unavailable."))
            Result.success(dto.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getEpisodes(malId: Int, fallbackCount: Int): List<EpisodeItem> {
        return try {
            val remote = api.getAnimeEpisodes(malId).data.map { it.toDomain() }
            if (remote.isNotEmpty()) {
                remote
            } else {
                buildSyntheticEpisodes(fallbackCount)
            }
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
}
