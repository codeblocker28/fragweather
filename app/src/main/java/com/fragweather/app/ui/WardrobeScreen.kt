package com.fragweather.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fragweather.app.data.WardrobeItem
import com.fragweather.app.data.Weather

/**
 * Wardrobe tab (Figma screen 03): every bottle ranked for tonight as a
 * vertical list — rank, circular score ring, name, brand + type badge,
 * chevron into Detail. Sorting is the ViewModel's blended display score
 * (occasion-aware), so this list re-ranks with the occasion selection.
 */
@Composable
fun WardrobeScreen(
    viewModel: FragWeatherViewModel,
    weather: Weather?,
    onWardrobeItemClick: (WardrobeItem) -> Unit,
    onOpenLayerLab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ranked by viewModel.rankedWardrobe.collectAsStateWithLifecycle()
    val cityName by viewModel.cityName.collectAsStateWithLifecycle()
    var showSheet by remember { mutableStateOf(false) }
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
                    "Wardrobe",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "${ranked.size} scent${if (ranked.size == 1) "" else "s"} · ranked for $cityName tonight",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = scheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = scheme.surface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, scheme.outlineVariant),
                shadowElevation = 2.dp,
                modifier = Modifier.size(40.dp)
            ) {
                IconButton(onClick = { showSheet = true }) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = "Add custom scent",
                        tint = scheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = scheme.surface.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, scheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenLayerLab() }
        ) {
            Row(
                Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Layers,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Layering Lab",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Blend two bottles — 100% offline",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = scheme.onSurfaceVariant
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (ranked.isEmpty()) {
            Spacer(Modifier.height(24.dp))
            OpaqueCard {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Your shelf is empty",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Save scents from Search or add an unlisted attar.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(ranked, key = { _, s -> s.item.id }) { index, scored ->
                    val item = scored.item
                    val isCatalogue = item.perfumeId > 0 && item.customAccords.isBlank()
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = scheme.surface.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, scheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = isCatalogue) { onWardrobeItemClick(item) }
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "#${index + 1}",
                                Modifier.width(24.dp),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = scheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.width(14.dp))
                            ScoreRingValue(
                                value = if (scored.displayTotal < 0) null else scored.displayTotal,
                                size = 48.dp,
                                strokeWidth = 3.5.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.name,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = (-0.3).sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        item.brand.ifBlank { "Custom scent" },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    TypeBadge(
                                        if (item.perfumeId == 0L) "Custom"
                                        else item.concentration.ifBlank { "—" }
                                    )
                                }
                            }
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSheet) {
        AddCustomScentSheet(
            onDismiss = { showSheet = false },
            weather = weather,
            cityName = cityName,
            onSave = { name, brand, format, accords, season ->
                viewModel.addCustomToWardrobe(name, brand, format, accords, season)
                showSheet = false
            }
        )
    }
}
