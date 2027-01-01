package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.model.AnimeItem
import com.example.data.model.UiState
import com.example.data.remote.LanguageTag
import com.example.data.remote.MediaCategory
import com.example.data.remote.OfficialYouTubeEpisode
import com.example.data.remote.OfficialYouTubeFeed
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianVoid

private val QUICK_SEARCHES = listOf(
    "Hindi", "Telugu", "Tamil", "Malayalam",
    "Hollywood", "Bollywood", "Tollywood", "Mollywood",
    "Marathon", "Hunter", "Attack on Titan", "Railgun"
)

@Composable
fun SearchScreen(
    query: String,
    typeFilter: String?,
    resultsState: UiState<List<AnimeItem>>,
    fallbackCatalog: List<AnimeItem>,
    officialEpisodes: List<OfficialYouTubeEpisode>,
    selectedCategory: MediaCategory,
    selectedLanguage: LanguageTag,
    onSelectCategory: (MediaCategory) -> Unit,
    onSelectLanguage: (LanguageTag) -> Unit,
    onQueryChange: (String) -> Unit,
    onTypeFilterChange: (String?) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onPlayOfficialEpisode: (OfficialYouTubeEpisode) -> Unit,
    onAnimeClick: (AnimeItem) -> Unit
) {
    val matchingInApp = remember(officialEpisodes, query, selectedCategory, selectedLanguage) {
        OfficialYouTubeFeed.filterLibrary(
            feed = officialEpisodes,
            query = query,
            category = selectedCategory,
            language = selectedLanguage
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("search_screen")
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            Text(
                text = "Discover",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Search free anime, movies & all sub/dub languages",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search anime, Hollywood, Bollywood, Telugu...") },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = ElectricCyan)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmitSearch(query) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_input_field")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Category chips (Anime, Anime Movies, Hollywood, Bollywood, Tollywood, Mollywood)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MediaCategory.entries, key = { "sc_${it.key}" }) { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { onSelectCategory(category) },
                        label = { Text(category.label) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan,
                            selectedLabelColor = ObsidianVoid
                        ),
                        modifier = Modifier.testTag("search_category_${category.key.lowercase()}")
                    )
                }
            }

            // Sub / Dub Language chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LanguageTag.entries, key = { "sl_${it.key}" }) { lang ->
                    FilterChip(
                        selected = selectedLanguage == lang,
                        onClick = { onSelectLanguage(lang) },
                        label = { Text(lang.label) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AuroraViolet,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("search_lang_${lang.key.lowercase()}")
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Quick search pills when query is empty
            if (query.trim().length < 2) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(QUICK_SEARCHES) { suggestion ->
                            LiquidGlassCard(
                                shape = CircleShape,
                                onClick = { onSubmitSearch(suggestion) }
                            ) {
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Playable Free In-App Matches (Anime + Hollywood + Bollywood + Tollywood + Mollywood)
            item {
                Text(
                    text = "Playable Free In-App (${matchingInApp.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }

            if (matchingInApp.isEmpty()) {
                item {
                    LiquidGlassCard(
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .fillMaxWidth()
                    ) {
                        Text(
                            text = "No in-app free videos matched \"$query\" with these filters. Try clearing filters or searching another keyword.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(matchingInApp.take(40), key = { "inapp_${it.videoId}" }) { ep ->
                    OfficialEpisodeCard(
                        episode = ep,
                        onClick = { onPlayOfficialEpisode(ep) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    )
                }
            }

            // Live Anime Catalog Matches (for trailers & metadata)
            if (query.trim().length >= 2) {
                item {
                    Text(
                        text = "Anime Catalog & Trailers",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
                when (resultsState) {
                    is UiState.Loading -> item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = ElectricCyan)
                        }
                    }
                    is UiState.Error -> item {
                        Text(
                            text = resultsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }
                    is UiState.Success -> {
                        if (resultsState.data.isNotEmpty()) {
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(resultsState.data, key = { "res_${it.malId}" }) { anime ->
                                        AnimePosterCard(
                                            anime = anime,
                                            onClick = { onAnimeClick(anime) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (fallbackCatalog.isNotEmpty()) {
                item {
                    Text(
                        text = "Trending Anime Trailers",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(fallbackCatalog.take(15), key = { "tr_${it.malId}" }) { anime ->
                            AnimePosterCard(
                                anime = anime,
                                onClick = { onAnimeClick(anime) }
                            )
                        }
                    }
                }
            }
        }
    }
}
