package com.fragweather.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fragweather.app.data.Perfume
import com.fragweather.app.data.Weather
import com.fragweather.app.scoring.ScoringEngine
import java.util.Locale
import kotlin.math.roundToInt

private val SEARCH_SUGGESTIONS = listOf("Hawas", "Surrati", "Musk", "Oud", "Lattafa", "Citrus")

/**
 * Search tab (Figma screen 02): bold header + sage "100% Offline" pill,
 * glass search field with suggestion chips, ranked-for metadata bar, and
 * white result cards. Ranking is the repository's hybrid relevance order
 * ("ice" surfaces Hawas Ice at the top — see PerfumeRepository).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    val cityName by viewModel.cityName.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Search",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (catalogueReady) {
                        "${String.format(Locale.US, "%,d", catalogueCount)} fragrances stored on device"
                    } else {
                        "Preparing catalogue…"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = scheme.onSurfaceVariant
                )
            }
            val sage = scheme.tertiary
            Surface(
                shape = RoundedCornerShape(50),
                color = sage.copy(alpha = 0.10f),
                contentColor = sage
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(sage)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "100% Offline",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))

        IosSearchField(
            value = query,
            onValueChange = { viewModel.onQueryChange(it) },
            placeholder = "Search fragrances, houses, or notes…",
            searching = searching,
            searchDescription = "Search the offline catalogue"
        )

        if (query.isBlank()) {
            Spacer(Modifier.height(20.dp))
            FwEyebrow("Try")
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SEARCH_SUGGESTIONS.forEach { suggestion ->
                    FwChip(label = suggestion, active = false, small = false) {
                        viewModel.onQueryChange(suggestion)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            FwEyebrow(
                if (query.isBlank()) {
                    "Best for tonight"
                } else {
                    "${results.size} result${if (results.size == 1) "" else "s"}"
                }
            )
            Spacer(Modifier.weight(1f))
            Text(
                "Ranked for $cityName · ${weather?.apparentTemperatureC?.roundToInt() ?: "—"}°",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = scheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(12.dp))

        if (results.isEmpty() && query.isNotBlank() && !searching && catalogueReady) {
            OpaqueCard {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "No matches for “$query”",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Not in the catalogue? Add it as a custom scent from Home.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(results, key = { it.id }) { perfume ->
                    val scorePercent = remember(perfume.id, weather) {
                        weather?.let { ScoringEngine.score(perfume, it).total }
                    }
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
}
