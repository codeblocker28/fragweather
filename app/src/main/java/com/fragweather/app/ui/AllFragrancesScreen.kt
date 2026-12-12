package com.fragweather.app.ui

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fragweather.app.data.Perfume
import com.fragweather.app.data.Weather
import com.fragweather.app.scoring.ScoringEngine
import java.util.Locale

/**
 * All Fragrances tab: instant FTS4 search over the full 140,228-perfume
 * catalogue plus a lazy, paginated browse list (50 rows per page, ordered
 * by vote_count). Every row carries today's live suitability % and a
 * one-tap + Wardrobe button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllFragrancesScreen(
    viewModel: FragWeatherViewModel,
    catalogueReady: Boolean,
    catalogueCount: Long,
    weather: Weather?,
    onPerfumeClick: (Perfume) -> Unit,
    modifier: Modifier = Modifier
) {
    val query by viewModel.allQuery.collectAsStateWithLifecycle()
    val items by viewModel.allItems.collectAsStateWithLifecycle()
    val loading by viewModel.allLoading.collectAsStateWithLifecycle()
    val endReached by viewModel.allEndReached.collectAsStateWithLifecycle()
    val wardrobe by viewModel.wardrobe.collectAsStateWithLifecycle()
    val inWardrobeIds = wardrobe.map { it.perfumeId }.toSet()

    val listState = rememberLazyListState()

    // Load the next page when the user scrolls near the bottom.
    LaunchedEffect(listState, items.size, endReached, loading) {
        snapshotFlow {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible
        }.collect { lastVisible ->
            if (!endReached && !loading && items.isNotEmpty() &&
                lastVisible >= items.size - 6
            ) {
                viewModel.loadMoreAllFragrances()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp)
    ) {
        Text("All Fragrances", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            if (catalogueReady) "${String.format(Locale.US, "%,d", catalogueCount)} fragrances · scroll for more, or search instantly"
            else "Preparing catalogue…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))

        IosSearchField(
            value = query,
            onValueChange = { viewModel.onAllQueryChange(it) },
            placeholder = "Search all 140,228 fragrances…",
            searching = loading,
            searchDescription = "Search all fragrances"
        )

        Spacer(Modifier.height(16.dp))
        Text(
            when {
                !catalogueReady -> "Loading catalogue…"
                items.isEmpty() && !loading -> if (query.isBlank()) "No fragrances loaded yet" else "No matches for “$query”"
                query.isBlank() -> "Browsing · ${items.size} loaded"
                else -> "${items.size} loaded for “$query”"
            },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp, top = 2.dp)
        ) {
            items(items, key = { it.id }) { perfume ->
                val scorePercent = weather?.let { ScoringEngine.score(perfume, it).total }
                PerfumeRowCard(
                    perfume = perfume,
                    scorePercent = scorePercent,
                    onClick = { onPerfumeClick(perfume) },
                    onAddToWardrobe = {
                        viewModel.addToWardrobe(perfume, "SPRAY", "EDP")
                    },
                    inWardrobe = perfume.id in inWardrobeIds
                )
            }
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        loading -> CircularProgressIndicator()
                        endReached && items.isNotEmpty() -> Text(
                            if (query.isBlank()) "End of catalogue · ${String.format(Locale.US, "%,d", catalogueCount)} fragrances"
                            else "No more matches for “$query”",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        else -> Text(
                            "Scroll for more…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
