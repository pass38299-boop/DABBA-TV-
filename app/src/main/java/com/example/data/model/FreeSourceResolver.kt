package com.example.data.model

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

enum class FreeProvider(
    val key: String,
    val label: String,
    val shortLabel: String,
    val homeUrl: String,
    val tagline: String
) {
    MUSE_ASIA(
        key = "MUSE_ASIA",
        label = "Muse Asia",
        shortLabel = "Muse Asia",
        homeUrl = "https://www.youtube.com/@MuseAsia",
        tagline = "Official free YouTube anime"
    ),
    ANI_ONE(
        key = "ANI_ONE",
        label = "Ani-One Asia",
        shortLabel = "Ani-One",
        homeUrl = "https://www.youtube.com/@AniOneAsia",
        tagline = "Official free YouTube simulcasts"
    ),
    CRUNCHYROLL(
        key = "CRUNCHYROLL",
        label = "Crunchyroll",
        shortLabel = "Crunchyroll",
        homeUrl = "https://www.crunchyroll.com/videos/popular",
        tagline = "Official free-tier episodes"
    ),
    TUBI(
        key = "TUBI",
        label = "Tubi",
        shortLabel = "Tubi",
        homeUrl = "https://tubitv.com/category/anime",
        tagline = "Ad-supported free anime catalog"
    ),
    RETROCRUSH(
        key = "RETROCRUSH",
        label = "RetroCrush",
        shortLabel = "RetroCrush",
        homeUrl = "https://www.retrocrush.tv/",
        tagline = "Classic free anime streams"
    ),
    OPEN_LICENSE(
        key = "OPEN_LICENSE",
        label = "Open Streams",
        shortLabel = "Open MP4",
        homeUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
        tagline = "Built-in player & offline vault"
    );

    fun buildSearchUrl(title: String, episodeNumber: Int? = null): String {
        val cleaned = title.trim()
        val withEp = if (episodeNumber != null && episodeNumber > 0) "$cleaned episode $episodeNumber" else cleaned
        val encoded = Uri.encode(cleaned)
        val encodedWithEp = Uri.encode(withEp)
        return when (this) {
            MUSE_ASIA -> "https://www.youtube.com/@MuseAsia/search?query=$encodedWithEp"
            ANI_ONE -> "https://www.youtube.com/@AniOneAsia/search?query=$encodedWithEp"
            CRUNCHYROLL -> "https://www.crunchyroll.com/search?q=$encoded"
            TUBI -> "https://tubitv.com/search/$encoded"
            RETROCRUSH -> "https://www.retrocrush.tv/?s=$encoded"
            OPEN_LICENSE -> SAMPLE_ANIME_STREAMS[((episodeNumber ?: 1) - 1).mod(SAMPLE_ANIME_STREAMS.size)]
        }
    }

    companion object {
        val externalCatalogProviders: List<FreeProvider> = listOf(
            MUSE_ASIA,
            ANI_ONE,
            CRUNCHYROLL,
            TUBI,
            RETROCRUSH
        )

        fun fromKey(key: String): FreeProvider? = entries.firstOrNull { it.key == key }
    }
}

data class ResolvedSource(
    val label: String,
    val badge: String,
    val url: String,
    val providerKey: String,
    val isDirectOfficial: Boolean = false
)

object FreeSourceResolver {

    fun resolveSources(
        anime: AnimeItem,
        episodeNumber: Int? = null,
        preferredProviderKeys: Set<String> = FreeProvider.externalCatalogProviders.map { it.key }.toSet()
    ): List<ResolvedSource> {
        val results = mutableListOf<ResolvedSource>()
        val seenSites = mutableSetOf<String>()
        val seenUrls = mutableSetOf<String>()

        // 1. Live official streaming links from AniList first
        anime.streamingLinks.forEach { link ->
            val safeUrl = link.url.trim()
            if (safeUrl.startsWith("https://", ignoreCase = true) && seenUrls.add(safeUrl)) {
                val siteLower = link.site.lowercase()
                val mappedKey = when {
                    siteLower.contains("crunchyroll") -> FreeProvider.CRUNCHYROLL.key
                    siteLower.contains("tubi") -> FreeProvider.TUBI.key
                    siteLower.contains("retrocrush") -> FreeProvider.RETROCRUSH.key
                    siteLower.contains("muse") -> FreeProvider.MUSE_ASIA.key
                    siteLower.contains("ani-one") || siteLower.contains("anione") -> FreeProvider.ANI_ONE.key
                    else -> "OFFICIAL"
                }
                seenSites.add(siteLower)
                results.add(
                    ResolvedSource(
                        label = link.site,
                        badge = "Official Direct",
                        url = safeUrl,
                        providerKey = mappedKey,
                        isDirectOfficial = true
                    )
                )
            }
        }

        // 2. Prioritize user's preferred free providers first, then remaining legal providers
        val orderedProviders = FreeProvider.externalCatalogProviders.sortedByDescending {
            preferredProviderKeys.contains(it.key)
        }

        orderedProviders.forEach { provider ->
            val alreadyDirect = seenSites.any { site ->
                when (provider) {
                    FreeProvider.MUSE_ASIA -> site.contains("muse")
                    FreeProvider.ANI_ONE -> site.contains("ani-one") || site.contains("anione")
                    FreeProvider.CRUNCHYROLL -> site.contains("crunchyroll")
                    FreeProvider.TUBI -> site.contains("tubi")
                    FreeProvider.RETROCRUSH -> site.contains("retrocrush")
                    FreeProvider.OPEN_LICENSE -> false
                }
            }
            if (!alreadyDirect) {
                val searchUrl = provider.buildSearchUrl(anime.bestTitle, episodeNumber)
                if (seenUrls.add(searchUrl)) {
                    val badge = when (provider) {
                        FreeProvider.MUSE_ASIA, FreeProvider.ANI_ONE -> "Free YouTube"
                        FreeProvider.CRUNCHYROLL -> "Free Tier"
                        FreeProvider.TUBI, FreeProvider.RETROCRUSH -> "Free w/ Ads"
                        FreeProvider.OPEN_LICENSE -> "Open Stream"
                    }
                    results.add(
                        ResolvedSource(
                            label = provider.label,
                            badge = badge,
                            url = searchUrl,
                            providerKey = provider.key,
                            isDirectOfficial = false
                        )
                    )
                }
            }
        }

        return results
    }

    fun buildQuickProviderLinks(
        title: String,
        episodeNumber: Int? = null,
        maxCount: Int = 3
    ): List<Pair<FreeProvider, String>> {
        return listOf(FreeProvider.MUSE_ASIA, FreeProvider.ANI_ONE, FreeProvider.CRUNCHYROLL, FreeProvider.TUBI)
            .take(maxCount)
            .map { provider -> provider to provider.buildSearchUrl(title, episodeNumber) }
    }

    fun openExternalSource(context: Context, url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true) &&
            !trimmed.startsWith("http://", ignoreCase = true)
        ) {
            Toast.makeText(context, "Invalid streaming link.", Toast.LENGTH_SHORT).show()
            return false
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrElse {
            Toast.makeText(context, "No browser or app available to open this source.", Toast.LENGTH_SHORT).show()
            false
        }
    }
}
