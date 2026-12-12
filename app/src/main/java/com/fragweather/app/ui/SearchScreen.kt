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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fragweather.app.data.Perfume
import com.fragweather.app.data.Weather
import com.fragweather.app.scoring.ScoringEngine
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: FragWeatherViewModel,
    catalogueReady: Boolean,
    catalogueCount: Long,
    weather: Weather?,
    onPerfumeClick: (Perfume) -> Unit,
    modifier: Modifier = Modifier
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    val searching by viewModel.searching.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp)
    ) {
        Text("Search fragrances", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            if (catalogueReady) "${"%,d".format(catalogueCount, Locale.US)} fragrances · instant FTS4 search"
            else "Preparing catalogue…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))

        IosSearchField(
            value = query,
            onValueChange = { viewModel.onQueryChange(it) },
            placeholder = "Try “Sauvage”, “Dior”, “vanilla”…",
            searching = searching,
            searchDescription = "Search"
        )

        Spacer(Modifier.height(16.dp))
        Text(
            when {
                !catalogueReady -> "Loading catalogue…"
                query.isBlank() -> "Popular right now"
                results.isEmpty() && !searching -> "No matches for “$query”"
                else -> "${results.size} result${if (results.size == 1) "" else "s"} for “$query”"
            },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))

        if (results.isEmpty() && query.isNotBlank() && !searching && catalogueReady) {
            Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                Text(
                    "Try a brand (Dior), a fragrance (Sauvage) or an accord (oud). Search matches name, brand, accords and notes.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp, top = 2.dp)
        ) {
            items(results, key = { it.id }) { perfume ->
                val scorePercent = weather?.let { ScoringEngine.score(perfume, it).total }
                PerfumeRowCard(perfume, scorePercent, onClick = { onPerfumeClick(perfume) })
            }
            if (searching) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
}
